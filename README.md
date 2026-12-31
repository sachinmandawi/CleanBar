<div align="center">

<img src="assets/app_logo.png" alt="CleanBar Logo" width="128" height="128" />

# CleanBar

**1-Tap Status Bar Hider for Android • Powered by Shizuku**

*Hide the status bar, customize icons, spoof battery %, tweak system animations, and automate everything with per-app rules & daily schedules — zero root required.*

[![GitHub Release](https://img.shields.io/github/v/release/sachinmandawi/CleanBar?color=529CCA&logo=github)](https://github.com/sachinmandawi/CleanBar/releases/latest)
[![Build & Test](https://github.com/sachinmandawi/CleanBar/actions/workflows/android-build.yml/badge.svg)](https://github.com/sachinmandawi/CleanBar/actions/workflows/android-build.yml)
[![Android Platform](https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)](https://www.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Shizuku](https://img.shields.io/badge/Privilege-Shizuku%20API%2013.1.5-00B4D8)](https://shizuku.rikka.app/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

[**Download APK**](https://github.com/sachinmandawi/CleanBar/releases/latest) • [**Features**](#-features) • [**Screenshots**](#-screenshots) • [**Setup**](#-installation--setup) • [**Privacy Policy**](PRIVACY_POLICY.md) • [**Tech Stack**](#-tech-stack--architecture)

</div>

---

## 📱 Screenshots

<div align="center">
  <table style="table-layout:fixed;width:100%;">
    <tr>
      <td align="center" width="33%"><img src="screenshots/01_CleanBar_Status_Bar_Visible.png" width="210" alt="Status Bar Control" /><br /><sub><b>Status Bar Control</b></sub></td>
      <td align="center" width="33%"><img src="screenshots/02_CleanBar_Hide_Everything.png" width="210" alt="Hide Everything" /><br /><sub><b>Hide Everything</b></sub></td>
      <td align="center" width="33%"><img src="screenshots/03_CleanBar_Individual_Icons.png" width="210" alt="Individual Icons" /><br /><sub><b>Individual Icons</b></sub></td>
    </tr>
    <tr>
      <td align="center" width="33%"><img src="screenshots/04_CleanBar_Per_App_Rules.png" width="210" alt="Per-App Rules" /><br /><sub><b>Per-App Rules</b></sub></td>
      <td align="center" width="33%"><img src="screenshots/05_CleanBar_Battery_Spoofing.png" width="210" alt="Battery Spoofing" /><br /><sub><b>Battery Spoofing</b></sub></td>
      <td align="center" width="33%"><img src="screenshots/06_CleanBar_System_Animations.png" width="210" alt="System Animations" /><br /><sub><b>System Animations</b></sub></td>
    </tr>
    <tr>
      <td align="center" width="33%"><img src="screenshots/07_CleanBar_Settings.png" width="210" alt="Clean Settings" /><br /><sub><b>Clean Settings</b></sub></td>
      <td align="center" width="33%"><img src="screenshots/08_CleanBar_Restore_Defaults.png" width="210" alt="1-Tap Safe Reset" /><br /><sub><b>1-Tap Safe Reset</b></sub></td>
      <td align="center" width="33%"><img src="screenshots/09_CleanBar_Color_Themes.png" width="210" alt="44 Color Themes" /><br /><sub><b>44 Color Themes</b></sub></td>
    </tr>
  </table>
</div>

---

## ✨ Features

CleanBar is organized into **4 focused tabs** — `Status Bar`, `Battery %`, `Animation`, and `Settings`:

### Status Bar & Automation
- ⚡ **Global Hide Status Bar:** 1-tap toggle to hide or restore the status bar system-wide using privileged Shizuku commands — no root required.
- 🧩 **Clock & Individual Icon Control:** Granular control over clock/time and system icons via `icon_blacklist`, with auto-sync detection for externally hidden icons.
- 📲 **Per-App Rules:** Automatically hide or keep the status bar visible in chosen apps (`Selected only` or `All except` global modes).
- ⏰ **Daily Schedule:** Time-based automatic hide/restore powered by exact alarms.
- 🛡️ **Persistent Auto-Reapply:** Foreground keep-alive service (`specialUse`) keeps your configuration synced across screen unlocks, boot, and notification shade closes, with quick **Show** / **Stop All** notification actions.
- 🎛️ **Quick Settings Tile:** Add **CleanBar Hider** to your quick settings panel to toggle from anywhere, paired with a crisp monochrome mini-icons silhouette (`Wi-Fi`, `Signal`, `Battery`).

### System Tweaks
- 🔋 **Battery % Spoofing:** Override displayed battery level cleanly for recordings and screenshots, with safe reset back to system values.
- 💨 **System Animation Scales:** Quickly tune system window, transition, and animator duration scales from the dedicated `Animation` tab.

### Customization, Themes & Safety
- 🎨 **44 Curated Themes (Rewarded Unlocks):** 15 light and 29 dark themes built into the **Themes** gallery — default **Sakura** is free out of the box, and every other Light, Dark, or **Material You** theme unlocks **permanently** via 1 optional, user-initiated rewarded video ad (accessible anytime from the top-right **`Themes X/44`** pill).
- 🚫 **Zero Auto-Ads:** No banner ads and no automatic interstitial popups. All core CleanBar features remain 100% free.
- 🔐 **Dedicated Permissions Subpage:** Live `x/3` counter badge with clean toggles for **Shizuku Permission**, **Battery Optimization**, and **Exact Alarms**.
- 📋 **Diagnostic Logs & 1-Tap Reset:** Monospace log viewer with copy, share, and clear, plus **Restore All Defaults** to safely revert every flag and setting before uninstalling.
- 🔒 **Privacy & Consent:** Live **[Privacy Policy](https://sachinmandawi.github.io/cleanbar-privacy/)** ([`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)), `app-ads.txt`, and Google UMP consent (**Settings → Ad Privacy Choices** where required).
- 🚀 **In-App Updater & 12h Update Alerts:** Current version pill on **Check for Updates**, smooth download spinner even when animations are off (`0x`), plus optional silent **12-hour direct update notifications** (`Update Now` / `Later` → `Downloading` → `Install`, no release notes clutter).
- ↔️ **Swipe Tab Navigation:** Smooth left/right `HorizontalPager` swipe across all 4 tabs with polished Back navigation.
- 🖌️ **Adaptive & Themed Launcher Icon:** Crisp `108×108` `#3 Face + Icons` adaptive vector icon with Android 13+ `<monochrome>` themed-icon support.

---

## 🚀 Installation & Setup

### 1. Set Up Shizuku (One-Time)
1. Install **[Shizuku](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api)** from the Play Store or GitHub.
2. Start Shizuku using **Wireless Debugging** (Android 11+) or via ADB on a PC.

### 2. Install CleanBar
1. Download the latest **`CleanBar-v1.15.0.apk`** (~3.3 MB with AdMob rewarded SDK) from **[GitHub Releases](https://github.com/sachinmandawi/CleanBar/releases/latest)**.
2. Install the APK on your Android device (`Android 8.0+` / API 26+).

### 3. Grant Permissions & Toggle
1. Open **CleanBar** and go to **Settings → Permissions** (or tap the authorization prompt).
2. Grant **Shizuku Permission** (and optionally **Battery Optimization** exemption + **Exact Alarms** for reliable background watcher and daily schedule).
3. Use the **Status Bar** tab (or the **CleanBar Hider** Quick Settings tile) to toggle your status bar in one tap.

---

## ⚙️ How It Works

CleanBar runs privileged shell commands directly through the [Shizuku](https://shizuku.rikka.app/) Binder service:

```bash
# Hide status bar globally (immersive policy)
settings put global policy_control immersive.status=*

# Send SystemUI status bar disable flags
cmd statusbar send-disable-flag system-icons clock notification-icons

# Hide individual icons via icon_blacklist
settings put secure icon_blacklist "<comma-separated-slots>"

# Restore everything back to system defaults
cmd statusbar send-disable-flag none
settings put global policy_control ""
settings delete global policy_control
settings delete secure icon_blacklist
```

---

## 🆕 What's New in v1.15.0

- **Opt-In Rewarded Theme Unlocks:** Replaced banner/interstitial ads with voluntary Google AdMob **Rewarded Video** ads (`1 short ad = 1 theme unlocked permanently`; only **Sakura** starts unlocked, and all core features stay 100% free). Zero banners, zero auto-popups.
- **Themes Gallery & Home Pill:** Added top-right **`Themes X/44`** pill on Home, locked mode/theme badges, live unlocked counter, opt-in unlock preview dialog with inline error feedback, and Android 12+ gating for Material You.
- **Shizuku Permission Popup Fix:** Added typed permission request diagnostics and a **2.2s no-popup / denied fallback dialog** guiding Xiaomi/HyperOS users to authorize CleanBar inside Shizuku.
- **2-Pass A-to-Z Audit Fixes:** Fixed `AdsManager` retry deadlock, timeout pausing during UMP consent form, `MainActivity` recreation reward sync, Auto-Backup allowlist (`cleanbar_theme_unlocks.xml` & `app_theme_prefs.xml`), `ImmersiveController` shell exit codes, `KeepAliveService` FGS/race fixes, `BootReceiver`/`ScheduleReceiver` ANR timeouts, `UpdateChecker` off-main cancel & version parsing, offline Restore All Defaults handling, async `LruCache` app icons, and TalkBack switch accessibility.
- **Streamlined UI:** Removed seasonal header overlays, JSON **Backup & Restore**, and the Settings **Donate** card. Updated **[Privacy Policy](https://sachinmandawi.github.io/cleanbar-privacy/)** and Google UMP consent (**Settings → Ad Privacy Choices**).

### Recent Releases (`v1.14.1 – v1.14.7`)
- **v1.14.7:** Hardened update notification checks (`POST_NOTIFICATIONS` + channel importance), separate 12h/24h timestamps, `goAsync()` guards, strict HTTPS `.apk` validation, and `Shizuku.isPreV11()` safety wrapper.
- **v1.14.6:** Added 12-hour direct update notifications (no release notes clutter), restored normal `#3 Face + Icons` adaptive icon, added `HorizontalPager` swipe tabs & Back polish, **More apps** header, and `isShrinkResources = true` (~`1.49 MB`).
- **v1.14.5:** Introduced crisp `108×108` adaptive launcher icon, Android 13+ `<monochrome>` layer, and redesigned `#3 Mini Icons Face` notification & QS tile icon tinted in CleanBar Blue (`#529CCA`).
- **v1.14.4:** Added **Republic Day** tricolor flag wave header overlay (`Jan 24–27`).
- **v1.14.3:** Added automatic **Christmas** (`Dec 20–27`) → **New Year** (`Dec 28–Jan 5`) seasonal header overlays (`withFrameNanos`, zero CPU when inactive).
- **v1.14.2:** Fixed in-app update download spinner so it keeps animating even when Android animation scale is set to `Off (0x)`.
- **v1.14.1:** 3-pass deep audit fixes (off-main `Dispatchers.IO` Backup SAF I/O, FGS notification action guards, race fixes), minimal single-column **Settings** with **Permissions** & **Backup** subpages, ultra-compact dialogs, version pill on **Check for Updates**, and companion app links.

---

## 🛠️ Tech Stack & Architecture

- **Language:** Kotlin `2.0.21`
- **UI Framework:** Jetpack Compose (BOM `2024.12.01`) & Material 3 (`1.3.1`)
- **Build System:** Android Gradle Plugin `8.7.3` (`minSdk 26` / `targetSdk 35`)
- **Privileged Backend:** Rikka Shizuku API `13.1.5` (`api` & `provider`)
- **Ads & Consent:** Google Mobile Ads SDK (`play-services-ads:23.6.0`, rewarded ads only) + Google User Messaging Platform (`UMP`)
- **System Integration:** Quick Settings `TileService`, `specialUse` Foreground Service, `AlarmManager`, `BootReceiver`
- **Testing & CI:** JUnit `4.13.2` unit tests running on GitHub Actions (`testDebugUnitTest`, `assembleDebug`, `assembleRelease`)

### Project Modules (Under `android-app/app/src/main/java/`)
- `com.cleanbar.hider.ads` — `AdsManager` (rewarded-only + UMP), `ThemeUnlockManager` (`ThemeUnlockRules`)
- `com.cleanbar.hider.shizuku` — `ShizukuManager`, `ImmersiveController`, `SystemTweaksController`
- `com.cleanbar.hider.service` — `KeepAliveService`, `StatusBarTileService`
- `com.cleanbar.hider.receiver` — `BootReceiver`, `ScheduleReceiver`, `UpdateNotificationReceiver`
- `com.cleanbar.hider.ui` — `StatusBarScreen`, `BatteryScreen`, `AnimationScreen`, `AppRulesScreen`, `AboutScreen`, `PermissionsScreen`, `ThemesScreen`
- `com.cleanbar.hider.util` — `PreferencesHelper`, `ScheduleHelper`, `ScheduleLogic`, `UpdateChecker`, `UpdateNotificationHelper`, `AppLogger`
- `com.sachinmandawi.{themes,updater}` — Reusable 44-theme catalog with unlock gating & GitHub Releases updater dialogs

---

## 📱 More Apps by Sachin Mandawi

- **[NetCordon](https://github.com/sachinmandawi/NetCordon)** — Rootless firewall via Shizuku.
- **[Notispool](https://github.com/sachinmandawi/Notispool)** — Notification history & recovery.

---

## 📄 License

This project is licensed under the MIT License — see the [LICENSE](LICENSE) file for details.

---

<div align="center">
Developed with ❤️ by <b>Sachin Mandawi</b>
</div>

---

## 👤 Author

**Sachin Mandawi** — *Software & Android Developer*
- 🌐 **Official Website & Portfolio:** [https://sachinmandawi.github.io](https://sachinmandawi.github.io)
- 💻 **GitHub:** [@sachinmandawi](https://github.com/sachinmandawi)
- 📷 **Instagram:** [@sachinmandawi](https://www.instagram.com/sachinmandawi)
- 📌 **Pinterest:** [in.pinterest.com/sachinmandawi](https://in.pinterest.com/sachinmandawi/)
