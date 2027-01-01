package com.astroabd.gymtracking

data class RepeatRequest(val exercise: String?, val reps: Int?)

fun repeatRequest(words: String, index: ExerciseIndex): RepeatRequest? {
    val input = searchKey(words)
    val match = index.spoken.firstOrNull { input.startsWith(it.first + " ") }
    val command = match?.let { input.drop(it.first.length).trim() } ?: input
    val repeat = Regex("""(?:again(?: same weight)?|same weight|another|repeat)(?: (?:for )?(.+?)(?: reps?)?)?""").matchEntire(command) ?: return null
    val count = repeat.groups[1]?.let { spokenCount(it.value) ?: return null }
    return RepeatRequest(match?.second, count)
}

fun WorkoutViewModel.repeatSet(active: Session, request: RepeatRequest, review: Boolean): String? {
    val name = request.exercise ?: active.selected ?: return "Choose an exercise or say its name."
    val previous = active.sets.filter { active.exercises[it.exercisePosition] == name }
        .maxByOrNull { it.id } ?: return "What weight did you use for $name?"
    if (previous.convention != loads.forExercise(name).convention) return "Check the load settings for $name."
    val set = SetDraft(name, previous.weight, (request.reps ?: previous.reps).toString(), previous.type, previous.unit)
    receiveSpeech(active, set, review)
    return null
}

data class HistoryRequest(val name: String?, val type: String, val weekday: java.time.DayOfWeek?, val reps: Int?)

fun historyRequest(words: String, index: ExerciseIndex): HistoryRequest? {
    var phrase = searchKey(words).replace(Regex("""\b(day|monday|tuesday|wednesday|thursday|friday|saturday|sunday) s\b"""), "$1")
    val day = java.time.DayOfWeek.entries.firstOrNull { it.name.lowercase() in phrase.split(" ") }
    if (day == null && "last time" !in phrase && "last workout" !in phrase) return null
    if (day != null) phrase = phrase.replace(day.name.lowercase(), "").trim()
    val type = when {
        "warm up" in phrase -> "Warm-up"
        "drop set" in phrase -> "Drop"
        else -> "Working"
    }
    val count = if (" for " in phrase) spokenCount(phrase.substringAfterLast(" for ").removeSuffix(" reps")) else null
    if (count != null) phrase = phrase.substringBeforeLast(" for ")
    for (part in listOf("same weight as last time", "same as last time", "last workout", "last time", "warm up", "working set", "drop set", "same weight", "weight", "from", "on", "last", "use")) {
        phrase = (" $phrase ").replace(" $part ", " ").trim().replace(Regex(""" +"""), " ")
    }
    val name = if (phrase.isEmpty()) null else index.spoken.firstOrNull { it.first == phrase }?.second ?: return null
    return HistoryRequest(name, type, day, count)
}
