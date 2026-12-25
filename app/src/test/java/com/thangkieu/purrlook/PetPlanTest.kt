package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.Home
import com.thangkieu.purrlook.core.Pet
import com.thangkieu.purrlook.core.PetTalk
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.widgets.Cares
import com.thangkieu.purrlook.widgets.GIFT_WORDS
import com.thangkieu.purrlook.widgets.Hides
import com.thangkieu.purrlook.widgets.Spot
import com.thangkieu.purrlook.widgets.askBubble
import com.thangkieu.purrlook.widgets.face
import com.thangkieu.purrlook.widgets.giftBubble
import com.thangkieu.purrlook.widgets.home
import com.thangkieu.purrlook.widgets.petIn
import com.thangkieu.purrlook.widgets.petPlan
import com.thangkieu.purrlook.widgets.places
import com.thangkieu.purrlook.widgets.popOut
import com.thangkieu.purrlook.widgets.scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PetPlanTest {
    /** Cell sizes from 2×2 to 4×4 on phones with small, usual and large cells. */
    private val sizes = listOf(listOf(130, 203, 276) to listOf(220, 338, 456), listOf(160, 244, 328) to listOf(168, 260, 352), listOf(190, 285, 380) to listOf(200, 310, 420))
        .flatMap { (ws, hs) -> ws.flatMap { w -> hs.map { h -> w.toFloat() to h.toFloat() } } }

    @Test fun eachSizeGetsItsOwnLayout() {
        fun cares(w: Int, h: Int) = petPlan(w.toFloat(), h.toFloat(), 1f).cares
        assertEquals(listOf(Cares.One, Cares.Column, Cares.Beside), listOf(160, 244, 328).map { cares(it, 168) })
        assertEquals(listOf(Cares.Row, Cares.NamedRow, Cares.Pills), listOf(160, 244, 328).map { cares(it, 260) })
        assertEquals(listOf(Cares.Row, Cares.NamedRow, Cares.PillRow), listOf(160, 244, 328).map { cares(it, 352) })
    }

    @Test fun everythingStaysOnTheWidgetAndNothingCoversTheButtons() {
        val landscape = listOf(127f to 117f, 269f to 117f, 553f to 117f, 553f to 183f, 110f to 110f)
        for ((w, h) in sizes + landscape) for (text in listOf(1f, 1.3f, 2f)) {
            val plan = petPlan(w, h, text)
            val at = "$w x $h, text $text: $plan"
            for (s in listOfNotNull(plan.buttons, plan.pet, plan.name, plan.gift, plan.window, plan.shelf, plan.growth)) {
                assertTrue("inside $s in $at", s.x >= 0 && s.right <= w + 0.5f && s.bottom <= h + 0.5f && s.w > 0 && s.h > 0)
            }
            assertTrue("pet is big enough in $at", plan.pet.w >= minOf(w, h) * 0.45f || text > 1.3f)
            // The pet and the gift may lean on the edge of the buttons, but no more.
            for (s in listOf(plan.gift, plan.name) + listOfNotNull(plan.window, plan.shelf)) {
                assertTrue("buttons are free of $s in $at", overlap(s, plan.buttons) <= 2f)
            }
            plan.window?.let { win -> plan.shelf?.let { assertTrue("window and shelf in $at", overlap(win, it) <= 0f) } }
            plan.shelf?.let { assertTrue("shelf is under the name in $at", it.y >= plan.name.bottom) }
            plan.growth?.let { assertTrue("growth is between the name and the shelf in $at", it.y >= plan.name.bottom && it.bottom <= plan.shelf!!.y) }
            assertTrue("tap targets in $at", plan.buttons.h >= 48f && plan.gift.w >= 48f)
        }
    }

    @Test fun thePetHasRoomUnderTheShelf() {
        for ((w, h) in sizes) {
            val plan = petPlan(w, h, 1f)
            val shelf = plan.shelf ?: continue
            assertTrue("$plan", plan.pet.y + plan.pet.h * 0.16f >= shelf.bottom - 1)
        }
    }

    @Test fun aHomeOfItsOwnStandsWhereThePetWouldAndHoldsThePet() {
        for (scene in Home.entries.mapNotNull { it.scene }) for ((w, h) in sizes) {
            val plan = petPlan(w, h, 1f)
            val home = plan.home(scene)
            val pet = plan.petIn(scene)
            assertTrue("$scene $plan", home.x >= 0 && home.right <= w && home.y >= plan.pet.y && home.bottom == plan.pet.bottom)
            // The picture is empty at the top, so only the pet has to be under the rim.
            assertTrue("$scene $plan", pet.x > home.x && pet.right < home.right && pet.bottom < home.bottom && pet.y + pet.h * 0.16f > home.y)
        }
    }

    @Test fun decorationsStayOnTheWidgetAndClearOfTheWordsAndButtons() {
        for ((w, h) in sizes + listOf(269f to 117f, 553f to 117f, 553f to 183f, 110f to 110f)) for (text in listOf(1f, 1.3f, 2f)) {
            val plan = petPlan(w, h, text)
            val at = "$w x $h, text $text: $plan"
            assertTrue("string is on the wall in $at", plan.string >= 10f + 21f * text && plan.string < h)
            plan.shelf?.let { assertTrue("string is under the shelf in $at", plan.string >= it.bottom) }
            val corner = plan.corner ?: continue
            assertTrue("inside in $at", corner.x >= 0 && corner.right <= w && corner.y >= 0 && corner.bottom <= h)
            for (s in listOfNotNull(plan.name, plan.shelf, plan.window, plan.buttons)) assertTrue("$s is free in $at", overlap(s, corner) <= 2f)
        }
        assertEquals("3x3, 3x4 and 4x4 have the big piece", listOf(244 to 260, 244 to 352, 328 to 352),
            listOf(160, 244, 328).flatMap { w -> listOf(168, 260, 352).map { w to it } }.filter { (w, h) -> petPlan(w.toFloat(), h.toFloat(), 1f).corner != null })
    }

    @Test fun thePetIsOnTheRightOfTheWideShortWidget() {
        val plan = petPlan(328f, 168f, 1f)
        assertEquals(328f, plan.pet.right, 0.1f)
        assertTrue(plan.buttons.right <= plan.pet.x && plan.name.right <= plan.pet.x)
    }

    @Test fun theHidingPlacesAreEasyToTapAndClearOfTheButtons() {
        for ((w, h) in sizes + listOf(269f to 117f, 553f to 117f, 553f to 183f, 110f to 110f)) for (text in listOf(1f, 1.3f, 2f)) {
            val plan = petPlan(w, h, text)
            val at = "$w x $h, text $text: $plan"
            val places = plan.places(w)
            if (places == null) {
                assertTrue("only a narrow widget goes without in $at", w < 150f || plan.buttons.x < 144f && w - plan.buttons.right < 144f)
                continue
            }
            for (s in places) {
                assertTrue("tap target $s in $at", s.w >= 48f && s.h >= 48f)
                assertTrue("inside $s in $at", s.x >= 0 && s.right <= w + 0.5f && s.y >= 0 && s.bottom <= h)
                assertTrue("buttons are free of $s in $at", overlap(s, plan.buttons) <= 2f)
                val pop = plan.popOut(s, w)
                assertTrue("pops out inside $pop in $at", pop.x >= 0 && pop.right <= w + 0.5f && pop.bottom <= h)
            }
        }
        assertTrue("2x2 to 4x4 on a usual phone", listOf(160f, 244f, 328f).all { w -> listOf(168f, 260f, 352f).all { h -> petPlan(w, h, 1f).places(w) != null } })
    }

    /** About as wide as Nunito's letters at weight 800. */
    private val measure = { words: String, size: Float -> words.length * size * 0.58f }
    private val faces = listOf(Pet(Species.Cat, "a"), Pet(Species.Cat, "a", careDays = 5), Pet(Species.Dog, "a", careDays = 20), Pet(Species.Fish, "a")).map { it.face }

    @Test fun theBubbleOverTheGiftIsClearOfTheFaceTheWordsAndTheButtons() {
        for ((w, h) in sizes) for (text in listOf(1f, 1.3f, 2f)) for (face in faces) {
            val plan = petPlan(w, h, text)
            val at = "$w x $h, text $text, $face: $plan"
            val bubble = plan.giftBubble(GIFT_WORDS, w, text, face, measure)
            if (bubble == null) {
                assertTrue("only goes without where it's tight in $at", text == 2f)
                continue
            }
            val s = bubble.whole
            assertTrue("inside $s in $at", s.x >= 0 && s.right <= w && s.y >= 0 && s.bottom <= h)
            for (o in listOfNotNull(plan.name, plan.buttons, plan.window, plan.shelf)) assertTrue("$o is free of $bubble in $at", overlap(o, bubble.body) <= 0f)
            val pet = bubble.pet
            val seen = Spot(pet.x + pet.w * 0.15f, pet.y + pet.h * face.top, pet.w * (face.right - 0.15f), pet.h * (face.bottom - face.top))
            assertTrue("the face is free of $bubble in $at", overlap(seen, bubble.body) <= 0f)
            assertEquals("still on the floor in $at", plan.pet.bottom, pet.bottom, 0.01f)
        }
    }

    @Test fun everyQuestionFitsAboveThePet() {
        for ((w, h) in sizes) for (text in listOf(1f, 1.3f, 2f)) for (face in faces) for (words in PetTalk.all) {
            val plan = petPlan(w, h, text)
            val at = "$words, $w x $h, text $text, $face: $plan"
            val bubble = plan.askBubble(words, w, text, face, measure)
            if (bubble == null) {
                assertTrue("only goes without where it's tight in $at", text == 2f)
                continue
            }
            val s = bubble.whole
            assertTrue("inside $s in $at", s.x >= 0 && s.right <= w && s.y >= 0 && s.bottom <= h)
            for (o in listOfNotNull(plan.buttons, plan.window, plan.shelf)) assertTrue("$o is free of $bubble in $at", overlap(o, bubble.body) <= 0f)
            if (bubble.hides == Hides.Nothing) assertTrue("the name is free of $bubble in $at", overlap(plan.name, bubble.body) <= 0f)
            assertTrue("above the head in $at", bubble.whole.bottom <= bubble.pet.y + bubble.pet.h * face.head + 4f)
        }
    }

    /** The narrower side of the part two places share. */
    private fun overlap(a: Spot, b: Spot): Float = minOf(minOf(a.right, b.right) - maxOf(a.x, b.x), minOf(a.bottom, b.bottom) - maxOf(a.y, b.y))
}
