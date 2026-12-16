package com.thangkieu.purrlook.ui

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.core.Album
import com.thangkieu.purrlook.data.Photos
import com.thangkieu.purrlook.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotosScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Store.data(context).collectAsState(initial = null)
    val s = state ?: return
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val album = s.albums.firstOrNull { it.id == selectedId } ?: s.albums.firstOrNull()
    var naming by remember { mutableStateOf<Album?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    var deletingAlbum by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { uris ->
        val target = album ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        importing = true
        scope.launch {
            val names = Photos.import(context, uris)
            Store.update(context) { st ->
                st.copy(albums = st.albums.map { if (it.id == target.id) it.copy(photos = it.photos + names) else it })
            }
            importing = false
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("Photos", "${s.albums.sumOf { it.photos.size }} photos in ${s.albums.size} albums")
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                s.albums.forEach { a ->
                    Pill(
                        selected = a.id == album?.id,
                        onClick = { selectedId = a.id },
                        label = { Text("${a.name} · ${a.photos.size}") },
                    )
                }
                Pill(selected = false, onClick = { naming = Album(UUID.randomUUID().toString(), "") }, label = { Text("+ New album") })
            }
            if (album != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { naming = album }) { Text("Rename") }
                    if (s.albums.size > 1) TextButton(onClick = { deletingAlbum = true }) { Text("Delete album") }
                }
            }
        }
        if (album != null) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PhotoGrid(album, importing, onAdd = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                }, onHold = { removing = it })
                Hint("Add opens Android's photo picker, so Purrlook only sees the photos you choose. It keeps a smaller copy of each one. Hold a photo to remove it.")
            }
        }
        Section("Slideshow", Modifier.padding(top = 6.dp)) {
            Toggle("Slide by itself", "While the home screen is showing, about every 12 seconds", s.slideAuto) { v ->
                scope.launch { Store.update(context) { it.copy(slideAuto = v) } }
            }
            Toggle("Shuffle", "Off shows photos in the order you added them", s.shuffle) { v ->
                scope.launch { Store.update(context) { it.copy(shuffle = v) } }
            }
            Toggle("Fill the widget", "Off shows the whole photo", s.fill) { v ->
                scope.launch { Store.update(context) { it.copy(fill = v) } }
            }
            Hint("Each photo widget can show its own album. Hold the widget and choose its settings to switch.")
        }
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
                    selectedId = a.id
                    naming = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { naming = null }) { Text("Cancel") } },
        )
    }

    removing?.let { name ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove this photo?") },
            text = { Text("It goes from this album and its widgets. The original stays in your gallery.") },
            confirmButton = {
                TextButton(onClick = {
                    val target = album
                    scope.launch {
                        Store.update(context) { st ->
                            st.copy(albums = st.albums.map { if (it.id == target?.id) it.copy(photos = it.photos - name) else it })
                        }
                        val stillUsed = Store.get(context).albums.any { name in it.photos }
                        if (!stillUsed) Photos.delete(context, listOf(name))
                    }
                    removing = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Keep") } },
        )
    }

    if (deletingAlbum && album != null) {
        AlertDialog(
            onDismissRequest = { deletingAlbum = false },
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
                    selectedId = null
                    deletingAlbum = false
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deletingAlbum = false }) { Text("Keep") } },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhotoGrid(album: Album, importing: Boolean, onAdd: () -> Unit, onHold: (String) -> Unit) {
    val cells = album.photos.map { it as String? } + listOf(null)
    cells.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { name ->
                val edge = MaterialTheme.colorScheme.outline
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
                        .combinedClickable(
                            onClick = { if (name == null) onAdd() },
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
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Hint(subtitle)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
