package com.thangkieu.purrlook.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.core.Album
import com.thangkieu.purrlook.data.Photos
import com.thangkieu.purrlook.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Photos: your albums as a list, each with its first four photos. Tap an album to see all its photos,
 * add more, or hold a photo to select photos and remove them.
 */
@Composable
fun PhotosScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Store.data(context).collectAsState(initial = null)
    val s = state ?: return
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var naming by remember { mutableStateOf<Album?>(null) }
    var deleting by remember { mutableStateOf<Album?>(null) }

    val open = s.albums.firstOrNull { it.id == openId }
    if (open != null) {
        AlbumPage(open, canDelete = s.albums.size > 1, onBack = { openId = null }, onRename = { naming = open })
    } else {
        val photos = s.albums.sumOf { it.photos.size }
        val albums = if (s.albums.size == 1) "1 album" else "${s.albums.size} albums"
        // As drafted: a round ink + for a new album, each album as a white card with its first photos,
        // then the settings new photo widgets start with.
        PurrScreen(
            "Photos",
            "${if (photos == 1) "1 photo" else "$photos photos"} in $albums",
            actions = { AddButton("New album") { naming = Album(UUID.randomUUID().toString(), "") } },
        ) {
            if (s.albums.isEmpty()) {
                AddCard("New album") { naming = Album(UUID.randomUUID().toString(), "") }
            } else {
                ReorderList(
                    items = s.albums,
                    key = { it.id },
                    cards = true,
                    cardPadding = PaddingValues(14.dp),
                    onReorder = { ids ->
                        scope.launch {
                            Store.update(context) { st -> st.copy(albums = ids.mapNotNull { id -> st.albums.firstOrNull { it.id == id } } + st.albums.filter { it.id !in ids }) }
                        }
                    },
                    // Deleting an album removes its photo copies, so it asks first.
                    onDelete = if (s.albums.size > 1) ({ a -> deleting = a; false }) else null,
                    onClick = { openId = it.id },
                ) { a -> AlbumRow(a) }
            }
            Section("New photo widgets", contentPadding = 0.dp) {
                Column {
                    Toggle("Slide by itself", "Every 12 seconds", s.slideAuto) { v ->
                        scope.launch { Store.update(context) { it.copy(slideAuto = v) } }
                    }
                    RowDivider()
                    Toggle("Shuffle", "Off keeps the order you added", s.shuffle) { v ->
                        scope.launch { Store.update(context) { it.copy(shuffle = v) } }
                    }
                    RowDivider()
                    Toggle("Fill the widget", "Off shows the whole photo", s.fill) { v ->
                        scope.launch { Store.update(context) { it.copy(fill = v) } }
                    }
                }
            }
            Hint(
                "Tap an album to add photos." + (if (s.albums.size > 1) " Hold one to move it, swipe left to delete it." else "") +
                    " Each photo widget keeps its own settings: hold the widget to change them.",
                Modifier.padding(horizontal = 6.dp),
            )
        }
    }

    deleting?.let { a ->
        DeleteAlbumDialog(a, onDismiss = { deleting = null }, onDeleted = { deleting = null })
    }

    naming?.let { a ->
        NameSheet(
            title = if (a.name.isEmpty()) "New album" else "Rename album",
            initial = a.name,
            placeholder = "Family",
            onSave = { clean ->
                scope.launch {
                    Store.update(context) { st ->
                        if (st.albums.any { it.id == a.id }) st.copy(albums = st.albums.map { if (it.id == a.id) it.copy(name = clean) else it })
                        else st.copy(albums = st.albums + Album(a.id, clean))
                    }
                }
                openId = a.id
            },
            onClose = { naming = null },
        )
    }
}

/** One album in the list: its name and count, then its first four photos and "+N" for the rest. */
@Composable
private fun AlbumRow(album: Album) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(album.name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(if (album.photos.size == 1) "1 photo" else "${album.photos.size} photos", style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (album.photos.isEmpty()) {
            Hint("No photos yet. Tap to add some.")
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // Four squares as drafted; with more photos the last one says how many more.
                val more = album.photos.size - 4
                album.photos.take(4).forEachIndexed { i, name ->
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                        Thumb(name)
                        if (i == 3 && more > 0) {
                            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                                Text("+${more + 1}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = Color.White)
                            }
                        }
                    }
                }
                // Keep the squares the same size in an album with few photos.
                repeat(4 - album.photos.size.coerceAtMost(4)) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** All of an album's photos. Tap Add for more; hold a photo to start selecting, then remove the selected ones. */
@Composable
private fun AlbumPage(album: Album, canDelete: Boolean, onBack: () -> Unit, onRename: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember(album.id) { mutableStateOf(emptySet<String>()) }
    var selecting by remember(album.id) { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    var deletingAlbum by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }

    BackHandler {
        if (selecting) {
            selecting = false
            selected = emptySet()
        } else {
            onBack()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            val names = Photos.import(context, uris)
            Store.update(context) { st ->
                st.copy(albums = st.albums.map { if (it.id == album.id) it.copy(photos = it.photos + names) else it })
            }
            importing = false
        }
    }

    PurrScreen(
        title = if (selecting) "${selected.size} selected" else album.name,
        subtitle = if (selecting) null else if (album.photos.size == 1) "1 photo" else "${album.photos.size} photos",
        settings = false,
        navigation = {
            IconButton(onClick = {
                if (selecting) {
                    selecting = false
                    selected = emptySet()
                } else {
                    onBack()
                }
            }) {
                Icon(
                    if (selecting) Icons.Filled.Close else Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = if (selecting) "Stop selecting" else "Back to albums",
                )
            }
        },
        actions = {
            if (selecting) {
                IconButton(enabled = selected.isNotEmpty(), onClick = { confirmRemove = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove selected", tint = if (selected.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                ChipMenu("album", onRename = onRename, onDelete = if (canDelete) ({ deletingAlbum = true }) else null)
            }
        },
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            PhotoGrid(
                album = album,
                importing = importing,
                selecting = selecting,
                selected = selected,
                onAdd = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onTap = { name -> if (selecting) selected = if (name in selected) selected - name else selected + name },
                onHold = { name ->
                    selecting = true
                    selected = selected + name
                },
            )
            Hint(
                if (selecting) "Tap photos to select them, then tap the bin to remove them. The originals stay in your gallery."
                else "Add opens Android's photo picker, so Purrlook only sees the photos you choose. Hold a photo to select photos to remove.",
            )
        }
    }

    if (confirmRemove) {
        val count = selected.size
        ConfirmSheet(
            title = if (count == 1) "Remove 1 photo?" else "Remove $count photos?",
            text = "They go from this album and its widgets. The originals stay in your gallery.",
            confirm = "Remove",
            onConfirm = {
                val gone = selected
                scope.launch {
                    Store.update(context) { st ->
                        st.copy(albums = st.albums.map { if (it.id == album.id) it.copy(photos = it.photos - gone) else it })
                    }
                    val used = Store.get(context).albums.flatMap { it.photos }.toSet()
                    Photos.delete(context, gone.filter { it !in used })
                }
                selected = emptySet()
                selecting = false
            },
            onClose = { confirmRemove = false },
        )
    }

    if (deletingAlbum) {
        DeleteAlbumDialog(album, onDismiss = { deletingAlbum = false }, onDeleted = { deletingAlbum = false; onBack() })
    }
}

/** Asks before deleting an album, since its photo copies go with it. */
@Composable
private fun DeleteAlbumDialog(album: Album, onDismiss: () -> Unit, onDeleted: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var done by remember { mutableStateOf(false) }
    ConfirmSheet(
        title = "Delete ${album.name}?",
        text = "Its ${album.photos.size} copies are removed from Purrlook. The originals stay in your gallery.",
        confirm = "Delete",
        onConfirm = {
            done = true
            scope.launch {
                Store.update(context) { st ->
                    st.copy(
                        albums = st.albums.filter { it.id != album.id },
                        widgetAlbum = st.widgetAlbum.filterValues { it != album.id },
                    )
                }
                val used = Store.get(context).albums.flatMap { it.photos }.toSet()
                Photos.delete(context, album.photos.filter { it !in used })
            }
        },
        onClose = { if (done) onDeleted() else onDismiss() },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoGrid(
    album: Album,
    importing: Boolean,
    selecting: Boolean,
    selected: Set<String>,
    onAdd: () -> Unit,
    onTap: (String) -> Unit,
    onHold: (String) -> Unit,
) {
    // The Add tile comes first, so it's easy to reach in a long album; it hides while selecting.
    val cells = (if (selecting) emptyList() else listOf<String?>(null)) + album.photos
    cells.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { name ->
                val edge = MaterialTheme.colorScheme.outline
                val picked = name != null && name in selected
                Box(
                    Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp))
                        .then(
                            if (name == null) {
                                Modifier.drawBehind {
                                    val w = 2.dp.toPx()
                                    drawRoundRect(
                                        edge,
                                        topLeft = Offset(w / 2, w / 2),
                                        size = Size(size.width - w, size.height - w),
                                        cornerRadius = CornerRadius(10.dp.toPx()),
                                        style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                                    )
                                }
                            } else {
                                Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
                            },
                        )
                        .then(if (picked) Modifier.border(BorderStroke(3.dp, MaterialTheme.colorScheme.primary), RoundedCornerShape(10.dp)) else Modifier)
                        .combinedClickable(
                            onClick = { if (name == null) onAdd() else onTap(name) },
                            onLongClick = { if (name != null) onHold(name) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (name == null) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (!importing) Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(if (importing) "Adding…" else "Add", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    } else {
                        Thumb(name)
                        if (selecting) {
                            Box(Modifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.TopEnd) {
                                if (picked) {
                                    Icon(
                                        Icons.Filled.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp).background(Color.White, CircleShape),
                                    )
                                } else {
                                    Box(Modifier.size(22.dp).border(2.dp, Color.White, CircleShape))
                                }
                            }
                        }
                    }
                }
            }
            repeat(3 - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Thumb(name: String) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, name) {
        value = withContext(Dispatchers.IO) { Photos.load(context, name, 300) }
    }
    bitmap?.let {
        Image(it.asImageBitmap(), contentDescription = "Photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}

@Composable
internal fun Toggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
    )
}
