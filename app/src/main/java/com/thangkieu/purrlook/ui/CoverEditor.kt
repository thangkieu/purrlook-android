package com.thangkieu.purrlook.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.AppState
import com.thangkieu.purrlook.core.CoverChange
import com.thangkieu.purrlook.core.CoverRef
import com.thangkieu.purrlook.core.Covers
import com.thangkieu.purrlook.core.dragged
import com.thangkieu.purrlook.data.CoverFiles
import com.thangkieu.purrlook.data.Store
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** When Purr Widgets was last on screen, or null if it has just started. */
private var leftAt: Long? = null

/** Runs while the app is on screen: moves on to your next cover when it's time. */
@Composable
fun WatchCovers() {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            // A short trip away, such as to the photo picker or turning the phone, doesn't count as opening the app again.
            var opened = leftAt.let { it == null || System.currentTimeMillis() - it > 30_000 }
            try {
                while (true) {
                    val now = System.currentTimeMillis()
                    // Saving redraws the widgets, so it only saves when there is a change.
                    if (Store.get(context).let { it.nextCoverIfDue(now, opened) !== it }) {
                        val open = opened
                        Store.update(context) { it.nextCoverIfDue(now, open) }
                    }
                    opened = false
                    delay(60_000)
                }
            } finally {
                leftAt = System.currentTimeMillis()
            }
        }
    }
}

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

/**
 * Everything for changing the cover, over the tabs: the sheet with your covers ([sheet]), Android's picker, the
 * wait while a video is made ready, and the screen where you place a new one. [onBusy] says when the last two show.
 */
@Composable
fun CoverEditor(s: AppState, look: CoverLook?, sheet: Boolean, onSheet: (Boolean) -> Unit, onBusy: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // What you just picked, as addresses. Kept while a video is made ready, so turning the phone starts that again instead of losing it.
    var picked by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    // How far the video being made ready is, or null when there is none.
    var preparing by remember { mutableStateOf<Float?>(null) }
    var placing by rememberSaveable { mutableStateOf(false) }
    // The new cover being placed, by the time it was picked, or 0 when you move the one on show.
    var newId by rememberSaveable { mutableStateOf(0L) }
    LaunchedEffect(preparing != null || placing) { onBusy(preparing != null || placing) }
    LaunchedEffect(placing) {
        // Lets go of the new picture once its screen has slid away.
        if (!placing) { delay(400); newId = 0 }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Covers.MAX)) { uris ->
        if (uris.isNotEmpty()) picked = ArrayList(uris.map { it.toString() })
    }
    // One photo or video goes to the placing screen first; several are added at once and can be placed later.
    LaunchedEffect(picked) {
        val uris = picked.map { Uri.parse(it) }
        if (uris.isEmpty()) return@LaunchedEffect
        try {
            if (uris.size == 1) {
                val video = CoverVideo.isVideo(context, uris[0])
                if (video) preparing = 0f
                val taken = when {
                    video -> CoverVideo.importPending(context, uris[0]) { preparing = it }
                    CoverFiles.importPending(context, uris[0]) -> CoverVideo.Taken.Whole
                    else -> CoverVideo.Taken.Failed
                }
                if (taken == CoverVideo.Taken.Failed) {
                    toast(context, "Purr Widgets couldn't open that ${if (video) "video" else "photo"}. Try another one.")
                } else {
                    newId = System.currentTimeMillis()
                    onSheet(false)
                    placing = true
                    if (taken == CoverVideo.Taken.Trimmed) toast(context, "Purr Widgets kept the first ${CoverVideo.MAX_SECONDS} seconds")
                }
            } else {
                val room = Covers.MAX - Store.get(context).covers.size
                val stamp = System.currentTimeMillis()
                val tried = mutableListOf<String>()
                val added = mutableListOf<CoverRef>()
                var trimmed = false
                try {
                    uris.take(room).forEachIndexed { i, uri ->
                        val id = (stamp + i).toString()
                        tried += id
                        val ok = if (CoverVideo.isVideo(context, uri)) {
                            preparing = 0f
                            val taken = CoverVideo.import(context, uri, id) { preparing = it }
                            if (taken == CoverVideo.Taken.Trimmed) trimmed = true
                            taken != CoverVideo.Taken.Failed
                        } else {
                            preparing = null
                            CoverFiles.import(context, uri, id)
                        }
                        if (ok) added += CoverRef(id)
                    }
                    Store.update(context) { it.withCovers(added, System.currentTimeMillis()) }
                } catch (e: CancellationException) {
                    tried.forEach { CoverFiles.delete(context, it) }
                    throw e
                }
                when {
                    uris.size > room -> toast(context, "Purr Widgets keeps up to ${Covers.MAX} covers, so some were left out")
                    added.size < uris.size -> toast(context, "Purr Widgets couldn't open some of those")
                    trimmed -> toast(context, "Purr Widgets kept the first ${CoverVideo.MAX_SECONDS} seconds of longer videos")
                }
            }
        } finally {
            preparing = null
        }
        picked = arrayListOf()
    }
    val choose = {
        if (s.covers.size >= Covers.MAX) toast(context, "Purr Widgets keeps up to ${Covers.MAX} covers. Remove one first.")
        else picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }

    if (sheet) {
        CoverSheet(
            s,
            onAdd = choose,
            onShow = { id -> scope.launch { Store.update(context) { it.showingCover(id, System.currentTimeMillis()) } } },
            onPlace = { newId = 0; placing = true },
            onRemove = { id ->
                scope.launch {
                    Store.update(context) { it.withoutCover(id) }
                    withContext(Dispatchers.IO) { CoverFiles.delete(context, id) }
                }
            },
            onChange = { mode -> scope.launch { Store.update(context) { it.copy(coverChange = mode, coverChangedAt = System.currentTimeMillis()) } } },
            onClose = { onSheet(false) },
        )
    }

    preparing?.let { progress ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Getting your video ready") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Purr Widgets is making a small copy without sound, so it plays without using much battery.")
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { picked = arrayListOf() }) { Text("Cancel") } },
        )
    }

    val fresh by produceState<ImageBitmap?>(null, newId) {
        value = null
        if (newId != 0L) value = CoverFiles.load(CoverFiles.pendingStill(context))
    }
    val freshIsVideo = remember(newId) { newId != 0L && CoverFiles.pendingVideo(context).exists() }
    AnimatedVisibility(
        visible = placing,
        enter = slideInVertically(tween(380)) { it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(300)) { it } + fadeOut(tween(200)),
    ) {
        val isNew = newId != 0L
        PlaceCover(
            image = if (isNew) fresh else look?.image,
            initial = if (isNew) CoverRef(newId.toString()) else look?.ref ?: CoverRef(""),
            video = if (isNew) freshIsVideo else look?.video != null,
            onAnother = choose,
            onCancel = {
                placing = false
                if (isNew) CoverFiles.dropPending(context)
            },
            onUse = { ref ->
                placing = false
                scope.launch {
                    if (!isNew) Store.update(context) { it.placingCover(ref) }
                    else if (CoverFiles.commitPending(context, ref.id)) Store.update(context) { it.withCovers(listOf(ref), System.currentTimeMillis()) }
                    else toast(context, "Purr Widgets couldn't save that ${if (freshIsVideo) "video" else "photo"}. Try again.")
                }
            },
        )
    }
}

/** Your covers: pick which one shows, place or remove it, add more, and choose how often they change. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CoverSheet(
    s: AppState,
    onAdd: () -> Unit,
    onShow: (String) -> Unit,
    onPlace: () -> Unit,
    onRemove: (String) -> Unit,
    onChange: (CoverChange) -> Unit,
    onClose: () -> Unit,
) {
    val shown = s.cover
    PurrSheet("Cover", onClose, subtitle = "The picture at the top of every tab.") { close ->
        // The painted cat first, then yours, then the tile that adds one.
        val tiles = listOf(Covers.PAINTED) + s.covers.map { it.id } + if (s.covers.size < Covers.MAX) listOf(ADD) else emptyList()
        tiles.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { id ->
                    val m = Modifier.weight(1f)
                    when (id) {
                        ADD -> AddTile(m, onAdd)
                        Covers.PAINTED -> Tile(shown == null, "Painted cat", m, { onShow(id) }) {
                            Image(painterResource(R.drawable.ic_cat_calm_peek), contentDescription = null, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(0.7f))
                        }
                        else -> OwnTile(id, s.covers.indexOfFirst { it.id == id } + 1, id == shown?.id, m) { onShow(id) }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (shown != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { onPlace(); close() }, modifier = Modifier.weight(1f)) { Text("Move or zoom") }
                TextButton(onClick = { onRemove(shown.id) }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            }
        }
        if (shown != null && s.covers.size > 1) {
            Text("Change automatically", style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                CoverChange.entries.forEachIndexed { i, mode ->
                    SegmentedButton(
                        selected = s.coverChange == mode,
                        onClick = { onChange(mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, CoverChange.entries.size),
                        icon = {},
                    ) { Text(mode.label, maxLines = 1, softWrap = false) }
                }
            }
        }
        Hint(
            "Videos play without sound, up to ${CoverVideo.MAX_SECONDS} seconds, and only while Purr Widgets is open. " +
                (if (s.covers.size > 1) "" else "Pick several and they can take turns. ") +
                "Copies stay on this phone and aren't part of your backups.",
        )
    }
}

private const val ADD = "add"

@Composable
private fun Tile(on: Boolean, name: String, modifier: Modifier, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier
            .aspectRatio(1f)
            .then(if (on) Modifier.border(2.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp)).padding(5.dp) else Modifier)
            .clip(RoundedCornerShape(if (on) 13.dp else 18.dp))
            .background(pastel(1))
            .clickable(onClick = onClick)
            .semantics { selected = on; contentDescription = name },
        content = content,
    )
}

@Composable
private fun OwnTile(id: String, number: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val image by produceState<ImageBitmap?>(null, id) { value = CoverFiles.load(CoverFiles.still(context, id), small = true) }
    val video = remember(id) { CoverFiles.video(context, id).exists() }
    Tile(on, if (video) "Video $number" else "Photo $number", modifier, onClick) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (video) Icon(
            Icons.Filled.PlayArrow,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(24.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(3.dp),
        )
    }
}

@Composable
private fun AddTile(modifier: Modifier, onAdd: () -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier.aspectRatio(1f).clip(RoundedCornerShape(18.dp)).dashedBorder(c.outline, RoundedCornerShape(18.dp)).clickable(onClick = onAdd),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, tint = c.primary, modifier = Modifier.size(24.dp))
        Text("Add photo\nor video", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = c.onSurface)
    }
}

/** Where you move and zoom a cover, in a frame of the cover's real size. [image] is a video's still if [video]. */
@Composable
internal fun PlaceCover(
    image: ImageBitmap?,
    initial: CoverRef,
    video: Boolean,
    onAnother: () -> Unit,
    onCancel: () -> Unit,
    onUse: (CoverRef) -> Unit,
) {
    BackHandler(onBack = onCancel)
    var ref by remember(image, initial.id) { mutableStateOf(initial) }
    // A Surface, so taps don't reach the tab under it.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.systemBarsPadding().padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                Text(if (video) "Place your video" else "Place your photo", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                TextButton(onClick = onAnother) { Text("Choose another") }
            }
            Column(Modifier.weight(1f).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(coverHeight()).clip(MaterialTheme.shapes.large)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .semantics { contentDescription = "Cover preview" }
                        .pointerInput(image) {
                            if (image != null) detectTransformGestures { _, pan, zoom, _ ->
                                ref = ref.dragged(image.width, image.height, size.width.toFloat(), size.height.toFloat(), pan.x, pan.y, zoom)
                            }
                        },
                ) {
                    if (image != null) Canvas(Modifier.fillMaxSize()) { drawCover(image, ref) }
                }
                Hint("Drag to move, pinch to zoom.", Modifier.padding(horizontal = 6.dp))
            }
            Box(Modifier.padding(horizontal = 16.dp)) {
                SheetButton(if (video) "Use this video" else "Use this photo", onClick = { onUse(ref) }, enabled = image != null)
            }
        }
    }
}
