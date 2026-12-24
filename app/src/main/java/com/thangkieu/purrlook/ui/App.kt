package com.thangkieu.purrlook.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import android.content.Intent
import com.thangkieu.purrlook.lock.LockActivity
import com.thangkieu.purrlook.lock.LockAdmin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.core.Gift
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.PetAlbumActivity
import com.thangkieu.purrlook.widgets.Widgets
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurrlookApp(tab: Int, mode: ThemeMode, onTab: (Int) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    // Read once for all tabs. If each tab read it itself, a tab would open empty and fill in a frame later,
    // in the middle of the animations.
    val saved = remember { Store.data(context) }.collectAsState(initial = null)
    // Whatever you change in the app shows on the widgets straight away.
    LaunchedEffect(Unit) {
        // Photo widgets redraw only when an album or a photo setting changed, so a new price or bus
        // time doesn't move them to another photo.
        var photos = Store.get(context).photoLook()
        Store.data(context).drop(1).collectLatest { st ->
            delay(800)
            Widgets.redraw(context)
            val now = st.photoLook()
            if (now != photos) {
                photos = now
                Widgets.redrawPhotos(context)
            }
        }
    }
    CompositionLocalProvider(LocalOpenSettings provides { settings = true }, LocalSnackbar provides snackbar) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = { PillBar(tab, onTab) },
        ) { padding ->
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(padding)) {
                // As drafted: the page slides a little toward the tab you tapped and fades in.
                AnimatedContent(
                    tab,
                    transitionSpec = {
                        val dir = if (targetState > initialState) 1 else -1
                        (fadeIn(tween(260, delayMillis = 60)) + slideInHorizontally(tween(300, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { w -> dir * (w / 24) }) togetherWith
                            (fadeOut(tween(140)) + slideOutHorizontally(tween(200)) { w -> -dir * (w / 24) })
                    },
                    label = "tab",
                ) { t ->
                    saved.value?.let { s ->
                        when (t) {
                            0 -> StocksScreen(s)
                            1 -> PhotosScreen(s)
                            2 -> TransitScreen(s)
                            else -> LunarScreen(s)
                        }
                    }
                }
            }
        }
    }

    if (settings) {
        ModalBottomSheet(onDismissRequest = { settings = false }, containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Settings", style = MaterialTheme.typography.headlineSmall)
                Overline("Theme")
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
                        ) { Text(m.label) }
                    }
                }
                Hint("System follows your phone's dark mode. The widgets on your home screen use the same choice.")
                Overline("LTA DataMall key", Modifier.padding(top = 8.dp))
                KeyRow()
                Overline("Google Drive backup", Modifier.padding(top = 8.dp))
                BackupSettings()
                Overline("Backup file", Modifier.padding(top = 8.dp))
                BackupFileSettings()
                if (saved.value?.pets.orEmpty().isNotEmpty()) {
                    Overline("Pet album", Modifier.padding(top = 8.dp))
                    PetAlbumRow(saved.value?.gifts.orEmpty().count { it.value > 0 })
                }
                Overline("Lock screen widget", Modifier.padding(top = 8.dp))
                LockStatus()
                Overline("About", Modifier.padding(top = 8.dp))
                val version = remember {
                    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
                }
                Hint("Purr Widgets $version · prices from Yahoo Finance's free feed, buses and alerts from LTA DataMall")
                Credit(Modifier.fillMaxWidth().padding(top = 12.dp))
            }
        }
    }
}

/** The same sign-off as thangkieu's other apps: "Made with ❤ by thangkieu" and the copyright line. */
@Composable
private fun Credit(modifier: Modifier = Modifier) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val credit = buildAnnotatedString {
        append("Made with ")
        withStyle(SpanStyle(color = MaterialTheme.colorScheme.error)) { append("❤") }
        append(" by ")
        withLink(
            LinkAnnotation.Url(
                "https://me.purrspective.uk",
                TextLinkStyles(SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)),
            ),
        ) { append("thangkieu") }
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

/** The bus times key: whether one is saved, and the box to change it, which opens on Change. */
@Composable
private fun KeyRow() {
    val context = LocalContext.current
    val state by Store.data(context).collectAsState(initial = null)
    val s = state ?: return
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint(
            if (s.ltaKey.isNotBlank()) "Saved. Bus times and MRT alerts come from LTA DataMall."
            else "Bus times and MRT alerts need a free key from LTA DataMall (datamall.lta.gov.sg).",
            Modifier.weight(1f),
        )
        androidx.compose.material3.OutlinedButton(onClick = { open = !open }) { Text(if (open) "Close" else if (s.ltaKey.isNotBlank()) "Change" else "Add") }
    }
    if (open) KeyEditor(s, onSaved = { open = false })
}

/** How many gifts your pets have given you, with a button to see them. */
@Composable
private fun PetAlbumRow(found: Int) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint("$found of ${Gift.entries.size} gifts found. Your pet leaves one the morning after a good day.", Modifier.weight(1f))
        androidx.compose.material3.OutlinedButton(onClick = { context.startActivity(PetAlbumActivity.open(context)) }) { Text("Open") }
    }
}

/** Whether the tap-to-lock widget can work yet, with a button to the setup steps. */
@Composable
private fun LockStatus() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(LockAdmin.isOn(context)) }
    // Read again each time you come back from Settings.
    LifecycleResumeEffect(Unit) {
        on = LockAdmin.isOn(context)
        onPauseOrDispose { }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Hint(
            if (on) "Ready. Tap the Lock screen widget to lock your phone."
            else "Switch it on once before the Lock screen widget can lock your phone.",
            Modifier.weight(1f),
        )
        Button(onClick = { context.startActivity(LockActivity.guide(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) {
            Text(if (on) "Steps" else "Set up")
        }
    }
}
