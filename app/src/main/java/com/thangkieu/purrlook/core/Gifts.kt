package com.thangkieu.purrlook.core

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Something a pet leaves by its side. The first six are for a good day of care, the rest for Singapore's holidays. */
@Serializable
enum class Gift(val label: String, val occasion: String? = null) {
    Feather("feather"), Shell("seashell"), Frangipani("frangipani"), Button("red button"), Bell("gold bell"), Crane("paper crane"),
    NewYear("ang bao with oranges", "Chinese New Year"),
    Raya("plate of pineapple tarts", "Hari Raya Puasa"),
    Deepavali("oil lamp with murukku", "Deepavali"),
    MidAutumn("mooncake and lantern", "Mid-Autumn"),
    Christmas("gingerbread cat", "Christmas"),
    National("red and white pinwheel", "National Day"),
}

/** Which gift is waiting, and picking it up. All your pets share the album. */
object Gifts {
    /** A holiday treat waits on the day and the two days after. */
    const val HOLIDAY_DAYS = 3L

    /**
     * Holidays that follow no calendar Purr Widgets can work out. 2027 is from MOM's list of public holidays;
     * add each new year here once MOM announces it.
     */
    private val announced = listOf(
        LocalDate.of(2027, 3, 10) to Gift.Raya,
        LocalDate.of(2027, 10, 28) to Gift.Deepavali,
    )

    /** The treat of the holiday that falls on [date] itself. */
    internal fun startsOn(date: LocalDate): Gift? {
        announced.firstOrNull { it.first == date }?.let { return it.second }
        if (date.monthValue == 12 && date.dayOfMonth == 25) return Gift.Christmas
        if (date.monthValue == 8 && date.dayOfMonth == 9) return Gift.National
        // Not LunarTable: it starts lunar 2027 a day late, on 7 February, and Singapore's is on the 6th.
        val lunar = VietLunar.lunarOf(date.toEpochDay()) ?: return null
        return when {
            lunar.leap -> null
            lunar.month == 1 && lunar.day == 1 -> Gift.NewYear
            lunar.month == 8 && lunar.day == 15 -> Gift.MidAutumn
            else -> null
        }
    }

    /** The holiday treat for [date], or null on any other day. */
    fun holiday(date: LocalDate): Gift? = (0 until HOLIDAY_DAYS).firstNotNullOfOrNull { startsOn(date.minusDays(it)) }

    /** What waits beside this pet at [now]: a holiday treat first, then the gift for a good day before today. */
    fun waiting(state: AppState, species: Species, now: Long, zone: ZoneId): Gift? {
        val pet = state.pets[species] ?: return null
        if (Pet.asleep(now, zone)) return null
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        holiday(today)?.let { if (state.treatYear[it] != today.year) return it }
        if (pet.goodDays.none { it < today.toString() }) return null
        // The one you have fewest of, so the album fills up. The care days vary which comes first.
        val gifts = Gift.entries.filter { it.occasion == null }
        val fewest = gifts.minOf { state.gifts[it] ?: 0 }
        val rarest = gifts.filter { (state.gifts[it] ?: 0) == fewest }
        return rarest[Math.floorMod(pet.careDays * 7 + pet.name.length, rarest.size)]
    }

    /** The last gifts you picked up, newest first. */
    fun latest(state: AppState, most: Int): List<Gift> = state.gifts.filterValues { it > 0 }.keys.toList().takeLast(most).reversed()

    /** Puts what waits beside this pet in the album. The pet is pleased about it. */
    fun pickUp(state: AppState, species: Species, now: Long, zone: ZoneId): AppState {
        val gift = waiting(state, species, now, zone) ?: return state
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return state.copy(
            // Taken out first, so the newest is always last: the widget's shelf shows the last three.
            gifts = state.gifts - gift + (gift to (state.gifts[gift] ?: 0) + 1),
            treatYear = if (gift.occasion != null) state.treatYear + (gift to today.year) else state.treatYear,
        ).withPet(species) { p ->
            p.at(now).copy(
                goodDays = if (gift.occasion == null) p.goodDays.drop(1) else p.goodDays,
                lastMove = PetMove.Stroke, lastMoveAt = now, lastGift = gift, hiding = null,
            )
        }
    }
}
