package ua.codex.greenhouseswidget

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil

private const val G1ResultHoldMs = 850L
private const val G1StopHoldMs = 1_000L

private enum class G1Action {
    Open,
    Close,
    FullOpen,
    FullClose,
    Tighten,
}

private data class G1RunRequest(
    val id: Long,
    val action: G1Action,
    val durationSec: Double?,
    val commandId: String,
    val startedAtMs: Long,
    val startedAtElapsedRealtimeMs: Long,
)

@Composable
internal fun G1PhysicalControls(
    controlTarget: String,
    commandFeed: List<BridgeCommandState>,
    stepDurationSec: () -> Double?,
    fullDurationSec: () -> Double?,
    tightenDurationSec: () -> Double?,
    onOpen: () -> String?,
    onClose: () -> String?,
    onFullOpen: () -> String?,
    onFullClose: () -> String?,
    onTighten: () -> String?,
    onStop: () -> String?,
    sideDrawerForExtraActions: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var phase by remember { mutableStateOf(TimedControlState.Idle) }
    var activeAction by remember { mutableStateOf<G1Action?>(null) }
    var request by remember { mutableStateOf<G1RunRequest?>(null) }
    var requestId by remember { mutableStateOf(0L) }
    var acknowledgedRequestId by remember { mutableStateOf<Long?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var remainingSec by remember { mutableIntStateOf(0) }
    var extraActionsVisible by remember { mutableStateOf(false) }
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
            delay(G1ResultHoldMs)
            reset(currentId)
        }
    }

    LaunchedEffect(request?.id, commandFeed) {
        val current = request ?: return@LaunchedEffect
        val interruption = commandFeed.firstOrNull { state ->
            state.cmdId != current.commandId &&
                state.updatedAtMs >= current.startedAtMs &&
                state.interrupts(current.action, controlTarget)
        }
        if (interruption != null) {
            reset(current.id)
            return@LaunchedEffect
        }

        val command = commandFeed.firstOrNull { it.cmdId == current.commandId }
            ?: return@LaunchedEffect
        if (command.isFailureState()) {
            showError(current.id)
            return@LaunchedEffect
        }

        val acknowledged = command.status.equals("esp_ack", ignoreCase = true) ||
            command.status.equals("executing", ignoreCase = true) ||
            command.history.any { it.status.equals("esp_ack", ignoreCase = true) }
        if (acknowledged) {
            acknowledgedRequestId = current.id
        } else if (command.isSuccessfulTerminalState()) {
            // A terminal result without esp_ack must never start a synthetic timer.
            showError(current.id)
        }
    }

    LaunchedEffect(acknowledgedRequestId) {
        val acknowledgedId = acknowledgedRequestId ?: return@LaunchedEffect
        val current = request?.takeIf { it.id == acknowledgedId } ?: return@LaunchedEffect
        if (current.durationSec == null) {
            // The command is real, but this controller exposes no confirmed live duration.
            phase = TimedControlState.Completed
            delay(G1ResultHoldMs)
            reset(current.id)
        }
    }

    LaunchedEffect(request?.id) {
        val current = request ?: return@LaunchedEffect
        val liveDurationSec = current.durationSec ?: return@LaunchedEffect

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
        delay(G1ResultHoldMs)
        reset(current.id)
    }

    fun start(action: G1Action, durationProvider: () -> Double?, dispatch: () -> String?) {
        if (phase != TimedControlState.Idle && !actionsAreOpposite(activeAction, action)) return
        val clickedAtMs = System.currentTimeMillis()
        val clickedAtElapsedRealtimeMs = SystemClock.elapsedRealtime()
        val commandId = dispatch() ?: run {
            requestId += 1
            val failedId = requestId
            request = G1RunRequest(
                failedId,
                action,
                null,
                "",
                clickedAtMs,
                clickedAtElapsedRealtimeMs,
            )
            activeAction = action
            showError(failedId)
            return
        }
        val confirmedDuration = durationProvider()
            ?.takeIf { it.isFinite() && it > 0.0 }
        requestId += 1
        acknowledgedRequestId = null
        activeAction = action
        progress = 0f
        remainingSec = confirmedDuration?.let { ceil(it).toInt() } ?: 0
        phase = if (confirmedDuration != null) {
            TimedControlState.Running
        } else {
            TimedControlState.Sending
        }
        request = G1RunRequest(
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
            delay(G1StopHoldMs)
            if (phase == TimedControlState.Stopped) {
                phase = TimedControlState.Idle
                activeAction = null
            }
        }
    }

    fun stateFor(action: G1Action): TimedControlState = when {
        action == activeAction && phase != TimedControlState.Stopped -> phase
        else -> TimedControlState.Idle
    }

    fun durationFor(action: G1Action): Double =
        request?.takeIf { it.action == action }?.durationSec ?: 0.0

    fun enabledFor(action: G1Action): Boolean =
        phase == TimedControlState.Idle || actionsAreOpposite(activeAction, action)

    val stopState = if (phase == TimedControlState.Stopped) {
        TimedControlState.Stopped
    } else {
        TimedControlState.Idle
    }
    val expandedAction = activeAction.takeIf {
        phase == TimedControlState.Running || phase == TimedControlState.Completed
    }

    val openWeight by g1ControlWeight(expandedAction, G1Action.Open, G1Action.Close, "g1-open-width")
    val closeWeight by g1ControlWeight(expandedAction, G1Action.Close, G1Action.Open, "g1-close-width")
    val fullOpenWeight by g1ControlWeight(
        expandedAction,
        G1Action.FullOpen,
        G1Action.FullClose,
        "g1-full-open-width",
    )
    val fullCloseWeight by g1ControlWeight(
        expandedAction,
        G1Action.FullClose,
        G1Action.FullOpen,
        "g1-full-close-width",
    )
    val tightenWeight by g1ControlWeight(
        expandedAction,
        G1Action.Tighten,
        null,
        "g1-tighten-width",
    )
    val stopWeight by animateFloatAsState(
        targetValue = if (expandedAction == G1Action.Tighten) 0.775f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f),
        label = "g1-stop-width",
    )

    val housingHeight by animateDpAsState(
        targetValue = when {
            !sideDrawerForExtraActions -> 272.dp
            extraActionsVisible -> 192.dp
            else -> 112.dp
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 520f,
        ),
        label = "g1-control-housing-height",
    )

    PhysicalButtonHousing(modifier = modifier, height = housingHeight) {
        if (sideDrawerForExtraActions) {
            G1SwipeActionPages(
                extraActionsVisible = extraActionsVisible,
                onExtraActionsVisibleChange = { extraActionsVisible = it },
                primaryActions = {
                    G1PrimaryActionRow(
                        openWeight = openWeight,
                        closeWeight = closeWeight,
                        openState = stateFor(G1Action.Open),
                        closeState = stateFor(G1Action.Close),
                        openDurationSec = durationFor(G1Action.Open),
                        closeDurationSec = durationFor(G1Action.Close),
                        remainingSec = remainingSec,
                        openProgress = if (activeAction == G1Action.Open) progress else 0f,
                        closeProgress = if (activeAction == G1Action.Close) progress else 0f,
                        openEnabled = enabledFor(G1Action.Open),
                        closeEnabled = enabledFor(G1Action.Close),
                        onOpen = { start(G1Action.Open, stepDurationSec, onOpen) },
                        onClose = { start(G1Action.Close, stepDurationSec, onClose) },
                    )
                },
                extraActions = {
                    G1ExtraActionRows(
                        fullOpenWeight = fullOpenWeight,
                        fullCloseWeight = fullCloseWeight,
                        tightenWeight = tightenWeight,
                        stopWeight = stopWeight,
                        fullOpenState = stateFor(G1Action.FullOpen),
                        fullCloseState = stateFor(G1Action.FullClose),
                        tightenState = stateFor(G1Action.Tighten),
                        stopState = stopState,
                        fullOpenDurationSec = durationFor(G1Action.FullOpen),
                        fullCloseDurationSec = durationFor(G1Action.FullClose),
                        tightenDurationSec = durationFor(G1Action.Tighten),
                        remainingSec = remainingSec,
                        fullOpenProgress = if (activeAction == G1Action.FullOpen) progress else 0f,
                        fullCloseProgress = if (activeAction == G1Action.FullClose) progress else 0f,
                        tightenProgress = if (activeAction == G1Action.Tighten) progress else 0f,
                        fullOpenEnabled = enabledFor(G1Action.FullOpen),
                        fullCloseEnabled = enabledFor(G1Action.FullClose),
                        tightenEnabled = enabledFor(G1Action.Tighten),
                        onFullOpen = { start(G1Action.FullOpen, fullDurationSec, onFullOpen) },
                        onFullClose = { start(G1Action.FullClose, fullDurationSec, onFullClose) },
                        onTighten = { start(G1Action.Tighten, tightenDurationSec, onTighten) },
                        onStop = ::stop,
                    )
                },
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                G1PrimaryActionRow(
                    openWeight = openWeight,
                    closeWeight = closeWeight,
                    openState = stateFor(G1Action.Open),
                    closeState = stateFor(G1Action.Close),
                    openDurationSec = durationFor(G1Action.Open),
                    closeDurationSec = durationFor(G1Action.Close),
                    remainingSec = remainingSec,
                    openProgress = if (activeAction == G1Action.Open) progress else 0f,
                    closeProgress = if (activeAction == G1Action.Close) progress else 0f,
                    openEnabled = enabledFor(G1Action.Open),
                    closeEnabled = enabledFor(G1Action.Close),
                    onOpen = { start(G1Action.Open, stepDurationSec, onOpen) },
                    onClose = { start(G1Action.Close, stepDurationSec, onClose) },
                )
                G1ExtraActionRows(
                    fullOpenWeight = fullOpenWeight,
                    fullCloseWeight = fullCloseWeight,
                    tightenWeight = tightenWeight,
                    stopWeight = stopWeight,
                    fullOpenState = stateFor(G1Action.FullOpen),
                    fullCloseState = stateFor(G1Action.FullClose),
                    tightenState = stateFor(G1Action.Tighten),
                    stopState = stopState,
                    fullOpenDurationSec = durationFor(G1Action.FullOpen),
                    fullCloseDurationSec = durationFor(G1Action.FullClose),
                    tightenDurationSec = durationFor(G1Action.Tighten),
                    remainingSec = remainingSec,
                    fullOpenProgress = if (activeAction == G1Action.FullOpen) progress else 0f,
                    fullCloseProgress = if (activeAction == G1Action.FullClose) progress else 0f,
                    tightenProgress = if (activeAction == G1Action.Tighten) progress else 0f,
                    fullOpenEnabled = enabledFor(G1Action.FullOpen),
                    fullCloseEnabled = enabledFor(G1Action.FullClose),
                    tightenEnabled = enabledFor(G1Action.Tighten),
                    onFullOpen = { start(G1Action.FullOpen, fullDurationSec, onFullOpen) },
                    onFullClose = { start(G1Action.FullClose, fullDurationSec, onFullClose) },
                    onTighten = { start(G1Action.Tighten, tightenDurationSec, onTighten) },
                    onStop = ::stop,
                )
            }
        }
    }
}

@Composable
private fun G1PrimaryActionRow(
    openWeight: Float,
    closeWeight: Float,
    openState: TimedControlState,
    closeState: TimedControlState,
    openDurationSec: Double,
    closeDurationSec: Double,
    remainingSec: Int,
    openProgress: Float,
    closeProgress: Float,
    openEnabled: Boolean,
    closeEnabled: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit,
) {
    G1ControlRow {
        G1ControlSeat(openWeight) {
            PhysicalTimedButton(
                action = ControlAction.Open,
                idleLabel = "↑  Відкрити",
                largeLabel = true,
                runningLabel = "Відкривається...",
                state = openState,
                durationSec = openDurationSec,
                remainingSec = remainingSec,
                progress = openProgress,
                accent = G1ControlColors.Primary,
                enhancedRelief = true,
                enabled = openEnabled,
                onClick = onOpen,
                modifier = Modifier.fillMaxWidth().height(64.dp),
            )
        }
        G1ControlSeat(closeWeight) {
            PhysicalTimedButton(
                action = ControlAction.Close,
                idleLabel = "↓  Закрити",
                largeLabel = true,
                runningLabel = "Закривається...",
                state = closeState,
                durationSec = closeDurationSec,
                remainingSec = remainingSec,
                progress = closeProgress,
                accent = G1ControlColors.Primary,
                enhancedRelief = true,
                enabled = closeEnabled,
                onClick = onClose,
                modifier = Modifier.fillMaxWidth().height(64.dp),
            )
        }
    }
}

@Composable
private fun G1ExtraActionRows(
    fullOpenWeight: Float,
    fullCloseWeight: Float,
    tightenWeight: Float,
    stopWeight: Float,
    fullOpenState: TimedControlState,
    fullCloseState: TimedControlState,
    tightenState: TimedControlState,
    stopState: TimedControlState,
    fullOpenDurationSec: Double,
    fullCloseDurationSec: Double,
    tightenDurationSec: Double,
    remainingSec: Int,
    fullOpenProgress: Float,
    fullCloseProgress: Float,
    tightenProgress: Float,
    fullOpenEnabled: Boolean,
    fullCloseEnabled: Boolean,
    tightenEnabled: Boolean,
    onFullOpen: () -> Unit,
    onFullClose: () -> Unit,
    onTighten: () -> Unit,
    onStop: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        G1ControlRow {
            G1ControlSeat(fullOpenWeight) {
                PhysicalTimedButton(
                    action = ControlAction.Open,
                    idleLabel = "⇈  Відкрити\nповністю",
                    runningLabel = "Відкривається...",
                    state = fullOpenState,
                    durationSec = fullOpenDurationSec,
                    remainingSec = remainingSec,
                    progress = fullOpenProgress,
                    accent = G1ControlColors.Primary,
                    enhancedRelief = true,
                    enabled = fullOpenEnabled,
                    onClick = onFullOpen,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                )
            }
            G1ControlSeat(fullCloseWeight) {
                PhysicalTimedButton(
                    action = ControlAction.Close,
                    idleLabel = "⇊  Закрити\nповністю",
                    runningLabel = "Закривається...",
                    state = fullCloseState,
                    durationSec = fullCloseDurationSec,
                    remainingSec = remainingSec,
                    progress = fullCloseProgress,
                    accent = G1ControlColors.Primary,
                    enhancedRelief = true,
                    enabled = fullCloseEnabled,
                    onClick = onFullClose,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                )
            }
        }
        G1ControlRow {
            G1ControlSeat(tightenWeight) {
                PhysicalTimedButton(
                    action = ControlAction.Tighten,
                    idleLabel = "◷  Дотяжка",
                    runningLabel = "Дотяжка...",
                    state = tightenState,
                    durationSec = tightenDurationSec,
                    remainingSec = remainingSec,
                    progress = tightenProgress,
                    accent = G1ControlColors.Primary,
                    enhancedRelief = true,
                    enabled = tightenEnabled,
                    onClick = onTighten,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                )
            }
            G1ControlSeat(stopWeight) {
                PhysicalTimedButton(
                    action = ControlAction.Stop,
                    idleLabel = "■  Стоп",
                    runningLabel = "",
                    state = stopState,
                    durationSec = 0.0,
                    remainingSec = 0,
                    progress = 0f,
                    accent = G1ControlColors.Error,
                    enhancedRelief = true,
                    enabled = true,
                    onClick = onStop,
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                )
            }
        }
    }
}

@Composable
private fun G1SwipeActionPages(
    extraActionsVisible: Boolean,
    onExtraActionsVisibleChange: (Boolean) -> Unit,
    primaryActions: @Composable () -> Unit,
    extraActions: @Composable () -> Unit,
) {
    var dragDistance by remember { mutableFloatStateOf(0f) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(extraActionsVisible) {
                detectHorizontalDragGestures(
                    onDragStart = { dragDistance = 0f },
                    onHorizontalDrag = { _, dragAmount -> dragDistance += dragAmount },
                    onDragEnd = {
                        val threshold = 48.dp.toPx()
                        when {
                            dragDistance > threshold -> onExtraActionsVisibleChange(true)
                            dragDistance < -threshold -> onExtraActionsVisibleChange(false)
                        }
                        dragDistance = 0f
                    },
                    onDragCancel = { dragDistance = 0f },
                )
            },
    ) {
        val primaryOffset by animateDpAsState(
            targetValue = if (extraActionsVisible) maxWidth else 0.dp,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 520f,
            ),
            label = "g1-primary-actions-page",
        )
        val extraOffset by animateDpAsState(
            targetValue = if (extraActionsVisible) 0.dp else -maxWidth,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 520f,
            ),
            label = "g1-extra-actions-page",
        )

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = primaryOffset)
                .fillMaxWidth()
                .height(72.dp),
        ) {
            primaryActions()
        }
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(x = extraOffset)
                .fillMaxWidth()
                .height(152.dp),
        ) {
            extraActions()
        }
    }
}

@Composable
private fun G1ControlRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().height(72.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.G1ControlSeat(
    weight: Float,
    content: @Composable () -> Unit,
) {
    RecessedButtonSeat(
        modifier = Modifier
            .weight(weight)
            .fillMaxHeight(),
        content = content,
    )
}

@Composable
private fun g1ControlWeight(
    expandedAction: G1Action?,
    action: G1Action,
    pairedAction: G1Action?,
    label: String,
) = animateFloatAsState(
    targetValue = when (expandedAction) {
        action -> 1.45f
        pairedAction -> 0.775f
        else -> 1f
    },
    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f),
    label = label,
)

private enum class MotionDirection { Opening, Closing }

private fun G1Action.direction(): MotionDirection = when (this) {
    G1Action.Open,
    G1Action.FullOpen -> MotionDirection.Opening
    G1Action.Close,
    G1Action.FullClose,
    G1Action.Tighten -> MotionDirection.Closing
}

private fun actionsAreOpposite(active: G1Action?, next: G1Action): Boolean =
    active != null && active.direction() != next.direction()

private fun BridgeCommandState.interrupts(active: G1Action, controlTarget: String): Boolean {
    val normalizedAction = action?.trim()?.lowercase().orEmpty()
    val normalizedTarget = target?.trim()?.lowercase().orEmpty()
    val expectedTarget = controlTarget.lowercase()
    val isSharedG1Stop = expectedTarget.startsWith("g1.zone") &&
        normalizedTarget == "g1" && normalizedAction == "stop"
    if (isSharedG1Stop || (normalizedTarget == expectedTarget && normalizedAction == "stop")) {
        return true
    }
    if (normalizedTarget != expectedTarget) return false
    val direction = when (normalizedAction) {
        "open", "open_step", "step_open", "full_open", "fullopen" -> MotionDirection.Opening
        "close", "close_step", "step_close", "full_close", "fullclose",
        "extra", "extra_close", "tighten" -> MotionDirection.Closing
        else -> null
    } ?: return false
    return direction != active.direction()
}

private fun BridgeCommandState.isFailureState(): Boolean =
    status.trim().lowercase() in setOf(
        "rejected",
        "failed",
        "error",
        "expired",
        "timeout",
        "timed_out",
    )

private fun BridgeCommandState.isSuccessfulTerminalState(): Boolean =
    status.trim().lowercase() in setOf("done", "executed")

private object G1ControlColors {
    val Primary = androidx.compose.ui.graphics.Color(0xFFC87532)
    val Error = androidx.compose.ui.graphics.Color(0xFFD95C52)
}
