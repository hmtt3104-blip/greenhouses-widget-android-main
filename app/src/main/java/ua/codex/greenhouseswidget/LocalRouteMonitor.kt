package ua.codex.greenhouseswidget

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONObject
import java.util.concurrent.Executors

internal class LocalRouteMonitor(
    context: Context,
    private val onSnapshot: (JSONObject) -> Unit,
    private val onUnavailable: () -> Unit,
) {
    private val context = context.applicationContext
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val tick = Runnable { probe() }
    private var active = false
    private var busy = false
    private var generation = 0
    private var misses = 0
    private var registered = false
    private var verifiedAtMs = 0L
    private var verified: Network? = null

    val network: Network?
        get() = verified?.takeIf { SystemClock.elapsedRealtime() - verifiedAtMs <= 17_000L }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onLinkPropertiesChanged(network: Network, properties: android.net.LinkProperties) {
            main.post { probeNow() }
        }

        override fun onLost(network: Network) {
            main.post {
                if (network == verified) {
                    verified = null
                    generation++
                    if (active) onUnavailable()
                }
                probeNow()
            }
        }
    }

    fun start() {
        if (active) return
        active = true
        if (!registered) {
            registered = runCatching {
                requireNotNull(manager).registerNetworkCallback(
                    NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(),
                    networkCallback,
                )
            }.isSuccess
        }
        probeNow()
    }

    fun stop() {
        active = false
        generation++
        verified = null
        main.removeCallbacks(tick)
        if (registered) manager?.unregisterNetworkCallback(networkCallback)
        registered = false
    }

    fun close() {
        stop()
        worker.shutdownNow()
    }

    fun probeNow() {
        main.removeCallbacks(tick)
        if (active) probe()
    }

    private fun probe() {
        if (!active || busy) return
        val attempt = generation
        busy = true
        worker.execute {
            val wifi = runCatching { LocalClimateApi.wifiNetwork(context) }.getOrNull()
            val payload = wifi?.let { runCatching { LocalClimateApi.snapshot(context, it) }.getOrNull() }
            main.post {
                busy = false
                if (!active) return@post
                if (attempt != generation) {
                    probeNow()
                    return@post
                }
                if (wifi != null && payload != null) {
                    verified = wifi
                    verifiedAtMs = SystemClock.elapsedRealtime()
                    misses = 0
                    onSnapshot(payload)
                } else {
                    misses++
                    if (wifi == null || misses >= 2) {
                        verified = null
                        onUnavailable()
                    }
                }
                main.removeCallbacks(tick)
                main.postDelayed(tick, if (network != null) 5_000L else 60_000L)
            }
        }
    }
}
