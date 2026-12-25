package com.thangkieu.purrlook.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.Gift
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.PetAlbumActivity
import com.thangkieu.purrlook.widgets.Widgets
import kotlinx.coroutines.launch

/** Settings, on the page's ground so each section's card stands out as on the other screens. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(state: AppState?, mode: ThemeMode, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = MaterialTheme.colorScheme.background) {
        SettingsContent(state, mode)
    }
}

@Composable
internal fun SettingsContent(state: AppState?, mode: ThemeMode) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(start = 4.dp))
        ThemeSection(mode)
        if (state != null) KeySection(state)
        Section("Google Drive Backup") { BackupSettings() }
        Section("Backup file") { BackupFileSettings() }
        if (state?.pets.orEmpty().isNotEmpty()) PetAlbumSection(state?.gifts.orEmpty().count { it.value > 0 })
        Section("About") {
            val version = remember {
                runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
            }
            Hint("Purr Widgets $version · prices from Yahoo Finance's free feed, buses and alerts from LTA DataMall")
        }
        Credit(Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeSection(mode: ThemeMode) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Section("Theme") {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ThemeMode.entries.forEachIndexed { i, m ->
                SegmentedButton(
                    selected = m == mode,
                    onClick = {
                        scope.launch {
                            Store.update(context) { it.copy(themeMode = m) }
                            Widgets.restyle(context)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                    colors = SegmentedButtonDefaults.colors(inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                ) { Text(m.label) }
            }
        }
        Hint("System follows your phone's dark mode. The widgets on your home screen use the same choice.")
    }
}

/** The bus times key: whether one is saved, and the box to change it, which opens on Change. */
@Composable
private fun KeySection(s: AppState) {
    var open by remember { mutableStateOf(false) }
    val saved = s.ltaKey.isNotBlank()
    Section(
        "LTA DataMall key",
        action = { OutlinedButton(onClick = { open = !open }) { Text(if (open) "Close" else if (saved) "Change" else "Add") } },
    ) {
        Hint(
            if (saved) "Saved. Bus times and MRT alerts come from LTA DataMall."
            else "Bus times and MRT alerts need a free key from LTA DataMall (datamall.lta.gov.sg).",
        )
        if (open) KeyEditor(s, onSaved = { open = false })
    }
}

/** How many gifts your pets have given you, with a button to see them. */
@Composable
private fun PetAlbumSection(found: Int) {
    val context = LocalContext.current
    Section(
        "Pet album",
        action = { OutlinedButton(onClick = { context.startActivity(PetAlbumActivity.open(context)) }) { Text("Open") } },
    ) {
        Hint("$found of ${Gift.entries.size} gifts found. Your pet leaves one the morning after a good day.")
    }
}

/** The sign-off: "Made with ❤️ by thangkieu in Singapore" and the copyright line. */
@Composable
private fun Credit(modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val credit = buildAnnotatedString {
        append("Made with ❤️ by ")
        withLink(
            LinkAnnotation.Url(
                "https://me.purrspective.uk",
                TextLinkStyles(SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)),
            ),
        ) { append("thangkieu") }
        append(" in Singapore")
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(credit, style = MaterialTheme.typography.labelMedium, color = muted, textAlign = TextAlign.Center)
        Text(
            "© 2026 thangkieu. All rights reserved.",
            style = MaterialTheme.typography.labelSmall,
            color = muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
