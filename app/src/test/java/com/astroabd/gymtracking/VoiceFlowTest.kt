package com.astroabd.gymtracking

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionSupport
import android.speech.SpeechRecognizer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSpeechRecognizer

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class VoiceFlowTest {
    @Test
    fun mergingMachinesRetainsBothPinnedSettings() {
        tap("Start workout")
        say("flat press 40 by 8")
        visible("Working · 40 kg × 8 · stack")
        say("north press 50 by 6")
        tap("Create variation")
        tap("Machine")
        tap("Save set")
        visible("Working · 50 kg × 6 · stack")
        tap("Notes")
        fun pin(name: String, note: String) {
            tap("Pin settings · $name")
            ui.onNodeWithText("Note text").performTextReplacement(note)
            tap("Save note")
        }
        pin("Flat machine chest press", "Seat 4")
        pin("North press", "Grip 2")
        tap("Done")
        tap("Add exercise")
        ui.onNodeWithText("Search exercises").performTextReplacement("north press")
        ui.onNodeWithContentDescription("Edit North press").performClick()
        tap("Merge into another exercise")
        ui.onNodeWithText("Find the exercise to keep").performTextReplacement("flat press")
        tap("Flat machine chest press")
        tap("Confirm merge")
        visible("Search exercises")
        tap("Cancel")
        visible("Seat 4\nGrip 2")
    }

    @Test
    fun notesOnlyWorkoutCanUndoAnExerciseBeforeLogging() {
        tap("Start workout")
        tap("Notes")
        tap("Workout note")
        ui.onNodeWithText("Note text").performTextReplacement("Fresh start")
        tap("Save note")
        tap("Done")
        tap("Add exercise")
        tap("Bench press")
        tap("Undo")
        ui.waitUntil(5000) { ui.onAllNodesWithText("Bench press").fetchSemanticsNodes().isEmpty() }
        tap("Notes")
        visible("Fresh start")
    }

    @Test
    fun dictatingNumbersInNotesNeverLogsSetsAndCancelKeepsOldText() {
        shadowOf(ui.activity.application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        tap("Start workout")
        tap("Notes")
        tap("Workout note")
        fun dictate(text: String) {
            tap("Dictate note")
            visible("Checking offline English…")
            val mic = listen(shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()))
            ui.runOnIdle { mic.triggerOnResults(recognition(text)) }
        }
        dictate("bench 80 for 10")
        visible("bench 80 for 10")
        tap("Save note")
        tap("Done")
        visible("0 sets · 0 reps")
        tap("Notes")
        tap("Workout note")
        dictate("another eight")
        tap("Cancel")
        visible("bench 80 for 10")
        tap("Done")
        visible("0 sets · 0 reps")
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Resume workout")
            tap("Notes")
            visible("bench 80 for 10")
        }
    }

    @Test
    fun pinnedSettingsFollowOnlyTheSameMachine() {
        tap("Start workout")
        say("flat press 40 by 8")
        visible("Working · 40 kg × 8 · stack")
        tap("Notes")
        tap("Flat machine chest press · Exercise note")
        ui.onNodeWithText("Note text").performTextReplacement("Felt easy")
        tap("Save note")
        tap("Pin settings · Flat machine chest press")
        ui.onNodeWithText("Note text").performTextReplacement("Seat 4")
        tap("Save note")
        tap("Done")
        tap("Finish workout")
        tap("Home")
        tap("Start workout")
        say("incline press 45 by 9")
        visible("Working · 45 kg × 9 · stack")
        ui.onNodeWithText("Seat 4").assertDoesNotExist()
        say("flat press 40 by 8")
        visible("Seat 4")
        tap("Notes")
        ui.onNodeWithText("Felt easy").assertDoesNotExist()
    }

    @Test
    fun notesSurviveReopeningAndStayWithTheRightSetAndExercise() {
        tap("Start workout")
        say("bench 80 for 8")
        visible("Working · 80 kg × 8")
        say("bench 85 for 6")
        visible("Working · 85 kg × 6")
        tap("Notes")
        fun change(label: String, note: String) {
            tap(label)
            ui.onNodeWithText("Note text").performTextReplacement(note)
            tap("Save note")
        }
        change("Workout note", "Day one")
        change("Bench press · Exercise note", "Narrow grip")
        change("Set 1 · 80 kg × 8", "Slow")
        change("Set 1 · 80 kg × 8", "Pause 2 seconds")
        tap("Done")
        say("squat 100 for 7")
        visible("Working · 100 kg × 7")
        tap("Finish workout")
        visible("Workout complete")
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Bench press · 3 sets")
            tap("Notes")
            visible("Day one")
            visible("Narrow grip")
            visible("Pause 2 seconds")
            tap("Set 1 · 80 kg × 8")
            visible("Pause 2 seconds")
            tap("Cancel")
            tap("Set 2 · 85 kg × 6")
            ui.onNodeWithText("Pause 2 seconds").assertDoesNotExist()
        }
    }

    @Test
    fun sessionPausesForReviewThenUsesTheLiveWorkout() {
        shadowOf(ui.activity.application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        tap("Start workout")
        say("bench 80 for 8")
        visible("Working · 80 kg × 8")
        tap("Voice settings")
        tap("Always review")
        tap("Start voice session")
        fun turn(): ShadowSpeechRecognizer {
            visible("Checking offline English…")
            return listen(shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()))
        }
        val first = turn()
        tap("Bench press")
        ui.runOnIdle { first.triggerOnResults(recognition("squat 100 by 5")) }
        visible("Review voice set")
        visible("Voice session paused")
        tap("Save set")
        visible("2 sets · 13 reps")
        val second = turn()
        ui.runOnIdle { second.triggerOnResults(recognition("squat 100 by 5 three sets")) }
        visible("Review 3 sets")
        tap("Discard")
        visible("Speak a set")
    }

    @Test
    fun boundedSessionStopsOnBackgroundPermissionLossAndOriginalDeadline() {
        val app = shadowOf(ui.activity.application)
        app.grantPermissions(Manifest.permission.RECORD_AUDIO)
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        tap("Start workout")
        fun start(): ShadowSpeechRecognizer {
            tap("Voice settings")
            tap("10 s")
            tap("Start voice session")
            visible("Checking offline English…")
            return listen(shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()))
        }
        val left = start()
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.runOnIdle { left.triggerOnResults(recognition("bench 80 for 8")) }
        visible("Speak a set")
        val lost = start()
        app.denyPermissions(Manifest.permission.RECORD_AUDIO)
        val clock = shadowOf(android.os.Looper.getMainLooper())
        clock.idleFor(java.time.Duration.ofMillis(500))
        ui.runOnIdle { lost.triggerOnResults(recognition("bench 80 for 8")) }
        visible("0 sets · 0 reps")
        app.grantPermissions(Manifest.permission.RECORD_AUDIO)
        val turn = start()
        clock.idleFor(java.time.Duration.ofSeconds(6))
        ui.runOnIdle { turn.triggerOnError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT) }
        clock.idleFor(java.time.Duration.ofMillis(500))
        visible("Checking offline English…")
        val resumed = listen(shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()))
        ui.runOnIdle { resumed.triggerOnResults(recognition("bench 80 for 8")) }
        visible("1 set · 8 reps")
        visible("Checking offline English…")
        val late = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
        clock.idleFor(java.time.Duration.ofSeconds(5))
        ui.runOnIdle { late.triggerOnResults(recognition("another six")) }
        visible("Speak a set")
        visible("1 set · 8 reps")
    }

    @Test
    fun explicitSessionRearmsAfterSavingAndStopsWithoutSavingLateSpeech() {
        shadowOf(ui.activity.application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        tap("Start workout")
        tap("Voice settings")
        tap("Start voice session")
        fun turn(): ShadowSpeechRecognizer {
            visible("Checking offline English…")
            return listen(shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()))
        }
        val first = turn()
        ui.runOnIdle { repeat(2) { first.triggerOnResults(recognition("bench 80 for 8")) } }
        visible("1 set · 8 reps")
        val second = turn()
        ui.runOnIdle { second.triggerOnResults(recognition("another six")) }
        visible("2 sets · 14 reps")
        val last = turn()
        tap("Stop session")
        ui.runOnIdle { last.triggerOnResults(recognition("another six")) }
        visible("2 sets · 14 reps")
        visible("Speak a set")
        visible("Log set")
    }

    @Test
    fun identicalBatchesHonorReviewAndFlagOutliers() {
        tap("Start workout")
        say("bench three sets of 8 at 300 kg")
        visible("Review 3 sets")
        tap("Discard")
        tap("Voice settings")
        tap("Always review")
        tap("Done")
        say("bench 80 kg for 8, three sets")
        visible("Review 3 sets")
        tap("Save sets")
        visible("3 sets · 24 reps")
    }

    @Test
    fun varyingBatchEditsRemovesDiscardsAndRetriesAtomically() {
        tap("Start workout")
        val phrase = "bench 70 for ten then 75 for eight then 80 for six"
        say(phrase)
        visible("Review 3 sets")
        tap("Remove 2")
        visible("Review 2 sets")
        tap("Discard")
        visible("0 sets · 0 reps")
        val mic = listen()
        ui.runOnIdle { repeat(2) { mic.triggerOnResults(recognition(phrase)) } }
        visible("Review 3 sets")
        ui.onNodeWithText("Reps 2").performTextReplacement("9")
        val file = ui.activity.getDatabasePath("training.db")
        android.database.sqlite.SQLiteDatabase.openDatabase(file.path, null, 0).use { db ->
            db.execSQL("CREATE TRIGGER reject BEFORE INSERT ON CompletedSet WHEN NEW.weight='75' BEGIN SELECT RAISE(ABORT, 'disk error'); END")
            tap("Save sets")
            visible("Set not saved. Try again.")
            visible("0 sets · 0 reps")
            db.execSQL("DROP TRIGGER reject")
            tap("Save sets")
        }
        visible("3 sets · 25 reps")
        tap("Finish workout")
        visible("Working · 70 kg × 10")
        visible("Working · 75 kg × 9")
        visible("Working · 80 kg × 6")
    }

    @Test
    fun identicalBatchUsesOneActionAndLastRemovalOnlyOneRow() {
        tap("Start workout")
        say("bench three sets of eight at eighty kilos")
        visible("3 sets · 24 reps")
        say("undo that")
        visible("0 sets · 0 reps")
        say("redo")
        visible("3 sets · 24 reps")
        say("remove the last set")
        visible("2 sets · 16 reps")
        tap("Undo")
        visible("3 sets · 24 reps")
        tap("Redo")
        visible("2 sets · 16 reps")
    }

    @Test
    @Config(application = TrainingDay::class)
    fun historyShowsTheDateSkipsWarmupsAndHonorsExplicitFriday() {
        val day = ui.activity.application as TrainingDay
        day.now = java.time.Instant.parse("2026-03-04T12:00:00Z")
        tap("Start workout")
        say("working set bench 90 for eight")
        visible("Working · 90 kg × 8")
        tap("Finish workout")
        tap("Home")
        day.now = java.time.Instant.parse("2026-03-06T12:00:00Z")
        tap("Start workout")
        say("warm up bench 40 for ten")
        tap("Save set")
        visible("Warm-up · 40 kg × 10")
        tap("Finish workout")
        tap("Home")
        day.now = java.time.Instant.parse("2026-03-07T12:00:00Z")
        tap("Start workout")
        say("squat same weight as last time")
        visible("What weight did you use for Squat?")
        say("bench same weight as last time for seven")
        visible("Working · 2026-03-04 · 90 kg")
        visible("Skipped newer workouts without a matching working set.")
        tap("Save set")
        visible("Working · 90 kg × 7")
        say("Friday warm-up")
        visible("Warm-up · 2026-03-06 · 40 kg")
        tap("Save set")
        visible("Warm-up · 40 kg × 10")
        say("drop set bench 35 pounds for 8")
        tap("Save set")
        visible("Drop · 35 lb × 8")
        visible("Weight (kg)")
    }

    @Test
    fun shorthandReturnsToBenchWithoutChangingCurls() {
        tap("Start workout")
        say("another eight")
        visible("Choose an exercise or say its name.")
        say("bench 80 by 10")
        visible("Working · 80 kg × 10")
        say("hammer curl 15 by 9")
        visible("Working · 15 kg × 9 · each hand · 30 kg combined")
        say("bench again, same weight, eight")
        visible("Working · 80 kg × 8")
        say("actually six")
        visible("Working · 80 kg × 6")
        say("another eight")
        visible("4 sets · 33 reps")
        tap("Finish workout")
        visible("Working · 15 kg × 9 · each hand · 30 kg combined")
        visible("Working · 80 kg × 8")
    }

    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun visible(text: String) {
        ui.waitUntil(5_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        val node = ui.onNodeWithText(text)
        if (!node.isDisplayed()) node.performScrollTo()
        node.assertIsDisplayed()
    }

    private fun logByTouch() {
        ui.onNodeWithText("Weight (kg)").performTextReplacement("80")
        ui.onNodeWithText("Reps").performTextReplacement("10")
        tap("Log set")
        visible("Working · 80 kg × 10")
    }

    private fun tap(text: String) {
        visible(text)
        ui.onNodeWithText(text).performClick()
    }

    @Test
    @Config(sdk = [30])
    fun unavailableOfflineRecognitionKeepsTouchLoggingUsable() {
        tap("Start workout")
        tap("Speak a set")
        visible("Offline speech is unavailable here. Enter your set by touch.")
        tap("Add exercise")
        tap("Bench press")
        logByTouch()
    }

    @Test
    fun spokenSetSurvivesReopeningExactlyOnceDespitePartialAndDuplicateResults() {
        tap("Start workout")
        val mic = listen()
        val words = recognition("bench press, eighty kilos for ten")
        ui.runOnIdle { mic.triggerOnPartialResults(words) }
        ui.onNodeWithText("Working · 80 kg × 10").assertDoesNotExist()
        ui.runOnIdle {
            mic.triggerOnResults(words)
            mic.triggerOnResults(words)
        }
        visible("Bench press")
        visible("Working · 80 kg × 10")
        tap("Finish workout")
        tap("Home")
        tap("Bench press · 1 set")
        visible("Working · 80 kg × 10")
    }

    private fun recognition(vararg text: String) = Bundle().apply {
        putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, ArrayList(text.toList()))
    }

    private fun requestVoice(): ShadowSpeechRecognizer {
        shadowOf(ui.activity.application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        tap("Speak a set")
        visible("Checking offline English…")
        return shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
    }

    private fun say(words: String) {
        val mic = listen()
        ui.runOnIdle { mic.triggerOnResults(recognition(words)) }
    }

    private fun listen(mic: ShadowSpeechRecognizer = requestVoice()): ShadowSpeechRecognizer {
        ui.runOnIdle {
            mic.triggerSupportResult(
                RecognitionSupport.Builder().addInstalledOnDeviceLanguage("en-US").build(),
            )
            android.os.Looper.getMainLooper().let { shadowOf(it).idle() }
            mic.triggerOnReadyForSpeech(Bundle())
        }
        visible("Listening…")
        return mic
    }

    @Test
    fun cancelledOrBackgroundedMicIgnoresLateResultsAndStillAcceptsNewCommands() {
        tap("Start workout")
        val cancelled = listen()
        tap("Cancel listening")
        ui.runOnIdle { cancelled.triggerOnResults(recognition("bench press 80 kg for 10")) }
        ui.onNodeWithText("Finish workout").assertDoesNotExist()
        val left = listen()
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ui.runOnUiThread { left.triggerOnResults(recognition("squat 100 kg for 7")) }
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.onNodeWithText("Finish workout").assertDoesNotExist()
        ui.onNodeWithText("Listening…").assertDoesNotExist()
        val next = listen()
        ui.runOnIdle { next.triggerOnResults(recognition("deadlift 95 kg for 5")) }
        visible("Working · 95 kg × 5")
        tap("Finish workout")
        tap("Home")
        visible("Deadlift · 1 set")
    }

    @Suppress("DEPRECATION") // Deliver the system permission response through the activity.
    @Test
    fun deniedAndRevokedMicrophonePermissionKeepVoiceFromSaving() {
        tap("Start workout")
        ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
        tap("Speak a set")
        ui.runOnIdle {
            val request = shadowOf(ui.activity).lastRequestedPermission
            ui.activity.onRequestPermissionsResult(
                request.requestCode, request.requestedPermissions, intArrayOf(PackageManager.PERMISSION_DENIED),
            )
        }
        visible("Microphone access is off. Allow it in Settings or enter a set by touch.")
        val mic = listen()
        ui.runOnIdle {
            shadowOf(ui.activity.application).denyPermissions(Manifest.permission.RECORD_AUDIO)
            mic.triggerOnResults(recognition("bench press 80 kg for 10"))
        }
        visible("Microphone access is off. Allow it in Settings or enter a set by touch.")
        ui.onNodeWithText("Finish workout").assertDoesNotExist()
        tap("Add exercise")
        tap("Squat")
        visible("Log set")
    }

    @Test
    fun downloadableEnglishIsNotMistakenForInstalledEnglish() {
        tap("Start workout")
        val mic = requestVoice()
        ui.runOnIdle {
            mic.triggerSupportResult(
                RecognitionSupport.Builder().addInstalledOnDeviceLanguage("fr-FR")
                    .addSupportedOnDeviceLanguage("en-US").build(),
            )
        }
        visible("Install an offline English speech model in Settings or enter a set by touch.")
        ui.onNodeWithText("Listening…").assertDoesNotExist()
        tap("Add exercise")
        tap("Bench press")
        visible("Log set")
    }

    @Test
    fun competingNumbersAndLowConfidenceRequireReviewBeforeSaving() {
        tap("Start workout")
        val mic = listen()
        ui.runOnIdle {
            mic.triggerOnResults(recognition("bench press 80 kg for ten", "bench press 18 kg for ten"))
        }
        visible("Review voice set")
        ui.onNodeWithText("Finish workout").assertDoesNotExist()
        tap("Discard")
        ui.onNodeWithText("Finish workout").assertDoesNotExist()
        val second = listen()
        ui.runOnIdle {
            second.triggerOnResults(recognition("bench press 80 kg for ten").apply {
                putFloatArray(SpeechRecognizer.CONFIDENCE_SCORES, floatArrayOf(0.28f))
            })
        }
        visible("Review voice set")
        ui.onNodeWithText("Voice reps").performTextReplacement("8")
        tap("Save set")
        visible("Working · 80 kg × 8")
        tap("Finish workout")
        tap("Home")
        visible("Bench press · 1 set")
    }

    @Test
    fun spokenDecimalsAndLargeChangesUseTheSameHistoryAsTouch() {
        tap("Start workout")
        tap("Add exercise")
        tap("Squat")
        logByTouch()
        val normal = listen()
        ui.runOnIdle { normal.triggerOnResults(recognition("squat eighty-two point five kilograms for eight reps")) }
        visible("Working · 82.5 kg × 8")
        val outlier = listen()
        ui.runOnIdle { outlier.triggerOnResults(recognition("squat one hundred and ninety kilos for two")) }
        visible("Review voice set")
        ui.onNodeWithText("Working · 190 kg × 2").assertDoesNotExist()
        tap("Save set")
        visible("Working · 190 kg × 2")
        tap("Finish workout")
        tap("Home")
        visible("Squat · 3 sets")
    }

    @Test
    fun alwaysReviewAppliesToClearSpeechAfterReopening() {
        tap("Start workout")
        tap("Voice settings")
        tap("Always review")
        tap("Done")
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { shadowOf(it.application).grantPermissions(Manifest.permission.RECORD_AUDIO) }
            ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
            tap("Start workout")
            tap("Speak a set")
            visible("Checking offline English…")
            val mic = shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer())
            ui.runOnIdle {
                mic.triggerSupportResult(
                    RecognitionSupport.Builder().addInstalledOnDeviceLanguage("en-GB").build(),
                )
            }
            visible("Starting microphone…")
            ui.runOnIdle { mic.triggerOnResults(recognition("deadlift 100kg for 5")) }
            visible("Review voice set")
            ui.onNodeWithText("Finish workout").assertDoesNotExist()
            tap("Save set")
            visible("Working · 100 kg × 5")
        }
    }

    @Test
    fun selectedTimeLimitClosesCaptureAndIgnoresLateResults() {
        tap("Start workout")
        tap("Voice settings")
        tap("10 s")
        tap("Done")
        val mic = listen()
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(11))
        visible("Listening timed out. Try again or enter your set by touch.")
        ui.runOnIdle { mic.triggerOnResults(recognition("bench press 80 kg for 10")) }
        ui.onNodeWithText("Finish workout").assertDoesNotExist()
    }

    @Test
    fun spokenSetAndWorkoutHeadingsAreLegibleOnDarkPanels() {
        tap("Start workout")
        val mic = listen()
        ui.runOnIdle { mic.triggerOnResults(recognition("bench press 80 kg for ten")) }
        visible("Working · 80 kg × 10")
        for (heading in listOf("Workout", "Bench press")) {
            val layouts = mutableListOf<TextLayoutResult>()
            ui.onNodeWithText(heading).performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
                it(layouts)
            }
            val color = layouts.single().layoutInput.style.color
            assertTrue("$heading foreground was $color", color.luminance() > 0.5f)
        }
    }

    @Test
    fun unclearNumbersRequireClarificationAndNeverCreateAPartialExercise() {
        tap("Start workout")
        val unclear = listen()
        ui.runOnIdle { unclear.triggerOnResults(recognition("squat eighteen or eighty kg for ten")) }
        visible("Which weight and rep count? Say one set again or enter it by touch.")
        ui.onNodeWithText("Squat").assertDoesNotExist()
        ui.onNodeWithText("Finish workout").assertDoesNotExist()
        val retry = listen()
        ui.runOnIdle { retry.triggerOnResults(recognition("squat 80 kilograms for 10")) }
        visible("Working · 80 kg × 10")
    }

    @Test
    fun equivalentTranscriptsDoNotMakeAClearSetAmbiguous() {
        tap("Start workout")
        val mic = listen()
        ui.runOnIdle {
            mic.triggerOnResults(
                recognition("bench press 80 kg for ten", "bench press 80.0 kilograms for 10 reps"),
            )
        }
        visible("Working · 80 kg × 10")
        ui.onNodeWithText("Review voice set").assertDoesNotExist()
    }

    @Test
    fun fractionalDigitsAfterPointKeepLeadingZeros() {
        tap("Start workout")
        val mic = listen()
        ui.runOnIdle { mic.triggerOnResults(recognition("squat eighty point 05 kilos for ten")) }
        visible("Working · 80.05 kg × 10")
    }

    @Test
    fun reviewEditsSurviveChangingTheWorkoutReminder() {
        tap("Start workout")
        tap("Add exercise")
        tap("Bench press")
        logByTouch()
        val mic = listen()
        ui.runOnIdle { mic.triggerOnResults(recognition("bench press 225 kg for 5")) }
        visible("Review voice set")
        ui.onNodeWithText("Voice weight (kg)").performTextReplacement("85")
        tap("Reminder · 60 min")
        tap("15 min")
        visible("Reminder · 15 min")
        tap("Save set")
        visible("Working · 85 kg × 5")
        ui.onNodeWithText("Working · 225 kg × 5").assertDoesNotExist()
    }

    @Test
    fun benchAliasUsesTheSelectedBenchPressAndReviewsAJumpFromZero() {
        tap("Start workout")
        tap("Add exercise")
        tap("Bench press")
        ui.onNodeWithText("Weight (kg)").performTextReplacement("0")
        ui.onNodeWithText("Reps").performTextReplacement("10")
        tap("Log set")
        visible("Working · 0 kg × 10")
        val mic = listen()
        ui.runOnIdle { mic.triggerOnResults(recognition("bench, eighty kilos for ten")) }
        visible("Review voice set")
        tap("Save set")
        visible("Working · 80 kg × 10")
        ui.onAllNodesWithText("Bench press").assertCountEquals(1)
    }

    @Test
    fun libraryAliasesAndSelectedExerciseAllowShortVoiceCommands() {
        tap("Start workout")
        say("bench 80 for 10")
        visible("Working · 80 kg × 10")
        say("bench sixty kilos for ten")
        visible("Working · 60 kg × 10")
        say("65x7")
        visible("Working · 65 kg × 7")
        say("eighty by eight")
        visible("Working · 80 kg × 8")
        say("hammer curl 15 times 9")
        visible("Dumbbell hammer curl")
        visible("Working · 15 kg × 9 · each hand · 30 kg combined")
    }

    @Test
    fun speechCorrectsTheLastSetWithoutAddingAnotherRow() {
        tap("Start workout")
        say("warm up bench 40 by 8")
        visible("Warm-up · 40 kg × 8")
        say("actually six")
        visible("Warm-up · 40 kg × 6")
        say("undo that")
        visible("Warm-up · 40 kg × 8")
        say("redo")
        visible("Warm-up · 40 kg × 6")
        tap("Finish workout")
        tap("Home")
        visible("Bench press · 1 set")
    }

    @Test
    fun speechEditReviewKeepsItsTargetAndRetriesFailedChanges() {
        tap("Start workout")
        val bench = listen()
        ui.runOnIdle { bench.triggerOnResults(recognition("bench 80 for 8")) }
        visible("Working · 80 kg × 8")
        tap("Voice settings")
        tap("Always review")
        tap("Done")
        val edit = listen()
        ui.runOnIdle { edit.triggerOnResults(recognition("actually six")) }
        visible("Change Bench press from 8 to 6 reps?")
        val file = ui.activity.getDatabasePath("training.db")
        android.database.sqlite.SQLiteDatabase.openDatabase(file.path, null, 0).use { db ->
            db.execSQL("CREATE TRIGGER reject BEFORE UPDATE ON CompletedSet BEGIN SELECT RAISE(ABORT, 'disk error'); END")
            tap("Apply change")
            visible("Could not change this set. Retry or reopen the workout.")
            db.execSQL("DROP TRIGGER reject")
            tap("Apply change")
        }
        visible("Working · 80 kg × 6")
        val undo = listen()
        ui.runOnIdle { undo.triggerOnResults(recognition("undo that")) }
        visible("Undo the last action?")
        tap("Apply change")
        visible("Working · 80 kg × 8")
    }

    @Test
    fun spokenPoundsApplyToOneEntryOnly() {
        tap("Start workout")
        val first = listen()
        ui.runOnIdle { first.triggerOnResults(recognition("bench 135 pounds for 8")) }
        visible("Working · 135 lb × 8")
        visible("Weight (kg)")
        val second = listen()
        ui.runOnIdle { second.triggerOnResults(recognition("65 by ten")) }
        visible("Working · 65 kg × 10")
        tap("Finish workout")
        visible("Working · 135 lb × 8")
        visible("Working · 65 kg × 10")
    }

    @Test
    fun voiceCorrectionOnAnEarlierCardAsksBeforeChangingIt() {
        tap("Start workout")
        say("bench 80 for 8")
        visible("Working · 80 kg × 8")
        say("squat 100 for 7")
        visible("Working · 100 kg × 7")
        tap("Bench press")
        say("actually six")
        visible("Change Bench press from 8 to 6 reps?")
        tap("Apply change")
        visible("Working · 80 kg × 6")
        visible("Working · 100 kg × 7")
    }

    @Test
    fun customExerciseLogsInPlaceThenAcceptsDetailsAndVoiceAliasAfterReopening() {
        tap("Start workout")
        tap("Add exercise")
        tap("Bench press")
        logByTouch()
        tap("Add exercise")
        ui.onNodeWithText("Search exercises").performTextReplacement("North row")
        tap("Create exercise")
        tap("Machine")
        tap("Create and add")
        visible("Weight (kg)")
        visible("North row")
        ui.onNodeWithText("Weight (kg)").performTextReplacement("42")
        ui.onNodeWithText("Reps").performTextReplacement("8")
        tap("Log set")
        visible("Working · 42 kg × 8 · stack")
        tap("Add exercise")
        ui.onNodeWithText("Search exercises").performTextReplacement("North row")
        ui.onNodeWithContentDescription("Edit North row").performClick()
        ui.onNodeWithText("Aliases").performTextReplacement("blue row")
        ui.onNodeWithText("Primary muscle").performTextReplacement("Back")
        ui.onNodeWithText("Instructions").performTextReplacement("Seat 4")
        tap("Save details")
        visible("Search exercises")
        tap("Cancel")
        tap("Finish workout")
        visible("Workout complete")
        visible("Working · 80 kg × 10")
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { shadowOf(it.application).grantPermissions(Manifest.permission.RECORD_AUDIO) }
            ShadowSpeechRecognizer.setIsOnDeviceRecognitionAvailable(true)
            tap("Start workout")
            tap("Add exercise")
            ui.onNodeWithText("Search exercises").performTextReplacement("blue row")
            visible("Previous · 42 kg × 8 · stack")
            tap("North row")
            visible("Seat 4")
            tap("Speak a set")
            visible("Checking offline English…")
            val mic = listen(shadowOf(ShadowSpeechRecognizer.getLatestSpeechRecognizer()))
            ui.runOnIdle { mic.triggerOnResults(recognition("blue row 45 by 7")) }
            visible("Working · 45 kg × 7 · stack")
            ui.onAllNodesWithText("North row").assertCountEquals(1)
        }
    }

    @Test
    fun mergeDuringWorkoutKeepsUndoAndTheOldVoiceNameOnTheSameExercise() {
        tap("Start workout")
        tap("Add exercise")
        ui.onNodeWithText("Search exercises").performTextReplacement("Studio press")
        tap("Create exercise")
        tap("Barbell")
        ui.onNodeWithText("Aliases").performTextReplacement("bench")
        visible("That name or alias already belongs to Bench press.")
        ui.onNodeWithText("Create and add").assertIsNotEnabled()
        ui.onNodeWithText("Aliases").performTextReplacement("morning press")
        tap("Create and add")
        visible("Weight (kg)")
        logByTouch()
        tap("Add exercise")
        ui.onNodeWithText("Search exercises").performTextReplacement("morning press")
        ui.onNodeWithContentDescription("Edit Studio press").performClick()
        tap("Merge into another exercise")
        tap("Bench press")
        tap("Confirm merge")
        visible("Search exercises")
        tap("Cancel")
        visible("Bench press")
        tap("Undo")
        ui.waitUntil(5000) { ui.onAllNodesWithText("Working · 80 kg × 10").fetchSemanticsNodes().isEmpty() }
        tap("Redo")
        visible("Working · 80 kg × 10")
        say("morning press 85 by 8")
        visible("Working · 85 kg × 8")
        ui.onAllNodesWithText("Bench press").assertCountEquals(1)
        tap("Finish workout")
        tap("Home")
        visible("Bench press · 2 sets")
    }

    @Test
    fun competingCustomAliasesRequireReviewAndCannotSwallowTheWeight() {
        tap("Start workout")
        tap("Add exercise")
        ui.onNodeWithText("Search exercises").performTextReplacement("North chest press")
        tap("Create exercise")
        tap("Barbell")
        ui.onNodeWithText("Aliases").performTextReplacement("bench twenty, warm up bench, bench 80")
        tap("Create and add")
        visible("Weight (kg)")
        say("bench twenty five by eight")
        visible("Review voice set")
        tap("Discard")
        say("bench twenty five by eight three sets")
        visible("Review 3 sets")
        visible("Bench press")
        tap("Discard")
        say("warm up bench 40 by 8")
        visible("Review voice set")
        tap("Discard")
        say("bench 80 for 10")
        visible("Working · 80 kg × 10")
        visible("Bench press")
        visible("1 set · 10 reps")
    }

    @Test
    fun unfamiliarMachineKeepsMeasurementsAndCancelLeavesTheWorkoutAlone() {
        tap("Start workout")
        say("bench 80 by 8")
        visible("Working · 80 kg × 8")
        say("warm up north incline press sixty two point five pounds for seven")
        visible("Match exercise")
        visible("North incline press")
        visible("Warm-up · 62.5 lb × 7")
        visible("Incline machine chest press")
        tap("Discard")
        visible("1 set · 8 reps")
        say("85 by 6")
        visible("Working · 85 kg × 6")
        tap("Finish workout")
        tap("Home")
        visible("Bench press · 2 sets")
    }

    @Test
    fun confirmedAliasLogsOnceAndStaysWithTheRightMachineAfterReopening() {
        tap("Start workout")
        say("flat press 40 kilos for nine")
        visible("Working · 40 kg × 9 · stack")
        say("north incline press 62.5 kilos for eight")
        tap("Incline machine chest press")
        visible("Remember “North incline press” for Incline machine chest press")
        tap("Save set")
        visible("Working · 62.5 kg × 8 · stack")
        say("north incline press 65 by 7")
        visible("Working · 65 kg × 7 · stack")
        visible("3 sets · 24 reps")
        tap("Finish workout")
        visible("Workout complete")
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Start workout")
            tap("Add exercise")
            val search = ui.onNodeWithText("Search exercises")
            search.performTextReplacement("north incline press")
            visible("Incline machine chest press")
            visible("Previous · 62.5 kg × 8 · stack")
            visible("Previous · 65 kg × 7 · stack")
            ui.onAllNodesWithText("Previous · 40 kg × 9 · stack").assertCountEquals(0)
            search.performTextReplacement("flat press")
            visible("Previous · 40 kg × 9 · stack")
            ui.onAllNodesWithText("Previous · 65 kg × 7 · stack").assertCountEquals(0)
        }
    }

    @Test
    fun newSpokenVariationIsCreatedOnlyWithItsFirstConfirmedSet() {
        tap("Start workout")
        say("drop set atlas pullover 87.5 pounds for six")
        tap("Create variation")
        tap("Machine")
        visible("Voice weight (lb)")
        tap("Discard")
        ui.onNodeWithText("Finish workout").assertDoesNotExist()
        say("drop set atlas pullover 87.5 pounds for six")
        tap("Create variation")
        tap("Machine")
        tap("Save set")
        visible("Drop · 87.5 lb × 6 · stack")
        visible("Atlas pullover")
        visible("1 set · 6 reps")
        say("atlas pullover forty kilos times eight")
        visible("Working · 40 kg × 8 · stack")
        tap("Finish workout")
        tap("Home")
        visible("Atlas pullover · 2 sets")
    }

    @Test
    fun correctingAnUnpunctuatedStationNameKeepsTheReviewedValues() {
        tap("Start workout")
        say("station twenty five kilos for eight")
        tap("Create variation")
        ui.onNodeWithText("Exercise name").performTextReplacement("Station twenty")
        tap("Cable")
        ui.onNodeWithText("Voice weight (kg)").performTextReplacement("5")
        ui.onNodeWithText("Save set").performScrollTo().performClick()
        visible("Working · 5 kg × 8 · stack")
        visible("Station twenty")
    }

    @Test
    fun numberedMachineAliasPreservesTheSeparatorAndPunctuationOnReuse() {
        tap("Start workout")
        say("T-100 station twenty, five kilos for eight")
        visible("T-100 station twenty")
        visible("Working · 5 kg × 8")
        ui.onNodeWithText("Search exercises").performTextReplacement("flat press")
        tap("Flat machine chest press")
        tap("Save set")
        visible("Working · 5 kg × 8 · stack")
        say("T-100 station twenty 6 for 8")
        visible("Working · 6 kg × 8 · stack")
        visible("2 sets · 16 reps")
    }

    @Test
    fun multipleSetsDoNotBecomeOneExerciseName() {
        tap("Start workout")
        say("atlas row 40 for 8 and studio press 60 for 10")
        ui.onNodeWithText("Match exercise").assertDoesNotExist()
        ui.onNodeWithText("Finish workout").assertDoesNotExist()
        visible("Speak a set")
    }

    @Test
    fun spokenRestCanBeCheckedExtendedAndSkipped() {
        tap("Start workout")
        say("bench 80 for 8")
        visible("Working · 80 kg × 8")
        say("skip rest")
        visible("Rest")
        say("start rest")
        visible("Rest · 1:30")
        say("extend rest")
        visible("Rest · 2:00")
        say("check rest")
        visible("Remaining · 2:00")
        say("skip rest")
        visible("Rest")
        visible("1 set · 8 reps")
    }

    @Test
    fun spokenPairRestsAfterThreeRoundsThenUsesIndividualRest() {
        tap("Start workout")
        say("pair hammer curl and triceps pushdown for three rounds rest sixty seconds")
        visible("Superset · 0/3")
        repeat(3) { round ->
            say("hammer curl 15 for 8")
            visible("${round*2+1} ${if (round == 0) "set" else "sets"} · ${(round*2+1)*8} reps")
            visible("Rest")
            say("triceps pushdown 30 for 8")
            visible("Rest · 1:00")
            visible("Superset · ${round+1}/3")
        }
        say("hammer curl 15 for 7")
        visible("7 sets · 55 reps")
        visible("Rest · 1:30")
        tap("Superset · 3/3")
        tap("Separate")
        visible("Pair")
        tap("Pair")
        tap("Pair with Cable triceps pressdown (bar)")
        tap("Pair exercises")
        visible("7 sets · 55 reps")
    }

    @Test
    fun finishSeventeenOfTwentyAndReplayOnlyActualSets() {
        tap("Start workout")
        say("bench twenty sets of eight at 80 kg")
        visible("20 sets · 160 reps")
        visible("Rest")
        tap("Finish workout")
        tap("Replay workout")
        visible("Planned 1 of 20 · Working · 80 kg × 8")
        visible("0 sets · 0 reps")
        say("bench seventeen sets of eight at 80 kg")
        visible("17 sets · 136 reps")
        say("review unfinished sets")
        visible("Bench press · 3 remaining")
        tap("Continue workout")
        tap("Finish workout")
        say("skip and finish")
        visible("3 skipped")
        tap("Replay workout")
        visible("Planned 1 of 17 · Working · 80 kg × 8")
        visible("0 sets · 0 reps")
        say("finish workout")
        tap("Complete all and finish")
        visible("Workout complete")
        ui.onNodeWithText("Home").performScrollTo().performClick()
        visible("Bench press · 20 sets")
        ui.onAllNodesWithText("Bench press · 17 sets").assertCountEquals(2)
    }

    @Test
    fun spokenSequenceStagesEveryTypeWithoutStartingRest() {
        tap("Start workout")
        say("warm up bench 40 by 6")
        visible("Warm-up · 40 kg × 6")
        say("bench 80 by 8")
        visible("Working · 80 kg × 8")
        say("drop set bench 60 by 5")
        visible("Drop · 60 kg × 5")
        tap("Finish workout")
        tap("Home")
        tap("Start workout")
        say("bench previous sequence")
        visible("Planned 1 of 3 · Warm-up · 40 kg × 6")
        visible("Rest")
        tap("Log set")
        visible("Planned 2 of 3 · Working · 80 kg × 8")
        tap("Log set")
        visible("Planned 3 of 3 · Drop · 60 kg × 5")
        tap("Finish workout")
        tap("Skip and finish")
        visible("1 skipped")
    }

    @Test
    fun regressionPlanUndoRedoAndStopKeepExerciseAvailable() {
        tap("Start workout")
        say("bench 80 for 8")
        visible("Working · 80 kg × 8")
        tap("Finish workout")
        tap("Home")
        tap("Start workout")
        tap("Add exercise")
        tap("Bench press")
        say("bench previous sequence")
        visible("Planned 1 of 1 · Working · 80 kg × 8")
        tap("Undo")
        ui.waitUntil(5000) { ui.onAllNodesWithText("Bench press").fetchSemanticsNodes().isEmpty() }
        ui.onNodeWithText("Review plan").assertDoesNotExist()
        tap("Redo")
        visible("Planned 1 of 1 · Working · 80 kg × 8")
        tap("Stop replay")
        ui.waitUntil(5000) { ui.onAllNodesWithText("Stop replay").fetchSemanticsNodes().isEmpty() }
        visible("Log set")
    }

    @Test
    fun onlyCurrentRestCanNotifyAndOnlyOnce() {
        val app = ui.activity.application
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val alerts = app.getSystemService(android.app.NotificationManager::class.java)
        val alarms = shadowOf(app.getSystemService(android.app.AlarmManager::class.java))
        fun pending() = android.content.Intent(shadowOf(alarms.scheduledAlarms.single().operation).savedIntent)
        fun deliver(intent: android.content.Intent) = ui.runOnIdle { RestAlarm().onReceive(app, intent) }
        tap("Start workout")
        say("bench 80 for 8")
        visible("Working · 80 kg × 8")
        val replaced = pending()
        say("extend rest")
        visible("Rest · 2:00")
        val skipped = pending()
        say("skip rest")
        visible("Rest")
        deliver(replaced)
        deliver(skipped)
        ui.waitForIdle()
        assertTrue(alerts.activeNotifications.isEmpty())
        say("start rest")
        visible("Rest · 1:30")
        val current = pending()
        deliver(current)
        ui.waitUntil(5000) { alerts.activeNotifications.size == 1 }
        alerts.cancelAll()
        deliver(current)
        ui.waitForIdle()
        assertTrue(alerts.activeNotifications.isEmpty())
    }
}
