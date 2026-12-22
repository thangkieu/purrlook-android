package com.thangkieu.purrlook

import android.appwidget.AppWidgetManager
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The widget picker draws each widget's preview layout as RemoteViews. Every Purrlook widget must name one,
 * and each one must inflate as RemoteViews in light and dark with something to see (words, or the Lock button's icon).
 */
class WidgetPreviewTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun everyWidgetHasAPreviewThatInflates() {
        val providers = AppWidgetManager.getInstance(context).installedProviders
            .filter { it.provider.packageName == context.packageName }
        assertTrue("found widgets: ${providers.size}", providers.size >= 8)
        for (p in providers) {
            val layout = if (Build.VERSION.SDK_INT >= 31) p.previewLayout else 0
            assertTrue("${p.provider.shortClassName} has a preview layout", layout != 0)
            for (night in listOf(Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES)) {
                val conf = Configuration(context.resources.configuration).apply {
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
                }
                val themed = context.createConfigurationContext(conf)
                val parent = FrameLayout(themed)
                val view = RemoteViews(context.packageName, layout).apply(themed, parent)
                parent.addView(view, ViewGroup.LayoutParams(800, 800))
                parent.measure(
                    View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
                )
                parent.layout(0, 0, 800, 800)
                val words = texts(view)
                Log.i("WidgetPreviewTest", "${p.provider.shortClassName} night=$night: ${words.take(6)}")
                assertTrue("${p.provider.shortClassName} preview shows something", words.isNotEmpty() || images(view) > 0)
            }
        }
    }

    private fun images(v: View): Int = when (v) {
        is ImageView -> if (v.drawable != null) 1 else 0
        is ViewGroup -> (0 until v.childCount).sumOf { images(v.getChildAt(it)) }
        else -> 0
    }

    private fun texts(v: View): List<String> = when (v) {
        is TextView -> listOf(v.text.toString()).filter { it.isNotBlank() }
        is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }
}
