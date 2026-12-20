package com.cleanbar.hider.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cleanbar.hider.R
import com.sachinmandawi.donate.DonateConfig
import com.sachinmandawi.donate.DonateContent
import com.sachinmandawi.donate.DonateMethodPresets
import com.sachinmandawi.donate.DonatePalette
import com.sachinmandawi.themes.AppThemeMeta
import com.sachinmandawi.themes.AppThemePalette
import com.sachinmandawi.themes.themeScreenWallpaper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val BMC_URL = "https://buymeacoffee.com/smandavi202"
private const val CLEANBAR_REPO_URL = "https://github.com/sachinmandawi/CleanBar"
private const val CLEANBAR_ISSUES_URL = "https://github.com/sachinmandawi/CleanBar/issues"
private const val CLEANBAR_UPI_ID = "darkcaptain@ybl"
private const val CLEANBAR_BINANCE_UID = "1138545342"

@Composable
fun DonatePage(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val c = AppThemePalette
    val meta = AppThemeMeta
    val wallpaperMod = if (meta.hasArt) {
        Modifier.themeScreenWallpaper(meta.themeId, c.bg)
    } else {
        Modifier
    }

    var toastMessage by remember { mutableStateOf<String?>(null) }

    fun showToast(msg: String) {
        toastMessage = msg
        coroutineScope.launch {
            delay(2000)
            if (toastMessage == msg) toastMessage = null
        }
    }

    BackHandler(enabled = true) {
        doVibrate(context)
        onBack()
    }

    val donatePalette = remember(c, meta.hasArt) {
        DonatePalette(
            isDark = c.isDark,
            background = c.bg,
            surface = c.surface,
            border = c.line,
            text = c.text,
            muted = c.muted,
            chevron = c.muted.copy(alpha = 0.7f),
            accent = c.accent,
            violet = c.violet,
            amber = c.amber,
            cyan = c.cyan,
            mint = c.mint,
            cardAlpha = if (meta.hasArt) 0.88f else 1f
        )
    }

    val config = remember {
        DonateConfig(
            appName = "CleanBar",
            buyMeACoffeeUrl = BMC_URL,
            githubRepoUrl = CLEANBAR_REPO_URL,
            description = "100% local, open-source & ad-free. If CleanBar helps you, your support keeps updates coming.",
            otherMethods = listOf(
                DonateMethodPresets.upi(CLEANBAR_UPI_ID, R.drawable.ic_upi),
                DonateMethodPresets.binancePay(CLEANBAR_BINANCE_UID, R.drawable.ic_binance)
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .then(wallpaperMod)
            .safeDrawingPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CleanBarCircleBackButton(onBack = onBack)
                Spacer(modifier = Modifier.width(14.dp))
                Text(
                    text = "Support",
                    color = c.text,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            DonateContent(
                config = config,
                coffeeIconRes = R.drawable.ic_buymeacoffee,
                palette = donatePalette,
                onOpenUrl = { url -> openExternalUrl(context, url) },
                onCopyLink = { url ->
                    clipboard.setText(AnnotatedString(url))
                    showToast("Copied link")
                },
                onCopyMethod = { label, value ->
                    clipboard.setText(AnnotatedString(value))
                    showToast("Copied $label: $value")
                },
                onShareApp = { shareCleanBarUrl(context, CLEANBAR_REPO_URL) },
                onReportBug = { openExternalUrl(context, CLEANBAR_ISSUES_URL) },
                modifier = Modifier.weight(1f)
            )
        }

        CleanBarBottomToast(
            message = toastMessage,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp)
        )
    }
}
