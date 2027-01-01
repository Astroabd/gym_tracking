package com.astroabd.gymtracking

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.delay

fun remaining(until: Long, now: Long): String {
    val seconds = ((until - now + 999) / 1000).coerceAtLeast(0)
    return if (seconds == 0L) "Rest complete" else "Rest · ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}

@Composable
fun RestControl(active: Session, model: WorkoutViewModel) {
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    var open by remember { mutableStateOf(false) }
    val until = active.deadline
    val name = active.selected
    var label by remember(until) { mutableStateOf("Rest") }
    LaunchedEffect(until) {
        while (until != null) {
            label = remaining(until, model.now())
            if (model.now() >= until) break
            delay(1000)
        }
    }
    TextButton({ open = true }, enabled = !active.saving) { Text(label) }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text("Rest settings") },
        text = {
            Column {
                if (name != null) {
                    Text(name)
                    var chosen by remember(name) { mutableIntStateOf(model.interval(name)) }
                    Row {
                        listOf(30, 60, 90, 120).forEach { seconds ->
                            FilterChip(chosen == seconds, {
                                chosen = seconds
                                model.setRest(name, seconds)
                            }, label = { Text("$seconds s") })
                        }
                    }
                    TextButton({ model.rest("start"); open = false }) { Text("Start rest") }
                }
                if (android.os.Build.VERSION.SDK_INT >= 33) TextButton({
                    ask.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }) { Text("Enable rest alerts") }
                if (until != null) {
                    TextButton({ model.rest("extend"); open = false }) { Text("+30 s") }
                    TextButton({ model.rest("skip"); open = false }) { Text("Skip rest") }
                }
            }
        },
        confirmButton = { TextButton({ open = false }) { Text("Done") } },
    )
}
