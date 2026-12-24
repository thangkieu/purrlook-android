package com.thangkieu.purrlook.widgets

import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.Gift
import com.thangkieu.purrlook.core.Mood
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.core.Stage

/**
 * The pet sprites, one for each kind, stage and mood, kept as WebP in drawable-nodpi.
 * Listed by name here so each one is a real resource reference.
 */
object PetArt {
    /** The age a pet is drawn at. The marimo and the fish only have baby drawings so far, so they keep them as they grow. */
    fun drawnAs(species: Species, stage: Stage): Stage = when (species) {
        Species.Cat, Species.Dog -> stage
        Species.Marimo, Species.Fish -> Stage.Baby
    }

    fun of(species: Species, stage: Stage, mood: Mood): Int = when ("${species.name.lowercase()}_${drawnAs(species, stage).name.lowercase()}_${mood.name.lowercase()}") {
        "cat_baby_neutral" -> R.drawable.pet_cat_baby_neutral
        "cat_baby_happy" -> R.drawable.pet_cat_baby_happy
        "cat_baby_hungry" -> R.drawable.pet_cat_baby_hungry
        "cat_baby_sad" -> R.drawable.pet_cat_baby_sad
        "cat_baby_sleeping" -> R.drawable.pet_cat_baby_sleeping
        "cat_baby_eating" -> R.drawable.pet_cat_baby_eating
        "cat_baby_playing" -> R.drawable.pet_cat_baby_playing
        "cat_baby_dirty" -> R.drawable.pet_cat_baby_dirty
        "cat_young_neutral" -> R.drawable.pet_cat_young_neutral
        "cat_young_happy" -> R.drawable.pet_cat_young_happy
        "cat_young_hungry" -> R.drawable.pet_cat_young_hungry
        "cat_young_sad" -> R.drawable.pet_cat_young_sad
        "cat_young_sleeping" -> R.drawable.pet_cat_young_sleeping
        "cat_young_eating" -> R.drawable.pet_cat_young_eating
        "cat_young_playing" -> R.drawable.pet_cat_young_playing
        "cat_young_dirty" -> R.drawable.pet_cat_young_dirty
        "cat_adult_neutral" -> R.drawable.pet_cat_adult_neutral
        "cat_adult_happy" -> R.drawable.pet_cat_adult_happy
        "cat_adult_hungry" -> R.drawable.pet_cat_adult_hungry
        "cat_adult_sad" -> R.drawable.pet_cat_adult_sad
        "cat_adult_sleeping" -> R.drawable.pet_cat_adult_sleeping
        "cat_adult_eating" -> R.drawable.pet_cat_adult_eating
        "cat_adult_playing" -> R.drawable.pet_cat_adult_playing
        "cat_adult_dirty" -> R.drawable.pet_cat_adult_dirty
        "dog_baby_neutral" -> R.drawable.pet_dog_baby_neutral
        "dog_baby_happy" -> R.drawable.pet_dog_baby_happy
        "dog_baby_hungry" -> R.drawable.pet_dog_baby_hungry
        "dog_baby_sad" -> R.drawable.pet_dog_baby_sad
        "dog_baby_sleeping" -> R.drawable.pet_dog_baby_sleeping
        "dog_baby_eating" -> R.drawable.pet_dog_baby_eating
        "dog_baby_playing" -> R.drawable.pet_dog_baby_playing
        "dog_baby_dirty" -> R.drawable.pet_dog_baby_dirty
        "dog_young_neutral" -> R.drawable.pet_dog_young_neutral
        "dog_young_happy" -> R.drawable.pet_dog_young_happy
        "dog_young_hungry" -> R.drawable.pet_dog_young_hungry
        "dog_young_sad" -> R.drawable.pet_dog_young_sad
        "dog_young_sleeping" -> R.drawable.pet_dog_young_sleeping
        "dog_young_eating" -> R.drawable.pet_dog_young_eating
        "dog_young_playing" -> R.drawable.pet_dog_young_playing
        "dog_young_dirty" -> R.drawable.pet_dog_young_dirty
        "dog_adult_neutral" -> R.drawable.pet_dog_adult_neutral
        "dog_adult_happy" -> R.drawable.pet_dog_adult_happy
        "dog_adult_hungry" -> R.drawable.pet_dog_adult_hungry
        "dog_adult_sad" -> R.drawable.pet_dog_adult_sad
        "dog_adult_sleeping" -> R.drawable.pet_dog_adult_sleeping
        "dog_adult_eating" -> R.drawable.pet_dog_adult_eating
        "dog_adult_playing" -> R.drawable.pet_dog_adult_playing
        "dog_adult_dirty" -> R.drawable.pet_dog_adult_dirty
        "marimo_baby_neutral" -> R.drawable.pet_marimo_baby_neutral
        "marimo_baby_happy" -> R.drawable.pet_marimo_baby_happy
        "marimo_baby_hungry" -> R.drawable.pet_marimo_baby_hungry
        "marimo_baby_sad" -> R.drawable.pet_marimo_baby_sad
        "marimo_baby_sleeping" -> R.drawable.pet_marimo_baby_sleeping
        "marimo_baby_eating" -> R.drawable.pet_marimo_baby_eating
        "marimo_baby_playing" -> R.drawable.pet_marimo_baby_playing
        "marimo_baby_dirty" -> R.drawable.pet_marimo_baby_dirty
        "fish_baby_neutral" -> R.drawable.pet_fish_baby_neutral
        "fish_baby_happy" -> R.drawable.pet_fish_baby_happy
        "fish_baby_hungry" -> R.drawable.pet_fish_baby_hungry
        "fish_baby_sad" -> R.drawable.pet_fish_baby_sad
        "fish_baby_sleeping" -> R.drawable.pet_fish_baby_sleeping
        "fish_baby_eating" -> R.drawable.pet_fish_baby_eating
        "fish_baby_playing" -> R.drawable.pet_fish_baby_playing
        "fish_baby_dirty" -> R.drawable.pet_fish_baby_dirty
        else -> R.drawable.pet_cat_baby_neutral
    }

    /** What a pet hides in for hide and seek. Its own Box move has it popping out of the same thing. */
    fun hidingPlace(species: Species, open: Boolean): Int = when (species) {
        Species.Cat, Species.Dog -> if (open) R.drawable.pet_hide_box_open else R.drawable.pet_hide_box_closed
        Species.Marimo -> if (open) R.drawable.pet_hide_cup_open else R.drawable.pet_hide_cup_closed
        Species.Fish -> if (open) R.drawable.pet_hide_pot_open else R.drawable.pet_hide_pot_closed
    }

    fun of(gift: Gift): Int = when (gift) {
        Gift.Feather -> R.drawable.pet_gift_feather
        Gift.Shell -> R.drawable.pet_gift_shell
        Gift.Frangipani -> R.drawable.pet_gift_frangipani
        Gift.Button -> R.drawable.pet_gift_button
        Gift.Bell -> R.drawable.pet_gift_bell
        Gift.Crane -> R.drawable.pet_gift_crane
        Gift.NewYear -> R.drawable.pet_gift_cny
        Gift.Raya -> R.drawable.pet_gift_raya
        Gift.Deepavali -> R.drawable.pet_gift_deepavali
        Gift.MidAutumn -> R.drawable.pet_gift_midautumn
        Gift.Christmas -> R.drawable.pet_gift_christmas
        Gift.National -> R.drawable.pet_gift_national
    }
}
