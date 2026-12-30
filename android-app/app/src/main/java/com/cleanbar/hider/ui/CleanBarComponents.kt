package com.cleanbar.hider.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleanbar.hider.shizuku.ShizukuManager
import com.cleanbar.hider.shizuku.ShizukuPermissionRequestResult
import com.sachinmandawi.themes.AppThemeMeta
import com.sachinmandawi.themes.AppThemePalette
import com.sachinmandawi.themes.themeScreenWallpaper

fun doVibrate(context: Context, durationMs: Long = 35L) {
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        if (vibrator != null && vibrator.hasVibrator()) {
            val safeMs = durationMs.coerceIn(10L, 100L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = VibrationEffect.createOneShot(safeMs, VibrationEffect.DEFAULT_AMPLITUDE)
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(safeMs)
            }
        }
    } catch (e: Exception) {
        com.cleanbar.hider.util.AppLogger.w("CleanBarUI", "Vibration failed", e)
    }
}

fun performButtonFeedback(context: Context, haptic: HapticFeedback? = null) {
    if (haptic != null) {
        try {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            return
        } catch (_: Throwable) {
        }
    }
    doVibrate(context, durationMs = 28L)
}

/**
 * Verifies Shizuku is running & authorized live before issuing privileged commands.
 * Opens Shizuku / Play Store or requests permission with toast guidance when unavailable.
 */
fun ensureShizukuReady(
    context: Context,
    onRefreshStatus: () -> Unit,
    onRequestPermission: () -> Unit,
    onToast: (String) -> Unit
): Boolean {
    onRefreshStatus()
    if (!ShizukuManager.isShizukuAvailable()) {
        if (ShizukuManager.isShizukuInstalled(context)) {
            if (ShizukuManager.openShizuku(context)) {
                onToast("Please start Shizuku service. Opening Shizuku...")
            } else {
                onToast("Could not open Shizuku. Please launch it manually.")
            }
        } else {
            onToast("Shizuku app not found. Opening Play Store...")
            ShizukuManager.openShizukuPlayStore(context)
        }
        return false
    }
    if (!ShizukuManager.hasPermission()) {
        val rationale = ShizukuManager.shouldShowRequestPermissionRationaleOrNull()
        onRequestPermission()
        if (rationale == true) {
            onToast("Allow CleanBar in Shizuku → Authorized applications")
        } else {
            onToast("Please allow Shizuku permission")
        }
        return false
    }
    return true
}

@Composable
fun themeCardBg(): Color {
    val c = AppThemePalette
    return if (AppThemeMeta.hasArt) c.surface.copy(alpha = 0.90f) else c.surface
}

/**
 * Slightly tinted backdrop so borderless Tinted Inset white/dark cards pop cleanly
 * across all light and dark themes without heavy outlines.
 */
@Composable
fun tintedInsetBg(): Color {
    val c = AppThemePalette
    return if (c.isDark) {
        lerp(c.bg, Color.Black, 0.28f)
    } else {
        lerp(c.bg, c.line, 0.42f)
    }
}

fun iconTintBg(color: Color, isDark: Boolean): Color {
    return color.copy(alpha = if (isDark) 0.16f else 0.13f)
}

/** Theme-safe readable foreground for bright/dark accent surfaces. */
fun readableOn(color: Color): Color {
    return if (color.luminance() > 0.45f) Color(0xFF191919) else Color.White
}

@Composable
fun CleanBarCircleBackButton(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContextCompat()
    val c = AppThemePalette
    val cardBg = themeCardBg()
    val backInteraction = remember { MutableInteractionSource() }
    val isBackPressed by backInteraction.collectIsPressedAsState()
    val backScale by animateFloatAsState(
        targetValue = if (isBackPressed) 0.88f else 1f,
        animationSpec = tween(durationMillis = 150),
        label = "backScale"
    )

    Box(
        modifier = modifier
            .size(38.dp)
            .scale(backScale)
            .clip(CircleShape)
            .background(cardBg)
            .border(1.dp, c.line, CircleShape)
            .clickable(
                interactionSource = backInteraction,
                indication = null
            ) {
                doVibrate(context)
                onBack()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back",
            tint = c.text,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun LocalContextCompat(): Context = androidx.compose.ui.platform.LocalContext.current

@Composable
fun CleanBarSubpageScaffold(
    title: String,
    onBack: () -> Unit,
    toastMessage: String? = null,
    backEnabled: Boolean = true,
    embedded: Boolean = false,
    onSystemBack: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val context = LocalContextCompat()
    val c = AppThemePalette
    val meta = AppThemeMeta
    val backdrop = tintedInsetBg()
    val wallpaperMod = if (meta.hasArt) {
        Modifier.themeScreenWallpaper(meta.themeId, backdrop)
    } else {
        Modifier
    }

    if (!embedded) {
        BackHandler(enabled = backEnabled) {
            if (onSystemBack != null) {
                onSystemBack()
            } else {
                doVibrate(context)
                onBack()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (embedded) Modifier
                else Modifier
                    .background(backdrop)
                    .then(wallpaperMod)
                    .safeDrawingPadding()
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = 16.dp,
                    vertical = if (embedded) 2.dp else 14.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!embedded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CleanBarCircleBackButton(onBack = onBack)
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = title,
                        color = c.text,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            content()

            Spacer(modifier = Modifier.height(if (embedded) 18.dp else 36.dp))
        }

        CleanBarBottomToast(
            message = toastMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (embedded) 14.dp else 24.dp)
        )
    }
}

@Composable
fun CleanBarSectionTitle(title: String) {
    Text(
        text = title.uppercase(),
        color = AppThemePalette.muted,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 6.dp)
    )
}

@Composable
fun CleanBarGroupCard(
    content: @Composable ColumnScope.() -> Unit
) {
    val cardBg = themeCardBg()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg),
        content = content
    )
}

@Composable
fun CleanBarGroupDivider(
    startPadding: androidx.compose.ui.unit.Dp = 62.dp,
    endPadding: androidx.compose.ui.unit.Dp = 14.dp
) {
    HorizontalDivider(
        color = AppThemePalette.lineSoft,
        thickness = 0.8.dp,
        modifier = Modifier.padding(start = startPadding, end = endPadding)
    )
}

@Composable
fun CleanBarBadge(
    text: String,
    tint: Color
) {
    val c = AppThemePalette
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(iconTintBg(tint, c.isDark))
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun CleanBarSwitchRow(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    activeTrackColor: Color = AppThemePalette.accent,
    onCheckedChange: (Boolean) -> Unit
) {
    val c = AppThemePalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch
            ) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column {
                Text(
                    text = title,
                    color = c.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = c.muted,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = if (activeTrackColor == c.accent) c.onAccent else readableOn(activeTrackColor),
                checkedTrackColor = activeTrackColor,
                uncheckedThumbColor = c.muted,
                uncheckedTrackColor = c.surface2,
                uncheckedBorderColor = c.line
            )
        )
    }
}

@Composable
fun CleanBarActionRow(
    icon: ImageVector? = null,
    drawableId: Int? = null,
    iconBg: Color,
    iconTint: Color = Color.Unspecified,
    useRawDrawable: Boolean = false,
    rawDrawableSize: androidx.compose.ui.unit.Dp = 20.dp,
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    badgeTint: Color = AppThemePalette.accent,
    showChevron: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val c = AppThemePalette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                if (drawableId != null) {
                    if (useRawDrawable) {
                        Image(
                            painter = painterResource(id = drawableId),
                            contentDescription = null,
                            modifier = Modifier.size(rawDrawableSize)
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = drawableId),
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column {
                Text(
                    text = title,
                    color = c.text,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = c.muted,
                        fontSize = 11.5.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!badgeText.isNullOrBlank()) {
                CleanBarBadge(text = badgeText, tint = badgeTint)
            }
            if (trailingContent != null) {
                trailingContent()
            } else if (showChevron) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = c.muted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun CleanBarBottomToast(
    message: String?,
    modifier: Modifier = Modifier
) {
    val c = AppThemePalette
    AnimatedVisibility(
        visible = message != null,
        enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(c.surface2)
                .border(1.dp, c.line, RoundedCornerShape(24.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.widthIn(max = 330.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = c.accent,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = message ?: "",
                    color = c.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 16.sp,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    }
}

fun openExternalUrl(context: Context, url: String) {
    val trimmed = url.trim()
    val parsed = try {
        Uri.parse(trimmed)
    } catch (_: Throwable) {
        null
    }
    val scheme = parsed?.scheme?.lowercase()
    if (parsed == null || (scheme != "https" && scheme != "http")) {
        Toast.makeText(context, "Invalid link", Toast.LENGTH_SHORT).show()
        return
    }
    try {
        val browserIntent = Intent(Intent.ACTION_VIEW, parsed).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(browserIntent)
    } catch (_: Exception) {
        Toast.makeText(context, "Cannot open link", Toast.LENGTH_SHORT).show()
    }
}

fun shareCleanBarUrl(context: Context, repoUrl: String) {
    try {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "CleanBar")
            putExtra(Intent.EXTRA_TEXT, repoUrl)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share CleanBar"))
    } catch (_: Exception) {
        Toast.makeText(context, "Unable to share", Toast.LENGTH_SHORT).show()
    }
}
