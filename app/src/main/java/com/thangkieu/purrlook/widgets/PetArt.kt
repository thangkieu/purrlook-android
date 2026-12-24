package com.thangkieu.purrlook.widgets

import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.Gift
import com.thangkieu.purrlook.core.HidingPlace
import com.thangkieu.purrlook.core.Mood
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.core.Stage

/**
 * The pet's pictures, kept as WebP in drawable-nodpi and named pet_<species>_<age>_<picture>. The build lists them in
 * PetPictures (see app/build.gradle.kts), so adding the files is enough.
 */
object PetArt {
    /** The age a pet is drawn at. Until its own drawings are in, it keeps those of the age before. */
    fun drawnAs(species: Species, stage: Stage): Stage =
        Stage.entries.last { it == Stage.Baby || it <= stage && set(species, it) in PetPictures.all }

    fun of(species: Species, stage: Stage, mood: Mood): Int = named(species, stage, mood.name.lowercase())

    /** The picture called [name] in the files, such as happy or feed_1. */
    internal fun named(species: Species, stage: Stage, name: String): Int =
        PetPictures.all.getValue(set(species, drawnAs(species, stage))).getValue(name)

    private fun set(species: Species, stage: Stage) = "${species.name}_${stage.name}".lowercase()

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

    fun of(place: HidingPlace, open: Boolean): Int = when (place) {
        HidingPlace.Box -> if (open) R.drawable.pet_hide_box_open else R.drawable.pet_hide_box_closed
        HidingPlace.Cup -> if (open) R.drawable.pet_hide_cup_open else R.drawable.pet_hide_cup_closed
        HidingPlace.Pot -> if (open) R.drawable.pet_hide_pot_open else R.drawable.pet_hide_pot_closed
    }
}
