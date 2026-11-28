package com.lilactun.app.net

import android.net.Uri
import android.util.Base64
import com.lilactun.app.model.Server
import com.lilactun.app.model.ServerType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** Разбор одиночных ссылок и содержимого подписок (текст / Base64 / JSON). */
object ProfileParser {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseContent(raw: String): List<Server> {
        val text = raw.trim().removePrefix("\uFEFF")
        if (text.isEmpty()) return emptyList()
        if (text.startsWith("{") || text.startsWith("[")) {
            return runCatching { parseJson(json.parseToJsonElement(text)) }.getOrDefault(emptyList())
        }
        val plain = parseLines(text)
        if (plain.isNotEmpty()) return plain
        val decoded = decodeBase64(text) ?: return emptyList()
        val dt = decoded.trim()
        return if (dt.startsWith("{") || dt.startsWith("[")) {
            runCatching { parseJson(json.parseToJsonElement(dt)) }.getOrDefault(emptyList())
        } else parseLines(dt)
    }

    private fun parseLines(text: String): List<Server> =
        text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { parseLink(it) }.toList()

    private fun decodeBase64(s: String): String? {
        val cleaned = s.filterNot { it.isWhitespace() }
        for (flags in intArrayOf(Base64.DEFAULT, Base64.URL_SAFE)) {
            val r = runCatching { String(Base64.decode(cleaned, flags or Base64.NO_WRAP), Charsets.UTF_8) }.getOrNull()
            if (r != null && r.contains("://") || r != null && (r.trim().startsWith("{") || r.trim().startsWith("["))) return r
        }
        return null
    }

    fun parseLink(link: String): Server? = runCatching { parseLinkUnsafe(link.trim()) }.getOrNull()

    private fun parseLinkUnsafe(link: String): Server? {
        val scheme = link.substringBefore("://", "").lowercase()
        if (scheme.isEmpty()) return null
        val uri = Uri.parse(link)
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        val port = uri.port.takeIf { it in 1..65535 } ?: return null
        val name = uri.fragment?.takeIf { it.isNotBlank() } ?: "$host:$port"
        val userInfo = uri.userInfo.orEmpty()
        fun q(vararg keys: String): String = keys.firstNotNullOfOrNull { uri.getQueryParameter(it)?.takeIf { v -> v.isNotEmpty() } }.orEmpty()

        return when (scheme) {
            "vless" -> Server(
                name = name, type = ServerType.VLESS, host = host, port = port, uuid = userInfo,
                flow = q("flow"), security = q("security").ifEmpty { "none" },
                sni = q("sni", "peer"), fingerprint = q("fp").ifEmpty { "chrome" },
                publicKey = q("pbk"), shortId = q("sid"),
                transport = q("type").ifEmpty { "tcp" }, path = q("path", "serviceName"), hostHeader = q("host"),
                allowInsecure = q("allowInsecure", "insecure") == "1"
            )
            "trojan" -> Server(
                name = name, type = ServerType.TROJAN, host = host, port = port, password = userInfo,
                security = q("security").ifEmpty { "tls" }, sni = q("sni", "peer"),
                fingerprint = q("fp").ifEmpty { "chrome" },
                transport = q("type").ifEmpty { "tcp" }, path = q("path", "serviceName"), hostHeader = q("host"),
                allowInsecure = q("allowInsecure", "insecure") == "1"
            )
            "hysteria2", "hy2" -> Server(
                name = name, type = ServerType.HYSTERIA2, host = host, port = port, password = userInfo,
                security = "tls", sni = q("sni"), allowInsecure = q("insecure") == "1",
                obfsPassword = q("obfs-password")
            )
            "socks", "socks5" -> Server(
                name = name, type = ServerType.SOCKS5, host = host, port = port,
                username = userInfo.substringBefore(":", userInfo).takeIf { userInfo.isNotEmpty() }.orEmpty(),
                password = if (userInfo.contains(":")) userInfo.substringAfter(":") else ""
            )
            "http" -> Server(
                name = name, type = ServerType.HTTP, host = host, port = port,
                username = userInfo.substringBefore(":", userInfo).takeIf { userInfo.isNotEmpty() }.orEmpty(),
                password = if (userInfo.contains(":")) userInfo.substringAfter(":") else ""
            )
            "wireguard", "wg" -> Server(
                name = name, type = ServerType.WIREGUARD, host = host, port = port,
                privateKey = userInfo, publicKey = q("publickey", "public_key"),
                localAddress = q("address", "ip").ifEmpty { "10.0.0.2/32" },
                preSharedKey = q("presharedkey", "psk")
            )
            else -> null
        }
    }

    private fun parseJson(el: JsonElement): List<Server> = when (el) {
        is JsonArray -> el.mapNotNull { runCatching { fromJsonObject(it.jsonObject) }.getOrNull() }
        is JsonObject -> {
            val list = (el["outbounds"] ?: el["servers"]) as? JsonArray
            list?.mapNotNull { runCatching { fromJsonObject(it.jsonObject) }.getOrNull() } ?: listOfNotNull(runCatching { fromJsonObject(el) }.getOrNull())
        }
        else -> emptyList()
    }

    private fun JsonObject.str(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    private fun fromJsonObject(o: JsonObject): Server? {
        if (o.containsKey("host") && o.containsKey("type")) {
            return json.decodeFromJsonElement(Server.serializer(), o)
        }
        val type = when (o.str("type")) {
            "vless" -> ServerType.VLESS
            "trojan" -> ServerType.TROJAN
            "socks" -> ServerType.SOCKS5
            "http" -> ServerType.HTTP
            "wireguard" -> ServerType.WIREGUARD
            "hysteria2" -> ServerType.HYSTERIA2
            else -> return null
        }
        val host = o.str("server").ifEmpty { return null }
        val port = (o["server_port"] as? JsonPrimitive)?.intOrNull ?: return null
        val tls = o.obj("tls")
        val reality = tls?.obj("reality")
        val security = when {
            reality != null && (reality["enabled"] as? JsonPrimitive)?.booleanOrNull == true -> "reality"
            tls != null && (tls["enabled"] as? JsonPrimitive)?.booleanOrNull != false -> "tls"
            else -> "none"
        }
        val transport = o.obj("transport")
        val local = o["local_address"]
        val localAddr = when (local) {
            is JsonArray -> (local.firstOrNull() as? JsonPrimitive)?.contentOrNull
            is JsonPrimitive -> local.contentOrNull
            else -> null
        }
        return Server(
            name = o.str("tag").ifEmpty { "$host:$port" }, type = type, host = host, port = port,
            username = o.str("username"), password = o.str("password"), uuid = o.str("uuid"), flow = o.str("flow"),
            security = security, sni = tls?.str("server_name").orEmpty(),
            fingerprint = tls?.obj("utls")?.str("fingerprint")?.ifEmpty { "chrome" } ?: "chrome",
            publicKey = reality?.str("public_key") ?: o.str("peer_public_key"),
            shortId = reality?.str("short_id").orEmpty(),
            transport = transport?.str("type")?.ifEmpty { "tcp" } ?: "tcp",
            path = transport?.str("path").orEmpty().ifEmpty { transport?.str("service_name").orEmpty() },
            hostHeader = transport?.obj("headers")?.str("Host").orEmpty(),
            allowInsecure = (tls?.get("insecure") as? JsonPrimitive)?.booleanOrNull == true,
            privateKey = o.str("private_key"), localAddress = localAddr ?: "10.0.0.2/32",
            preSharedKey = o.str("pre_shared_key"),
            obfsPassword = o.obj("obfs")?.str("password").orEmpty()
        )
    }
}
