package com.astroabd.gymtracking

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.room.withTransaction
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class VoiceChange(
    val prompt: String, val row: CompletedSet? = null, val count: Int? = null, val redo: Boolean = false,
)

data class WorkoutRows(val exercises: List<String>, val sets: List<CompletedSet>, val notes: Map<String, String>, val deadline: Long?, val plan: List<PlannedExercise>)

data class Session(
    val workout: Workout,
    val notes: Map<String, String> = emptyMap(),
    val deadline: Long? = null,
    val pairing: Pairing? = null,
    val plan: List<PlannedExercise> = emptyList(),
    val finishReview: Boolean = false,
    val requestedEnd: Long? = null,
    val selection: Int? = null,
    val change: VoiceChange? = null,
    val editing: CompletedSet? = null,
    val undo: List<WorkoutRows> = emptyList(),
    val redo: List<WorkoutRows> = emptyList(),
    val historyHint: String? = null,
    val voiceBatch: List<SetDraft> = emptyList(),
    val voiceDraft: SetDraft? = null,
    val needsLoad: Boolean = false,
    val reviewing: Boolean = false,
    val continuedAt: Long? = null,
    val exercises: List<String> = emptyList(),
    val sets: List<CompletedSet> = emptyList(),
    val saving: Boolean = false,
    val error: String? = null,
) {
    val position get() = selection ?: exercises.lastIndex
    val selected get() = exercises.getOrNull(position)
    val rows get() = WorkoutRows(exercises, sets, notes, deadline, plan)
    val persisted get() = sets.isNotEmpty() || notes.isNotEmpty() || plan.isNotEmpty() || pairing != null || deadline != null
    fun actualTargets(index: Int) = sets.filter { it.exercisePosition == index }.map { it.target() }
    fun changedFrom(before: Session) = copy(undo = before.undo + before.rows, redo = emptyList())

    val occurrences get() = exercises.mapIndexed { index, name ->
        ExerciseOccurrence(workout.id, index, name)
    }
}

class WorkoutViewModel(private val app: WorkoutApplication) : ViewModel() {
    private val database = Room.databaseBuilder(app, WorkoutDatabase::class.java, "training.db").build()
    private val log = database.log()
    private val current = MutableStateFlow<Session?>(null)
    val session = current.asStateFlow()

    val routines = log.routines()
    fun saveRoutine(row: Routine, done: (Boolean) -> Unit) {
        viewModelScope.launch {
            try {
                log.saveRoutine(row)
                done(true)
            } catch (_: SQLiteException) { done(false) }
        }
    }

    val workouts = log.history()
    val previous = log.previous()
    fun prior(name: String) = log.previous(name)

    var pins by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var library by mutableStateOf(ExerciseIndex(emptyList()))
        private set
    var libraryReady by mutableStateOf(false)
        private set
    var libraryError by mutableStateOf(false)
        private set
    val loads = LoadPreferences(app) { library.named(it) }

    init { loadLibrary() }

    fun loadLibrary() {
        libraryError = false
        viewModelScope.launch {
            try {
                library = ExerciseIndex(log.customExercises())
                pins = log.settings().associate { it.name to it.body }
                libraryReady = true
            } catch (_: SQLiteException) {
                libraryError = true
            }
        }
    }

    fun saveExercise(draft: CustomExercise, creating: Boolean, done: () -> Unit) {
        val active = current.value ?: return
        if (active.saving || active.needsLoad || active.workout.finishedAt != null) return
        if (library.conflict(draft, creating) != null || draft.equipment.isEmpty()) return
        val next = if (creating) active.withExercise(draft.name) else active.copy(error = null)
        withStorage(active, "Exercise not saved. Try again.") {
            val rows = database.withTransaction {
                if (creating) log.createExercise(draft) else log.updateExercise(draft)
                if (creating && active.persisted) {
                    log.saveWorkout(next.workout, next.occurrences)
                }
                log.customExercises()
            }
            library = ExerciseIndex(rows)
            done()
            next
        }
    }

    fun mergeExercise(source: CustomExercise, target: Exercise, done: () -> Unit) {
        val active = current.value ?: return
        if (active.saving || active.needsLoad || active.workout.finishedAt != null) return
        if (source !in library.custom || target !in library.items || source.name == target.name) return
        withStorage(active, "Merge failed. Your exercises are still separate.") {
            val (rows, updatedPins) = database.withTransaction {
                log.updateExercise(source.copy(mergedInto = target.name))
                log.redirectAliases(source.name, target.name)
                log.moveOccurrences(source.name, target.name)
                pins[source.name]?.let { sourcePin ->
                    val combined = listOfNotNull(pins[target.name], sourcePin).distinct().joinToString("\n")
                    log.pin(PinnedSetting(target.name, combined))
                    log.unpin(source.name)
                }
                log.customExercises() to log.settings().associate { it.name to it.body }
            }
            pins = updatedPins
            val index = ExerciseIndex(rows)
            library = index
            done()
            // Undoing a set must never bring back an obsolete exercise name.
            active.copy(
                exercises = active.exercises.map(index::canonical),
                undo = active.undo.map { it.copy(exercises = it.exercises.map(index::canonical)) },
                redo = emptyList(), error = null,
            )
        }
    }

    private val reminderError = MutableStateFlow<String?>(null)
    val homeError = reminderError.asStateFlow()

    fun now() = app.clock.millis()
    val zone get() = app.clock.zone

    fun open(workout: Workout, reviewing: Boolean = false) {
        if (current.value != null) return
        val continued = now().takeIf { !reviewing && workout.finishedAt == null && it >= workout.reviewAt }
        reminderError.value = null
        load(Session(workout, needsLoad = true, reviewing = reviewing, continuedAt = continued))
    }

    fun retryLoad() {
        current.value?.takeIf { it.needsLoad }?.let(::load)
    }

    private fun load(selected: Session) {
        // A failed read must never become an editable, empty version of a saved workout.
        withStorage(selected, "Could not open this workout.") {
            val id = selected.workout.id
            val exercises = log.exercises(id)
            val sets = log.sets(id)
            val notes = log.notes(id).associate { it.target to it.body }
            val loaded = selected.copy(needsLoad = false, deadline = log.deadline(id), pairing = log.pairing(id),
                plan = log.plan(id), notes = notes, exercises = exercises, sets = sets, error = null)
            if (!loaded.persisted || loaded.plan.any { it.position !in exercises.indices } || (sets.isNotEmpty() && exercises.isEmpty())) {
                selected.copy(error = "Workout data unavailable. Try again.")
            } else {
                loaded
            }
        }
    }

    fun saveNote(key: String, body: String, done: () -> Unit) {
        val active = current.value ?: return
        if (key.startsWith("pin:")) {
            val name = key.removePrefix("pin:")
            withStorage(active, "Settings not saved. Try again.") {
                if (body.isBlank()) log.unpin(name) else log.pin(PinnedSetting(name, body))
                pins = if (body.isBlank()) pins - name else pins + (name to body)
                done()
                active.copy(error = null)
            }
            return
        }
        fun Map<String, String>.changed() = if (body.isBlank()) this - key else this + (key to body)
        fun update(rows: WorkoutRows): WorkoutRows {
            val position = key.substringAfter(':').toIntOrNull()
            val applies = key == "workout" || (key.startsWith("exercise:") && position != null && position in rows.exercises.indices) ||
                rows.sets.any { key == "set:${it.id}" }
            return if (applies) rows.copy(notes = rows.notes.changed()) else rows
        }
        withStorage(active, "Note not saved. Try again.") {
            val next = active.copy(notes = active.notes.changed(), undo = active.undo.map(::update),
                redo = active.redo.map(::update), error = null)
            if (!next.persisted) log.delete(active.workout) else log.saveNotes(next)
            done()
            next
        }
    }

    private val intervals = app.getSharedPreferences("rest", 0)
    fun interval(name: String) = intervals.getInt(name, 90)
    fun setRest(name: String, seconds: Int) { intervals.edit().putInt(name, seconds).apply() }

    fun rest(action: String) {
        val active = current.value ?: return
        val deadline = when (action) {
            "start" -> now() + interval(active.selected ?: return) * 1000L
            "extend" -> maxOf(active.deadline ?: return, now()) + 30000L
            else -> null
        }
        withStorage(active, "Could not change rest.") {
            database.withTransaction {
                if (active.sets.isEmpty() && active.notes.isEmpty() && deadline == null && active.plan.isEmpty() && active.pairing == null) log.delete(active.workout)
                else {
                    log.ensureSession(active.workout, active.occurrences)
                    log.timer(RestTimer(active.workout.id, deadline))
                }
            }
            active.copy(deadline = deadline,
                undo = active.undo.map { it.copy(deadline = null) },
                redo = active.redo.map { it.copy(deadline = null) })
        }
    }

    fun setInterval(minutes: Int) {
        val active = current.value ?: return
        val changed = active.workout.copy(reminderMinutes = minutes, snoozedUntil = null)
        withStorage(active, "Could not change the reminder.") {
            log.update(changed)
            active.copy(workout = changed, error = null)
        }
    }

    fun snooze(workout: Workout) {
        val active = current.value
        if (active != null && (active.saving || active.workout.id != workout.id)) return
        val until = now() + SNOOZE_MINUTES * 60_000L
        reminderError.value = null
        viewModelScope.launch {
            try {
                log.snooze(workout.id, until)
                if (active != null && current.value === active) {
                    current.value = active.copy(workout = workout.copy(snoozedUntil = until), error = null)
                }
            } catch (_: SQLiteException) {
                val error = "Could not postpone the reminder. Try again."
                if (active == null) reminderError.value = error
                else if (current.value === active) current.value = active.copy(error = error)
            }
        }
    }

    fun reviewEnd(review: Boolean) {
        val active = current.value ?: return
        if (active.saving) return
        current.value = active.copy(
            reviewing = review,
            continuedAt = if (review) null else now(),
            error = null,
        )
    }

    fun sequence(active: Session, name: String) {
        if (active !== current.value || active.saving) return
        withStorage(active, "Could not load previous sequence.") {
            val history = prior(name).first()
            val id = history.firstOrNull()?.result?.workoutId
                ?: return@withStorage active.copy(historyHint = "No previous sequence for $name.")
            val rows = history.filter { it.result.workoutId == id }.asReversed().map { it.result.target() }
            val index = if (active.selected == name) active.position else active.exercises.indexOf(name)
            val next = if (index < 0) active.copy(exercises = active.exercises + name, selection = null)
                else active.copy(selection = index)
            if (next.pending.any { it.position == next.position }) return@withStorage active.copy(
                historyHint = "Finish or skip the current sequence first.")
            val card = PlannedExercise(active.workout.id, next.position, rows,
                start = next.sets.count { it.exercisePosition == next.position })
            database.withTransaction {
                log.ensureSession(next.workout, next.occurrences)
                log.savePlan(listOf(card))
            }
            next.copy(plan = next.plan.filterNot { it.position == next.position } + card,
                historyHint = null, error = null)
        }
    }

    fun stopSequence(active: Session) {
        if (current.value !== active) return
        val updated = active.plan.map { if (it.position == active.position) it.copy(targets = it.targets.take(it.progress(active.sets))) else it }
        withStorage(active, "Could not stop sequence.") {
            log.savePlan(updated)
            active.copy(plan = updated)
        }
    }

    fun changePlan(active: Session, index: Int, move: Boolean = false, substitute: String? = null) {
        if (active !== current.value || active.saving || index !in active.exercises.indices) return
        val order = active.order.toMutableList()
        val cards = active.plan.associateBy { it.position }.toMutableMap()
        val names = active.exercises.toMutableList()
        val id = active.workout.id
        val card = cards[index] ?: PlannedExercise(id, index, emptyList())
        val at = order.indexOf(index)
        var selected = active.position
        var rename = false
        when {
            move -> if (at > 0) order.add(at - 1, order.removeAt(at))
            substitute != null -> {
                if (substitute == names[index]) return
                val load = loads.forExercise(substitute)
                val remaining = card.remaining(active.sets).map { it.copy(convention = load.convention) }
                if (active.sets.any { it.exercisePosition == index } || "exercise:$index" in active.notes) {
                    selected = names.size
                    names.add(substitute)
                    order.add(at + 1, selected)
                    cards[index] = card.copy(skipped = true, targets = card.targets.take(card.progress(active.sets)))
                } else {
                    rename = true
                    names[index] = substitute
                    selected = index
                }
                cards[selected] = PlannedExercise(id, selected, remaining)
            }
            else -> {
                cards[index] = card.copy(skipped = !card.skipped)
                selected = if (card.skipped) index else order.firstOrNull { cards[it]?.skipped != true } ?: -1
            }
        }
        val plan = order.mapIndexed { display, i ->
            (cards[i] ?: PlannedExercise(id, i, emptyList())).copy(display = display)
        }
        withStorage(active, "Could not change workout.") {
            val next = active.copy(plan = plan, exercises = names, selection = selected, error = null,
                undo = active.undo + active.rows, redo = emptyList(),
                pairing = active.pairing?.takeUnless { !move && it.partner(index) != null })
            database.withTransaction {
                log.ensureSession(active.workout, next.occurrences)
                if (rename) log.renameOccurrence(next.occurrences[index])
                if (next.pairing == null) log.separate(id)
                log.savePlan(plan)
            }
            next
        }
    }

    fun startPlan(cards: List<Pair<String, List<Target>>>) {
        val before = current.value
        if (cards.isEmpty() || before?.saving == true) return
        viewModelScope.launch {
            if (before != null) current.value = before.copy(saving = true)
            try {
                val workout = Workout(startedAt = now())
                val next = Session(workout, exercises = cards.map { it.first }, selection = 0,
                    plan = cards.mapIndexed { index, card -> PlannedExercise(workout.id, index, card.second) })
                val created = database.withTransaction {
                    if (log.unfinished() != null) return@withTransaction false
                    log.ensureSession(workout, next.occurrences)
                    log.savePlan(next.plan)
                    true
                }
                current.value = if (created) next else before?.copy(error = "Resume your open workout first.")
            } catch (_: SQLiteException) {
                current.value = before?.copy(error = "Could not start this plan.")
            }
        }
    }

    fun replay(active: Session) {
        startPlan(active.order.mapNotNull { i ->
            val rows = active.actualTargets(i)
            if (rows.isEmpty()) null else active.exercises[i] to rows
        })
    }

    fun reviewPending(show: Boolean) {
        val active = current.value ?: return
        if (!active.saving) current.value = active.copy(finishReview = show, requestedEnd = null, error = null)
    }

    fun resolveFinish(complete: Boolean) {
        val active = current.value ?: return
        if (!active.finishReview || active.saving) return
        val pending = active.pending
        val rows = if (!complete) emptyList() else pending.flatMap { card ->
            card.remaining(active.sets).map { it.row(active.workout.id, card.position) }
        }
        if (rows.isEmpty() && active.sets.isEmpty()) {
            if (!complete && active.notes.isEmpty()) withStorage(active, "Could not discard workout.") {
                log.delete(active.workout)
                null
            }
            return
        }
        val end = active.requestedEnd ?: now()
        if (!active.workout.validEnd(end, now())) {
            current.value = active.copy(error = "Check your phone’s time before finishing.")
            return
        }
        val plan = active.plan.map { if (!complete && it in pending) it.copy(skipped = true) else it }
        withStorage(active, "Could not finish. Try again.") {
            val finished = active.workout.copy(finishedAt = end)
            val saved = database.withTransaction {
                log.savePlan(plan)
                log.timer(RestTimer(finished.id, null))
                log.record(finished, active.occurrences, rows)
            }
            active.copy(workout = finished, reviewing = false, finishReview = false, sets = saved,
                deadline = null, plan = plan, error = null)
        }
    }

    fun finish(end: Long? = null) {
        val active = current.value ?: return
        if ((active.sets.isEmpty() && active.plan.isEmpty()) || active.workout.finishedAt != null || active.saving) return
        if (end == null && now() >= active.workout.reviewAt) {
            reviewEnd(true)
            return
        }
        val at = end ?: now()
        if (!active.workout.validEnd(at, now())) {
            current.value = active.copy(error = "Check your phone’s time before finishing.")
            return
        }
        if (active.pending.isNotEmpty() || active.sets.isEmpty()) {
            current.value = active.copy(finishReview = true, requestedEnd = end, reviewing = false, error = null)
            return
        }
        withStorage(active, "Workout not finished. Try again.") {
            val finished = active.workout.copy(finishedAt = at)
            database.withTransaction {
                log.saveWorkout(finished, active.occurrences)
                log.timer(RestTimer(finished.id, null))
            }
            active.copy(deadline = null, workout = finished, reviewing = false, error = null)
        }
    }

    fun deleteConfirmed(workoutId: String) {
        val selected = current.value ?: return
        if (selected.workout.id != workoutId || selected.workout.finishedAt == null) return
        withStorage(selected, "Workout not deleted. Try again.") {
            log.delete(selected.workout)
            null
        }
    }

    fun home() {
        if (current.value?.saving == false) current.value = null
    }

    fun start() {
        if (current.value == null) current.value = Session(Workout(startedAt = now()))
    }

    fun pair(active: Session, pair: Pairing?, names: List<String> = active.exercises) {
        if (current.value !== active || active.saving) return
        val next = active.copy(exercises = names, pairing = pair, error = null,
            selection = pair?.first ?: active.selection, redo = emptyList())
        withStorage(active, "Could not change superset.") {
            database.withTransaction {
                log.ensureSession(next.workout, next.occurrences)
                if (pair != null) log.savePair(pair) else log.separate(next.workout.id)
                if (pair == null && !next.persisted) log.delete(next.workout)
            }
            next
        }
    }

    fun expand(index: Int) {
        val active = current.value ?: return
        if (!active.saving) current.value = active.copy(
            selection = if (index == active.position) -1 else index, error = null,
        )
    }

    fun addExercise(name: String) {
        val active = current.value ?: return
        if (active.needsLoad || active.saving || active.workout.finishedAt != null) return
        val next = active.withExercise(name)
        if (!active.persisted) {
            current.value = next
        } else {
            withStorage(active, "Exercise not saved. Try again.") {
                log.saveWorkout(next.workout, next.occurrences)
                next
            }
        }
    }

    private fun Session.withExercise(name: String): Session {
        val next = copy(exercises = exercises + name, selection = null, error = null).changedFrom(this)
        return if (sets.isEmpty()) next else next.copy(workout = markTrainingAction(), continuedAt = null)
    }

    private fun Session.markTrainingAction(): Workout {
        val last = workout.lastActionAt
        val at = now().coerceAtLeast(last ?: workout.startedAt)
        // Only a new training action commits a break. Reviewing or snoozing changes no results.
        val gap = if (last != null && at >= workout.reviewAt) {
            (continuedAt ?: at).coerceIn(last, at) - last
        } else 0L
        return workout.copy(
            lastActionAt = at,
            snoozedUntil = null,
            inactiveMillis = workout.inactiveMillis + gap,
        )
    }

    fun record(weight: String, reps: String, planned: CompletedSet?) {
        val active = current.value ?: return
        val exercise = active.selected ?: return
        val draft = SetDraft(exercise, weight, reps, planned?.type ?: "Working", planned?.unit)
        saveSet(active, draft, fromVoice = false, planned = planned)
    }

    fun recall(before: Session, request: HistoryRequest) {
        if (current.value !== before) return
        val name = request.name ?: before.selected
        if (name == null) {
            current.value = before.copy(historyHint = "Choose an exercise or say its name.")
            return
        }
        withStorage(before, "Could not read history.") {
            fun date(at: Long) = java.time.Instant.ofEpochMilli(at).atZone(zone).toLocalDate()
            val wanted = request.weekday?.let { date(now()).with(java.time.temporal.TemporalAdjusters.previousOrSame(it)) }
            val rows = previous.first().filter { it.name == name && it.startedAt <= now() &&
                it.result.convention == loads.forExercise(name).convention }
            val prior = rows.firstOrNull { it.result.type == request.type && (wanted == null || date(it.startedAt) == wanted) }
                ?: return@withStorage before.copy(historyHint = "What weight did you use for $name?")
            val row = prior.result
            val source = "${row.type} · ${date(prior.startedAt)} · ${row.weight} ${row.unit}"
            val hint = if (wanted == null && rows.first().result.workoutId != row.workoutId)
                "Skipped newer workouts without a matching ${row.type.lowercase()} set." else null
            before.copy(voiceDraft = SetDraft(name, row.weight, (request.reps ?: row.reps).toString(),
                row.type, row.unit, source), historyHint = hint, error = null)
        }
    }

    fun receiveSpeech(before: Session, set: SetDraft, review: Boolean) {
        if (current.value !== before || before.saving) return
        if (review) {
            current.value = before.copy(voiceDraft = set, historyHint = null, error = null)
        } else {
            saveSet(before, set, fromVoice = true, checkHistory = true)
        }
    }

    fun confirmVoice(set: SetDraft) {
        val active = current.value ?: return
        if (active.voiceDraft?.exercise == set.exercise) {
            saveSet(active, set, fromVoice = true)
        }
    }

    fun confirmAlias(set: SetDraft) {
        val active = current.value ?: return
        val heard = active.voiceDraft?.exercise ?: return
        val target = library.named(set.exercise)
        // Reuse the library's redirect so aliases also follow future merges.
        val alias = CustomExercise(heard, target.equipment, "", "", "", false, mergedInto = target.name)
        if (library.conflict(alias, creating = true) != null) return
        saveSet(active, set, fromVoice = true, addition = alias)
    }

    fun confirmVariation(set: SetDraft, variation: CustomExercise) {
        val active = current.value ?: return
        val heard = active.voiceDraft?.exercise ?: return
        if (library.contains(heard) || set.exercise != variation.name) return
        if (library.conflict(variation, creating = true) != null) return
        saveSet(active, set, fromVoice = true, addition = variation)
    }

    fun discardVoice() {
        val active = current.value ?: return
        if (!active.saving) current.value = active.copy(voiceDraft = null, voiceBatch = emptyList(), historyHint = null, error = null)
    }

    fun editBatch(index: Int, row: SetDraft?) {
        val active = current.value ?: return
        if (active.saving || index !in active.voiceBatch.indices) return
        val rows = active.voiceBatch.toMutableList()
        if (row == null) rows.removeAt(index) else rows[index] = row
        current.value = active.copy(voiceBatch = rows, error = null)
    }

    fun recordBatch(before: Session, rows: List<SetDraft>, review: Boolean = false, confirmed: Boolean = false) {
        if (current.value !== before || rows.isEmpty() || before.saving) return
        if (!confirmed && (review || rows.distinct().size > 1)) {
            current.value = before.copy(voiceBatch = rows, error = null)
        } else saveSet(before, rows.first(), fromVoice = true, batch = rows, checkHistory = !confirmed)
    }

    private fun saveSet(
        before: Session, draft: SetDraft, fromVoice: Boolean, checkHistory: Boolean = false,
        batch: List<SetDraft> = listOf(draft),
        planned: CompletedSet? = null, addition: CustomExercise? = null,
    ) {
        if (before.saving || before.needsLoad || before.workout.finishedAt != null) return
        val exercise = draft.exercise
        val load = if (addition != null && addition.mergedInto == null) loads.forExercise(addition.asExercise())
            else loads.forExercise(exercise)
        val unit = draft.unit ?: load.unit
        val values = batch.map { validatedSet(it.weight, it.reps) }
        if (values.any { it == null }) {
            current.value = before.copy(error = "Enter a non-negative weight and a positive rep count.")
            return
        }
        // Keep the original exercise list until the exercise and its first set commit together.
        val retry = if (batch.size > 1 || before.voiceBatch.isNotEmpty()) before.copy(voiceBatch = batch)
            else if (fromVoice && addition == null) before.copy(voiceDraft = draft) else before
        withStorage(before, "Set not saved. Try again.", retry) {
            if (checkHistory) {
                val unusual = try {
                    draft.unusual(log.recentWeight(exercise, load.convention), unit)
                } catch (_: SQLiteException) {
                    true
                }
                if (unusual) return@withStorage retry.copy(error = null)
            }
            val plannedPosition = before.plan.firstOrNull { !it.skipped && before.exercises[it.position] == exercise && it.remaining(before.sets).isNotEmpty() }?.position
            val paired = before.pairing?.let { listOf(it.first, it.second).firstOrNull { i -> before.exercises[i] == exercise } }
            val active = if (before.selected == exercise) before
                else if (paired != null || plannedPosition != null) before.copy(selection = paired ?: plannedPosition)
                else before.copy(exercises = before.exercises + exercise, selection = null)
            val workout = active.markTrainingAction()
            val completed = batch.mapIndexed { i, item ->
                val value = requireNotNull(values[i])
                CompletedSet(workout.id, active.position, value.weight, value.reps,
                    unit = item.unit ?: load.unit, type = item.type, convention = planned?.convention ?: load.convention)
            }
            val seconds = if (active.pairing == null) interval(exercise)
                else active.pairing.rest(active, batch.size, interval(exercise))
            val deadline = if (batch.size > 1) active.deadline else seconds?.let { now() + it * 1000L }
            val results = database.withTransaction {
                if (addition != null) log.createExercise(addition)
                val savedSets = log.record(workout, active.occurrences, completed)
                log.timer(RestTimer(workout.id, deadline))
                savedSets to addition?.let { log.customExercises() }
            }
            results.second?.let { library = ExerciseIndex(it) }
            active.copy(deadline = deadline, workout = workout, continuedAt = null, sets = results.first, voiceDraft = null, voiceBatch = emptyList(), historyHint = null, error = null)
                .changedFrom(before)
        }
    }

    fun voiceEdit(before: Session, words: String, review: Boolean): Boolean {
        if (current.value !== before || before.saving) return false
        val latest = before.sets.maxByOrNull { it.id }
        val row = before.sets.lastOrNull { it.exercisePosition == before.position }
        val action = when {
            words == "undo that" && before.undo.isNotEmpty() -> VoiceChange("Undo the last action?")
            words == "redo" && before.redo.isNotEmpty() -> VoiceChange("Redo the last action?", redo = true)
            latest == null -> return false
            words == "remove the last set" ->
                VoiceChange("Remove the last ${before.exercises[latest.exercisePosition]} set?", latest)
            words.startsWith("actually ") -> {
                val count = spokenCount(words.removePrefix("actually ").removeSuffix(" reps")) ?: return false
                val target = row ?: latest
                val name = before.exercises[target.exercisePosition]
                VoiceChange("Change $name from ${target.reps} to $count reps?", target, count)
            }
            else -> return false
        }
        // Keep a structured draft for retry without retaining any speech transcript.
        current.value = before.copy(change = action, error = null)
        if (!review && (action.row == null || (row == latest && row == action.row))) confirmChange()
        return true
    }

    fun confirmChange() {
        val change = current.value?.change ?: return
        val row = change.row
        when {
            row == null -> reverse(change.redo)
            change.count == null -> replaceRow(row, null)
            else -> replaceRow(row, row.copy(reps = change.count))
        }
    }

    fun cancelChange() {
        val active = current.value ?: return
        if (!active.saving) current.value = active.copy(change = null, error = null)
    }

    fun edit(row: CompletedSet?) {
        val active = current.value ?: return
        if (!active.saving && (row == null || row in active.sets)) {
            current.value = active.copy(editing = row, error = null)
        }
    }

    fun correct(row: CompletedSet, weight: String, reps: String, type: String) {
        val active = current.value ?: return
        val values = validatedSet(weight, reps)
        if (values == null) {
            current.value = active.copy(error = "Check weight and reps.")
            return
        }
        replaceRow(row, row.copy(weight = values.weight, reps = values.reps, type = type))
    }

    fun replaceRow(row: CompletedSet, replacement: CompletedSet?) {
        val active = current.value ?: return
        if (row !in active.sets || (replacement != null && replacement.id != row.id)) return
        val sets = active.sets.mapNotNull { if (it.id == row.id) replacement else it }
        restore(active, active.copy(sets = sets, notes = if (replacement == null) active.notes - "set:${row.id}" else active.notes).changedFrom(active))
    }

    fun reverse(redo: Boolean) {
        val active = current.value ?: return
        val target = (if (redo) active.redo else active.undo).lastOrNull() ?: return
        restore(active, active.copy(
            pairing = active.pairing?.takeIf { it.first in target.exercises.indices && it.second in target.exercises.indices },
            plan = target.plan, exercises = target.exercises, sets = target.sets, notes = target.notes, deadline = target.deadline,
            selection = active.selection?.takeIf { it in target.exercises.indices },
            undo = if (redo) active.undo + active.rows else active.undo.dropLast(1),
            redo = if (redo) active.redo.dropLast(1) else active.redo + active.rows,
        ))
    }

    private fun restore(before: Session, target: Session) {
        if (before.saving || before.workout.finishedAt != null) return
        withStorage(before, "Could not change this set. Retry or reopen the workout.") {
            val after = target.copy(
                workout = before.markTrainingAction(), continuedAt = null, editing = null, change = null, error = null,
            )
            database.withTransaction {
                log.restore(before, after)
                if (after.pairing == null && before.pairing != null) log.separate(after.workout.id)
                if (after.persisted) log.timer(RestTimer(after.workout.id, after.deadline))
            }
            after
        }
    }

    private fun withStorage(
        before: Session, failure: String, retry: Session = before, operation: suspend () -> Session?,
    ) {
        if (before.saving) return
        current.value = before.copy(saving = true, error = null)
        viewModelScope.launch {
            try {
                val next = operation()
                current.value = next
                if (!before.needsLoad && next?.deadline != before.deadline) app.scheduleRest(next?.deadline, now())
            } catch (_: SQLiteException) {
                current.value = retry.copy(error = failure)
            }
        }
    }

    override fun onCleared() = database.close()
}
