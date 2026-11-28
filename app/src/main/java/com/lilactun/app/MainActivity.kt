package com.lilactun.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lilactun.app.data.VpnStateRepository
import com.lilactun.app.ui.screens.LilacRoot
import com.lilactun.app.ui.theme.LilacTheme
import com.lilactun.app.vpn.VpnController

class MainActivity : ComponentActivity() {
    private var pendingServerId: String? = null

    private val vpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            VpnController.start(this, pendingServerId)
        } else {
            Toast.makeText(this, R.string.err_vpn_denied, Toast.LENGTH_LONG).show()
        }
        pendingServerId = null
    }

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        VpnStateRepository.init(this)
        requestNotificationPermission()
        handleIntent(intent)
        setContent {
            val settings by VpnStateRepository.settings.collectAsStateWithLifecycle()
            LilacTheme(settings) {
                LilacRoot(
                    onConnect = { id -> connect(id) },
                    onDisconnect = { VpnController.stop(this) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_REQUEST_VPN, false) == true) {
            intent.removeExtra(EXTRA_REQUEST_VPN)
            connect(null)
        }
    }

    private fun connect(serverId: String?) {
        val prepare = VpnService.prepare(this)
        if (prepare != null) {
            pendingServerId = serverId
            vpnPermission.launch(prepare)
        } else {
            VpnController.start(this, serverId)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        const val EXTRA_REQUEST_VPN = "request_vpn"
    }
}
