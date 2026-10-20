# LockIn

Film yourself working so you feel watched and stay on task. Native Android app (Kotlin + Jetpack Compose).
Records a **timelapse** (1 frame every 2 s → MP4 at 30 fps, so 1 hour ≈ 1 minute of video).

Target: Samsung Galaxy / Android 14+, minSdk 26.

## Getting the app on your phone

Every push builds a debug APK and publishes it as a **GitHub Release** (workflow: `.github/workflows/build.yml`).

1. On your phone open the repo → **Releases** → newest `LockIn build N`.
2. Tap the `LockIn-N.apk` file, then **Open / Install**. Android asks once to allow installs from your browser.
3. Updates install over the old version and keep your sessions (the APK is always signed with the same debug key in `app/lockin-debug.p12`).

## Permissions to allow (Samsung Galaxy, Android 14+)

| Permission | Why | How |
|---|---|---|
| **Camera** | films the timelapse | tap *Allow* → "While using the app" |
| **Notifications** | the recording notification with Pause / Finish buttons | tap *Allow* on the prompt |
| **Battery: Unrestricted** | stops One UI from killing a long recording | tap *Allow* on the "Run in background" row, or *Settings → Apps → LockIn → Battery → Unrestricted* |

Also worth doing on Samsung: *Settings → Battery → Background usage limits* → make sure LockIn is **not** in "Sleeping apps" / "Deep sleeping apps".

## How a session works

- Pick a category (long-press to delete one, **+ New** to add your own) and optionally a goal, then **Start session**.
- 5-second get-ready countdown (tap the gold button to skip), then recording starts.
- One frame is kept every **2 seconds of focus time**; pausing doesn't add frames.
- After **10 seconds without touching**, the window brightness goes to minimum and the screen turns black with a small "Screen off, battery saved" pill. Tap anywhere to wake. Recording continues in a foreground service.

## Build steps

1. Project + CI (this release)
2. Session screen: camera, timer, auto-dim
3. Timelapse saving + history feed
4. Stats / profile
5. Firebase friends + leaderboard

Fonts: Newsreader (SIL Open Font License, see `app/src/main/assets/licenses`).
