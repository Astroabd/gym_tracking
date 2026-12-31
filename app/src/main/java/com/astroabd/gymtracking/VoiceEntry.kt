package com.astroabd.gymtracking

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.launch
import android.content.Context
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.painterResource
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.speech.SpeechRecognizer
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun VoiceEntry(active: Session, model: WorkoutViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("speech", Context.MODE_PRIVATE) }
    var alwaysReview by remember { mutableStateOf(prefs.getBoolean("review", false)) }
    var limit by remember { mutableStateOf(prefs.getInt("timeout", 15)) }
    var settings by remember { mutableStateOf(false) }
    var review by remember(active) { mutableStateOf<SpokenSet?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var stop by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun cancel() {
        stop?.invoke()
        stop = null
        status = null
    }
    LifecycleResumeEffect(Unit) {
        onPauseOrDispose { cancel() }
    }
    var awaitingPermission by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) { onStopOrDispose { awaitingPermission = false } }

    fun begin() {
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            message = UNAVAILABLE
            return
        }
        message = null
        val speech = OfflineSpeech(context, { status = it }, {
            cancel()
            message = it
        }) { words, score ->
            cancel()
            val set = words.firstOrNull()?.let(::parseSet)
            when {
                set == null -> message = if (words.firstOrNull()?.let { text ->
                    exerciseChoices.any { text.startsWith(it, ignoreCase = true) }
                } == true) {
                    "Which weight and rep count? Say one set again or enter it by touch."
                } else {
                    "Name one exercise, weight in kilos and reps. Try “Bench press, eighty kilos for ten.”"
                }
                alwaysReview || (score != null && score >= 0f && score < 0.7f) ||
                    words.drop(1).any { parseSet(it) != set } -> review = set
                else -> scope.launch {
                    val unusual = model.isUnusual(set)
                    if (model.session.value === active) {
                        if (unusual) review = set else model.recordSpoken(active, set)
                    }
                }
            }
        }
        stop = speech::close
        speech.start(limit)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (awaitingPermission) {
            awaitingPermission = false
            if (allowed) begin() else message = MIC_DENIED
        }
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = {
            when {
                Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context) ->
                    message = UNAVAILABLE
                context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED ->
                    begin()
                else -> {
                    awaitingPermission = true
                    permission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        },
        enabled = !active.saving && stop == null && review == null,
            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        ) {
            Icon(painterResource(R.drawable.ic_microphone), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Speak a set")
        }
        TextButton(onClick = { settings = true }) { Text("Voice settings") }
    }
    if (settings) {
        AlertDialog(
            onDismissRequest = { settings = false },
            title = { Text("Voice settings") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        Modifier.fillMaxWidth().toggleable(alwaysReview, role = Role.Switch) {
                            alwaysReview = it
                            prefs.edit().putBoolean("review", it).apply()
                        },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Always review", Modifier.weight(1f))
                        Switch(checked = alwaysReview, onCheckedChange = null)
                    }
                    Text("When off, clear sets save immediately. Uncertain numbers still need confirmation.")
                    Text("Listening limit")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(10, 15, 30).forEach { seconds ->
                            FilterChip(
                                selected = limit == seconds,
                                onClick = {
                                    limit = seconds
                                    prefs.edit().putInt("timeout", seconds).apply()
                                },
                                label = { Text("$seconds s") },
                            )
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { settings = false }) { Text("Done") } },
        )
    }
    status?.let { label ->
        AlertDialog(
            onDismissRequest = ::cancel,
            title = { Text(label) },
            text = { Text("Say “Bench press, eighty kilos for ten.”") },
            confirmButton = { TextButton(onClick = ::cancel) { Text("Cancel listening") } },
        )
    }
    review?.let { set ->
        ReviewSet(set, onDiscard = { review = null }) { corrected ->
            review = null
            model.recordSpoken(active, corrected)
        }
    }
    message?.let { Text(it, color = MaterialTheme.colorScheme.onSurface) }
}

@Composable
private fun ReviewSet(set: SpokenSet, onDiscard: () -> Unit, onSave: (SpokenSet) -> Unit) {
    var weight by remember { mutableStateOf(set.weight) }
    var reps by remember { mutableStateOf(set.reps) }
    Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Review voice set", style = MaterialTheme.typography.titleLarge)
            Text(set.exercise, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(
                weight, { weight = it }, singleLine = true, label = { Text("Voice weight (kg)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                reps, { reps = it }, singleLine = true, label = { Text("Voice reps") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onDiscard) { Text("Discard") }
                Button(
                    onClick = { onSave(set.copy(weight = weight, reps = reps)) },
                    enabled = weight.matches(Regex("""[0-9]+([.,][0-9]+)?""")) && (reps.toIntOrNull() ?: 0) > 0,
                ) { Text("Save set") }
            }
        }
    }
}
