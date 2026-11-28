package com.lilactun.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.action.ActionParameters
import com.lilactun.app.MainActivity
import com.lilactun.app.R
import com.lilactun.app.data.VpnStateRepository
import com.lilactun.app.model.AccentPalette
import com.lilactun.app.model.ConnectionState
import com.lilactun.app.ui.theme.buildColorScheme
import com.lilactun.app.vpn.VpnController

private val LilacColors = ColorProviders(
    light = buildColorScheme(AccentPalette.LILAC, dark = false),
    dark = buildColorScheme(AccentPalette.LILAC, dark = true)
)

class LilacWidget : GlanceAppWidget() {
    
    @OptIn(ExperimentalGlanceApi::class)
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        VpnStateRepository.init(context)
        VpnStateRepository.awaitLoaded()
        val connection = VpnStateRepository.connection.value
        val server = VpnStateRepository.activeServer()
        val needsPermission = VpnController.needsPermission(context)

        provideContent {
            GlanceTheme(colors = LilacColors) {
                Column(
                    modifier = GlanceModifier
                        .fillMaxSize()
                        .background(GlanceTheme.colors.surface)
                        .cornerRadius(28.dp)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = context.getString(
                            when (connection) {
                                ConnectionState.DISCONNECTED -> R.string.status_disconnected
                                ConnectionState.CONNECTING -> R.string.status_connecting
                                ConnectionState.CONNECTED -> R.string.status_connected
                            }
                        ),
                        style = TextStyle(
                            color = if (connection == ConnectionState.CONNECTED) GlanceTheme.colors.primary else GlanceTheme.colors.onSurface,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = server?.name ?: context.getString(R.string.no_server_selected),
                        maxLines = 1,
                        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp)
                    )
                    Spacer(GlanceModifier.height(10.dp))
                    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val toggleLabel = context.getString(
                            if (connection == ConnectionState.DISCONNECTED) R.string.action_connect else R.string.action_disconnect
                        )
                        val toggleAction = if (needsPermission && connection == ConnectionState.DISCONNECTED) {
                            actionStartActivity(
                                Intent(context, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    .putExtra(MainActivity.EXTRA_REQUEST_VPN, true)
                            )
                        } else {
                            actionRunCallback<ToggleAction>()
                        }
                        Button(
                            text = toggleLabel,
                            onClick = toggleAction,
                            modifier = GlanceModifier.defaultWeight()
                        )
                        Spacer(GlanceModifier.width(8.dp))
                        Button(
                            text = context.getString(R.string.widget_next_server),
                            onClick = actionRunCallback<NextServerAction>(),
                            colors = ButtonDefaults.buttonColors(
                                backgroundColor = GlanceTheme.colors.secondaryContainer,
                                contentColor = GlanceTheme.colors.onSecondaryContainer
                            ),
                            modifier = GlanceModifier.defaultWeight()
                        )
                    }
                }
            }
        }
    }

    companion object {
        /** Обновляет все размещённые экземпляры через GlanceAppWidgetManager. */
        suspend fun refresh(context: Context) {
            val manager = GlanceAppWidgetManager(context)
            val ids = manager.getGlanceIds(LilacWidget::class.java)
            val widget = LilacWidget()
            ids.forEach { widget.update(context, it) }
        }
    }
}

class ToggleAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        VpnStateRepository.init(context)
        VpnStateRepository.awaitLoaded()
        VpnController.toggle(context)
    }
}

class NextServerAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        VpnStateRepository.init(context)
        VpnStateRepository.awaitLoaded()
        val servers = VpnStateRepository.servers.value
        if (servers.isEmpty()) return
        val index = servers.indexOfFirst { it.id == VpnStateRepository.activeId.value }
        val next = servers[(index + 1) % servers.size]
        VpnStateRepository.setActive(next.id)
        if (VpnStateRepository.connection.value != ConnectionState.DISCONNECTED) {
            VpnController.start(context, next.id)
        }
        LilacWidget.refresh(context)
    }
}

class LilacGlanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LilacWidget()
}
