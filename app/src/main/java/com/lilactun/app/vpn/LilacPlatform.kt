package com.lilactun.app.vpn

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.LinkProperties
import android.net.VpnService
import android.os.Process
import android.util.Log
import com.lilactun.app.data.VpnStateRepository
import com.lilactun.app.model.SplitMode
import io.nekohasekai.libbox.InterfaceUpdateListener
import io.nekohasekai.libbox.Libbox
import io.nekohasekai.libbox.NetworkInterfaceIterator
import io.nekohasekai.libbox.PlatformInterface
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.TunOptions
import io.nekohasekai.libbox.WIFIState
import java.net.InetSocketAddress
import java.net.NetworkInterface
import io.nekohasekai.libbox.NetworkInterface as LibboxInterface

/** Реализация PlatformInterface ядра: TUN, защита сокетов, мониторинг сети. */
class LilacPlatform(private val service: LilacVpnService) : PlatformInterface {
    private val cm = service.getSystemService(ConnectivityManager::class.java)
    private var callback: ConnectivityManager.NetworkCallback? = null

    override fun usePlatformAutoDetectInterfaceControl(): Boolean = true

    override fun autoDetectInterfaceControl(fd: Int) {
        if (!service.protect(fd)) error("android: protect failed for fd=$fd")
    }

    override fun openTun(options: TunOptions): Int {
        if (VpnService.prepare(service) != null) error("android: missing VPN permission")
        val settings = VpnStateRepository.settings.value
        val builder = service.Builder()
            .setSession("lilacTun")
            .setMtu(options.mtu)

        val v4 = options.inet4Address
        while (v4.hasNext()) {
            val p = v4.next()
            builder.addAddress(p.address(), p.prefix())
        }
        builder.addRoute("0.0.0.0", 0)
        builder.addDnsServer(SingBoxConfigGenerator.TUN_DNS)

        if (settings.ipv6) {
            val v6 = options.inet6Address
            while (v6.hasNext()) {
                val p = v6.next()
                builder.addAddress(p.address(), p.prefix())
            }
            builder.addRoute("::", 0)
        }

        when (settings.splitMode) {
            SplitMode.ALL -> Unit
            SplitMode.INCLUDE -> {
                var added = 0
                for (pkg in settings.splitApps) {
                    try { builder.addAllowedApplication(pkg); added++ } catch (_: Exception) { }
                }
                // Пустой список «только выбранные» не должен превращаться в «все приложения».
                if (added == 0) builder.addAllowedApplication(service.packageName)
            }
            SplitMode.EXCLUDE -> for (pkg in settings.splitApps) {
                try { builder.addDisallowedApplication(pkg) } catch (_: Exception) { }
            }
        }
        builder.setMetered(false)
        val pfd = builder.establish() ?: error("android: VPN revoked or not prepared")
        return pfd.detachFd()
    }

    override fun usePlatformDefaultInterfaceMonitor(): Boolean = true

    override fun startDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = report(network, listener)
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = report(network, listener)
            override fun onLost(network: Network) {
                service.setUnderlyingNetworks(null)
                listener.updateDefaultInterface("", -1)
            }
        }
        callback = cb
        cm.registerDefaultNetworkCallback(cb)
    }

    private fun report(network: Network, listener: InterfaceUpdateListener) {
        val name = cm.getLinkProperties(network)?.interfaceName ?: return
        val index = runCatching { NetworkInterface.getByName(name)?.index }.getOrNull() ?: return
        service.setUnderlyingNetworks(arrayOf(network))
        listener.updateDefaultInterface(name, index)
    }

    override fun closeDefaultInterfaceMonitor(listener: InterfaceUpdateListener) {
        callback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        callback = null
    }

    fun shutdown() {
        callback?.let { runCatching { cm.unregisterNetworkCallback(it) } }
        callback = null
    }

    override fun usePlatformInterfaceGetter(): Boolean = true

    override fun getInterfaces(): NetworkInterfaceIterator {
        val javaInterfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        val result = ArrayList<LibboxInterface>()
        for (network in cm.allNetworks) {
            val lp = cm.getLinkProperties(network) ?: continue
            val caps = cm.getNetworkCapabilities(network) ?: continue
            val ifc = javaInterfaces.find { it.name == lp.interfaceName } ?: continue
            result.add(LibboxInterface().apply {
                name = ifc.name
                index = ifc.index
                mtu = runCatching { ifc.mtu }.getOrDefault(1500)
                type = when {
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> Libbox.InterfaceTypeWIFI
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Libbox.InterfaceTypeCellular
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Libbox.InterfaceTypeEthernet
                    else -> Libbox.InterfaceTypeOther
                }
                dnsServer = StringArray(lp.dnsServers.mapNotNull { it.hostAddress }.iterator())
                addresses = StringArray(ifc.interfaceAddresses.map { "${it.address.hostAddress?.substringBefore('%')}/${it.networkPrefixLength}" }.iterator())
                var f = 0
                if (ifc.isUp) f = f or 1
                if (ifc.supportsMulticast()) f = f or 16
                if (ifc.isLoopback) f = f or 4
                if (ifc.isPointToPoint) f = f or 8
                flags = f
                metered = !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            })
        }
        return InterfaceArray(result.iterator())
    }

    override fun underNetworkExtension(): Boolean = false
    override fun includeAllNetworks(): Boolean = false
    override fun clearDNSCache() {}
    override fun readWIFIState(): WIFIState? = null
    override fun useProcFS(): Boolean = false

    override fun findConnectionOwner(
        ipProtocol: Int, sourceAddress: String, sourcePort: Int,
        destinationAddress: String, destinationPort: Int
    ): Int {
        val uid = cm.getConnectionOwnerUid(
            ipProtocol,
            InetSocketAddress(sourceAddress, sourcePort),
            InetSocketAddress(destinationAddress, destinationPort)
        )
        if (uid == Process.INVALID_UID) error("android: connection owner not found")
        return uid
    }

    override fun packageNameByUid(uid: Int): String =
        service.packageManager.getPackagesForUid(uid)?.firstOrNull() ?: error("android: package not found")

    override fun uidByPackageName(packageName: String): Int =
        service.packageManager.getPackageUid(packageName, 0)

    override fun writeLog(message: String) {
        Log.d("lilacTun/core", message)
    }

    private class StringArray(private val iterator: Iterator<String>) : StringIterator {
        override fun len(): Int = 0
        override fun hasNext(): Boolean = iterator.hasNext()
        override fun next(): String = iterator.next()
    }

    private class InterfaceArray(private val iterator: Iterator<LibboxInterface>) : NetworkInterfaceIterator {
        override fun hasNext(): Boolean = iterator.hasNext()
        override fun next(): LibboxInterface = iterator.next()
    }
}
