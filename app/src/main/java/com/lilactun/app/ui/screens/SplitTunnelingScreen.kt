package com.lilactun.app.ui.screens

import android.content.pm.ApplicationInfo
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lilactun.app.R
import com.lilactun.app.data.VpnStateRepository
import com.lilactun.app.model.SplitMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

private data class AppEntry(val label: String, val pkg: String, val system: Boolean)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SplitTunnelingScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by VpnStateRepository.settings.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }

    val apps by produceState<List<AppEntry>?>(null) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            pm.getInstalledApplications(0)
                .filter { it.packageName != context.packageName }
                .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
                .map {
                    AppEntry(
                        label = pm.getApplicationLabel(it).toString(),
                        pkg = it.packageName,
                        system = (it.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                    )
                }
                .sortedBy { it.label.lowercase(Locale.getDefault()) }
        }
    }

    val enabled = settings.splitMode != SplitMode.ALL
    val filtered = remember(apps, query, showSystem, settings.splitApps) {
        val q = query.trim().lowercase(Locale.getDefault())
        apps.orEmpty()
            .filter { showSystem || !it.system || it.pkg in settings.splitApps }
            .filter { q.isEmpty() || it.label.lowercase(Locale.getDefault()).contains(q) || it.pkg.contains(q) }
            .sortedWith(compareByDescending<AppEntry> { it.pkg in settings.splitApps }.thenBy { it.label.lowercase(Locale.getDefault()) })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
                Text(stringResource(R.string.split_title), style = MaterialTheme.typography.headlineMedium)
            }
        }
        item(key = "modes") {
            FlowRow(
                Modifier.padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SplitMode.entries.forEach { m ->
                    FilterChip(
                        selected = settings.splitMode == m,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            VpnStateRepository.updateSettings { it.copy(splitMode = m) }
                        },
                        label = { Text(stringResource(m.labelRes)) }
                    )
                }
            }
            Text(
                text = stringResource(
                    when (settings.splitMode) {
                        SplitMode.ALL -> R.string.split_all_sub
                        SplitMode.INCLUDE -> R.string.split_include_sub
                        SplitMode.EXCLUDE -> R.string.split_exclude_sub
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                enabled = enabled,
                label = { Text(stringResource(R.string.split_search)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear)) }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = showSystem,
                    enabled = enabled,
                    onClick = { showSystem = !showSystem },
                    label = { Text(stringResource(R.string.split_show_system)) }
                )
            }
        }
        if (apps == null) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
        }
        items(filtered, key = { it.pkg }) { app ->
            val checked = app.pkg in settings.splitApps
            val toggle = {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                VpnStateRepository.updateSettings {
                    it.copy(splitApps = if (checked) it.splitApps - app.pkg else it.splitApps + app.pkg)
                }
            }
            ListItem(
                headlineContent = { Text(app.label, maxLines = 1) },
                supportingContent = { Text(app.pkg, maxLines = 1, style = MaterialTheme.typography.bodySmall) },
                leadingContent = { AppIcon(app.pkg) },
                trailingContent = { Checkbox(checked = checked, onCheckedChange = { toggle() }, enabled = enabled) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.clickable(enabled = enabled, onClick = toggle)
            )
        }
        item(key = "note") {
            Text(
                stringResource(R.string.apply_next_connect),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}

@Composable
private fun AppIcon(pkg: String) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
        }
    }
    Box(Modifier.size(40.dp)) {
        bitmap?.let { Image(bitmap = it, contentDescription = null, modifier = Modifier.size(40.dp)) }
    }
}
