package com.micro.gameportal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReversiGameTest {

    private fun ReversiGame.indexOf(col: Int, row: Int) = row * 8 + col

    @Test
    fun `initial position has four starting discs and legal moves for dark`() {
        val game = ReversiGame()
        assertEquals(2, game.cells.count { it == ReversiGame.DARK })
        assertEquals(2, game.cells.count { it == ReversiGame.LIGHT })
        assertEquals(ReversiGame.DARK, game.current)
        val moves = game.legalMoves(ReversiGame.DARK)
        // Standard opening: dark has exactly 4 legal moves (d3, c4, f5, e6).
        assertEquals(4, moves.size)
        assertTrue(moves.contains(game.indexOf(col = 3, row = 2)))
        assertTrue(moves.contains(game.indexOf(col = 2, row = 3)))
        assertTrue(moves.contains(game.indexOf(col = 5, row = 4)))
        assertTrue(moves.contains(game.indexOf(col = 4, row = 5)))
    }

    @Test
    fun `playing d3 flips one light disc`() {
        val game = ReversiGame()
        val d3 = game.indexOf(col = 3, row = 2)
        val flips = game.flipsFor(ReversiGame.DARK, d3)
        assertEquals(listOf(game.indexOf(col = 3, row = 3)), flips)
        assertTrue(game.play(d3))
        assertEquals(ReversiGame.DARK, game.cells[d3])
        assertEquals(ReversiGame.DARK, game.cells[game.indexOf(col = 3, row = 3)])
        assertEquals(ReversiGame.LIGHT, game.current)
    }

    @Test
    fun `illegal move is rejected and does not change state`() {
        val game = ReversiGame()
        val corner = game.indexOf(col = 0, row = 0)
        assertFalse(game.play(corner))
        assertEquals(ReversiGame.DARK, game.current)
        assertEquals(2, game.cells.count { it == ReversiGame.DARK })
    }

    @Test
    fun `restore reproduces a given position and current player`() {
        val game = ReversiGame()
        val d3 = game.indexOf(col = 3, row = 2)
        game.play(d3)
        val restored = ReversiGame()
        restored.restore(game.cells.copyOf(), game.current)
        assertEquals(game.current, restored.current)
        assertTrue(restored.cells.contentEquals(game.cells))
        val moves = restored.legalMoves(ReversiGame.LIGHT)
        assertTrue(moves.isNotEmpty())
    }

    @Test
    fun `game played to completion terminates and reports a winner`() {
        val game = ReversiGame()
        var guard = 0
        while (!game.isOver && guard < 200) {
            val player = game.current
            val moves = game.legalMoves(player)
            if (moves.isEmpty()) {
                // No move for current: exercise the engine's pass path.
                assertTrue(game.passIfNoMove() || game.isOver)
                continue
            }
            game.play(moves.first())
            guard++
        }
        assertTrue("game should terminate", game.isOver)
        val dark = game.darkCount
        val light = game.lightCount
        assertEquals(64, dark + light)
        when {
            dark > light -> assertEquals(ReversiGame.DARK, game.winner())
            light > dark -> assertEquals(ReversiGame.LIGHT, game.winner())
            else -> assertEquals(0, game.winner())
        }
    }

    @Test
    fun `ai helper returns a legal move`() {
        val game = ReversiGame()
        val move = reversiBestMove(game)
        assertTrue(move >= 0)
        assertTrue(game.legalMoves(game.current).contains(move))
    }
}
