package com.lilactun.app.model

import com.lilactun.app.R
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class ServerType(val label: String) {
    SOCKS5("SOCKS5"),
    HTTP("HTTP"),
    VLESS("VLESS"),
    TROJAN("Trojan"),
    WIREGUARD("WireGuard"),
    HYSTERIA2("Hysteria2");

    val isUdp: Boolean get() = this == WIREGUARD || this == HYSTERIA2
}

@Serializable
data class Server(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: ServerType,
    val host: String,
    val port: Int,
    val username: String = "",
    val password: String = "",
    val uuid: String = "",
    val flow: String = "",
    /** none | tls | reality */
    val security: String = "none",
    val sni: String = "",
    val fingerprint: String = "chrome",
    /** Reality public key либо публичный ключ пира WireGuard */
    val publicKey: String = "",
    val shortId: String = "",
    /** tcp | ws | grpc | httpupgrade */
    val transport: String = "tcp",
    val path: String = "",
    val hostHeader: String = "",
    val allowInsecure: Boolean = false,
    val privateKey: String = "",
    val localAddress: String = "10.0.0.2/32",
    val preSharedKey: String = "",
    val obfsPassword: String = "",
    val subscriptionId: String? = null
)

@Serializable
data class Subscription(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val name: String,
    val lastUpdate: Long = 0L,
    val upload: Long = 0L,
    val download: Long = 0L,
    val total: Long = 0L,
    /** Unix-время окончания в секундах, 0 — не указано */
    val expire: Long = 0L,
    val serverCount: Int = 0
)

enum class ConnectionState { DISCONNECTED, CONNECTING, CONNECTED }

@Serializable
enum class SplitMode(val labelRes: Int) {
    ALL(R.string.split_all),
    INCLUDE(R.string.split_include),
    EXCLUDE(R.string.split_exclude)
}

@Serializable
enum class DnsMode(val labelRes: Int) {
    SYSTEM(R.string.dns_system),
    DOH(R.string.dns_doh),
    CUSTOM(R.string.dns_custom)
}

@Serializable
enum class AccentPalette(val labelRes: Int) {
    LILAC(R.string.palette_lilac),
    OCHRE(R.string.palette_ochre),
    CURRANT(R.string.palette_currant),
    SAGE(R.string.palette_sage),
    LAGOON(R.string.palette_lagoon)
}

@Serializable
enum class AppIconVariant(
    val aliasName: String,
    val labelRes: Int,
    val background: Long,
    val foregroundRes: Int
) {
    LILAC("IconLilac", R.string.icon_lilac, 0xFFC4B5FD, R.drawable.ic_fg_lilac),
    DARK("IconDark", R.string.icon_dark, 0xFF121117, R.drawable.ic_fg_dark),
    PASTEL("IconPastel", R.string.icon_pastel, 0xFFF3E8FF, R.drawable.ic_fg_pastel)
}

@Serializable
data class AppSettings(
    val splitMode: SplitMode = SplitMode.ALL,
    val splitApps: Set<String> = emptySet(),
    val dnsMode: DnsMode = DnsMode.DOH,
    val dohUrl: String = "https://1.1.1.1/dns-query",
    val customDns: String = "",
    val mtu: Int = 1500,
    val bypassLan: Boolean = true,
    val ipv6: Boolean = false,
    val autoUpdate: Boolean = true,
    val updateIntervalHours: Int = 24,
    val dynamicColor: Boolean = false,
    val palette: AccentPalette = AccentPalette.LILAC,
    val iconVariant: AppIconVariant = AppIconVariant.LILAC
)
