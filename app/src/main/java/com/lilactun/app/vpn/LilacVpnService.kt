package com.lilactun.app.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.lilactun.app.MainActivity
import com.lilactun.app.R
import com.lilactun.app.data.VpnStateRepository
import com.lilactun.app.model.ConnectionState
import com.lilactun.app.model.Server
import io.nekohasekai.libbox.BoxService
import io.nekohasekai.libbox.Libbox
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.Socket
import io.nekohasekai.libbox.SetupOptions

class LilacVpnService : VpnService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var box: BoxService? = null
    private var platform: LilacPlatform? = null
    private var currentId: String? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        VpnStateRepository.init(applicationContext)
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTunnel()
            return START_NOT_STICKY
        }
        // intent == null (перезапуск системой), SERVICE_INTERFACE (Always-On) и ACTION_START:
        // без явного id берём последний активный профиль из DataStore.
        showForeground(getString(R.string.notif_connecting), true)
        startTunnel(intent?.getStringExtra(EXTRA_SERVER_ID))
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? {
        if (intent?.action == SERVICE_INTERFACE && box == null) {
            ContextCompat.startForegroundService(
                applicationContext,
                Intent(applicationContext, LilacVpnService::class.java).setAction(ACTION_START)
            )
        }
        return super.onBind(intent)
    }

    override fun onRevoke() {
        stopTunnel()
    }

    override fun onDestroy() {
        instance = null
        runCatching { box?.close() }
        box = null
        platform?.shutdown()
        VpnStateRepository.setConnection(ConnectionState.DISCONNECTED)
        scope.cancel()
        super.onDestroy()
    }

    fun startTunnel(serverId: String?) {
        scope.launch {
            mutex.withLock {
                VpnStateRepository.awaitLoaded()
                val server: Server? = serverId?.let { VpnStateRepository.serverById(it) }
                    ?: VpnStateRepository.activeServer()
                    ?: VpnStateRepository.servers.value.firstOrNull()
                if (server == null) {
                    fail(getString(R.string.err_no_profile))
                    return@withLock
                }
                if (box != null) {
                    if (currentId == server.id) return@withLock
                    teardown()
                }
                VpnStateRepository.setActive(server.id)
                VpnStateRepository.setConnection(ConnectionState.CONNECTING)
                showForeground(getString(R.string.notif_connecting), true)
                try {
                    val config = SingBoxConfigGenerator.generate(server, VpnStateRepository.settings.value)
                    val options = SetupOptions().apply {
                        basePath = filesDir.absolutePath
                        workingPath = cacheDir.absolutePath
                        tempPath = cacheDir.absolutePath
                        fixAndroidStack = false
                    }

                    Libbox.setup(options)
                    val p = LilacPlatform(this@LilacVpnService)
                    val service = Libbox.newService(config, p)
                    service.start()
                    platform = p
                    box = service
                    currentId = server.id
                    VpnStateRepository.setConnection(ConnectionState.CONNECTED)
                    showForeground(getString(R.string.notif_connected, server.name), false)
                } catch (t: Throwable) {
                    teardown()
                    fail(t.message ?: t.javaClass.simpleName)
                }
            }
        }
    }

    fun stopTunnel() {
        scope.launch {
            mutex.withLock {
                teardown()
                VpnStateRepository.setConnection(ConnectionState.DISCONNECTED)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun teardown() {
        runCatching { box?.close() }
        box = null
        platform?.shutdown()
        platform = null
        currentId = null
    }

    private fun fail(message: String) {
        VpnStateRepository.setError(message)
        VpnStateRepository.setConnection(ConnectionState.DISCONNECTED)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun showForeground(text: String, connecting: Boolean) {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, LilacVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(0, 0, connecting)
            .setContentIntent(open)
            .addAction(0, getString(R.string.notif_disconnect), stop)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            ServiceCompat.startForeground(this, NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    companion object {
        const val ACTION_START = "com.lilactun.app.action.START"
        const val ACTION_STOP = "com.lilactun.app.action.STOP"
        const val EXTRA_SERVER_ID = "server_id"
        private const val CHANNEL_ID = "lilac_vpn"
        private const val NOTIF_ID = 1

        @Volatile
        var instance: LilacVpnService? = null
            private set

        /** Защищает сокет приложения от туннеля (для замера пинга до сервера). */
        fun protectSocket(socket: Socket) {
            instance?.protect(socket)
        }
    }
}

/** Управление туннелем из UI, плитки и виджета. */
object VpnController {
    fun start(context: Context, serverId: String? = null) {
        val intent = Intent(context, LilacVpnService::class.java).setAction(LilacVpnService.ACTION_START)
        if (serverId != null) intent.putExtra(LilacVpnService.EXTRA_SERVER_ID, serverId)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        val service = LilacVpnService.instance
        if (service != null) service.stopTunnel()
        else VpnStateRepository.setConnection(ConnectionState.DISCONNECTED)
    }

    fun needsPermission(context: Context): Boolean = VpnService.prepare(context) != null

    fun toggle(context: Context) {
        when (VpnStateRepository.connection.value) {
            ConnectionState.DISCONNECTED -> start(context)
            else -> stop(context)
        }
    }
}
