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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class SeasonalEvent {
    NONE,
    CHRISTMAS,
    NEW_YEAR,
    REPUBLIC_DAY
}

private data class ParticleSpec(
    val baseXFraction: Float,
    val startYFraction: Float,
    val speedPerSec: Float,
    val swayAmplitudeDp: Float,
    val swayFreqRad: Float,
    val phase: Float,
    val radiusDp: Float,
    val rotSpeedDegPerSec: Float,
    val kind: Int, // 0 = main glyph (flake/confetti), 1 = dot, 2 = sparkle
    val colorIndex: Int
)

/**
 * Pure date resolver (device local calendar):
 * - Dec 20..Dec 27: CHRISTMAS
 * - Dec 28..Dec 31 and Jan 1..Jan 5: NEW_YEAR
 * - Jan 24..Jan 27: REPUBLIC_DAY
 * - All other days: NONE (completely unmounted, 0% CPU)
 */
internal fun resolveSeasonalEvent(month1Based: Int, dayOfMonth: Int): SeasonalEvent = when {
    month1Based == 12 && dayOfMonth in 20..27 -> SeasonalEvent.CHRISTMAS
    (month1Based == 12 && dayOfMonth in 28..31) || (month1Based == 1 && dayOfMonth in 1..5) -> SeasonalEvent.NEW_YEAR
    month1Based == 1 && dayOfMonth in 24..27 -> SeasonalEvent.REPUBLIC_DAY
    else -> SeasonalEvent.NONE
}

fun currentSeasonalEvent(): SeasonalEvent {
    val cal = Calendar.getInstance()
    return resolveSeasonalEvent(
        month1Based = cal.get(Calendar.MONTH) + 1,
        dayOfMonth = cal.get(Calendar.DAY_OF_MONTH)
    )
}

@Composable
fun SeasonalHeaderPill(
    event: SeasonalEvent,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    if (event == SeasonalEvent.NONE) return
    val bgBrush = when (event) {
        SeasonalEvent.CHRISTMAS -> Brush.horizontalGradient(
            if (isDark) listOf(Color(0x24F87171), Color(0x24F87171))
            else listOf(Color(0x1ADC2626), Color(0x1ADC2626))
        )
        SeasonalEvent.NEW_YEAR -> Brush.horizontalGradient(
            if (isDark) listOf(Color(0x24FBBF24), Color(0x24FBBF24))
            else listOf(Color(0x1CD97706), Color(0x1CD97706))
        )
        SeasonalEvent.REPUBLIC_DAY -> Brush.horizontalGradient(
            if (isDark) listOf(Color(0x38FF9933), Color(0x18FFFFFF), Color(0x3D138808))
            else listOf(Color(0x29FF9933), Color(0xDBFFFFFF), Color(0x29138808))
        )
        SeasonalEvent.NONE -> return
    }
    val borderColor = when (event) {
        SeasonalEvent.CHRISTMAS -> if (isDark) Color(0x42F87171) else Color(0x38DC2626)
        SeasonalEvent.NEW_YEAR -> if (isDark) Color(0x4DFBBF24) else Color(0x42D97706)
        SeasonalEvent.REPUBLIC_DAY -> if (isDark) Color(0x4793C5FD) else Color(0x381D4ED8)
        SeasonalEvent.NONE -> return
    }
    val fgColor = when (event) {
        SeasonalEvent.CHRISTMAS -> if (isDark) Color(0xFFFCA5A5) else Color(0xFFDC2626)
        SeasonalEvent.NEW_YEAR -> if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309)
        SeasonalEvent.REPUBLIC_DAY -> if (isDark) Color(0xFFE2E8F0) else Color(0xFF1E3A8A)
        SeasonalEvent.NONE -> return
    }
    val chakraColor = if (isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8)
    val label = when (event) {
        SeasonalEvent.CHRISTMAS -> "Merry Xmas"
        SeasonalEvent.NEW_YEAR -> "Happy New Year"
        SeasonalEvent.REPUBLIC_DAY -> "Republic Day"
        SeasonalEvent.NONE -> return
    }
    val chakraAngle = if (event == SeasonalEvent.REPUBLIC_DAY) {
        val timeSec by rememberFrameClockSeconds()
        (timeSec * 36f) % 360f
    } else {
        0f
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bgBrush)
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.5.dp)
    ) {
        Canvas(modifier = Modifier.size(11.dp)) {
            when (event) {
                SeasonalEvent.CHRISTMAS -> drawCrystalFlake(
                    center = center,
                    radius = size.minDimension * 0.46f,
                    rotationDeg = 0f,
                    color = fgColor,
                    strokeWidth = 1.25.dp.toPx()
                )
                SeasonalEvent.NEW_YEAR -> drawFourPointSparkle(
                    center = center,
                    radius = size.minDimension * 0.48f,
                    rotationDeg = 0f,
                    color = fgColor
                )
                SeasonalEvent.REPUBLIC_DAY -> drawAshokaChakra(
                    center = center,
                    radius = size.minDimension * 0.46f,
                    rotationDeg = chakraAngle,
                    color = chakraColor,
                    spokeCount = 12
                )
                SeasonalEvent.NONE -> Unit
            }
        }
        Text(
            text = label,
            color = fgColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

/**
 * Lightweight bobbing Santa hat perched on top of the "CleanBar" wordmark (Dec 20–27).
 * Uses [withFrameNanos] so it still animates smoothly when animator_duration_scale is 0x.
 */
@Composable
fun SantaHatOverlay(modifier: Modifier = Modifier) {
    val timeSec by rememberFrameClockSeconds()

    Canvas(modifier = modifier.size(width = 23.dp, height = 19.dp)) {
        val w = size.width
        val h = size.height
        val wave = sin(timeSec * (2.0 * PI / 2.8)).toFloat()
        val angleDeg = -14.5f + wave * 3.5f
        val pivot = Offset(w * 0.34f, h * 0.80f)

        rotate(degrees = angleDeg, pivot = pivot) {
            val hatBody = Path().apply {
                moveTo(w * 0.16f, h * 0.74f)
                cubicTo(w * 0.20f, h * 0.30f, w * 0.54f, h * 0.10f, w * 0.84f, h * 0.30f)
                cubicTo(w * 0.76f, h * 0.42f, w * 0.72f, h * 0.58f, w * 0.72f, h * 0.74f)
                close()
            }
            drawPath(hatBody, color = Color(0xFFDC2626))

            val tail = Path().apply {
                moveTo(w * 0.75f, h * 0.28f)
                cubicTo(w * 0.86f, h * 0.32f, w * 0.90f, h * 0.46f, w * 0.87f, h * 0.54f)
            }
            drawPath(
                tail,
                color = Color(0xFFDC2626),
                style = Stroke(width = w * 0.085f, cap = StrokeCap.Round)
            )

            drawCircle(
                color = Color.White,
                radius = w * 0.095f,
                center = Offset(w * 0.88f, h * 0.56f)
            )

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
 * Twinkling golden 4-point sparkle beside the "CleanBar" wordmark (Dec 28–Jan 5).
 */
@Composable
fun NewYearSparkleOverlay(modifier: Modifier = Modifier) {
    val timeSec by rememberFrameClockSeconds()

    Canvas(modifier = modifier.size(13.dp)) {
        val pulse = (sin(timeSec * (2.0 * PI / 2.0)).toFloat() + 1f) * 0.5f
        val sc = 0.72f + pulse * 0.42f
        val alpha = 0.55f + pulse * 0.45f
        val rot = pulse * 22f
        scale(scale = sc, pivot = center) {
            drawFourPointSparkle(
                center = center,
                radius = size.minDimension * 0.48f,
                rotationDeg = rot,
                color = Color(0xFFF59E0B).copy(alpha = alpha)
            )
        }
    }
}

/**
 * Mini waving Indian tricolor flag beside the "CleanBar" wordmark (Jan 24–27).
 * Uses [withFrameNanos] so waving stays smooth even when animator scale is 0x.
 */
@Composable
fun WavingFlagOverlay(modifier: Modifier = Modifier) {
    val timeSec by rememberFrameClockSeconds()
    val wave = sin(timeSec * (2.0 * PI / 2.4)).toFloat()

    Canvas(
        modifier = modifier
            .size(width = 22.dp, height = 15.dp)
            .graphicsLayer {
                rotationY = 2f + wave * 10f
                rotationZ = -1f + wave * 1.6f
                cameraDistance = 8f * density
            }
            .clip(RoundedCornerShape(3.dp))
            .border(0.5.dp, Color(0x28000000), RoundedCornerShape(3.dp))
    ) {
        val stripeH = size.height / 3f
        drawRect(color = Color(0xFFFF9933), topLeft = Offset.Zero, size = Size(size.width, stripeH))
        drawRect(color = Color.White, topLeft = Offset(0f, stripeH), size = Size(size.width, stripeH))
        drawRect(color = Color(0xFF138808), topLeft = Offset(0f, stripeH * 2f), size = Size(size.width, stripeH))
        drawAshokaChakra(
            center = Offset(size.width / 2f, size.height / 2f),
            radius = stripeH * 0.36f,
            rotationDeg = 0f,
            color = Color(0xFF000080),
            spokeCount = 12
        )
    }
}

/**
 * Non-interactive seasonal full-screen particle overlay:
 * - CHRISTMAS: rotating crystal snowflakes + tiny dots
 * - NEW_YEAR: gentle tumbling confetti ribbons + golden sparkles + dots
 * - REPUBLIC_DAY: soft drifting saffron/white/green petals
 * Driven via [withFrameNanos] so animation works smoothly even with animator scale = 0x.
 */
@Composable
fun SeasonalParticlesOverlay(
    event: SeasonalEvent,
    isDark: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    if (event == SeasonalEvent.NONE) return

    val particles = remember(event) {
        val seed = when (event) {
            SeasonalEvent.CHRISTMAS -> 20261225
            SeasonalEvent.NEW_YEAR -> 20270101
            else -> 20270126
        }
        val count = if (event == SeasonalEvent.REPUBLIC_DAY) 22 else 24
        val rng = Random(seed)
        List(count) { i ->
            val kind = when (event) {
                SeasonalEvent.CHRISTMAS -> if (i % 5 == 0) 1 else 0
                SeasonalEvent.NEW_YEAR -> when {
                    i % 6 == 0 -> 2
                    i % 3 == 0 -> 1
                    else -> 0
                }
                SeasonalEvent.REPUBLIC_DAY -> 3 // tricolor petal
                SeasonalEvent.NONE -> 0
            }
            ParticleSpec(
                baseXFraction = ((i + 0.5f) / count + (rng.nextFloat() - 0.5f) * 0.04f).coerceIn(0.02f, 0.98f),
                startYFraction = rng.nextFloat(),
                speedPerSec = if (event == SeasonalEvent.NEW_YEAR) {
                    0.105f + rng.nextFloat() * 0.095f
                } else {
                    0.085f + rng.nextFloat() * 0.090f
                },
                swayAmplitudeDp = 8f + rng.nextFloat() * 14f,
                swayFreqRad = 0.9f + rng.nextFloat() * 0.9f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
                radiusDp = when (event) {
                    SeasonalEvent.CHRISTMAS -> 3.8f + rng.nextFloat() * 2.8f
                    SeasonalEvent.REPUBLIC_DAY -> 3.0f + rng.nextFloat() * 1.4f
                    else -> 4.2f + rng.nextFloat() * 2.2f
                },
                rotSpeedDegPerSec = (if (i % 2 == 0) 1f else -1f) * (
                    when (event) {
                        SeasonalEvent.CHRISTMAS -> 28f + rng.nextFloat() * 36f
                        SeasonalEvent.REPUBLIC_DAY -> 36f + rng.nextFloat() * 52f
                        else -> 55f + rng.nextFloat() * 75f
                    }
                ),
                kind = kind,
                colorIndex = i
            )
        }
    }

    val timeSec by rememberFrameClockSeconds()

    val xmasPrimary = if (isDark) Color(0xD6F0F9FF) else accentColor.copy(alpha = 0.42f)
    val xmasAlt = if (isDark) Color(0xB3BAE6FD) else accentColor.copy(alpha = 0.26f)
    val nyPalette = remember(isDark) {
        if (isDark) {
            listOf(
                Color(0xC7FCD34D),
                Color(0xC7F59E0B),
                Color(0xC7A78BFA),
                Color(0xC734D399),
                Color(0xC7F472B6),
                Color(0xC760A5FA)
            )
        } else {
            listOf(
                Color(0x94D97706),
                Color(0x94F59E0B),
                Color(0x947C3AED),
                Color(0x9416A34A),
                Color(0x94DB2777),
                Color(0x942563EB)
            )
        }
    }
    val triPalette = remember(isDark) {
        if (isDark) {
            listOf(Color(0xADFF9933), Color(0xADF8FAFC), Color(0xAD22C55E))
        } else {
            listOf(Color(0x70F97316), Color(0x7094A3B8), Color(0x7015803D))
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val padPx = 22.dp.toPx()
        val spanH = h + padPx * 2f

        for (p in particles) {
            val progress = (p.startYFraction + timeSec * p.speedPerSec) % 1f
            val y = -padPx + progress * spanH
            val swayPx = sin(timeSec * p.swayFreqRad + p.phase) * p.swayAmplitudeDp.dp.toPx()
            val x = p.baseXFraction * w + swayPx
            val edgeAlpha = when {
                progress < 0.08f -> progress / 0.08f
                progress > 0.90f -> (1f - progress) / 0.10f
                else -> 1f
            }.coerceIn(0f, 1f)

            val baseColor = when (event) {
                SeasonalEvent.CHRISTMAS -> if (p.colorIndex % 3 == 1) xmasAlt else xmasPrimary
                SeasonalEvent.NEW_YEAR -> nyPalette[p.colorIndex % nyPalette.size]
                SeasonalEvent.REPUBLIC_DAY -> triPalette[p.colorIndex % triPalette.size]
                SeasonalEvent.NONE -> Color.Transparent
            }
            val color = baseColor.copy(alpha = baseColor.alpha * edgeAlpha)
            val center = Offset(x, y)

            when {
                event == SeasonalEvent.REPUBLIC_DAY -> {
                    val sz = (p.radiusDp * 1.9f).dp.toPx()
                    rotate(degrees = timeSec * p.rotSpeedDegPerSec, pivot = center) {
                        val petal = Path().apply {
                            moveTo(center.x - sz * 0.45f, center.y)
                            quadraticBezierTo(center.x, center.y - sz * 0.72f, center.x + sz * 0.45f, center.y)
                            quadraticBezierTo(center.x, center.y + sz * 0.72f, center.x - sz * 0.45f, center.y)
                            close()
                        }
                        drawPath(petal, color = color)
                    }
                }
                event == SeasonalEvent.CHRISTMAS && p.kind == 1 -> {
                    drawCircle(
                        color = color,
                        radius = (p.radiusDp * 0.46f).dp.toPx(),
                        center = center
                    )
                }
                event == SeasonalEvent.CHRISTMAS -> {
                    drawCrystalFlake(
                        center = center,
                        radius = p.radiusDp.dp.toPx(),
                        rotationDeg = timeSec * p.rotSpeedDegPerSec,
                        color = color,
                        strokeWidth = 1.05.dp.toPx()
                    )
                }
                p.kind == 2 -> {
                    drawFourPointSparkle(
                        center = center,
                        radius = (p.radiusDp * 0.95f).dp.toPx(),
                        rotationDeg = timeSec * p.rotSpeedDegPerSec * 0.6f,
                        color = color
                    )
                }
                p.kind == 1 -> {
                    drawCircle(
                        color = color,
                        radius = (p.radiusDp * 0.42f).dp.toPx(),
                        center = center
                    )
                }
                else -> {
                    val rw = (p.radiusDp * 0.85f).dp.toPx()
                    val rh = (p.radiusDp * 1.45f).dp.toPx()
                    val flutter = abs(cos(timeSec * 3.1f + p.phase)).coerceAtLeast(0.28f)
                    rotate(degrees = timeSec * p.rotSpeedDegPerSec, pivot = center) {
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(center.x - (rw * flutter) / 2f, center.y - rh / 2f),
                            size = Size(rw * flutter, rh),
                            cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberFrameClockSeconds(): androidx.compose.runtime.State<Float> {
    val timeSec = remember { mutableFloatStateOf(0f) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNanos = 0L
            while (true) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        val dt = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                        timeSec.floatValue += dt
                    }
                    lastNanos = frameNanos
                }
            }
        }
    }
    return timeSec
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

private fun DrawScope.drawFourPointSparkle(
    center: Offset,
    radius: Float,
    rotationDeg: Float,
    color: Color
) {
    val inner = radius * 0.28f
    rotate(degrees = rotationDeg, pivot = center) {
        val path = Path().apply {
            moveTo(center.x, center.y - radius)
            lineTo(center.x + inner, center.y - inner)
            lineTo(center.x + radius, center.y)
            lineTo(center.x + inner, center.y + inner)
            lineTo(center.x, center.y + radius)
            lineTo(center.x - inner, center.y + inner)
            lineTo(center.x - radius, center.y)
            lineTo(center.x - inner, center.y - inner)
            close()
        }
        drawPath(path, color = color)
    }
}

private fun DrawScope.drawAshokaChakra(
    center: Offset,
    radius: Float,
    rotationDeg: Float,
    color: Color,
    spokeCount: Int
) {
    val rimWidth = (radius * 0.18f).coerceAtLeast(0.7f)
    drawCircle(
        color = color,
        radius = radius,
        center = center,
        style = Stroke(width = rimWidth)
    )
    val hubRadius = radius * 0.22f
    drawCircle(color = color, radius = hubRadius, center = center)
    val rad0 = rotationDeg * (PI / 180.0)
    val spokeStroke = (radius * 0.10f).coerceAtLeast(0.45f)
    for (k in 0 until spokeCount) {
        val angle = rad0 + k * (2.0 * PI / spokeCount)
        val dx = cos(angle).toFloat()
        val dy = sin(angle).toFloat()
        drawLine(
            color = color,
            start = Offset(center.x + dx * hubRadius, center.y + dy * hubRadius),
            end = Offset(center.x + dx * (radius - rimWidth * 0.35f), center.y + dy * (radius - rimWidth * 0.35f)),
            strokeWidth = spokeStroke,
            cap = StrokeCap.Round
        )
    }
}
