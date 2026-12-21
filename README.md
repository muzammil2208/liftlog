# LiftLog

An offline-first Android workout tracker built with Kotlin and Jetpack Compose. Every feature is unlocked, with no account and no subscription. Your data stays on your phone.

## Features

**Logging**
- Live workout logging: sets, weight and reps, set types (warm-up, drop, failure), RPE, notes, and supersets
- A PREVIOUS column shows your last workout's values. Tap it to copy them, or tick an empty set to fill them in.
- A rest timer starts when you tick a set. It has its own setting per exercise, -15s/+15s/Skip buttons, a sound and vibration alert, and an ongoing notification.
- Live personal-record alerts, an inline stopwatch for timed exercises, and smart superset scrolling
- Warm-up set generator, plate calculator, and keep-awake during workouts
- Edit past workouts, repeat a workout, save a workout as a routine, and share a workout as text

**Routines and coaching**
- Unlimited routines and folders, with rep ranges and optional auto-progression (double progression)
- Coach: generates a full program from your goal, experience level, days per week and equipment

**Exercises**
- About 190 built-in exercises plus unlimited custom ones (7 exercise types)
- Per-exercise charts: heaviest weight, 1RM, best set volume, volume, reps, time and distance
- Per-exercise history, set records (best weight for each rep count), rep-max estimates, and notes

**Statistics**
- Weekly charts with unlimited history, plus streaks
- Last 7 days body graph
- Sets per muscle group, muscle distribution radar (this period vs the previous one), and weekly body heat map
- Main exercises, monthly report, and calendar
- Body measurements (17 fields) with charts

**Widgets** (10)
Streak · Rest Timer · Calendar & Stats · Weekly Stats · Routine (up next or a chosen one) · Routines list · Recent Workouts · Calendar · Quick Start · Progress Chart

**Integrations**
- Health Connect: writes finished workouts as exercise sessions with heart rate, reads and writes body weight and body fat
- Workouts from other apps: walks, runs and other sessions that Google Fit, a watch app and so on saved to Health Connect show up on Home to import or skip, with distance, heart rate, calories and steps. Copies of the same session from several apps are shown once
- Bluetooth heart-rate sensors (standard BLE Heart Rate profile: chest straps and watches in broadcast mode). Average and max heart rate are saved with each workout.
- CSV import from other trackers' exports (Hevy and Strong layouts), CSV export, and full JSON backup and restore

## Build

Requirements: JDK 17+ and the Android SDK (compileSdk 36).

```
./gradlew installRelease
```

Use the release build on a phone you actually train with. The debug build runs unoptimised Compose code and visibly stutters when scrolling (about 8% dropped frames on Home versus under 0.5% for release). Release is shrunk with R8, ships Compose's baseline profiles through `profileinstaller`, and is signed with the debug key, so it installs over a debug build without losing data.

For debugging (`run-as` access to the data file, layout inspector):

```
./gradlew installDebug
```
