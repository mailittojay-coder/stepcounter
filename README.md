# StepCounter (Android)

A step counter built with Kotlin, Jetpack Compose and Material 3.

## Features

- Background counting using the phone's hardware step sensor, kept alive by a foreground service
- Restarts automatically after the phone reboots
- Today screen: progress ring, steps remaining, distance, calories, active minutes, hourly bar chart
- History screen: 7-day and 30-day bar charts with a goal line, daily log, streaks, best day, averages, lifetime total
- Persistent notification with live progress, plus an alert when you reach your goal
- Settings: daily goal, height, weight, metric or imperial distance, tracking on/off, goal alerts
- Material You dynamic colors on Android 12+, with light and dark themes
- All data is stored on the device (Room + DataStore); no network access

## Open and run

1. Install Android Studio (Koala or newer) with JDK 17.
2. File > Open > select this `StepCounter` folder and let Gradle sync.
3. Run on a real device. Most emulators do not have a step sensor, so counts will stay at zero there.
4. Allow the Physical activity permission (and notifications on Android 13+) when asked.

## How counting works

The hardware step counter reports total steps since the last boot. The app stores the last value it
saw and adds the difference to today's total and to the current hour. If a new value is lower than
the last one, the phone rebooted and the whole new value is counted.

Notes:

- The first reading after install only sets the starting point, so steps taken before that are not counted.
- If the service is stopped for a while, steps taken in that gap are added when it resumes, to the time of the next reading.
- Distance uses stride = 41.5% of height. Calories use about 0.57 kcal per kg per km. Active minutes assume about 100 steps per minute. These are estimates.
- Some phone makers (Xiaomi, Oppo, Vivo, Samsung and others) kill background apps aggressively. If counting stops, exclude the app from battery optimization.

## Layout

```
app/src/main/java/com/example/stepcounter/
  MainActivity.kt          permission flow and entry point
  data/                    Room database, DataStore settings, repository
  service/                 StepService (foreground), BootReceiver
  ui/                      ViewModel, theme, charts, screens
```

## Build the APK on GitHub (no Android Studio needed)

1. Create a new GitHub repository and upload the contents of this folder (including the hidden `.github` folder), or push it with git.
2. Open the repo's **Actions** tab. The "Build APK" workflow runs on every push to `main`/`master`. You can also start it with **Run workflow**.
3. When it finishes (about 5 minutes), open the run and download **StepCounter-debug-apk** from Artifacts. Unzip it to get `app-debug.apk`.
4. Copy the APK to your phone and install it (allow "Install unknown apps" if asked).

The APK is a debug build signed with the default debug key, which is fine for personal use.
