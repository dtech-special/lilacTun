package com.lilactun.app.ui.screens

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lilactun.app.R
import com.lilactun.app.data.VpnStateRepository
import com.lilactun.app.model.AccentPalette
import com.lilactun.app.model.AppIconVariant
import com.lilactun.app.model.DnsMode
import com.lilactun.app.model.Subscription
import com.lilactun.app.net.SubscriptionManager
import com.lilactun.app.ui.components.InfoLine
import com.lilactun.app.ui.components.SettingsSection
import com.lilactun.app.ui.components.SubScreen
import com.lilactun.app.ui.components.SwitchRow
import com.lilactun.app.ui.components.formatBytes
import com.lilactun.app.ui.components.formatDate
import com.lilactun.app.ui.components.formatDateTime
import com.lilactun.app.ui.theme.PaletteSwatches
import kotlinx.coroutines.launch

// ───────────────────────── Подписки ─────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubscriptionsScreen(snackbar: SnackbarHostState, onBack: () -> Unit) {
    val settings by VpnStateRepository.settings.collectAsStateWithLifecycle()
    val subs by VpnStateRepository.subscriptions.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    suspend fun refreshOne(sub: Subscription) {
        busy = true
        val result = SubscriptionManager.refresh(sub)
        busy = false
        snackbar.showSnackbar(
            result.fold(
                onSuccess = { context.getString(R.string.subs_updated, it.serverCount) },
                onFailure = { context.getString(R.string.subs_failed) }
            )
        )
    }

    SubScreen(title = stringResource(R.string.cat_subs), onBack = onBack) {
        item(key = "list") {
            SettingsSection(
                title = stringResource(R.string.subs_list),
                trailing = {
                    IconButton(
                        enabled = !busy && subs.isNotEmpty(),
                        onClick = {
                            scope.launch {
                                busy = true
                                val ok = SubscriptionManager.refreshAll()
                                busy = false
                                snackbar.showSnackbar(context.getString(R.string.subs_refreshed_all, ok, subs.size))
                            }
                        }
                    ) {
                        if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        else Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.subs_refresh_all))
                    }
                }
            ) {
                if (subs.isEmpty()) {
                    Text(
                        stringResource(R.string.subs_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                subs.forEach { sub ->
                    ListItem(
                        headlineContent = { Text(sub.name) },
                        supportingContent = {
                            Column {
                                Text(sub.url, maxLines = 1, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    if (sub.lastUpdate == 0L) stringResource(R.string.subs_never)
                                    else stringResource(R.string.subs_last_update, formatDateTime(sub.lastUpdate)),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (sub.total > 0L) {
                                    Text(
                                        stringResource(R.string.subs_traffic, formatBytes(sub.upload + sub.download), formatBytes(sub.total)),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                if (sub.expire > 0L) {
                                    Text(
                                        stringResource(R.string.subs_expire, formatDate(sub.expire * 1000)),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Text(stringResource(R.string.subs_servers, sub.serverCount), style = MaterialTheme.typography.bodySmall)
                            }
                        },
                        trailingContent = {
                            Row {
                                IconButton(enabled = !busy, onClick = { scope.launch { refreshOne(sub) } }) {
                                    Icon(Icons.Default.Refresh, contentDescription = stringResource(R.string.subs_refresh))
                                }
                                IconButton(onClick = { VpnStateRepository.removeSubscription(sub.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                    )
                }
            }
        }
        item(key = "add") {
            SettingsSection(title = stringResource(R.string.subs_add)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text(stringResource(R.string.subs_url)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        enabled = !busy && url.trim().startsWith("http"),
                        onClick = {
                            val sub = Subscription(url = url.trim(), name = runCatching { java.net.URI(url.trim()).host }.getOrNull() ?: url.trim())
                            VpnStateRepository.addSubscription(sub)
                            url = ""
                            scope.launch { refreshOne(sub) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.subs_add_button)) }
                }
            }
        }
        item(key = "auto") {
            SettingsSection(title = stringResource(R.string.subs_auto_title)) {
                SwitchRow(
                    title = stringResource(R.string.subs_auto),
                    subtitle = stringResource(R.string.subs_auto_sub),
                    checked = settings.autoUpdate,
                    onCheckedChange = { v -> VpnStateRepository.updateSettings { it.copy(autoUpdate = v) } }
                )
                Text(
                    stringResource(R.string.subs_interval),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)
                )
                FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(6, 12, 24, 72).forEach { h ->
                        FilterChip(
                            selected = settings.updateIntervalHours == h,
                            enabled = settings.autoUpdate,
                            onClick = { VpnStateRepository.updateSettings { it.copy(updateIntervalHours = h) } },
                            label = { Text(stringResource(R.string.hours_short, h)) }
                        )
                    }
                }
            }
        }
    }
}

// ───────────────────────── Внешний вид ─────────────────────────

object AppIconManager {
    private const val PACKAGE = "com.lilactun.app"

    /** Сначала включаем выбранный алиас, потом выключаем остальные — лаунчер не остаётся без иконки. */
    fun apply(context: Context, variant: AppIconVariant) {
        val pm = context.packageManager
        fun set(v: AppIconVariant, enabled: Boolean) {
            pm.setComponentEnabledSetting(
                ComponentName(PACKAGE, "$PACKAGE.${v.aliasName}"),
                if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
        set(variant, true)
        AppIconVariant.entries.filter { it != variant }.forEach { set(it, false) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppearanceScreen(onBack: () -> Unit) {
    val settings by VpnStateRepository.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    SubScreen(title = stringResource(R.string.cat_appearance), onBack = onBack) {
        item(key = "theme") {
            SettingsSection(title = stringResource(R.string.appearance_theme)) {
                SwitchRow(
                    title = stringResource(R.string.dynamic_color),
                    subtitle = stringResource(R.string.dynamic_color_sub),
                    checked = settings.dynamicColor,
                    onCheckedChange = { v -> VpnStateRepository.updateSettings { it.copy(dynamicColor = v) } }
                )
                Text(
                    stringResource(R.string.palette_title),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)
                )
                FlowRow(
                    Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AccentPalette.entries.forEach { p ->
                        FilterChip(
                            selected = settings.palette == p,
                            enabled = !settings.dynamicColor,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                VpnStateRepository.updateSettings { it.copy(palette = p) }
                            },
                            label = { Text(stringResource(p.labelRes)) },
                            leadingIcon = {
                                Box(Modifier.size(16.dp).clip(CircleShape).background(PaletteSwatches.getValue(p)))
                            }
                        )
                    }
                }
            }
        }
        item(key = "icons") {
            SettingsSection(title = stringResource(R.string.icon_title)) {
                Text(
                    stringResource(R.string.icon_sub),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    AppIconVariant.entries.forEach { v ->
                        val selected = settings.iconVariant == v
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                    VpnStateRepository.updateSettings { it.copy(iconVariant = v) }
                                    AppIconManager.apply(context, v)
                                }
                                .padding(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color(v.background))
                                    .border(
                                        BorderStroke(if (selected) 3.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(v.foregroundRes),
                                    contentDescription = null,
                                    tint = Color.Unspecified,
                                    modifier = Modifier.size(64.dp)
                                )
                            }
                            Text(
                                stringResource(v.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// ───────────────────────── Сеть ─────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkScreen(onOpenSplit: () -> Unit, onBack: () -> Unit) {
    val settings by VpnStateRepository.settings.collectAsStateWithLifecycle()
    var mtuText by remember(settings.mtu) { mutableStateOf(settings.mtu.toString()) }
    var customDns by remember(settings.customDns) { mutableStateOf(settings.customDns) }
    var dohUrl by remember(settings.dohUrl) { mutableStateOf(settings.dohUrl) }
    val mtuValue = mtuText.toIntOrNull()
    val mtuValid = mtuValue != null && mtuValue in 1280..9000

    SubScreen(title = stringResource(R.string.cat_network), onBack = onBack) {
        item(key = "split") {
            SettingsSection(title = stringResource(R.string.split_title)) {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.split_open)) },
                    supportingContent = {
                        Text(
                            stringResource(settings.splitMode.labelRes) +
                                if (settings.splitApps.isNotEmpty()) " · " + stringResource(R.string.split_count, settings.splitApps.size) else ""
                        )
                    },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(onClick = onOpenSplit)
                )
            }
        }
        item(key = "dns") {
            SettingsSection(title = stringResource(R.string.dns_title)) {
                FlowRow(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DnsMode.entries.forEach { m ->
                        FilterChip(
                            selected = settings.dnsMode == m,
                            onClick = { VpnStateRepository.updateSettings { it.copy(dnsMode = m) } },
                            label = { Text(stringResource(m.labelRes)) }
                        )
                    }
                }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    when (settings.dnsMode) {
                        DnsMode.DOH -> OutlinedTextField(
                            value = dohUrl,
                            onValueChange = {
                                dohUrl = it
                                if (it.startsWith("https://")) VpnStateRepository.updateSettings { s -> s.copy(dohUrl = it.trim()) }
                            },
                            label = { Text(stringResource(R.string.dns_doh_url)) },
                            singleLine = true,
                            isError = !dohUrl.startsWith("https://"),
                            modifier = Modifier.fillMaxWidth()
                        )
                        DnsMode.CUSTOM -> OutlinedTextField(
                            value = customDns,
                            onValueChange = {
                                customDns = it
                                VpnStateRepository.updateSettings { s -> s.copy(customDns = it.trim()) }
                            },
                            label = { Text(stringResource(R.string.dns_custom_hint)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        DnsMode.SYSTEM -> Text(
                            stringResource(R.string.dns_system_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        item(key = "params") {
            SettingsSection(title = stringResource(R.string.net_params)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    OutlinedTextField(
                        value = mtuText,
                        onValueChange = {
                            mtuText = it.filter(Char::isDigit).take(4)
                            val v = mtuText.toIntOrNull()
                            if (v != null && v in 1280..9000) VpnStateRepository.updateSettings { s -> s.copy(mtu = v) }
                        },
                        label = { Text(stringResource(R.string.mtu)) },
                        supportingText = { Text(stringResource(R.string.mtu_hint)) },
                        isError = !mtuValid,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                SwitchRow(
                    title = stringResource(R.string.bypass_lan),
                    subtitle = stringResource(R.string.bypass_lan_sub),
                    checked = settings.bypassLan,
                    onCheckedChange = { v -> VpnStateRepository.updateSettings { it.copy(bypassLan = v) } }
                )
                SwitchRow(
                    title = stringResource(R.string.ipv6),
                    subtitle = stringResource(R.string.ipv6_sub),
                    checked = settings.ipv6,
                    onCheckedChange = { v -> VpnStateRepository.updateSettings { it.copy(ipv6 = v) } }
                )
            }
        }
        item(key = "note") {
            Text(
                stringResource(R.string.apply_next_connect),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
    }
}
