package com.lilactun.app.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.lilactun.app.R
import com.lilactun.app.data.VpnStateRepository
import com.lilactun.app.model.Server
import com.lilactun.app.model.ServerType
import com.lilactun.app.net.ProfileParser
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddServerSheet(onDismiss: () -> Unit, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var manual by remember { mutableStateOf(false) }

    var link by remember { mutableStateOf("") }

    var type by remember { mutableStateOf(ServerType.VLESS) }
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("443") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var uuid by remember { mutableStateOf("") }
    var flow by remember { mutableStateOf("") }
    var security by remember { mutableStateOf("tls") }
    var sni by remember { mutableStateOf("") }
    var publicKey by remember { mutableStateOf("") }
    var shortId by remember { mutableStateOf("") }
    var privateKey by remember { mutableStateOf("") }
    var localAddress by remember { mutableStateOf("10.0.0.2/32") }
    var obfs by remember { mutableStateOf("") }
    var formError by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(stringResource(R.string.add_server), style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !manual, onClick = { manual = false }, label = { Text(stringResource(R.string.add_by_link)) })
                FilterChip(selected = manual, onClick = { manual = true }, label = { Text(stringResource(R.string.add_manual)) })
            }

            if (!manual) {
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it },
                    label = { Text(stringResource(R.string.add_link_hint)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        link = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    }) { Text(stringResource(R.string.paste)) }
                    Button(onClick = {
                        val servers = ProfileParser.parseContent(link)
                        scope.launch {
                            if (servers.isEmpty()) {
                                snackbar.showSnackbar(context.getString(R.string.add_link_invalid))
                            } else {
                                VpnStateRepository.addServers(servers)
                                snackbar.showSnackbar(context.getString(R.string.add_link_done, servers.size))
                                onDismiss()
                            }
                        }
                    }) { Text(stringResource(R.string.add_import)) }
                }
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ServerType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = {
                            type = t
                            security = if (t == ServerType.TROJAN || t == ServerType.HYSTERIA2) "tls" else if (t == ServerType.VLESS) "tls" else "none"
                        }, label = { Text(t.label) })
                    }
                }
                Field(stringResource(R.string.field_name), name) { name = it }
                Field(stringResource(R.string.field_host), host) { host = it }
                Field(stringResource(R.string.field_port), port, KeyboardType.Number) { port = it.filter(Char::isDigit) }

                when (type) {
                    ServerType.SOCKS5, ServerType.HTTP -> {
                        Field(stringResource(R.string.field_username), username) { username = it }
                        Field(stringResource(R.string.field_password), password, secret = true) { password = it }
                    }
                    ServerType.VLESS -> {
                        Field(stringResource(R.string.field_uuid), uuid) { uuid = it }
                        Field(stringResource(R.string.field_flow), flow) { flow = it }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("none", "tls", "reality").forEach { s ->
                                FilterChip(selected = security == s, onClick = { security = s }, label = { Text(s) })
                            }
                        }
                        if (security != "none") Field(stringResource(R.string.field_sni), sni) { sni = it }
                        if (security == "reality") {
                            Field(stringResource(R.string.field_public_key), publicKey) { publicKey = it }
                            Field(stringResource(R.string.field_short_id), shortId) { shortId = it }
                        }
                    }
                    ServerType.TROJAN -> {
                        Field(stringResource(R.string.field_password), password, secret = true) { password = it }
                        Field(stringResource(R.string.field_sni), sni) { sni = it }
                    }
                    ServerType.WIREGUARD -> {
                        Field(stringResource(R.string.field_private_key), privateKey, secret = true) { privateKey = it }
                        Field(stringResource(R.string.field_peer_key), publicKey) { publicKey = it }
                        Field(stringResource(R.string.field_local_address), localAddress) { localAddress = it }
                    }
                    ServerType.HYSTERIA2 -> {
                        Field(stringResource(R.string.field_password), password, secret = true) { password = it }
                        Field(stringResource(R.string.field_sni), sni) { sni = it }
                        Field(stringResource(R.string.field_obfs), obfs, secret = true) { obfs = it }
                    }
                }
                if (formError) {
                    Text(stringResource(R.string.add_form_error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = {
                    val p = port.toIntOrNull()
                    if (host.isBlank() || p == null || p !in 1..65535) {
                        formError = true
                    } else {
                        VpnStateRepository.addServers(
                            listOf(
                                Server(
                                    name = name.ifBlank { "${host.trim()}:$p" },
                                    type = type, host = host.trim(), port = p,
                                    username = username, password = password, uuid = uuid.trim(), flow = flow.trim(),
                                    security = security, sni = sni.trim(), publicKey = publicKey.trim(), shortId = shortId.trim(),
                                    privateKey = privateKey.trim(), localAddress = localAddress.trim(), obfsPassword = obfs
                                )
                            )
                        )
                        onDismiss()
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save)) }
            }
            androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = 16.dp))
        }
    }
}

@Composable
private fun Field(
    label: String,
    value: String,
    keyboard: KeyboardType = KeyboardType.Text,
    secret: Boolean = false,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth()
    )
}
