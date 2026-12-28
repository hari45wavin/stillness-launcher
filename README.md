<div align="center">

# Stillness

**A minimal, distraction-free, 100% local Android launcher built with Kotlin & Jetpack Compose.**

Zero ads · Zero subscriptions · Zero tracking · Zero external servers

[![Android CI](https://github.com/hari45wavin/stillness-launcher/actions/workflows/android.yml/badge.svg)](https://github.com/hari45wavin/stillness-launcher/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-white.svg)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.20-7F52FF.svg)](https://kotlinlang.org)
[![API](https://img.shields.io/badge/API-26%2B-3DDC84.svg)](https://developer.android.com/about/versions/oreo)
[![Release](https://img.shields.io/github/v/release/hari45wavin/stillness-launcher?color=black)](https://github.com/hari45wavin/stillness-launcher/releases)

<br/>

<img src="docs/screenshots/hero_banner.png" alt="Stillness Launcher Showcase" width="100%" />

<br/>

[Download APK](https://github.com/hari45wavin/stillness-launcher/releases/latest) · [Features](#features) · [Screenshots](#screenshots) · [Build & Install](#build--install) · [Contributing](CONTRIBUTING.md)

</div>

---

## Screenshots

### Core Launcher & App Organization

| Home Screen | App Drawer (A–Z) | Long-Press Actions | Notification Filter |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" width="210" alt="Minimalist Home Screen" /> | <img src="docs/screenshots/drawer.png" width="210" alt="A-Z App Drawer" /> | <img src="docs/screenshots/app_actions.png" width="210" alt="App Action Menu" /> | <img src="docs/screenshots/notifications.png" width="210" alt="Quiet Notification Filter" /> |

### Digital Detox & Mindful Interventions

| Launch Delay Ring | Pre-Launch Time Picker | Slide to Block (15m–30d) | Focus & Detox Dashboard |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/launch_delay.png" width="210" alt="Mindful Launch Delay" /> | <img src="docs/screenshots/commit_picker.png" width="210" alt="Pre-Launch Time Commitment Picker" /> | <img src="docs/screenshots/slide_to_block.png" width="210" alt="Slide to Block Slider" /> | <img src="docs/screenshots/focus_dashboard.png" width="210" alt="Focus and Screen Time Dashboard" /> |

### Themes & Permissions Hub

| Blocked Confirmation | Settings (OLED Black) | Settings (Warm Paper Light) |
| :---: | :---: | :---: |
| <img src="docs/screenshots/blocked.png" width="210" alt="Blocked Confirmation" /> | <img src="docs/screenshots/settings_dark.png" width="210" alt="OLED Black Settings" /> | <img src="docs/screenshots/settings_warm_paper.png" width="210" alt="Warm Paper Light Theme" /> |

*(All screenshots are cropped directly from a real Android 16 device.)*

---

## Features

### Minimalist Home Screen
- **Centered circular clock ring**: selectable **Battery %**, **Day Progress** (`07:00–23:00`), or live **Pomodoro Focus countdown arc**, with a quiet status dot (Focus / Dumb Phone / Schedule / Filtered Inbox)
- **Minimal monochrome corner icons**: Focus (upper-left), Settings (upper-right), classic Phone handset (bottom-left), Camera (bottom-right)
- **Tap the clock** to open the system Clock app; **double-tap Home** to lock (Device Admin — UPI/bank safe!)
- **Pure text favorites & expandable folders** with identical typography on Home and the App Drawer, plus Move Up / Move Down reordering
- **Natural gestures**: swipe to the right-side page or swipe up for **All Apps**, swipe down for the notification shade, swipe left for **Notification Filter** — smooth GPU `graphicsLayer` parallax + crisp micro-haptics
- **5 Themes, Auto Day/Night & Live Typography**: OLED Black, Charcoal, Warm Paper (light mode with dark status/nav bar icons), Soft Slate, High Contrast · optional sunrise/sunset auto-switch · Sans Serif / Serif / Monospace · 4 font sizes · Left / Center / Right alignment

### App Drawer & Organization
- Instant **A–Z text-only app list** powered by `LauncherApps` with automatic **Work Profile** support (`[W]` badge)
- **Initials & fuzzy search** (`wa` → `WhatsApp`, `at` → `Attendance Tracker`) with auto-open keyboard and optional auto-launch on single match
- **Quiet recent apps strip** at the top of the drawer (toggleable)
- **A–Z fast-scroll index** on the right edge
- **App renaming**, **Hidden Apps vault** (double-tap `"All Apps"` header — public count hidden by default), **custom folders**, and **pin/unpin/reorder favorites**
- Long-press action menu: Open, Pin/Unpin, Move Up/Down, Rename, Folder, Hide/Unhide, Mindful Rules, Block Now, App Info, Uninstall

### Digital Detox & Focus Tools
- **Mindful Launch Delay**: breathing countdown ring showing **`Opened N× today`** → **pre-launch time commitment picker** (`1 min` / `5 min` / `10 min` / `15 min` / `CLOSE`)
- **In-App Time Reminders & Daily Limits**: prompts when your chosen time or daily limit runs out, with **`TAKE ME OUT`** and **`1 min` / `5 min` / `15 min`** extend options
- **One-Tap Dumb Phone Mode**: `2h` / `8h` / `12h` essential-apps-only lockdown (also available as a **Quick Settings Tile**)
- **Quiet-Day Streak**: tracks consecutive days under your configurable daily screen-time goal
- **Tactile App Blocker (`Slide to block`)**: dotted duration slider (`15m` → `30d` digital detox) with haptic drag confirmation and optional strict unlock phrase
- **Blocking Schedules**: recurring schedules (e.g. Deep Work, Wind Down) with overnight wrap and optional website blocking
- **Pomodoro Focus Sessions**: quick `25m`, `45m`, `60m`, `90m` focus timers with a live countdown arc around the Home clock
- **Quick Settings Tiles**: pull down the shade anywhere to toggle **Grayscale** or **Dumb Phone Mode**
- **Exact Screen-Time Dashboard**: single cached `UsageEvents` pass on `Dispatchers.IO` since midnight (avoids `INTERVAL_DAILY` rolling-bucket overcounting)

### System Integrations
- **UPI- and Banking-Safe Focus Guard (`UsageStatsManager`)**: runs outside-launcher blocking, launch delays, session reminders, daily limits & per-app grayscale **without enabling `AccessibilityService`** (so PhonePe, GPay, Paytm, BHIM, and banking apps stay unblocked)
- **Notification Filter & Quiet Inbox** (`NotificationListenerService`): silences distracting apps out of your status bar while letting urgent keywords (OTP, code, call, emergency) through
- **Monochrome / Grayscale Mode** (`WRITE_SECURE_SETTINGS`): global toggle and per-app automatic grayscale when entering distracting apps
- **Website Blocker** (`VpnService` + Accessibility URL guard — two complementary layers covering *different* gaps):
  - **Local DNS sinkhole (`VpnService`)**: returns `NXDOMAIN` locally for plain UDP/53 lookups across non-DoH apps/clients (no external telemetry servers). Because Android only allows **one active `VpnService`**, Stillness shows an explicit pre-prompt disclaimer — enabling it displaces any existing VPN, and declining leaves every other launcher feature working normally.
  - **Accessibility browser URL guard**: catches blocked domains in supported browsers' address bars *even when DNS-over-HTTPS (DoH) is enabled*, though it relies on known view IDs and does not cover WebViews or unmapped browsers.
- **Widgets Support** (`AppWidgetHost`): pick, embed, and manage standard Android widgets
- **Permissions Hub & Local JSON Backup**: live status for every OS permission plus clipboard JSON export/import

---

## Architecture

```text
app/src/main/java/com/personal/minimalistlauncher/
├── MinimalistApp.kt
├── data/
│   ├── Models.kt                      # Config, rules, schedules, folders, themes
│   ├── LauncherStore.kt               # Local JSON persistence, StateFlow, backup export/import
│   └── AppRepository.kt               # LauncherApps (Work Profile) & exact UsageEvents
├── service/
│   ├── LauncherMonitorService.kt      # AccessibilityService: blocker, delays, reminders, URL guard, lock
│   ├── FilteredNotificationService.kt # NotificationListenerService: quiet inbox filter
│   ├── WebsiteFilterVpnService.kt     # Local-only DNS sinkhole VPN for domain blocking
│   ├── GrayscaleController.kt         # System monochrome toggle via WRITE_SECURE_SETTINGS
│   └── PermissionUtils.kt             # Live permission checks & system settings intents
└── ui/
    ├── theme/Theme.kt                 # 5 palettes, typography & light/dark bar icon sync
    ├── components/Common.kt           # Reusable rows, toggles, pills & dialogs
    ├── MainActivity.kt                # Home pager, drawer/settings/widgets host, VPN flow
    ├── HomeScreen.kt                  # Clock ring, corner icons, NestedScroll gestures, favorites
    ├── AppDrawerSheet.kt              # Fuzzy search, A–Z strip, actions & SlideToBlockDialog
    ├── InterventionActivity.kt        # Launch delay ring, commit picker, reminder & block screen
    ├── FocusDashboardScreen.kt        # Screen time, Pomodoro, schedules, grayscale & web blocker
    ├── NotificationInboxScreen.kt     # Grouped quiet notification inbox & filter picker
    ├── WidgetsScreen.kt               # AppWidgetHost viewer, picker & remover
    └── SettingsScreen.kt              # Permissions Hub, themes, fonts, folders & JSON backup
```

---

## Build & Install

### Option 1: Install Prebuilt APK
Download the latest APK from **[GitHub Releases](https://github.com/hari45wavin/stillness-launcher/releases/latest)** (also works cleanly with **Obtainium**).

### Option 2: Build from Source
Requirements: **JDK 17+**, **Android SDK (API 35)**, **Gradle 8.7+**.

```bash
git clone https://github.com/hari45wavin/stillness-launcher.git
cd stillness-launcher
echo "sdk.dir=/path/to/Android/Sdk" > local.properties
gradle assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Optional One-Time ADB Permissions

Grant system grayscale and usage-stats access directly from a computer:

```bash
adb shell pm grant com.personal.minimalistlauncher android.permission.WRITE_SECURE_SETTINGS
adb shell appops set com.personal.minimalistlauncher GET_USAGE_STATS allow
```

---

## Permissions Overview

| Permission / Service | Purpose | Required? |
| :--- | :--- | :--- |
| `HOME` role (Default Launcher) | Replace the standard app grid | Yes |
| `QUERY_ALL_PACKAGES` | List & search installed apps (including Work Profile) | Yes |
| `AccessibilityService` | Outside-launcher blocking, launch delays, session reminders, URL guard, double-tap lock | Recommended |
| `PACKAGE_USAGE_STATS` | Screen-time dashboard & daily limits | Optional |
| `NotificationListenerService` | Notification Filter & Quiet Inbox | Optional |
| `WRITE_SECURE_SETTINGS` | Global & per-app monochrome/grayscale toggle | Optional (ADB) |
| `VpnService` | Local on-device DNS sinkhole for website blocking | Optional |

## Privacy

All settings, rules, hidden/renamed apps, folders, and filtered notifications stay strictly on-device in local app preferences. The website blocker VPN runs a local DNS sinkhole on-device and forwards non-blocked DNS queries directly over a protected UDP socket — no data is sent to any developer server.

## Contributing

Contributions are very welcome! See [CONTRIBUTING.md](CONTRIBUTING.md) for setup, conventions, and good first issues.

## License

[MIT](LICENSE)
