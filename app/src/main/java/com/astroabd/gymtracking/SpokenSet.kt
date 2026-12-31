package com.astroabd.gymtracking

val exerciseChoices = listOf("Bench press", "Squat", "Deadlift")

data class SpokenSet(val exercise: String, val weight: String, val reps: String)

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
    val fraction = parts[1].split(" ").map { whole(it)?.takeIf { n -> n in 0..9 } ?: return null }
    return "$integer.${fraction.joinToString("")}"
}

private val singleSet = Regex("""(.+?) *(?:kg|kilos?|kilograms?)\s*(?:for|x|×)\s*(.+?)(?: reps?)?""")

fun parseSet(text: String): SpokenSet? {
    val input = text.lowercase().trim().trimEnd('.', '!', '?')
        .replace(Regex("""(?<=[a-z])-(?=[a-z])"""), " ")
        .replace(Regex(""",(?=\s|$)"""), " ")
        .replace(Regex("""\s+"""), " ")
    val exercise = exerciseChoices.firstOrNull { input.startsWith(it.lowercase() + " ") } ?: return null
    val match = singleSet.matchEntire(input.drop(exercise.length + 1)) ?: return null
    val kg = weight(match.groupValues[1]) ?: return null
    val reps = whole(match.groupValues[2])?.takeIf { it > 0 } ?: return null
    return SpokenSet(exercise, kg, reps.toString())
}

// Provisional review thresholds. A confirmed set is still allowed.
fun SpokenSet.unusual(previousKg: String?): Boolean {
    val kg = weight.toDouble()
    if (kg < 1 || kg > 250 || reps.toInt() > 30) return true
    val previous = previousKg?.toDoubleOrNull()?.takeIf { it > 0 } ?: return false
    return kg > previous * 1.5 || kg < previous * 0.5
}
