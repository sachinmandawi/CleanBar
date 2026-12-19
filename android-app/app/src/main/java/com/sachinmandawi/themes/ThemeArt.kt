package com.sachinmandawi.themes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Procedural Canvas wallpapers ported from AntiGem's 18 illustrated "world" themes
 * (7 light + 11 dark). Recorded into offscreen GPU graphics layers on Frame 1 for
 * instant rendering with zero blank flash and zero redraw cost during scrolling.
 */
fun themeHasArt(id: String): Boolean = artOf(id) != null

private fun artOf(id: String): (DrawScope.() -> Unit)? = when (id) {
    // Dark worlds
    "starry_night" -> DrawScope::starryNight
    "nebula" -> DrawScope::nebula
    "moonlit_lake" -> DrawScope::moonlitLake
    "ocean_dusk" -> DrawScope::oceanDusk
    "firefly_forest" -> DrawScope::fireflyForest
    "dune_night" -> DrawScope::duneNight
    "neon_skyline" -> DrawScope::neonSkyline
    "deep_sea" -> DrawScope::deepSea
    "ember_peaks" -> DrawScope::emberPeaks
    "winter_night" -> DrawScope::winterNight
    "twilight_peaks" -> DrawScope::twilightPeaks
    // Light worlds
    "mountain_mist" -> DrawScope::mountainMist
    "sunny_sky" -> DrawScope::sunnySky
    "green_meadow" -> DrawScope::greenMeadow
    "seaside" -> DrawScope::seaside
    "desert_dawn" -> DrawScope::desertDawn
    "lavender_fields" -> DrawScope::lavenderFields
    "autumn_leaves" -> DrawScope::autumnLeaves
    else -> null
}

@Composable
fun Modifier.themeCardWallpaper(spec: ThemeSpec): Modifier {
    val art = artOf(spec.id) ?: return this
    val density = LocalDensity.current
    val screenWidth = with(density) { LocalConfiguration.current.screenWidthDp.dp.toPx() }.coerceAtLeast(1f)
    return this.then(
        remember(spec.id, spec.bg, screenWidth) {
            Modifier.drawWithCache {
                val layer = obtainGraphicsLayer()
                layer.compositingStrategy = CompositingStrategy.Offscreen
                val w = size.width.toInt().coerceAtLeast(1)
                val h = size.height.toInt().coerceAtLeast(1)
                layer.record(size = IntSize(w, h)) {
                    drawRect(spec.bgColor)
                    val s = size.width / screenWidth
                    val own = drawContext.size
                    scale(s, s, pivot = Offset.Zero) {
                        drawContext.size = Size(screenWidth, own.height / s)
                        art()
                        drawContext.size = own
                    }
                }
                onDrawBehind { drawLayer(layer) }
            }
        }
    )
}

@Composable
fun Modifier.themeScreenWallpaper(
    themeId: String,
    baseColor: Color,
    alpha: Float = 1f
): Modifier {
    val art = artOf(themeId) ?: return this
    return this.then(
        remember(themeId, baseColor, alpha) {
            Modifier.drawWithCache {
                val layer = obtainGraphicsLayer()
                layer.compositingStrategy = CompositingStrategy.Offscreen
                val w = size.width.toInt().coerceAtLeast(1)
                val h = size.height.toInt().coerceAtLeast(1)
                layer.record(size = IntSize(w, h)) {
                    drawRect(baseColor)
                    art()
                    if (alpha < 1f) {
                        drawRect(baseColor.copy(alpha = (1f - alpha).coerceIn(0f, 1f)))
                    }
                }
                onDrawBehind { drawLayer(layer) }
            }
        }
    )
}

// ---------------------------------------------------------------------------
// Shared procedural drawing helpers
// ---------------------------------------------------------------------------

private val starTints = listOf(Color.White, Color(0xFFDCE4FF), Color(0xFFFFF1D6))

private fun DrawScope.starField(
    seed: Long,
    top: Float = 0f,
    bottom: Float = 1f,
    every: Float = 36f,
    maxAlpha: Float = 0.6f,
    tints: List<Color> = starTints
) {
    val rnd = java.util.Random(seed)
    val h = size.height * (bottom - top)
    val count = (size.width * h / (every.dp.toPx() * every.dp.toPx())).toInt().coerceIn(20, 300)
    repeat(count) {
        val p = Offset(rnd.nextFloat() * size.width, size.height * top + rnd.nextFloat() * h)
        val r = (0.5f + rnd.nextFloat() * rnd.nextFloat() * 1.2f).dp.toPx()
        drawCircle(tints[rnd.nextInt(tints.size)].copy(alpha = 0.15f + rnd.nextFloat() * (maxAlpha - 0.15f)), r, p)
    }
}

private fun DrawScope.glow(center: Offset, radius: Float, color: Color) {
    drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center, radius), radius, center)
}

private fun DrawScope.brightStars(
    seed: Long,
    count: Int,
    top: Float = 0f,
    bottom: Float = 0.6f,
    tint: Color = Color(0xFFDCE4FF)
) {
    val rnd = java.util.Random(seed)
    repeat(count) {
        val p = Offset(rnd.nextFloat() * size.width, size.height * (top + rnd.nextFloat() * (bottom - top)))
        glow(p, 9.dp.toPx(), tint.copy(alpha = 0.28f))
        val l = (4f + rnd.nextFloat() * 4f).dp.toPx()
        drawLine(tint.copy(alpha = 0.35f), p - Offset(l, 0f), p + Offset(l, 0f), strokeWidth = 0.8.dp.toPx())
        drawLine(tint.copy(alpha = 0.35f), p - Offset(0f, l), p + Offset(0f, l), strokeWidth = 0.8.dp.toPx())
        drawCircle(Color.White.copy(alpha = 0.8f), 1.4.dp.toPx(), p)
    }
}

private fun DrawScope.rollingRidge(base: Float, amp: Float, waves: Float, phase: Float, brush: Brush) {
    val y0 = size.height * base
    val path = Path().apply {
        moveTo(0f, size.height)
        lineTo(0f, y0)
        var x = 0f
        while (x <= size.width + 6f) {
            val t = x / size.width
            val y = y0 + amp * (0.65f * sin((t * waves * 2f * PI.toFloat()) + phase) + 0.35f * sin((t * waves * 3.3f * PI.toFloat()) + phase * 1.7f))
            lineTo(x, y)
            x += 6f
        }
        lineTo(size.width, size.height)
        close()
    }
    drawPath(path, brush)
}

private fun DrawScope.jaggedRidge(
    seed: Long,
    base: Float,
    minH: Float,
    maxH: Float,
    minW: Float,
    maxW: Float,
    brush: Brush
): List<Offset> {
    val rnd = java.util.Random(seed)
    val y0 = size.height * base
    val peaks = ArrayList<Offset>()
    val path = Path().apply {
        moveTo(0f, size.height)
        lineTo(0f, y0)
        var x = 0f
        while (x < size.width) {
            val w = (minW + rnd.nextFloat() * (maxW - minW)).dp.toPx()
            val peak = Offset(x + w * (0.4f + rnd.nextFloat() * 0.2f), y0 - (minH + rnd.nextFloat() * (maxH - minH)).dp.toPx())
            lineTo(x + (peak.x - x) * 0.55f, y0 - (y0 - peak.y) * (0.45f + rnd.nextFloat() * 0.25f))
            lineTo(peak.x, peak.y)
            peaks += peak
            lineTo(x + w, y0 - rnd.nextFloat() * 8.dp.toPx())
            x += w
        }
        lineTo(size.width, size.height)
        close()
    }
    drawPath(path, brush)
    return peaks
}

private fun DrawScope.pine(foot: Offset, h: Float, color: Color, snow: Color? = null) {
    val w = h * 0.42f
    drawRect(color, topLeft = Offset(foot.x - w * 0.06f, foot.y - h * 0.14f), size = Size(w * 0.12f, h * 0.14f))
    for (i in 0 until 3) {
        val tierBottom = foot.y - h * (0.12f + i * 0.24f)
        val tierTop = tierBottom - h * 0.42f
        val half = w * (0.5f - i * 0.12f)
        val tier = Path().apply {
            moveTo(foot.x, tierTop)
            lineTo(foot.x + half, tierBottom)
            lineTo(foot.x - half, tierBottom)
            close()
        }
        drawPath(tier, color)
        if (snow != null) {
            val cap = Path().apply {
                moveTo(foot.x, tierTop)
                lineTo(foot.x + half * 0.38f, tierTop + h * 0.16f)
                lineTo(foot.x - half * 0.38f, tierTop + h * 0.16f)
                close()
            }
            drawPath(cap, snow)
        }
    }
}

private fun DrawScope.cloud(c: Offset, w: Float, alpha: Float) {
    val h = w * 0.34f
    val shade = Color(0xFFD6E4F2).copy(alpha = alpha)
    val white = Color.White.copy(alpha = alpha)
    drawOval(shade, topLeft = Offset(c.x - w / 2f, c.y - h * 0.15f), size = Size(w, h * 0.55f))
    drawCircle(white, h * 0.55f, Offset(c.x - w * 0.22f, c.y))
    drawCircle(white, h * 0.75f, Offset(c.x + w * 0.02f, c.y - h * 0.25f))
    drawCircle(white, h * 0.5f, Offset(c.x + w * 0.27f, c.y + h * 0.02f))
    drawOval(white, topLeft = Offset(c.x - w / 2f, c.y - h * 0.05f), size = Size(w, h * 0.45f))
}

private fun DrawScope.leaf(c: Offset, len: Float, color: Color, turn: Float) {
    rotate(turn, c) {
        val p = Path().apply {
            moveTo(c.x, c.y - len / 2f)
            quadraticTo(c.x + len * 0.42f, c.y, c.x, c.y + len / 2f)
            quadraticTo(c.x - len * 0.42f, c.y, c.x, c.y - len / 2f)
            close()
        }
        drawPath(p, color)
        drawLine(Color.White.copy(alpha = 0.35f), Offset(c.x, c.y - len * 0.42f), Offset(c.x, c.y + len * 0.48f), strokeWidth = 0.8.dp.toPx())
    }
}

// ---------------------------------------------------------------------------
// 11 Dark world wallpapers
// ---------------------------------------------------------------------------

private fun DrawScope.starryNight() {
    drawRect(Brush.verticalGradient(listOf(Color(0x40050816), Color.Transparent), endY = size.height * 0.5f))
    val band = size.minDimension * 0.32f
    rotate(-32f, center) {
        drawRect(
            Brush.verticalGradient(
                0f to Color.Transparent, 0.5f to Color(0x1C9FB4FF), 1f to Color.Transparent,
                startY = center.y - band, endY = center.y + band
            ),
            topLeft = Offset(-size.width, center.y - band),
            size = Size(size.width * 3f, band * 2f)
        )
    }
    val rnd = java.util.Random(11)
    val area = size.width * size.height
    val count = (area / (34.dp.toPx() * 34.dp.toPx())).toInt().coerceIn(90, 320)
    repeat(count) {
        val p = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height)
        val r = (0.5f + rnd.nextFloat() * rnd.nextFloat() * 1.3f).dp.toPx()
        drawCircle(starTints[rnd.nextInt(starTints.size)].copy(alpha = 0.18f + rnd.nextFloat() * 0.45f), r, p)
    }
    repeat(7) {
        val p = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height)
        glow(p, 9.dp.toPx(), Color(0x40DCE4FF))
        drawCircle(Color.White.copy(alpha = 0.75f), 1.5.dp.toPx(), p)
    }
    val mc = Offset(size.width * 0.80f, size.height * 0.17f)
    val mr = 22.dp.toPx()
    glow(mc, mr * 3.2f, Color(0x2EFFE3A3))
    val moon = Path().apply {
        op(
            Path().apply { addOval(Rect(mc, mr)) },
            Path().apply { addOval(Rect(mc + Offset(mr * 0.48f, -mr * 0.22f), mr * 0.92f)) },
            PathOperation.Difference
        )
    }
    drawPath(moon, Color(0xFFFFE3A3).copy(alpha = 0.55f))
}

private fun DrawScope.nebula() {
    glow(Offset(size.width * 0.88f, size.height * 0.16f), size.width * 0.75f, Color(0x2EF472B6))
    glow(Offset(size.width * 0.12f, size.height * 0.30f), size.width * 0.80f, Color(0x26A855F7))
    glow(Offset(size.width * 0.75f, size.height * 0.78f), size.width * 0.65f, Color(0x1A22D3EE))
    glow(Offset(size.width * 0.30f, size.height * 0.92f), size.width * 0.60f, Color(0x1FC084FC))
    val rnd = java.util.Random(41)
    val wisps = listOf(Color(0xFFF472B6), Color(0xFFA855F7), Color(0xFF60A5FA))
    repeat(22) {
        val c = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height)
        glow(c, (40f + rnd.nextFloat() * 90f).dp.toPx(), wisps[rnd.nextInt(wisps.size)].copy(alpha = 0.06f))
    }
    starField(42, every = 30f, maxAlpha = 0.65f)
    brightStars(43, 6, 0f, 1f, Color(0xFFF5D0FE))
    val pc = Offset(size.width * 0.17f, size.height * 0.19f)
    val pr = 20.dp.toPx()
    glow(pc, pr * 2.6f, Color(0x22C084FC))
    drawCircle(Brush.linearGradient(listOf(Color(0xFFB99AF5), Color(0xFF3B2A6B)), pc - Offset(pr, pr), pc + Offset(pr, pr)), pr, pc, alpha = 0.75f)
    rotate(-18f, pc) {
        drawOval(Color(0xFFE9D5FF).copy(alpha = 0.45f), topLeft = Offset(pc.x - pr * 1.9f, pc.y - pr * 0.42f), size = Size(pr * 3.8f, pr * 0.84f), style = Stroke(width = 1.6.dp.toPx()))
    }
}

private fun DrawScope.moonlitLake() {
    starField(51, 0f, 0.7f, every = 46f, maxAlpha = 0.5f)
    val mc = Offset(size.width * 0.70f, size.height * 0.16f)
    val mr = 26.dp.toPx()
    glow(mc, mr * 5f, Color(0x24F5F1E1))
    drawCircle(Color(0xFFF5F1E1).copy(alpha = 0.72f), mr, mc)
    val rnd = java.util.Random(52)
    repeat(6) {
        val c = mc + Offset((rnd.nextFloat() - 0.5f) * mr * 1.2f, (rnd.nextFloat() - 0.5f) * mr * 1.2f)
        drawCircle(Color(0xFFB8B2A0).copy(alpha = 0.22f), (2f + rnd.nextFloat() * 4f).dp.toPx(), c)
    }
    val horizon = 0.70f
    rollingRidge(horizon - 0.05f, 18.dp.toPx(), 1.6f, 0.8f, Brush.verticalGradient(listOf(Color(0xFF1A2B47), Color(0xFF13203A)), startY = size.height * (horizon - 0.10f), endY = size.height * horizon))
    rollingRidge(horizon - 0.015f, 12.dp.toPx(), 2.4f, 2.2f, Brush.verticalGradient(listOf(Color(0xFF0E1830), Color(0xFF0A1428)), startY = size.height * (horizon - 0.06f), endY = size.height * horizon))
    val lakeTop = size.height * horizon
    drawRect(Brush.verticalGradient(listOf(Color(0xFF0F1D33), Color(0xFF0A1424)), startY = lakeTop, endY = size.height), topLeft = Offset(0f, lakeTop), size = Size(size.width, size.height - lakeTop))
    var y = lakeTop + 5.dp.toPx()
    var i = 0
    while (y < size.height) {
        val spread = (8f + i * 3.2f).dp.toPx()
        val w = (6f + rnd.nextFloat() * 18f).dp.toPx()
        val x = mc.x + (rnd.nextFloat() - 0.5f) * spread * 2f
        drawLine(Color(0xFFF5F1E1).copy(alpha = (0.45f - i * 0.018f).coerceAtLeast(0.08f)), Offset(x - w / 2f, y), Offset(x + w / 2f, y), strokeWidth = 1.4.dp.toPx())
        y += (3f + rnd.nextFloat() * 3f).dp.toPx()
        i++
    }
}

private fun DrawScope.oceanDusk() {
    drawRect(
        Brush.radialGradient(
            listOf(Color(0x33FF8A65), Color(0x14F472B6), Color.Transparent),
            center = Offset(size.width * 0.5f, -size.height * 0.02f),
            radius = size.maxDimension * 0.6f
        )
    )
    val waves = listOf(
        Triple(0.68f, Color(0x1A38BDF8), 0.0f),
        Triple(0.74f, Color(0x2214B8A6), 1.3f),
        Triple(0.80f, Color(0x2E0EA5E9), 2.4f)
    )
    for ((top, color, phase) in waves) {
        val y0 = size.height * top
        val amp = 9.dp.toPx()
        val len = size.width / 1.6f
        val path = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, y0)
            var x = 0f
            while (x <= size.width) {
                lineTo(x, y0 + amp * sin((x / len) * 2f * PI.toFloat() + phase))
                x += 6f
            }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path, color)
    }
    val rnd = java.util.Random(5)
    repeat(26) {
        val p = Offset(rnd.nextFloat() * size.width, size.height * (0.70f + rnd.nextFloat() * 0.16f))
        drawCircle(Color(0xFFFFE0C2).copy(alpha = 0.10f + rnd.nextFloat() * 0.18f), (0.6f + rnd.nextFloat()).dp.toPx(), p)
    }
}

private fun DrawScope.fireflyForest() {
    glow(Offset(size.width * 0.5f, size.height * 1.02f), size.width * 0.9f, Color(0x2484CC16))
    val tree = Color(0xF0050C08)
    val rnd = java.util.Random(61)
    for (side in listOf(-1f, 1f)) {
        repeat(3) { i ->
            val x = if (side < 0) (4f + i * 22f + rnd.nextFloat() * 8f).dp.toPx() else size.width - (4f + i * 22f + rnd.nextFloat() * 8f).dp.toPx()
            val top = size.height * (0.05f + rnd.nextFloat() * 0.25f)
            val trunkW = (5f + rnd.nextFloat() * 5f).dp.toPx()
            drawRect(tree, topLeft = Offset(x - trunkW / 2f, top), size = Size(trunkW, size.height - top))
            repeat(4) { k ->
                val cy = top + k * 34.dp.toPx() + rnd.nextFloat() * 12.dp.toPx()
                val r = (18f + rnd.nextFloat() * 16f).dp.toPx()
                drawCircle(tree, r, Offset(x + side * -r * 0.3f + (rnd.nextFloat() - 0.5f) * 14.dp.toPx(), cy))
            }
        }
    }
    rollingRidge(0.93f, 10.dp.toPx(), 3.2f, 0.4f, Brush.verticalGradient(listOf(Color(0xF2060E09), Color(0xFF040A06)), startY = size.height * 0.9f, endY = size.height))
    val fly = Color(0xFFD9F99D)
    repeat(46) {
        val edge = rnd.nextFloat() < 0.6f
        val x = if (edge) (if (rnd.nextBoolean()) rnd.nextFloat() * size.width * 0.28f else size.width * (0.72f + rnd.nextFloat() * 0.28f)) else rnd.nextFloat() * size.width
        val y = size.height * (0.15f + rnd.nextFloat() * rnd.nextFloat().coerceAtLeast(0.3f) * 0.85f).coerceAtMost(0.97f)
        val p = Offset(x, y)
        val a = 0.25f + rnd.nextFloat() * 0.35f
        glow(p, (6f + rnd.nextFloat() * 6f).dp.toPx(), fly.copy(alpha = a * 0.6f))
        drawCircle(fly.copy(alpha = a + 0.2f), 1.3.dp.toPx(), p)
    }
}

private fun DrawScope.duneNight() {
    starField(71, 0f, 0.70f, every = 32f, maxAlpha = 0.6f, tints = listOf(Color.White, Color(0xFFFFF1D6), Color(0xFFFFE4C4)))
    brightStars(72, 4, 0.05f, 0.5f, Color(0xFFFFF1D6))
    val mc = Offset(size.width * 0.20f, size.height * 0.15f)
    val mr = 18.dp.toPx()
    glow(mc, mr * 3.5f, Color(0x26FFE3A3))
    val moon = Path().apply {
        op(Path().apply { addOval(Rect(mc, mr)) }, Path().apply { addOval(Rect(mc + Offset(-mr * 0.45f, -mr * 0.2f), mr * 0.92f)) }, PathOperation.Difference)
    }
    drawPath(moon, Color(0xFFFFE3A3).copy(alpha = 0.6f))
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x1FF5B971)), startY = size.height * 0.52f, endY = size.height * 0.72f))
    val dunes = listOf(
        Triple(0.70f, Color(0xFF3A2A44), Color(0xFF2A1F35)),
        Triple(0.76f, Color(0xFF5A3B3E), Color(0xFF3B2630)),
        Triple(0.82f, Color(0xFF7A4E38), Color(0xFF4A2E26))
    )
    for ((i, d) in dunes.withIndex()) {
        val (base, light, dark) = d
        rollingRidge(base, (14f - i * 2f).dp.toPx(), 1.2f + i * 0.5f, 0.6f + i * 1.9f, Brush.verticalGradient(listOf(light.copy(alpha = 0.75f), dark.copy(alpha = 0.9f)), startY = size.height * (base - 0.03f), endY = size.height))
    }
}

private fun DrawScope.neonSkyline() {
    starField(81, 0f, 0.6f, every = 44f, maxAlpha = 0.5f)
    val horizon = size.height * 0.80f
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x33F472B6), Color(0x2622D3EE)), startY = size.height * 0.55f, endY = horizon))
    val sc = Offset(size.width * 0.5f, horizon - 18.dp.toPx())
    val sr = 62.dp.toPx()
    glow(sc, sr * 2.2f, Color(0x26FB923C))
    drawCircle(Brush.verticalGradient(listOf(Color(0xFFFDBA74), Color(0xFFF472B6)), startY = sc.y - sr, endY = sc.y + sr), sr, sc, alpha = 0.42f)
    var sy = sc.y + sr * 0.05f
    var gap = 2.dp.toPx()
    while (sy < sc.y + sr) {
        drawRect(Color(0xFF0F0B1E), topLeft = Offset(sc.x - sr, sy), size = Size(sr * 2f, gap))
        sy += gap + 6.dp.toPx()
        gap += 1.2.dp.toPx()
    }
    val rnd = java.util.Random(82)
    val building = Color(0xF707050F)
    val lights = listOf(Color(0xFFFDE68A), Color(0xFF67E8F9), Color(0xFFF9A8D4))
    var x = -6.dp.toPx()
    while (x < size.width) {
        val w = (18f + rnd.nextFloat() * 26f).dp.toPx()
        val top = horizon - (16f + rnd.nextFloat() * 78f).dp.toPx()
        drawRect(building, topLeft = Offset(x, top), size = Size(w - 2.dp.toPx(), size.height - top))
        if (rnd.nextFloat() < 0.25f) {
            drawLine(building, Offset(x + w / 2f, top), Offset(x + w / 2f, top - 14.dp.toPx()), strokeWidth = 1.5.dp.toPx())
            drawCircle(Color(0xFFF43F5E).copy(alpha = 0.8f), 1.6.dp.toPx(), Offset(x + w / 2f, top - 14.dp.toPx()))
        }
        var wy = top + 5.dp.toPx()
        while (wy < size.height - 4.dp.toPx()) {
            var wx = x + 4.dp.toPx()
            while (wx < x + w - 7.dp.toPx()) {
                if (rnd.nextFloat() < 0.22f) {
                    drawRect(lights[rnd.nextInt(lights.size)].copy(alpha = 0.35f + rnd.nextFloat() * 0.3f), topLeft = Offset(wx, wy), size = Size(2.5.dp.toPx(), 3.5.dp.toPx()))
                }
                wx += 6.dp.toPx()
            }
            wy += 8.dp.toPx()
        }
        x += w
    }
}

private fun DrawScope.deepSea() {
    drawRect(Brush.verticalGradient(listOf(Color(0x2E2DD4BF), Color.Transparent), endY = size.height * 0.5f))
    val rnd = java.util.Random(91)
    repeat(6) {
        val x = size.width * (0.05f + rnd.nextFloat() * 0.9f)
        val topW = (10f + rnd.nextFloat() * 20f).dp.toPx()
        val len = size.height * (0.45f + rnd.nextFloat() * 0.3f)
        val lean = (rnd.nextFloat() - 0.3f) * size.width * 0.25f
        val ray = Path().apply {
            moveTo(x - topW / 2f, 0f)
            lineTo(x + topW / 2f, 0f)
            lineTo(x + lean + topW * 2.2f, len)
            lineTo(x + lean - topW * 0.6f, len)
            close()
        }
        drawPath(ray, Brush.verticalGradient(listOf(Color(0x1FCFFAFE), Color.Transparent), startY = 0f, endY = len))
    }
    repeat(34) {
        val p = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height)
        val r = (1.5f + rnd.nextFloat() * rnd.nextFloat() * 5f).dp.toPx()
        val a = 0.18f + rnd.nextFloat() * 0.2f
        drawCircle(Color(0xFFCFFAFE).copy(alpha = a), r, p, style = Stroke(width = 1.dp.toPx()))
        drawCircle(Color.White.copy(alpha = a), r * 0.28f, p + Offset(-r * 0.35f, -r * 0.35f))
    }
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x40103A3A)), startY = size.height * 0.88f, endY = size.height))
    val kelp = listOf(Color(0xFF14532D), Color(0xFF166534), Color(0xFF0F766E))
    for (side in listOf(0f, 1f)) {
        repeat(5) {
            val x0 = if (side == 0f) (6f + rnd.nextFloat() * 70f).dp.toPx() else size.width - (6f + rnd.nextFloat() * 70f).dp.toPx()
            val h = size.height * (0.18f + rnd.nextFloat() * 0.22f)
            val sway = (8f + rnd.nextFloat() * 10f).dp.toPx()
            val strand = Path().apply {
                moveTo(x0, size.height)
                var t = 0f
                while (t <= 1f) {
                    lineTo(x0 + sway * sin(t * 3f * PI.toFloat() + side * 2f), size.height - h * t)
                    t += 0.04f
                }
            }
            drawPath(strand, kelp[rnd.nextInt(kelp.size)].copy(alpha = 0.6f), style = Stroke(width = (3f + rnd.nextFloat() * 3f).dp.toPx()))
        }
    }
}

private fun DrawScope.emberPeaks() {
    glow(Offset(size.width * 0.3f, 0f), size.width * 0.7f, Color(0x1A57534E))
    starField(101, 0f, 0.45f, every = 60f, maxAlpha = 0.4f, tints = listOf(Color(0xFFFFE4C4), Color.White))
    glow(Offset(size.width * 0.5f, size.height * 0.86f), size.width * 0.95f, Color(0x40F97316))
    glow(Offset(size.width * 0.62f, size.height * 0.80f), size.width * 0.45f, Color(0x33F43F5E))
    jaggedRidge(102, 0.80f, 40f, 110f, 70f, 130f, Brush.verticalGradient(listOf(Color(0xE61A0F0C), Color(0xF20A0605)), startY = size.height * 0.62f, endY = size.height))
    val front = jaggedRidge(103, 0.88f, 18f, 60f, 50f, 100f, Brush.verticalGradient(listOf(Color(0xF20D0806), Color(0xFF070403)), startY = size.height * 0.78f, endY = size.height))
    front.minByOrNull { it.y }?.let { peak ->
        val lava = Path().apply {
            moveTo(peak.x, peak.y + 2.dp.toPx())
            var y = peak.y
            var x = peak.x
            val rnd = java.util.Random(104)
            while (y < size.height) {
                y += 10.dp.toPx()
                x += (rnd.nextFloat() - 0.4f) * 8.dp.toPx()
                lineTo(x, y)
            }
        }
        drawPath(lava, Color(0xFFFB923C).copy(alpha = 0.22f), style = Stroke(width = 6.dp.toPx()))
        drawPath(lava, Color(0xFFFDBA74).copy(alpha = 0.55f), style = Stroke(width = 1.8.dp.toPx()))
    }
    val rnd = java.util.Random(105)
    val embers = listOf(Color(0xFFFB923C), Color(0xFFFDBA74), Color(0xFFF43F5E))
    repeat(48) {
        val p = Offset(rnd.nextFloat() * size.width, size.height * (1f - rnd.nextFloat() * rnd.nextFloat() * 0.85f))
        val c = embers[rnd.nextInt(embers.size)]
        val a = 0.25f + rnd.nextFloat() * 0.4f
        glow(p, 4.dp.toPx(), c.copy(alpha = a * 0.5f))
        drawCircle(c.copy(alpha = a), (0.8f + rnd.nextFloat()).dp.toPx(), p)
    }
}

private fun DrawScope.winterNight() {
    val mc = Offset(size.width * 0.22f, size.height * 0.15f)
    glow(mc, 80.dp.toPx(), Color(0x22E0F2FE))
    drawCircle(Color(0xFFF1F5F9).copy(alpha = 0.55f), 16.dp.toPx(), mc)
    starField(111, 0f, 0.5f, every = 56f, maxAlpha = 0.4f)
    rollingRidge(0.73f, 20.dp.toPx(), 0.9f, 2.6f, Brush.verticalGradient(listOf(Color(0x30E0ECFA), Color(0x1AE0ECFA)), startY = size.height * 0.69f, endY = size.height))
    rollingRidge(0.80f, 14.dp.toPx(), 1.3f, 0.7f, Brush.verticalGradient(listOf(Color(0x47E8F0FA), Color(0x2EE8F0FA)), startY = size.height * 0.76f, endY = size.height))
    val rnd = java.util.Random(112)
    val pineColor = Color(0xE606101C)
    val snowCap = Color(0xB3F1F5F9)
    repeat(7) { i ->
        val left = i % 2 == 0
        val x = if (left) (8f + rnd.nextFloat() * 110f).dp.toPx() else size.width - (8f + rnd.nextFloat() * 110f).dp.toPx()
        val foot = size.height * (0.78f + rnd.nextFloat() * 0.05f)
        pine(Offset(x, foot), (36f + rnd.nextFloat() * 34f).dp.toPx(), pineColor, snowCap)
    }
    val cx = size.width * 0.66f
    val cy = size.height * 0.79f
    val cw = 30.dp.toPx()
    val ch = 20.dp.toPx()
    drawRect(Color(0xF00A1220), topLeft = Offset(cx - cw / 2f, cy - ch), size = Size(cw, ch))
    val roof = Path().apply {
        moveTo(cx - cw * 0.62f, cy - ch)
        lineTo(cx, cy - ch - 15.dp.toPx())
        lineTo(cx + cw * 0.62f, cy - ch)
        close()
    }
    drawPath(roof, Color(0xD9E8F0FA))
    glow(Offset(cx + cw * 0.18f, cy - ch * 0.5f), 18.dp.toPx(), Color(0x55FBBF24))
    drawRect(Color(0xFFFCD34D).copy(alpha = 0.85f), topLeft = Offset(cx + cw * 0.08f, cy - ch * 0.68f), size = Size(7.dp.toPx(), 6.dp.toPx()))
    repeat(130) {
        val p = Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * size.height)
        val r = (0.7f + rnd.nextFloat() * rnd.nextFloat() * 2f).dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.12f + rnd.nextFloat() * 0.35f), r, p)
    }
}

private fun DrawScope.twilightPeaks() {
    starField(121, 0f, 0.5f, every = 50f, maxAlpha = 0.5f)
    val venus = Offset(size.width * 0.14f, size.height * 0.64f)
    glow(venus, 14.dp.toPx(), Color(0x55FFF1D6))
    drawCircle(Color.White.copy(alpha = 0.85f), 2.dp.toPx(), venus)
    drawRect(
        Brush.verticalGradient(
            0f to Color.Transparent, 0.55f to Color(0x24F9A8D4), 1f to Color(0x38FDBA74),
            startY = size.height * 0.45f, endY = size.height * 0.80f
        ),
        topLeft = Offset(0f, size.height * 0.45f),
        size = Size(size.width, size.height * 0.35f)
    )
    jaggedRidge(122, 0.76f, 50f, 120f, 80f, 150f, Brush.verticalGradient(listOf(Color(0xB33B2F63), Color(0xCC2A2150)), startY = size.height * 0.6f, endY = size.height))
    jaggedRidge(123, 0.84f, 30f, 80f, 60f, 120f, Brush.verticalGradient(listOf(Color(0xE02A2150), Color(0xEB1E183D)), startY = size.height * 0.7f, endY = size.height))
    jaggedRidge(124, 0.91f, 16f, 46f, 40f, 90f, Brush.verticalGradient(listOf(Color(0xF219142F), Color(0xFF120F24)), startY = size.height * 0.82f, endY = size.height))
}

// ---------------------------------------------------------------------------
// 7 Light world wallpapers
// ---------------------------------------------------------------------------

private fun DrawScope.mountainMist() {
    val sun = Offset(size.width * 0.76f, size.height * 0.22f)
    glow(sun, 90.dp.toPx(), Color(0x40FFD89A))
    drawCircle(Color(0xFFFFE2B0).copy(alpha = 0.45f), 26.dp.toPx(), sun)
    val ridges = listOf(
        Triple(0.64f, Color(0xFF9FB3C8).copy(alpha = 0.22f), 21L),
        Triple(0.72f, Color(0xFF7F97B0).copy(alpha = 0.26f), 22L),
        Triple(0.80f, Color(0xFF5E7A96).copy(alpha = 0.30f), 23L)
    )
    for ((top, color, seed) in ridges) {
        val rnd = java.util.Random(seed)
        val base = size.height * top
        val path = Path().apply {
            moveTo(0f, size.height)
            var x = 0f
            lineTo(0f, base)
            while (x < size.width) {
                val w = (50f + rnd.nextFloat() * 70f).dp.toPx()
                val peak = base - (18f + rnd.nextFloat() * 46f).dp.toPx()
                lineTo(x + w * 0.5f, peak)
                lineTo(x + w, base - rnd.nextFloat() * 10.dp.toPx())
                x += w
            }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path, color)
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color(0x33F4F7FA), Color.Transparent), startY = base - 40.dp.toPx(), endY = base + 30.dp.toPx()),
            topLeft = Offset(0f, base - 40.dp.toPx()),
            size = Size(size.width, 70.dp.toPx())
        )
    }
}

private fun DrawScope.sunnySky() {
    drawRect(Brush.verticalGradient(listOf(Color(0x99CFE6FA), Color.Transparent), endY = size.height * 0.45f))
    val sun = Offset(size.width * 0.80f, size.height * 0.19f)
    glow(sun, 110.dp.toPx(), Color(0x55FFE3A3))
    drawCircle(Color(0xFFFFE8B5).copy(alpha = 0.85f), 24.dp.toPx(), sun)
    cloud(Offset(size.width * 0.28f, size.height * 0.18f), 130.dp.toPx(), 0.95f)
    cloud(Offset(size.width * 0.66f, size.height * 0.27f), 96.dp.toPx(), 0.85f)
    cloud(Offset(size.width * 0.12f, size.height * 0.34f), 70.dp.toPx(), 0.7f)
    cloud(Offset(size.width * 0.80f, size.height * 0.74f), 120.dp.toPx(), 0.9f)
    cloud(Offset(size.width * 0.25f, size.height * 0.80f), 150.dp.toPx(), 0.95f)
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x66DCEBFA)), startY = size.height * 0.7f, endY = size.height))
}

private fun DrawScope.greenMeadow() {
    drawRect(Brush.verticalGradient(listOf(Color(0x80D6ECFA), Color.Transparent), endY = size.height * 0.4f))
    glow(Offset(size.width * 0.2f, size.height * 0.1f), 90.dp.toPx(), Color(0x44FFE3A3))
    cloud(Offset(size.width * 0.62f, size.height * 0.17f), 100.dp.toPx(), 0.9f)
    cloud(Offset(size.width * 0.18f, size.height * 0.26f), 70.dp.toPx(), 0.75f)
    rollingRidge(0.66f, 16.dp.toPx(), 1.1f, 0.4f, Brush.verticalGradient(listOf(Color(0xCCD3E7C4), Color(0xCCC4DEB2)), startY = size.height * 0.62f, endY = size.height))
    val treeFoot = Offset(size.width * 0.72f, size.height * 0.665f)
    drawRect(Color(0xFF8A6E4B).copy(alpha = 0.7f), topLeft = Offset(treeFoot.x - 2.dp.toPx(), treeFoot.y - 22.dp.toPx()), size = Size(4.dp.toPx(), 22.dp.toPx()))
    drawCircle(Color(0xFF7DB56A).copy(alpha = 0.85f), 15.dp.toPx(), treeFoot - Offset(0f, 30.dp.toPx()))
    drawCircle(Color(0xFF8CC27A).copy(alpha = 0.85f), 11.dp.toPx(), treeFoot - Offset(9.dp.toPx(), 24.dp.toPx()))
    rollingRidge(0.73f, 14.dp.toPx(), 1.6f, 2.1f, Brush.verticalGradient(listOf(Color(0xD9B8D9A4), Color(0xD9A8CF92)), startY = size.height * 0.69f, endY = size.height))
    rollingRidge(0.80f, 12.dp.toPx(), 2.1f, 4.0f, Brush.verticalGradient(listOf(Color(0xE69CCB84), Color(0xE68BBF72)), startY = size.height * 0.76f, endY = size.height))
    val rnd = java.util.Random(201)
    val flowers = listOf(Color.White, Color(0xFFFFE08A), Color(0xFFF7B2D0), Color(0xFFC9B6F2))
    repeat(60) {
        val p = Offset(rnd.nextFloat() * size.width, size.height * (0.76f + rnd.nextFloat() * 0.1f))
        drawCircle(flowers[rnd.nextInt(flowers.size)].copy(alpha = 0.9f), (1.2f + rnd.nextFloat() * 1.3f).dp.toPx(), p)
    }
}

private fun DrawScope.seaside() {
    drawRect(Brush.verticalGradient(listOf(Color(0x80D3ECF6), Color.Transparent), endY = size.height * 0.45f))
    val sun = Offset(size.width * 0.78f, size.height * 0.14f)
    glow(sun, 90.dp.toPx(), Color(0x44FFE3A3))
    drawCircle(Color(0xFFFFEBC2).copy(alpha = 0.8f), 20.dp.toPx(), sun)
    val rnd = java.util.Random(301)
    repeat(5) {
        val p = Offset(size.width * (0.12f + rnd.nextFloat() * 0.6f), size.height * (0.10f + rnd.nextFloat() * 0.18f))
        val w = (6f + rnd.nextFloat() * 5f).dp.toPx()
        val gull = Path().apply {
            moveTo(p.x - w, p.y)
            quadraticTo(p.x - w * 0.5f, p.y - w * 0.6f, p.x, p.y)
            quadraticTo(p.x + w * 0.5f, p.y - w * 0.6f, p.x + w, p.y)
        }
        drawPath(gull, Color(0xFF5B7385).copy(alpha = 0.55f), style = Stroke(width = 1.4.dp.toPx()))
    }
    val seaTop = size.height * 0.68f
    drawRect(Brush.verticalGradient(listOf(Color(0xB3BFE6EE), Color(0xCC92D2E0)), startY = seaTop, endY = size.height * 0.80f), topLeft = Offset(0f, seaTop), size = Size(size.width, size.height * 0.12f))
    for (k in 0 until 5) {
        val y = seaTop + (4f + k * 9f).dp.toPx()
        val wave = Path().apply {
            moveTo(0f, y)
            var x = 0f
            while (x <= size.width) {
                lineTo(x, y + 2.dp.toPx() * sin(x / 22.dp.toPx() + k * 1.3f))
                x += 6f
            }
        }
        drawPath(wave, Color.White.copy(alpha = 0.45f - k * 0.05f), style = Stroke(width = 1.2.dp.toPx()))
    }
    rollingRidge(0.79f, 6.dp.toPx(), 2.5f, 1.0f, Brush.verticalGradient(listOf(Color(0xE6F5E6CA), Color(0xE6EBD5AE)), startY = size.height * 0.77f, endY = size.height))
    val foamY = size.height * 0.79f
    val foam = Path().apply {
        moveTo(0f, foamY)
        var x = 0f
        while (x <= size.width) {
            val t = x / size.width
            lineTo(x, foamY + 6.dp.toPx() * (0.65f * sin((t * 2.5f * 2f * PI.toFloat()) + 1.0f) + 0.35f * sin((t * 2.5f * 3.3f * PI.toFloat()) + 1.7f)))
            x += 6f
        }
    }
    drawPath(foam, Color.White.copy(alpha = 0.85f), style = Stroke(width = 2.5.dp.toPx()))
}

private fun DrawScope.desertDawn() {
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x66FBD3B0), Color(0x33FBD3B0)), startY = size.height * 0.40f, endY = size.height * 0.72f))
    val sun = Offset(size.width * 0.64f, size.height * 0.64f)
    glow(sun, 140.dp.toPx(), Color(0x55FFD9A8))
    drawCircle(Color(0xFFFFD9A8).copy(alpha = 0.75f), 42.dp.toPx(), sun)
    val rnd = java.util.Random(401)
    repeat(4) {
        val p = Offset(size.width * (0.15f + rnd.nextFloat() * 0.4f), size.height * (0.18f + rnd.nextFloat() * 0.12f))
        val w = (5f + rnd.nextFloat() * 4f).dp.toPx()
        val bird = Path().apply {
            moveTo(p.x - w, p.y)
            quadraticTo(p.x - w * 0.5f, p.y - w * 0.6f, p.x, p.y)
            quadraticTo(p.x + w * 0.5f, p.y - w * 0.6f, p.x + w, p.y)
        }
        drawPath(bird, Color(0xFF8C6A52).copy(alpha = 0.5f), style = Stroke(width = 1.3.dp.toPx()))
    }
    val dunes = listOf(
        Triple(0.68f, Color(0xFFF3DABA), 0.5f),
        Triple(0.74f, Color(0xFFEDC79A), 2.2f),
        Triple(0.80f, Color(0xFFE2B07C), 3.7f)
    )
    for ((i, d) in dunes.withIndex()) {
        val (base, color, phase) = d
        rollingRidge(base, (13f - i * 2f).dp.toPx(), 1.1f + i * 0.4f, phase, Brush.verticalGradient(listOf(color.copy(alpha = 0.9f), color.copy(alpha = 0.95f)), startY = size.height * (base - 0.03f), endY = size.height))
    }
}

private fun DrawScope.lavenderFields() {
    drawRect(Brush.verticalGradient(listOf(Color(0x66F6DCEB), Color.Transparent), endY = size.height * 0.45f))
    glow(Offset(size.width * 0.25f, size.height * 0.58f), 120.dp.toPx(), Color(0x44FFE3C4))
    cloud(Offset(size.width * 0.70f, size.height * 0.18f), 100.dp.toPx(), 0.8f)
    rollingRidge(0.63f, 10.dp.toPx(), 1.2f, 1.1f, Brush.verticalGradient(listOf(Color(0x99D9CDEB), Color(0x99CFC1E6)), startY = size.height * 0.6f, endY = size.height))
    val horizon = size.height * 0.665f
    drawRect(Brush.verticalGradient(listOf(Color(0xCCD7E6C8), Color(0xCCC5DBB2)), startY = horizon, endY = size.height), topLeft = Offset(0f, horizon), size = Size(size.width, size.height - horizon))
    val vp = Offset(size.width * 0.5f, horizon)
    val bottom = size.height * 0.86f
    val rows = 11
    for (i in 0 until rows) {
        val x0 = -size.width * 0.6f + i * (size.width * 2.2f / (rows - 1))
        val half = size.width * 0.07f
        val row = Path().apply {
            moveTo(vp.x + (x0 - vp.x) * 0.02f, horizon + 1f)
            lineTo(x0 - half, bottom)
            lineTo(x0 + half, bottom)
            close()
        }
        drawPath(row, Brush.verticalGradient(listOf(Color(0x80C4A8EC), Color(0xE6A584DB)), startY = horizon, endY = bottom))
    }
    val rnd = java.util.Random(501)
    repeat(70) {
        val t = 0.55f + rnd.nextFloat() * 0.45f
        val i = rnd.nextInt(rows)
        val x0 = -size.width * 0.6f + i * (size.width * 2.2f / (rows - 1))
        val x = vp.x + (x0 - vp.x) * t + (rnd.nextFloat() - 0.5f) * size.width * 0.12f * t
        val y = horizon + (bottom - horizon) * t
        drawCircle(Color(0xFF9B72D6).copy(alpha = 0.7f), (1f + t * 1.6f).dp.toPx(), Offset(x, y))
    }
}

private fun DrawScope.autumnLeaves() {
    drawRect(Brush.verticalGradient(listOf(Color(0x55FCE3C8), Color.Transparent), endY = size.height * 0.4f))
    val colors = listOf(Color(0xFFE07A3A), Color(0xFFD1492E), Color(0xFFE9A93B), Color(0xFFB8572E))
    val branch = Path().apply {
        moveTo(-6.dp.toPx(), size.height * 0.15f)
        quadraticTo(size.width * 0.25f, size.height * 0.18f, size.width * 0.48f, size.height * 0.14f)
    }
    drawPath(branch, Color(0xFF7A5638).copy(alpha = 0.75f), style = Stroke(width = 3.dp.toPx()))
    val rnd = java.util.Random(601)
    repeat(14) {
        val t = rnd.nextFloat()
        val x = size.width * 0.48f * t
        val y = size.height * (0.15f + 0.03f * sin(t * PI.toFloat())) + (rnd.nextFloat() - 0.3f) * 18.dp.toPx()
        leaf(Offset(x, y), (13f + rnd.nextFloat() * 8f).dp.toPx(), colors[rnd.nextInt(colors.size)].copy(alpha = 0.75f), rnd.nextFloat() * 360f)
    }
    repeat(22) {
        val side = rnd.nextFloat() < 0.65f
        val x = if (side) (if (rnd.nextBoolean()) rnd.nextFloat() * size.width * 0.22f else size.width * (0.78f + rnd.nextFloat() * 0.22f)) else rnd.nextFloat() * size.width
        val p = Offset(x, size.height * (0.20f + rnd.nextFloat() * 0.55f))
        leaf(p, (9f + rnd.nextFloat() * 7f).dp.toPx(), colors[rnd.nextInt(colors.size)].copy(alpha = 0.45f + rnd.nextFloat() * 0.2f), rnd.nextFloat() * 360f)
    }
    rollingRidge(0.72f, 14.dp.toPx(), 1.3f, 0.9f, Brush.verticalGradient(listOf(Color(0x99F0C9A0), Color(0x99E8B88A)), startY = size.height * 0.68f, endY = size.height))
    rollingRidge(0.79f, 12.dp.toPx(), 1.9f, 2.7f, Brush.verticalGradient(listOf(Color(0xCCE3A877), Color(0xCCD99560)), startY = size.height * 0.76f, endY = size.height))
    repeat(30) {
        val p = Offset(rnd.nextFloat() * size.width, size.height * (0.80f + rnd.nextFloat() * 0.06f))
        leaf(p, (6f + rnd.nextFloat() * 4f).dp.toPx(), colors[rnd.nextInt(colors.size)].copy(alpha = 0.7f), rnd.nextFloat() * 360f)
    }
}
