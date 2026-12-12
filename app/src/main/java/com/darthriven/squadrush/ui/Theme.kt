package com.darthriven.squadrush.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darthriven.squadrush.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

val Fredoka = FontFamily(
    Font(R.font.fredoka_medium, FontWeight.Medium),
    Font(R.font.fredoka_semibold, FontWeight.SemiBold),
    Font(R.font.fredoka_bold, FontWeight.Bold),
)
val Nunito = FontFamily(
    Font(R.font.nunito_bold, FontWeight.Bold),
    Font(R.font.nunito_extrabold, FontWeight.ExtraBold),
)

object Pal {
    val ink = Color(0xFF1B2140)
    val inkSoft = Color(0xFF5A6488)
    val cream = Color(0xFFF4F7FF)
    val creamDark = Color(0xFFDCE3F5)
    val card = Color(0xFFFFFFFF)
    val navy = Color(0xFF0F1630)
    val navy2 = Color(0xFF1A2550)
    val navy3 = Color(0xFF26346B)
    val blue = Color(0xFF3B82F6)
    val blueDark = Color(0xFF1D4FB8)
    val blueLight = Color(0xFF8EC5FF)
    val red = Color(0xFFEF4444)
    val redDark = Color(0xFFA91E1E)
    val redLight = Color(0xFFFF9A9A)
    val orange = Color(0xFFFF8A2A)
    val orangeDark = Color(0xFFC75F0B)
    val green = Color(0xFF22C55E)
    val greenDark = Color(0xFF15803D)
    val gold = Color(0xFFFFC83D)
    val goldDark = Color(0xFFC98E06)
    val purple = Color(0xFFA855F7)
    val purpleDark = Color(0xFF7027B8)
    val grey = Color(0xFF8C94B0)
    val greyDark = Color(0xFF5D6582)
    val hud = Color(0xCC0B1026)
}

fun title(size: TextUnit, color: Color = Color.White, weight: FontWeight = FontWeight.Bold) =
    TextStyle(fontFamily = Fredoka, fontWeight = weight, fontSize = size, color = color)

fun body(size: TextUnit = 14.sp, color: Color = Color.White, weight: FontWeight = FontWeight.Bold) =
    TextStyle(fontFamily = Nunito, fontWeight = weight, fontSize = size, color = color)

/** Chunky 3D game button: darker lip underneath, presses down, optional hold-to-repeat. */
@Composable
fun GameButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Pal.green,
    lip: Color = Pal.greenDark,
    enabled: Boolean = true,
    repeat: Boolean = false,
    corner: Dp = 14.dp,
    height: Dp = 44.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val click by rememberUpdatedState(onClick)
    val en by rememberUpdatedState(enabled)
    val scope = rememberCoroutineScope()
    val press by animateFloatAsState(if (pressed && enabled) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "press")
    val face = if (enabled) color else Pal.grey
    val under = if (enabled) lip else Pal.greyDark
    val lipPx = 4.dp
    Box(
        modifier
            .height(height)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    var job: Job? = null
                    if (en) {
                        click()
                        if (repeat) job = scope.launch {
                            delay(380)
                            var gap = 140L
                            while (true) {
                                if (en) click()
                                delay(gap)
                                gap = (gap * 0.9).toLong().coerceAtLeast(55)
                            }
                        }
                    }
                    waitForUpOrCancellation()
                    job?.cancel()
                    pressed = false
                }
            }
            .drawBehind {
                val r = CornerRadius(corner.toPx())
                val lipH = lipPx.toPx()
                drawRoundRect(under, topLeft = Offset(0f, lipH), size = Size(size.width, size.height - lipH), cornerRadius = r)
                val dy = press * lipH * 0.8f
                drawRoundRect(face, topLeft = Offset(0f, dy), size = Size(size.width, size.height - lipH), cornerRadius = r)
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent), startY = dy, endY = dy + size.height * 0.5f),
                    topLeft = Offset(3f, dy + 2f), size = Size(size.width - 6f, (size.height - lipH) * 0.45f), cornerRadius = r,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.padding(bottom = lipPx).fillMaxHeight().graphicsLayer { translationY = press * lipPx.toPx() * 0.8f },
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

@Composable
fun Pill(modifier: Modifier = Modifier, color: Color = Color(0x33000000), content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
fun Bar(
    fraction: Float,
    modifier: Modifier = Modifier,
    color: Color = Pal.green,
    track: Color = Color(0x22000000),
    height: Dp = 10.dp,
) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), label = "bar")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(track)
            .drawBehind {
                if (f > 0f) {
                    val w = (size.width * f).coerceAtLeast(size.height)
                    drawRoundRect(color, size = Size(w, size.height), cornerRadius = CornerRadius(size.height / 2))
                    drawRoundRect(
                        Color.White.copy(alpha = 0.35f), topLeft = Offset(size.height * 0.3f, size.height * 0.15f),
                        size = Size((w - size.height * 0.6f).coerceAtLeast(0f), size.height * 0.28f), cornerRadius = CornerRadius(size.height),
                    )
                }
            },
    )
}

@Composable
fun Card(modifier: Modifier = Modifier, color: Color = Pal.navy2, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(color)
            .border(2.dp, Color(0x33FFFFFF), RoundedCornerShape(18.dp))
            .padding(12.dp),
        content = content,
    )
}

@Composable
fun ButtonLabel(text: String, sub: String? = null, color: Color = Color.White) {
    androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = title(15.sp, color), textAlign = TextAlign.Center, maxLines = 1)
        if (sub != null) Text(sub, style = body(11.sp, color.copy(alpha = 0.9f)), maxLines = 1)
    }
}

/** Gentle pulsing scale for things that want attention. */
fun Modifier.pulse(active: Boolean, time: Float): Modifier =
    if (!active) this else this.scale(1f + 0.05f * kotlin.math.sin(time * 6f))
