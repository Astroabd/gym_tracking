package com.astroabd.gymtracking

import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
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
        tap("Add exercise")
        tap("Squat")
        ui.onNodeWithText("Squat").assertIsDisplayed()
        result("80 kg × 10")
    }

    private fun tap(text: String) = ui.onNodeWithText(text).performClick()

    private fun startBench() {
        tap("Start workout")
        tap("Add exercise")
        tap("Bench press")
    }

    private fun log(weight: String, reps: String) {
        ui.onNodeWithText("Weight (kg)").performTextReplacement(weight)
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
        tap("Add exercise")
        tap("Squat")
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
        tap("Add exercise")
        tap("Squat")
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
        tap("Add exercise")
        tap("Squat")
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
        tap("Add exercise")
        tap("Squat")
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
}
