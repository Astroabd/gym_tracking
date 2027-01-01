package com.astroabd.gymtracking

import androidx.room.Entity
import androidx.room.PrimaryKey

// Names are stable identities for both legacy and custom exercises. Alternate spellings are aliases.
@Entity
data class CustomExercise(
    @PrimaryKey val name: String,
    val equipment: String,
    val muscle: String,
    val aliases: String,
    val instructions: String,
    val singleDumbbell: Boolean,
    val mergedInto: String? = null,
) {
    fun asExercise() = Exercise(
        name, muscle.ifBlank { "Other" }, equipment,
        aliases.split(',').map(String::trim).filter(String::isNotEmpty), singleDumbbell,
    )
}

class ExerciseIndex(rows: List<CustomExercise>) {
    val custom = rows.filter { it.mergedInto == null }
    private val retired = rows.filter { it.mergedInto != null }
    private val redirects = retired.associate { it.name to requireNotNull(it.mergedInto) }

    fun canonical(name: String) = redirects[name] ?: name

    val items = (catalog + custom.map { it.asExercise() }).map { item ->
        val inherited = retired.filter { it.mergedInto == item.name }.flatMap { listOf(it.name) + it.asExercise().aliases }
        if (inherited.isEmpty()) item else item.copy(aliases = (item.aliases + inherited).distinct())
    }
    private val byName = items.associateBy { it.name }
    val spoken = items.flatMap { exercise -> exercise.keys.map { it to exercise.name } }
        .sortedByDescending { it.first.length }

    fun contains(name: String) = name in byName

    fun named(name: String) = byName.getValue(canonical(name))

    fun similar(name: String): List<Exercise> {
        val key = searchKey(name)
        if (key.length < 3) return emptyList()
        val words = key.split(" ").toSet()
        val matches = items.filter { item ->
            item.name != name && item.keys.any { candidate ->
                candidate.length >= 3 && (candidate.startsWith(key) || key.startsWith(candidate) ||
                    words.intersect(candidate.split(" ").toSet()).size >= 2)
            }
        }
        // Prefer complete prefixes with the smallest difference before shared words alone.
        return matches.sortedBy { item ->
            item.keys.minOf { candidate ->
                if (candidate.length >= 3 && (candidate.startsWith(key) || key.startsWith(candidate))) {
                    kotlin.math.abs(candidate.length - key.length)
                } else Int.MAX_VALUE
            }
        }
    }

    fun conflict(draft: CustomExercise, creating: Boolean): String? {
        val keys = draft.asExercise().keys
        if (keys.any(String::isBlank)) return "Use letters or numbers in each name."
        if (keys.distinct().size != keys.size) return "Use a different spelling for each alias."
        val taken = items.firstOrNull { (creating || it.name != draft.name) && it.keys.any(keys::contains) }
        return taken?.let { "That name or alias already belongs to ${it.name}." }
    }
}
