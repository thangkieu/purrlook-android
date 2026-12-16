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
        PurrScreen("Photos", "${s.albums.sumOf { it.photos.size }} photos in ${s.albums.size} albums") {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Albums", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    AddButton("New album") { naming = Album(UUID.randomUUID().toString(), "") }
                }
                ListCard {
                    if (s.albums.isEmpty()) {
                        Hint("Tap + to make an album.", Modifier.padding(16.dp))
                    } else {
                        ReorderList(
                            items = s.albums,
                            key = { it.id },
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
                }
                if (s.albums.isNotEmpty()) {
                    Hint(
                        "Tap an album to see and add photos." +
                            (if (s.albums.size > 1) " Swipe left to delete it, or hold ⋮⋮ and drag to change the order." else ""),
                        Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
            Section("New photo widgets", Modifier.padding(top = 6.dp), contentPadding = 0.dp) {
                Toggle("Slide by itself", "Every 12 seconds while the widget is on screen", s.slideAuto) { v ->
                    scope.launch { Store.update(context) { it.copy(slideAuto = v) } }
                }
                RowDivider()
                Toggle("Shuffle", "Off shows photos in the order you added them", s.shuffle) { v ->
                    scope.launch { Store.update(context) { it.copy(shuffle = v) } }
                }
                RowDivider()
                Toggle("Fill the widget", "Off shows the whole photo", s.fill) { v ->
                    scope.launch { Store.update(context) { it.copy(fill = v) } }
                }
                Hint("These are where a new widget starts. Each photo widget keeps its own album, fit, timing and order: hold the widget and choose its settings to change them.", Modifier.padding(16.dp))
            }
        }
    }

    deleting?.let { a ->
        DeleteAlbumDialog(a, onDismiss = { deleting = null }, onDeleted = { deleting = null })
    }

    naming?.let { a ->
        var name by remember(a.id) { mutableStateOf(a.name) }
        AlertDialog(
            onDismissRequest = { naming = null },
            title = { Text(if (a.name.isEmpty()) "New album" else "Rename album") },
            text = { OutlinedTextField(colors = fieldColors(), shape = FieldShape, value = name, onValueChange = { name = it }, singleLine = true, placeholder = { Text("Family") }) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val clean = name.trim()
                    scope.launch {
                        Store.update(context) { st ->
                            if (st.albums.any { it.id == a.id }) st.copy(albums = st.albums.map { if (it.id == a.id) it.copy(name = clean) else it })
                            else st.copy(albums = st.albums + Album(a.id, clean))
                        }
                    }
                    openId = a.id
                    naming = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { naming = null }) { Text("Cancel") } },
        )
    }
}

/** One album in the list: its name and count, then its first four photos and "+N" for the rest. */
@Composable
private fun AlbumRow(album: Album) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(album.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Hint(if (album.photos.size == 1) "1 photo" else "${album.photos.size} photos")
        }
        if (album.photos.isEmpty()) {
            Hint("No photos yet. Tap to add some.")
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                album.photos.take(4).forEach { name ->
                    Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                        Thumb(name)
                    }
                }
                val more = album.photos.size - 4
                if (more > 0) {
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("+$more", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                // Keep the squares the same size in an album with few photos.
                repeat(5 - album.photos.size.coerceAtMost(4) - (if (more > 0) 1 else 0)) { Spacer(Modifier.weight(1f)) }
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
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            title = { Text(if (count == 1) "Remove 1 photo?" else "Remove $count photos?") },
            text = { Text("They go from this album and its widgets. The originals stay in your gallery.") },
            confirmButton = {
                TextButton(onClick = {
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
                    confirmRemove = false
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Keep") } },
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
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Delete, contentDescription = null) },
        title = { Text("Delete ${album.name}?") },
        text = { Text("Its ${album.photos.size} copies are removed from Purrlook. The originals stay in your gallery.") },
        confirmButton = {
            TextButton(onClick = {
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
                onDeleted()
            }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Keep") } },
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
