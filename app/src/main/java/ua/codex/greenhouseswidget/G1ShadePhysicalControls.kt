package ua.codex.greenhouseswidget

import android.os.SystemClock
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil

private const val ShadeResultHoldMs = 850L
private const val ShadeStopHoldMs = 1_000L

private enum class ShadeAction {
    Open,
    Close,
}

private data class ShadeRunRequest(
    val id: Long,
    val action: ShadeAction,
    val durationSec: Double?,
    val commandId: String,
    val startedAtMs: Long,
    val startedAtElapsedRealtimeMs: Long,
)

@Composable
internal fun G1ShadePhysicalControls(
    commandFeed: List<BridgeCommandState>,
    durationSec: () -> Double?,
    onOpen: () -> String?,
    onClose: () -> String?,
    onStop: () -> String?,
    modifier: Modifier = Modifier,
) {
    var phase by remember { mutableStateOf(TimedControlState.Idle) }
    var activeAction by remember { mutableStateOf<ShadeAction?>(null) }
    var request by remember { mutableStateOf<ShadeRunRequest?>(null) }
    var requestId by remember { mutableStateOf(0L) }
    var acknowledgedRequestId by remember { mutableStateOf<Long?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var remainingSec by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    fun reset(currentId: Long) {
        if (request?.id != currentId) return
        request = null
        acknowledgedRequestId = null
        phase = TimedControlState.Idle
        activeAction = null
        progress = 0f
        remainingSec = 0
    }

    fun showError(currentId: Long) {
        if (request?.id != currentId) return
        acknowledgedRequestId = null
        phase = TimedControlState.Error
        progress = 0f
        remainingSec = 0
        scope.launch {
            delay(ShadeResultHoldMs)
            reset(currentId)
        }
    }

    LaunchedEffect(request?.id, commandFeed) {
        val current = request ?: return@LaunchedEffect
        val interruption = commandFeed.firstOrNull { state ->
            state.cmdId != current.commandId &&
                state.updatedAtMs >= current.startedAtMs &&
                state.interruptsShade(current.action)
        }
        if (interruption != null) {
            reset(current.id)
            return@LaunchedEffect
        }

        val command = commandFeed.firstOrNull { it.cmdId == current.commandId }
            ?: return@LaunchedEffect
        if (command.isShadeFailureState()) {
            showError(current.id)
            return@LaunchedEffect
        }

        val acknowledged = command.status.equals("esp_ack", ignoreCase = true) ||
            command.status.equals("executing", ignoreCase = true) ||
            command.history.any { it.status.equals("esp_ack", ignoreCase = true) }
        if (acknowledged) {
            acknowledgedRequestId = current.id
        } else if (command.isShadeSuccessfulTerminalState()) {
            showError(current.id)
        }
    }

    LaunchedEffect(acknowledgedRequestId) {
        val acknowledgedId = acknowledgedRequestId ?: return@LaunchedEffect
        val current = request?.takeIf { it.id == acknowledgedId } ?: return@LaunchedEffect
        if (current.durationSec == null) {
            phase = TimedControlState.Completed
            delay(ShadeResultHoldMs)
            reset(current.id)
        }
    }

    LaunchedEffect(request?.id) {
        val current = request ?: return@LaunchedEffect
        val liveDurationSec = current.durationSec ?: return@LaunchedEffect

        try {
            phase = TimedControlState.Running
            remainingSec = ceil(liveDurationSec).toInt()
            val durationMs = (liveDurationSec * 1_000.0).toLong().coerceAtLeast(1L)
            while (progress < 1f) {
                withFrameNanos { }
                val elapsedMs = (SystemClock.elapsedRealtime() - current.startedAtElapsedRealtimeMs)
                    .coerceIn(0L, durationMs)
                progress = elapsedMs.toFloat() / durationMs.toFloat()
                remainingSec = ceil(liveDurationSec * (1f - progress)).toInt()
            }

            progress = 1f
            remainingSec = 0
            phase = TimedControlState.Completed
            delay(ShadeResultHoldMs)
            reset(current.id)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            showError(current.id)
        }
    }

    fun start(action: ShadeAction, dispatch: () -> String?) {
        if (phase != TimedControlState.Idle) return
        val clickedAtMs = System.currentTimeMillis()
        val clickedAtElapsedRealtimeMs = SystemClock.elapsedRealtime()
        val commandId = dispatch() ?: run {
            requestId += 1
            val failedId = requestId
            request = ShadeRunRequest(
                id = failedId,
                action = action,
                durationSec = null,
                commandId = "",
                startedAtMs = clickedAtMs,
                startedAtElapsedRealtimeMs = clickedAtElapsedRealtimeMs,
            )
            activeAction = action
            showError(failedId)
            return
        }
        val confirmedDuration = durationSec()
            ?.takeIf { it.isFinite() && it > 0.0 }
        requestId += 1
        acknowledgedRequestId = null
        activeAction = action
        progress = 0f
        remainingSec = confirmedDuration?.let { ceil(it).toInt() } ?: 0
        phase = if (confirmedDuration != null) TimedControlState.Running else TimedControlState.Sending
        request = ShadeRunRequest(
            id = requestId,
            action = action,
            durationSec = confirmedDuration,
            commandId = commandId,
            startedAtMs = clickedAtMs,
            startedAtElapsedRealtimeMs = clickedAtElapsedRealtimeMs,
        )
    }

    fun stop() {
        onStop()
        request = null
        acknowledgedRequestId = null
        phase = TimedControlState.Stopped
        progress = 0f
        remainingSec = 0
        scope.launch {
            delay(ShadeStopHoldMs)
            if (phase == TimedControlState.Stopped) {
                phase = TimedControlState.Idle
                activeAction = null
            }
        }
    }

    fun stateFor(action: ShadeAction): TimedControlState = when {
        action == activeAction && phase != TimedControlState.Stopped -> phase
        else -> TimedControlState.Idle
    }

    val stopState = if (phase == TimedControlState.Stopped) {
        TimedControlState.Stopped
    } else {
        TimedControlState.Idle
    }
    val expandedAction = activeAction.takeIf {
        phase == TimedControlState.Running || phase == TimedControlState.Completed
    }
    val openWeight by shadeControlWeight(
        if (expandedAction == ShadeAction.Open) 1.45f else if (expandedAction != null) 0.775f else 1f,
        "shade-open-width",
    )
    val closeWeight by shadeControlWeight(
        if (expandedAction == ShadeAction.Close) 1.45f else if (expandedAction != null) 0.775f else 1f,
        "shade-close-width",
    )
    val stopWeight by shadeControlWeight(
        if (expandedAction != null) 0.775f else 1f,
        "shade-stop-width",
    )

    PhysicalButtonHousing(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth().height(72.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RecessedButtonSeat(Modifier.weight(openWeight).fillMaxHeight()) {
                PhysicalTimedButton(
                    action = ControlAction.Open,
                    idleLabel = "Відкрити",
                    runningLabel = "Відкривається...",
                    state = stateFor(ShadeAction.Open),
                    durationSec = request?.takeIf { it.action == ShadeAction.Open }?.durationSec ?: 0.0,
                    remainingSec = remainingSec,
                    progress = if (activeAction == ShadeAction.Open) progress else 0f,
                    accent = ShadeColors.Primary,
                    enhancedRelief = true,
                    enabled = phase == TimedControlState.Idle,
                    onClick = { start(ShadeAction.Open, onOpen) },
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                )
            }
            RecessedButtonSeat(Modifier.weight(closeWeight).fillMaxHeight()) {
                PhysicalTimedButton(
                    action = ControlAction.Close,
                    idleLabel = "Закрити",
                    runningLabel = "Закривається...",
                    state = stateFor(ShadeAction.Close),
                    durationSec = request?.takeIf { it.action == ShadeAction.Close }?.durationSec ?: 0.0,
                    remainingSec = remainingSec,
                    progress = if (activeAction == ShadeAction.Close) progress else 0f,
                    accent = ShadeColors.Primary,
                    enhancedRelief = true,
                    enabled = phase == TimedControlState.Idle,
                    onClick = { start(ShadeAction.Close, onClose) },
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                )
            }
            RecessedButtonSeat(Modifier.weight(stopWeight).fillMaxHeight()) {
                PhysicalTimedButton(
                    action = ControlAction.Stop,
                    idleLabel = "Стоп",
                    runningLabel = "",
                    state = stopState,
                    durationSec = 0.0,
                    remainingSec = 0,
                    progress = 0f,
                    accent = ShadeColors.Error,
                    enhancedRelief = true,
                    enabled = true,
                    onClick = ::stop,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                )
            }
        }
    }
}

private fun BridgeCommandState.interruptsShade(active: ShadeAction): Boolean {
    val normalizedTarget = target?.trim()?.lowercase().orEmpty()
    val normalizedAction = action?.trim()?.lowercase().orEmpty()
    if (normalizedTarget != "g1.aux") return false
    if (normalizedAction in setOf("stop", "aux_stop")) return true
    val direction = when (normalizedAction) {
        "open", "aux_open" -> ShadeAction.Open
        "close", "aux_close" -> ShadeAction.Close
        else -> null
    } ?: return false
    return direction != active
}

private fun BridgeCommandState.isShadeFailureState(): Boolean =
    status.trim().lowercase() in setOf(
        "rejected",
        "failed",
        "error",
        "expired",
        "timeout",
        "timed_out",
    )

private fun BridgeCommandState.isShadeSuccessfulTerminalState(): Boolean =
    status.trim().lowercase() in setOf("done", "executed")

@Composable
private fun shadeControlWeight(target: Float, label: String) = animateFloatAsState(
    targetValue = target,
    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f),
    label = label,
)

private object ShadeColors {
    val Primary = Color(0xFFC87532)
    val Error = Color(0xFFD95C52)
}
