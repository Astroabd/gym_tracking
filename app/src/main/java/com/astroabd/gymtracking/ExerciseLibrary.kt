package com.astroabd.gymtracking

import androidx.activity.compose.BackHandler
import androidx.core.content.edit
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
private fun FilterMenu(label: String, choices: List<String>, current: String?, select: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(current != null, { open = true }, label = { Text(current ?: label) })
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(text = { Text("All") }, onClick = { select(null); open = false })
            choices.distinct().sorted().forEach {
                DropdownMenuItem(text = { Text(it) }, onClick = { select(it); open = false })
            }
        }
    }
}

@Composable
fun ExerciseLibrary(model: WorkoutViewModel, close: () -> Unit) {
    BackHandler(onBack = close)
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("library", 0) }
    var favorites by remember(model.library) {
        mutableStateOf(prefs.getStringSet("favorites", emptySet()).orEmpty().map(model.library::canonical).toSet())
    }
    var query by rememberSaveable { mutableStateOf("") }
    val index = model.library
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val existing = index.custom.firstOrNull { it.name == editing }
    if (creating || existing != null) {
        ExerciseEditor(model, existing, query, back = {
            editing = null
            creating = false
        }, close = close)
        return
    }
    var muscle by rememberSaveable { mutableStateOf<String?>(null) }
    var equipment by rememberSaveable { mutableStateOf<String?>(null) }
    var starred by rememberSaveable { mutableStateOf(false) }
    val history by model.previous.collectAsStateWithLifecycle(initialValue = emptyList())
    val prior = remember(history) { history.groupBy { it.name } }
    val results = remember(query, muscle, equipment, starred, favorites, index) {
        index.items.filter {
            (!starred || it.name in favorites) && (muscle == null || muscle == it.muscle) &&
                (equipment == null || equipment == it.equipment) && it.matches(query)
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("Choose exercise", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        TextButton(onClick = close) { Text("Cancel") }
    }
    OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search exercises") }, singleLine = true)
    Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        FilterMenu("Muscle", index.items.map { it.muscle }, muscle) { muscle = it }
        FilterMenu("Equipment", index.items.map { it.equipment }, equipment) { equipment = it }
        FilterChip(starred, { starred = !starred }, label = { Text("Favorites") })
    }
    TextButton(onClick = { creating = true }) { Text("Create exercise") }
    if (query.isNotBlank() || muscle != null || equipment != null || starred) {
        TextButton(onClick = { query = ""; muscle = null; equipment = null; starred = false }) { Text("Clear filters") }
    }
    if (results.isEmpty()) Text("No matching exercises")
    key(query, muscle, equipment, starred) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(results, key = { it.name }) { item ->
                val name = item.name
                val favorite = name in favorites
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        onClick = { model.addExercise(name); close() }, modifier = Modifier.weight(1f).glass(),
                        shape = MaterialTheme.shapes.extraLarge, color = androidx.compose.ui.graphics.Color.Transparent,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(name, style = MaterialTheme.typography.titleMedium)
                            Text("${item.muscle} · ${item.equipment}", color = MaterialTheme.colorScheme.primary)
                            prior[name]?.forEach { row ->
                                Text("Previous · ${row.result.measurement()}")
                            }
                        }
                    }
                    if (index.custom.any { it.name == name }) {
                        TextButton({ editing = name }, Modifier.semantics { contentDescription = "Edit $name" }) { Text("Edit") }
                    }
                    IconToggleButton(favorite, {
                        favorites = if (it) favorites + name else favorites - name
                        prefs.edit { putStringSet("favorites", favorites) }
                    }, Modifier.semantics { contentDescription = "Favorite $name" }) {
                        Text(if (favorite) "★" else "☆", fontSize = 26.sp)
                    }
                }
            }
        }
    }
}
