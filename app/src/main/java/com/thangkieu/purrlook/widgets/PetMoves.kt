package com.thangkieu.purrlook.widgets

import com.thangkieu.purrlook.R
import com.thangkieu.purrlook.core.PetMove
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.core.Stage

/**
 * The drawn moves just after a tap: six drawings each, and the order they show in.
 */
object PetMoves {
    /** The order of the drawings, 1 to 6: 16 frames, or 32 for the run. The speed is set in the layout and anim files. */
    private val ORDER = mapOf(
        PetMove.Eat to listOf(1, 2, 3, 3, 4, 5, 4, 5, 2, 3, 3, 4, 5, 2, 3, 4),
        PetMove.Snack to listOf(1, 1, 2, 2, 2, 3, 3, 4, 4, 5, 6, 5, 6, 5, 6, 6),
        PetMove.Run to List(32) { it % 6 + 1 },
        PetMove.Yarn to listOf(1, 1, 2, 1, 2, 2, 3, 3, 4, 5, 4, 5, 4, 5, 6, 6),
        PetMove.Box to listOf(1, 1, 2, 2, 1, 2, 3, 3, 3, 4, 4, 5, 5, 4, 6, 6),
        PetMove.Shake to listOf(1, 1, 2, 4, 3, 5, 2, 4, 3, 5, 2, 4, 3, 5, 6, 6),
        PetMove.Bath to listOf(1, 1, 2, 2, 3, 4, 3, 4, 3, 4, 5, 5, 5, 6, 6, 6),
        PetMove.Stroke to listOf(1, 2, 3, 2, 3, 2, 3, 4, 4, 5, 6, 5, 6, 5, 6, 6),
        PetMove.Heart to listOf(1, 1, 2, 2, 3, 4, 5, 5, 6, 6, 5, 5, 6, 6, 5, 5),
        PetMove.Stretch to listOf(1, 1, 2, 2, 3, 3, 3, 3, 4, 4, 4, 5, 5, 5, 6, 6),
        PetMove.Grumble to listOf(1, 2, 2, 3, 3, 4, 3, 4, 3, 5, 5, 5, 6, 6, 6, 6),
    )

    val FRAME_VIEWS = intArrayOf(
        R.id.pet_f0, R.id.pet_f1, R.id.pet_f2, R.id.pet_f3, R.id.pet_f4, R.id.pet_f5, R.id.pet_f6, R.id.pet_f7,
        R.id.pet_f8, R.id.pet_f9, R.id.pet_f10, R.id.pet_f11, R.id.pet_f12, R.id.pet_f13, R.id.pet_f14, R.id.pet_f15,
        R.id.pet_f16, R.id.pet_f17, R.id.pet_f18, R.id.pet_f19, R.id.pet_f20, R.id.pet_f21, R.id.pet_f22,
        R.id.pet_f23, R.id.pet_f24, R.id.pet_f25, R.id.pet_f26, R.id.pet_f27, R.id.pet_f28, R.id.pet_f29,
        R.id.pet_f30, R.id.pet_f31,
    )

    /** The six drawings of a move. */
    private fun drawings(species: Species, stage: Stage, move: PetMove): List<Int> = when (species) {
        Species.Cat -> when (stage) {
            Stage.Baby -> babyCat(move)
            Stage.Young -> youngCat(move)
            Stage.Adult -> adultCat(move)
        }
        Species.Dog -> when (stage) {
            Stage.Baby -> babyDog(move)
            Stage.Young -> youngDog(move)
            Stage.Adult -> adultDog(move)
        }
        // The only age drawn so far: see PetArt.drawnAs.
        Species.Marimo -> babyMarimo(move)
        Species.Fish -> babyFish(move)
    }

    private fun babyCat(move: PetMove): List<Int> = when (move) {
        PetMove.Eat -> listOf(
            R.drawable.pet_cat_baby_feed_1, R.drawable.pet_cat_baby_feed_2, R.drawable.pet_cat_baby_feed_3,
            R.drawable.pet_cat_baby_feed_4, R.drawable.pet_cat_baby_feed_5, R.drawable.pet_cat_baby_feed_6,
        )
        PetMove.Snack -> listOf(
            R.drawable.pet_cat_baby_snack_1, R.drawable.pet_cat_baby_snack_2, R.drawable.pet_cat_baby_snack_3,
            R.drawable.pet_cat_baby_snack_4, R.drawable.pet_cat_baby_snack_5, R.drawable.pet_cat_baby_snack_6,
        )
        PetMove.Run -> listOf(
            R.drawable.pet_cat_baby_play_1, R.drawable.pet_cat_baby_play_2, R.drawable.pet_cat_baby_play_3,
            R.drawable.pet_cat_baby_play_4, R.drawable.pet_cat_baby_play_5, R.drawable.pet_cat_baby_play_6,
        )
        PetMove.Yarn -> listOf(
            R.drawable.pet_cat_baby_yarn_1, R.drawable.pet_cat_baby_yarn_2, R.drawable.pet_cat_baby_yarn_3,
            R.drawable.pet_cat_baby_yarn_4, R.drawable.pet_cat_baby_yarn_5, R.drawable.pet_cat_baby_yarn_6,
        )
        PetMove.Box -> listOf(
            R.drawable.pet_cat_baby_box_1, R.drawable.pet_cat_baby_box_2, R.drawable.pet_cat_baby_box_3,
            R.drawable.pet_cat_baby_box_4, R.drawable.pet_cat_baby_box_5, R.drawable.pet_cat_baby_box_6,
        )
        PetMove.Shake -> listOf(
            R.drawable.pet_cat_baby_clean_1, R.drawable.pet_cat_baby_clean_2, R.drawable.pet_cat_baby_clean_3,
            R.drawable.pet_cat_baby_clean_4, R.drawable.pet_cat_baby_clean_5, R.drawable.pet_cat_baby_clean_6,
        )
        PetMove.Bath -> listOf(
            R.drawable.pet_cat_baby_bath_1, R.drawable.pet_cat_baby_bath_2, R.drawable.pet_cat_baby_bath_3,
            R.drawable.pet_cat_baby_bath_4, R.drawable.pet_cat_baby_bath_5, R.drawable.pet_cat_baby_bath_6,
        )
        PetMove.Stroke -> listOf(
            R.drawable.pet_cat_baby_stroke_1, R.drawable.pet_cat_baby_stroke_2, R.drawable.pet_cat_baby_stroke_3,
            R.drawable.pet_cat_baby_stroke_4, R.drawable.pet_cat_baby_stroke_5, R.drawable.pet_cat_baby_stroke_6,
        )
        PetMove.Heart -> listOf(
            R.drawable.pet_cat_baby_heart_1, R.drawable.pet_cat_baby_heart_2, R.drawable.pet_cat_baby_heart_3,
            R.drawable.pet_cat_baby_heart_4, R.drawable.pet_cat_baby_heart_5, R.drawable.pet_cat_baby_heart_6,
        )
        PetMove.Stretch -> listOf(
            R.drawable.pet_cat_baby_stretch_1, R.drawable.pet_cat_baby_stretch_2, R.drawable.pet_cat_baby_stretch_3,
            R.drawable.pet_cat_baby_stretch_4, R.drawable.pet_cat_baby_stretch_5, R.drawable.pet_cat_baby_stretch_6,
        )
        PetMove.Grumble -> listOf(
            R.drawable.pet_cat_baby_grumble_1, R.drawable.pet_cat_baby_grumble_2, R.drawable.pet_cat_baby_grumble_3,
            R.drawable.pet_cat_baby_grumble_4, R.drawable.pet_cat_baby_grumble_5, R.drawable.pet_cat_baby_grumble_6,
        )
    }

    private fun youngCat(move: PetMove): List<Int> = when (move) {
        PetMove.Eat -> listOf(
            R.drawable.pet_cat_young_feed_1, R.drawable.pet_cat_young_feed_2, R.drawable.pet_cat_young_feed_3,
            R.drawable.pet_cat_young_feed_4, R.drawable.pet_cat_young_feed_5, R.drawable.pet_cat_young_feed_6,
        )
        PetMove.Snack -> listOf(
            R.drawable.pet_cat_young_snack_1, R.drawable.pet_cat_young_snack_2, R.drawable.pet_cat_young_snack_3,
            R.drawable.pet_cat_young_snack_4, R.drawable.pet_cat_young_snack_5, R.drawable.pet_cat_young_snack_6,
        )
        PetMove.Run -> listOf(
            R.drawable.pet_cat_young_play_1, R.drawable.pet_cat_young_play_2, R.drawable.pet_cat_young_play_3,
            R.drawable.pet_cat_young_play_4, R.drawable.pet_cat_young_play_5, R.drawable.pet_cat_young_play_6,
        )
        PetMove.Yarn -> listOf(
            R.drawable.pet_cat_young_yarn_1, R.drawable.pet_cat_young_yarn_2, R.drawable.pet_cat_young_yarn_3,
            R.drawable.pet_cat_young_yarn_4, R.drawable.pet_cat_young_yarn_5, R.drawable.pet_cat_young_yarn_6,
        )
        PetMove.Box -> listOf(
            R.drawable.pet_cat_young_box_1, R.drawable.pet_cat_young_box_2, R.drawable.pet_cat_young_box_3,
            R.drawable.pet_cat_young_box_4, R.drawable.pet_cat_young_box_5, R.drawable.pet_cat_young_box_6,
        )
        PetMove.Shake -> listOf(
            R.drawable.pet_cat_young_clean_1, R.drawable.pet_cat_young_clean_2, R.drawable.pet_cat_young_clean_3,
            R.drawable.pet_cat_young_clean_4, R.drawable.pet_cat_young_clean_5, R.drawable.pet_cat_young_clean_6,
        )
        PetMove.Bath -> listOf(
            R.drawable.pet_cat_young_bath_1, R.drawable.pet_cat_young_bath_2, R.drawable.pet_cat_young_bath_3,
            R.drawable.pet_cat_young_bath_4, R.drawable.pet_cat_young_bath_5, R.drawable.pet_cat_young_bath_6,
        )
        PetMove.Stroke -> listOf(
            R.drawable.pet_cat_young_stroke_1, R.drawable.pet_cat_young_stroke_2, R.drawable.pet_cat_young_stroke_3,
            R.drawable.pet_cat_young_stroke_4, R.drawable.pet_cat_young_stroke_5, R.drawable.pet_cat_young_stroke_6,
        )
        PetMove.Heart -> listOf(
            R.drawable.pet_cat_young_heart_1, R.drawable.pet_cat_young_heart_2, R.drawable.pet_cat_young_heart_3,
            R.drawable.pet_cat_young_heart_4, R.drawable.pet_cat_young_heart_5, R.drawable.pet_cat_young_heart_6,
        )
        PetMove.Stretch -> listOf(
            R.drawable.pet_cat_young_stretch_1, R.drawable.pet_cat_young_stretch_2, R.drawable.pet_cat_young_stretch_3,
            R.drawable.pet_cat_young_stretch_4, R.drawable.pet_cat_young_stretch_5, R.drawable.pet_cat_young_stretch_6,
        )
        PetMove.Grumble -> listOf(
            R.drawable.pet_cat_young_grumble_1, R.drawable.pet_cat_young_grumble_2, R.drawable.pet_cat_young_grumble_3,
            R.drawable.pet_cat_young_grumble_4, R.drawable.pet_cat_young_grumble_5, R.drawable.pet_cat_young_grumble_6,
        )
    }

    private fun adultCat(move: PetMove): List<Int> = when (move) {
        PetMove.Eat -> listOf(
            R.drawable.pet_cat_adult_feed_1, R.drawable.pet_cat_adult_feed_2, R.drawable.pet_cat_adult_feed_3,
            R.drawable.pet_cat_adult_feed_4, R.drawable.pet_cat_adult_feed_5, R.drawable.pet_cat_adult_feed_6,
        )
        PetMove.Snack -> listOf(
            R.drawable.pet_cat_adult_snack_1, R.drawable.pet_cat_adult_snack_2, R.drawable.pet_cat_adult_snack_3,
            R.drawable.pet_cat_adult_snack_4, R.drawable.pet_cat_adult_snack_5, R.drawable.pet_cat_adult_snack_6,
        )
        PetMove.Run -> listOf(
            R.drawable.pet_cat_adult_play_1, R.drawable.pet_cat_adult_play_2, R.drawable.pet_cat_adult_play_3,
            R.drawable.pet_cat_adult_play_4, R.drawable.pet_cat_adult_play_5, R.drawable.pet_cat_adult_play_6,
        )
        PetMove.Yarn -> listOf(
            R.drawable.pet_cat_adult_yarn_1, R.drawable.pet_cat_adult_yarn_2, R.drawable.pet_cat_adult_yarn_3,
            R.drawable.pet_cat_adult_yarn_4, R.drawable.pet_cat_adult_yarn_5, R.drawable.pet_cat_adult_yarn_6,
        )
        PetMove.Box -> listOf(
            R.drawable.pet_cat_adult_box_1, R.drawable.pet_cat_adult_box_2, R.drawable.pet_cat_adult_box_3,
            R.drawable.pet_cat_adult_box_4, R.drawable.pet_cat_adult_box_5, R.drawable.pet_cat_adult_box_6,
        )
        PetMove.Shake -> listOf(
            R.drawable.pet_cat_adult_clean_1, R.drawable.pet_cat_adult_clean_2, R.drawable.pet_cat_adult_clean_3,
            R.drawable.pet_cat_adult_clean_4, R.drawable.pet_cat_adult_clean_5, R.drawable.pet_cat_adult_clean_6,
        )
        PetMove.Bath -> listOf(
            R.drawable.pet_cat_adult_bath_1, R.drawable.pet_cat_adult_bath_2, R.drawable.pet_cat_adult_bath_3,
            R.drawable.pet_cat_adult_bath_4, R.drawable.pet_cat_adult_bath_5, R.drawable.pet_cat_adult_bath_6,
        )
        PetMove.Stroke -> listOf(
            R.drawable.pet_cat_adult_stroke_1, R.drawable.pet_cat_adult_stroke_2, R.drawable.pet_cat_adult_stroke_3,
            R.drawable.pet_cat_adult_stroke_4, R.drawable.pet_cat_adult_stroke_5, R.drawable.pet_cat_adult_stroke_6,
        )
        PetMove.Heart -> listOf(
            R.drawable.pet_cat_adult_heart_1, R.drawable.pet_cat_adult_heart_2, R.drawable.pet_cat_adult_heart_3,
            R.drawable.pet_cat_adult_heart_4, R.drawable.pet_cat_adult_heart_5, R.drawable.pet_cat_adult_heart_6,
        )
        PetMove.Stretch -> listOf(
            R.drawable.pet_cat_adult_stretch_1, R.drawable.pet_cat_adult_stretch_2, R.drawable.pet_cat_adult_stretch_3,
            R.drawable.pet_cat_adult_stretch_4, R.drawable.pet_cat_adult_stretch_5, R.drawable.pet_cat_adult_stretch_6,
        )
        PetMove.Grumble -> listOf(
            R.drawable.pet_cat_adult_grumble_1, R.drawable.pet_cat_adult_grumble_2, R.drawable.pet_cat_adult_grumble_3,
            R.drawable.pet_cat_adult_grumble_4, R.drawable.pet_cat_adult_grumble_5, R.drawable.pet_cat_adult_grumble_6,
        )
    }

    private fun babyDog(move: PetMove): List<Int> = when (move) {
        PetMove.Eat -> listOf(
            R.drawable.pet_dog_baby_feed_1, R.drawable.pet_dog_baby_feed_2, R.drawable.pet_dog_baby_feed_3,
            R.drawable.pet_dog_baby_feed_4, R.drawable.pet_dog_baby_feed_5, R.drawable.pet_dog_baby_feed_6,
        )
        PetMove.Snack -> listOf(
            R.drawable.pet_dog_baby_snack_1, R.drawable.pet_dog_baby_snack_2, R.drawable.pet_dog_baby_snack_3,
            R.drawable.pet_dog_baby_snack_4, R.drawable.pet_dog_baby_snack_5, R.drawable.pet_dog_baby_snack_6,
        )
        PetMove.Run -> listOf(
            R.drawable.pet_dog_baby_play_1, R.drawable.pet_dog_baby_play_2, R.drawable.pet_dog_baby_play_3,
            R.drawable.pet_dog_baby_play_4, R.drawable.pet_dog_baby_play_5, R.drawable.pet_dog_baby_play_6,
        )
        PetMove.Yarn -> listOf(
            R.drawable.pet_dog_baby_yarn_1, R.drawable.pet_dog_baby_yarn_2, R.drawable.pet_dog_baby_yarn_3,
            R.drawable.pet_dog_baby_yarn_4, R.drawable.pet_dog_baby_yarn_5, R.drawable.pet_dog_baby_yarn_6,
        )
        PetMove.Box -> listOf(
            R.drawable.pet_dog_baby_box_1, R.drawable.pet_dog_baby_box_2, R.drawable.pet_dog_baby_box_3,
            R.drawable.pet_dog_baby_box_4, R.drawable.pet_dog_baby_box_5, R.drawable.pet_dog_baby_box_6,
        )
        PetMove.Shake -> listOf(
            R.drawable.pet_dog_baby_clean_1, R.drawable.pet_dog_baby_clean_2, R.drawable.pet_dog_baby_clean_3,
            R.drawable.pet_dog_baby_clean_4, R.drawable.pet_dog_baby_clean_5, R.drawable.pet_dog_baby_clean_6,
        )
        PetMove.Bath -> listOf(
            R.drawable.pet_dog_baby_bath_1, R.drawable.pet_dog_baby_bath_2, R.drawable.pet_dog_baby_bath_3,
            R.drawable.pet_dog_baby_bath_4, R.drawable.pet_dog_baby_bath_5, R.drawable.pet_dog_baby_bath_6,
        )
        PetMove.Stroke -> listOf(
            R.drawable.pet_dog_baby_stroke_1, R.drawable.pet_dog_baby_stroke_2, R.drawable.pet_dog_baby_stroke_3,
            R.drawable.pet_dog_baby_stroke_4, R.drawable.pet_dog_baby_stroke_5, R.drawable.pet_dog_baby_stroke_6,
        )
        PetMove.Heart -> listOf(
            R.drawable.pet_dog_baby_heart_1, R.drawable.pet_dog_baby_heart_2, R.drawable.pet_dog_baby_heart_3,
            R.drawable.pet_dog_baby_heart_4, R.drawable.pet_dog_baby_heart_5, R.drawable.pet_dog_baby_heart_6,
        )
        PetMove.Stretch -> listOf(
            R.drawable.pet_dog_baby_stretch_1, R.drawable.pet_dog_baby_stretch_2, R.drawable.pet_dog_baby_stretch_3,
            R.drawable.pet_dog_baby_stretch_4, R.drawable.pet_dog_baby_stretch_5, R.drawable.pet_dog_baby_stretch_6,
        )
        PetMove.Grumble -> listOf(
            R.drawable.pet_dog_baby_grumble_1, R.drawable.pet_dog_baby_grumble_2, R.drawable.pet_dog_baby_grumble_3,
            R.drawable.pet_dog_baby_grumble_4, R.drawable.pet_dog_baby_grumble_5, R.drawable.pet_dog_baby_grumble_6,
        )
    }

    private fun youngDog(move: PetMove): List<Int> = when (move) {
        PetMove.Eat -> listOf(
            R.drawable.pet_dog_young_feed_1, R.drawable.pet_dog_young_feed_2, R.drawable.pet_dog_young_feed_3,
            R.drawable.pet_dog_young_feed_4, R.drawable.pet_dog_young_feed_5, R.drawable.pet_dog_young_feed_6,
        )
        PetMove.Snack -> listOf(
            R.drawable.pet_dog_young_snack_1, R.drawable.pet_dog_young_snack_2, R.drawable.pet_dog_young_snack_3,
            R.drawable.pet_dog_young_snack_4, R.drawable.pet_dog_young_snack_5, R.drawable.pet_dog_young_snack_6,
        )
        PetMove.Run -> listOf(
            R.drawable.pet_dog_young_play_1, R.drawable.pet_dog_young_play_2, R.drawable.pet_dog_young_play_3,
            R.drawable.pet_dog_young_play_4, R.drawable.pet_dog_young_play_5, R.drawable.pet_dog_young_play_6,
        )
        PetMove.Yarn -> listOf(
            R.drawable.pet_dog_young_yarn_1, R.drawable.pet_dog_young_yarn_2, R.drawable.pet_dog_young_yarn_3,
            R.drawable.pet_dog_young_yarn_4, R.drawable.pet_dog_young_yarn_5, R.drawable.pet_dog_young_yarn_6,
        )
        PetMove.Box -> listOf(
            R.drawable.pet_dog_young_box_1, R.drawable.pet_dog_young_box_2, R.drawable.pet_dog_young_box_3,
            R.drawable.pet_dog_young_box_4, R.drawable.pet_dog_young_box_5, R.drawable.pet_dog_young_box_6,
        )
        PetMove.Shake -> listOf(
            R.drawable.pet_dog_young_clean_1, R.drawable.pet_dog_young_clean_2, R.drawable.pet_dog_young_clean_3,
            R.drawable.pet_dog_young_clean_4, R.drawable.pet_dog_young_clean_5, R.drawable.pet_dog_young_clean_6,
        )
        PetMove.Bath -> listOf(
            R.drawable.pet_dog_young_bath_1, R.drawable.pet_dog_young_bath_2, R.drawable.pet_dog_young_bath_3,
            R.drawable.pet_dog_young_bath_4, R.drawable.pet_dog_young_bath_5, R.drawable.pet_dog_young_bath_6,
        )
        PetMove.Stroke -> listOf(
            R.drawable.pet_dog_young_stroke_1, R.drawable.pet_dog_young_stroke_2, R.drawable.pet_dog_young_stroke_3,
            R.drawable.pet_dog_young_stroke_4, R.drawable.pet_dog_young_stroke_5, R.drawable.pet_dog_young_stroke_6,
        )
        PetMove.Heart -> listOf(
            R.drawable.pet_dog_young_heart_1, R.drawable.pet_dog_young_heart_2, R.drawable.pet_dog_young_heart_3,
            R.drawable.pet_dog_young_heart_4, R.drawable.pet_dog_young_heart_5, R.drawable.pet_dog_young_heart_6,
        )
        PetMove.Stretch -> listOf(
            R.drawable.pet_dog_young_stretch_1, R.drawable.pet_dog_young_stretch_2, R.drawable.pet_dog_young_stretch_3,
            R.drawable.pet_dog_young_stretch_4, R.drawable.pet_dog_young_stretch_5, R.drawable.pet_dog_young_stretch_6,
        )
        PetMove.Grumble -> listOf(
            R.drawable.pet_dog_young_grumble_1, R.drawable.pet_dog_young_grumble_2, R.drawable.pet_dog_young_grumble_3,
            R.drawable.pet_dog_young_grumble_4, R.drawable.pet_dog_young_grumble_5, R.drawable.pet_dog_young_grumble_6,
        )
    }

    private fun adultDog(move: PetMove): List<Int> = when (move) {
        PetMove.Eat -> listOf(
            R.drawable.pet_dog_adult_feed_1, R.drawable.pet_dog_adult_feed_2, R.drawable.pet_dog_adult_feed_3,
            R.drawable.pet_dog_adult_feed_4, R.drawable.pet_dog_adult_feed_5, R.drawable.pet_dog_adult_feed_6,
        )
        PetMove.Snack -> listOf(
            R.drawable.pet_dog_adult_snack_1, R.drawable.pet_dog_adult_snack_2, R.drawable.pet_dog_adult_snack_3,
            R.drawable.pet_dog_adult_snack_4, R.drawable.pet_dog_adult_snack_5, R.drawable.pet_dog_adult_snack_6,
        )
        PetMove.Run -> listOf(
            R.drawable.pet_dog_adult_play_1, R.drawable.pet_dog_adult_play_2, R.drawable.pet_dog_adult_play_3,
            R.drawable.pet_dog_adult_play_4, R.drawable.pet_dog_adult_play_5, R.drawable.pet_dog_adult_play_6,
        )
        PetMove.Yarn -> listOf(
            R.drawable.pet_dog_adult_yarn_1, R.drawable.pet_dog_adult_yarn_2, R.drawable.pet_dog_adult_yarn_3,
            R.drawable.pet_dog_adult_yarn_4, R.drawable.pet_dog_adult_yarn_5, R.drawable.pet_dog_adult_yarn_6,
        )
        PetMove.Box -> listOf(
            R.drawable.pet_dog_adult_box_1, R.drawable.pet_dog_adult_box_2, R.drawable.pet_dog_adult_box_3,
            R.drawable.pet_dog_adult_box_4, R.drawable.pet_dog_adult_box_5, R.drawable.pet_dog_adult_box_6,
        )
        PetMove.Shake -> listOf(
            R.drawable.pet_dog_adult_clean_1, R.drawable.pet_dog_adult_clean_2, R.drawable.pet_dog_adult_clean_3,
            R.drawable.pet_dog_adult_clean_4, R.drawable.pet_dog_adult_clean_5, R.drawable.pet_dog_adult_clean_6,
        )
        PetMove.Bath -> listOf(
            R.drawable.pet_dog_adult_bath_1, R.drawable.pet_dog_adult_bath_2, R.drawable.pet_dog_adult_bath_3,
            R.drawable.pet_dog_adult_bath_4, R.drawable.pet_dog_adult_bath_5, R.drawable.pet_dog_adult_bath_6,
        )
        PetMove.Stroke -> listOf(
            R.drawable.pet_dog_adult_stroke_1, R.drawable.pet_dog_adult_stroke_2, R.drawable.pet_dog_adult_stroke_3,
            R.drawable.pet_dog_adult_stroke_4, R.drawable.pet_dog_adult_stroke_5, R.drawable.pet_dog_adult_stroke_6,
        )
        PetMove.Heart -> listOf(
            R.drawable.pet_dog_adult_heart_1, R.drawable.pet_dog_adult_heart_2, R.drawable.pet_dog_adult_heart_3,
            R.drawable.pet_dog_adult_heart_4, R.drawable.pet_dog_adult_heart_5, R.drawable.pet_dog_adult_heart_6,
        )
        PetMove.Stretch -> listOf(
            R.drawable.pet_dog_adult_stretch_1, R.drawable.pet_dog_adult_stretch_2, R.drawable.pet_dog_adult_stretch_3,
            R.drawable.pet_dog_adult_stretch_4, R.drawable.pet_dog_adult_stretch_5, R.drawable.pet_dog_adult_stretch_6,
        )
        PetMove.Grumble -> listOf(
            R.drawable.pet_dog_adult_grumble_1, R.drawable.pet_dog_adult_grumble_2, R.drawable.pet_dog_adult_grumble_3,
            R.drawable.pet_dog_adult_grumble_4, R.drawable.pet_dog_adult_grumble_5, R.drawable.pet_dog_adult_grumble_6,
        )
    }

    private fun babyMarimo(move: PetMove): List<Int> = when (move) {
        PetMove.Eat -> listOf(
            R.drawable.pet_marimo_baby_feed_1, R.drawable.pet_marimo_baby_feed_2, R.drawable.pet_marimo_baby_feed_3,
            R.drawable.pet_marimo_baby_feed_4, R.drawable.pet_marimo_baby_feed_5, R.drawable.pet_marimo_baby_feed_6,
        )
        PetMove.Snack -> listOf(
            R.drawable.pet_marimo_baby_snack_1, R.drawable.pet_marimo_baby_snack_2, R.drawable.pet_marimo_baby_snack_3,
            R.drawable.pet_marimo_baby_snack_4, R.drawable.pet_marimo_baby_snack_5, R.drawable.pet_marimo_baby_snack_6,
        )
        PetMove.Run -> listOf(
            R.drawable.pet_marimo_baby_play_1, R.drawable.pet_marimo_baby_play_2, R.drawable.pet_marimo_baby_play_3,
            R.drawable.pet_marimo_baby_play_4, R.drawable.pet_marimo_baby_play_5, R.drawable.pet_marimo_baby_play_6,
        )
        PetMove.Yarn -> listOf(
            R.drawable.pet_marimo_baby_yarn_1, R.drawable.pet_marimo_baby_yarn_2, R.drawable.pet_marimo_baby_yarn_3,
            R.drawable.pet_marimo_baby_yarn_4, R.drawable.pet_marimo_baby_yarn_5, R.drawable.pet_marimo_baby_yarn_6,
        )
        PetMove.Box -> listOf(
            R.drawable.pet_marimo_baby_box_1, R.drawable.pet_marimo_baby_box_2, R.drawable.pet_marimo_baby_box_3,
            R.drawable.pet_marimo_baby_box_4, R.drawable.pet_marimo_baby_box_5, R.drawable.pet_marimo_baby_box_6,
        )
        PetMove.Shake -> listOf(
            R.drawable.pet_marimo_baby_clean_1, R.drawable.pet_marimo_baby_clean_2, R.drawable.pet_marimo_baby_clean_3,
            R.drawable.pet_marimo_baby_clean_4, R.drawable.pet_marimo_baby_clean_5, R.drawable.pet_marimo_baby_clean_6,
        )
        PetMove.Bath -> listOf(
            R.drawable.pet_marimo_baby_bath_1, R.drawable.pet_marimo_baby_bath_2, R.drawable.pet_marimo_baby_bath_3,
            R.drawable.pet_marimo_baby_bath_4, R.drawable.pet_marimo_baby_bath_5, R.drawable.pet_marimo_baby_bath_6,
        )
        PetMove.Stroke -> listOf(
            R.drawable.pet_marimo_baby_stroke_1, R.drawable.pet_marimo_baby_stroke_2, R.drawable.pet_marimo_baby_stroke_3,
            R.drawable.pet_marimo_baby_stroke_4, R.drawable.pet_marimo_baby_stroke_5, R.drawable.pet_marimo_baby_stroke_6,
        )
        PetMove.Heart -> listOf(
            R.drawable.pet_marimo_baby_heart_1, R.drawable.pet_marimo_baby_heart_2, R.drawable.pet_marimo_baby_heart_3,
            R.drawable.pet_marimo_baby_heart_4, R.drawable.pet_marimo_baby_heart_5, R.drawable.pet_marimo_baby_heart_6,
        )
        PetMove.Stretch -> listOf(
            R.drawable.pet_marimo_baby_stretch_1, R.drawable.pet_marimo_baby_stretch_2, R.drawable.pet_marimo_baby_stretch_3,
            R.drawable.pet_marimo_baby_stretch_4, R.drawable.pet_marimo_baby_stretch_5, R.drawable.pet_marimo_baby_stretch_6,
        )
        PetMove.Grumble -> listOf(
            R.drawable.pet_marimo_baby_grumble_1, R.drawable.pet_marimo_baby_grumble_2, R.drawable.pet_marimo_baby_grumble_3,
            R.drawable.pet_marimo_baby_grumble_4, R.drawable.pet_marimo_baby_grumble_5, R.drawable.pet_marimo_baby_grumble_6,
        )
    }

    private fun babyFish(move: PetMove): List<Int> = when (move) {
        PetMove.Eat -> listOf(
            R.drawable.pet_fish_baby_feed_1, R.drawable.pet_fish_baby_feed_2, R.drawable.pet_fish_baby_feed_3,
            R.drawable.pet_fish_baby_feed_4, R.drawable.pet_fish_baby_feed_5, R.drawable.pet_fish_baby_feed_6,
        )
        PetMove.Snack -> listOf(
            R.drawable.pet_fish_baby_snack_1, R.drawable.pet_fish_baby_snack_2, R.drawable.pet_fish_baby_snack_3,
            R.drawable.pet_fish_baby_snack_4, R.drawable.pet_fish_baby_snack_5, R.drawable.pet_fish_baby_snack_6,
        )
        PetMove.Run -> listOf(
            R.drawable.pet_fish_baby_play_1, R.drawable.pet_fish_baby_play_2, R.drawable.pet_fish_baby_play_3,
            R.drawable.pet_fish_baby_play_4, R.drawable.pet_fish_baby_play_5, R.drawable.pet_fish_baby_play_6,
        )
        PetMove.Yarn -> listOf(
            R.drawable.pet_fish_baby_yarn_1, R.drawable.pet_fish_baby_yarn_2, R.drawable.pet_fish_baby_yarn_3,
            R.drawable.pet_fish_baby_yarn_4, R.drawable.pet_fish_baby_yarn_5, R.drawable.pet_fish_baby_yarn_6,
        )
        PetMove.Box -> listOf(
            R.drawable.pet_fish_baby_box_1, R.drawable.pet_fish_baby_box_2, R.drawable.pet_fish_baby_box_3,
            R.drawable.pet_fish_baby_box_4, R.drawable.pet_fish_baby_box_5, R.drawable.pet_fish_baby_box_6,
        )
        PetMove.Shake -> listOf(
            R.drawable.pet_fish_baby_clean_1, R.drawable.pet_fish_baby_clean_2, R.drawable.pet_fish_baby_clean_3,
            R.drawable.pet_fish_baby_clean_4, R.drawable.pet_fish_baby_clean_5, R.drawable.pet_fish_baby_clean_6,
        )
        PetMove.Bath -> listOf(
            R.drawable.pet_fish_baby_bath_1, R.drawable.pet_fish_baby_bath_2, R.drawable.pet_fish_baby_bath_3,
            R.drawable.pet_fish_baby_bath_4, R.drawable.pet_fish_baby_bath_5, R.drawable.pet_fish_baby_bath_6,
        )
        PetMove.Stroke -> listOf(
            R.drawable.pet_fish_baby_stroke_1, R.drawable.pet_fish_baby_stroke_2, R.drawable.pet_fish_baby_stroke_3,
            R.drawable.pet_fish_baby_stroke_4, R.drawable.pet_fish_baby_stroke_5, R.drawable.pet_fish_baby_stroke_6,
        )
        PetMove.Heart -> listOf(
            R.drawable.pet_fish_baby_heart_1, R.drawable.pet_fish_baby_heart_2, R.drawable.pet_fish_baby_heart_3,
            R.drawable.pet_fish_baby_heart_4, R.drawable.pet_fish_baby_heart_5, R.drawable.pet_fish_baby_heart_6,
        )
        PetMove.Stretch -> listOf(
            R.drawable.pet_fish_baby_stretch_1, R.drawable.pet_fish_baby_stretch_2, R.drawable.pet_fish_baby_stretch_3,
            R.drawable.pet_fish_baby_stretch_4, R.drawable.pet_fish_baby_stretch_5, R.drawable.pet_fish_baby_stretch_6,
        )
        PetMove.Grumble -> listOf(
            R.drawable.pet_fish_baby_grumble_1, R.drawable.pet_fish_baby_grumble_2, R.drawable.pet_fish_baby_grumble_3,
            R.drawable.pet_fish_baby_grumble_4, R.drawable.pet_fish_baby_grumble_5, R.drawable.pet_fish_baby_grumble_6,
        )
    }

    /** Every frame of a move in the order it shows. */
    fun frames(species: Species, stage: Stage, move: PetMove): List<Int> =
        drawings(species, stage, move).let { six -> ORDER.getValue(move).map { six[it - 1] } }

    /** The run and the shake have a layout of their own; every other move shows 16 frames at an easy pace. */
    fun layout(move: PetMove): Int = when (move) {
        PetMove.Run -> R.layout.widget_pet_play
        PetMove.Shake -> R.layout.widget_pet_clean
        else -> R.layout.widget_pet_move
    }

    /** The first three moves end on the picture for their mood, the others on their own last drawing. */
    fun endsOnMood(move: PetMove): Boolean = move == PetMove.Eat || move == PetMove.Run || move == PetMove.Shake
}
