package ua.codex.greenhouseswidget

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executors

internal class G2LightingLineController(
    context: Context,
    private val render: () -> Unit,
) {
    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val tick = Runnable { refresh() }
    private var active = false
    private var closed = false
    private var fetching = false

    var status: G2LightingStatus? = null
        private set
    var working = false
        private set
    var message: String? = null
        private set
    var firstReadPending = true
        private set

    fun start() {
        if (closed || active) return
        active = true
        message = null
        firstReadPending = status == null
        render()
        refresh()
    }

    fun stop() {
        active = false
        handler.removeCallbacks(tick)
    }

    fun close() {
        stop()
        closed = true
        io.shutdownNow()
    }

    fun canSelect(line: Int): Boolean = status?.let {
        active && !working && it.commandAvailable && it.supportsLineSelection &&
            it.revision >= 0 && it.selector != line
    } ?: false

    fun confirm(line: Int, expectedRevision: Long) {
        val current = status ?: return
        if (!canSelect(line) || current.revision != expectedRevision) {
            message = "Стан змінився. Перевірте вибрану лінію та підтвердьте ще раз."
            render()
            refresh()
            return
        }
        working = true
        message = "Очікуємо підтвердження ESP32"
        render()
        io.execute {
            val reply = runCatching { G2LightingAccess.selectLine(app, current, line) }.getOrNull()
            handler.post {
                if (closed) return@post
                working = false
                val data = reply?.optJSONObject("device_state")
                if (data != null) status = G2LightingStatus(data, current.network)
                message = when {
                    reply?.optString("status") == "done" && status?.selector == line -> null
                    else -> reply?.optString("detail")?.takeIf { it.isNotBlank() }
                        ?: "ESP32 ще не підтвердила вибір лінії"
                }
                if (active) {
                    render()
                    refresh()
                }
            }
        }
    }

    private fun refresh() {
        if (closed || !active || fetching || working) return
        handler.removeCallbacks(tick)
        fetching = true
        io.execute {
            val latest = runCatching { G2LightingAccess.status(app) }.getOrNull()
            handler.post {
                fetching = false
                if (closed || !active) return@post
                status = latest
                firstReadPending = false
                render()
                handler.postDelayed(tick, 5_000L)
            }
        }
    }
}
