package com.astroabd.gymtracking

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import android.content.pm.PackageManager
import androidx.test.core.app.ActivityScenario
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertTrue
import android.Manifest
import android.os.Bundle
import android.speech.SpeechRecognizer
import android.speech.RecognitionSupport
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSpeechRecognizer
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class VoiceFlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun visible(text: String) {
        ui.waitUntil(5_000) { ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(text).assertIsDisplayed()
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
        ui.onNodeWithText("Weight (kg)").performTextReplacement("80")
        ui.onNodeWithText("Reps").performTextReplacement("10")
        tap("Log set")
        visible("Working · 80 kg × 10")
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

    private fun listen(): ShadowSpeechRecognizer {
        val mic = requestVoice()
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
        ui.onNodeWithText("Weight (kg)").performTextReplacement("80")
        ui.onNodeWithText("Reps").performTextReplacement("10")
        tap("Log set")
        visible("Working · 80 kg × 10")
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
}
