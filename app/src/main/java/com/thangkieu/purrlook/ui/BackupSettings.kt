package com.thangkieu.purrlook.ui

import android.content.Context
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.data.Ask
import com.thangkieu.purrlook.data.BackupSteps
import com.thangkieu.purrlook.data.DriveBackup
import com.thangkieu.purrlook.data.DriveStatus
import com.thangkieu.purrlook.data.FileBackup
import com.thangkieu.purrlook.data.Lock
import com.thangkieu.purrlook.data.Sealed
import java.time.LocalDate

/** Google Drive Backup in Settings: sign in and out, back up, restore and delete. */
@Composable
fun BackupSettings() {
    val context = LocalContext.current
    val status by DriveBackup.status.collectAsState()
    var sure by rememberSaveable { mutableStateOf<Sure?>(null) }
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
        BackupActions(
            save = { DriveBackup.start(context, DriveBackup.Job.Save) },
            restore = { DriveBackup.start(context, DriveBackup.Job.Look) },
            password = { DriveBackup.changePassword() },
            auto = { DriveBackup.setAuto(context, it) },
            wifiOnly = { DriveBackup.setWifiOnly(context, it) },
            signOut = { sure = Sure.SignOut },
            delete = { sure = Sure.Delete },
        ),
    )
    status.ask?.let { ask ->
        PasswordDialog(ask, onDone = { DriveBackup.password(context, ask, it) }, onCancel = { DriveBackup.cancelPassword() })
    }
    status.found?.let { found ->
        AlertDialog(
            onDismissRequest = { DriveBackup.dismissFound() },
            title = { Text("Backup found") },
            text = {
                Text(
                    "This Google account has a Purr Widgets backup from ${day(context, found.madeAt)}, made by another phone or before you last signed in here. " +
                        "Restoring it replaces the lists, places, photos, covers and lunar days on this phone.",
                )
            },
            confirmButton = { TextButton(onClick = { DriveBackup.start(context, DriveBackup.Job.Restore(found)) }) { Text("Restore it") } },
            dismissButton = { TextButton(onClick = { DriveBackup.start(context, DriveBackup.Job.Replace) }) { Text("Replace it with this phone") } },
        )
    }
    if (status.choices.isNotEmpty()) {
        RestoreDialog(
            status.choices,
            onRestore = { DriveBackup.start(context, DriveBackup.Job.Restore(it)) },
            onCancel = { DriveBackup.dismissChoices() },
        )
    }
    when (sure) {
        Sure.SignOut -> SureDialog(
            "Sign out of Google Drive?",
            "Backups stop on this phone, and the ones in Google Drive stay there. You'll need your backup password to restore them.",
            "Sign out", onYes = { DriveBackup.signOut(context) }, onClose = { sure = null },
        )
        Sure.Delete -> SureDialog(
            "Delete all backups?",
            "Every Purr Widgets backup in this Google account is deleted, from other phones too, and can't be brought back. What's on this phone stays. Auto Backup is turned off.",
            "Delete all", onYes = { DriveBackup.start(context, DriveBackup.Job.Delete) }, onClose = { sure = null }, danger = true,
        )
        null -> {}
    }
}

/** What Settings asks about before doing it. */
private enum class Sure { SignOut, Delete }

@Composable
private fun SureDialog(title: String, text: String, yes: String, onYes: () -> Unit, onClose: () -> Unit, danger: Boolean = false) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onClose(); onYes() }) { Text(yes, color = if (danger) MaterialTheme.colorScheme.error else Color.Unspecified) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

internal class BackupActions(
    val save: () -> Unit = {},
    val restore: () -> Unit = {},
    val password: () -> Unit = {},
    val auto: (Boolean) -> Unit = {},
    val wifiOnly: (Boolean) -> Unit = {},
    val signOut: () -> Unit = {},
    val delete: () -> Unit = {},
)

@Composable
internal fun BackupCard(status: DriveStatus, act: BackupActions) {
    val idle = status.busy == null
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (status.signedIn) {
            AccountRow(status, idle, act.signOut)
            EncryptedRow(idle, act.password)
        } else {
            Hint("Keeps your lists, places, photos, covers and lunar days in a private folder in your Google Drive, locked with a password you choose. Your LTA key and widget layouts aren't included.")
        }
        status.note?.let { Note(it) }
        if (status.waiting) Note("Waiting for Wi-Fi. The backup starts by itself.")
        if (status.busy != null) {
            Hint(status.busy)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (!status.signedIn) {
            BigButton(R.drawable.ic_cloud_upload, "Sign in with Google", idle, act.save)
            return@Column
        }
        SwitchRow("Auto Backup", "Automatically backs up changes to Google Drive, once a day", status.auto, idle, act.auto)
        SwitchRow("Back up over Wi-Fi only", "Backups pause on mobile data and resume automatically on Wi-Fi", status.wifiOnly, idle, act.wifiOnly)
        BigButton(R.drawable.ic_cloud_upload, "Back up to Google Drive", idle, act.save)
        OutlinedButton(enabled = idle, onClick = act.restore, shape = RowShape, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            ButtonLabel(R.drawable.ic_cloud_download, "Restore from Google Drive")
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Hint("Keeps latest ${BackupSteps.KEEP} backups automatically", Modifier.weight(1f))
            TextButton(enabled = idle, onClick = act.delete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Delete all backups")
            }
        }
    }
}

private val RowShape = RoundedCornerShape(14.dp)

/** Whose Drive it is and when it was last backed up, with Sign out on the right. */
@Composable
private fun AccountRow(status: DriveStatus, idle: Boolean, onSignOut: () -> Unit) {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(R.drawable.ic_cloud_done), contentDescription = null, tint = c.primary, modifier = Modifier.size(28.dp))
        Column(Modifier.weight(1f)) {
            Text(status.account?.name?.ifEmpty { null } ?: "Signed in to Google", style = MaterialTheme.typography.titleSmall, color = c.onSurface)
            status.account?.email?.ifEmpty { null }?.let { Hint(it) }
            Hint(if (status.lastAt > 0) "Last Drive backup: ${day(context, status.lastAt)}" else "No Drive backup yet")
        }
        TextButton(enabled = idle, onClick = onSignOut) {
            Icon(painterResource(R.drawable.ic_sign_out), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Sign out")
        }
    }
}

@Composable
private fun EncryptedRow(idle: Boolean, onChange: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().background(c.primaryContainer, RowShape).padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = c.onPrimaryContainer, modifier = Modifier.size(20.dp))
        Text("End-to-end encrypted on device", style = MaterialTheme.typography.bodyMedium, color = c.onPrimaryContainer, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        TextButton(enabled = idle, onClick = onChange, colors = ButtonDefaults.textButtonColors(contentColor = c.onPrimaryContainer)) {
            Text("Change", modifier = Modifier.semantics { contentDescription = "Change backup password" })
        }
    }
}

/** A choice with a line that explains it. The whole row is the switch. */
@Composable
internal fun SwitchRow(title: String, about: String, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clip(RowShape).background(c.surfaceContainerLow)
            .toggleable(on, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.onSurface)
            Hint(about)
        }
        Switch(checked = on, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun BigButton(icon: Int, text: String, enabled: Boolean, onClick: () -> Unit) {
    Button(enabled = enabled, onClick = onClick, shape = RowShape, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { ButtonLabel(icon, text) }
}

@Composable
private fun ButtonLabel(icon: Int, text: String) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(8.dp))
    Text(text)
}

/** Which of the backups in Google Drive to restore. The newest is picked to start with. */
@Composable
internal fun RestoreDialog(backups: List<Sealed>, onRestore: (Sealed) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    var pick by remember(backups) { mutableStateOf(backups.first()) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Restore from Google Drive?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("The backup replaces the lists, places, photos, covers and lunar days on this phone. Anything you changed since then is lost.")
                Column(Modifier.selectableGroup()) {
                    backups.forEach { b ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(b === pick, role = Role.RadioButton, onClick = { pick = b }),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RadioButton(selected = b === pick, onClick = null)
                            Text(day(context, b.madeAt), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onRestore(pick) }) { Text("Restore") } },
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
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
                    if (new) "You need it to restore on a new phone. Nobody can reset it: if you forget it and lose this phone, the backup can't be opened. Backups locked with an earlier password are deleted once a new one is saved."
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
        Hint("One zip file with the same things as the Google Drive backup, photos and cover videos included. Anyone who has the file can open it.")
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
            text = { Text("It replaces the lists, places, photos, covers and lunar days on this phone.") },
            confirmButton = { TextButton(onClick = { picked = null; FileBackup.import(context, uri) }) { Text("Import") } },
            dismissButton = { TextButton(onClick = { picked = null }) { Text("Cancel") } },
        )
    }
}

/** Such as "Wednesday, Dec 23, 2026 • 11:58 pm". */
private fun day(context: Context, at: Long): String =
    DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH) +
        " • " + DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_TIME)
