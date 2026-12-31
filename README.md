# Gym Tracker

A personal Android workout log for the Galaxy S25 Ultra. [MVP specification](https://github.com/Astroabd/gym_tracking/issues/1) · [First workout](https://github.com/Astroabd/gym_tracking/issues/2)

## Build and test

Use JDK 21, Android SDK Platform 35, Build Tools 35.0.0 and platform-tools. Set `ANDROID_HOME` or configure the SDK in Android Studio. The first build needs internet access to download the pinned Gradle distribution, dependencies and Robolectric's Android image.

From PowerShell in the repository root run

```powershell
.\gradlew.bat testDebugUnitTest --tests "*WorkoutFlowTest"
.\gradlew.bat test lintDebug assembleDebug
```

On macOS or Linux use `./gradlew`. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Verify issue #2 on the Galaxy S25 Ultra

The automated tests use Compose controls and visible results on Robolectric. These catch workout flow and persistence regressions. Real airplane mode, keyboard behavior and one-handed reach need a device check.

1. With the debug build installed, turn on airplane mode and turn off Wi-Fi. Open Gym Tracker. Start a workout without signing in and add Bench press.
2. Enter 80 kg and 10 reps. Log the set. Check the completed working set appears immediately. Add Squat and log 60 kg for 8 reps. Verify the bench result remains.
3. Finish the workout. Compare exercise order, units and results with the summary. Close the app, relaunch it and open the saved workout from Home.
4. Choose Delete workout, cancel and reopen the saved workout. Confirm it still has both sets. Delete only this test workout using the confirmation dialog, relaunch and verify it is gone.

## Verify issue #3 on the Galaxy S25 Ultra

Home offers **Resume workout** once the first working set has been saved. A reminder appears in the app after 60 minutes of inactivity by default. Choose 15, 30, 60 or 120 minutes for the current workout. Snoozing defers the prompt for 15 minutes. Neither opening the app nor snoozing changes the last training time.

1. Log bench press at 80 kg × 10 and 85 kg × 6. Choose Squat. After both sets are visible, force-stop Gym Tracker in Android Settings. Reopen it and tap Resume workout. Both sets should appear once, with Squat ready for entry.
2. Log a squat set, select a 15-minute reminder and lock the phone. Return after the interval. Check that the reminder offers review and the workout remains active. Snooze, reopen and check again 15 minutes later.
3. Leave an unfinished workout overnight. Compare the suggested end with the last set or exercise selection. Check the duration preview. Adjust it, back out without confirming and check that Resume workout is still available.
4. Confirm the end time, reopen the summary and compare duration and results. Home should offer Start workout again if there are no other unfinished sessions.
5. On another overdue workout, choose Continue training, log another set and finish. Check that the summary excludes the inactive gap. For example, 25 minutes before the break and 10 minutes after resuming should give 35 minutes. The next recorded training action saves the change.

The reminder is in-app. It does not send a lock-screen notification. Before the first set, an empty draft exists only in memory. An older installation may have several unfinished sessions. The newest appears first. Older sessions have no saved last-action time, so review asks for a duration instead of guessing.
