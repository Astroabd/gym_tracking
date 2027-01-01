package com.astroabd.gymtracking

import android.provider.Settings
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertTrue
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.assertIsSelected
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class TrainingDay : WorkoutApplication() {
    override val clock get() = Clock.fixed(now, ZoneOffset.UTC)
    var now: Instant = Instant.parse("2026-03-05T19:00:00Z")
}

@RunWith(RobolectricTestRunner::class)
@Config(application = TrainingDay::class, sdk = [35], qualifiers = "w412dp-h915dp")
class WorkoutFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test
    fun guestCanStartEmptyAndAddBenchPress() {
        // Simulates the Android setting only. Radio behavior still needs a physical phone.
        Settings.Global.putInt(ui.activity.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
        ui.activityRule.scenario.recreate()
        startBench()
        ui.onNodeWithText("Bench press").assertIsDisplayed()
        ui.onNodeWithText("Log set").assertIsDisplayed()
    }

    @Test
    fun addingAnotherExerciseKeepsTheCompletedWorkingSet() {
        startBench()
        log("80", "10")
        result("80 kg × 10")
        addExercise("Squat")
        ui.onNodeWithText("Squat").assertIsDisplayed()
        result("80 kg × 10")
    }

    private fun tap(text: String) {
        waitFor(text)
        ui.onNodeWithText(text).performClick()
    }

    private fun startBench() {
        tap("Start workout")
        addExercise("Bench press")
    }

    private fun addExercise(name: String) {
        tap("Add exercise")
        tap(name)
        waitFor(name)
    }

    private fun log(weight: String, reps: String, field: String = "Weight (kg)") {
        ui.onNodeWithText(field).performTextReplacement(weight)
        ui.onNodeWithText("Reps").performTextReplacement(reps)
        tap("Log set")
    }

    private fun result(value: String) {
        waitFor("Working · $value")
        ui.onNodeWithText("Working · $value").assertIsDisplayed()
    }

    @Test
    fun finishedWorkoutReopensInOrderWithOriginalResults() {
        startBench()
        log("80", "10")
        result("80 kg × 10")
        addExercise("Squat")
        log("62.5", "8")
        result("62.5 kg × 8")
        tap("Finish workout")
        checkSummary()
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Bench press · 2 sets")
            tap("Bench press · 2 sets")
            checkSummary()
        }
    }

    private fun waitFor(label: String) {
        ui.waitUntil(5_000) {
            ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun checkSummary() {
        waitFor("Workout complete")
        result("80 kg × 10")
        result("62.5 kg × 8")
        val rows = listOf("Bench press", "Working · 80 kg × 10", "Squat", "Working · 62.5 kg × 8")
        val positions = rows.map { ui.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top }
        assertTrue(positions.zipWithNext().all { (first, next) -> first < next })
    }

    @Test
    fun onlyConfirmedDeletionRemovesTheSelectedWorkout() {
        startBench()
        log("80", "10")
        result("80 kg × 10")
        tap("Finish workout")
        waitFor("Workout complete")
        tap("Home")
        tap("Start workout")
        addExercise("Squat")
        log("60", "8")
        result("60 kg × 8")
        tap("Finish workout")
        waitFor("Workout complete")
        tap("Delete workout")
        ui.onNodeWithText("Delete Squat workout?").assertIsDisplayed()
        tap("Cancel")
        tap("Home")
        waitFor("Squat · 1 set")
        tap("Squat · 1 set")
        result("60 kg × 8")
        tap("Delete workout")
        ui.onNodeWithText("Delete Squat workout?").assertIsDisplayed()
        tap("Delete permanently")
        waitFor("Start workout")
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Bench press · 1 set")
            ui.onNodeWithText("Squat · 1 set").assertDoesNotExist()
            tap("Bench press · 1 set")
            result("80 kg × 10")
        }
    }

    @Test
    fun completedSetsKeepTheNextEntryWithinReach() {
        startBench()
        for (reps in 1..16) {
            log("80", reps.toString())
            waitFor("Working · 80 kg × $reps")
        }
        ui.onNodeWithText("Log set").assertIsDisplayed()
        ui.onNodeWithText("Working · 80 kg × 16").assertIsDisplayed()
        ui.onNodeWithText("Finish workout").assertIsDisplayed()
    }

    @Test
    fun invalidInputNeverCreatesAResultOrCarriesAnErrorToANewExercise() {
        startBench()
        val message = "Enter a non-negative weight and a positive rep count."
        log("-5", "8")
        ui.onNodeWithText(message).assertIsDisplayed()
        log("82,50", "0")
        ui.onNodeWithText(message).assertIsDisplayed()
        ui.onNodeWithText("Finish workout").assertDoesNotExist()
        addExercise("Squat")
        ui.onNodeWithText(message).assertDoesNotExist()
        log("82,50", "8")
        result("82.50 kg × 8")
        tap("Finish workout")
        waitFor("Workout complete")
        ui.onNodeWithText("Working · -5 kg × 8").assertDoesNotExist()
        ui.onNodeWithText("Working · 82.50 kg × 0").assertDoesNotExist()
    }

    @Test
    fun savedOrderIncludesEmptyExercisesWithoutCountingPhantomSets() {
        startBench()
        log("80", "10")
        result("80 kg × 10")
        addExercise("Squat")
        tap("Finish workout")
        waitFor("Workout complete")
        ui.onNodeWithText("Squat").assertIsDisplayed()
        ui.onNodeWithText("No sets logged").assertIsDisplayed()
        tap("Home")
        waitFor("Bench press · 1 set")
        tap("Bench press · 1 set")
        result("80 kg × 10")
        ui.onNodeWithText("Squat").assertIsDisplayed()
        ui.onNodeWithText("No sets logged").assertIsDisplayed()
    }

    @Test
    fun interruptedWorkoutResumesOnlyOnceAndLeavesHomeAfterFinish() {
        startBench()
        log("80", "10")
        result("80 kg × 10")
        addExercise("Squat")
        log("60", "8")
        result("60 kg × 8")
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Resume workout")
            ui.onNodeWithText("Start workout").assertDoesNotExist()
            tap("Resume workout")
            result("80 kg × 10")
            result("60 kg × 8")
            log("65", "6")
            result("65 kg × 6")
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Resume workout")
            tap("Resume workout")
            result("80 kg × 10")
            result("60 kg × 8")
            result("65 kg × 6")
            tap("Finish workout")
            waitFor("Workout complete")
            tap("Home")
            waitFor("Bench press · 3 sets")
            ui.onNodeWithText("Resume workout").assertDoesNotExist()
            ui.onNodeWithText("Start workout").assertIsDisplayed()
        }
    }

    @Test
    fun overnightReminderWaitsForConfirmationAndExcludesTheOvernightGap() {
        val day = ui.activity.application as TrainingDay
        startBench()
        day.now = Instant.parse("2026-03-05T19:35:00Z")
        log("80", "10")
        result("80 kg × 10")
        day.now = Instant.parse("2026-03-05T19:42:00Z")
        log("85", "6")
        result("85 kg × 6")
        ui.activityRule.scenario.close()
        day.now = Instant.parse("2026-03-06T08:00:00Z")
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Still training?")
            ui.onNodeWithText("Resume workout").assertIsDisplayed()
            ui.onNodeWithText("Workout complete").assertDoesNotExist()
            tap("Review end time")
            waitFor("End · 2026-03-05 19:42")
            ui.onNodeWithText("End · 2026-03-05 19:42").assertIsDisplayed()
            ui.onNodeWithText("Duration · 42 min").assertIsDisplayed()
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Review end time")
            tap("Confirm finish")
            waitFor("Workout complete")
            ui.onNodeWithText("Duration · 42 min").assertIsDisplayed()
            result("80 kg × 10")
            result("85 kg × 6")
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Bench press · 2 sets")
            waitFor("Workout complete")
            ui.onNodeWithText("Duration · 42 min").assertIsDisplayed()
        }
    }

    @Test
    fun adjustDurationWithoutMovingBeforeLastSetOrPastNow() {
        val day = ui.activity.application as TrainingDay
        startBench()
        day.now = Instant.parse("2026-03-05T19:30:00Z")
        log("80", "10")
        result("80 kg × 10")
        ui.activityRule.scenario.close()
        day.now = Instant.parse("2026-03-05T21:00:00Z")
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Review end time")
            waitFor("Duration · 30 min")
            val field = ui.onNodeWithText("Duration (minutes)")
            field.performTextReplacement("29")
            ui.onNodeWithText("Confirm finish").assertIsNotEnabled()
            field.performTextReplacement("121")
            ui.onNodeWithText("Confirm finish").assertIsNotEnabled()
            field.performTextReplacement("48")
            ui.onNodeWithText("End · 2026-03-05 19:48").assertIsDisplayed()
            tap("Confirm finish")
            waitFor("Workout complete")
            ui.onNodeWithText("Duration · 48 min").assertIsDisplayed()
            result("80 kg × 10")
        }
    }

    @Test
    fun warmReturnOffersReviewOrContinuedTrainingInsteadOfFinishingAtWakeTime() {
        val day = ui.activity.application as TrainingDay
        startBench()
        day.now = Instant.parse("2026-03-05T19:25:00Z")
        log("80", "10")
        result("80 kg × 10")
        val activity = ui.activityRule.scenario
        activity.moveToState(Lifecycle.State.CREATED)
        day.now = Instant.parse("2026-03-06T08:00:00Z")
        activity.moveToState(Lifecycle.State.RESUMED)
        waitFor("Still training?")
        ui.onNodeWithText("Finish workout").assertDoesNotExist()
        ui.onNodeWithText("Review end time").performScrollTo().assertIsDisplayed().performClick()
        waitFor("Duration · 25 min")
        tap("Continue training")
        result("80 kg × 10")
        day.now = Instant.parse("2026-03-06T08:10:00Z")
        log("85", "5")
        result("85 kg × 5")
        ui.onNodeWithText("Still training?").assertDoesNotExist()
        tap("Finish workout")
        waitFor("Workout complete")
        result("80 kg × 10")
        result("85 kg × 5")
        ui.onNodeWithText("Duration · 35 min").assertIsDisplayed()
        tap("Home")
        tap("Bench press · 2 sets")
        waitFor("Workout complete")
        ui.onNodeWithText("Duration · 35 min").assertIsDisplayed()
    }

    @Test
    fun configurableReminderCanBePostponedWithoutChangingTheLastTrainingTime() {
        val day = ui.activity.application as TrainingDay
        startBench()
        day.now = Instant.parse("2026-03-05T19:10:00Z")
        log("80", "10")
        result("80 kg × 10")
        tap("Reminder · 60 min")
        tap("15 min")
        waitFor("Reminder · 15 min")
        ui.activityRule.scenario.close()
        day.now = Instant.parse("2026-03-05T19:26:00Z")
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Remind in 15 min")
            ui.waitUntil(5_000) {
                ui.onAllNodesWithText("Still training?").fetchSemanticsNodes().isEmpty()
            }
        }
        day.now = Instant.parse("2026-03-05T19:40:00Z")
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Resume workout")
            ui.onNodeWithText("Still training?").assertDoesNotExist()
        }
        day.now = Instant.parse("2026-03-05T19:42:00Z")
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Review end time")
            waitFor("Duration · 10 min")
            ui.onNodeWithText("End · 2026-03-05 19:10").assertIsDisplayed()
            tap("Continue training")
            result("80 kg × 10")
        }
    }

    @Test
    fun lastTrainingActionIncludesChoosingTheNextExerciseAfterASavedSet() {
        val day = ui.activity.application as TrainingDay
        startBench()
        day.now = Instant.parse("2026-03-05T19:10:00Z")
        log("80", "10")
        result("80 kg × 10")
        day.now = Instant.parse("2026-03-05T19:14:00Z")
        addExercise("Squat")
        ui.activityRule.scenario.close()
        day.now = Instant.parse("2026-03-06T08:00:00Z")
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Review end time")
            waitFor("Duration · 14 min")
            tap("Continue training")
            result("80 kg × 10")
            ui.onNodeWithText("Squat").assertIsDisplayed()
        }
    }

    @Test
    fun offlineLibraryKeepsFavoritesFiltersAndVariationHistorySeparate() {
        Settings.Global.putInt(ui.activity.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 1)
        startBench()
        log("65", "5")
        result("65 kg × 5")
        tap("Add exercise")
        fun search(value: String) = ui.onNodeWithText("Search exercises").performTextReplacement(value)
        search("xxxx")
        waitFor("No matching exercises")
        tap("Clear filters")
        tap("Muscle")
        tap("Chest")
        tap("Equipment")
        tap("Machine")
        search("flat press")
        waitFor("Flat machine chest press")
        ui.onNodeWithContentDescription("Favorite Flat machine chest press").performClick()
        tap("Flat machine chest press")
        result("65 kg × 5")
        log("40", "9")
        waitFor("Working · 40 kg × 9 · stack")
        tap("Finish workout")
        waitFor("Workout complete")
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Start workout")
            tap("Add exercise")
            tap("Favorites")
            tap("Flat machine chest press")
            tap("Add exercise")
            search("incline machine chest")
            tap("Incline machine chest press")
            log("35", "8")
            waitFor("Working · 35 kg × 8 · stack")
            tap("Finish workout")
            tap("Home")
            tap("Start workout")
            tap("Add exercise")
            search("flat press")
            waitFor("Previous · 40 kg × 9 · stack")
            ui.onNodeWithText("Previous · 35 kg × 8 · stack").assertDoesNotExist()
            search("incline machine chest")
            waitFor("Previous · 35 kg × 8 · stack")
            ui.onNodeWithText("Previous · 40 kg × 9 · stack").assertDoesNotExist()
        }
    }

    @Test
    fun correctionsKeepIdentityAndRedoOnlyUntilANewEdit() {
        startBench()
        log("60", "8")
        result("60 kg × 8")
        log("70", "7")
        result("70 kg × 7")
        tap("Working · 60 kg × 8")
        tap("Warm-up")
        ui.onNodeWithText("Edit reps").performTextReplacement("6")
        tap("Save changes")
        waitFor("Warm-up · 60 kg × 6")
        tap("Undo")
        result("60 kg × 8")
        tap("Redo")
        waitFor("Warm-up · 60 kg × 6")
        tap("Working · 70 kg × 7")
        tap("Remove set")
        ui.waitUntil(5000) { ui.onAllNodesWithText("Working · 70 kg × 7").fetchSemanticsNodes().isEmpty() }
        tap("Undo")
        result("70 kg × 7")
        tap("Working · 70 kg × 7")
        tap("Drop")
        tap("Save changes")
        waitFor("Drop · 70 kg × 7")
        ui.onNodeWithText("Redo").assertIsNotEnabled()
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Resume workout")
            waitFor("Warm-up · 60 kg × 6")
            waitFor("Drop · 70 kg × 7")
            tap("Finish workout")
            tap("Home")
            waitFor("Bench press · 2 sets")
        }
    }

    @Test
    fun saveFailureKeepsTheDraftAndStaleRowsCannotOverwriteNewResults() {
        startBench()
        log("60", "8")
        result("60 kg × 8")
        tap("Working · 60 kg × 8")
        ui.onNodeWithText("Edit reps").performTextReplacement("5")
        val file = ui.activity.getDatabasePath("training.db")
        val error = "Could not change this set. Retry or reopen the workout."
        android.database.sqlite.SQLiteDatabase.openDatabase(file.path, null, 0).use { db ->
            db.execSQL("CREATE TRIGGER reject BEFORE UPDATE ON CompletedSet BEGIN SELECT RAISE(ABORT, 'disk error'); END")
            tap("Save changes")
            waitFor(error)
            waitFor("5")
            db.execSQL("DROP TRIGGER reject")
            tap("Save changes")
            result("60 kg × 5")
            tap("Working · 60 kg × 5")
            ui.onNodeWithText("Edit reps").performTextReplacement("3")
            db.execSQL("UPDATE CompletedSet SET reps = 9")
            tap("Save changes")
            waitFor(error)
            waitFor("3")
        }
        tap("Cancel")
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Resume workout")
            result("60 kg × 9")
        }
    }

    @Test
    fun singleDumbbellMovementsDoNotDoubleTheLoad() {
        tap("Start workout")
        tap("Add exercise")
        ui.onNodeWithText("Search exercises").performTextReplacement("db scott")
        tap("Dumbbell Scott curl")
        log("15", "8")
        waitFor("Working · 15 kg × 8 · one dumbbell")
    }

    @Test
    fun equipmentUnitsAndVariationOverridesKeepOriginalValuesAfterReopening() {
        tap("Start workout")
        fun choose(query: String, name: String) {
            tap("Add exercise")
            ui.onNodeWithText("Search exercises").performTextReplacement(query)
            tap(name)
            waitFor(name)
        }
        choose("db bench", "Dumbbell bench press")
        log("25", "8")
        waitFor("Working · 25 kg × 8 · each hand · 50 kg combined")
        tap("Load settings")
        tap("Dumbbell in lb")
        tap("Done")
        waitFor("Weight (lb)")
        tap("Load settings")
        tap("This exercise in kg")
        tap("Done")
        waitFor("Weight (kg)")
        choose("db shoulder", "Dumbbell shoulder press")
        ui.onNodeWithText("Weight (lb)").performTextReplacement("30")
        ui.onNodeWithText("Reps").performTextReplacement("6")
        tap("Log set")
        waitFor("Working · 30 lb × 6 · each hand · 60 lb combined")
        choose("flat press", "Flat machine chest press")
        log("35", "9")
        waitFor("Working · 35 kg × 9 · stack")
        choose("plate loaded chest", "Plate-loaded chest press")
        tap("Load settings")
        tap("Per side")
        tap("Done")
        log("25", "7", "Per side (kg)")
        waitFor("Working · 25 kg × 7 · per side · 50 kg combined")
        tap("Load settings")
        tap("Total load")
        tap("Done")
        log("50", "5", "Total (kg)")
        waitFor("Working · 50 kg × 5 · total")
        ui.onNodeWithText("Finish workout").assertIsDisplayed()
        tap("Finish workout")
        waitFor("Workout complete")
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Dumbbell bench press · 5 sets")
            waitFor("Working · 25 kg × 8 · each hand · 50 kg combined")
            waitFor("Working · 30 lb × 6 · each hand · 60 lb combined")
            waitFor("Working · 35 kg × 9 · stack")
            waitFor("Working · 25 kg × 7 · per side · 50 kg combined")
            waitFor("Working · 50 kg × 5 · total")
        }
    }

    @Test
    fun expandingAnEarlierCardKeepsItInView() {
        startBench()
        log("80", "10")
        result("80 kg × 10")
        addExercise("Squat")
        for (reps in 1..16) {
            log("90", reps.toString())
            waitFor("Working · 90 kg × $reps")
        }
        ui.onNodeWithText("Bench press").performScrollTo().performClick()
        waitFor("Weight (kg)")
        ui.onNodeWithText("Bench press").assertIsDisplayed()
    }

    @Test
    fun replayStagesTheLastSequenceBeforeSavingEachType() {
        startBench()
        log("80", "10")
        result("80 kg × 10")
        tap("Finish workout")
        tap("Home")
        startBench()
        log("40", "5")
        result("40 kg × 5")
        tap("Working · 40 kg × 5")
        tap("Warm-up")
        tap("Save changes")
        waitFor("Warm-up · 40 kg × 5")
        tap("Finish workout")
        tap("Home")
        startBench()
        waitFor("Latest workout had no compatible working set")
        waitFor("Last working · 2026-03-05 · 80 kg × 10")
        tap("Plan previous sequence")
        waitFor("Planned 1 of 1 · Warm-up · 40 kg × 5")
        ui.onNodeWithText("Finish workout").assertDoesNotExist()
        tap("Log set")
        waitFor("Warm-up · 40 kg × 5")
        tap("Finish workout")
        tap("Home")
        waitFor("Start workout")
    }

    @Test
    fun datedTargetIsEditableAndFollowsItsOwnCard() {
        startBench()
        log("80", "10")
        result("80 kg × 10")
        log("55", "5")
        result("55 kg × 5")
        tap("Working · 55 kg × 5")
        tap("Drop")
        tap("Save changes")
        waitFor("Drop · 55 kg × 5")
        tap("Finish workout")
        tap("Home")
        startBench()
        waitFor("Last working · 2026-03-05 · 80 kg × 10")
        ui.onNodeWithText("Working · 80 kg × 10").assertDoesNotExist()
        tap("Log set")
        result("80 kg × 10")
        ui.onNodeWithContentDescription("Increase weight").performClick()
        waitFor("82.5")
        ui.onNodeWithText("Reps").performTouchInput { swipeRight() }
        ui.onNodeWithText("Reps").assertTextContains("11")
        tap("Bench press")
        ui.onNodeWithText("Log set").assertDoesNotExist()
        addExercise("Squat")
        tap("Bench press")
        waitFor("82.5")
        waitFor("11")
        tap("Log set")
        waitFor("Working · 82.5 kg × 11")
        waitFor("2 sets · 21 reps")
        tap("Working · 80 kg × 10")
        ui.onNodeWithText("Edit reps").performTextReplacement("8")
        tap("Save changes")
        waitFor("2 sets · 19 reps")
        tap("Finish workout")
        tap("Home")
        waitFor("Bench press · 2 sets")
    }

    @Test
    fun appearanceSurvivesReopeningAndRepeatedLogging() {
        tap("Appearance")
        tap("Violet")
        tap("Reduce motion")
        tap("High contrast")
        tap("Done")
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Appearance")
            ui.onNodeWithText("Violet").assertIsSelected()
            ui.onNodeWithText("Reduce motion").assertIsSelected()
            ui.onNodeWithText("High contrast").assertIsSelected()
            tap("Done")
            startBench()
            log("80", "8")
            result("80 kg × 8")
            log("85", "6")
            result("85 kg × 6")
            tap("Finish workout")
            waitFor("Workout complete")
        }
    }

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test
    fun largerTextAllowsAdjustmentsAndOneTapLogging() {
        org.robolectric.RuntimeEnvironment.setFontScale(1.35f)
        ui.activityRule.scenario.recreate()
        waitFor("Start workout")
        startBench()
        log("85", "8")
        waitFor("Working · 85 kg × 8")
        ui.onNodeWithContentDescription("Increase weight").performClick()
        waitFor("87.5")
        tap("Log set")
        waitFor("Working · 87.5 kg × 8")
        tap("Finish workout")
        waitFor("Workout complete")
    }

    @Test
    fun barSetupOffersRealizableTotalsWithoutChangingTheEnteredLoad() {
        startBench()
        tap("Load settings")
        ui.onNodeWithText("Bar weight (kg)").performTextReplacement("20")
        tap("Done")
        fun weight(value: String) = ui.onNodeWithText("Weight (kg)").performTextReplacement(value)
        weight("85")
        waitFor("32.5 kg per side · 20 + 10 + 2.5")
        weight("83")
        waitFor("82.5 kg · nearest")
        waitFor("85 kg")
        ui.onNodeWithText("Reps").performTextReplacement("6")
        tap("Log set")
        result("83 kg × 6")
        tap("85 kg")
        waitFor("32.5 kg per side · 20 + 10 + 2.5")
        weight("12")
        waitFor("20 kg · nearest")
        ui.onNodeWithText("17.5 kg").assertDoesNotExist()
        tap("20 kg · nearest")
        waitFor("Bar only · 20 kg")
        repeat(4) { ui.onNodeWithContentDescription("Increase weight").performClick() }
        waitFor("5 kg per side · 5")
        ui.onNodeWithContentDescription("Decrease weight").performClick()
        waitFor("3.75 kg per side · 2.5 + 1.25")
        tap("Load settings")
        ui.onNodeWithText("Bar weight (kg)").performTextReplacement("15")
        tap("Done")
        waitFor("6.25 kg per side · 5 + 1.25")
    }

    @Test
    fun reducedMotionShowsTheSelectedEquipmentAndUpdatedValue() {
        tap("Appearance")
        tap("Reduce motion")
        tap("Done")
        startBench()
        ui.onNodeWithText("Weight (kg)").performTextReplacement("80")
        ui.onNodeWithContentDescription("Barbell · 80 kg · still").assertIsDisplayed()
        tap("Add exercise")
        ui.onNodeWithText("Search exercises").performTextReplacement("hammer curl")
        tap("Dumbbell hammer curl")
        ui.onNodeWithText("Weight (kg)").performTextReplacement("25")
        ui.onNodeWithContentDescription("Dumbbell · 25 kg · still").assertIsDisplayed()
        ui.onNodeWithContentDescription("Increase weight").performClick()
        ui.onNodeWithContentDescription("Dumbbell · 26 kg · still").assertIsDisplayed()
        tap("Add exercise")
        ui.onNodeWithText("Search exercises").performTextReplacement("leg extension")
        tap("Leg extension")
        ui.onNodeWithText("Weight (kg)").performTextReplacement("55")
        ui.onNodeWithContentDescription("Machine · 55 kg · still").assertIsDisplayed()
    }

    @Test
    fun plateMachineDrawingUsesPerSideLoadForEitherConvention() {
        tap("Start workout")
        tap("Add exercise")
        ui.onNodeWithText("Search exercises").performTextReplacement("plate loaded chest")
        tap("Plate-loaded chest press")
        ui.onNodeWithText("Total (kg)").performTextReplacement("60")
        ui.onNodeWithContentDescription("Plate machine · 30 kg per side", substring = true).assertExists()
        tap("Load settings")
        tap("Per side")
        tap("Done")
        ui.onNodeWithText("Per side (kg)").performTextReplacement("45")
        ui.onNodeWithContentDescription("Plate machine · 45 kg per side", substring = true).assertExists()
    }

    @Test
    fun hybridCardShowsLargeEquipmentWithIndependentWeightAndRepControls() {
        startBench()
        val illustration = ui.onNodeWithContentDescription("Barbell · 0 kg", substring = true)
        val bounds = illustration.fetchSemanticsNode().boundsInRoot
        assertTrue("Equipment should span most of the workout card", bounds.width >= 290 && bounds.height >= 115)
        ui.onNodeWithText("Target · Bench press").assertDoesNotExist()
        ui.onNodeWithText("Weight (kg)").performTextReplacement("80")
        ui.onNodeWithContentDescription("Increase weight").performClick()
        ui.onNodeWithContentDescription("Increase reps").performClick()
        ui.onNodeWithContentDescription("Increase reps").performClick()
        ui.onNodeWithContentDescription("Decrease reps").performClick()
        tap("Log set")
        result("82.5 kg × 1")
    }

    @Test
    @Config(qualifiers = "w340dp-h780dp")
    fun narrowCardsPutRepsBelowTheLoadAndStillSave() {
        startBench()
        val load = ui.onNodeWithText("Weight (kg)").fetchSemanticsNode().boundsInRoot
        val reps = ui.onNodeWithText("Reps").fetchSemanticsNode().boundsInRoot
        assertTrue(reps.top >= load.bottom)
        log("102.5", "10")
        result("102.5 kg × 10")
    }

    @Test
    fun fullSetTableHasNumbersAndVoiceRemainsVisibleWhenScrolled() {
        startBench()
        for (i in 1..8) {
            log("85", i.toString())
            waitFor("Working · 85 kg × $i")
        }
        tap("All sets")
        waitFor("Set 8")
        ui.onNodeWithText("Bench press").performScrollTo()
        ui.onNodeWithText("Speak a set").assertIsDisplayed()
        ui.onNodeWithText("Set 8").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun declinedMergeKeepsBothHistoriesAndConfirmedMergeMovesEachSetOnce() {
        fun find(text: String) {
            ui.onNodeWithText("Search exercises").performTextReplacement(text)
        }
        fun create(name: String, alias: String, kg: String) {
            tap("Start workout")
            tap("Add exercise")
            find(name)
            tap("Create exercise")
            if (kg == "55") waitFor("Similar exercises")
            tap("Machine")
            ui.onNodeWithText("Aliases").performTextReplacement(alias)
            tap("Create and add")
            waitFor("Weight (kg)")
            waitFor(name)
            log(kg, "10")
            waitFor("Working · $kg kg × 10 · stack")
            tap("Finish workout")
            tap("Home")
        }
        create("North pullover", "navy pull", "50")
        create("North pullover II", "silver pull", "55")
        tap("Start workout")
        tap("Add exercise")
        fun merge() {
            find("silver pull")
            waitFor("North pullover II")
            ui.onNodeWithContentDescription("Edit North pullover II").performClick()
            tap("Merge into another exercise")
            tap("North pullover")
        }
        merge()
        tap("Keep separate")
        waitFor("Previous · 55 kg × 10 · stack")
        ui.onNodeWithText("Previous · 50 kg × 10 · stack").assertDoesNotExist()
        find("navy pull")
        waitFor("Previous · 50 kg × 10 · stack")
        ui.onNodeWithText("Previous · 55 kg × 10 · stack").assertDoesNotExist()
        merge()
        tap("Confirm merge")
        waitFor("Search exercises")
        waitFor("Previous · 50 kg × 10 · stack")
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Start workout")
            ui.onAllNodesWithText("North pullover · 1 set").assertCountEquals(2)
            tap("Start workout")
            tap("Add exercise")
            for (query in listOf("navy pull", "silver pull", "North pullover II")) {
                find(query)
                waitFor("North pullover")
                ui.onNodeWithContentDescription("Edit North pullover II").assertDoesNotExist()
                ui.onAllNodesWithText("Previous · 50 kg × 10 · stack").assertCountEquals(1)
                ui.onAllNodesWithText("Previous · 55 kg × 10 · stack").assertCountEquals(1)
            }
        }
    }

    @Test
    fun versionThreeWorkoutSurvivesInstallingTheCustomLibrary() {
        startBench()
        log("82.5", "8")
        result("82.5 kg × 8")
        val file = ui.activity.getDatabasePath("training.db")
        ui.activityRule.scenario.close()
        // Only the private test fixture. Remove the tables introduced in v4 and v5.
        android.database.sqlite.SQLiteDatabase.openDatabase(file.path, null, 0).use { db ->
            db.execSQL("DROP TABLE Routine")
            db.execSQL("DROP TABLE PlannedExercise")
            db.execSQL("DROP TABLE Pairing")
            db.execSQL("DROP TABLE RestTimer")
            db.execSQL("DROP TABLE PinnedSetting")
            db.execSQL("DROP TABLE WorkoutNote")
            db.execSQL("DROP TABLE CustomExercise")
            db.execSQL("UPDATE room_master_table SET identity_hash='846fbf62e61685375e38dda8f47d8372' WHERE id=42")
            db.version = 3
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            tap("Resume workout")
            result("82.5 kg × 8")
            tap("Add exercise")
            tap("Create exercise")
            ui.onNodeWithText("Exercise name").performTextReplacement("Hotel pulldown")
            tap("Cable")
            tap("Create and add")
            waitFor("Hotel pulldown")
            waitFor("Weight (kg)")
            log("35", "9")
            waitFor("Working · 35 kg × 9 · stack")
            tap("Finish workout")
            tap("Home")
            waitFor("Bench press · 2 sets")
        }
    }

    @Test
    fun similarExercisesShowTheClosestCustomVariationBeforeGenericMatches() {
        tap("Start workout")
        tap("Add exercise")
        ui.onNodeWithText("Search exercises").performTextReplacement("North chest press")
        tap("Create exercise")
        tap("Barbell")
        tap("Create and add")
        waitFor("North chest press")
        tap("Add exercise")
        ui.onNodeWithText("Search exercises").performTextReplacement("North chest press II")
        tap("Create exercise")
        waitFor("Use North chest press · Barbell")
    }

    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    @Test
    fun selectorPinStaysHorizontalAndMovesDownTheStackWithMoreWeight() {
        tap("Start workout")
        fun pin(kind: String, load: String): Int {
            ui.onNodeWithText("Weight (kg)").performTextReplacement(load)
            ui.mainClock.advanceTimeBy(600)
            val bounds = ui.onNodeWithContentDescription("$kind · $load kg", substring = true)
                .fetchSemanticsNode().boundsInWindow
            val selector = android.graphics.Rect()
            ui.runOnIdle {
                val view = ui.activity.window.decorView
                val image = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(image))
                for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
                    for (x in bounds.left.toInt() until bounds.right.toInt()) {
                        val rgb = image.getPixel(x, y)
                        // Find the high-visibility amber selector against the blue steel.
                        if (android.graphics.Color.red(rgb) > 210 && android.graphics.Color.blue(rgb) < 120) {
                            selector.union(x, y, x + 1, y + 1)
                        }
                    }
                }
                image.recycle()
            }
            assertTrue("$kind should have a clearly visible horizontal pin, got $selector",
                selector.width() >= 24 && selector.width() > selector.height() * 2)
            return selector.centerY()
        }
        for ((name, kind) in listOf("Incline machine chest press" to "Machine", "Face pull" to "Cable")) {
            tap("Add exercise")
            ui.onNodeWithText("Search exercises").performTextReplacement(name.lowercase())
            tap(name)
            waitFor(name)
            val light = pin(kind, "15")
            val heavy = pin(kind, "62.5")
            assertTrue("A heavier stack selects a lower plate", heavy > light)
            assertTrue("Reducing the load returns to the original row", pin(kind, "15") == light)
        }
    }

    @Test
    fun liveRestUsesDeadlineThroughUndoAndRestart() {
        val day = ui.activity.application as TrainingDay
        startBench()
        tap("Rest")
        tap("60 s")
        tap("Done")
        log("80","8")
        waitFor("Rest · 1:00")
        tap("Undo")
        waitFor("Rest")
        tap("Redo")
        waitFor("Rest · 1:00")
        tap("Rest · 1:00")
        tap("+30 s")
        waitFor("Rest · 1:30")
        day.now = day.now.plusSeconds(40)
        ui.activityRule.scenario.close()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { (it.application as TrainingDay).now = day.now }
            tap("Resume workout")
            waitFor("Rest · 0:50")
            scenario.onActivity { (it.application as TrainingDay).now = day.now.plusSeconds(60) }
            ui.mainClock.advanceTimeBy(1100)
            waitFor("Rest complete")
            tap("Rest complete")
            tap("Skip rest")
            waitFor("Rest")
        }
    }

    @Test
    fun savedRoutineStartsWithIndependentTargetsAndKeepsSkippedRows() {
        startBench()
        log("85","7")
        result("85 kg × 7")
        tap("Finish workout")
        tap("Save routine")
        ui.onNodeWithText("Routine name").performTextReplacement("Push")
        tap("Add target")
        tap("Save routine")
        tap("Home")
        tap("Start Push")
        waitFor("Planned 1 of 2 · Working · 85 kg × 7")
        waitFor("Use previous · 85 kg")
        log("90","6")
        result("90 kg × 6")
        tap("Finish workout")
        tap("Skip and finish")
        waitFor("1 skipped")
        tap("Home")
        tap("Start Push")
        waitFor("Planned 1 of 2 · Working · 85 kg × 7")
        tap("Use previous · 90 kg")
        tap("Log set")
        result("90 kg × 7")
        waitFor("Planned 2 of 2 · Working · 85 kg × 7")
    }

    @Test
    fun livePlanChangesLeaveTheNamedRoutineAndSavedResultsUntouched() {
        tap("Build routine")
        ui.onNodeWithText("Routine name").performTextReplacement("Lower")
        tap("Add movement")
        tap("Bench press")
        ui.onNodeWithText("Target 1 (kg)").performTextReplacement("50")
        tap("Working")
        tap("Add movement")
        tap("Squat")
        ui.onAllNodesWithText("Target 1 (kg)")[1].performTextReplacement("70")
        tap("Save routine")
        tap("Start Lower")
        waitFor("Planned 1 of 1 · Warm-up · 50 kg × 8")
        tap("Edit workout")
        tap("Move Squat up")
        waitFor("Move Bench press up")
        tap("Replace Squat")
        tap("Deadlift")
        waitFor("Replace Deadlift")
        tap("Skip Bench press")
        waitFor("Restore Bench press")
        tap("Done")
        waitFor("Deadlift")
        log("95", "5")
        result("95 kg × 5")
        tap("Finish workout")
        waitFor("1 skipped")
        tap("Replay workout")
        waitFor("Planned 1 of 1 · Working · 95 kg × 5")
        ui.onNodeWithText("Bench press").assertDoesNotExist()
        tap("Log set")
        result("95 kg × 5")
        tap("Finish workout")
        tap("Home")
        tap("Start Lower")
        waitFor("Planned 1 of 1 · Warm-up · 50 kg × 8")
        waitFor("Squat")
    }

    @Test
    fun regressionSkippedRestStaysSkippedAfterUndoingCorrection() {
        startBench()
        log("60","8")
        tap("Working · 60 kg × 8")
        ui.onNodeWithText("Edit reps").performTextReplacement("6")
        tap("Save changes")
        waitFor("Working · 60 kg × 6")
        tap("Rest · 1:30")
        tap("Skip rest")
        waitFor("Rest")
        tap("Undo")
        waitFor("Working · 60 kg × 8")
        waitFor("Rest")
    }

    @Test
    fun regressionEmptySkippedPlanCanBeDiscarded() {
        startBench()
        tap("Edit workout")
        tap("Skip Bench press")
        waitFor("Restore Bench press")
        tap("Done")
        tap("Review plan")
        tap("Discard empty workout")
        waitFor("Start workout")
    }

    @Test
    fun updatingRoutineRequiresConfirmationAndPreservesSavedWorkout() {
        startBench()
        log("60","8")
        result("60 kg × 8")
        tap("Finish workout")
        tap("Save routine")
        ui.onNodeWithText("Routine name").performTextReplacement("Push")
        tap("Save routine")
        tap("Home")
        tap("Edit")
        ui.onNodeWithText("Target 1 (kg)").performTextReplacement("75")
        tap("Save routine")
        waitFor("Replace Push?")
        tap("Update routine")
        tap("Bench press · 1 set")
        result("60 kg × 8")
        tap("Home")
        tap("Start Push")
        waitFor("Planned 1 of 1 · Working · 75 kg × 8")
    }
}
