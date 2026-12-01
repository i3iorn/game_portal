package com.micro.gameportal

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReversiPropertyTest {

    @Test
    fun `disc counts increase by exactly one per legal move`() {
        for (seed in 1L..20L) {
            val game = ReversiGame()
            val rng = Random(seed * 31)
            var plays = 0
            while (!game.isOver && plays < 80) {
                val moves = game.legalMoves(game.current)
                if (moves.isEmpty()) {
                    assertTrue(game.passIfNoMove() || game.isOver)
                    continue
                }
                val before = game.darkCount + game.lightCount
                assertTrue(game.play(moves.random(rng)))
                assertEquals(before + 1, game.darkCount + game.lightCount)
                plays++
            }
            assertTrue(game.isOver)
            assertEquals(64, game.darkCount + game.lightCount)
        }
    }

    @Test
    fun `empty cells shrink by exactly one per play`() {
        for (seed in 1L..20L) {
            val game = ReversiGame()
            val rng = Random(seed)
            var plays = 0
            while (!game.isOver && plays < 80) {
                val moves = game.legalMoves(game.current)
                if (moves.isEmpty()) { assertTrue(game.passIfNoMove() || game.isOver); continue }
                val emptiesBefore = game.cells.count { it == ReversiGame.EMPTY }
                assertTrue(game.play(moves.random(rng)))
                assertEquals(emptiesBefore - 1, game.cells.count { it == ReversiGame.EMPTY })
                plays++
            }
            assertTrue(game.isOver)
            assertEquals(0, game.cells.count { it == ReversiGame.EMPTY })
        }
    }

    @Test
    fun `play is rejected on occupied and non-flipping cells`() {
        val game = ReversiGame()
        val d3 = 3 * 8 + 2
        assertFalse(game.play(0))       // corner: no flip
        assertFalse(game.play(d3 - 8 - 1))
        // Occupied cell after a real move:
        val real = game.legalMoves(ReversiGame.DARK).first()
        assertTrue(game.play(real))
        assertFalse(game.play(real))    // now occupied
    }

    @Test
    fun `passIfNoMove is a no-op while the mover has a legal move`() {
        val game = ReversiGame()
        assertFalse(game.passIfNoMove())
        assertEquals(ReversiGame.DARK, game.current)
    }

    @Test
    fun `winner is consistent with disc counts`() {
        for (seed in 1L..20L) {
            val game = ReversiGame()
            val rng = Random(seed)
            var plays = 0
            while (!game.isOver && plays < 80) {
                val moves = game.legalMoves(game.current)
                if (moves.isEmpty()) { assertTrue(game.passIfNoMove() || game.isOver); continue }
                game.play(moves.random(rng))
                plays++
            }
            when {
                game.darkCount > game.lightCount -> assertEquals(ReversiGame.DARK, game.winner())
                game.lightCount > game.darkCount -> assertEquals(ReversiGame.LIGHT, game.winner())
                else -> assertEquals(0, game.winner())
            }
        }
    }

    @Test
    fun `restore reproduces an ongoing position and passes resolve identically`() {
        val game = ReversiGame()
        val move = game.legalMoves(ReversiGame.DARK).first()
        assertTrue(game.play(move))
        val restored = ReversiGame()
        restored.restore(game.cells.copyOf(), game.current)
        assertTrue(restored.cells.contentEquals(game.cells))
        assertEquals(game.current, restored.current)
        assertEquals(game.legalMoves(game.current).size, restored.legalMoves(restored.current).size)
    }
}
