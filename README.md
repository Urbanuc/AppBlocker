# Apex Form

A personal workout tracker for Android: count reps, run rest timers, edit the plan, watch progress.
Kotlin, Jetpack Compose (Material 3, dark only), Room, min SDK 26. Works fully offline and without
an account; the Friends tab is optional and off by default.

## Build and install

You need **JDK 17 or newer** and the **Android SDK** (platform 36, build-tools 36.0.0). Android
Studio installs both; without it, install the command-line tools and run
`sdkmanager "platforms;android-36" "build-tools;36.0.0" "platform-tools"`.

Tell Gradle where the SDK is, either with the `ANDROID_HOME` environment variable or a
`local.properties` file in the project root:

```
sdk.dir=/path/to/Android/sdk
```

Then:

```
./gradlew assembleDebug
```

The APK ends up at:

```
app/build/outputs/apk/debug/app-debug.apk
```

Install it with a cable (`adb install -r app/build/outputs/apk/debug/app-debug.apk`, USB debugging
on) or copy the file to the phone and open it (allow "install unknown apps" for your file manager).

Other useful tasks:

```
./gradlew testDebugUnitTest   # logic tests + Robolectric UI smoke tests, no device needed
./gradlew lintDebug           # Android lint
```

## What is in the app

| Tab | What it does |
| --- | --- |
| **Today** | Opens on today's workout by weekday (Mon/Thu Push, Tue/Fri Pull, rest card otherwise). Sunny-day swap on Pull day, start / resume, train on a rest day if you want. |
| **Workout** | Warm-up checklist → for every set: exercise, cue, "Set 2 of 4", target, big rep counter with +/−, big Done. Done logs the set and starts that exercise's rest timer. Swipe right or tap a set chip to fix a logged set. Tap the target to change it. Optional exercises have a Skip button. Timed holds run their own countdown. Summary at the end. Screen stays on. |
| **Plan** | Edit everything: name, cue, sets, target per set, rest, weight, order (arrows), add / remove, which weekdays a workout is on, reset to the default plan. |
| **Progress** | Streak and week counters, 6-week calendar, volume per week, per-exercise charts (total and best set), personal bests, history (tap a workout to see every set). |
| **Friends** | Off until you turn it on. Username only, friend code / username requests that must be accepted, weekly leaderboard, feed. Needs Firebase, see below. |
| **Settings** (gear on Today) | Sound, vibration, default rest, kg / lb, reminder time (training days only), Friends switch, JSON export / import. |

Smart bits:

- Exercises marked `*` are estimates. After a session the summary offers to recalibrate them from
  set 1 (100 % / 80 % / 70 % / 65 %).
- Every target hit two sessions in a row → suggestion to add +1 or +2 reps (one tap).
- First set 3 or more reps short → suggestion to lower all numbers by about 15 %.
- Notes per session and per exercise (pencil icon during a workout).

### The rest timer and the screen being off

The timer is an end timestamp, not a loop. When it starts the app schedules an exact alarm for that
moment and shows a notification with a live countdown and −15 s / +15 s / Skip buttons. The alarm
fires with the screen off or the app in the background and plays the beep and vibration. For the
countdown notification, allow notifications when the app asks at the first workout.

A home-screen widget is not included; the countdown notification covers that requirement.

## Friends: the Firebase steps you have to do yourself

The app builds and runs without any of this. The Friends tab then says "Firebase is not set up".

1. Go to <https://console.firebase.google.com>, **Add project** (Analytics is not needed).
2. In the project: **Add app → Android**. Package name must be exactly `com.apexform.app`.
   Skip the SHA-1 field.
3. Download **google-services.json** and put it in the `app/` folder (next to
   `app/build.gradle.kts`). It is git-ignored on purpose. Skip the "add the SDK" steps on that
   page, the build already handles it.
4. **Build → Authentication → Get started → Sign-in method → Anonymous → Enable.**
5. **Build → Firestore Database → Create database** (production mode, any region close to you).
6. **Firestore → Rules**: replace everything with the contents of [`firestore.rules`](firestore.rules)
   and press **Publish**.
7. Rebuild (`./gradlew assembleDebug`) and reinstall. In the app: Settings → Friends on, pick a
   username, share your friend code.

What is shared with accepted friends: username, sessions this week, total reps this week, streak,
and "finished Push day" entries. Exact reps of your last workout are shared only with friends you
switch that on for. Notes, weights and the plan never leave the phone. "Leave Friends and delete my
online data" removes every document of yours and the anonymous account.

The account is anonymous and tied to the install: uninstalling the app loses it (your local
workouts can be moved with the JSON backup, the friend list cannot).

The Friends code compiles and its screens are tested without Firebase, but it has not been run
against a real Firebase project yet. Treat the first try with a friend as a test.

## Project layout

```
app/src/main/java/com/apexform/app/
  ApexFormApp.kt        Application + AppContainer (manual dependency injection)
  MainActivity.kt       single activity
  data/                 Room entities, DAOs, DefaultPlan, WorkoutRepository, SettingsStore, Backup
  domain/               SuggestionEngine (recalibrate / progress / lower), Stats (streak, weeks, bests)
  timer/                RestTimer (alarm-backed countdown), TimerReceiver, Alerts, Notifications
  reminder/             daily reminder alarm, boot receiver
  friends/              FriendsRepository (Firebase Auth + Firestore)
  ui/                   AppNav + one package per screen, each with its ViewModel (MVVM)
app/src/test/           JVM tests
firestore.rules         security rules for the Friends feature
```
