package com.astroabd.gymtracking

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.room.*

@Entity(foreignKeys = [ForeignKey(entity = Workout::class, parentColumns = ["id"],
    childColumns = ["workoutId"], onDelete = ForeignKey.CASCADE)])
data class Pairing(@PrimaryKey val workoutId: String, val first: Int, val second: Int,
    val rounds: Int, val seconds: Int, val afterId: Long) {
    fun count(rows: List<CompletedSet>, index: Int) = rows.count { it.exercisePosition == index && it.id > afterId }
    fun done(rows: List<CompletedSet>) = minOf(rounds, count(rows, first), count(rows, second))
    fun partner(position: Int) = when (position) {
        first -> second
        second -> first
        else -> null
    }
    fun rest(active: Session, added: Int, individual: Int): Int? {
        val other = partner(active.position) ?: return individual
        val current = count(active.sets, active.position) + added
        if (current > rounds) return individual
        return if (count(active.sets, other) >= current) seconds else null
    }
}

fun WorkoutViewModel.pairCommand(active: Session, text: String): String? {
    val input = searchKey(text)
    if (input == "separate exercises") {
        pair(active, null)
        return null
    }
    val prompt = "Say pair, both exercise names, rounds and rest seconds."
    val parts = Regex("""(?:pair|superset) (.+?) and (.+?) for (.+?) rounds? rest (.+?) seconds?""")
        .matchEntire(input)?.destructured ?: return prompt
    val (left, right, count, duration) = parts
    fun resolve(word: String) = library.spoken.firstOrNull { it.first == word }?.second
    val first = resolve(left) ?: return prompt
    val second = resolve(right) ?: return prompt
    val rounds = spokenCount(count)?.takeIf { it <= 30 } ?: return prompt
    val seconds = spokenCount(duration)?.takeIf { it <= 600 } ?: return prompt
    if (first == second) return "Choose two different exercises."
    val names = active.exercises + listOf(first, second).filterNot(active.exercises::contains)
    pair(active, Pairing(active.workout.id, names.lastIndexOf(first), names.lastIndexOf(second), rounds, seconds,
        active.sets.maxOfOrNull { it.id } ?: 0), names)
    return null
}

@Composable
fun PairControl(active: Session, model: WorkoutViewModel) {
    val pair = active.pairing
    val index = active.position
    if (pair == null && (index < 0 || active.exercises.size < 2)) return
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }, enabled = !active.saving) {
        Text(if (pair == null) "Pair" else "Superset · ${pair.done(active.sets)}/${pair.rounds}")
    }
    if (!open) return
    var partner by remember { mutableIntStateOf(-1) }
    var rounds by remember { mutableIntStateOf(3) }
    var seconds by remember { mutableIntStateOf(60) }
    AlertDialog(onDismissRequest = { open = false }, title = { Text("Superset") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (pair != null) {
                    Text("${active.exercises[pair.first]} + ${active.exercises[pair.second]}")
                    Text("${pair.rounds} rounds · ${pair.seconds} s")
                } else {
                    Text(active.exercises[index])
                    active.exercises.forEachIndexed { i, name ->
                        if (i != index) FilterChip(partner == i, { partner = i }, label = { Text("Pair with $name") })
                    }
                    Row {
                        TextButton({ rounds-- }, enabled = rounds > 1) { Text("−") }
                        Text("$rounds rounds")
                        TextButton({ rounds++ }, enabled = rounds < 30) { Text("+") }
                    }
                    Row {
                        listOf(30,60,90,120).forEach { n ->
                            FilterChip(seconds == n, { seconds = n }, label = { Text("$n s") })
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton({
                model.pair(active, if (pair != null) null else Pairing(active.workout.id, index, partner,
                    rounds, seconds, active.sets.maxOfOrNull { it.id } ?: 0))
                open = false
            }, enabled = pair != null || partner >= 0) { Text(if (pair == null) "Pair exercises" else "Separate") }
        },
        dismissButton = { TextButton({ open = false }) { Text("Cancel") } })
}
