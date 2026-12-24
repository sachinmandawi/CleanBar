package com.cleanbar.hider.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private data class SnowflakeSpec(
    val baseXFraction: Float,
    val startYFraction: Float,
    val speedPerSec: Float,
    val swayAmplitudeDp: Float,
    val swayFreqRad: Float,
    val phase: Float,
    val radiusDp: Float,
    val rotSpeedDegPerSec: Float,
    val isDot: Boolean,
    val isAlt: Boolean
)

/**
 * Returns true during the Christmas window: Dec 20 through Dec 27 (inclusive).
 * Outside this window, seasonal UI and animations are completely unmounted.
 */
internal fun isChristmasSeason(month1Based: Int, dayOfMonth: Int): Boolean =
    month1Based == 12 && dayOfMonth in 20..27

fun isChristmasSeasonNow(): Boolean {
    val cal = Calendar.getInstance()
    return isChristmasSeason(
        month1Based = cal.get(Calendar.MONTH) + 1,
        dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
    )
}

/**
 * Soft-tinted red "Merry Xmas" pill matching CleanBar's approved seasonal header look.
 */
@Composable
fun MerryXmasPill(
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isDark) Color(0x24F87171) else Color(0x1ADC2626)
    val borderColor = if (isDark) Color(0x42F87171) else Color(0x38DC2626)
    val fgColor = if (isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.5.dp)
    ) {
        Canvas(modifier = Modifier.size(10.5.dp)) {
            drawCrystalFlake(
                center = center,
                radius = size.minDimension * 0.46f,
                rotationDeg = 0f,
                color = fgColor,
                strokeWidth = 1.25.dp.toPx()
            )
        }
        Text(
            text = "Merry Xmas",
            color = fgColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Lightweight bobbing Santa hat overlay perched on top of the "CleanBar" wordmark.
 * Driven via [withFrameNanos] so it still moves gently when Android's animator scale is 0x.
 */
@Composable
fun SantaHatOverlay(modifier: Modifier = Modifier) {
    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var startNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos < 0L) startNanos = frameNanos
                timeSec = (frameNanos - startNanos) / 1_000_000_000f
            }
        }
    }

    Canvas(modifier = modifier.size(width = 23.dp, height = 19.dp)) {
        val w = size.width
        val h = size.height
        val wave = sin(timeSec * (2.0 * PI / 2.8)).toFloat()
        val angleDeg = -14.5f + wave * 3.5f
        val pivot = Offset(w * 0.34f, h * 0.80f)

        rotate(degrees = angleDeg, pivot = pivot) {
            // Red cone body
            val hatBody = Path().apply {
                moveTo(w * 0.16f, h * 0.74f)
                cubicTo(w * 0.20f, h * 0.30f, w * 0.54f, h * 0.10f, w * 0.84f, h * 0.30f)
                cubicTo(w * 0.76f, h * 0.42f, w * 0.72f, h * 0.58f, w * 0.72f, h * 0.74f)
                close()
            }
            drawPath(hatBody, color = Color(0xFFDC2626))

            // Drooping tail tip
            val tail = Path().apply {
                moveTo(w * 0.75f, h * 0.28f)
                cubicTo(w * 0.86f, h * 0.32f, w * 0.90f, h * 0.46f, w * 0.87f, h * 0.54f)
            }
            drawPath(
                tail,
                color = Color(0xFFDC2626),
                style = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
            )

            // White pom-pom
            drawCircle(
                color = Color.White,
                radius = w * 0.095f,
                center = Offset(w * 0.88f, h * 0.56f)
            )

            // White fur brim
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(w * 0.09f, h * 0.67f),
                size = Size(w * 0.68f, h * 0.20f),
                cornerRadius = CornerRadius(h * 0.10f, h * 0.10f)
            )
            drawRoundRect(
                color = Color(0x18000000),
                topLeft = Offset(w * 0.09f, h * 0.67f),
                size = Size(w * 0.68f, h * 0.20f),
                cornerRadius = CornerRadius(h * 0.10f, h * 0.10f),
                style = Stroke(width = 0.6.dp.toPx())
            )
        }
    }
}

/**
 * Non-interactive rotating crystal snowflakes + subtle dots overlay.
 * Uses Choreographer display frames ([withFrameNanos]) so animation stays smooth
 * even when Android's animator_duration_scale is set to Off (0x), and pauses
 * automatically while the app is in the background.
 */
@Composable
fun ChristmasSnowOverlay(
    isDark: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val flakes = remember {
        val rng = Random(20261225)
        List(24) { i ->
            SnowflakeSpec(
                baseXFraction = ((i + 0.5f) / 24f + (rng.nextFloat() - 0.5f) * 0.04f).coerceIn(0.02f, 0.98f),
                startYFraction = rng.nextFloat(),
                speedPerSec = 0.085f + rng.nextFloat() * 0.095f,
                swayAmplitudeDp = 8f + rng.nextFloat() * 12f,
                swayFreqRad = 0.9f + rng.nextFloat() * 0.9f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                radiusDp = 3.8f + rng.nextFloat() * 2.8f,
                rotSpeedDegPerSec = (if (i % 2 == 0) 1f else -1f) * (28f + rng.nextFloat() * 36f),
                isDot = i % 5 == 0,
                isAlt = i % 3 == 1
            )
        }
    }

    var timeSec by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var startNanos = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos < 0L) startNanos = frameNanos
                timeSec = (frameNanos - startNanos) / 1_000_000_000f
            }
        }
    }

    val primaryColor = if (isDark) Color(0xD6F0F9FF) else accentColor.copy(alpha = 0.42f)
    val altColor = if (isDark) Color(0xB3BAE6FD) else accentColor.copy(alpha = 0.26f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val padPx = 22.dp.toPx()
        val spanH = h + padPx * 2f

        for (f in flakes) {
            val progress = (f.startYFraction + timeSec * f.speedPerSec) % 1f
            val y = -padPx + progress * spanH
            val swayPx = sin(timeSec * f.swayFreqRad + f.phase) * f.swayAmplitudeDp.dp.toPx()
            val x = f.baseXFraction * w + swayPx
            val edgeAlpha = when {
                progress < 0.08f -> progress / 0.08f
                progress > 0.90f -> (1f - progress) / 0.10f
                else -> 1f
            }.coerceIn(0f, 1f)

            val baseColor = if (f.isAlt) altColor else primaryColor
            val color = baseColor.copy(alpha = baseColor.alpha * edgeAlpha)
            val center = Offset(x, y)

            if (f.isDot) {
                drawCircle(
                    color = color,
                    radius = (f.radiusDp * 0.46f).dp.toPx(),
                    center = center
                )
            } else {
                drawCrystalFlake(
                    center = center,
                    radius = f.radiusDp.dp.toPx(),
                    rotationDeg = timeSec * f.rotSpeedDegPerSec,
                    color = color,
                    strokeWidth = 1.05.dp.toPx()
                )
            }
        }
    }
}

private fun DrawScope.drawCrystalFlake(
    center: Offset,
    radius: Float,
    rotationDeg: Float,
    color: Color,
    strokeWidth: Float
) {
    val rad0 = rotationDeg * (PI / 180.0)
    for (k in 0 until 6) {
        val angle = rad0 + k * (PI / 3.0)
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()
        val end = Offset(center.x + dx * radius, center.y + dy * radius)
        drawLine(
            color = color,
            start = center,
            end = end,
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )

        // Small side barbs on each branch for crisp snowflake look
        if (radius >= 4.dp.toPx()) {
            val branchOrigin = Offset(
                center.x + dx * radius * 0.58f,
                center.y + dy * radius * 0.58f
            )
            val barbLen = radius * 0.30f
            val a1 = angle + 0.62
            val a2 = angle - 0.62
            drawLine(
                color = color,
                start = branchOrigin,
                end = Offset(
                    branchOrigin.x + cos(a1).toFloat() * barbLen,
                    branchOrigin.y + sin(a1).toFloat() * barbLen
                ),
                strokeWidth = strokeWidth * 0.85f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = color,
                start = branchOrigin,
                end = Offset(
                    branchOrigin.x + cos(a2).toFloat() * barbLen,
                    branchOrigin.y + sin(a2).toFloat() * barbLen
                ),
                strokeWidth = strokeWidth * 0.85f,
                cap = StrokeCap.Round
            )
        }
    }
}
