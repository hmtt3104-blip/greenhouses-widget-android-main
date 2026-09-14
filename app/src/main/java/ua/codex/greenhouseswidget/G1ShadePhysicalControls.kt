package ua.codex.greenhouseswidget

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

private const val ShadeDemoEspAckDelayMs = 650L
private const val ShadeResultHoldMs = 850L
private const val ShadeStopHoldMs = 1_000L

private enum class ShadeAction {
    Open,
    Close,
}

private data class ShadeRunRequest(
    val id: Long,
    val action: ShadeAction,
    val durationSec: Int,
)

@Composable
internal fun G1ShadePhysicalControls(
    openDurationSec: Int,
    closeDurationSec: Int,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var phase by remember { mutableStateOf(TimedControlState.Idle) }
    var activeAction by remember { mutableStateOf<ShadeAction?>(null) }
    var request by remember { mutableStateOf<ShadeRunRequest?>(null) }
    var requestId by remember { mutableStateOf(0L) }
    var progress by remember { mutableFloatStateOf(0f) }
    var remainingSec by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(request) {
        val current = request ?: return@LaunchedEffect
        if (current.durationSec <= 0) {
            phase = TimedControlState.Error
            delay(ShadeResultHoldMs)
            phase = TimedControlState.Idle
            activeAction = null
            request = null
            return@LaunchedEffect
        }

        try {
            phase = TimedControlState.Sending
            progress = 0f
            remainingSec = current.durationSec
            delay(ShadeDemoEspAckDelayMs)

            phase = TimedControlState.Running
            val durationNanos = current.durationSec * 1_000_000_000L
            val startedAtNanos = withFrameNanos { it }
            while (progress < 1f) {
                val elapsedNanos = (withFrameNanos { it } - startedAtNanos)
                    .coerceIn(0L, durationNanos)
                progress = elapsedNanos.toFloat() / durationNanos.toFloat()
                remainingSec = ceil(current.durationSec * (1f - progress)).toInt()
            }

            progress = 1f
            remainingSec = 0
            phase = TimedControlState.Completed
            delay(ShadeResultHoldMs)
            phase = TimedControlState.Idle
            progress = 0f
            activeAction = null
            request = null
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Throwable) {
            phase = TimedControlState.Error
            progress = 0f
            delay(ShadeResultHoldMs)
            phase = TimedControlState.Idle
            activeAction = null
            request = null
        }
    }

    fun start(action: ShadeAction, durationSec: Int, dispatch: () -> Unit) {
        if (phase != TimedControlState.Idle) return
        dispatch()
        requestId += 1
        activeAction = action
        progress = 0f
        remainingSec = durationSec.coerceAtLeast(0)
        phase = TimedControlState.Sending
        request = ShadeRunRequest(requestId, action, durationSec)
    }

    fun stop() {
        onStop()
        request = null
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
                    durationSec = openDurationSec.toDouble(),
                    remainingSec = remainingSec,
                    progress = if (activeAction == ShadeAction.Open) progress else 0f,
                    accent = ShadeColors.Primary,
                    enhancedRelief = true,
                    enabled = phase == TimedControlState.Idle,
                    onClick = { start(ShadeAction.Open, openDurationSec, onOpen) },
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                )
            }
            RecessedButtonSeat(Modifier.weight(closeWeight).fillMaxHeight()) {
                PhysicalTimedButton(
                    action = ControlAction.Close,
                    idleLabel = "Закрити",
                    runningLabel = "Закривається...",
                    state = stateFor(ShadeAction.Close),
                    durationSec = closeDurationSec.toDouble(),
                    remainingSec = remainingSec,
                    progress = if (activeAction == ShadeAction.Close) progress else 0f,
                    accent = ShadeColors.Primary,
                    enhancedRelief = true,
                    enabled = phase == TimedControlState.Idle,
                    onClick = { start(ShadeAction.Close, closeDurationSec, onClose) },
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
