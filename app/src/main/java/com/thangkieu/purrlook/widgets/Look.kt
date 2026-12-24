package com.thangkieu.purrlook.widgets

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.glance.unit.ColorProvider
import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.ThemeMode
import com.thangkieu.purrlook.core.Backdrop
import androidx.glance.color.ColorProvider as DayNight

/** One widget colour, light and dark, plus the resource the launcher switches by itself when the theme is System. */
enum class Role(val light: Color, val dark: Color, val res: Int) {
    Card(Color(0xFFFFFFFF), Color(0xFF181F23), R.color.w_card),
    Text(Color(0xFF33292B), Color(0xFFEDE8DF), R.color.w_text),
    Muted(Color(0xFF5F5255), Color(0xFFA8A196), R.color.w_muted),
    Up(Color(0xFF2F6B3F), Color(0xFF8FD3A2), R.color.w_up),
    Down(Color(0xFFA9432A), Color(0xFFFF9F7F), R.color.w_down),
    Accent(Color(0xFF355D43), Color(0xFF9CC7A8), R.color.w_accent),
    /** Words and icons on a button filled with the accent, the same pair as the app's own filled buttons. */
    OnAccent(Color(0xFFFFFFFF), Color(0xFF0E2717), R.color.w_on_accent),
    Chip(Color(0xFFF1EEF0), Color(0xFF232E34), R.color.w_chip),
    Tag(Color(0xFFF1EEF0), Color(0xFF232E34), R.color.w_tag),
    Line(Color(0xFFE7E2E4), Color(0xFF2E383E), R.color.w_line),
    Bus(Color(0xFF4CAF50), Color(0xFF81C784), R.color.w_bus),
    /** The light red band that blinks behind a bus row while its bus is arriving. */
    Arr(Color(0xFFF8D3C0), Color(0xFF3F2C24), R.color.w_arr),
    /** The light band behind a bus row you tapped. */
    Mark(Color(0xFFDCE8DF), Color(0xFF284433), R.color.w_mark),
    /** The red of an arriving bus's number and its "Arr". */
    ArrText(Color(0xFFA9432A), Color(0xFFFF9F7F), R.color.w_arr_text),
    /** The heart of a favourite bus: rose pink, so it doesn't read as the red of "Arr". */
    Fav(Color(0xFFC0466E), Color(0xFFFF7FA8), R.color.w_fav);

    fun pick(dark: Boolean) = if (dark) this.dark else light
}

/** How much of the card stays when a widget is set to See-through. */
const val SEE_THROUGH_ALPHA = 0.72f

/** Frosted: almost solid, a touch lighter in dark mode, like frosted glass. Android can't blur behind a widget. */
const val FROSTED_ALPHA = 0.88f
val FROSTED_DARK = Color(0xFF232E34)

/** The card colour for a background choice. */
fun cardColor(dark: Boolean, backdrop: Backdrop): Color = when (backdrop) {
    Backdrop.Solid -> Role.Card.pick(dark)
    Backdrop.Frosted -> (if (dark) FROSTED_DARK else Role.Card.light).copy(alpha = FROSTED_ALPHA)
    Backdrop.SeeThrough -> Role.Card.pick(dark).copy(alpha = SEE_THROUGH_ALPHA)
}

/**
 * Glance colours for one theme choice. System follows the phone; Light and Dark stay put.
 * See-through lets the wallpaper show through the card.
 */
class Palette(private val mode: ThemeMode, private val backdrop: Backdrop = Backdrop.Solid) {
    private fun of(r: Role): ColorProvider = of(r.light, r.dark)
    /** A colour of its own, light and dark, that follows this widget's look. */
    fun pair(light: Color, dark: Color): ColorProvider = of(light, dark)

    private fun of(light: Color, dark: Color): ColorProvider = when (mode) {
        ThemeMode.System -> DayNight(day = light, night = dark)
        ThemeMode.Light -> ColorProvider(light)
        ThemeMode.Dark -> ColorProvider(dark)
    }
    /** The version of a [drawing] that goes with this widget's look. */
    internal fun picture(drawing: Drawing): Int = when (mode) {
        ThemeMode.System -> drawing.phone
        ThemeMode.Light -> drawing.light
        ThemeMode.Dark -> drawing.dark
    }
    val background = of(cardColor(false, backdrop), cardColor(true, backdrop))
    /** Whether the wallpaper stays hidden, so the pet widget can draw a room of its own. */
    val solid = backdrop == Backdrop.Solid
    val text = of(Role.Text)
    val muted = of(Role.Muted)
    val up = of(Role.Up)
    val down = of(Role.Down)
    val accent = of(Role.Accent)
    val onAccent = of(Role.OnAccent)
    val chip = of(Role.Chip)
    val alert = down
    val line = of(Role.Line)
    val bus = of(Role.Bus)
    val mark = of(Role.Mark)
    val fav = of(Role.Fav)
    val arrText = of(Role.ArrText)
    val tag = of(Role.Tag)
    /** Tic-tac-toe: X, O, and either one drawn on a winning square, which is filled with the mark's own colour. */
    val markX = accent
    val markO = down
    val onMark = of(Role.Card)
}

val LocalPalette = staticCompositionLocalOf { Palette(ThemeMode.System) }

/** Widget colours for the theme you picked in Purr Widgets. Up is green and down is rust, as in the suite draft, each with its own arrow. */
object Look {
    val background: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.background
    val text: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.text
    val muted: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.muted
    val up: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.up
    val down: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.down
    val accent: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.accent
    val onAccent: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.onAccent
    val chip: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.chip
    val alert: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.alert
    val line: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.line
    val bus: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.bus
    val mark: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.mark
    val fav: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.fav
    val arrText: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.arrText
    val tag: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.tag
    val markX: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.markX
    val markO: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.markO
    val onMark: ColorProvider @Composable @ReadOnlyComposable get() = LocalPalette.current.onMark
}

/**
 * Colours for the classic (RemoteViews) widgets. On System the layouts keep their own colour resources,
 * which the launcher swaps between light and dark by itself. Light and Dark set the colours outright.
 */
class Tint(private val context: Context, private val mode: ThemeMode, private val backdrop: Backdrop = Backdrop.Solid) {
    val dark: Boolean
        get() = mode.isDark(
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES,
        )

    private val follows get() = mode == ThemeMode.System && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    fun text(views: RemoteViews, id: Int, role: Role) {
        if (follows) views.setColorStateList(id, "setTextColor", role.res)
        else views.setTextColor(id, role.pick(dark).toArgb())
    }

    fun card(views: RemoteViews, id: Int) {
        val bg = when (mode) {
            ThemeMode.System -> when (backdrop) {
                Backdrop.Solid -> R.drawable.w_card
                Backdrop.Frosted -> R.drawable.w_card_frost
                Backdrop.SeeThrough -> R.drawable.w_card_see
            }
            ThemeMode.Light -> when (backdrop) {
                Backdrop.Solid -> R.drawable.w_card_light
                Backdrop.Frosted -> R.drawable.w_card_frost_light
                Backdrop.SeeThrough -> R.drawable.w_card_see_light
            }
            ThemeMode.Dark -> when (backdrop) {
                Backdrop.Solid -> R.drawable.w_card_dark
                Backdrop.Frosted -> R.drawable.w_card_frost_dark
                Backdrop.SeeThrough -> R.drawable.w_card_see_dark
            }
        }
        views.setInt(id, "setBackgroundResource", bg)
    }

    /** The small grey exchange tag beside a ticker, like LSE or SGX. */
    fun tag(views: RemoteViews, id: Int) {
        val bg = when (mode) {
            ThemeMode.System -> R.drawable.w_tag
            ThemeMode.Light -> R.drawable.w_tag_light
            ThemeMode.Dark -> R.drawable.w_tag_dark
        }
        views.setInt(id, "setBackgroundResource", bg)
    }

    /** A thin line between two rows. */
    fun line(views: RemoteViews, id: Int) {
        if (mode == ThemeMode.System) views.setInt(id, "setBackgroundResource", R.color.w_line)
        else views.setInt(id, "setBackgroundColor", Role.Line.pick(dark).toArgb())
    }

    fun chip(views: RemoteViews, id: Int) {
        chipBack(views, id)
        // On System the icon's own colour resource switches with the phone; otherwise tint it outright.
        if (mode != ThemeMode.System) views.setInt(id, "setColorFilter", Role.Text.pick(dark).toArgb())
    }

    /** The draft's soft chip behind a price change: sage when up, peach when down, none when flat. */
    fun changeChip(views: RemoteViews, id: Int, direction: Int) {
        val bg = when (direction) {
            1 -> when (mode) {
                ThemeMode.System -> R.drawable.w_up_chip
                ThemeMode.Light -> R.drawable.w_up_chip_light
                ThemeMode.Dark -> R.drawable.w_up_chip_dark
            }
            -1 -> when (mode) {
                ThemeMode.System -> R.drawable.w_down_chip
                ThemeMode.Light -> R.drawable.w_down_chip_light
                ThemeMode.Dark -> R.drawable.w_down_chip_dark
            }
            else -> 0
        }
        views.setInt(id, "setBackgroundResource", bg)
    }

    /** Only the round chip behind a view, for one that isn't an image, such as the refresh spinner. */
    fun chipBack(views: RemoteViews, id: Int) {
        val bg = when (mode) {
            ThemeMode.System -> R.drawable.w_chip_bg
            ThemeMode.Light -> R.drawable.w_chip_light
            ThemeMode.Dark -> R.drawable.w_chip_dark
        }
        views.setInt(id, "setBackgroundResource", bg)
    }
}
