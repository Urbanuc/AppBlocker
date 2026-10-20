# LockIn

Film yourself working so you feel watched and stay on task. Native Android app (Kotlin + Jetpack Compose).
Records a **timelapse** (1 frame every 2 s → MP4 at 30 fps, so 1 hour ≈ 1 minute of video).

Target: Samsung Galaxy / Android 14+, minSdk 26.

## Getting the app on your phone

Every push builds a debug APK and publishes it as a **GitHub Release** (workflow: `.github/workflows/build.yml`).

1. On your phone open the repo → **Releases** → newest `LockIn build N`.
2. Tap the `LockIn-N.apk` file, then **Open / Install**. Android asks once to allow installs from your browser.
3. Updates install over the old version and keep your sessions (the APK is always signed with the same debug key in `app/lockin-debug.p12`).

## Build steps

1. Project + CI (this release)
2. Session screen: camera, timer, auto-dim
3. Timelapse saving + history feed
4. Stats / profile
5. Firebase friends + leaderboard

Fonts: Newsreader (SIL Open Font License, see `app/src/main/assets/licenses`).
