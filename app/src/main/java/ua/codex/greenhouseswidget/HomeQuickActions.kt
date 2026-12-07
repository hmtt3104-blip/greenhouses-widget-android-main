package ua.codex.greenhouseswidget

import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import kotlin.math.ceil

private const val ResultHoldMs = 850L
private const val StopFeedbackHoldMs = 1_000L

internal enum class TimedControlState {
    Idle,
    Pressed,
    Sending,
    Running,
    Completed,
    Stopped,
    Error,
}

internal enum class ControlAction {
    Open,
    Close,
    Tighten,
    Stop,
}

private data class RunRequest(
    val id: Long,
    val action: ControlAction,
    val durationSec: Double?,
    val commandId: String,
    val startedAtMs: Long,
    val startedAtElapsedRealtimeMs: Long,
)

@Composable
internal fun HomeQuickActions(
    commandFeed: List<BridgeCommandState>,
    fullDurationSec: () -> Double?,
    onOpenAll: () -> String?,
    onCloseAll: () -> String?,
    onStopAll: () -> String?,
    modifier: Modifier = Modifier,
) {
    var phase by remember { mutableStateOf(TimedControlState.Idle) }
    var activeAction by remember { mutableStateOf<ControlAction?>(null) }
    var request by remember { mutableStateOf<RunRequest?>(null) }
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
            delay(ResultHoldMs)
            reset(currentId)
        }
    }

    LaunchedEffect(request?.id, commandFeed) {
        val current = request ?: return@LaunchedEffect
        val interruption = commandFeed.firstOrNull { state ->
            state.cmdId != current.commandId &&
                state.updatedAtMs >= current.startedAtMs &&
                state.interruptsHomeAction(current.action)
        }
        if (interruption != null) {
            reset(current.id)
            return@LaunchedEffect
        }

        val command = commandFeed.firstOrNull { it.cmdId == current.commandId }
            ?: return@LaunchedEffect
        if (command.isHomeFailureState()) {
            showError(current.id)
            return@LaunchedEffect
        }

        val acknowledged = command.status.equals("esp_ack", ignoreCase = true) ||
            command.status.equals("executing", ignoreCase = true) ||
            command.history.any { it.status.equals("esp_ack", ignoreCase = true) }
        if (acknowledged) {
            acknowledgedRequestId = current.id
        } else if (command.isHomeSuccessfulTerminalState()) {
            showError(current.id)
        }
    }

    LaunchedEffect(acknowledgedRequestId) {
        val acknowledgedId = acknowledgedRequestId ?: return@LaunchedEffect
        val current = request?.takeIf { it.id == acknowledgedId } ?: return@LaunchedEffect
        if (current.durationSec == null) {
            phase = TimedControlState.Error
            delay(ResultHoldMs)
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
        delay(ResultHoldMs)
        reset(current.id)
    }

    fun start(action: ControlAction, dispatch: () -> String?) {
        if (phase != TimedControlState.Idle && !homeActionsAreOpposite(activeAction, action)) return
        val clickedAtMs = System.currentTimeMillis()
        val clickedAtElapsedRealtimeMs = SystemClock.elapsedRealtime()
        val commandId = dispatch() ?: run {
            requestId += 1
            val failedId = requestId
            request = RunRequest(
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
        val confirmedDuration = fullDurationSec()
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
        request = RunRequest(
            id = requestId,
            action = action,
            durationSec = confirmedDuration,
            commandId = commandId,
            startedAtMs = clickedAtMs,
            startedAtElapsedRealtimeMs = clickedAtElapsedRealtimeMs,
        )
    }

    fun stop() {
        onStopAll()
        request = null
        acknowledgedRequestId = null
        phase = TimedControlState.Stopped
        progress = 0f
        remainingSec = 0
        scope.launch {
            delay(StopFeedbackHoldMs)
            if (phase == TimedControlState.Stopped) {
                phase = TimedControlState.Idle
                activeAction = null
            }
        }
    }

    fun stateFor(action: ControlAction): TimedControlState = when {
        action == ControlAction.Stop && phase == TimedControlState.Stopped -> TimedControlState.Stopped
        action == activeAction && phase != TimedControlState.Stopped -> phase
        else -> TimedControlState.Idle
    }

    fun durationFor(action: ControlAction): Double =
        request?.takeIf { it.action == action }?.durationSec ?: 0.0

    fun enabledFor(action: ControlAction): Boolean =
        phase == TimedControlState.Idle || homeActionsAreOpposite(activeAction, action)

    val expandedAction = activeAction.takeIf {
        phase == TimedControlState.Running || phase == TimedControlState.Completed
    }
    val openWeight by animatedControlWeight(
        if (expandedAction == ControlAction.Open) 1.45f else if (expandedAction != null) 0.775f else 1f,
        "open-width",
    )
    val closeWeight by animatedControlWeight(
        if (expandedAction == ControlAction.Close) 1.45f else if (expandedAction != null) 0.775f else 1f,
        "close-width",
    )
    val stopWeight by animatedControlWeight(
        if (expandedAction != null) 0.775f else 1f,
        "stop-width",
    )

    PhysicalButtonHousing(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RecessedButtonSeat(
                modifier = Modifier
                    .weight(openWeight)
                    .fillMaxHeight(),
            ) {
                PhysicalTimedButton(
                    action = ControlAction.Open,
                    idleLabel = "G1\nВІДКРИТИ ВСІ",
                    runningLabel = "Відкривається...",
                    state = stateFor(ControlAction.Open),
                    durationSec = durationFor(ControlAction.Open),
                    remainingSec = remainingSec,
                    progress = if (activeAction == ControlAction.Open) progress else 0f,
                    accent = HomePhysicalColors.Primary,
                    enabled = enabledFor(ControlAction.Open),
                    onClick = { start(ControlAction.Open, onOpenAll) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                )
            }
            RecessedButtonSeat(
                modifier = Modifier
                    .weight(closeWeight)
                    .fillMaxHeight(),
            ) {
                PhysicalTimedButton(
                    action = ControlAction.Close,
                    idleLabel = "G1\nЗАКРИТИ ВСІ",
                    runningLabel = "Закривається...",
                    state = stateFor(ControlAction.Close),
                    durationSec = durationFor(ControlAction.Close),
                    remainingSec = remainingSec,
                    progress = if (activeAction == ControlAction.Close) progress else 0f,
                    accent = HomePhysicalColors.Primary,
                    enabled = enabledFor(ControlAction.Close),
                    onClick = { start(ControlAction.Close, onCloseAll) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                )
            }
            RecessedButtonSeat(
                modifier = Modifier
                    .weight(stopWeight)
                    .fillMaxHeight(),
            ) {
                PhysicalTimedButton(
                    action = ControlAction.Stop,
                    idleLabel = "G1\nСТОП ВСІ",
                    runningLabel = "",
                    state = stateFor(ControlAction.Stop),
                    durationSec = 0.0,
                    remainingSec = 0,
                    progress = 0f,
                    accent = HomePhysicalColors.Error,
                    enabled = true,
                    onClick = ::stop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                )
            }
        }
    }
}

private fun homeActionsAreOpposite(active: ControlAction?, next: ControlAction): Boolean =
    active != null && active != ControlAction.Stop && next != ControlAction.Stop && active != next

private fun BridgeCommandState.interruptsHomeAction(active: ControlAction): Boolean {
    if (!target?.trim().equals("g1", ignoreCase = true)) return false
    return when (action?.trim()?.lowercase()) {
        "stop" -> true
        "full_open", "fullopen" -> active == ControlAction.Close
        "full_close", "fullclose" -> active == ControlAction.Open
        else -> false
    }
}

private fun BridgeCommandState.isHomeFailureState(): Boolean =
    status.trim().lowercase() in setOf(
        "rejected",
        "failed",
        "error",
        "expired",
        "timeout",
        "timed_out",
    )

private fun BridgeCommandState.isHomeSuccessfulTerminalState(): Boolean =
    status.trim().lowercase() in setOf("done", "executed")

@Composable
internal fun RecessedButtonSeat(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.38f), RoundedCornerShape(18.dp))
            .border(1.dp, Color.Black.copy(alpha = 0.62f), RoundedCornerShape(18.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 1.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
    }
}

@Composable
internal fun PhysicalButtonHousing(
    height: Dp = 112.dp,
    innerPadding: Dp = 16.dp,
    contentPadding: Dp = 20.dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val housingShape = RoundedCornerShape(30.dp)
    Box(
        modifier = modifier
            .height(height)
            .shadow(4.dp, housingShape, clip = false)
            .clip(housingShape)
            .background(
                Brush.verticalGradient(
                    listOf(HomePhysicalColors.Elevated, HomePhysicalColors.Surface),
                ),
            )
            .border(1.dp, HomePhysicalColors.Secondary.copy(alpha = 0.20f), housingShape),
    ) {
        val innerShape = RoundedCornerShape(22.dp)
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = innerPadding, vertical = innerPadding)
                .clip(innerShape)
                .background(HomePhysicalColors.Background)
                .border(1.dp, Color.Black.copy(alpha = 0.72f), innerShape),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(horizontal = contentPadding, vertical = contentPadding),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }

        PhillipsScrew(Modifier.align(Alignment.TopStart).padding(start = 11.dp, top = 11.dp))
        PhillipsScrew(Modifier.align(Alignment.TopEnd).padding(end = 11.dp, top = 11.dp))
        PhillipsScrew(Modifier.align(Alignment.BottomStart).padding(start = 11.dp, bottom = 11.dp))
        PhillipsScrew(Modifier.align(Alignment.BottomEnd).padding(end = 11.dp, bottom = 11.dp))
    }
}

@Composable
private fun PhillipsScrew(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(9.dp)) {
        val edge = 1.dp.toPx()
        val slotInset = size.minDimension * 0.25f
        drawCircle(Color(0xFF303830))
        drawCircle(color = Color.White.copy(alpha = 0.13f), style = Stroke(width = edge))
        drawLine(
            color = Color.Black.copy(alpha = 0.72f),
            start = androidx.compose.ui.geometry.Offset(slotInset, center.y),
            end = androidx.compose.ui.geometry.Offset(size.width - slotInset, center.y),
            strokeWidth = edge,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = Color.Black.copy(alpha = 0.72f),
            start = androidx.compose.ui.geometry.Offset(center.x, slotInset),
            end = androidx.compose.ui.geometry.Offset(center.x, size.height - slotInset),
            strokeWidth = edge,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun animatedControlWeight(target: Float, label: String) = animateFloatAsState(
    targetValue = target,
    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 460f),
    label = label,
)

@Composable
internal fun PhysicalTimedButton(
    action: ControlAction,
    idleLabel: String,
    runningLabel: String,
    state: TimedControlState,
    durationSec: Double,
    remainingSec: Int,
    progress: Float,
    accent: Color,
    enabled: Boolean,
    enhancedRelief: Boolean = false,
    largeLabel: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val visualState = if (pressed && enabled) TimedControlState.Pressed else state
    val visualAccentTarget = when (state) {
        TimedControlState.Completed -> HomePhysicalColors.Success
        TimedControlState.Error,
        TimedControlState.Stopped -> HomePhysicalColors.Error
        else -> accent
    }
    val visualAccent by animateColorAsState(visualAccentTarget, label = "button-accent")
    val idleSurface = if (enhancedRelief) Color(0xFF252A26) else HomePhysicalColors.Elevated
    val raisedSurface = when (state) {
        TimedControlState.Running -> idleSurface.darken(0.12f)
        TimedControlState.Completed -> lerp(idleSurface, HomePhysicalColors.Success, 0.13f)
        TimedControlState.Stopped -> HomePhysicalColors.Error
        else -> idleSurface
    }
    val surfaceTarget = if (pressed && enabled) raisedSurface.darken(0.10f) else raisedSurface
    val animatedSurface by animateColorAsState(
        targetValue = surfaceTarget,
        animationSpec = when {
            state == TimedControlState.Stopped -> snap()
            pressed && enabled -> tween(70)
            else -> tween(140)
        },
        label = "button-surface",
    )
    val surfaceGradient = Brush.verticalGradient(
        if (enhancedRelief && state == TimedControlState.Idle && !pressed) {
            listOf(
                Color(0xFF394239),
                Color(0xFF252A26),
                Color(0xFF171C18),
            )
        } else {
            listOf(
                lerp(animatedSurface, Color.White, if (enhancedRelief) 0.10f else 0.045f),
                animatedSurface,
                lerp(animatedSurface, Color.Black, if (enhancedRelief) 0.38f else 0.09f),
            )
        },
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = if (pressed && enabled) tween(70) else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 1_100f,
        ),
        label = "button-scale",
    )
    val elevation by animateDpAsState(
        targetValue = if (pressed && enabled) 0.5.dp else 7.5.dp,
        animationSpec = if (pressed && enabled) tween(70) else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 1_100f,
        ),
        label = "button-elevation",
    )
    val translationY by animateDpAsState(
        targetValue = if (pressed && enabled) 4.dp else 0.dp,
        animationSpec = if (pressed && enabled) tween(70) else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 1_100f,
        ),
        label = "button-translation",
    )
    val fillTarget = when (state) {
        TimedControlState.Running -> progress.coerceIn(0f, 1f)
        TimedControlState.Completed -> 1f
        else -> 0f
    }
    val animatedFill by animateFloatAsState(
        targetValue = fillTarget,
        animationSpec = tween(durationMillis = 90, easing = LinearEasing),
        label = "button-progress",
    )
    val shape = RoundedCornerShape(16.dp)
    val idleAndDisabled = state == TimedControlState.Idle && !enabled
    val muteDisabledVisuals = idleAndDisabled && action != ControlAction.Stop
    val progressFillColor = when (state) {
        TimedControlState.Running -> lerp(idleSurface.darken(0.12f), visualAccent, 0.64f)
        else -> visualAccent.copy(alpha = 0.38f)
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.translationY = translationY.toPx()
            }
            .shadow(elevation = elevation, shape = shape, clip = false)
            .clip(shape)
            .background(surfaceGradient)
            .border(
                width = 1.dp,
                color = if (muteDisabledVisuals) {
                    HomePhysicalColors.Secondary.copy(alpha = 0.22f)
                } else {
                    visualAccent
                },
                shape = shape,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
            ) {
                onClick()
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            },
        contentAlignment = Alignment.Center,
    ) {
        if (animatedFill > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxHeight()
                    .fillMaxWidth(animatedFill)
                    .background(progressFillColor),
            )
        }

        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(1.dp)
                .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(15.dp)),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = if (pressed && enabled) 0.03f else 0.10f)),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(2.dp)
                .background(Color.Black.copy(alpha = if (pressed && enabled) 0.22f else 0.46f)),
        )

        TimedButtonContent(
            idleLabel = idleLabel,
            runningLabel = runningLabel,
            state = visualState,
            durationSec = durationSec,
            remainingSec = remainingSec,
            largeLabel = largeLabel,
            labelColor = HomePhysicalColors.Text.copy(alpha = if (muteDisabledVisuals) 0.55f else 1f),
            accent = if (muteDisabledVisuals) {
                HomePhysicalColors.Secondary.copy(alpha = 0.55f)
            } else {
                visualAccent
            },
        )
    }
}

private fun Color.darken(fraction: Float): Color {
    val multiplier = 1f - fraction.coerceIn(0f, 1f)
    return copy(red = red * multiplier, green = green * multiplier, blue = blue * multiplier)
}

@Composable
private fun TimedButtonContent(
    idleLabel: String,
    runningLabel: String,
    state: TimedControlState,
    durationSec: Double,
    remainingSec: Int,
    accent: Color,
    largeLabel: Boolean,
    labelColor: Color,
) {
    val readableAccent = lerp(accent, HomePhysicalColors.Text, 0.38f)
    when (state) {
        TimedControlState.Sending -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 5.dp),
        ) {
            SendingSpinner(accent)
            Spacer(Modifier.size(5.dp))
            BasicText(
                text = "Надсилання...",
                style = TextStyle(
                    color = readableAccent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }

        TimedControlState.Running -> Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
        ) {
            BasicText(
                text = runningLabel,
                style = TextStyle(
                    color = HomePhysicalColors.Text,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            BasicText(
                text = "$remainingSec с / ${formatTimedSeconds(durationSec)} с",
                style = TextStyle(
                    color = readableAccent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                ),
                maxLines = 1,
            )
        }

        TimedControlState.Completed -> StateLabel("Готово", HomePhysicalColors.Success)
        TimedControlState.Stopped -> StateLabel("Зупинено", HomePhysicalColors.Text)
        TimedControlState.Error -> StateLabel("Помилка", HomePhysicalColors.Error)
        TimedControlState.Idle,
        TimedControlState.Pressed -> BasicText(
            text = idleLabel,
            style = TextStyle(
                color = labelColor,
                fontSize = if (largeLabel) 19.sp else 14.sp,
                lineHeight = if (largeLabel) 23.sp else 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            ),
            maxLines = 2,
        )
    }
}

private fun formatTimedSeconds(value: Double): String = DecimalFormat("0.###").format(value)

@Composable
private fun SendingSpinner(color: Color) {
    val transition = rememberInfiniteTransition(label = "sending-spinner")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "sending-spinner-rotation",
    )
    Canvas(modifier = Modifier.size(13.dp)) {
        drawArc(
            color = color,
            startAngle = rotation - 90f,
            sweepAngle = 270f,
            useCenter = false,
            style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun StateLabel(text: String, color: Color) {
    BasicText(
        text = text,
        style = TextStyle(
            color = color,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        ),
        maxLines = 1,
    )
}

private object HomePhysicalColors {
    val Background = Color(0xFF0D0F0E)
    val Surface = Color(0xFF151816)
    val Elevated = Color(0xFF1B1F1C)
    val Primary = Color(0xFFC87532)
    val Success = Color(0xFF7F9B62)
    val Error = Color(0xFFD95C52)
    val Text = Color(0xFFECE9E3)
    val Secondary = Color(0xFFAAA8A2)
}
