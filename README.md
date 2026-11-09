# Lockdown

A strict app blocker for Android (Kotlin + Jetpack Compose), made for a Samsung Galaxy on Android 14+.
minSdk 26, targetSdk/compileSdk 37 (Android 17).

## Get the app on your phone

Every push to GitHub builds a debug APK with GitHub Actions and publishes it as a **GitHub Release**.

1. On your phone open **github.com/Urbanuc/AppBlocker → Releases** (the newest is marked *Latest*).
2. Download **Lockdown.apk** and open it. Allow your browser / My Files to *install unknown apps* when asked.
3. Updates install over the old version (every build is signed with the same key), so your timers and settings stay.

## Permissions (the app walks you through these on first launch)

| Permission | Why | Where on a Samsung |
|---|---|---|
| **Accessibility** | Sees which app opens and covers blocked apps | Settings → Accessibility → Installed apps → Lockdown → On. If it's greyed out ("Restricted setting"): Settings → Apps → Lockdown → ⋮ (top right) → *Allow restricted settings*, then try again |
| **Usage access** | Measures app time for limits and stats | Settings → Apps → ⋮ → Special access → Usage data access → Lockdown |
| **Display over other apps** | Block screen on top of other apps | Settings → Apps → ⋮ → Special access → Appear on top → Lockdown |
| **Notifications** | Countdown notification, study/break alerts | Pop-up on first launch |
| **Camera** | Counts push-ups (on-device, nothing is saved) | Pop-up on first launch |
| **Battery: unrestricted** | Stops Samsung from killing Lockdown | Pop-up → Allow. Also Settings → Battery → Background usage limits → Never sleeping apps → add Lockdown |
| **Device admin** | Uninstalling needs extra steps | "Activate" screen from the app |

## Features

- **Core blocking** – an AccessibilityService covers blocked apps with a full-screen block screen (time left +
  "Do push-ups to unlock"). A foreground service keeps it running; everything is saved, so it survives reboots.
- **Strict mode** – a running timer can't be cancelled in the app. While a block is active, Accessibility
  settings, Lockdown's App info, uninstall dialogs and the device admin page are blocked too.
- **App time limits** – e.g. Instagram 30 min/day; when it's used up the app is blocked until midnight.
  Lower limits apply right away, higher limits or removing one only start tomorrow.
- **Study sessions (Pomodoro)** – block lists like "School" and "Total", study/break length and rounds,
  big countdown, notification, vibration + sound when a phase ends.
- **Push-up unlock** – 2 push-ups = 1 minute of all apps. Counted with the front camera and ML Kit Pose
  Detection (elbow below ~90° and back above ~160° = 1 rep) with a skeleton overlay, or with the proximity
  sensor. Earned time starts right away and shows as a floating timer.
- **Rewards** – study streak, "under your limits" streak, push-ups today/this week/all time, badges.
- **Stats** – today's screen time vs yesterday, 7-day bar chart, time per app.

## Building

The workflow in `.github/workflows/build.yml` runs `./gradlew assembleDebug` (JDK 21, Gradle 9.5, AGP 9.3)
and publishes `Lockdown.apk` as a release. To build locally you need the Android SDK with platform 37.
