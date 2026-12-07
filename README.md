# Apex Form

A workout tracker for Android where anyone can build their own training plan: choose exercises,
sets, reps per set, rest time and training days, then count reps, run rest timers and watch progress.
Kotlin, Jetpack Compose (Material 3, dark only), Room, min SDK 26. Works fully offline and without
an account; the Friends tab is optional and off by default.

Version 2.0 added plans. Version 1 had one fixed plan; it is now a normal saved plan called
**Luka's Plan**. Version 2.1 adds the built-in **Ski Legs** plan, timed-per-side exercises,
left/right counting, exercise tips with a "How to" video search, and per-plan safety cards.

## Updating from version 1 or 2

Install the new APK **over** the installed app (do not uninstall first). The database is migrated
in place: every workout, logged set and note is kept. From version 1, the plan you had, including
your edits to it, becomes "Luka's Plan", set as the active plan. From version 2, all your plans stay
exactly as they are and the active plan stays active. Either way "Ski Legs" is added as an extra,
inactive plan, and onboarding is skipped.

- To be safe, make a backup in version 1 first: Settings → Backup → Export. Version 2 can restore it.
- An update only installs if the APK is signed with the same key as the installed one. A debug APK
  built on another computer has a different key; Android then refuses it, and uninstalling to get
  around that deletes the app's data. In that case export a backup first and import it afterwards.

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
./gradlew testDebugUnitTest   # 81 JVM tests incl. Robolectric UI tests, no device needed
./gradlew lintDebug           # Android lint
```

The tests also render the main screens to `app/build/screenshots/*.png`.

## What is in the app

| Tab | What it does |
| --- | --- |
| **Today** | Follows the active plan and the weekday: today's workout, or a rest card. Start / resume, pick another workout of the plan, swap variants where a day has them. |
| **Workout** | Warm-up checklist (if the plan has one) → for every set: exercise, cue, weight, "Set 2 of 4", target, big rep counter with +/−, big Done. Done logs the set and starts that exercise's rest timer. Swipe right or tap a set chip to fix a logged set. Timed holds run their own countdown, supersets alternate. Summary at the end. Screen stays on. |
| **Plan** | All your plans, one marked ACTIVE. New plan, duplicate, rename, delete, set active. Tap a plan to edit it. |
| **Progress** | Streak and week counters, 6-week calendar, volume per week, per-exercise charts (total and best set), personal bests, history (tap a workout to see every set). Charts and bests follow the exercise name, across plans. |
| **Friends** | Off until you turn it on. Username only, friend code / username requests that must be accepted, weekly leaderboard, feed, plans a friend sent you. Needs Firebase, see below. |
| **Settings** (gear on Today) | Sound, vibration, default rest, kg / lb, reminder time (training days only), Friends switch, JSON backup export / import. |

### Plans

A plan has a name, an optional note, workout days, and a weekly schedule.

- **Plan screen**: workout days, and a Week card where every weekday is set to a workout day or to
  rest (a rest day can have a label like "Rest / easy run"). Menu: rename, warm-up checklist, share
  or export, reset to original.
- **Day screen**: weekday chips, the exercises in order (drag the handle to reorder), add exercise,
  rename or delete the day.
- **Add exercise**: searchable library of 78 bodyweight and dumbbell exercises with a default type
  and cue, filter by Push / Pull / Legs / Core / Full body, or create a custom exercise and keep it
  in your library.
- **Exercise editor**: name, tip, type (reps, reps per side, timed hold, timed per side), number of sets with a
  target for each set, rest, weight (one for all sets or one per set), superset with the next
  exercise, optional, note. "Test your max" turns a tested max into starting targets (45–60 % for
  reps, 60–75 % for holds).
- Deleting a set, an exercise, a day or a plan always asks first. Deleting or switching plans
  never deletes workout history; each workout remembers the plan it was done in.
- **Reset to original** (plans made from a template, including Luka's Plan) restores the template
  exactly.

### Built-in plan: Ski Legs

A legs-only plan for ski-season prep, on every install (added by the update, or created with the
database on a new install) and also in the template list. It is not made active by itself: open it
under Plan and tap **Set active**.

- Day A – Strength (Wednesday) and Day B – Explosiveness + Stability (Saturday); change the days in
  the plan's Week card. Plan note: do A and B on separate days with at least one rest day between.
- Warm-up checklist: jumping in place, leg swings, bodyweight squats, lunges.
- Safety card at the start of every Ski Legs workout, with "Don't show again for this plan". Edit
  it (which also shows it again) under Plan → Ski Legs → menu → Safety card.
- Everything is editable like any other plan; **Reset to original** restores it exactly.

### Exercise types

| Type | In the workout |
| --- | --- |
| Reps | Rep counter with + / −, Done. |
| Reps per side | Count the left side (Left done), then the right (Right done); one set is logged with both. |
| Timed hold | 5 s get-ready countdown, then the hold countdown. |
| Timed per side | Get ready, left countdown, 5 s to switch, right countdown; one set with both times. |

A per-side set saves both sides (history shows "L 8 · R 7"); the set's result for targets, charts
and suggestions is the weaker side. Every exercise has a **Tip** (shown on the workout screen and
during holds, edited in the exercise editor) and a **How to** button that opens a YouTube search for
"<exercise name> form".

### New installs

A fresh install starts with a short safety note (general fitness guidance, not medical advice,
stop if something hurts) and then "Build your own plan" or "Start from a template". No plan is
active until the user picks one; only the built-in Ski Legs is already in the plan list (picking
it as the template activates that one rather than making a copy). Luka's Plan is never preloaded.
Templates: Beginner Full Body (3 days), Push / Pull / Legs (3 or 6 days), Upper / Lower (4 days),
Calisthenics Basics, Ski Legs, Luka's Push/Pull, Empty plan. Every template is editable afterwards.

### Sharing a plan

Plan screen → menu → **Share or export**: a share code (`APEX1:…`, short enough for a chat message),
the system share sheet, or a JSON file. **New plan → Import a plan**: paste a code or pick a file,
check the preview, rename it, import it as a copy.

Imported text is treated as untrusted: only known fields are read, every value is type- and
range-checked, sizes are capped (14 days, 20 exercises per day, 20 sets per exercise, input and
decompressed size), control characters are removed. Personal notes are never part of an export.

With Friends switched on, the same screen can send the plan to one friend you pick. They get an
offer they can preview and accept as a copy, or decline. Nothing is public or automatic.

### Smart bits (any plan)

- Exercises marked `*` are estimates (anything from the library or a template starts that way).
  After a session the summary offers to recalibrate them from set 1 (100 % / 80 % / 70 % / 65 %).
- Every target hit two sessions in a row → suggestion to add +1 or +2 reps (+5 or +10 s for holds).
  The history follows the exercise name, so it carries over between plans.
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
   and press **Publish**. (If you set Firebase up for version 1, publish the rules again: version 2
   adds a rule for plans sent between friends.)
7. Rebuild (`./gradlew assembleDebug`) and reinstall. In the app: Settings → Friends on, pick a
   username, share your friend code.

What is shared with accepted friends: username, sessions this week, total reps this week, streak,
and "finished Push day" entries. A plan is only shared when you send it to a friend yourself. Exact reps of your last workout are shared only with friends you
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
  data/                 Room entities, DAOs, Migrations (1 → 2 → 3, BuiltInPlans), WorkoutRepository,
                        SettingsStore, PlanSpec, DefaultPlan (Luka's plan), SkiLegsPlan, PlanTemplates, ExerciseLibrary,
                        PlanCodec (share code / JSON with validation), Backup
  domain/               SuggestionEngine (recalibrate / progress / lower / test your max),
                        WorkoutSteps (set order, supersets), Stats (streak, weeks, bests)
  timer/                RestTimer (alarm-backed countdown), TimerReceiver, Alerts, Notifications
  reminder/             daily reminder alarm, boot receiver
  friends/              FriendsRepository (Firebase Auth + Firestore)
  ui/                   AppNav + one package per area, one ViewModel per screen (MVVM):
                        today, workout, plan (plans, plan, day, library, exercise, import, share),
                        progress, friends, settings, onboarding
app/schemas/            exported Room schema of every database version (used by MigrationTest)
app/src/test/           JVM tests
firestore.rules         security rules for the Friends feature
```

### Database versions

| Version | App | Change |
| --- | --- | --- |
| 1 | 1.0 | days, exercises, sessions, set_logs |
| 2 | 2.0 | plans; days belong to a plan; sessions remember their plan; per-set weights and superset flag on exercises; weight on logged sets; custom_exercises |
| 3 | 2.1 | safety card on plans; left/right results on logged sets; the built-in Ski Legs plan is inserted (inactive) |

Upgrades always run an explicit migration (`data/Migrations.kt`); there is no destructive fallback.
`MigrationTest` builds real version 1 and version 2 databases from `app/schemas/…/1.json` and
`2.json`, upgrades them to the current version and checks every row.
