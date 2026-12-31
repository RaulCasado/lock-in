# Lock In

An open-source Android app that adds a short pause before leisure apps, closes short-form scrolling after a shared limit, and measures screen time locally with no internet permission.

![Android 14+](https://img.shields.io/badge/Android-14%2B-3DDC84)
![Kotlin 2.2.21](https://img.shields.io/badge/Kotlin-2.2.21-7F52FF)
![License: MIT](https://img.shields.io/badge/License-MIT-yellow)
![No INTERNET permission](https://img.shields.io/badge/permissions-no%20INTERNET-2ea44f)
[![CI](https://github.com/RaulCasado/lock-in/actions/workflows/ci.yml/badge.svg)](https://github.com/RaulCasado/lock-in/actions/workflows/ci.yml)

**Contents:** [Screenshots](#screenshots) · [Features](#features) · [Requirements](#requirements) · [Installation](#installation) · [Getting started](#getting-started) · [Tour](#tour) · [The science](#the-science) · [Architecture](#architecture) · [Troubleshooting](#troubleshooting) · [Privacy](#privacy) · [Testing](#testing) · [Contributing](#contributing) · [License](#license)

## Screenshots

<table>
<tr>
<td align="center"><img src="docs/media/home.png" alt="Lock In home screen with clock, date and shortcuts" width="200"><br><sub>Home: clock, date and shortcuts</sub></td>
<td align="center"><img src="docs/media/all-apps.gif" alt="All apps screen with search field and app list" width="200"><br><sub>All apps: search and launch</sub></td>
<td align="center"><img src="docs/media/pause.gif" alt="Pause screen with countdown and Close and Enter actions" width="200"><br><sub>Pause: wait, then choose</sub></td>
<td align="center"><img src="docs/media/session-picker.png" alt="Session picker with minute wheel" width="200"><br><sub>Session picker: 1 to 10 minutes</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/media/today.png" alt="Today screen with six metrics and check-in action" width="200"><br><sub>Today: metrics and check-in</sub></td>
<td align="center"><img src="docs/media/progress.png" alt="Progress screen with averages, chart, pause outcomes and review" width="200"><br><sub>Progress: averages, chart and review</sub></td>
<td align="center"><img src="docs/media/settings.png" alt="Settings screen with all setting groups" width="200"><br><sub>Settings: apps, limits and permissions</sub></td>
<td align="center"><img src="docs/media/onboarding.png" alt="Onboarding screen with starting-point presets" width="200"><br><sub>Onboarding: presets and permissions</sub></td>
</tr>
</table>

## Features

- Timed pause: 10 seconds in Soft and Balanced, 20 in Firm; "Close" always works, "Enter" waits for zero, and Firm asks for "Press and hold to enter" (1.6 seconds).
- Sessions of 1 to 10 minutes; "Your time is up." offers "A bit more" or "Close".
- Per-app daily limits (15/30/45/60 or custom minutes, 0 blocks the day) and a shared "Leisure limit" of 2–5 hours for apps marked "Counts as leisure".
- Shared scroll closure: TikTok, TikTok Go, X, Reddit, Threads, Instagram Reels and YouTube Shorts share one shift, then close. Starting values, all editable in Settings: 10-minute shift, 60 minutes closed, 3 shifts a day, closed 21:00–09:00.
- Surface detection for Instagram Reels and Stories, and YouTube Shorts, with an optional whole-app fallback.
- Loosening a rule waits 24 hours; tightening applies at once. Grayscale runs only while scrolling and needs secure settings over ADB.
- Measurements, daily check-in, 7-day chart, pause outcomes and "The week in three sentences", with local CSV/JSON export and deletion.
- Text-only home with search, editable messages, daily and weekly reminders (22:00 and Sunday 17:00 until you change them), English/Spanish, System/Light/Dark themes, and accessibility self-repair when allowed.

## Requirements

- Android 14+ (minSdk 34, targetSdk 34).
- JDK 17 and Android SDK Platform 36 (compileSdk 36); Gradle wrapper 8.13.

## Installation

No APKs are published; build from source.

```bash
git clone https://github.com/RaulCasado/lock-in.git
cd lock-in
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Debug APK: `app/build/outputs/apk/debug/app-debug.apk`. To sign a release build with `keystore.properties`, see [docs/SETUP.md](docs/SETUP.md).

## Getting started

1. **First launch.** Finish onboarding: welcome, "Choose your starting point" (Soft, Balanced or Firm), "Permissions", then "Start". No app is protected yet.
2. **Grant permissions.** Use onboarding or Settings → "Permissions".

   | Permission | Why | Without it |
   |---|---|---|
   | Usage access | Measures screen time and app use. | Today says "Usage access is missing"; Progress has no data; limits cannot count. Pauses still work. |
   | Accessibility | Detects the foreground app, pause and scroll closure. | No pause, closure or grayscale trigger; the app warns on every tab. |
   | Notifications | Shows status, alerts and reminders. | Reminders and status alerts are hidden; measuring and pausing continue. |
   | Battery | Keeps the monitor and accessibility service alive. | Android may stop pause protection until the service returns. |
   | Secure settings | Grayscale and automatic service repair. | Grayscale is skipped; repair stays manual. Granted over ADB. |

   Exact steps and ADB commands are in [docs/SETUP.md](docs/SETUP.md).
3. **Make Lock In the home app.** Settings → Apps → Default apps → Home app → Lock In, or press Home and choose Lock In → Always.
4. **Choose protected apps.** Settings → "Apps with pause": enable apps, then set "Pause on open", "Counts as leisure", "Daily time", "Blocked parts" and the whole-app fallback. Tightening applies now; loosening waits 24 hours.
5. **Choose home shortcuts.** Settings → "Home apps": pick up to six apps with search. The home starts with no shortcuts; you choose them there.
6. **HyperOS/Xiaomi.** Enable USB debugging and "Install via USB", allow Autostart, set Battery to "No restrictions", lock in Recents, and re-apply app-op `10008` after every reinstall. Full steps are in [docs/SETUP.md](docs/SETUP.md).
7. **Check.** Open an enabled app: the pause should appear, Settings → "Permissions" should be green, and the notification should read "Protection active".

## Tour

**Onboarding.** Welcome, "Choose your starting point" (Soft, Balanced, Firm) and "Permissions" (Usage access, Accessibility, Battery).

**Home.** Time and date over the wallpaper, your shortcuts and "All apps". Swipe up to open "All apps"; swipe down or Back returns home.

Swiping left or right can open an app of your choice or the camera. Both do nothing until you set them in Settings → "Home apps"; apps with a pause are not offered, so a gesture is never a way around it.

**All apps.** Search and launch apps with the keyboard ready. A single exact match opens after 3 characters unless it has an active pause; whole-app scroll apps only match their full name outside a closure, and during one the search says what time it ends.

**Pause.** Full-screen wait with app name, message and countdown; "Close" always works and media audio is muted. After it: "Enter" or "Press and hold to enter", then the 1–10 minute picker. Budget blocks say "Today's limit reached." and scroll blocks say "Scrolling is closed.", with no continue action.

**Today.** Six metrics with goals (Daily screen time, Leisure apps, Unlocks, First hour, Before sleep, Screen-free blocks), "Most used today" and "Log the day".

**Today's check-in.** Pre-filled screen time, unlocks and leisure minutes, three yes/no questions and a note.

**Progress.** Screen and leisure averages against the starting baseline, a 7-day chart, missing days, and "When the pause appears" with closed, left and reopened counts.

**The week in three sentences.** "One achievement", "One pattern" and "One experiment" per week; all three are required.

**Settings.** "Apps with pause", "Home apps", "Leisure limit", "Messages", "Intensity", "Reminders", "Theme", "Your data" and "Permissions", with pending 24-hour changes.

**Protection banner.** Shows above every tab when accessibility stops, with "Reactivate now", "Open accessibility" and, on Xiaomi, "Open Autostart".

## The science

Lock In is a self-regulation tool, not medical treatment; it does not diagnose or treat addiction. Full evidence, effect sizes and limits are in [docs/SCIENCE.md](docs/SCIENCE.md).

| Mechanism | What the app does | What the evidence says | How strong it is |
|---|---|---|---|
| Breathing pause | Timed wait with countdown and "Close"; no guided breathing animation. | [Grüning et al. (2023)](https://pmc.ncbi.nlm.nih.gov/articles/PMC9974409/): 36% dismissed, 57% fewer openings; delay and dismiss worked, messages alone not. [Haliburton et al. (2024)](https://www.medien.ifi.lmu.de/pubdb/publications/pub/haliburton2024chi/haliburton2024chi.pdf): fewer attempts, quick rebound. [Hansen et al. (2026, preprint)](https://doi.org/10.31234/osf.io/ruvp3_v2): 6-second wait cut daily use 38.0%, sessions 44.1% longer. | Moderate for fewer openings; weak for lasting change. |
| Shared scroll budget | 10-minute shared shift; then 60 minutes closed; 3 shifts a day and 21:00–09:00 closure. | [Kim et al. (2019)](https://ic.kaist.ac.kr/publications/papers/kim2019goalkeeper.pdf): warnings −32.1 min/day (n.s.), lockouts −50.4, midnight −73.7, more frustration. [Collis & Eggers (2022)](https://pmc.ncbi.nlm.nih.gov/articles/PMC9401146/): time moved to messaging, total unchanged. [Allcott et al. (2022)](https://www.aeaweb.org/articles?id=10.1257/aer.20210867): next-day limits cut six social/entertainment apps 22 min/day (16%). | Moderate for closures; indirect for this rule. |
| Delay before loosening | Tightening applies now; loosening waits 24 hours and needs automatic time. | [Allcott et al. (2022)](https://www.aeaweb.org/articles?id=10.1257/aer.20210867): next-day limits held over 12 weeks. [Kovacs et al. (2021)](https://arxiv.org/abs/2101.11743): 8,000+ HabitLab users drifted toward easier interventions. | Indirect; the 24-hour delay itself is untested. |
| Grayscale | Only while scrolling in supported apps/surfaces; previous setting restored. | [Holte & Ferraro (2020)](https://doi.org/10.1080/03623319.2020.1737461): 73 of 161 students used grayscale 8–10 days; screen time 37.9 min/day lower, video unchanged, anxiety/depression improved in both groups. [Dekker & Baumgartner (2024)](https://pure.uva.nl/ws/files/227312734/Is_life_brighter_when_your_phone_is_not.pdf): 84 users, −20 min/day, unlocks unchanged, better control and less stress. | Moderate for total time; weak for video or wellbeing; scoped use untested. |
| Weekly review | "The week in three sentences" plus daily check-in and reminders. | [Harkin et al. (2016)](https://doi.org/10.1037/bul0000025): 138 studies, N=19,951; goal attainment d=0.40, stronger when recorded/reported. [Gollwitzer & Sheeran (2006)](https://doi.org/10.1016%2FS0065-2601%2806%2938002-1): if–then plans d=0.65. [Kluger & DeNisi (1996)](https://doi.org/10.1037/0033-2909.119.2.254): feedback d=0.41, over a third negative. | Moderate generally; indirect for screen time. |

## Architecture

Dependencies follow `settings.gradle.kts` and each `build.gradle.kts`; event path, module details and decisions are in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

```mermaid
graph TD
  app[":app"] --> core-model[":core-model"]
  app --> core-domain[":core-domain"]
  app --> core-data[":core-data"]
  app --> core-platform[":core-platform"]
  app --> service-a11y[":service-a11y"]
  app --> service-monitor[":service-monitor"]
  app --> core-designsystem[":core-designsystem"]

  core-domain --> core-model
  core-data --> core-model
  core-data --> core-domain
  core-data --> core-platform
  core-platform --> core-model
  core-platform --> core-domain
  service-a11y --> core-model
  service-a11y --> core-domain
  service-a11y --> core-data
  service-a11y --> core-platform
  service-a11y --> core-designsystem
  service-monitor --> core-model
  service-monitor --> core-domain
  service-monitor --> core-data
  service-monitor --> core-platform
```

| Module | Why it is separate |
|---|---|
| `:core-model` | Pure Kotlin models with no Android imports; shared vocabulary. |
| `:core-domain` | Pure Kotlin rules; Detekt and `ArchitectureTest` forbid Android imports. |
| `:core-data` | Room, DataStore, repositories, importer and export behind interfaces. |
| `:core-platform` | Android adapters for usage, permissions, secure settings, files and status. |
| `:core-designsystem` | Compose theme and components reused by `:app` and the pause screen. |
| `:service-a11y` | Accessibility lifecycle, routing, detection, pause screen and gates. |
| `:service-monitor` | Foreground monitor, boot receiver, watchdog, guardian and notifications. |
| `:app` | The only application module: UI, home, WorkManager and Hilt wiring. |

## Troubleshooting

Full table: [docs/SETUP.md](docs/SETUP.md).

| Symptom | Cause | Fix |
|---|---|---|
| No pause appears or "Accessibility permission is missing". | Accessibility service off or unbound. | Enable Settings → Accessibility → Lock In; on Xiaomi check Autostart and Recents. |
| Accessibility says "Restricted setting". | The APK was opened on the phone instead of installed with `adb install`. | App info → ⋮ → "Allow restricted settings"; if it is missing (HyperOS), run `adb shell appops set com.raul.lockin ACCESS_RESTRICTED_SETTINGS allow`. |
| "Pauses are stopped" after Android closed Lock In. | Process killed or accessibility marked crashed. | Wait a minute for self-repair, tap "Reactivate now" if secure settings are granted, or toggle Lock In; on Xiaomi check app-op `10008`. |
| Grayscale never turns on. | Secure settings missing, or not scrolling in a supported app/surface. | Grant `WRITE_SECURE_SETTINGS` over ADB; grayscale is scoped to scrolling. |
| "Scrolling is closed." or "Turn on automatic time...". | Quiet hours, shift spent, or automatic time off. | Wait for the shown time; enable automatic date and time. |
| A rule change has not taken effect. | Loosening waits 24 hours; pending changes need automatic time. | Wait for the "today/tomorrow at ..." note or enable automatic time. |
| Today says "Usage access is missing" or has no data. | Usage access not granted or no events imported. | Grant Usage access, return to Today and tap "Try again". |

## Privacy

- No `INTERNET` permission in [app/src/main/AndroidManifest.xml](app/src/main/AndroidManifest.xml); `usesCleartextTraffic="false"`, no analytics, ads or accounts. `ReleaseManifestTest` checks the merged release manifest.
- Data stays on the device in Room and DataStore. `allowBackup="false"`, `fullBackupContent="false"` and `data_extraction_rules.xml` exclude backup and transfer. Usage events last 14 days; daily aggregates 400 days. Export uses the system file picker; deletion is local.
- Accessibility reads window package/class/bounds, view IDs, node classes, bounds, visibility and selected flags for IDs in `surface_rules.json`. It never reads text, descriptions, messages, passwords or keyboard input; it ignores input methods, SystemUI and non-interruptible packages. Usage access reads event types, packages, classes and timestamps only.
- Grayscale restores the previous secure setting; `WRITE_SECURE_SETTINGS` is granted and revoked only over ADB.

## Testing

```bash
./gradlew test
./gradlew lintDebug detekt spotlessCheck
./gradlew koverVerify koverHtmlReport
./gradlew :core-domain:pitest :core-model:pitest
```

Coverage gates: `:core-domain` ≥90% lines and ≥85% branches, `:core-data` ≥80% lines, aggregate ≥75% lines; mutation thresholds 93% (`:core-domain`) and 64% (`:core-model`). Instrumented tests need an Android 14+ emulator; commands and full gates are in [docs/QUALITY_GATES.md](docs/QUALITY_GATES.md).

```bash
python3 tools/docs/check_readme.py --online
python3 tools/privacy/check_privacy.py --generic-only
```

To run these checks before every push, enable the pre-push hook:

```bash
git config core.hooksPath tools/hooks
```

The hook checks privacy first, then runs `tools/check.sh` (Spotless, Detekt, unit tests, lint, instrumented-test compile, Kover and debug build), and GitHub Actions repeats the same gates.

## Contributing

- Keep Lock In offline: no `INTERNET`, accounts or analytics. Keep `:core-model` and `:core-domain` free of `android.*` and `androidx.*` imports.
- Add or update tests and run `test`, `lintDebug`, `detekt`, `spotlessCheck` and `koverVerify`.
- Keep English/Spanish strings in sync under `*/src/main/res/values-en/strings.xml`. Never commit keys, keystores or `keystore.properties`.
- Enable the push guard with the command in [Testing](#testing). Without the owner's private list, run `python3 tools/privacy/check_privacy.py --generic-only`.
- Update the README and the [documentation index](docs/README.md) when behaviour or architecture changes.

## License

Lock In is released under the [MIT License](LICENSE).

Copyright (c) 2026 RaulCasado
