package com.thangkieu.purrlook.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.CircularProgressIndicator
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.size
import androidx.glance.ColorFilter
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import com.thangkieu.purrlook.MainActivity
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.data.Here
import com.thangkieu.purrlook.work.Kind
import androidx.glance.action.actionParametersOf

internal fun openApp(context: Context, tab: Int) =
    Intent(context, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_TAB, tab)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

/**
 * [nearMe]: the tap also reads where the phone is. Once location is allowed that runs in [NearMeService],
 * with no screen; until then [NearMeActivity] opens so Android can ask.
 * [busy]: a refresh you started is running, so the arrow turns into a spinner. A widget can't show
 * Material 3's newer shape-morphing loading indicator, so this is Android's own spinner in the same colour.
 */
@Composable
internal fun RefreshButton(nearMe: Boolean = false, busy: Boolean = false, kind: Kind = Kind.Buses) {
    val context = LocalContext.current
    val tap = if (nearMe && Here.allowed(context)) {
        actionStartService(Intent(context, NearMeService::class.java).putExtra(NearMeService.EXTRA_KIND, kind.key), isForegroundService = true)
    } else if (nearMe) {
        actionStartActivity(
            Intent(context, NearMeActivity::class.java)
                .putExtra(NearMeService.EXTRA_KIND, kind.key)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
        )
    } else {
        actionRunCallback<RefreshCallback>(actionParametersOf(RefreshCallback.KIND to kind.key))
    }
    Box(
        modifier = GlanceModifier.size(30.dp).cornerRadius(15.dp).background(Look.chip).clickable(tap),
        contentAlignment = Alignment.Center,
    ) {
        // Same 30dp circle and 18dp icon as the stock widget's buttons.
        if (busy) {
            CircularProgressIndicator(color = Look.accent, modifier = GlanceModifier.size(18.dp))
        } else {
            Image(
                provider = ImageProvider(R.drawable.ic_refresh),
                contentDescription = context.getString(R.string.refresh),
                colorFilter = ColorFilter.tint(Look.accent),
                modifier = GlanceModifier.size(18.dp),
            )
        }
    }
}
