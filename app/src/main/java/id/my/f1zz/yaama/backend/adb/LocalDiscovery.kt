package id.my.f1zz.yaama.backend.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap

internal enum class AdbService(val type: String) {
    PAIR("_adb-tls-pairing._tcp"), CONNECT("_adb-tls-connect._tcp")
}

// Never use the advertised address as a connection destination. Other phones may
// publish the same service on this network. All client sockets stay on loopback.
internal fun localPort(
    port: Int,
    hosts: List<InetAddress>,
    inUse: (Int) -> Boolean,
    local: (InetAddress) -> Boolean
): Int? = port.takeIf {
    validPort(it) && hosts.any { host -> !host.isAnyLocalAddress && local(host) } && inUse(it)
}

// A phone can advertise several old ports after debugging restarts. Check only
// an advertised local port without listening or consuming an ADB pairing attempt.
private fun occupied(port: Int): Boolean = runCatching {
    val socket = Os.socket(OsConstants.AF_INET, OsConstants.SOCK_STREAM, 0)
    try {
        Os.bind(socket, InetAddress.getByName("127.0.0.1"), port)
        false
    } catch (error: ErrnoException) {
        error.errno == OsConstants.EADDRINUSE
    } finally {
        Os.close(socket)
    }
}.getOrDefault(false)

@Suppress("DEPRECATION") // resolveService is the common API across Android 13+.
internal fun discover(context: Context, service: AdbService) = callbackFlow<Int?> {
    val nsd = checkNotNull(context.getSystemService(NsdManager::class.java))
    val resolving = ConcurrentHashMap<String, NsdServiceInfo>()
    var selected: String? = null
    val listener = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(type: String) = Unit
        override fun onDiscoveryStopped(type: String) { close() }
        override fun onStartDiscoveryFailed(type: String, error: Int) { close() }
        override fun onStopDiscoveryFailed(type: String, error: Int) { close() }

        override fun onServiceLost(info: NsdServiceInfo) {
            resolving.remove(info.serviceName)
            if (selected == info.serviceName) {
                selected = null
                trySend(null)
            }
        }

        override fun onServiceFound(info: NsdServiceInfo) {
            val name = info.serviceName
            if (resolving.putIfAbsent(name, info) != null) return
            val resolver = object : NsdManager.ResolveListener {
                override fun onResolveFailed(item: NsdServiceInfo, error: Int) {
                    resolving.remove(name, info)
                }

                override fun onServiceResolved(item: NsdServiceInfo) {
                    if (resolving[name] !== info) return
                    val hosts = if (Build.VERSION.SDK_INT >= 34) item.hostAddresses else listOfNotNull(item.host)
                    val port = localPort(item.port, hosts, ::occupied) { address ->
                        runCatching { NetworkInterface.getByInetAddress(address) != null }.getOrDefault(false)
                    } ?: return
                    selected = name
                    trySend(port)
                }
            }
            runCatching { nsd.resolveService(info, resolver) }.onFailure { resolving.remove(name, info) }
        }
    }
    nsd.discoverServices(service.type, NsdManager.PROTOCOL_DNS_SD, listener)
    awaitClose {
        resolving.clear()
        runCatching { nsd.stopServiceDiscovery(listener) }
    }
}.distinctUntilChanged()
