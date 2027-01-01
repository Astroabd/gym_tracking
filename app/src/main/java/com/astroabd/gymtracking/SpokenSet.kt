package com.astroabd.gymtracking

data class SetDraft(val exercise: String, val weight: String, val reps: String, val type: String = "Working", val unit: String? = null, val source: String? = null)

data class SetValues(val weight: String, val reps: Int)

fun validatedSet(weight: String, reps: String): SetValues? {
    val kg = weight.trim().replace(',', '.')
    if (!kg.matches(Regex("""[0-9]+(\.[0-9]+)?"""))) return null
    val count = reps.toIntOrNull()?.takeIf { it > 0 } ?: return null
    return SetValues(kg, count)
}

fun SetDraft.needsReview(alternatives: List<String>, confidence: Float?, selected: String?, index: ExerciseIndex): Boolean =
    (confidence != null && confidence >= 0f && confidence < 0.7f) ||
        alternatives.any { parseSets(it, selected, index).singleOrNull() != this }

private val numbers = ("zero one two three four five six seven eight nine ten eleven twelve thirteen " +
    "fourteen fifteen sixteen seventeen eighteen nineteen").split(" ")
private val tens = "twenty thirty forty fifty sixty seventy eighty ninety".split(" ")

private fun underHundred(words: String): Int? {
    val small = numbers.indexOf(words)
    if (small >= 0) return small
    val parts = words.split(" ")
    val digit = tens.indexOf(parts.first())
    if (digit < 0 || parts.size > 2) return null
    val units = if (parts.size == 1) 0 else numbers.indexOf(parts.last()).takeIf { it in 1..9 } ?: return null
    return (digit + 2) * 10 + units
}

private fun whole(words: String): Int? {
    if (words.matches(Regex("[0-9]+"))) return words.toIntOrNull()
    val hundreds = words.split(" hundred")
    if (hundreds.size == 1) return underHundred(words)
    if (hundreds.size != 2) return null
    val count = numbers.indexOf(hundreds.first()).takeIf { it in 1..9 } ?: return null
    val tail = hundreds.last().trim().removePrefix("and ")
    val rest = if (tail.isEmpty()) 0 else underHundred(tail) ?: return null
    return count * 100 + rest
}

private fun weight(text: String): String? {
    if (text.matches(Regex("""[0-9]+(\.[0-9]+)?"""))) return text
    val parts = text.split(" point ")
    val integer = whole(parts.first()) ?: return null
    if (parts.size == 1) return integer.toString()
    if (parts.size != 2) return null
    val fraction = parts[1].split(" ").map { part ->
        if (part.matches(Regex("[0-9]+"))) part
        else numbers.indexOf(part).takeIf { it in 0..9 }?.toString() ?: return null
    }
    return "$integer.${fraction.joinToString("")}"
}

private val singleSet = Regex("""(.+?) *(kg|kilos?|kilograms?|lbs?|pounds?)?\s*(?:for|by|times|(?<![a-z])x(?![a-z])|×)\s*(.+?)(?: reps?)?""")

fun spokenCount(words: String) = whole(words)?.takeIf { it > 0 }

private fun cleanSpeech(text: String) = text.lowercase().trim().trimEnd('.', '!', '?')
        .replace(Regex("""(?<=[a-z])-(?=[a-z])"""), " ")
        .replace(Regex(""",(?=\s|$)"""), ", ")
        .replace(Regex("""\s+"""), " ")

private val setPrefixes = mapOf("warm up " to "Warm-up", "drop set " to "Drop", "working set " to "Working")

// A comma can separate a numbered station from its load. Only normalize the name,
// so punctuation in an exercise never changes the decimal point in a measurement.
private fun namedReadings(input: String, type: String): Sequence<SetDraft> = sequence {
    val separator = input.indexOf(", ")
    for (split in input.indices) {
        if (input[split] != ' ') continue
        val name = input.take(split).trimEnd(',').replaceFirstChar { it.uppercase() }
        val set = parseValues(input.substring(split + 1), name, type) ?: continue
        yield(set)
        if (split == separator + 1) break
    }
}

// Try the longest complete numeric suffix only after known exercises and edit commands fail.
fun unfamiliarSet(text: String, index: ExerciseIndex): SetDraft? {
    val raw = cleanSpeech(text)
    val prefix = setPrefixes.keys.firstOrNull { raw.startsWith(it) }.orEmpty()
    for (set in namedReadings(raw.removePrefix(prefix), setPrefixes[prefix] ?: "Working")) {
        val name = set.exercise
        val key = searchKey(name)
        if (key.none { it in 'a'..'z' } || index.spoken.any { it.first == key } ||
            key.substringAfterLast(' ') in listOf("or", "and", "point", "minus", "negative", "for", "by") ||
            name.endsWith("-") || weight(key) != null ||
            Regex("""\b(for|by|times)\b|\d\s*[x×]\s*\d""").containsMatchIn(name.lowercase())) return null
        return set
    }
    return null
}

fun parseSets(text: String, selected: String?, index: ExerciseIndex): Set<SetDraft> = buildSet {
    val raw = cleanSpeech(text)
    // A name can include a command or the first word of the weight. Keep every complete reading.
    fun candidates(input: String, type: String) {
        for (reading in namedReadings(input, type)) {
            val key = searchKey(reading.exercise)
            for ((alias, name) in index.spoken) if (alias == key) add(reading.copy(exercise = name))
        }
        if (selected != null) parseValues(input, selected, type)?.let { add(it) }
    }
    for ((prefix, type) in setPrefixes) {
        if (raw.startsWith(prefix)) candidates(raw.removePrefix(prefix), type)
    }
    candidates(raw, "Working")
}

private fun parseValues(numbers: String, exercise: String, type: String): SetDraft? {
    val match = singleSet.matchEntire(numbers) ?: return null
    val kg = weight(match.groupValues[1]) ?: return null
    val unit = when (match.groupValues[2].firstOrNull()) {
        null -> null
        'k' -> "kg"
        else -> "lb"
    }
    val reps = whole(match.groupValues[3])?.takeIf { it > 0 } ?: return null
    return SetDraft(exercise, kg.toBigDecimal().stripTrailingZeros().toPlainString(), reps.toString(), type, unit)
}

// Provisional review thresholds. A confirmed set is still allowed.
fun SetDraft.unusual(recent: CompletedSet?, enteredUnit: String): Boolean {
    fun kilos(value: String, unit: String) = value.toDouble() * if (unit == "lb") 0.45359237 else 1.0
    val kg = kilos(weight, enteredUnit)
    if (kg < 1 || kg > 250 || reps.toInt() > 30) return true
    val previous = recent?.let { kilos(it.weight, it.unit) } ?: return false
    return kg > previous * 1.5 || kg < previous * 0.5
}
