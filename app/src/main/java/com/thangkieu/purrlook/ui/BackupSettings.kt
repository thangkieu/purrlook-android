package com.thangkieu.purrlook.ui

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.data.DriveBackup
import com.thangkieu.purrlook.data.DriveStatus

/** Google Drive backup in Settings: turn it on, back up now, restore. */
@Composable
fun BackupSettings() {
    val context = LocalContext.current
    val status by DriveBackup.status.collectAsState()
    var asking by remember { mutableStateOf(false) }
    val signIn = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        DriveBackup.signedIn(context, it.data)
    }
    LaunchedEffect(Unit) { DriveBackup.load(context) }
    LaunchedEffect(status.signIn) {
        status.signIn?.let {
            DriveBackup.signInShown()
            signIn.launch(IntentSenderRequest.Builder(it.intentSender).build())
        }
    }
    BackupCard(
        status,
        onSave = { DriveBackup.start(context, DriveBackup.Job.Save) },
        onRestore = { asking = true },
        onOff = { DriveBackup.turnOff(context) },
    )
    val found = status.found
    if (found != null) {
        AlertDialog(
            onDismissRequest = { DriveBackup.dismissFound() },
            title = { Text("Backup found") },
            text = {
                Text(
                    "This Google account has a Purrlook backup from ${day(context, found.madeAt)}, made by another phone or an earlier install. " +
                        "Restoring it replaces the lists, places, photos, pets and lunar days on this phone.",
                )
            },
            confirmButton = { TextButton(onClick = { DriveBackup.start(context, DriveBackup.Job.Restore) }) { Text("Restore it") } },
            dismissButton = { TextButton(onClick = { DriveBackup.start(context, DriveBackup.Job.Replace) }) { Text("Replace it with this phone") } },
        )
    } else if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Restore from Google Drive?") },
            text = { Text("The last backup replaces the lists, places, photos, pets and lunar days on this phone. Anything you changed since then is lost.") },
            confirmButton = { TextButton(onClick = { asking = false; DriveBackup.start(context, DriveBackup.Job.Restore) }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BackupCard(status: DriveStatus, onSave: () -> Unit, onRestore: () -> Unit, onOff: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint(
            if (status.on) "On, once a day. Last backup: ${day(context, status.lastAt)}."
            else "Keeps your lists, places, photos, pets and lunar days in a private folder in your Google Drive, once a day. Your LTA key and widget layouts aren't included.",
        )
        status.note?.let { Note(it) }
        if (status.busy != null) {
            Hint(status.busy)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        val idle = status.busy == null
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = idle, onClick = onSave) { Text(if (status.on) "Back up now" else "Turn on") }
            if (status.on) {
                OutlinedButton(enabled = idle, onClick = onRestore) { Text("Restore") }
                TextButton(enabled = idle, onClick = onOff) { Text("Turn off") }
            }
        }
    }
}

private fun day(context: android.content.Context, at: Long): String =
    DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME)
