# LockIn

Film yourself working so you feel watched and stay on task. Native Android app (Kotlin + Jetpack Compose).
It records a **timelapse** - one frame every 2 seconds, played back at 30 fps - so a 1-hour session becomes
about a 1-minute video.

Target: Samsung Galaxy, Android 14+ (minSdk 26).

## Install

Every push builds a debug APK and publishes it as a **GitHub Release** (`.github/workflows/build.yml`).

1. On your phone open the repo → **Releases** → newest **LockIn build N**.
2. Tap `LockIn-N.apk`, then **Install**. Android asks once to allow installs from your browser.
3. Later builds install **over** the old one and keep your sessions - every build is signed with the same key
   (`app/lockin-debug.p12`). The build number is shown at the bottom of the Session screen.

## Permissions to allow

| Permission | Why | How |
|---|---|---|
| **Camera** | films the timelapse | *Allow* on the prompt → "While using the app" |
| **Notifications** | the recording notification with Pause / Finish buttons | *Allow* on the prompt |
| **Battery: Unrestricted** | stops One UI from killing a long recording | *Allow* on the "Run in background" row, or *Settings → Apps → LockIn → Battery → Unrestricted* |

Also on Samsung: *Settings → Battery → Background usage limits* → make sure LockIn is **not** in "Sleeping apps" or
"Deep sleeping apps". The Session screen shows a checklist until all three are done.

## Using it

**Session** - optionally set a goal and pick the camera, then *Start session* (no subject needed up front). You choose the subject on the summary after you finish (long-press a subject to delete it, **+ New** to add your own); Save needs one.
A 5-second get-ready countdown lets you frame yourself (tap the gold button to skip it).

- A thin-serif timer counts up over the camera preview. Pause / resume / finish are at the bottom; the camera
  button switches front and back.
- After **10 seconds without touching**, window brightness drops to the minimum and the screen goes black with a
  small "Screen off, battery saved" pill. Tap anywhere to wake. The screen is kept on (`FLAG_KEEP_SCREEN_ON`), and a
  foreground service owns the camera, so recording carries on while dimmed or with the app in the background.
- Only focus time counts: the countdown and pauses add no frames.
- On finish you get a summary: add a short caption ("so much to do") and save, or discard.

**Feed** - *Mine*: newest first; the card nearest the middle of the screen autoplays muted and looping. Big duration,
category, date, caption. Tap = fullscreen with sound, long-press = delete, share icon = send the MP4 to Instagram,
WhatsApp, etc. *Friends*: your friends' sessions, with kudos.

**Stats** - profile (photo, name, bio, longest session, total time), category chips, sessions / total / daily
average, a focus-calendar heatmap (last 18 weeks, darker to brighter gold, tap a day), a weekly cumulative line
chart compared with last week, and a streak counter (days in a row with at least 25 minutes).

**Friends** - needs Firebase, see below. Add friends by username, weekly leaderboard (rank, avatar, hours, bar split
by category), friends' sessions in the feed, kudos.

Everything is stored locally with Room; videos and thumbnails live in the app's private storage
(`files/sessions/`). Uninstalling the app deletes them.

## Firebase setup (for Friends) - free plan, no card needed

Without this the app works fully offline and the Friends tab just explains what is missing.
Tip: the Firebase console is much easier on a phone with Chrome → ⋮ → **Desktop site**.

**A. Create the project**

1. Go to <https://console.firebase.google.com> → **Add project** → name it `LockIn` → turn Google Analytics **off** → Create.
2. **Build → Authentication → Get started → Sign-in method → Google → Enable**, choose your email as support
   email → **Save**. (Do this *before* downloading the config file in step 3.)
3. Click the ⚙ next to *Project Overview* → **Project settings → General → Your apps → Android** icon and enter:
   - **Package name:** `com.lockin.app`
   - **Nickname:** LockIn
   - **Debug signing certificate SHA-1:** `3C:C6:93:A2:3B:58:72:23:3F:7A:BC:2C:88:F6:AB:64:38:3B:BC:08`
     (the fixed key in this repo, so it stays the same for every build)

   → **Register app** → **Download google-services.json** → then *Next → Next → Continue to console*
   (the SDK steps are already done in the code).
   If you downloaded the file before enabling Google sign-in or adding the SHA-1, add the fingerprint under
   *Project settings → your app → Add fingerprint*, then download the file again.
4. **Build → Firestore Database → Create database** → pick a location near you (e.g. `eur3`) →
   **Start in production mode** → Enable.
5. Open the **Rules** tab, delete what is there, paste the whole of [`firestore.rules`](firestore.rules) from this
   repo (open it on GitHub → *Raw* → select all → copy) and press **Publish**.

**B. Give the build your config file (as a GitHub secret)**

6. Open the downloaded `google-services.json` in any text viewer, **select all, copy**.
7. On GitHub: repo → **Settings → Secrets and variables → Actions → New repository secret**
   - Name: `GOOGLE_SERVICES_JSON`
   - Secret: paste the file's whole content → **Add secret**

   The file is never committed (`google-services.json` is git-ignored); the workflow writes it into `app/` at build time.
8. **Actions → Build LockIn APK → Run workflow** (pick this branch), or just push any commit. Install the new release.
9. Open **Friends → Continue with Google**, pick a username (3-20 letters, numbers, underscore; permanent).
   Your friends install the same APK, sign in the same way, and you add each other with the **+** button.

**What leaves your phone** - your profile (name, bio, tiny avatar), and for each finished session: category, start
time, duration, goal, caption and a small 270×480 thumbnail stored *inside* the Firestore document, plus your weekly
totals per category. The **full video never leaves the phone** (Firebase Storage needs a paid plan). Instead each session also uploads a tiny ~5-second **preview clip** (160x288, ~100-300 KB, stored in Firestore) that friends see playing in the Friends feed.

**If you set Firebase up before preview clips existed:** open Firebase console → Firestore Database → **Rules**, paste the current [`firestore.rules`](firestore.rules) again and **Publish**. Without it friends only see the thumbnail.
Only accepted friends can read your sessions (see the rules). Roughly: a session ≈ 1 write + ~15 KB, a refresh with
10 friends ≈ 50-100 reads - far inside the free daily quota (50K reads, 20K writes).

**Troubleshooting**

| Symptom | Fix |
|---|---|
| Build fails: `No matching client found for package name` | the package in Firebase must be exactly `com.lockin.app` |
| "Google sign-in failed … NoCredential" | no Google account on the phone, or the SHA-1 / config file is wrong - redo steps 2-3 and update the secret, then rebuild |
| Google says "access blocked" | Google Cloud console → APIs & Services → OAuth consent screen → add your Google accounts as test users |
| "Permission denied" in the app | the Firestore rules (step 5) weren't published |
| A friend doesn't show up | the request must be accepted on their side (Friends tab → Friend requests), then pull refresh |

## Technical notes

- **Timelapse:** CameraX preview + analysis are bound to the foreground service's lifecycle (service type `camera`).
  One analysis frame every 2 s of focus time is rotated upright, centre-cropped to 720×1280, converted to YUV and fed
  to a `MediaCodec` H.264 encoder (4 Mbps VBR) with exact timestamps of frame N = N/30 s, then muxed to MP4.
- **Dimming:** window `screenBrightness` to the minimum plus a black Compose overlay; the camera preview surface is
  detached while dimmed to save power.
- **Build:** Gradle 8.10, AGP 8.7, Kotlin 2.0, Compose BOM 2024.12. Firebase is applied only when
  `app/google-services.json` exists, so CI is green with or without the secret.
- Font: Newsreader (SIL Open Font License, `app/src/main/assets/licenses`), cut to static weights.
