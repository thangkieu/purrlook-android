package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.PetMove
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.core.Stage
import com.thangkieu.purrlook.widgets.PetMoves
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PetMovesTest {
    @Test
    fun catsAndDogsOfEveryAgeHaveEveryMoveWithDrawingsOfTheirOwn() {
        val seen = mutableSetOf<Int>()
        for (species in Species.entries) for (stage in Stage.entries) for (move in PetMove.entries) {
            val frames = PetMoves.frames(species, stage, move)
            assertEquals("$species $stage $move", if (move == PetMove.Run) 32 else 16, frames.size)
            assertTrue("$species $stage $move", frames.toSet().size >= 5)
            assertTrue("$species $stage $move shares no drawing", frames.toSet().none { it in seen })
            seen += frames
        }
    }
}
