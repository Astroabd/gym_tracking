package com.astroabd.gymtracking

data class SpokenBatch(val rows: List<SetDraft>, val ambiguous: Boolean)

fun spokenBatch(text: String, selected: String?, index: ExerciseIndex): SpokenBatch? {
    val input = text.lowercase().trim().trimEnd('.', '!').replace(Regex("""\s+"""), " ")
    fun identical(countText: String, command: String): SpokenBatch? {
        val count = spokenCount(countText)?.takeIf { it in 2..30 } ?: return null
        val readings = parseSets(command, selected, index)
        val set = readings.firstOrNull() ?: return null
        return SpokenBatch(List(count) { set }, readings.size > 1)
    }
    val trailing = Regex("""(.+?)(?:,)? (?:then |for )?([a-z0-9]+) sets""").matchEntire(input)
    if (trailing != null) return identical(trailing.groupValues[2], trailing.groupValues[1])

    val repeated = Regex("""(?:(.+?) )?([a-z0-9]+) sets? of (.+?)(?: reps?)? at (.+)""").matchEntire(input)
    if (repeated != null) {
        val (name, count, reps, weight) = repeated.destructured
        return identical(count, "$name $weight for $reps")
    }
    val commands = if (index.spoken.any { it.first == searchKey(input.substringBefore(',')) })
        input.replaceFirst(",", "") else input
    val parts = commands.split(Regex(""",\s*(?:then |and )?| (?:then|and) """))
    if (parts.size !in 2..30) return null
    var ambiguous = false
    val rows = mutableListOf<SetDraft>()
    for (part in parts) {
        val name = rows.firstOrNull()?.exercise
        val readings = parseSets(part, name ?: selected, index)
        ambiguous = ambiguous || readings.size > 1
        val row = readings.firstOrNull() ?: return null
        if (name != null && name != row.exercise) return null
        rows.add(row)
    }
    return SpokenBatch(rows, ambiguous)
}
