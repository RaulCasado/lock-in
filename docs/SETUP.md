# Setup, permissions and troubleshooting

Detailed setup steps for [Lock In](../README.md). There are no published APKs and no Play Store listing; build from source.

## Build from source

Requirements: Android 14+ device, JDK 17, Android SDK Platform 36 (compileSdk 36), Gradle wrapper 8.13. Android Studio is not required.

```bash
git clone https://github.com/RaulCasado/lock-in.git
cd lock-in
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
./gradlew :app:assembleDebug
adb devices
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Sign your own release

Create your own keystore outside version control:

```bash
keytool -genkeypair -v -keystore release.keystore -alias lockin \
  -keyalg RSA -keysize 2048 -validity 10000
```

Create `keystore.properties` in the repository root (it is ignored by Git) with these keys and obviously fake values:

```properties
storeFile=release.keystore
storePassword=<your-store-password>
keyAlias=lockin
keyPassword=<your-key-password>
```

`storeFile` is resolved from the repository root. Build and install:

```bash
./gradlew :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

The release build is signed with your key and does not enable R8 (`isMinifyEnabled = false`). Debug and release builds use different signatures. If you switch between them, uninstall the existing package first (`adb uninstall com.raul.lockin`); uninstalling deletes all Lock In data, so export CSV/JSON first from Settings → "Your data" if you want to keep it.

## Permissions

| Permission | Why Lock In needs it | Where to grant it | What stops working without it |
|---|---|---|---|
| Usage access (`PACKAGE_USAGE_STATS`, app-op `GET_USAGE_STATS`) | Reads `UsageStats` events to measure screen time, unlocks, first hour, pre-sleep time and app usage. | Settings → Security & privacy → Usage access → Lock In. The app opens this screen from onboarding, Today and Settings → "Permissions". Or: `adb shell appops set com.raul.lockin GET_USAGE_STATS allow`. | Today says "Usage access is missing" and shows no figures. Progress has no data. Per-app and leisure limits have no usage to count. Pauses still work through accessibility. |
| Accessibility | Detects the foreground app, shows the pause, detects Reels/Stories/Shorts and starts the scroll closure. | Settings → Accessibility → Lock In, or "Open accessibility" in Settings → "Permissions". | No pause, scroll closure or grayscale trigger. The app shows "Accessibility permission is missing" or "Pauses are turned off" on every tab. |
| Notifications (`POST_NOTIFICATIONS`) | Shows the foreground service status, protection alerts, the 22:00 check-in and the Sunday 17:00 review. | Settings → Apps → Lock In → Notifications, or "Open notifications" in Settings → "Permissions". | Reminders are not posted; status and protection alerts are hidden. Measuring and pausing continue. |
| Battery (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) | Keeps the monitor and accessibility service alive when Android manages background work. | Settings → Apps → Lock In → Battery → Unrestricted, or "Open battery" in Settings → "Permissions", which opens the battery page of Lock In. | Android may stop or freeze Lock In; pauses stop until the service returns. |
| Secure settings (`WRITE_SECURE_SETTINGS`) | Switches grayscale while scrolling and lets the app restart its accessibility service if Android stops it. | Granted over ADB: `adb shell pm grant com.raul.lockin android.permission.WRITE_SECURE_SETTINGS`. Revoke with `adb shell pm revoke com.raul.lockin android.permission.WRITE_SECURE_SETTINGS`. | Grayscale is skipped. Automatic repair is disabled; the banner asks you to toggle accessibility yourself. |

### "Restricted setting" when enabling accessibility

Android 13 and later block accessibility for apps installed by opening a downloaded or local APK, for example from Files. Installing with `adb install` does not trigger the block.

1. Try to enable Lock In in Accessibility once, so Android shows the "Restricted setting" dialog.
2. Open App info → Lock In → ⋮ → "Allow restricted settings".
3. If that option is missing, allow it over ADB (tested on a HyperOS phone whose App info does not offer it):

```bash
adb shell appops set com.raul.lockin ACCESS_RESTRICTED_SETTINGS allow
```

Optional Doze whitelist: `adb shell dumpsys deviceidle whitelist +com.raul.lockin`.

## Make Lock In the home app

Lock In declares a `HOME` activity (`HomeActivity`). Open Settings → Apps → Default apps → Home app → Lock In, or press Home and choose Lock In, then Always. From a terminal:

```bash
adb shell cmd package set-home-activity com.raul.lockin/.ui.home.HomeActivity
```

The home starts with no shortcuts. Choose up to six apps in Settings → "Home apps" using the search field. Whole-app scroll apps are not offered.

## First-run checklist

1. Finish onboarding: welcome, "Choose your starting point" (Soft, Balanced or Firm), "Permissions", then "Start".
2. Grant the permissions in the table above.
3. Set Lock In as the default home app.
4. Open Settings → "Apps with pause": enable the apps you want, then tap each app to set "Pause on open", "Counts as leisure", "Daily time", "Blocked parts" and the whole-app fallback. No app is protected after onboarding until you do this.
5. Open Settings → "Home apps" and pick your shortcuts.
6. Open an enabled app: the pause should appear. Settings → "Permissions" should show the expected statuses and the notification should read "Protection active".

## HyperOS / Xiaomi extra steps

1. In Developer options enable "USB debugging" and "Install via USB". If the ROM offers it, also enable "USB debugging (Security settings)" so ADB can grant `WRITE_SECURE_SETTINGS`.
2. In App info → Lock In, enable Autostart, set Battery to "No restrictions", and lock Lock In in Recents. On Xiaomi the app also shows "Open Autostart" when protection has stopped.
3. After every `adb install -r`, wait about 10 seconds and enable the Autostart app-op again, because reinstalling resets it to ignore:

   ```bash
   adb shell appops set com.raul.lockin 10008 allow
   adb shell appops get com.raul.lockin 10008
   ```

   The second command must report `allow`. Then check that the Lock In switch is on in the Autostart list: on HyperOS 2 it stayed off while the app-op reported `allow`, and only tapping it turned it on. Without Autostart, a HyperOS memory cleanup can leave the accessibility service stopped until you open Lock In or toggle it off and on. See [HYPEROS_CHECKLIST.md](HYPEROS_CHECKLIST.md) and [ADR-008](adr/ADR-008-proteccion-por-vivacidad.md).
4. If `adb install` fails with `INSTALL_FAILED_USER_RESTRICTED`, unlock the phone, confirm the install dialog, and check "Install via USB". As a fallback, copy the APK to the phone and open it from Files with the system package installer; Android then blocks accessibility until you [allow restricted settings](#restricted-setting-when-enabling-accessibility).
5. If enabling accessibility shows a restricted-setting dialog, run `adb shell appops set com.raul.lockin ACCESS_RESTRICTED_SETTINGS allow`; App info on HyperOS may not offer the option.
6. Optional: add Lock In to the Doze whitelist with `adb shell dumpsys deviceidle whitelist +com.raul.lockin`.

## Full troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| No pause appears; the app shows "Accessibility permission is missing" or "Pauses are turned off". | The accessibility service is off or not bound. | Open Settings → "Permissions" and turn Lock In on in Settings → Accessibility → Lock In. On Xiaomi also check Autostart and Recents. |
| The banner says "Pauses are stopped" and shows when Android closed Lock In. | Android stopped the process or marked the accessibility service crashed (for example a HyperOS memory cleanup). | Wait about a minute for the monitor's guardian to toggle the service back on (20-second grace, up to three restarts two minutes apart), or tap "Reactivate now" if secure settings are granted. If it fails, switch Lock In off and on in Accessibility. On Xiaomi check `adb shell appops get com.raul.lockin 10008` and set it to `allow`. |
| Enabling accessibility says the setting is restricted. | The APK was opened on the phone instead of installed with `adb install`; Android blocks accessibility until restricted settings are allowed. | Open App info → Lock In → menu → allow restricted settings, or run `adb shell appops set com.raul.lockin ACCESS_RESTRICTED_SETTINGS allow`. |
| Grayscale never turns on. | `WRITE_SECURE_SETTINGS` is missing, or you are not looking at a supported scroll app/surface while its scroll is open. | Grant it with `adb shell pm grant com.raul.lockin android.permission.WRITE_SECURE_SETTINGS`; check Settings → "Permissions" → "Secure settings". Grayscale is scoped to supported scrolling, not the whole phone. |
| "Scrolling is closed." appears in the morning or evening, or after a few minutes. | Quiet hours are 21:00–09:00; each 10-minute shift closes all scroll apps for 60 minutes, and the third shift closes until 09:00. | Wait for the time shown in "It opens at HH:MM." There is no continue action by design. If the detail says "Turn on automatic time on your phone to open it.", enable automatic date and time. |
| A rule change has not taken effect. | Loosening changes (lower pause, larger or no limit, disabling an app, removing leisure, lower intensity) wait 24 hours. | Wait for the "today at ..." or "tomorrow at ..." note. If it says "... when automatic time is turned on", enable automatic time. Stricter changes apply immediately. |
| Today says "Usage access is missing" or "No data for today yet". | Usage access is not granted, or the first import found no events yet. | Grant access in Settings → Security & privacy → Usage access, or run `adb shell appops set com.raul.lockin GET_USAGE_STATS allow`. Return to Today and tap "Try again". |
| Reels, Stories or Shorts do not pause after an app update, or a floating video escapes the pause. | Surface detection uses view IDs and sizes that can change between app versions; Picture-in-Picture windows are intentionally skipped. | In Settings → "Apps with pause", open the app and enable "If the part is not recognized, pause the whole app". After "Close" in Reels/Shorts Lock In sends Back and tries to dismiss the floating window. |
| `adb install` fails with `INSTALL_FAILED_USER_RESTRICTED`. | HyperOS blocked the shell install. | Unlock the phone, enable "Install via USB" and "USB debugging (Security settings)", confirm the dialog, or copy the APK and install it from Files with the system installer. |
| `adb install` fails after switching debug and release builds. | Debug and release are signed with different keys. | Export your data from Settings → "Your data" first if you want to keep it, then uninstall the existing package (`adb uninstall com.raul.lockin`) and install the other build. Uninstalling deletes all Lock In data. |

Known limits: the blocked app can be visible for about 0.2–0.5 seconds before the pause covers it; a session lives in the accessibility process and is lost if Android restarts that service; Picture-in-Picture is not detected; web browsers are outside the scroll closure; and any user can turn off accessibility or uninstall the app. Lock In is not a kiosk.
