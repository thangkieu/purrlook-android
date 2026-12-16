package com.thangkieu.purrlook.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.thangkieu.purrlook.MainActivity

internal fun openApp(context: Context, tab: Int) =
    Intent(context, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_TAB, tab)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

@Composable
internal fun RefreshButton() {
    Box(
        modifier = GlanceModifier.size(28.dp).cornerRadius(14.dp).background(Look.chip).clickable(actionRunCallback<RefreshCallback>()),
        contentAlignment = Alignment.Center,
    ) {
        Text("↻", style = TextStyle(color = Look.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold))
    }
}
