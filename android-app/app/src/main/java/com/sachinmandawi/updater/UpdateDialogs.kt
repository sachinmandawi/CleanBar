package com.sachinmandawi.updater

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File
import java.util.Locale

data class UpdateCardInfo(
    val latestVersion: String,
    val downloadUrl: String,
    val releaseNotes: String = "",
    val htmlUrl: String = "",
    val apkSizeBytes: Long = -1L
)

data class UpdateDialogColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceVariant: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val onAccent: Color,
    val success: Color,
    val onSuccess: Color = Color.White,
    val error: Color
)

sealed interface UpdateDialogState {
    object Hidden : UpdateDialogState
    data class Available(val update: UpdateCardInfo) : UpdateDialogState
    data class Downloading(
        val update: UpdateCardInfo,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = -1L
    ) : UpdateDialogState
    data class Ready(
        val update: UpdateCardInfo,
        val apkFile: File
    ) : UpdateDialogState
    data class Failed(
        val update: UpdateCardInfo,
        val message: String
    ) : UpdateDialogState
}

/** Extracts clean single-line bullets from Markdown release notes for [WhatsNewDialog]. */
fun extractReleaseBullets(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    fun clean(s: String): String = s
        .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
        .replace(Regex("__(.+?)__"), "$1")
        .replace(Regex("`(.+?)`"), "$1")
        .replace(Regex("\\[(.+?)\\]\\((.+?)\\)"), "$1")
        .replace(Regex("^[✨🛠🔹🎉•*\\-]+\\s*"), "")
        .replace(Regex("^\\d+\\.\\s+"), "")
        .trim()

    val bullets = mutableListOf<String>()
    val fallback = mutableListOf<String>()
    for (line in raw.replace("\r\n", "\n").lines()) {
        val t = line.trim()
        if (t.isEmpty()) continue
        if (t.startsWith("#")) {
            val heading = clean(t.trimStart('#').trim())
            if (heading.isNotEmpty()) fallback.add(heading)
            continue
        }
        val cleaned = clean(t)
        if (cleaned.isNotEmpty()) bullets.add(cleaned)
    }
    return bullets.ifEmpty { fallback }
}

private fun formatNotesPlain(raw: String): String {
    if (raw.isBlank()) return ""
    fun clean(s: String): String = s
        .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
        .replace(Regex("__(.+?)__"), "$1")
        .replace(Regex("`(.+?)`"), "$1")
        .replace(Regex("\\[(.+?)\\]\\((.+?)\\)"), "$1")
        .trim()

    val lines = raw.replace("\r\n", "\n").trim().lines()
    val out = mutableListOf<String>()
    var firstHeadingDone = false
    for (line in lines) {
        val t = line.trim()
        when {
            t.isEmpty() -> if (out.isNotEmpty() && out.last().isNotEmpty()) out.add("")
            t.startsWith("### ") -> out.add("🔹 " + clean(t.removePrefix("### ")))
            t.startsWith("## ") -> {
                val title = clean(t.removePrefix("## "))
                out.add((if (!firstHeadingDone) "✨ " else "🛠 ") + title)
                firstHeadingDone = true
            }
            t.startsWith("# ") -> out.add("🎉 " + clean(t.removePrefix("# ")))
            t.startsWith("- ") || t.startsWith("* ") -> out.add("• " + clean(t.drop(2).trimStart()))
            Regex("^\\d+\\.\\s+").containsMatchIn(t) ->
                out.add("• " + clean(t.replaceFirst(Regex("^\\d+\\.\\s+"), "")))
            else -> out.add(clean(t))
        }
    }
    return out.joinToString("\n").trim()
}

@Composable
fun UpdateAvailableDialog(
    currentVersion: String,
    update: UpdateCardInfo,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    appName: String,
    colors: UpdateDialogColors
) {
    val formattedNotes = formatNotesPlain(update.releaseNotes)
    val latestLabel = formatVersionLabel(update.latestVersion)
    val currentLabel = formatVersionLabel(currentVersion)

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(24.dp))
                .padding(24.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(tintBg(colors.accent, colors.isDark))
                        .border(1.dp, colors.accent.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    SystemUpdateGlyph(tint = colors.accent, modifier = Modifier.size(24.dp))
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Update Available",
                    color = colors.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(6.dp))

                VersionChip(
                    text = "$currentLabel → $latestLabel",
                    tint = colors.accent,
                    isDark = colors.isDark
                )

                if (formattedNotes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 150.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.background)
                            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = formattedNotes,
                            color = colors.text,
                            fontSize = 11.5.sp,
                            lineHeight = 17.sp
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "$appName $latestLabel is ready to download.",
                        color = colors.muted,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onDismiss,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceVariant,
                            contentColor = colors.muted
                        ),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Later", fontSize = 13.sp)
                    }

                    Button(
                        onClick = onDownload,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1.2f)
                    ) {
                        Text("Download", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun UpdateDownloadDialog(
    currentVersion: String,
    state: UpdateDialogState,
    onCancel: () -> Unit,
    onInstall: (File) -> Unit,
    onRetry: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    onDismiss: () -> Unit,
    appName: String,
    colors: UpdateDialogColors
) {
    val isDownloading = state is UpdateDialogState.Downloading
    val isReady = state is UpdateDialogState.Ready
    val isFailed = state is UpdateDialogState.Failed
    val update = when (state) {
        is UpdateDialogState.Downloading -> state.update
        is UpdateDialogState.Ready -> state.update
        is UpdateDialogState.Failed -> state.update
        else -> return
    }

    val latestLabel = formatVersionLabel(update.latestVersion)
    val currentLabel = formatVersionLabel(currentVersion)

    val statusColor = when {
        isReady -> colors.success
        isFailed -> colors.error
        else -> colors.accent
    }

    val hasKnownTotal = state is UpdateDialogState.Downloading && state.totalBytes > 0L
    val fraction = when (state) {
        is UpdateDialogState.Ready -> 1f
        is UpdateDialogState.Downloading -> {
            if (state.totalBytes > 0L) {
                (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
        }
        else -> 0f
    }
    val pct = (fraction * 100f).toInt()

    val infiniteTransition = rememberInfiniteTransition(label = "updaterSpin")
    val spinAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "updaterSpinAngle"
    )
    val pulseOffset by infiniteTransition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "updaterIndeterminate"
    )

    Dialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(24.dp))
                .padding(24.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = Modifier.size(58.dp), contentAlignment = Alignment.Center) {
                    if (isDownloading) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawArc(
                                color = statusColor,
                                startAngle = spinAngle,
                                sweepAngle = 95f,
                                useCenter = false,
                                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(tintBg(statusColor, colors.isDark))
                            .border(1.dp, statusColor.copy(alpha = 0.42f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isReady -> CheckGlyph(tint = statusColor, modifier = Modifier.size(24.dp))
                            isFailed -> ErrorGlyph(tint = statusColor, modifier = Modifier.size(24.dp))
                            else -> DownloadGlyph(tint = statusColor, modifier = Modifier.size(24.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = when {
                        isReady -> "Ready to Install"
                        isFailed -> "Download Failed"
                        else -> "Downloading Update"
                    },
                    color = colors.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(6.dp))

                VersionChip(
                    text = "$currentLabel → $latestLabel",
                    tint = colors.accent,
                    isDark = colors.isDark
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = when {
                        isReady -> "APK downloaded cleanly. Tap Install to update."
                        isFailed -> "Couldn't finish downloading $latestLabel."
                        else -> "Keep $appName open while downloading."
                    },
                    color = colors.muted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )

                if (state is UpdateDialogState.Downloading || state is UpdateDialogState.Ready) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.background)
                            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 13.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = when {
                                    isReady -> "100%"
                                    hasKnownTotal -> "$pct%"
                                    else -> "Downloading..."
                                },
                                color = statusColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            val sizeLabel = when {
                                state is UpdateDialogState.Downloading && state.totalBytes > 0L ->
                                    "${formatMb(state.downloadedBytes)} / ${formatMb(state.totalBytes)} MB"
                                state is UpdateDialogState.Downloading && state.downloadedBytes > 0L ->
                                    "${formatMb(state.downloadedBytes)} MB"
                                state is UpdateDialogState.Ready ->
                                    "${formatMb(state.apkFile.length())} MB"
                                else -> ""
                            }
                            if (sizeLabel.isNotEmpty()) {
                                Text(
                                    text = sizeLabel,
                                    color = colors.muted,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (isReady || hasKnownTotal) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.surfaceVariant)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(statusColor)
                                )
                            }
                        } else {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(colors.surfaceVariant)
                            ) {
                                val barWidth = size.width * 0.35f
                                val startX = pulseOffset * size.width
                                drawRoundRect(
                                    color = statusColor,
                                    topLeft = Offset(startX, 0f),
                                    size = Size(barWidth, size.height),
                                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                                )
                            }
                        }
                    }
                } else if (state is UpdateDialogState.Failed) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(tintBg(colors.error, colors.isDark))
                            .border(1.dp, colors.error.copy(alpha = 0.38f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = state.message,
                            color = colors.error,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            when {
                                isDownloading -> onCancel()
                                isFailed -> onOpenBrowser(update.htmlUrl.ifBlank { update.downloadUrl })
                                else -> onDismiss()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceVariant,
                            contentColor = colors.muted
                        ),
                        border = BorderStroke(1.dp, colors.border),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = when {
                                isDownloading -> "Cancel"
                                isFailed -> "Browser"
                                else -> "Later"
                            },
                            fontSize = 13.sp
                        )
                    }

                    if (state is UpdateDialogState.Ready || isFailed) {
                        Button(
                            onClick = {
                                if (state is UpdateDialogState.Ready) {
                                    onInstall(state.apkFile)
                                } else {
                                    onRetry()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isReady) colors.success else colors.accent,
                                contentColor = if (isReady) colors.onSuccess else colors.onAccent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.2f)
                        ) {
                            Text(
                                text = if (isReady) "Install" else "Retry",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WhatsNewDialog(
    version: String,
    notes: List<String>,
    onDismiss: () -> Unit,
    colors: UpdateDialogColors
) {
    if (notes.isEmpty()) return
    val versionLabel = formatVersionLabel(version)

    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(colors.surface)
                .border(1.dp, colors.border, RoundedCornerShape(24.dp))
                .padding(22.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "What's New",
                        color = colors.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.2).sp
                    )
                    VersionChip(
                        text = versionLabel,
                        tint = colors.accent,
                        isDark = colors.isDark
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    notes.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 7.dp)
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(colors.accent)
                            )
                            Text(
                                text = item,
                                color = colors.text,
                                fontSize = 13.sp,
                                lineHeight = 18.5.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text(
                        text = "Got it",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun VersionChip(text: String, tint: Color, isDark: Boolean) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(tintBg(tint, isDark))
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

private fun tintBg(color: Color, isDark: Boolean): Color =
    color.copy(alpha = if (isDark) 0.16f else 0.13f)

private fun formatVersionLabel(version: String): String {
    val clean = version.trim().removePrefix("v").removePrefix("V")
    return if (clean.isEmpty()) "v0.0.0" else "v$clean"
}

private fun formatMb(bytes: Long): String =
    String.format(Locale.US, "%.2f", bytes.coerceAtLeast(0L) / (1024f * 1024f))

@Composable
private fun SystemUpdateGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.085f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(
            color = tint,
            topLeft = Offset(w * 0.25f, h * 0.10f),
            size = Size(w * 0.50f, h * 0.80f),
            cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
            style = stroke
        )
        drawLine(tint, Offset(w * 0.50f, h * 0.30f), Offset(w * 0.50f, h * 0.64f), stroke.width, StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(w * 0.37f, h * 0.52f)
            lineTo(w * 0.50f, h * 0.65f)
            lineTo(w * 0.63f, h * 0.52f)
        }
        drawPath(arrow, color = tint, style = stroke)
    }
}

@Composable
private fun DownloadGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawLine(tint, Offset(w * 0.50f, h * 0.18f), Offset(w * 0.50f, h * 0.64f), stroke.width, StrokeCap.Round)
        val arrow = Path().apply {
            moveTo(w * 0.30f, h * 0.45f)
            lineTo(w * 0.50f, h * 0.65f)
            lineTo(w * 0.70f, h * 0.45f)
        }
        drawPath(arrow, color = tint, style = stroke)
        drawLine(tint, Offset(w * 0.22f, h * 0.82f), Offset(w * 0.78f, h * 0.82f), stroke.width, StrokeCap.Round)
    }
}

@Composable
private fun CheckGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.105f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val path = Path().apply {
            moveTo(w * 0.22f, h * 0.52f)
            lineTo(w * 0.42f, h * 0.72f)
            lineTo(w * 0.78f, h * 0.30f)
        }
        drawPath(path, color = tint, style = stroke)
    }
}

@Composable
private fun ErrorGlyph(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.09f, cap = StrokeCap.Round)
        drawCircle(color = tint, radius = w * 0.39f, style = stroke)
        drawLine(tint, Offset(w * 0.50f, h * 0.30f), Offset(w * 0.50f, h * 0.56f), stroke.width, StrokeCap.Round)
        drawCircle(color = tint, radius = w * 0.055f, center = Offset(w * 0.50f, h * 0.69f))
    }
}
