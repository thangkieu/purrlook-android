package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.Care
import com.thangkieu.purrlook.core.Mood
import com.thangkieu.purrlook.core.Pet
import com.thangkieu.purrlook.core.PetConfig
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.core.Stage
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class PetTest {
    private val zone = ZoneId.of("Asia/Singapore")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int = 0) = LocalDateTime.of(y, mo, d, h, mi).atZone(zone).toInstant().toEpochMilli()
    private val noon = at(2026, 12, 22, 12)
    private val hour = 3_600_000L
    private fun pet(food: Double = 80.0, fn: Double = 80.0, clean: Double = 80.0, savedAt: Long = noon) =
        Pet(Species.Cat, "Miu", food = food, fun_ = fn, clean = clean, savedAt = savedAt)

    @Test fun needsDropByTheHour() {
        val p = pet().at(noon + 5 * hour)
        assertEquals(80 - 4 * 5.0, p.food, 0.001)
        assertEquals(80 - 3 * 5.0, p.fun_, 0.001)
        assertEquals(80 - 2 * 5.0, p.clean, 0.001)
    }

    @Test fun needsStopAtZeroAndCareStopsAtAHundred() {
        val p = pet().at(noon + 100 * hour)
        assertEquals(0.0, p.food, 0.0)
        assertEquals(0.0, p.fun_, 0.0)
        assertEquals(0.0, p.clean, 0.0)
        val fed = pet(food = 90.0).care(Care.Feed, noon, zone)
        assertEquals(100.0, fed.food, 0.0)
        assertEquals(100.0, pet(clean = 5.0).care(Care.Clean, noon, zone).clean, 0.0)
        assertEquals(50 + PetConfig.PLAY, pet(fn = 50.0).care(Care.Play, noon, zone).fun_, 0.001)
    }

    @Test fun aClockThatGoesBackCountsAsNoTime() {
        val p = pet().at(noon - 10 * hour)
        assertEquals(80.0, p.food, 0.0)
        // And time from then on counts from the earlier clock, never more.
        assertEquals(76.0, p.at(noon - 9 * hour).food, 0.001)
    }

    @Test fun pictureFollowsTheFirstRuleThatFits() {
        // Just tapped beats everything, even night.
        val night = at(2026, 12, 22, 23)
        val fedAtNight = pet(food = 10.0).care(Care.Feed, night, zone)
        assertEquals(Mood.Eating, fedAtNight.mood(night + 1000, zone))
        assertEquals(Mood.Sleeping, fedAtNight.mood(night + 4000, zone))
        assertEquals(Mood.Playing, pet().care(Care.Play, noon, zone).mood(noon + 2000, zone))
        assertEquals(Mood.Happy, pet(clean = 10.0).care(Care.Clean, noon, zone).mood(noon + 2000, zone))
        // Night from 22:00 until 07:00.
        assertEquals(Mood.Sleeping, pet(food = 10.0, savedAt = at(2026, 12, 22, 6, 59)).mood(at(2026, 12, 22, 6, 59), zone))
        assertEquals(Mood.Hungry, pet(food = 10.0, savedAt = at(2026, 12, 22, 7)).mood(at(2026, 12, 22, 7), zone))
        // Hungry before dirty before sad.
        assertEquals(Mood.Hungry, pet(food = 39.0, fn = 10.0, clean = 10.0).mood(noon, zone))
        assertEquals(Mood.Dirty, pet(food = 40.0, fn = 10.0, clean = 29.0).mood(noon, zone))
        assertEquals(Mood.Sad, pet(food = 40.0, fn = 29.0, clean = 30.0).mood(noon, zone))
        assertEquals(Mood.Happy, pet(food = 70.0, fn = 70.0, clean = 70.0).mood(noon, zone))
        assertEquals(Mood.Neutral, pet(food = 69.0, fn = 70.0, clean = 70.0).mood(noon, zone))
    }

    @Test fun aMoveShowsOnlyForAMomentAfterItsTap() {
        Care.entries.forEach { c ->
            val p = pet().care(c, noon, zone)
            assertEquals(c, p.justTapped(noon))
            assertEquals(c, p.justTapped(noon + PetConfig.JUST_TAPPED_MS - 1))
            assertEquals(null, p.justTapped(noon + PetConfig.JUST_TAPPED_MS))
            assertEquals(null, p.justTapped(noon - 1))
        }
        assertEquals(null, pet().justTapped(noon))
    }

    @Test fun aCareDayNeedsAFeedAndAPlayOrCleanOnTheSameDay() {
        var p = pet()
        p = p.care(Care.Feed, at(2026, 12, 22, 23, 50), zone)
        // Past midnight: a new day, so yesterday's feed doesn't count with today's play.
        p = p.care(Care.Play, at(2026, 12, 23, 0, 10), zone)
        assertEquals(0, p.careDays)
        p = p.care(Care.Feed, at(2026, 12, 23, 8), zone)
        assertEquals(1, p.careDays)
        // More care the same day doesn't count twice.
        p = p.care(Care.Clean, at(2026, 12, 23, 9), zone).care(Care.Feed, at(2026, 12, 23, 10), zone)
        assertEquals(1, p.careDays)
        // Play and clean alone don't make a care day.
        p = p.care(Care.Play, at(2026, 12, 24, 9), zone).care(Care.Clean, at(2026, 12, 24, 10), zone)
        assertEquals(1, p.careDays)
    }

    @Test fun growsUpAtExactlyThreeAndFourteenCareDaysAndNeverBack() {
        var p = pet()
        var day = at(2026, 12, 1, 9)
        fun careDay() {
            p = p.care(Care.Feed, day, zone).care(Care.Play, day + hour, zone)
            day += 24 * hour
        }
        repeat(2) { careDay() }
        assertEquals(Stage.Baby, p.stage)
        careDay()
        assertEquals(3, p.careDays)
        assertEquals(Stage.Young, p.stage)
        // Missed days don't undo anything.
        day += 10 * 24 * hour
        assertEquals(Stage.Young, p.at(day).stage)
        repeat(10) { careDay() }
        assertEquals(13, p.careDays)
        assertEquals(Stage.Young, p.stage)
        careDay()
        assertEquals(Stage.Adult, p.stage)
        assertEquals(null, p.toNextStage)
    }

    @Test fun theSmallWidgetsButtonIsForTheLowestNeed() {
        assertEquals(Care.Play, pet(food = 50.0, fn = 20.0, clean = 30.0).mostNeeded(noon))
        assertEquals(Care.Feed, pet(food = 30.0, fn = 30.0, clean = 30.0).mostNeeded(noon))
        assertEquals(Care.Clean, pet(food = 90.0, fn = 90.0, clean = 10.0).mostNeeded(noon))
    }
}
