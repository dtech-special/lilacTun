package com.lilactun.app.tile

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.lilactun.app.MainActivity
import com.lilactun.app.R
import com.lilactun.app.data.VpnStateRepository
import com.lilactun.app.model.ConnectionState
import com.lilactun.app.vpn.VpnController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class LilacTileService : TileService() {
    private var scope: CoroutineScope? = null
    private var job: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        VpnStateRepository.init(applicationContext)
        val s = CoroutineScope(Dispatchers.Main)
        scope = s
        job = s.launch {
            combine(VpnStateRepository.connection, VpnStateRepository.activeServerFlow) { c, server -> c to server }
                .collect { (state, server) -> render(state, server?.name) }
        }
    }

    override fun onStopListening() {
        job?.cancel()
        scope?.cancel()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        unlockAndRun {
            if (VpnStateRepository.connection.value == ConnectionState.DISCONNECTED && VpnController.needsPermission(this)) {
                openApp()
            } else {
                VpnController.toggle(this)
            }
        }
    }

    private fun openApp() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(MainActivity.EXTRA_REQUEST_VPN, true)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun render(state: ConnectionState, serverName: String?) {
        val tile = qsTile ?: return
        tile.label = getString(R.string.app_name)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_tile)
        tile.state = if (state == ConnectionState.DISCONNECTED) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when (state) {
                ConnectionState.CONNECTING -> getString(R.string.status_connecting)
                else -> serverName ?: getString(R.string.no_server_selected)
            }
        }
        tile.updateTile()
    }
}
