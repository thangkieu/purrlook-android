package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.PetMove
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.core.Stage
import com.thangkieu.purrlook.widgets.PetMoves
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PetMovesTest {
    @Test
    fun youngAndAdultCatsHaveEveryMoveWithDrawingsOfTheirOwn() {
        val seen = mutableSetOf<Int>()
        for (stage in listOf(Stage.Young, Stage.Adult)) for (move in PetMove.entries) {
            val frames = PetMoves.frames(Species.Cat, stage, move)!!
            assertEquals("$stage $move", if (move == PetMove.Run) 32 else 16, frames.size)
            assertTrue("$stage $move", frames.toSet().size >= 5)
            assertTrue("$stage $move shares no drawing", frames.toSet().none { it in seen })
            seen += frames
        }
    }

    @Test
    fun aPetWithoutDrawingsHasNoMoves() {
        assertNull(PetMoves.frames(Species.Cat, Stage.Baby, PetMove.Eat))
        assertNull(PetMoves.frames(Species.Dog, Stage.Adult, PetMove.Eat))
    }
}
