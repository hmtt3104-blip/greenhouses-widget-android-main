package ua.codex.greenhouseswidget

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

private val LabSurface = Color(0xFF151816)
private val LabAccent = Color(0xFF98A66A)
private val LabSuccess = Color(0xFF7F9B62)
private val LabError = Color(0xFFD95C52)
private val LabText = Color(0xFFECE9E3)
private val LabSecondaryText = Color(0xFFAAA8A2)

private val ToggleShape = RoundedCornerShape(48.dp)
private val KnobShape = RoundedCornerShape(36.dp)
private val TrackHeight = 92.dp
private val KnobWidth = 132.dp
private val KnobHeight = 72.dp
private val TrackInset = 8.dp

@Composable
fun PhysicalModeToggle(
    isManual: Boolean,
    onModeChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val activeColor = if (isManual) LabError else LabSuccess
    var isPressed by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf<Float?>(null) }

    val settledFraction by animateFloatAsState(
        targetValue = if (isManual) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 560f,
        ),
        label = "mode position",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = if (isPressed) tween(70) else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 1_100f,
        ),
        label = "knob press scale",
    )
    val pressOffset by animateDpAsState(
        targetValue = if (isPressed) 2.dp else 0.dp,
        animationSpec = if (isPressed) tween(70) else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 1_100f,
        ),
        label = "knob press offset",
    )
    val knobElevation by animateDpAsState(
        targetValue = if (isPressed) 2.dp else 13.dp,
        animationSpec = if (isPressed) tween(70) else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 1_100f,
        ),
        label = "knob elevation",
    )

    BoxWithConstraints(
        modifier = modifier
            .widthIn(max = 340.dp)
            .height(108.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(TrackHeight)
            .shadow(
                elevation = 18.dp,
                shape = ToggleShape,
                ambientColor = Color.Black.copy(alpha = 0.72f),
                spotColor = Color.Black.copy(alpha = 0.92f),
            )
            .background(
                brush = Brush.verticalGradient(
                    0f to Color(0xFF242B25),
                    0.18f to LabSurface,
                    1f to Color(0xFF090C0A),
                ),
                shape = ToggleShape,
            )
            .border(2.dp, activeColor.copy(alpha = 0.82f), ToggleShape)
            .padding(TrackInset)
            .pointerInput(isManual) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    val startX = down.position.x
                    var lastX = startX
                    var dragged = false
                    var pointerDown = true

                    while (pointerDown) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        lastX = change.position.x
                        if (!dragged && abs(lastX - startX) > with(density) { 6.dp.toPx() }) {
                            dragged = true
                        }
                        if (dragged) {
                            val knobPx = with(density) { KnobWidth.toPx() }
                            val available = (size.width - knobPx).coerceAtLeast(1f)
                            dragFraction = ((lastX - knobPx / 2f) / available)
                                .coerceIn(0f, 1f)
                        }
                        pointerDown = change.pressed
                        change.consume()
                    }

                    isPressed = false
                    val requestedManual = if (dragged) {
                        (dragFraction ?: settledFraction) >= 0.5f
                    } else {
                        lastX >= size.width / 2f
                    }
                    dragFraction = null
                    if (requestedManual != isManual) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onModeChange(requestedManual)
                    }
                }
            },
        ) {
        val travel = (maxWidth - KnobWidth).coerceAtLeast(0.dp)
        val position = dragFraction ?: settledFraction
        val knobOffset = travel * position

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(ToggleShape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF090C0A), Color(0xFF151A16), Color(0xFF0B0E0C)),
                    ),
                )
                .border(1.dp, Color.Black.copy(alpha = 0.9f), ToggleShape),
        )

        BasicText(
            text = if (isManual) "Авто" else "Ручний",
            modifier = if (isManual) {
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 42.dp)
            } else {
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 34.dp)
            },
            style = TextStyle(
                color = LabSecondaryText.copy(alpha = 0.84f),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )

        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = knobOffset, y = pressOffset)
                .size(width = KnobWidth, height = KnobHeight)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }
                .shadow(
                    elevation = knobElevation,
                    shape = KnobShape,
                    ambientColor = if (isManual) {
                        LabError.copy(alpha = 0.20f)
                    } else {
                        LabSuccess.copy(alpha = 0.20f)
                    },
                    spotColor = Color.Black.copy(alpha = 0.95f),
                )
                .clip(KnobShape)
                .background(
                    Brush.verticalGradient(
                        colors = if (isPressed) {
                            listOf(
                                Color(0xFF242A25),
                                Color(0xFF1B201C),
                                Color(0xFF101411),
                            )
                        } else {
                            listOf(
                                Color(0xFF394239),
                                Color(0xFF252A26),
                                Color(0xFF171C18),
                            )
                        },
                    ),
                )
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        colors = if (isManual) {
                            listOf(
                                Color.White.copy(alpha = 0.22f),
                                LabError,
                                Color(0xFF7A303C),
                            )
                        } else {
                            listOf(
                                Color.White.copy(alpha = 0.22f),
                                LabSuccess,
                                LabAccent.copy(alpha = 0.38f),
                            )
                        },
                        start = Offset.Zero,
                        end = Offset.Infinite,
                    ),
                    shape = KnobShape,
                ),
        ) {
            BasicText(
                text = if (isManual) "Ручний" else "Авто",
                modifier = Modifier.align(Alignment.Center),
                style = TextStyle(
                    color = LabText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = (-10).dp, y = 10.dp)
                .size(12.dp)
                .shadow(
                    elevation = 7.dp,
                    shape = CircleShape,
                    ambientColor = activeColor.copy(alpha = 0.72f),
                    spotColor = activeColor.copy(alpha = 0.55f),
                )
                .clip(CircleShape)
                .background(Color(0xFF0B0F0C))
                .border(1.dp, activeColor.copy(alpha = 0.72f), CircleShape),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(6.dp)
                    .background(activeColor, CircleShape),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(2.dp)
                    .background(Color.White.copy(alpha = 0.72f), CircleShape),
            )
        }
    }
}
