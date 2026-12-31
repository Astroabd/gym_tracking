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
