<div align="center">

<img src="assets/app_logo.png" alt="CleanBar Logo" width="128" height="128" />

# CleanBar

**1-Tap Status Bar Hider for Android • Powered by Shizuku**

*Transform your screen into a 100% bezel-less, distraction-free canvas with a single tap.*

[![GitHub Release](https://img.shields.io/github/v/release/sachinmandawi/CleanBar?color=529CCA&logo=github)](https://github.com/sachinmandawi/CleanBar/releases)
[![Android Platform](https://img.shields.io/badge/Platform-Android%208.0%2B-3DDC84?logo=android&logoColor=white)](https://www.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Shizuku](https://img.shields.io/badge/Privilege-Shizuku%20API-00B4D8)](https://shizuku.rikka.app/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

[**Download APK**](https://github.com/sachinmandawi/CleanBar/releases/latest) • [**Features**](#-features) • [**Screenshots**](#-screenshots) • [**Installation**](#-installation--setup) • [**Tech Stack**](#-tech-stack)

</div>

---

## 📱 Screenshots

<div align="center">
  <table>
    <tr>
      <td align="center" width="20%"><img src="screenshots/01_CleanBar_1Tap_Master_Toggle.png" width="160" alt="1-Tap Master Toggle" /><br /><sub><b>1-Tap Toggle</b></sub></td>
      <td align="center" width="20%"><img src="screenshots/02_CleanBar_Hide_Everything.png" width="160" alt="Hide Everything" /><br /><sub><b>Hide Everything</b></sub></td>
      <td align="center" width="20%"><img src="screenshots/03_CleanBar_Auto_Reapply_On_Unlock.png" width="160" alt="Auto-Reapply on Unlock" /><br /><sub><b>Auto-Reapply</b></sub></td>
      <td align="center" width="20%"><img src="screenshots/04_CleanBar_Schedule_And_Timer.png" width="160" alt="Schedule and Timer" /><br /><sub><b>Schedule & Timer</b></sub></td>
      <td align="center" width="20%"><img src="screenshots/05_CleanBar_Quick_Settings_Tile.png" width="160" alt="Quick Settings Tile" /><br /><sub><b>QS Tile</b></sub></td>
    </tr>
    <tr>
      <td align="center" width="20%"><img src="screenshots/06_CleanBar_Themes_And_Wallpapers.png" width="160" alt="Themes and Wallpapers" /><br /><sub><b>44+ Themes</b></sub></td>
      <td align="center" width="20%"><img src="screenshots/07_CleanBar_No_Root_Shizuku.png" width="160" alt="No Root Shizuku" /><br /><sub><b>No Root</b></sub></td>
      <td align="center" width="20%"><img src="screenshots/08_CleanBar_Diagnostic_Logs.png" width="160" alt="Diagnostic Logs" /><br /><sub><b>Logs</b></sub></td>
      <td align="center" width="20%"><img src="screenshots/09_CleanBar_1Tap_System_Restore.png" width="160" alt="1-Tap System Restore" /><br /><sub><b>1-Tap Restore</b></sub></td>
      <td align="center" width="20%"><img src="screenshots/10_CleanBar_AMOLED_Dark_Mode.png" width="160" alt="AMOLED Dark Mode" /><br /><sub><b>AMOLED Dark</b></sub></td>
    </tr>
  </table>
</div>

---

## ✨ Features (v1.4.0)

- ⚡ **1-Tap Master Toggle:** Instantly hide or restore all status bar elements with a single click.
- 🚫 **Complete Icon & Clock Removal:** Disables system icons, clock, battery percentage, Wi-Fi, 5G, and notification icons seamlessly without root.
- 🛡️ **Auto-Reapply on Unlock & Shade Close:** Keeps your status bar hidden seamlessly across screen locks, device wakeups, and notification center swipes.
- 📋 **In-App Diagnostic & Error Logs:** Monospace log viewer with 1-tap Copy, Share, and Clear to effortlessly report device-specific logs to the developer.
- 🔒 **100% Reversible System Reset:** Dedicated 1-tap "Restore All to System Default" to safely reset all flags and configurations before uninstalling.
- 🎛️ **Quick Settings Tile:** Add the CleanBar tile to your notification shade to toggle status bar visibility from anywhere.
- 🖤 **Zero-Flicker AMOLED Dark UI:** Pitch-black background with contrast enforcement suppression for Android 15 & HyperOS.
- 🚀 **In-App Update Checker:** Check for the latest releases with 1-tap right from the About screen.
- 📳 **Tactile Animated Feedback:** Crisp haptic vibration and micro-scale spring animations on every interactive control.
- 🔒 **No Root Required:** Utilizes the privileged [Shizuku](https://shizuku.rikka.app/) Binder service via Wireless Debugging / ADB.
- 🛡️ **Real-Time State Sync:** Automatically queries and synchronizes real device status on app launch and resume.

---

## 🚀 Installation & Setup

### 1. Set Up Shizuku (One-Time)
1. Install **[Shizuku](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api)** from Google Play Store or GitHub.
2. Start Shizuku using **Wireless Debugging** (Android 11+) or via ADB from your PC.

### 2. Install CleanBar
1. Download the latest **[`CleanBar.apk`](https://github.com/sachinmandawi/CleanBar/releases/latest)** from GitHub Releases.
2. Install the APK on your Android device.

### 3. Grant Permission & Toggle
1. Open **CleanBar** and tap the top **"Tap to Authorize Shizuku"** pill.
2. Click **"Allow All The Time"** on the Shizuku permission prompt.
3. Tap the center **VISIBLE / HIDDEN** button to enjoy a 100% clean screen!

---

## ⚙️ How It Works

CleanBar communicates directly with the Android System Server through privileged Shizuku binder calls:

```kotlin
// 1. Hide system clock, battery, and status notification icons
cmd statusbar send-disable-flag system-icons clock notification-icons

// 2. Apply global immersive status bar policy across all apps
settings put global policy_control immersive.status=*

// 3. Restore all status bar elements instantly
cmd statusbar send-disable-flag none
settings put global policy_control null
```

---

## 🚀 What's New in v1.4.0

• **Added in-app Diagnostic Logs** with 1-tap copy & clear to easily troubleshoot device-specific behavior.  
• **Fixed Android 15 screen flicker** & smoothed notification shade swipe re-apply.

---

## 🛠️ Tech Stack & Architecture

- **Language:** Kotlin 2.0
- **UI Framework:** Jetpack Compose & Material 3
- **Privileged Backend:** Rikka Shizuku API (v13.1.5)
- **Quick Settings:** Android System `TileService`
- **Asynchronous Execution:** Kotlin Coroutines + `Dispatchers.IO`
- **Design System:** Custom CleanBar Dark Color Palette

---

## 📄 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

---

<div align="center">
Developed with ❤️ by <b>Sachin Mandawi</b>
</div>


---

## 👤 Author

**Sachin Mandawi** — *Software & Android Developer*
- 🌐 **Official Website & Portfolio:** [https://sachinmandawi.com](https://sachinmandawi.com)
- 💻 **GitHub:** [@sachinmandawi](https://github.com/sachinmandawi)
- 📷 **Instagram:** [@sachinmandawi](https://www.instagram.com/sachinmandawi)
- 📌 **Pinterest:** [in.pinterest.com/sachinmandawi](https://in.pinterest.com/sachinmandawi/)
