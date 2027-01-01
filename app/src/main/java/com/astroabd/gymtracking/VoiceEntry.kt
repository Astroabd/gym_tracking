package com.astroabd.gymtracking

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect

@ChecksSdkIntAtLeast(api = 33)
internal fun canCheckSpeech(context: Context): Boolean =
    Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

@Composable
fun VoiceEntry(active: Session, model: WorkoutViewModel) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("speech", Context.MODE_PRIVATE) }
    var settings by remember { mutableStateOf(false) }
    val review = active.voiceDraft
    active.change?.let { change ->
        AlertDialog(
            onDismissRequest = model::cancelChange,
            title = { Text(change.prompt) },
            text = { active.error?.let { Text(it, color = MaterialTheme.colorScheme.error) } },
            confirmButton = {
                TextButton(model::confirmChange, enabled = !active.saving) { Text("Apply change") }
            },
            dismissButton = { TextButton(model::cancelChange) { Text("Cancel") } },
        )
    }
    var message by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var stop by remember { mutableStateOf<(() -> Unit)?>(null) }
    var deadline by remember { mutableLongStateOf(0L) }
    var requestedSession by remember { mutableStateOf(false) }
    fun cancel() {
        deadline = 0L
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
        if (!canCheckSpeech(context)) {
            cancel()
            message = UNAVAILABLE
            return
        }
        message = null
        val speech = OfflineSpeech(context, { status = it }, {
            cancel()
            message = it
        }, onSilence = if (deadline == 0L) null else ({
            status = "Waiting for speech…"
            stop = null
        })) { words, score ->
            stop = null
            status = null
            if (deadline != 0L && android.os.SystemClock.elapsedRealtime() >= deadline) {
                cancel()
                return@OfflineSpeech
            }
            val startedOn = active.selected
            val active = model.session.value ?: return@OfflineSpeech
            val selected = active.selected.takeIf { it == startedOn }
            val batch = words.firstOrNull()?.let { spokenBatch(it, selected, model.library) }
            val readings = words.firstOrNull()?.let { parseSets(it, selected, model.library) }.orEmpty()
            val set = readings.firstOrNull()
            val unknown = if (set == null) words.firstOrNull()?.let { unfamiliarSet(it, model.library) } else null
            val recall = words.firstOrNull()?.let { historyRequest(it, model.library) }
            val repeat = words.firstOrNull()?.let { repeatRequest(it, model.library) }
            val clear = active.selected == startedOn && !prefs.getBoolean("review", false) &&
                (score == null || score < 0f || score >= 0.7f) && words.distinct().size == 1
            when {
                active.finishReview -> when (searchKey(words.firstOrNull().orEmpty())) {
                    "continue workout" -> model.reviewPending(false)
                    "skip and finish" -> if (clear && active.sets.isNotEmpty()) model.resolveFinish(false)
                        else message = "Tap to confirm skipping."
                    "complete all and finish" -> if (clear) model.resolveFinish(true)
                        else message = "Tap to confirm completion."
                    else -> message = "Say continue workout, skip and finish, or complete all and finish."
                }
                words.firstOrNull()?.lowercase()?.trimEnd('.', '!') in listOf("start rest", "extend rest", "skip rest", "check rest") -> {
                    val action = words.first().lowercase().substringBefore(' ')
                    if (action == "check") message = active.deadline?.let {
                        remaining(it, model.now()).replace("Rest ·", "Remaining ·")
                    } ?: "No active rest"
                    else model.rest(action)
                }
                words.firstOrNull()?.let { Regex("^(pair |superset |separate exercises)").containsMatchIn(it.lowercase()) } == true ->
                    message = model.pairCommand(active, words.first())
                searchKey(words.firstOrNull().orEmpty()) in listOf("finish workout", "review unfinished sets", "review remaining sets") -> {
                    if (active.pending.isNotEmpty()) model.reviewPending(true)
                    else if (searchKey(words.first()) == "finish workout" && clear) model.finish()
                    else message = "No unfinished sets."
                }
                searchKey(words.firstOrNull().orEmpty()).endsWith("previous sequence") -> {
                    val key = searchKey(words.first()).removePrefix("plan ").removePrefix("replay ")
                        .removeSuffix("previous sequence").trim()
                    val name = if (key.isEmpty()) selected else model.library.spoken.firstOrNull { it.first == key }?.second
                    if (name == null) message = "Which exercise?" else model.sequence(active, name)
                }
                batch != null -> model.recordBatch(active, batch.rows, review = !clear || batch.ambiguous)
                set == null && active.selected != startedOn && (repeat?.exercise == null && repeat != null ||
                    recall?.name == null && recall != null || words.firstOrNull()?.startsWith("actually", true) == true) ->
                    message = "Exercise changed. Say the exercise name or try again."
                set == null && model.voiceEdit(active, words.firstOrNull().orEmpty().lowercase().trim().trimEnd('.', '!'), !clear) -> Unit
                set == null && recall != null -> model.recall(active, recall)
                set == null && repeat != null -> message = model.repeatSet(active, repeat, !clear)
                unknown != null -> model.receiveSpeech(active, unknown, review = true)
                set == null -> message = if (words.firstOrNull()?.let { text ->
                    model.library.items.any { text.startsWith(it.name, ignoreCase = true) }
                } == true) {
                    "Which weight and rep count? Say one set again or enter it by touch."
                } else {
                    "Name one exercise, weight in kilos and reps. Try “Bench press, eighty kilos for ten.”"
                }
                else -> model.receiveSpeech(
                    active, set, prefs.getBoolean("review", false) || readings.size > 1 ||
                        set.needsReview(words.drop(1), score, selected, model.library),
                )
            }
        }
        stop = speech::close
        speech.start(prefs.getInt("timeout", 15))
    }
    fun start(multiple: Boolean) {
        if (multiple) deadline = android.os.SystemClock.elapsedRealtime() + prefs.getInt("timeout", 15) * 1000L
        else begin()
    }
    DisposableEffect(deadline) {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        if (deadline != 0L) handler.postDelayed({ cancel() }, deadline - android.os.SystemClock.elapsedRealtime())
        onDispose { handler.removeCallbacksAndMessages(null) }
    }
    val paused = active.change != null || review != null || active.voiceBatch.isNotEmpty()
    LaunchedEffect(deadline, status, active.saving, paused) {
        if (deadline == 0L) return@LaunchedEffect
        if (deadline <= android.os.SystemClock.elapsedRealtime()) cancel()
        else if (paused) return@LaunchedEffect
        else if (!active.saving && stop == null) {
            if (status != null) kotlinx.coroutines.delay(250L)
            if (deadline > android.os.SystemClock.elapsedRealtime()) begin() else cancel()
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (awaitingPermission) {
            awaitingPermission = false
            if (allowed) start(requestedSession) else message = MIC_DENIED
        }
    }
    fun request(multiple: Boolean) {
        if (!canCheckSpeech(context)) message = UNAVAILABLE
        else if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            start(multiple)
        } else {
            requestedSession = multiple
            awaitingPermission = true
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    if (deadline != 0L) {
        Row(Modifier.fillMaxWidth().glass().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (paused) "Voice session paused" else status ?: "Voice session active", Modifier.weight(1f), color = MaterialTheme.colorScheme.primary)
            Button(::cancel) { Text("Stop session") }
        }
        if (!paused) {
            active.historyHint?.let { Text(it) }
            message?.let { Text(it) }
            return
        }
    }
    fun discard() {
        cancel()
        model.discardVoice()
    }
    if (paused) BackHandler { discard() }
    if (active.voiceBatch.isNotEmpty()) {
        BatchReview(active, model, ::discard)
        return
    }
    if (review != null) {
        if (!model.library.contains(review.exercise)) {
            MatchExercise(active, model, ::discard)
        } else Column(Modifier.verticalScroll(rememberScrollState())) {
            active.historyHint?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            review.source?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
            ReviewSet(review.copy(unit = review.unit ?: model.loads.forExercise(review.exercise).unit),
                !active.saving, ::discard, model::confirmVoice)
            if (active.sets.isNotEmpty()) ReminderInterval(active, model)
            active.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        return
    }
    if (active.change != null) return
    Row(
        Modifier.fillMaxWidth().glass().padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalButton(
            onClick = { request(false) },
            enabled = !active.saving && stop == null,
            modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        ) {
            Icon(painterResource(R.drawable.ic_microphone), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Speak a set")
        }
        TextButton(onClick = { settings = true }, enabled = !active.saving) { Text("Voice settings") }
    }
    if (settings) VoiceSettings(prefs, { settings = false; request(true) }) { settings = false }
    status?.let { label ->
        AlertDialog(
            onDismissRequest = ::cancel,
            title = { Text(label) },
            text = { Text(if (active.finishReview) "Say “Continue workout”, “Skip and finish” or “Complete all and finish”." else "Say “Bench 80 for 10” or, with an exercise selected, “80 by 10”.") },
            confirmButton = { TextButton(onClick = ::cancel) { Text("Cancel listening") } },
        )
    }
    active.historyHint?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    message?.let { Text(it, color = MaterialTheme.colorScheme.onSurface) }
}

@Composable
fun ReviewSet(set: SetDraft, enabled: Boolean, onDiscard: () -> Unit, onSave: (SetDraft) -> Unit) {
    var weight by rememberSaveable(set.weight) { mutableStateOf(set.weight) }
    var reps by rememberSaveable(set.reps) { mutableStateOf(set.reps) }
    Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Review voice set", style = MaterialTheme.typography.titleLarge)
            Text(set.exercise, color = MaterialTheme.colorScheme.primary)
            Text(set.type)
            OutlinedTextField(
                weight, { weight = it }, singleLine = true, label = { Text("Voice weight (${set.unit})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            OutlinedTextField(
                reps, { reps = it }, singleLine = true, label = { Text("Voice reps") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(enabled = enabled, onClick = onDiscard) { Text("Discard") }
                Button(
                    onClick = { onSave(set.copy(weight = weight, reps = reps)) },
                    enabled = enabled && validatedSet(weight, reps) != null,
                ) { Text("Save set") }
            }
        }
    }
}

@Composable
private fun VoiceSettings(prefs: SharedPreferences, session: () -> Unit, close: () -> Unit) {
    var alwaysReview by remember { mutableStateOf(prefs.getBoolean("review", false)) }
    var limit by remember { mutableStateOf(prefs.getInt("timeout", 15)) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Voice settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    Modifier.fillMaxWidth().toggleable(alwaysReview, role = Role.Switch) {
                        alwaysReview = it
                        prefs.edit { putBoolean("review", alwaysReview) }
                    },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Always review", Modifier.weight(1f))
                    Switch(checked = alwaysReview, onCheckedChange = null)
                }
                Text("When off, clear sets save immediately. Uncertain numbers still need confirmation.")
                Text("Listening limit")
                Button(session) { Text("Start voice session") }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(10, 15, 30).forEach { seconds ->
                        FilterChip(
                            selected = limit == seconds,
                            onClick = {
                                limit = seconds
                                prefs.edit { putInt("timeout", seconds) }
                            },
                            label = { Text("$seconds s") },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Done") } },
    )
}
