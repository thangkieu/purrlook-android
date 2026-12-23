package com.thangkieu.purrlook.widgets

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thangkieu.purrlook.core.Gift
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.ui.Hint
import com.thangkieu.purrlook.ui.PurrlookTheme
import com.thangkieu.purrlook.ui.Section

/** What your pets have given you. Opened from the pet's name on the widget, and from Settings. */
class PetAlbumActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val state by remember { Store.data(this) }.collectAsState(initial = null)
            val s = state ?: return@setContent
            PurrlookTheme(s.themeMode.isDark(isSystemInDarkTheme())) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Album(s.gifts) }
            }
        }
    }

    companion object {
        fun open(context: Context) = Intent(context, PetAlbumActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

@Composable
private fun Album(found: Map<Gift, Int>) {
    val (treats, gifts) = Gift.entries.partition { it.occasion != null }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Pet album", style = MaterialTheme.typography.headlineSmall)
        Hint("${found.count { it.value > 0 }} of ${Gift.entries.size} found")
        Section("Little gifts") {
            Hint("Feed your pet and play with it or clean it on the same day, and it leaves a gift the next morning. Tap the gift on the widget to keep it.")
            Shelf(gifts, found)
        }
        Section("Festive treats") {
            Hint("One waits on each holiday and for two days after.")
            Shelf(treats, found)
        }
    }
}

@Composable
private fun Shelf(gifts: List<Gift>, found: Map<Gift, Int>) {
    gifts.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { gift ->
                val count = found[gift] ?: 0
                Column(Modifier.weight(1f).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Only its shape until you have one.
                    Image(
                        painterResource(PetArt.of(gift)),
                        contentDescription = null,
                        colorFilter = if (count == 0) ColorFilter.tint(MaterialTheme.colorScheme.onSurface) else null,
                        modifier = Modifier.size(72.dp).alpha(if (count == 0) 0.14f else 1f),
                    )
                    val name = if (count == 0) gift.occasion ?: "Not found yet" else gift.label.replaceFirstChar { it.uppercase() } + if (count > 1) " ×$count" else ""
                    Text(
                        name,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (count == 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
