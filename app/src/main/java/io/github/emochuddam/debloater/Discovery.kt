package io.github.emochuddam.debloater

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.NetworkInterface
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

@Suppress("DEPRECATION")
internal suspend fun discoverLocalPort(context: Context): Int? = withTimeoutOrNull(4500) {
    suspendCancellableCoroutine { continuation ->
        val manager = context.getSystemService(NsdManager::class.java)
        val resolving = AtomicBoolean()
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStartDiscoveryFailed(type: String, code: Int) {
                if (continuation.isActive) continuation.resume(null)
            }
            override fun onStopDiscoveryFailed(type: String, code: Int) = Unit
            override fun onServiceLost(service: NsdServiceInfo) = Unit
            override fun onServiceFound(service: NsdServiceInfo) {
                if (!continuation.isActive || !resolving.compareAndSet(false, true)) return
                val listenerForStop = this
                manager.resolveService(service, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo, code: Int) { resolving.set(false) }
                    override fun onServiceResolved(info: NsdServiceInfo) {
                        resolving.set(false)
                        val host = info.host ?: return
                        if (runCatching { NetworkInterface.getByInetAddress(host) != null }.getOrDefault(false)
                            && info.port in 1024..65535 && continuation.isActive) {
                            continuation.resume(info.port)
                            runCatching { manager.stopServiceDiscovery(listenerForStop) }
                        }
                    }
                })
            }
        }
        continuation.invokeOnCancellation { runCatching { manager.stopServiceDiscovery(listener) } }
        manager.discoverServices("_adb-tls-connect._tcp.", NsdManager.PROTOCOL_DNS_SD, listener)
    }
}
