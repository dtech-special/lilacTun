package com.lilactun.app.vpn

import com.lilactun.app.model.AppSettings
import com.lilactun.app.model.DnsMode
import com.lilactun.app.model.Server
import com.lilactun.app.model.ServerType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Строит JSON-конфиг sing-box (tun-инбаунд, платформенный openTun) из профиля и настроек. */
object SingBoxConfigGenerator {
    const val TUN_ADDRESS_V4 = "172.19.0.1/30"
    const val TUN_ADDRESS_V6 = "fdfe:dcba:9876::1/126"
    const val TUN_DNS = "172.19.0.2"

    private val encoder = Json { prettyPrint = false }
    private val ipLiteral = Regex("^[0-9.]+$|^[0-9a-fA-F:]+$")

    fun generate(server: Server, s: AppSettings): String {
        val config = buildJsonObject {
            putJsonObject("log") { put("level", "warn"); put("timestamp", true) }
            put("dns", dns(server, s))
            putJsonArray("inbounds") { add(tun(s)) }
            putJsonArray("outbounds") {
                add(proxy(server))
                add(buildJsonObject { put("type", "direct"); put("tag", "direct") })
                add(buildJsonObject { put("type", "dns"); put("tag", "dns-out") })
            }
            put("route", route(s))
        }
        return encoder.encodeToString(JsonObject.serializer(), config)
    }

    private fun tun(s: AppSettings) = buildJsonObject {
        put("type", "tun")
        put("tag", "tun-in")
        put("mtu", s.mtu)
        putJsonArray("address") {
            add(JsonPrimitive(TUN_ADDRESS_V4))
            if (s.ipv6) add(JsonPrimitive(TUN_ADDRESS_V6))
        }
        put("auto_route", true)
        put("strict_route", false)
        put("stack", "mixed")
        put("sniff", true)
        put("sniff_override_destination", false)
    }

    private fun dns(server: Server, s: AppSettings): JsonObject {
        val remote = when (s.dnsMode) {
            DnsMode.SYSTEM -> "local"
            DnsMode.DOH -> s.dohUrl.ifBlank { "https://1.1.1.1/dns-query" }
            DnsMode.CUSTOM -> s.customDns.ifBlank { "1.1.1.1" }
        }
        return buildJsonObject {
            putJsonArray("servers") {
                add(buildJsonObject {
                    put("tag", "dns-remote")
                    put("address", remote)
                    if (remote != "local") {
                        put("address_resolver", "dns-local")
                        put("detour", "proxy")
                    }
                })
                add(buildJsonObject { put("tag", "dns-local"); put("address", "local") })
            }
            putJsonArray("rules") {
                if (!ipLiteral.matches(server.host)) {
                    add(buildJsonObject {
                        putJsonArray("domain") { add(JsonPrimitive(server.host)) }
                        put("server", "dns-local")
                    })
                }
            }
            put("final", "dns-remote")
            put("strategy", if (s.ipv6) "prefer_ipv4" else "ipv4_only")
        }
    }

    private fun route(s: AppSettings) = buildJsonObject {
        put("auto_detect_interface", true)
        put("final", "proxy")
        putJsonArray("rules") {
            add(buildJsonObject { put("protocol", "dns"); put("outbound", "dns-out") })
            if (s.bypassLan) {
                add(buildJsonObject { put("ip_is_private", true); put("outbound", "direct") })
            }
        }
    }

    private fun proxy(server: Server): JsonObject = buildJsonObject {
        put("tag", "proxy")
        put("server", server.host)
        put("server_port", server.port)
        when (server.type) {
            ServerType.SOCKS5 -> {
                put("type", "socks")
                put("version", "5")
                if (server.username.isNotEmpty()) put("username", server.username)
                if (server.password.isNotEmpty()) put("password", server.password)
            }
            ServerType.HTTP -> {
                put("type", "http")
                if (server.username.isNotEmpty()) put("username", server.username)
                if (server.password.isNotEmpty()) put("password", server.password)
                tls(server, force = false, utls = false)?.let { put("tls", it) }
            }
            ServerType.VLESS -> {
                put("type", "vless")
                put("uuid", server.uuid)
                if (server.flow.isNotEmpty()) put("flow", server.flow)
                put("packet_encoding", "xudp")
                tls(server, force = false, utls = true)?.let { put("tls", it) }
                transport(server)?.let { put("transport", it) }
            }
            ServerType.TROJAN -> {
                put("type", "trojan")
                put("password", server.password)
                tls(server, force = true, utls = true)?.let { put("tls", it) }
                transport(server)?.let { put("transport", it) }
            }
            ServerType.WIREGUARD -> {
                put("type", "wireguard")
                putJsonArray("local_address") {
                    server.localAddress.split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .forEach { add(JsonPrimitive(it)) }
                }
                put("private_key", server.privateKey)
                put("peer_public_key", server.publicKey)
                if (server.preSharedKey.isNotEmpty()) put("pre_shared_key", server.preSharedKey)
                put("mtu", 1280)
            }
            ServerType.HYSTERIA2 -> {
                put("type", "hysteria2")
                put("password", server.password)
                tls(server, force = true, utls = false)?.let { put("tls", it) }
                if (server.obfsPassword.isNotEmpty()) {
                    putJsonObject("obfs") { put("type", "salamander"); put("password", server.obfsPassword) }
                }
            }
        }
    }

    private fun tls(server: Server, force: Boolean, utls: Boolean): JsonObject? {
        if (server.security == "none" && !force) return null
        return buildJsonObject {
            put("enabled", true)
            val name = server.sni.ifEmpty { server.hostHeader.ifEmpty { server.host } }
            put("server_name", name)
            if (server.allowInsecure) put("insecure", true)
            if (utls) {
                putJsonObject("utls") { put("enabled", true); put("fingerprint", server.fingerprint.ifEmpty { "chrome" }) }
            }
            if (server.security == "reality") {
                putJsonObject("reality") {
                    put("enabled", true)
                    put("public_key", server.publicKey)
                    put("short_id", server.shortId)
                }
            }
        }
    }

    private fun transport(server: Server): JsonObject? = when (server.transport) {
        "ws" -> buildJsonObject {
            put("type", "ws")
            put("path", server.path.ifEmpty { "/" })
            if (server.hostHeader.isNotEmpty()) putJsonObject("headers") { put("Host", server.hostHeader) }
        }
        "grpc" -> buildJsonObject { put("type", "grpc"); put("service_name", server.path) }
        "httpupgrade" -> buildJsonObject {
            put("type", "httpupgrade")
            put("path", server.path.ifEmpty { "/" })
            if (server.hostHeader.isNotEmpty()) put("host", server.hostHeader)
        }
        else -> null
    }
}
