package com.lilactun.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lilactun.app.R
import com.lilactun.app.data.VpnStateRepository
import com.lilactun.app.model.ConnectionState
import com.lilactun.app.model.Server
import com.lilactun.app.net.PingTester
import com.lilactun.app.ui.theme.animatedFlexStyle
import kotlinx.coroutines.launch

@Composable
fun LilacRoot(onConnect: (String?) -> Unit, onDisconnect: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var route by rememberSaveable { mutableStateOf(SettingsRoute.HUB.name) }
    val haptic = LocalHapticFeedback.current

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); tab = 0 },
                    icon = { Icon(Icons.Default.Home, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_home)) }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.SegmentTick); tab = 1 },
                    icon = { Icon(Icons.Default.Settings, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_settings)) }
                )
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            if (tab == 0) {
                MainScreen(snackbar, onConnect, onDisconnect)
            } else {
                SettingsScreen(routeName = route, onRouteChange = { route = it }, active = true, snackbar = snackbar)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MainScreen(snackbar: SnackbarHostState, onConnect: (String?) -> Unit, onDisconnect: () -> Unit) {
    val connection by VpnStateRepository.connection.collectAsStateWithLifecycle()
    val servers by VpnStateRepository.servers.collectAsStateWithLifecycle()
    val activeId by VpnStateRepository.activeId.collectAsStateWithLifecycle()
    val pings by VpnStateRepository.pings.collectAsStateWithLifecycle()
    val httpPing by VpnStateRepository.httpPing.collectAsStateWithLifecycle()
    val error by VpnStateRepository.lastError.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var showAdd by remember { mutableStateOf(false) }
    var pinging by remember { mutableStateOf(false) }
    val active = servers.firstOrNull { it.id == activeId }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "hero") {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                ConnectHero(connection) {
                    if (connection == ConnectionState.DISCONNECTED) {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onConnect(null)
                    } else {
                        haptic.performHapticFeedback(HapticFeedbackType.Reject)
                        onDisconnect()
                    }
                }
                val statusRes = when (connection) {
                    ConnectionState.DISCONNECTED -> R.string.status_disconnected
                    ConnectionState.CONNECTING -> R.string.status_connecting
                    ConnectionState.CONNECTED -> R.string.status_connected
                }
                Text(
                    text = stringResource(statusRes),
                    style = animatedFlexStyle(MaterialTheme.typography.headlineMedium, connection == ConnectionState.CONNECTED),
                    color = if (connection == ConnectionState.CONNECTED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    text = active?.name ?: stringResource(R.string.no_server_selected),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (connection == ConnectionState.CONNECTED) {
                    PingText(
                        text = if (httpPing > 0) stringResource(R.string.ping_value, httpPing) else "…",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (error != null && connection == ConnectionState.DISCONNECTED) {
                    Text(
                        text = stringResource(R.string.err_connect, error.orEmpty()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }

        item(key = "listHeader") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.servers_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    enabled = !pinging && servers.isNotEmpty(),
                    onClick = {
                        scope.launch { pinging = true; PingTester.pingAll(); pinging = false }
                    }
                ) { Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.ping_all)) }
                IconButton(onClick = { showAdd = true }) {
                    Icon(Icons.Default.Add, contentDescription = stringResource(R.string.add_server))
                }
            }
            if (pinging) LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

        if (servers.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.servers_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(24.dp)
                )
            }
        }

        items(servers, key = { it.id }) { server ->
            ServerCard(
                server = server,
                selected = server.id == activeId,
                ping = pings[server.id],
                onSelect = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    VpnStateRepository.setActive(server.id)
                    if (connection != ConnectionState.DISCONNECTED) onConnect(server.id)
                },
                onDelete = {
                    if (!(server.id == activeId && connection != ConnectionState.DISCONNECTED)) {
                        VpnStateRepository.removeServer(server.id)
                    }
                }
            )
        }
    }

    if (showAdd) AddServerSheet(onDismiss = { showAdd = false }, snackbar = snackbar)
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ConnectHero(state: ConnectionState, onClick: () -> Unit) {
    val connected = state == ConnectionState.CONNECTED
    val connecting = state == ConnectionState.CONNECTING
    val corner by animateDpAsState(
        targetValue = if (connected) 88.dp else if (connecting) 64.dp else 44.dp,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 300f),
        label = "heroCorner"
    )
    val container by animateColorAsState(
        when {
            connected -> MaterialTheme.colorScheme.primary
            connecting -> MaterialTheme.colorScheme.tertiaryContainer
            else -> MaterialTheme.colorScheme.secondaryContainer
        },
        label = "heroColor"
    )
    val content by animateColorAsState(
        when {
            connected -> MaterialTheme.colorScheme.onPrimary
            connecting -> MaterialTheme.colorScheme.onTertiaryContainer
            else -> MaterialTheme.colorScheme.onSecondaryContainer
        },
        label = "heroContent"
    )
    Box(Modifier.size(224.dp), contentAlignment = Alignment.Center) {
        if (connecting) CircularWavyProgressIndicator(modifier = Modifier.size(224.dp))
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(corner),
            color = container,
            contentColor = content,
            modifier = Modifier.size(176.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(
                        when (state) {
                            ConnectionState.DISCONNECTED -> R.string.action_connect
                            ConnectionState.CONNECTING -> R.string.action_cancel
                            ConnectionState.CONNECTED -> R.string.action_disconnect
                        }
                    ),
                    style = animatedFlexStyle(MaterialTheme.typography.titleLarge, connected, activeWeight = 800),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun ServerCard(server: Server, selected: Boolean, ping: Int?, onSelect: () -> Unit, onDelete: () -> Unit) {
    val corner by animateDpAsState(
        targetValue = if (selected) 40.dp else 14.dp,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 350f),
        label = "serverCorner"
    )
    Card(
        onClick = onSelect,
        shape = RoundedCornerShape(corner),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(Modifier.padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = server.name,
                    style = animatedFlexStyle(MaterialTheme.typography.titleMedium, selected, idleWeight = 500, activeWeight = 800),
                    maxLines = 1
                )
                Text(
                    text = "${server.type.label} · ${server.host}:${server.port}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1
                )
            }
            val pingText = when {
                ping == null -> ""
                ping > 0 -> stringResource(R.string.ping_value, ping)
                ping == -2 -> stringResource(R.string.ping_udp)
                else -> stringResource(R.string.ping_timeout)
            }
            PingText(pingText, MaterialTheme.typography.labelLarge, MaterialTheme.colorScheme.primary)
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
            }
        }
    }
}

/** Каждая цифра меняется отдельной анимацией. */
@Composable
fun PingText(text: String, style: androidx.compose.ui.text.TextStyle, color: androidx.compose.ui.graphics.Color) {
    Row {
        text.forEachIndexed { index, ch ->
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    (slideInVertically { it } + fadeIn()) togetherWith (slideOutVertically { -it } + fadeOut())
                },
                label = "pingChar$index"
            ) { c -> Text(text = c.toString(), style = style, color = color) }
        }
    }
}
