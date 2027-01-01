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

The reminder is in-app. It does not send a lock-screen notification. A plain exercise selection is an in-memory draft. Saving notes, starting rest, pairing exercises or creating a plan also makes a session resumable before the first set. An older installation may have several unfinished sessions. The newest appears first. Older sessions have no saved last-action time, so review asks for a duration instead of guessing.

## Verify issue #4 on the Galaxy S25 Ultra

Tap **Speak a set** during a workout. Allow microphone access when prompted. Wait for **Listening…** before speaking. Name one library exercise, a weight and a rep count. This build requires Android 13 or later for the installed-language check, an on-device recognition service and an installed English model. Touch logging stays available without them.

1. With airplane mode on and Wi-Fi off, start an empty workout. Say “Bench press, eighty kilos for ten.” Check for exactly one 80 kg × 10 working set. Finish and reopen it. Repeat in gym noise and compare results.
2. Start another session. Try “Squat, eighty-two point five kilograms for eight reps.” Speak a much larger weight next. Review, edit, discard or confirm the result. In Voice settings, enable Always review and verify that a clear set also waits for confirmation.
3. Try Cancel listening, switching apps, locking the screen, denying or revoking microphone access and waiting past the selected limit. Verify capture stops, late results do not save and touch logging still works.
4. If testing on a device with no offline English model, check for the fallback message. The app never falls back to cloud speech. No audio files or raw transcripts are saved by the app.

Voice settings persist locally. The default 15-second limit includes the support check. The recognizer can finish earlier. Review is provisional for competing interpretations, confidence below 0.7 when provided, weights outside 1–250 kg, more than 30 reps or a load outside 50–150% of the most recently logged working weight for that exercise. Tune these thresholds after phone trials.

Run `./gradlew testDebugUnitTest --tests "*VoiceFlowTest"` for simulated Android speech callbacks. This exercises the visible workflow, saving and fallback behavior. Actual recognition quality and the system microphone indicator need device testing.


## Exercise library (#5)

Choose **Add exercise** and search by movement or alias, combine equipment and muscle filters, or tap a star to add a favorite. Try “flat press” and “incline machine chest press” in separate workouts. Confirm each has its own previous results after reopening offline. Clear an empty search and check the active workout.

Try “bench 80 for 10”, then “80 by eight” for the selected exercise. Keep a separator such as “for”, “by” or “times” between numbers. Check recognition in gym noise on the phone.

## Set corrections (#6)

Tap a result to correct its weight, reps or type, or remove just that set. Undo and redo cover the current open workout. Reopening retains committed results and starts a fresh undo history. Removing the last result returns to an unsaved draft unless notes, a rest deadline, a superset or a plan remain. A workout with notes can be resumed before logging the first set.

## Voice shortcuts, sessions and notes (#13–#16)

- Say “bench again, same weight, eight” or “another eight” to reuse a weight in this workout. Use “actually six” to change the relevant row. “Bench same weight as last time for seven” asks you to check the dated working weight. “Friday warm-up” requests the selected exercise’s warm-up from the most recent Friday, including today.
- Try “bench three sets of eight at eighty kilos” or “bench 70 for ten then 75 for eight then 80 for six”. A batch supports 2–30 sets of one exercise. Edit or remove rows before confirming. Undo and redo apply to the whole save.
- Under **Voice settings**, select 10, 15 or 30 seconds and tap **Start voice session**. The limit covers the entire session, including review time. Discard, Stop, permission loss and leaving the workout stop capture. Test airplane mode and gym noise on the phone.
- **Notes** opens the workout, exercise and individual set notes. Use **Pin settings** for information that should follow the exercise across workouts. **Dictate note** adds text for review without logging a set. Tap **Save note** to persist, or save an empty field to clear it. Verify the app upgrade and recovery after process termination on the phone.

Try “warm up bench 40 by 8” then “actually six”, “undo that” and “redo”. Corrections by speech target the last result on the selected card. If the selection conflicts with the latest set, or review is enabled, confirm the proposed change. Force-stop after a correction and verify the saved value on the phone.

## Weights (#7)

Use **Load settings** to choose an equipment default or a specific exercise override. Paired dumbbell weights are per hand. Machines and cables use the displayed stack. For plate machines, choose total or per side. The selected convention is saved with each result. Changing settings does not convert or relabel history.

Try “bench 135 pounds for eight” with kg selected. Check the original pounds in the summary and the kg default on the next entry. Upgrade a previous install without clearing storage and check older workouts. Room schema 3 treats legacy barbell results as total loads.

## Exercise cards (#8)

**Plan previous sequence** stages the previous workout’s rows for the selected exercise, including warm-ups and drops. Each tap on Log set commits one target. Stop replay to return to regular entry.

Tap an exercise name to collapse or expand it. The collapsed card keeps a shortcut to its last result. The expanded card groups the illustration, editable target and completed results. A dated working set is suggested only for the same variation, unit and convention. Tap **Log set** once to accept. Use either dial’s plus and minus buttons, swipe across its value or enter numbers directly. Tap **All sets** to expand the completed rows. Switch cards and back to verify each draft. Try large text and one-handed adjustments on the target phone.

## Appearance (#9)

Home → Appearance offers Ice, Violet and Mint. Reduce motion keeps the light still. High contrast also replaces translucent surfaces. Check both settings after restarting. On the S25 Ultra, compare normal and enlarged text, confirm repeated taps during motion, scroll long sessions and measure frame overruns against the active display rate, including 120 Hz where available. Host tests cannot establish the phone’s frame rate.

## Equipment (#10)

For barbell exercises, use **Load settings** to configure bar weight per unit. The defaults are 20 kg and 45 lb. Try 85 kg and check for 20 + 10 + 2.5 on each side. At 83 kg, choose a suggested alternative or log the exact value. Targets below the bar offer only the bar. The standard plate lists assume matching pairs, with total steps of 2.5 kg or 5 lb. Use the numeric breakdown for setup. The drawing is illustrative.

Try fast plus/minus taps on a barbell, dumbbell and machine. Check that the graphic responds, reduced motion stays still and the log action works throughout.

## Custom exercises (#11)

While logging, open **Add exercise**, search for a movement and choose **Create exercise**. Choose the equipment and confirm **Create and add**. If the library suggests a match, either use that exercise or continue creating a distinct variation. Custom entries use the current weight and reps flow and equipment defaults. Name and equipment are fixed after creation. Tap **Edit** beside a custom exercise later to fill in its primary muscle, comma-separated aliases and instructions.

**Merge into another exercise** is available from the custom editor. Choose an existing exercise, then review the destination. **Keep separate** cancels. **Confirm merge** permanently moves the source history and aliases to the destination. The destination keeps its own settings and instructions. Each recorded result retains its unit, load convention and set type. Set undo does not reverse a library merge.

For a phone check, update an existing installation, reopen a prior workout and compare its results. In airplane mode create two similar machine variations with different loads. Cancel a merge, check both histories, then confirm only if they are duplicates. Reopen, search by each name and try an alias aloud. Verify the retained results once each. Automated tests cover the version 3 to 4 Room migration, synthetic speech callbacks, cancellation, confirmation and set undo during an active workout.

## Unfamiliar spoken names (#12)

In a workout, say “North incline press, sixty two point five pounds for seven”. If the name is new, check the captured numbers and choose a match or search the library. Review the exercise, unit and reps before saving. Saving remembers the spoken name for that exercise and records one set. Choose **Create variation** and select equipment to give it separate history instead. **Discard** drops the pending changes. With no spoken unit, check the default on the review screen.

On the S25 Ultra in airplane mode, repeat the alias in another set and after reopening. Check that a similar machine still has separate results. Try a new name, discard it during review and confirm the set count stays unchanged. Test large text, keyboard access and noisy speech separately from the automated transcript tests.

### Equipment motion

Try 15 kg, 62.5 kg and 15 kg on Incline machine chest press and Face pull. The horizontal selector withdraws, changes rows and seats again. The stack stays supported during selection. Rows represent relative load because different machines have different plates and capacities. Use the displayed weight for logging. Check fast adjustments and reduced motion on the phone.

The illustration uses the selector and pulley arrangement in the [Precor FTS Glide guide](https://static.precor.com/precor-at-home/legacy/CW33615-104_FTS_Glide_Assembly_Maintenance_Guide_with_Addendum_4-2016_WEB.pdf#page=20), the adjustable pad and arm on the [Life Fitness Axiom Multi-Press](https://www.lifefitness.com/en-us/catalog/strength-training/selectorized/axiom-series-multi-press) and a separate sliding carriage for [plate-loaded equipment](https://www.lifefitness.com/en-eu/catalog/strength-training/plate-loaded/plate-loaded-linear-leg-press).
### Routines and live rest

Choose **Build routine** on Home to save movements, loads, reps and set types. Start the routine to work on a separate copy. Use **Edit workout** to move, replace or skip a movement. **Use previous** offers a compatible working weight and keeps the planned reps. Review any unfinished sets before finishing. **Complete all and finish** records the remaining targets as results. **Skip and finish** leaves those targets out of replay.

Single live sets start rest. A multi-set voice entry counts as catch-up logging and leaves the current deadline alone. During unfinished-set review, tap the microphone and say “skip and finish”, “complete all and finish” or “continue workout”.

Use the rest control to choose a duration or adjust a countdown. Pair two exercises to share rest after both sides of each round. Try saying “pair hammer curl and triceps pushdown for three rounds rest sixty seconds”. Say “review unfinished sets” before finishing.

For a phone check, run `gradlew.bat assemblePhone`. The phone variant uses release settings and the local debug key for testing. Compare scrolling through a long workout and adjusting the load while the timer runs. Enable rest alerts, lock the phone, then check the remaining time on return. Repeat after changing or skipping rest and check for stale alerts. Android may delay delivery without exact alarm access.
