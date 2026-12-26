package com.thangkieu.purrlook.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.Widgets
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

@Composable
fun PurrlookApp(tab: Int, mode: ThemeMode, onTab: (Int) -> Unit) {
    val context = LocalContext.current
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
    var covers by rememberSaveable { mutableStateOf(false) }
    // True while you place a cover or a video is made ready.
    var coverBusy by remember { mutableStateOf(false) }
    val coverLoad by rememberCoverLoad(saved.value)
    val cover = CoverShow(coverLoad, resting = settings || covers || coverBusy) { covers = true }
    WatchCovers()
    CompositionLocalProvider(LocalOpenSettings provides { settings = true }, LocalSnackbar provides snackbar, LocalCover provides cover) {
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
                    val settled = transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
                    saved.value?.let { s ->
                        CompositionLocalProvider(LocalTabSettled provides settled) {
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
    }

    if (settings) {
        SettingsSheet(saved.value, mode, onCovers = { settings = false; covers = true }, onClose = { settings = false })
    }
    saved.value?.let { s ->
        CoverEditor(s, coverLoad.look, sheet = covers, onSheet = { covers = it }, onBusy = { coverBusy = it })
    }
}
