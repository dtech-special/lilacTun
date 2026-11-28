package com.lilactun.app.net

import android.util.Base64
import com.lilactun.app.BuildConfig
import com.lilactun.app.data.VpnStateRepository
import com.lilactun.app.model.Server
import com.lilactun.app.model.Subscription
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit

object SubscriptionManager {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Загружает подписку, заменяет её серверы в репозитории и обновляет метаданные. */
    suspend fun refresh(sub: Subscription): Result<Subscription> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder().url(sub.url)
                .header("User-Agent", "lilacTun/${BuildConfig.VERSION_NAME}")
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body?.string().orEmpty()
                val servers = ProfileParser.parseContent(body)
                if (servers.isEmpty()) error("empty")
                val info = parseUserInfo(resp.header("subscription-userinfo"))
                val title = decodeTitle(resp.header("profile-title"))
                    ?: sub.name.takeIf { it.isNotBlank() }
                    ?: runCatching { URI(sub.url).host }.getOrNull() ?: sub.url
                val fresh = servers.map { it.withStableId(sub.id) }
                VpnStateRepository.replaceSubscriptionServers(sub.id, fresh)
                val updated = sub.copy(
                    name = title,
                    lastUpdate = System.currentTimeMillis(),
                    upload = info["upload"] ?: 0L,
                    download = info["download"] ?: 0L,
                    total = info["total"] ?: 0L,
                    expire = info["expire"] ?: 0L,
                    serverCount = fresh.size
                )
                VpnStateRepository.updateSubscription(updated)
                updated
            }
        }
    }

    /** Возвращает число успешно обновлённых подписок. */
    suspend fun refreshAll(): Int {
        var ok = 0
        for (sub in VpnStateRepository.subscriptions.value) {
            if (refresh(sub).isSuccess) ok++
        }
        return ok
    }

    private fun Server.withStableId(subId: String): Server {
        val key = "$subId|${type.name}|$host|$port|$name"
        return copy(id = UUID.nameUUIDFromBytes(key.toByteArray()).toString(), subscriptionId = subId)
    }

    private fun parseUserInfo(header: String?): Map<String, Long> {
        if (header.isNullOrBlank()) return emptyMap()
        return header.split(";").mapNotNull {
            val parts = it.trim().split("=", limit = 2)
            if (parts.size != 2) null else parts[0].trim().lowercase() to (parts[1].trim().toDoubleOrNull()?.toLong() ?: return@mapNotNull null)
        }.toMap()
    }

    private fun decodeTitle(header: String?): String? {
        if (header.isNullOrBlank()) return null
        if (header.startsWith("base64:")) {
            return runCatching { String(Base64.decode(header.removePrefix("base64:"), Base64.DEFAULT), Charsets.UTF_8) }.getOrNull()
        }
        return header
    }
}
