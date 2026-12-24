package com.thangkieu.purrlook

import com.thangkieu.purrlook.core.Mood
import com.thangkieu.purrlook.core.PetMove
import com.thangkieu.purrlook.core.Species
import com.thangkieu.purrlook.core.Stage
import com.thangkieu.purrlook.widgets.PetArt
import com.thangkieu.purrlook.widgets.PetMoves
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PetMovesTest {
    @Test
    fun everyPetHasEveryMoveWithDrawingsOfItsOwn() {
        val seen = mutableSetOf<Int>()
        for (species in Species.entries) for (stage in Stage.entries.filter { PetArt.drawnAs(species, it) == it }) for (move in PetMove.entries) {
            val frames = PetMoves.frames(species, stage, move)
            assertEquals("$species $stage $move", if (move == PetMove.Run) 32 else 16, frames.size)
            assertTrue("$species $stage $move", frames.toSet().size >= 5)
            assertTrue("$species $stage $move shares no drawing", frames.toSet().none { it in seen })
            seen += frames
        }
    }

    @Test
    fun theMarimoAndTheFishAreDrawnTheSameAtEveryAge() {
        for (species in listOf(Species.Cat, Species.Dog)) for (stage in Stage.entries) assertEquals(stage, PetArt.drawnAs(species, stage))
        for (species in listOf(Species.Marimo, Species.Fish)) for (stage in Stage.entries) {
            for (move in PetMove.entries) assertEquals(PetMoves.frames(species, Stage.Baby, move), PetMoves.frames(species, stage, move))
            for (mood in Mood.entries) assertEquals(PetArt.of(species, Stage.Baby, mood), PetArt.of(species, stage, mood))
        }
        val pictures = Species.entries.flatMap { s -> Mood.entries.map { PetArt.of(s, Stage.Baby, it) } }
        assertEquals("every baby has a picture for every mood", pictures.size, pictures.toSet().size)
    }
}
