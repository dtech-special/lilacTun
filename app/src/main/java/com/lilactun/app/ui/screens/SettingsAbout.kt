package com.lilactun.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lilactun.app.BuildConfig
import com.lilactun.app.R
import com.lilactun.app.ui.components.ExpressiveCard
import com.lilactun.app.ui.components.SettingsSection
import com.lilactun.app.ui.components.SubScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

const val REPO_URL = "https://github.com/dtech-special/lilacTun"
private const val RELEASES_API = "https://api.github.com/repos/dtech-special/lilacTun/releases/latest"

private sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val tag: String, val url: String) : UpdateState
    data object Failed : UpdateState
}

private val updateClient = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .build()

private fun versionParts(v: String): List<Int> =
    v.trim().removePrefix("v").removePrefix("V").substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }

private fun isNewer(remote: String, local: String): Boolean {
    val a = versionParts(remote)
    val b = versionParts(local)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

private suspend fun checkForUpdate(): UpdateState = withContext(Dispatchers.IO) {
    runCatching {
        val req = Request.Builder().url(RELEASES_API)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "lilacTun/${BuildConfig.VERSION_NAME}")
            .build()
        updateClient.newCall(req).execute().use { resp ->
            if (resp.code == 404) return@use UpdateState.UpToDate
            if (!resp.isSuccessful) return@use UpdateState.Failed
            val obj = Json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
            val tag = obj["tag_name"]?.jsonPrimitive?.content ?: return@use UpdateState.Failed
            val url = obj["html_url"]?.jsonPrimitive?.content ?: "$REPO_URL/releases"
            if (isNewer(tag, BuildConfig.VERSION_NAME)) UpdateState.Available(tag, url) else UpdateState.UpToDate
        }
    }.getOrDefault(UpdateState.Failed)
}

@Composable
fun AboutScreen(onOpenLicenses: () -> Unit, snackbar: SnackbarHostState, onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var update by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }

    SubScreen(title = stringResource(R.string.cat_about), onBack = onBack) {
        item(key = "about") {
            ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(36.dp)) {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(32.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_notification),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(56.dp)
                        )
                    }
                    Text(
                        stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier.padding(top = 16.dp)
                    )
                    Text(
                        stringResource(R.string.version_line, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        stringResource(R.string.about_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { uriHandler.openUri(REPO_URL) }) { Text(stringResource(R.string.about_github)) }
                        Button(
                            enabled = update != UpdateState.Checking,
                            onClick = {
                                scope.launch {
                                    update = UpdateState.Checking
                                    update = checkForUpdate()
                                }
                            }
                        ) { Text(stringResource(R.string.about_check_updates)) }
                    }
                    when (val u = update) {
                        UpdateState.Idle -> Unit
                        UpdateState.Checking -> CircularProgressIndicator(Modifier.padding(top = 16.dp).size(24.dp), strokeWidth = 2.dp)
                        UpdateState.UpToDate -> Text(
                            stringResource(R.string.about_up_to_date),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                        UpdateState.Failed -> Text(
                            stringResource(R.string.about_update_failed),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 12.dp)
                        )
                        is UpdateState.Available -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 12.dp)) {
                            Text(stringResource(R.string.about_update_available, u.tag), color = MaterialTheme.colorScheme.primary)
                            OutlinedButton(onClick = { uriHandler.openUri(u.url) }) { Text(stringResource(R.string.about_open_release)) }
                        }
                    }
                }
            }
        }
        item(key = "licenses") {
            ExpressiveCard(onClick = onOpenLicenses) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.about_licenses), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.about_licenses_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private const val APACHE_NOTICE = "Licensed under the Apache License, Version 2.0 (the \"License\"); you may not use this file except in compliance with the License. You may obtain a copy of the License at\n\n    http://www.apache.org/licenses/LICENSE-2.0\n\nUnless required by applicable law or agreed to in writing, software distributed under the License is distributed on an \"AS IS\" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the specific language governing permissions and limitations under the License."

private const val GPL_NOTICE = "This program is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.\n\nThis program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.\n\nYou should have received a copy of the GNU General Public License along with this program. If not, see https://www.gnu.org/licenses/."

private const val OFL_NOTICE = "This Font Software is licensed under the SIL Open Font License, Version 1.1.\n\nThis license is copied below, and is also available with a FAQ at: https://openfontlicense.org"


private class LicenseEntry(val name: String, val license: String, val copyright: String, val url: String, val text: String)

private val LicenseEntries = listOf(
    LicenseEntry("lilacTun", "GNU GPL v3 or later", "© dtech-special", REPO_URL, GPL_NOTICE),
    LicenseEntry("sing-box / libbox", "GNU GPL v3 or later", "© SagerNet", "https://github.com/SagerNet/sing-box", GPL_NOTICE),
    LicenseEntry("Jetpack Compose, Material 3, Glance, DataStore, Lifecycle", "Apache License 2.0", "© The Android Open Source Project", "https://developer.android.com/jetpack", APACHE_NOTICE),
    LicenseEntry("OkHttp", "Apache License 2.0", "© Square, Inc.", "https://square.github.io/okhttp/", APACHE_NOTICE),
    LicenseEntry("Kotlin, kotlinx.coroutines, kotlinx.serialization", "Apache License 2.0", "© JetBrains s.r.o. and contributors", "https://kotlinlang.org/", APACHE_NOTICE),
    LicenseEntry("Google Sans Flex", "SIL Open Font License 1.1", "© Google LLC", "https://fonts.google.com/", OFL_NOTICE),
    LicenseEntry("Material Icons", "Apache License 2.0", "© Google LLC", "https://fonts.google.com/icons", APACHE_NOTICE)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    var selected by remember { mutableStateOf<LicenseEntry?>(null) }

    SubScreen(title = stringResource(R.string.about_licenses), onBack = onBack) {
        item(key = "intro") {
            Text(
                stringResource(R.string.licenses_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
        items(LicenseEntries.size, key = { LicenseEntries[it].name }) { index ->
            val entry = LicenseEntries[index]
            ExpressiveCard(onClick = { selected = entry }) {
                Column(Modifier.padding(16.dp)) {
                    Text(entry.name, style = MaterialTheme.typography.titleMedium)
                    Text(entry.license, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(entry.copyright, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    selected?.let { entry ->
        ModalBottomSheet(onDismissRequest = { selected = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(entry.name, style = MaterialTheme.typography.titleLarge)
                Text(entry.license, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(entry.copyright, style = MaterialTheme.typography.bodySmall)
                Text(
                    entry.text,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 17.sp),
                    modifier = Modifier.padding(top = 8.dp)
                )
                OutlinedButton(onClick = { uriHandler.openUri(entry.url) }, modifier = Modifier.padding(vertical = 12.dp)) {
                    Text(stringResource(R.string.about_open_source))
                }
            }
        }
    }
}
