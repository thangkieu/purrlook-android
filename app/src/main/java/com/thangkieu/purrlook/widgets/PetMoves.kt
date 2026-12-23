package com.thangkieu.purrlook.widgets

import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.Care
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.core.Stage

/**
 * The drawn moves just after a tap: six drawings each for Feed (eats), Play (runs after a butterfly) and Clean
 * (shakes off water), and the order they show in. A pet without drawings yet keeps its still picture.
 */
object PetMoves {
    /** The order of the drawings, 1 to 6. The length and speed are set in the layout and anim files of each move. */
    private val ORDER = mapOf(
        Care.Feed to listOf(1, 2, 3, 3, 4, 5, 4, 5, 2, 3, 3, 4, 5, 2, 3, 4),
        Care.Play to List(32) { it % 6 + 1 },
        Care.Clean to listOf(1, 1, 2, 4, 3, 5, 2, 4, 3, 5, 2, 4, 3, 5, 6, 6),
    )

    val FRAME_VIEWS = intArrayOf(
        R.id.pet_f0, R.id.pet_f1, R.id.pet_f2, R.id.pet_f3, R.id.pet_f4, R.id.pet_f5, R.id.pet_f6, R.id.pet_f7,
        R.id.pet_f8, R.id.pet_f9, R.id.pet_f10, R.id.pet_f11, R.id.pet_f12, R.id.pet_f13, R.id.pet_f14, R.id.pet_f15,
        R.id.pet_f16, R.id.pet_f17, R.id.pet_f18, R.id.pet_f19, R.id.pet_f20, R.id.pet_f21, R.id.pet_f22,
        R.id.pet_f23, R.id.pet_f24, R.id.pet_f25, R.id.pet_f26, R.id.pet_f27, R.id.pet_f28, R.id.pet_f29,
        R.id.pet_f30, R.id.pet_f31,
    )

    /** The six drawings of a move, or null if this pet has none yet. */
    private fun drawings(species: Species, stage: Stage, what: Care): List<Int>? = when {
        species == Species.Cat && stage == Stage.Young -> when (what) {
            Care.Feed -> listOf(
                R.drawable.pet_cat_young_feed_1, R.drawable.pet_cat_young_feed_2, R.drawable.pet_cat_young_feed_3,
                R.drawable.pet_cat_young_feed_4, R.drawable.pet_cat_young_feed_5, R.drawable.pet_cat_young_feed_6,
            )
            Care.Play -> listOf(
                R.drawable.pet_cat_young_play_1, R.drawable.pet_cat_young_play_2, R.drawable.pet_cat_young_play_3,
                R.drawable.pet_cat_young_play_4, R.drawable.pet_cat_young_play_5, R.drawable.pet_cat_young_play_6,
            )
            Care.Clean -> listOf(
                R.drawable.pet_cat_young_clean_1, R.drawable.pet_cat_young_clean_2, R.drawable.pet_cat_young_clean_3,
                R.drawable.pet_cat_young_clean_4, R.drawable.pet_cat_young_clean_5, R.drawable.pet_cat_young_clean_6,
            )
        }
        else -> null
    }

    /** Every frame of a move in the order it shows, or null if this pet has no drawings for it yet. */
    fun frames(species: Species, stage: Stage, what: Care): List<Int>? =
        drawings(species, stage, what)?.let { six -> ORDER.getValue(what).map { six[it - 1] } }
}
