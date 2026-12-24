package com.thangkieu.purrlook

import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import com.thangkieu.purrlook.core.Gift
import com.thangkieu.purrlook.core.Pet
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.core.Stage
import com.thangkieu.purrlook.data.Store
import com.thangkieu.purrlook.widgets.PetSetupActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The pet's settings: Start over asks first and leaves the rest alone, and the tester's part is hidden. */
class PetSetupTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val before = runBlocking { Store.get(ctx) }

    @After fun putBack() {
        runBlocking { Store.update(ctx) { before } }
    }

    private fun pets() = runBlocking { Store.get(ctx) }.pets

    private fun open() = inst.startActivitySync(
        Intent(ctx, PetSetupActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 987654),
    )

    private fun waitForText(text: String) =
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().size == 1 }

    @Test fun startOverAsksFirstThenMakesItABabyAgain() {
        val now = System.currentTimeMillis()
        val cat = Pet(Species.Cat, "Miu", savedAt = now, careDays = 20, goodDays = listOf("2026-01-01"))
        val dog = Pet(Species.Dog, "Bo", savedAt = now, careDays = 5)
        runBlocking { Store.update(ctx) { it.copy(pets = mapOf(Species.Cat to cat, Species.Dog to dog), gifts = mapOf(Gift.Bell to 2)) } }
        val activity = open()

        compose.onNodeWithText("Start over with Miu").performScrollTo().performClick()
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(cat, pets()[Species.Cat])

        compose.onNodeWithText("Start over with Miu").performScrollTo().performClick()
        compose.onNodeWithText("Start over").performClick()
        // The card shows what was saved, so by then it is saved.
        waitForText("Baby cat")
        val again = pets().getValue(Species.Cat)
        assertEquals("Miu", again.name)
        assertEquals(Stage.Baby, again.stage)
        assertEquals(emptyList<String>(), again.goodDays)
        assertEquals(dog, pets()[Species.Dog])
        assertEquals(mapOf(Gift.Bell to 2), runBlocking { Store.get(ctx) }.gifts)
        inst.runOnMainSync { activity.finish() }
    }

    @Test fun theFestiveRoomCanBeTurnedOffAndOnlyTheRoomHasIt() {
        runBlocking { Store.update(ctx) { it.copy(pets = mapOf(Species.Cat to Pet(Species.Cat, "Miu", savedAt = System.currentTimeMillis())), widgetPet = mapOf(987654 to Species.Cat), widgetStyle = emptyMap()) } }
        open()
        compose.onNodeWithText("Frosted").performScrollTo().performClick()
        compose.onNodeWithText("Festive room").assertDoesNotExist()
        compose.onNodeWithText("Room").performScrollTo().performClick()
        compose.onNodeWithText("Festive room").performScrollTo().performClick()
        compose.onNodeWithText("Save").performClick()
        compose.waitUntil(10_000) { runBlocking { Store.get(ctx) }.widgetStyle[987654]?.festive == false }
    }

    @Test fun sevenTapsOnTheTitleLetATesterGrowThePet() {
        runBlocking { Store.update(ctx) { it.copy(pets = mapOf(Species.Cat to Pet(Species.Cat, "Miu", savedAt = System.currentTimeMillis()))) } }
        val activity = open()
        repeat(6) { compose.onNodeWithText("Pet").performClick() }
        compose.onNodeWithText("Tester: age").assertDoesNotExist()
        compose.onNodeWithText("Pet").performClick()
        compose.onNodeWithText("Tester: age").performScrollTo()

        compose.onNodeWithText("Adult").performScrollTo().performClick()
        waitForText("Adult cat")
        assertEquals(14, pets().getValue(Species.Cat).careDays)
        compose.onNodeWithText("Young").performScrollTo().performClick()
        waitForText("Young cat")
        compose.onNodeWithText("Add a care day").performScrollTo().performClick()
        waitForText("Care days: 4. Young from 3, adult from 14.")
        assertEquals(4, pets().getValue(Species.Cat).careDays)
        inst.runOnMainSync { activity.finish() }
    }
}
