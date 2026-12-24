package com.thangkieu.purrlook.ui

import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.data.Ask
import com.thangkieu.purrlook.data.DriveBackup
import com.thangkieu.purrlook.data.DriveStatus
import com.thangkieu.purrlook.data.FileBackup
import com.thangkieu.purrlook.data.Lock
import java.time.LocalDate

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
        onPassword = { DriveBackup.changePassword() },
    )
    status.ask?.let { ask ->
        PasswordDialog(ask, onDone = { DriveBackup.password(context, ask, it) }, onCancel = { DriveBackup.cancelPassword() })
    }
    val found = status.found
    if (found != null) {
        AlertDialog(
            onDismissRequest = { DriveBackup.dismissFound() },
            title = { Text("Backup found") },
            text = {
                Text(
                    "This Google account has a Purr Widgets backup from ${day(context, found.madeAt)}, made by another phone or an earlier install. " +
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
internal fun BackupCard(status: DriveStatus, onSave: () -> Unit, onRestore: () -> Unit, onOff: () -> Unit, onPassword: () -> Unit) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint(
            if (status.on) "On, once a day, locked with your password. Last backup: ${day(context, status.lastAt)}."
            else "Keeps your lists, places, photos, pets and lunar days in a private folder in your Google Drive, once a day, locked with a password you choose. Your LTA key and widget layouts aren't included.",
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
                TextButton(enabled = idle, onClick = onPassword) { Text("Change password") }
                TextButton(enabled = idle, onClick = onOff) { Text("Turn off") }
            }
        }
    }
}

/** Sets a new password, typed twice, or asks for the one that opens the backup. */
@Composable
internal fun PasswordDialog(ask: Ask, onDone: (String) -> Unit, onCancel: () -> Unit) {
    val new = ask is Ask.New
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    val ready = if (new) first.length >= Lock.MIN_LENGTH && first == second else first.isNotEmpty()
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(if (new) "Set a backup password" else "Backup password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (new) "You need it to restore on a new phone. Nobody can reset it: if you forget it and lose this phone, the backup can't be opened."
                    else "Type the password that was set when this backup was made.",
                )
                PasswordField("Password", first) { first = it }
                if (new) PasswordField("Same password again", second) { second = it }
                when {
                    ask is Ask.Unlock && ask.wrong -> Note("That password didn't open the backup. Try again.")
                    new && first.isNotEmpty() && first.length < Lock.MIN_LENGTH -> Hint("At least ${Lock.MIN_LENGTH} characters.")
                    new && second.isNotEmpty() && first != second -> Hint("The two don't match yet.")
                }
            }
        },
        confirmButton = { TextButton(enabled = ready, onClick = { onDone(first) }) { Text(if (new) "Set password" else "Restore") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

@Composable
private fun PasswordField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        shape = FieldShape,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
}

/** A backup as one zip file: export it anywhere, import it on any phone. No Google account needed. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupFileSettings() {
    val context = LocalContext.current
    val status by FileBackup.status.collectAsState()
    var picked by rememberSaveable { mutableStateOf<Uri?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let { FileBackup.export(context, it) }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { picked = it }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Hint("One zip file with the same things as the Google Drive backup, photos included. Anyone who has the file can open it.")
        status.note?.let { Note(it) }
        status.busy?.let {
            Hint(it)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = status.busy == null, onClick = {
                // A phone without a file picker has nothing to open.
                runCatching { export.launch("purrlook-backup-${LocalDate.now()}.zip") }
            }) { Text("Export") }
            OutlinedButton(enabled = status.busy == null, onClick = {
                // Some file apps label a zip differently. Purr Widgets checks what's inside.
                runCatching { import.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
            }) { Text("Import") }
        }
    }
    picked?.let { uri ->
        AlertDialog(
            onDismissRequest = { picked = null },
            title = { Text("Import this backup?") },
            text = { Text("It replaces the lists, places, photos, pets and lunar days on this phone.") },
            confirmButton = { TextButton(onClick = { picked = null; FileBackup.import(context, uri) }) { Text("Import") } },
            dismissButton = { TextButton(onClick = { picked = null }) { Text("Cancel") } },
        )
    }
}

private fun day(context: android.content.Context, at: Long): String =
    DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_SHOW_TIME)
