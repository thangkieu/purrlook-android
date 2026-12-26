package com.thangkieu.purrlook.ui

import android.os.SystemClock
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
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import com.thangkieu.purrlook.core.CoverSettings
import com.thangkieu.purrlook.core.CoverTap
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.Widgets
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

@Composable
fun PurrlookApp(tab: Int, mode: ThemeMode, onOverPhoto: (Boolean) -> Unit = {}, onTab: (Int) -> Unit) {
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
        var drawn = Store.get(context)
        var photos = drawn.photoLook()
        Store.data(context).drop(1).collectLatest { st ->
            delay(800)
            // The cover is only in the app, so changing it leaves the widgets alone.
            if (st.sameOnWidgets(drawn)) return@collectLatest
            Widgets.redraw(context)
            drawn = st
            val now = st.photoLook()
            if (now != photos) {
                photos = now
                Widgets.redrawPhotos(context)
            }
        }
    }
    var covers by rememberSaveable { mutableStateOf(false) }
    // While you place a cover or a video is made ready.
    var coverBusy by remember { mutableStateOf(CoverBusy.No) }
    val load by rememberCoverLoad(saved.value)
    val look = load.look
    val choices = saved.value?.covers ?: CoverSettings()
    val scope = rememberCoroutineScope()
    // A new picture slides in when you tapped for it, while the hourly or daily change fades.
    val tappedAt = remember { longArrayOf(Long.MIN_VALUE / 2) }
    val header = rememberCoverHeader()
    val nextCover = {
        tappedAt[0] = SystemClock.uptimeMillis()
        scope.launch { Store.update(context) { it.copy(covers = it.covers.next(System.currentTimeMillis())) } }
        Unit
    }
    val turns = look != null && choices.list.size > 1
    val cover = CoverShow(
        header,
        own = look != null,
        open = { covers = true },
        onTap = when {
            choices.tap == CoverTap.Nothing -> null
            choices.tap == CoverTap.Next && turns -> nextCover
            else -> ({ covers = true })
        },
        next = nextCover.takeIf { turns },
        tapName = if (choices.tap == CoverTap.Next && turns) "Next cover" else "Open your covers",
        name = "Cover, ${if (look?.video != null) "video" else "photo"} ${choices.list.indexOfFirst { it.id == look?.ref?.id } + 1} of ${choices.list.size}",
    )
    WatchCovers()
    val overPhoto = coverBusy == CoverBusy.Placing || (look != null && !header.hidden)
    LaunchedEffect(overPhoto) { onOverPhoto(overPhoto) }

    PurrlookTheme(LocalDark.current, photoSeed = look?.seed?.takeIf { choices.match }) {
        CompositionLocalProvider(LocalOpenSettings provides { settings = true }, LocalSnackbar provides snackbar, LocalCover provides cover) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                if (look != null) {
                    CoverGround(look)
                    CoverPicture(
                        header, look, choices.dim, choices.blur,
                        resting = settings || covers || coverBusy != CoverBusy.No,
                        slide = { SystemClock.uptimeMillis() - tappedAt[0] < 3000 },
                    )
                }
                Scaffold(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onBackground,
                    snackbarHost = { SnackbarHost(snackbar) },
                    bottomBar = { PillBar(tab, onTab) },
                ) { padding ->
                    // Each page keeps clear of the status bar itself, because a photo goes under it.
                    val side = LocalLayoutDirection.current
                    Box(Modifier.fillMaxSize().padding(start = padding.calculateStartPadding(side), end = padding.calculateEndPadding(side), bottom = padding.calculateBottomPadding())) {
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
                            CompositionLocalProvider(LocalTabActive provides (transition.targetState == EnterExitState.Visible)) {
                                // Waits for your cover too, so the painted one never flashes first.
                                saved.value?.takeIf { load.ready }?.let { s ->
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
                saved.value?.let { s ->
                    CoverEditor(s.covers, look, sheet = covers, onSheet = { covers = it }, onBusy = { coverBusy = it })
                }
            }
        }

        if (settings) {
            SettingsSheet(saved.value, mode, onCovers = { settings = false; covers = true }, onClose = { settings = false })
        }
    }
}
