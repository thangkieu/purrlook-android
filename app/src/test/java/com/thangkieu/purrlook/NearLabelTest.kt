package com.thangkieu.purrlook

import com.thangkieu.purrlook.widgets.nearLabelFits
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the bus widget's Near me button shows its words. "Near me" is about 50dp wide, "Favourites" about 70dp. */
class NearLabelTest {
    @Test fun aWideWidgetShowsTheWords() = assertTrue(nearLabelFits(widget = 330f, name = 70f, label = 50f))

    @Test fun theSmallestWidgetShowsTheIconAlone() = assertFalse(nearLabelFits(widget = 110f, name = 30f, label = 50f))

    @Test fun largePhoneTextNeedsAWiderWidget() {
        assertTrue(nearLabelFits(widget = 230f, name = 70f, label = 50f))
        assertFalse(nearLabelFits(widget = 230f, name = 140f, label = 100f))
    }

    @Test fun aLongPlaceNameDoesNotHideTheWords() = assertTrue(nearLabelFits(widget = 230f, name = 300f, label = 50f))
}
