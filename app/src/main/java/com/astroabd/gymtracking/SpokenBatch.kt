package com.astroabd.gymtracking

fun spokenBatch(text: String, selected: String?, index: ExerciseIndex): List<SetDraft>? {
    val input = text.lowercase().normalizeAliases().replace(Regex(""",\s+(?:then |and )?"""), " then ").trim().trimEnd('.', '!').replace(Regex("""\s+"""), " ")
    val match = index.spoken.firstOrNull { input.startsWith(it.first + " ") }
    val name = match?.second ?: selected ?: return null
    val rest = match?.let { input.drop(it.first.length).trim() } ?: input
    val trailing = Regex("""(.+?) (?:then |for )?([a-z0-9]+) sets""").matchEntire(rest)
    if (trailing != null) {
        val count = spokenCount(trailing.groupValues[2])?.takeIf { it in 2..30 } ?: return null
        val set = parseSets(trailing.groupValues[1], name, index).singleOrNull() ?: return null
        return List(count) { set }
    }
    val parts = rest.removePrefix("then ").split(Regex(""" (?:then|and) """))
    if (parts.size in 2..30) {
        val rows = parts.map { part -> parseSets(part, name, index).singleOrNull() }
        if (rows.all { it?.exercise == name }) return rows.filterNotNull()
    }
    val same = Regex("""(.+?) sets? of (.+?)(?: reps?)? at (.+)""").matchEntire(rest) ?: return null
    val count = spokenCount(same.groupValues[1])?.takeIf { it in 2..30 } ?: return null
    val set = parseSets("${same.groupValues[3]} for ${same.groupValues[2]}", name, index).singleOrNull() ?: return null
    return List(count) { set }
}
