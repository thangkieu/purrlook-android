package com.thangkieu.purrlook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.Widgets
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop

private val tabs = listOf("Stocks", "Photos", "Trains and buses")
private val tabIcons = listOf(R.drawable.ic_tab_stocks, R.drawable.ic_tab_photos, R.drawable.ic_tab_transit)

@Composable
fun PurrlookApp(tab: Int, onTab: (Int) -> Unit) {
    val context = LocalContext.current
    // Whatever you change in the app shows on the widgets straight away.
    LaunchedEffect(Unit) {
        Store.data(context).drop(1).collectLatest {
            delay(800)
            Widgets.redraw(context)
        }
    }
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { onTab(i) },
                        icon = { Icon(painterResource(tabIcons[i]), contentDescription = null) },
                        label = { Text(label, fontSize = 12.sp, fontWeight = if (tab == i) FontWeight.Bold else FontWeight.Normal) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                0 -> StocksScreen()
                1 -> PhotosScreen()
                else -> TransitScreen()
            }
        }
    }
}
