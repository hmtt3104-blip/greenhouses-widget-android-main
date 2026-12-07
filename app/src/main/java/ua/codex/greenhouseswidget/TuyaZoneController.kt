package ua.codex.greenhouseswidget

import android.content.Context
import android.net.Network
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

internal class TuyaZoneController(
    context: Context,
    private val localNetwork: () -> Network?,
    private val cloudReady: () -> Boolean,
    private val render: () -> Unit,
) {
    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val tick = Runnable { refresh() }
    private var active = false
    private var fetching = false
    private var closed = false
    private var unconfirmedCycle: CycleReadback? = null

    private data class CycleReadback(val alias: String, val slot: Int, val cycle: TuyaCycle, val sentAtMs: Long)

    var snapshot: TuyaSnapshot? = null
        private set
    var working = false
        private set
    var message: String? = null
        private set

    fun start() {
        if (active) return
        active = true
        refresh()
    }

    fun stop() {
        active = false
        handler.removeCallbacks(tick)
    }

    fun close() {
        stop()
        closed = true
        io.shutdown()
    }

    fun refresh() {
        if (!active || fetching || working) return
        handler.removeCallbacks(tick)
        fetching = true
        val network = localNetwork()
        val canUseCloud = cloudReady()
        io.execute {
            val local = network?.let { runCatching { TuyaAccess.localSnapshot(app, it) }.getOrNull() }
            val remote = if (local == null && canUseCloud) {
                runCatching { TuyaAccess.cloudSnapshot(app) }.getOrNull()
            } else null
            handler.post {
                fetching = false
                if (!active || closed) return@post
                val fresh = local ?: remote
                snapshot = fresh ?: snapshot?.copy(updatedAtMs = 0)
                if (fresh == null && message == null) {
                    message = if (LocalPairing.load(app) == null) "Сполучіть телефон із Raspberry у вкладці «Ще»"
                    else "Дані Туя зараз недоступні"
                } else if (fresh != null && !working &&
                    (message == "Дані Туя зараз недоступні" || message == "Сполучіть телефон із Raspberry у вкладці «Ще»")) {
                    message = null
                }
                reconcileCycle(fresh)
                render()
                handler.postDelayed(tick, 5_000L)
            }
        }
    }

    fun send(device: TuyaDevice, action: String, params: Map<String, Any?>) {
        val state = snapshot ?: return
        val current = state.devices.firstOrNull { it.alias == device.alias } ?: return
        val network = localNetwork()
        val needsLocal = state.route == TuyaRoute.LOCAL
        if (working || !state.isLive() || !current.isLive() || state.readOnly) return
        if ((needsLocal && network == null) || (!needsLocal && !cloudReady())) {
            message = "Маршрут змінився. Оновлюємо стан розетки."
            refresh()
            return
        }
        val command = TuyaAccess.command(device.alias, action, params)
        val cycleReadback = if (action == "cycle_set") buildCycleReadback(device.alias, params) else null
        unconfirmedCycle = null
        working = true
        message = "Очікуємо підтвердження розетки"
        render()
        io.execute {
            val result = runCatching {
                if (needsLocal) TuyaAccess.sendLocal(app, requireNotNull(network), command)
                else TuyaAccess.sendCloud(app, command)
            }.getOrNull()
            handler.post {
                working = false
                if (closed) return@post
                message = result?.detail ?: "Підтвердження не отримано. Оновлюємо стан розетки."
                unconfirmedCycle = cycleReadback?.takeUnless { result?.verified == true }
                if (active) {
                    snapshot = snapshot?.copy(updatedAtMs = 0)
                    render()
                    refresh()
                }
            }
        }
    }

    private fun buildCycleReadback(alias: String, params: Map<String, Any?>): CycleReadback? {
        val slot = params["slot"] as? Int ?: return null
        val days = params["days"] as? Int ?: return null
        val start = params["start_minute"] as? Int ?: return null
        val end = params["end_minute"] as? Int ?: return null
        val on = params["on_minutes"] as? Int ?: return null
        val off = params["off_minutes"] as? Int ?: return null
        return CycleReadback(alias, slot, TuyaCycle(true, days, start, end, on, off), System.currentTimeMillis())
    }

    private fun reconcileCycle(fresh: TuyaSnapshot?) {
        val expected = unconfirmedCycle ?: return
        val now = System.currentTimeMillis()
        if (now - expected.sentAtMs > 60_000L) {
            unconfirmedCycle = null
            return
        }
        if (fresh?.isLive(now) != true) return
        val device = fresh.devices.firstOrNull { it.alias == expected.alias } ?: return
        if (device.isLive(now) && device.updatedAtMs >= expected.sentAtMs &&
            device.cycles.getOrNull(expected.slot) == expected.cycle) {
            message = "Розклад підтверджено зчитуванням із розетки"
            unconfirmedCycle = null
        }
    }
}
