package ua.codex.greenhouseswidget

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class SettingsActionState {
    Idle,
    Sending,
    Verifying,
    Applied,
    Error,
}

private val SettingsBackground = Color(0xFF0D0F0E)
private val SettingsSurface = Color(0xFF151816)
private val SettingsBlue = Color(0xFFC87532)
private val SettingsAmber = Color(0xFFFFB13B)
private val SettingsGreen = Color(0xFF7F9B62)
private val SettingsRed = Color(0xFFD95C52)
private val SettingsText = Color(0xFFECE9E3)

/**
 * Pure, externally state-driven settings action. Command acceptance, read-back verification,
 * result selection, and result hold timing belong to the caller.
 */
@Composable
internal fun SettingsActionButton(
    state: SettingsActionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = state == SettingsActionState.Idle,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressed = isPressed && enabled
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(18.dp)
    val seatShape = RoundedCornerShape(24.dp)
    val visuallyUnavailable = state == SettingsActionState.Idle && !enabled

    val appliedSurface = lerp(SettingsGreen.darken(0.13f), SettingsSurface, 0.22f)
    val stateColor = when (state) {
        SettingsActionState.Idle -> SettingsBlue
        SettingsActionState.Sending,
        SettingsActionState.Verifying -> SettingsAmber
        SettingsActionState.Applied -> appliedSurface
        SettingsActionState.Error -> SettingsRed
    }
    val buttonColor by animateColorAsState(
        targetValue = if (pressed) stateColor.darken(0.10f) else stateColor,
        animationSpec = if (pressed) tween(70) else tween(180),
        label = "settings-action-color",
    )
    val contentColorTarget = when (state) {
        SettingsActionState.Sending,
        SettingsActionState.Verifying -> SettingsBackground
        SettingsActionState.Applied -> lerp(SettingsGreen, Color.White, 0.32f)
        SettingsActionState.Idle,
        SettingsActionState.Error -> SettingsText
    }
    val contentColor by animateColorAsState(
        targetValue = contentColorTarget,
        animationSpec = tween(160),
        label = "settings-action-content-color",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = pressAnimationSpec(pressed),
        label = "settings-action-scale",
    )
    val translationY by animateDpAsState(
        targetValue = if (pressed) 4.dp else 0.dp,
        animationSpec = pressAnimationSpec(pressed),
        label = "settings-action-translation",
    )
    val elevation by animateDpAsState(
        targetValue = if (pressed) 0.5.dp else 7.5.dp,
        animationSpec = pressAnimationSpec(pressed),
        label = "settings-action-elevation",
    )
    val statusDescription = when (state) {
        SettingsActionState.Idle -> "Готово до застосування"
        SettingsActionState.Sending -> "Надсилання налаштувань"
        SettingsActionState.Verifying -> "Перевірка налаштувань"
        SettingsActionState.Applied -> "Налаштування застосовано"
        SettingsActionState.Error -> "Налаштування не збережено"
    }

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 76.dp)
            .clip(seatShape)
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.62f), SettingsSurface),
                ),
            )
            .border(1.dp, Color.Black.copy(alpha = 0.78f), seatShape)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    this.translationY = translationY.toPx()
                    alpha = if (visuallyUnavailable) 0.46f else 1f
                }
                .shadow(elevation, shape, clip = false)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            lerp(buttonColor, Color.White, 0.12f),
                            buttonColor,
                            lerp(buttonColor, Color.Black, 0.22f),
                        ),
                    ),
                )
                .border(1.dp, lerp(buttonColor, Color.White, 0.20f), shape)
                .semantics {
                    stateDescription = statusDescription
                    liveRegion = LiveRegionMode.Polite
                }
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
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(1.dp)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(17.dp)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = if (pressed) 0.04f else 0.17f)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.Black.copy(alpha = if (pressed) 0.22f else 0.45f)),
            )
            SettingsActionContent(state, contentColor)
        }
    }
}

@Composable
private fun <T> pressAnimationSpec(pressed: Boolean) = if (pressed) {
    tween<T>(durationMillis = 70)
} else {
    spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 1_300f,
    )
}

@Composable
private fun SettingsActionContent(state: SettingsActionState, color: Color) {
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (state) {
            SettingsActionState.Idle -> SettingsLabel("Застосувати", color)
            SettingsActionState.Sending -> {
                SettingsSpinner(color)
                Spacer(Modifier.width(10.dp))
                SettingsLabel("Надсилання...", color)
            }
            SettingsActionState.Verifying -> {
                SettingsSpinner(color)
                Spacer(Modifier.width(10.dp))
                SettingsLabel("Перевірка...", color)
            }
            SettingsActionState.Applied -> {
                SettingsCheckmark(color)
                Spacer(Modifier.width(10.dp))
                SettingsLabel("Застосовано", color)
            }
            SettingsActionState.Error -> {
                SettingsCross(color)
                Spacer(Modifier.width(10.dp))
                SettingsLabel("Не збережено", color)
            }
        }
    }
}

@Composable
private fun SettingsSpinner(color: Color) {
    val transition = rememberInfiniteTransition(label = "settings-spinner")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 760, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "settings-spinner-rotation",
    )
    Canvas(
        modifier = Modifier
            .size(18.dp)
            .graphicsLayer { rotationZ = rotation },
    ) {
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 276f,
            useCenter = false,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Composable
private fun SettingsLabel(text: String, color: Color) {
    BasicText(
        text = text,
        style = TextStyle(
            color = color,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
        ),
    )
}

@Composable
private fun SettingsCheckmark(color: Color) {
    var target by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { target = 1f }
    val progress by animateFloatAsState(target, tween(260), label = "settings-check-draw")
    val scale by animateFloatAsState(
        targetValue = if (target > 0f) 1f else 0.55f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = 1_100f,
        ),
        label = "settings-check-scale",
    )
    Canvas(
        Modifier
            .size(22.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = progress.coerceIn(0f, 1f)
            },
    ) {
        val firstStart = Offset(size.width * 0.10f, size.height * 0.52f)
        val joint = Offset(size.width * 0.40f, size.height * 0.78f)
        val end = Offset(size.width * 0.90f, size.height * 0.22f)
        val firstProgress = (progress / 0.42f).coerceIn(0f, 1f)
        val secondProgress = ((progress - 0.42f) / 0.58f).coerceIn(0f, 1f)
        drawLine(
            color,
            firstStart,
            firstStart.lerpTo(joint, firstProgress),
            2.6.dp.toPx(),
            StrokeCap.Round,
        )
        if (secondProgress > 0f) {
            drawLine(
                color,
                joint,
                joint.lerpTo(end, secondProgress),
                2.6.dp.toPx(),
                StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun SettingsCross(color: Color) {
    var target by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { target = 1f }
    val progress by animateFloatAsState(target, tween(220), label = "settings-cross")
    Canvas(Modifier.size(20.dp)) {
        val inset = size.width * 0.20f
        val far = size.width - inset
        drawLine(
            color,
            Offset(inset, inset),
            Offset(inset, inset).lerpTo(Offset(far, far), progress),
            2.5.dp.toPx(),
            StrokeCap.Round,
        )
        drawLine(
            color,
            Offset(far, inset),
            Offset(far, inset).lerpTo(Offset(inset, far), progress),
            2.5.dp.toPx(),
            StrokeCap.Round,
        )
    }
}

private fun Offset.lerpTo(other: Offset, fraction: Float): Offset = Offset(
    x = x + (other.x - x) * fraction,
    y = y + (other.y - y) * fraction,
)

private fun Color.darken(fraction: Float): Color {
    val multiplier = 1f - fraction.coerceIn(0f, 1f)
    return copy(red = red * multiplier, green = green * multiplier, blue = blue * multiplier)
}
