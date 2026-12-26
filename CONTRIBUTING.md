# Contributing to Stillness

Thanks for considering contributing to **Stillness**! Every PR, bug report, OEM compatibility note, or UI refinement is welcome.

## Development Setup

- **JDK:** 17 or 21
- **Android SDK:** API 35 (`compileSdk = 35`, `minSdk = 26`)
- **Gradle:** 8.7+

```bash
git clone https://github.com/hari45wavin/stillness-launcher.git
cd stillness-launcher
echo "sdk.dir=/path/to/Android/Sdk" > local.properties
gradle assembleDebug
```

Install onto a connected device or emulator:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Project Conventions

- Keep dependencies minimal — no analytics, ads, trackers, or unnecessary third-party SDKs.
- Keep all user data strictly on-device.
- Prefer clean, focused Kotlin + Jetpack Compose files matching the existing `data/` · `service/` · `ui/` layout.
- Use [Conventional Commits](https://www.conventionalcommits.org/) (`feat:`, `fix:`, `docs:`, `chore:`, `refactor:`).

## Good First Issues & Roadmap

- [ ] **F-Droid / IzzyOnDroid** reproducible release build metadata
- [ ] Unit tests for `BlockSchedule.isActiveNow()` (including overnight wrap) and `WebsiteFilterVpnService` DNS parsing
- [ ] Per-app notification grouping & swipe-to-dismiss in the Quiet Inbox
- [ ] Reordering favorites directly on Home / Settings
- [ ] Export / import JSON backup via Android Storage Access Framework (file picker)
- [ ] OEM background-service setup notes (Samsung One UI, Xiaomi HyperOS, ColorOS, Nothing OS)

## Submitting a Pull Request

1. Fork the repository and create a branch (`git checkout -b feat/your-feature`).
2. Keep changes focused and verify `gradle assembleDebug` succeeds cleanly.
3. Include screenshots or a short clip if your change updates UI.
4. Open a pull request describing *what* changed and *why*.
