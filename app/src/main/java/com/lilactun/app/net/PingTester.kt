package com.lilactun.app.net

import com.lilactun.app.data.VpnStateRepository
import com.lilactun.app.model.ConnectionState
import com.lilactun.app.model.Server
import com.lilactun.app.vpn.LilacVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

object PingTester {
    private const val PROBE_URL = "https://www.gstatic.com/generate_204"
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    /** Реальное время TCP-рукопожатия до сервера (сокет защищён от туннеля). -1 таймаут, -2 UDP. */
    suspend fun tcpPing(server: Server): Int = withContext(Dispatchers.IO) {
        if (server.type.isUdp) return@withContext -2
        runCatching {
            Socket().use { socket ->
                LilacVpnService.protectSocket(socket)
                val start = System.nanoTime()
                socket.connect(InetSocketAddress(server.host, server.port), 4000)
                ((System.nanoTime() - start) / 1_000_000).toInt().coerceAtLeast(1)
            }
        }.getOrDefault(-1)
    }

    /** HTTP-задержка сквозь активный туннель (generate_204). */
    suspend fun httpPing(): Int = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.nanoTime()
            client.newCall(Request.Builder().url(PROBE_URL).head().build()).execute().use { }
            ((System.nanoTime() - start) / 1_000_000).toInt().coerceAtLeast(1)
        }.getOrDefault(-1)
    }

    suspend fun pingAll() {
        val servers = VpnStateRepository.servers.value
        val gate = Semaphore(8)
        coroutineScope {
            servers.map { s ->
                async { gate.withPermit { VpnStateRepository.setPing(s.id, tcpPing(s)) } }
            }.awaitAll()
        }
        if (VpnStateRepository.connection.value == ConnectionState.CONNECTED) {
            VpnStateRepository.setHttpPing(httpPing())
        }
    }
}
