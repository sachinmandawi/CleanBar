package com.sachinmandawi.donate

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Copy & link configuration for [DonateContent] and [DonateScreen].
 */
@Immutable
data class DonateConfig(
    val appName: String,
    val buyMeACoffeeUrl: String,
    val displayUrl: String = buyMeACoffeeUrl.removePrefix("https://").removePrefix("http://"),
    val title: String = "Support $appName",
    val description: String = "Open-source, private & ad-free. If $appName helps you, a coffee keeps updates coming.",
    val ctaLabel: String = "Buy me a coffee",
    val paymentMethodsLine: String = "Cards · Apple Pay · Google Pay  •  Always optional",
    val githubRepoUrl: String? = null,
    val starSubtitle: String = "Helps others discover $appName",
    val shareSubtitle: String = "Share $appName with a friend",
    val bugReportSubtitle: String = "Send feedback & device info",
    val showSupportLinkCard: Boolean = true,
    val otherMethods: List<DonatePaymentMethod> = emptyList()
)

/**
 * Extra tap-to-copy payment option shown in the "OTHER PAYMENT METHODS" section.
 */
@Immutable
data class DonatePaymentMethod(
    val id: String,
    val label: String,
    val value: String,
    @DrawableRes val iconRes: Int,
    val copyLabel: String = label,
    val badgeText: String? = null,
    val iconSizeDp: Int = 26,
    val darkIconBoxBg: Color? = null,
    val lightIconBoxBg: Color? = null,
    val darkIconBoxBorder: Color? = null,
    val lightIconBoxBorder: Color? = null,
    val darkBadgeBg: Color? = null,
    val lightBadgeBg: Color? = null,
    val darkBadgeFg: Color? = null,
    val lightBadgeFg: Color? = null
)

/**
 * Ready-made presets for common Indian & global crypto options.
 */
object DonateMethodPresets {
    fun upi(
        upiId: String,
        @DrawableRes iconRes: Int,
        badgeText: String? = "0% fee • India"
    ): DonatePaymentMethod = DonatePaymentMethod(
        id = "upi",
        label = "UPI",
        copyLabel = "UPI ID",
        value = upiId,
        iconRes = iconRes,
        badgeText = badgeText,
        iconSizeDp = 26,
        lightIconBoxBg = Color.White,
        darkIconBoxBg = Color(0xFFF8F9FA),
        lightIconBoxBorder = Color.Black.copy(alpha = 0.08f),
        darkIconBoxBorder = Color.White.copy(alpha = 0.16f),
        lightBadgeBg = Color(0xFF15803D).copy(alpha = 0.10f),
        darkBadgeBg = Color(0xFF4ADE80).copy(alpha = 0.14f),
        lightBadgeFg = Color(0xFF15803D),
        darkBadgeFg = Color(0xFF4ADE80)
    )

    fun binancePay(
        payId: String,
        @DrawableRes iconRes: Int,
        badgeText: String? = "Global crypto"
    ): DonatePaymentMethod = DonatePaymentMethod(
        id = "binance",
        label = "Binance Pay",
        copyLabel = "Binance Pay ID",
        value = payId,
        iconRes = iconRes,
        badgeText = badgeText,
        iconSizeDp = 26,
        lightIconBoxBg = Color(0xFF181A20),
        darkIconBoxBg = Color(0xFF181A20),
        lightIconBoxBorder = Color(0xFFF0B90B).copy(alpha = 0.22f),
        darkIconBoxBorder = Color(0xFFF0B90B).copy(alpha = 0.34f),
        lightBadgeBg = Color(0xFFF0B90B).copy(alpha = 0.15f),
        darkBadgeBg = Color(0xFFF0B90B).copy(alpha = 0.15f),
        lightBadgeFg = Color(0xFF9A6B00),
        darkBadgeFg = Color(0xFFF0B90B)
    )
}

private val SteamXs = floatArrayOf(0.25f, 0.50f, 0.75f)
private val SteamOffsets = floatArrayOf(0f, 0.34f, 0.68f)

private enum class ParticleKind { HEART, SPARKLE, DOT }

private data class FloatingParticle(
    val xFrac: Float,
    val phaseOffset: Float,
    val speed: Float,
    val swayAmpDp: Float,
    val sizeDp: Float,
    val kind: ParticleKind,
    val useAccent: Boolean
)

private val HeroParticles = listOf(
    FloatingParticle(0.10f, 0.05f, 0.21f, 8f, 9.5f, ParticleKind.HEART, true),
    FloatingParticle(0.88f, 0.24f, 0.19f, 9f, 10f, ParticleKind.HEART, false),
    FloatingParticle(0.20f, 0.48f, 0.25f, 6f, 8f, ParticleKind.SPARKLE, false),
    FloatingParticle(0.80f, 0.62f, 0.23f, 7f, 8.5f, ParticleKind.SPARKLE, true),
    FloatingParticle(0.07f, 0.78f, 0.18f, 6f, 5.5f, ParticleKind.DOT, false),
    FloatingParticle(0.92f, 0.85f, 0.22f, 6f, 6f, ParticleKind.DOT, true),
    FloatingParticle(0.32f, 0.16f, 0.17f, 7f, 7f, ParticleKind.HEART, false),
    FloatingParticle(0.68f, 0.39f, 0.20f, 8f, 7.5f, ParticleKind.SPARKLE, false),
    FloatingParticle(0.52f, 0.72f, 0.16f, 9f, 5f, ParticleKind.DOT, true)
)

/**
 * Full-screen Donate page with a back button header wrapping [DonateContent].
 */
@Composable
fun DonateScreen(
    config: DonateConfig,
    @DrawableRes coffeeIconRes: Int,
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onCopyLink: (url: String) -> Unit,
    onCopyMethod: ((label: String, value: String) -> Unit)? = null,
    onShareApp: (() -> Unit)? = null,
    onReportBug: (() -> Unit)? = null,
    pageTitle: String = "Donate",
    palette: DonatePalette = DonatePalette.fromColorScheme(
        scheme = MaterialTheme.colorScheme,
        isDark = false
    ),
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = palette.text
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = pageTitle,
                color = palette.text,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )
        }
        DonateContent(
            config = config,
            coffeeIconRes = coffeeIconRes,
            palette = palette,
            onOpenUrl = onOpenUrl,
            onCopyLink = onCopyLink,
            onCopyMethod = onCopyMethod,
            onShareApp = onShareApp,
            onReportBug = onReportBug
        )
    }
}

/**
 * Embeddable animated Buy Me a Coffee support page body.
 *
 * Uses a lifecycle-resumed `withFrameNanos` clock read only inside draw/layer lambdas so:
 * - Zero recompositions occur per frame
 * - Motion stays smooth on 60/90/120Hz displays even when OEM animation scale is 0x
 * - Motion stops completely when paused or navigated away
 */
@Composable
fun DonateContent(
    config: DonateConfig,
    @DrawableRes coffeeIconRes: Int,
    palette: DonatePalette,
    onOpenUrl: (String) -> Unit,
    onCopyLink: (url: String) -> Unit,
    onCopyMethod: ((label: String, value: String) -> Unit)? = null,
    onShareApp: (() -> Unit)? = null,
    onReportBug: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(top = 8.dp, bottom = 32.dp)
) {
    val haptics = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var elapsedSec by remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var lastNs = 0L
            while (true) {
                withFrameNanos { nowNs ->
                    if (lastNs != 0L) {
                        val dt = ((nowNs - lastNs) / 1_000_000_000.0).coerceIn(0.0, 0.05)
                        elapsedSec += dt
                    }
                    lastNs = nowNs
                }
            }
        }
    }

    var copiedKey by remember { mutableStateOf<String?>(null) }
    var copySeq by remember { mutableIntStateOf(0) }
    LaunchedEffect(copySeq) {
        if (copySeq > 0) {
            delay(1600L)
            copiedKey = null
        }
    }

    val cardBg = if (palette.cardAlpha < 1f) palette.surface.copy(alpha = palette.cardAlpha) else palette.surface
    val cardBorder = if (palette.cardAlpha < 1f) palette.border.copy(alpha = 0.65f) else palette.border
    val borderColors = remember(palette.accent, palette.violet) {
        listOf(DonatePalette.BmcYellow, palette.accent, palette.violet, DonatePalette.BmcGold, DonatePalette.BmcYellow)
    }
    val particlePath = remember { Path() }
    val steamPath = remember { Path() }
    val outerShape = RoundedCornerShape(24.dp)
    val innerShape = RoundedCornerShape(21.8.dp)

    val hasStar = !config.githubRepoUrl.isNullOrBlank()
    val hasShare = onShareApp != null
    val hasBug = onReportBug != null
    val hasFreeWays = hasStar || hasShare || hasBug

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding
    ) {
        // Animated Hero Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .shadow(
                        elevation = if (palette.isDark) 10.dp else 4.dp,
                        shape = outerShape,
                        ambientColor = Color.Black.copy(alpha = if (palette.isDark) 0.35f else 0.08f),
                        spotColor = DonatePalette.BmcYellow.copy(alpha = if (palette.isDark) 0.16f else 0.22f)
                    )
                    .clip(outerShape)
                    .drawWithCache {
                        val centerOffset = Offset(size.width / 2f, size.height / 2f)
                        val diag = hypot(size.width, size.height)
                        val sweepRadius = diag * 0.65f
                        val sweepBrush = Brush.sweepGradient(
                            colors = borderColors,
                            center = centerOffset
                        )
                        onDrawBehind {
                            val deg = ((elapsedSec * 100.0) % 360.0).toFloat()
                            rotate(degrees = deg, pivot = centerOffset) {
                                drawCircle(
                                    brush = sweepBrush,
                                    radius = sweepRadius,
                                    center = centerOffset
                                )
                            }
                        }
                    }
                    .padding(2.2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(innerShape)
                        .background(cardBg)
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val tSec = elapsedSec
                        val pulse = (0.5 + 0.5 * sin(tSec * 2.2)).toFloat()
                        val glowAlpha = (if (palette.isDark) 0.18f else 0.26f) + pulse * 0.11f
                        val glowRadius = size.width * (0.45f + pulse * 0.08f)
                        val glowCenter = Offset(size.width * 0.5f, 56.dp.toPx())
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    DonatePalette.BmcYellow.copy(alpha = glowAlpha),
                                    Color.Transparent
                                ),
                                center = glowCenter,
                                radius = glowRadius
                            ),
                            center = glowCenter,
                            radius = glowRadius
                        )

                        HeroParticles.forEach { p ->
                            val t = ((tSec * p.speed + p.phaseOffset) % 1.0).toFloat()
                            val y = size.height * (1.06f - t * 1.18f)
                            val sway = sin((t * 2f + p.phaseOffset) * PI).toFloat() * p.swayAmpDp.dp.toPx()
                            val x = size.width * p.xFrac + sway
                            val envelope = sin(t * PI).toFloat().coerceIn(0f, 1f)
                            val alpha = envelope * (if (palette.isDark) 0.62f else 0.56f)
                            val scale = 0.72f + envelope * 0.36f
                            val color = (if (p.useAccent) palette.accent else DonatePalette.BmcGold).copy(alpha = alpha)
                            val r = p.sizeDp.dp.toPx() * scale

                            when (p.kind) {
                                ParticleKind.HEART -> drawMiniHeart(particlePath, Offset(x, y), r, color)
                                ParticleKind.SPARKLE -> drawFourPointSparkle(particlePath, Offset(x, y), r, color)
                                ParticleKind.DOT -> drawCircle(color = color, radius = r * 0.5f, center = Offset(x, y))
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .graphicsLayer {
                                    val bob = sin(elapsedSec * 2.5).toFloat()
                                    translationY = bob * 3.2.dp.toPx()
                                    val sc = 1f + sin(elapsedSec * 2.5 + 0.6).toFloat() * 0.03f
                                    scaleX = sc
                                    scaleY = sc
                                }
                                .size(62.dp)
                                .shadow(
                                    elevation = 10.dp,
                                    shape = RoundedCornerShape(18.dp),
                                    spotColor = DonatePalette.BmcYellow.copy(alpha = 0.48f),
                                    ambientColor = DonatePalette.BmcYellow.copy(alpha = 0.24f)
                                )
                                .clip(RoundedCornerShape(18.dp))
                                .background(DonatePalette.BmcYellow),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 6.dp)
                                    .width(28.dp)
                                    .height(13.dp)
                            ) {
                                val tSec = elapsedSec
                                val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                                for (idx in SteamXs.indices) {
                                    val t = ((tSec * 0.85 + SteamOffsets[idx]) % 1.0).toFloat()
                                    val alpha = (sin(t * PI).toFloat() * 0.82f).coerceIn(0f, 0.85f)
                                    val rise = t * 5.dp.toPx()
                                    val drift = sin((t * 2f + SteamOffsets[idx]) * PI).toFloat() * 1.4.dp.toPx()
                                    val x = size.width * SteamXs[idx]
                                    steamPath.reset()
                                    steamPath.moveTo(x, size.height * 0.90f - rise * 0.55f)
                                    steamPath.cubicTo(
                                        x + 2.2.dp.toPx() + drift, size.height * 0.60f - rise * 0.5f,
                                        x - 2.0.dp.toPx() - drift, size.height * 0.32f - rise * 0.4f,
                                        x + drift * 0.5f, 1.dp.toPx() + (1f - t) * 2.dp.toPx()
                                    )
                                    drawPath(
                                        path = steamPath,
                                        color = DonatePalette.BmcInk.copy(alpha = alpha),
                                        style = stroke
                                    )
                                }
                            }
                            Image(
                                painter = painterResource(coffeeIconRes),
                                contentDescription = "Buy Me a Coffee",
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(34.dp)
                            )
                        }

                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = config.title,
                            color = palette.text,
                            fontSize = 19.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.25).sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = config.description,
                            color = palette.muted,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )

                        Spacer(Modifier.height(18.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .shadow(
                                    elevation = 6.dp,
                                    shape = RoundedCornerShape(14.dp),
                                    spotColor = DonatePalette.BmcYellow.copy(alpha = 0.38f)
                                )
                                .clip(RoundedCornerShape(14.dp))
                                .background(DonatePalette.BmcYellow)
                                .drawBehind {
                                    val cycle = ((elapsedSec / 2.8) % 1.0).toFloat()
                                    if (cycle < 0.65f) {
                                        val progress = cycle / 0.65f
                                        val w = size.width * 0.42f
                                        val x = -w + (size.width + w * 2f) * progress
                                        drawRect(
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color.Transparent,
                                                    Color.White.copy(alpha = 0.62f),
                                                    Color.Transparent
                                                ),
                                                start = Offset(x, 0f),
                                                end = Offset(x + w, size.height)
                                            )
                                        )
                                    }
                                }
                                .clickable(role = Role.Button, onClickLabel = "Open Buy Me a Coffee") {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onOpenUrl(config.buyMeACoffeeUrl)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Image(
                                    painter = painterResource(coffeeIconRes),
                                    contentDescription = null,
                                    modifier = Modifier.size(21.dp)
                                )
                                Spacer(Modifier.width(9.dp))
                                Text(
                                    text = config.ctaLabel,
                                    color = DonatePalette.BmcInk,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.1).sp
                                )
                            }
                        }

                        if (config.paymentMethodsLine.isNotBlank()) {
                            Spacer(Modifier.height(11.dp))
                            Text(
                                text = config.paymentMethodsLine,
                                color = palette.muted,
                                fontSize = 11.5.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        if (config.showSupportLinkCard) {
            item {
                DonateSectionLabel("SUPPORT LINK", palette)
                DonateGroupCard(bg = cardBg, border = cardBorder) {
                    DonatePaymentRow(
                        iconRes = coffeeIconRes,
                        iconBoxBg = DonatePalette.BmcYellow,
                        iconBoxBorder = Color.Transparent,
                        iconSizeDp = 21,
                        title = "Buy Me a Coffee",
                        badgeText = null,
                        badgeBg = Color.Transparent,
                        badgeFg = Color.Transparent,
                        value = config.displayUrl,
                        copied = copiedKey == "bmc",
                        palette = palette,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            copiedKey = "bmc"
                            copySeq += 1
                            onCopyLink(config.buyMeACoffeeUrl)
                        }
                    )
                }
            }
        }

        if (config.otherMethods.isNotEmpty()) {
            item {
                DonateSectionLabel("OTHER PAYMENT METHODS", palette)
                DonateGroupCard(bg = cardBg, border = cardBorder) {
                    config.otherMethods.forEachIndexed { index, method ->
                        if (index > 0) DonateDivider(palette)
                        DonatePaymentRow(
                            iconRes = method.iconRes,
                            iconBoxBg = (if (palette.isDark) method.darkIconBoxBg else method.lightIconBoxBg) ?: palette.surface,
                            iconBoxBorder = (if (palette.isDark) method.darkIconBoxBorder else method.lightIconBoxBorder) ?: Color.Transparent,
                            iconSizeDp = method.iconSizeDp,
                            title = method.label,
                            badgeText = method.badgeText,
                            badgeBg = (if (palette.isDark) method.darkBadgeBg else method.lightBadgeBg) ?: Color.Transparent,
                            badgeFg = (if (palette.isDark) method.darkBadgeFg else method.lightBadgeFg) ?: palette.accent,
                            value = method.value,
                            copied = copiedKey == method.id,
                            palette = palette,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                copiedKey = method.id
                                copySeq += 1
                                if (onCopyMethod != null) {
                                    onCopyMethod(method.copyLabel, method.value)
                                } else {
                                    onCopyLink(method.value)
                                }
                            }
                        )
                    }
                }
            }
        }

        if (hasFreeWays) {
            item {
                DonateSectionLabel("FREE WAYS TO HELP", palette)
                DonateGroupCard(bg = cardBg, border = cardBorder) {
                    var renderedAny = false
                    if (hasStar) {
                        DonateHelpRow(
                            icon = Icons.Rounded.Star,
                            iconTint = palette.amber,
                            title = "Star on GitHub",
                            subtitle = config.starSubtitle,
                            palette = palette,
                            onClick = { onOpenUrl(config.githubRepoUrl!!) }
                        )
                        renderedAny = true
                    }
                    if (hasShare) {
                        if (renderedAny) DonateDivider(palette)
                        DonateHelpRow(
                            icon = Icons.Rounded.Share,
                            iconTint = palette.cyan,
                            title = "Share ${config.appName}",
                            subtitle = config.shareSubtitle,
                            palette = palette,
                            onClick = onShareApp!!
                        )
                        renderedAny = true
                    }
                    if (hasBug) {
                        if (renderedAny) DonateDivider(palette)
                        DonateHelpRow(
                            icon = Icons.Rounded.BugReport,
                            iconTint = palette.mint,
                            title = "Report a Bug",
                            subtitle = config.bugReportSubtitle,
                            palette = palette,
                            onClick = onReportBug!!
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawMiniHeart(path: Path, center: Offset, size: Float, color: Color) {
    val half = size * 0.5f
    path.reset()
    path.moveTo(center.x, center.y + half * 0.85f)
    path.cubicTo(
        center.x - size * 0.85f, center.y + half * 0.15f,
        center.x - size * 0.72f, center.y - size * 0.65f,
        center.x, center.y - half * 0.25f
    )
    path.cubicTo(
        center.x + size * 0.72f, center.y - size * 0.65f,
        center.x + size * 0.85f, center.y + half * 0.15f,
        center.x, center.y + half * 0.85f
    )
    path.close()
    drawPath(path = path, color = color)
}

private fun DrawScope.drawFourPointSparkle(path: Path, center: Offset, size: Float, color: Color) {
    val r = size * 0.55f
    val inner = r * 0.24f
    path.reset()
    path.moveTo(center.x, center.y - r)
    path.lineTo(center.x + inner, center.y - inner)
    path.lineTo(center.x + r, center.y)
    path.lineTo(center.x + inner, center.y + inner)
    path.lineTo(center.x, center.y + r)
    path.lineTo(center.x - inner, center.y + inner)
    path.lineTo(center.x - r, center.y)
    path.lineTo(center.x - inner, center.y - inner)
    path.close()
    drawPath(path = path, color = color)
}

@Composable
private fun DonateSectionLabel(text: String, palette: DonatePalette) {
    Text(
        text = text,
        color = palette.muted,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.85.sp,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 7.dp)
    )
}

@Composable
private fun DonateDivider(palette: DonatePalette) {
    HorizontalDivider(
        color = palette.border,
        thickness = 0.6.dp,
        modifier = Modifier.padding(start = 65.dp, end = 14.dp)
    )
}

@Composable
private fun DonateGroupCard(
    bg: Color,
    border: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(0.8.dp, border, RoundedCornerShape(18.dp)),
        content = content
    )
}

@Composable
private fun DonatePaymentRow(
    @DrawableRes iconRes: Int,
    iconBoxBg: Color,
    iconBoxBorder: Color,
    iconSizeDp: Int,
    title: String,
    badgeText: String?,
    badgeBg: Color,
    badgeFg: Color,
    value: String,
    copied: Boolean,
    palette: DonatePalette,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Copy $title") { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(iconBoxBg)
                .then(
                    if (iconBoxBorder.alpha > 0f) {
                        Modifier.border(1.dp, iconBoxBorder, RoundedCornerShape(12.dp))
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(iconSizeDp.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = title,
                    color = palette.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!badgeText.isNullOrBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = badgeText,
                        color = badgeFg,
                        fontSize = 9.8.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 6.dp, vertical = 1.5.dp)
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (copied) "Copied to clipboard" else value,
                color = if (copied) palette.accent else palette.muted,
                fontSize = 12.sp,
                fontWeight = if (copied) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Icon(
            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
            contentDescription = null,
            tint = if (copied) palette.accent else palette.muted,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun DonateHelpRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    palette: DonatePalette,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(iconTint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = palette.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = palette.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = palette.chevron,
            modifier = Modifier.size(19.dp)
        )
    }
}
