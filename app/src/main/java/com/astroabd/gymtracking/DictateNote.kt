package com.astroabd.gymtracking

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect

@Composable
fun DictateNote(append: (String) -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var stop by remember { mutableStateOf<(() -> Unit)?>(null) }
    var requested by remember { mutableStateOf(false) }
    fun close() {
        stop?.invoke()
        stop = null
        status = null
    }
    LifecycleResumeEffect(Unit) { onPauseOrDispose { close() } }
    LifecycleStartEffect(Unit) { onStopOrDispose { requested = false } }
    fun listen() {
        if (!canCheckSpeech(context)) {
            error = UNAVAILABLE
            return
        }
        error = null
        val mic = OfflineSpeech(context, { status = it }, {
            close()
            error = it
        }) { candidates, _ ->
            close()
            candidates.firstOrNull()?.let(append)
        }
        stop = mic::close
        mic.start(30)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        if (requested) {
            requested = false
            if (allowed) listen() else error = MIC_DENIED
        }
    }
    TextButton({
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) listen()
        else {
            requested = true
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }) { Text("Dictate note") }
    status?.let {
        AlertDialog(onDismissRequest = ::close, title = { Text(it) },
            confirmButton = { TextButton(::close) { Text("Cancel listening") } })
    }
    error?.let { Text(it) }
}
