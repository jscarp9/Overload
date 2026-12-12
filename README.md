# Overload

**Log every set, beat last week, watch the numbers climb.**

Overload is a simple workout log built around progressive overload. Pick a plan, log your weight and reps, and the app tells you what to lift next time. This branch is the native Android version, written in Kotlin with Jetpack Compose. The original web app lives on the [`main`](../../tree/main) branch.

## Install

1. Open the [Releases](../../releases) page and download the newest `overload-0.31.x.apk`.
2. Open it on your Android phone. If asked, allow installs from your browser or file manager.
3. Later updates install over the top and keep your data.

Every push to the `kotlin` branch builds a new release automatically. The app is at version **0.31**, matching the web app. Releases are numbered 0.31.1, 0.31.2, … When the web app moves to a new version, change `overloadVersion` in `gradle.properties` to match.

## Features

Four tabs plus your profile (Today, Crew, Profile, Stats, Plan), with templates or a build-your-own plan, supersets, 60+ exercises, themed plates, and double-progression suggestions with PR flagging. A rest timer with lock-screen alerts, a workout clock, and optional heart rate via Health Connect. Progress charts, weekly stats, and **Overload AI** (a Coach chat, an AI plan builder, and form tips, via Anthropic's Claude) once you're signed in.

A full Profile system with ranks, badges, a season pass, holiday drops, and customizable themes/effects unlocked through mystery boxes. **Crew** lets you post workouts, chat, raid bosses together, and compete on a crew leaderboard (the Arena) — all shared with the web app.

Everything else you'd expect: notes, light/dark theme, lb/kg, a 30-day Trash for anything deleted, full export, and optional cloud backup/sync via a recovery code. All data stays on your phone unless you turn sync on.

## Build it yourself

Open this folder in Android Studio (Ladybug or newer), let Gradle sync, and run it on a phone or emulator.

- Min Android version: 8.0 (SDK 26). Heart rate needs Android 9 or newer.
- Compiles against SDK 36, targets SDK 35.
- Android Gradle plugin 8.10.1, Gradle 8.11.1, Kotlin 2.0.21, JDK 17.

Tests: `gradle testDebugUnitTest` checks the engine gives the same daily challenges and quests as the web app.

From the command line: `gradle assembleDebug`. The APK lands in `app/build/outputs/apk/debug/`.

Debug builds are signed with the `debug.keystore` in the repo root. That way every build has the same signature and updates install over the old app. It's a throwaway key, not suitable for the Play Store.

## Code layout

All source is in `app/src/main/java/com/overload/app/`. `OverloadViewModel.kt` holds all state and actions; `Engine.kt` computes ranks, badges, challenges and stats (ported from the web app for identical results); `Data.kt`/`Plans.kt`/`Logic.kt` are the data models, exercise library and core workout math. `Crew*.kt`, `Chat.kt` and `Sync.kt`/`AccountUi.kt` cover the social features and cloud backup, each talking to the same server the web app uses. The rest is screens (`TodayScreen.kt`, `ProfileScreen.kt`, `CrewScreen.kt`, …) and shared UI/art pieces (`Components.kt`, `Theme.kt`, `PlateArt.kt`, …).

Data is saved as JSON in the app's private storage.

**Updating What's new:** edit `NEWS` in `News.kt` and add 1 to `NEWS_ID`. The screen then pops up once for everyone after they update.

### Differences from the web version

Not ported yet: the `?join=CODE` invite link (Android invites share the crew code instead), workout share cards (image export; the crew card is there), crew pings (lock-screen alerts for crew posts), notes history, and on-phone daily snapshots. The Customize options for app icon and share card theme only change the web app for now. Sharing your profile shares text instead of an image. Fonts are the system font. Add Archivo and Inter in `res/font` to match the web look.

## License

© 2026 Jake Scarpa. All rights reserved. See [LICENSE](LICENSE).
