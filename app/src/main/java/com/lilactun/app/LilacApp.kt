package com.lilactun.app

import android.app.Application
import com.lilactun.app.data.VpnStateRepository
import com.lilactun.app.net.SubscriptionManager
import com.lilactun.app.widget.LilacWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class LilacApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        VpnStateRepository.init(this)
        // Любое изменение общего состояния обновляет виджет.
        scope.launch {
            combine(
                VpnStateRepository.connection,
                VpnStateRepository.activeId,
                VpnStateRepository.servers
            ) { c, a, s -> Triple(c, a, s.size) }
                .distinctUntilChanged()
                .collect { LilacWidget.refresh(this@LilacApp) }
        }
        // Автообновление подписок при запуске.
        scope.launch {
            VpnStateRepository.awaitLoaded()
            val s = VpnStateRepository.settings.value
            if (!s.autoUpdate) return@launch
            val limit = s.updateIntervalHours * 3_600_000L
            val now = System.currentTimeMillis()
            for (sub in VpnStateRepository.subscriptions.value) {
                if (now - sub.lastUpdate >= limit) SubscriptionManager.refresh(sub)
            }
        }
    }
}
