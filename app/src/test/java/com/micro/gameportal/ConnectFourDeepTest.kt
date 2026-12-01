package com.micro.gameportal

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectFourDeepTest {

    private fun game(): ConnectFourGame = ConnectFourGame()

    private fun col(board: List<Int>, col: Int) = List(board.size) { board[it] }

    @Test
    fun `wins are detected in all four directions`() {
        // Horizontal.
        run {
            val g = game()
            // RED drops 0,1,2,3 with YELLOW interrupting other columns.
            assertTrue(g.drop(0)); assertTrue(g.drop(6))
            assertTrue(g.drop(1)); assertTrue(g.drop(6))
            assertTrue(g.drop(2)); assertTrue(g.drop(5))
            assertTrue(g.drop(3))
            assertEquals(ConnectFourGame.RED, g.winner)
        }
        // Vertical.
        run {
            val g = game()
            assertTrue(g.drop(0)); assertTrue(g.drop(1))
            assertTrue(g.drop(0)); assertTrue(g.drop(1))
            assertTrue(g.drop(0)); assertTrue(g.drop(1))
            assertTrue(g.drop(0))
            assertEquals(ConnectFourGame.RED, g.winner)
        }
        // Diagonal up-right.
        run {
            val g = game()
            // Set up directly: cells r0..r5 x c0..c6, row-major.
            val cells = IntArray(42)
            // RED diagonal at (2,0) (3,1) (4,2) (5,3): index = row*7+col
            listOf(2 * 7 + 0, 3 * 7 + 1, 4 * 7 + 2).forEach { cells[it] = ConnectFourGame.RED }
            // YELLOW blockers
            cells[5 * 7 + 0] = ConnectFourGame.YELLOW
            cells[4 * 7 + 1] = ConnectFourGame.YELLOW
            cells[3 * 7 + 2] = ConnectFourGame.YELLOW
            g.restore(cells, ConnectFourGame.RED)
            // RED drops into column 3, landing at (5,3) completing the diagonal.
            assertTrue(g.drop(3))
            assertEquals(ConnectFourGame.RED, g.winner)
            assertEquals(4, g.winningCells?.size)
        }
        // Diagonal down-right: RED at (5,0) (4,1) (3,2); col 3 is pre-filled
        // up to row 3 so the drop lands at (2,3) and completes the diagonal.
        run {
            val g = game()
            val cells = IntArray(42)
            listOf(5 * 7 + 0, 4 * 7 + 1, 3 * 7 + 2).forEach { cells[it] = ConnectFourGame.RED }
            cells[5 * 7 + 3] = ConnectFourGame.YELLOW
            cells[4 * 7 + 3] = ConnectFourGame.YELLOW
            cells[3 * 7 + 3] = ConnectFourGame.YELLOW
            g.restore(cells, ConnectFourGame.RED)
            assertTrue("landing should be row 2", g.landingRow(3) == 2)
            assertTrue(g.drop(3))
            assertEquals(ConnectFourGame.RED, g.winner)
        }
    }

    @Test
    fun `a full column rejects further drops`() {
        val g = game()
        // The current player alternates automatically, so six drops into the
        // same column alternate R,Y,R,Y,R,Y - no four-run can form.
        repeat(3) { i ->
            assertTrue("RED drop " + i, g.drop(0))
            assertTrue("YELLOW drop " + i, g.drop(0))
            assertTrue("RED col1 " + i, g.drop(1))
            assertTrue("YELLOW col1 " + i, g.drop(1))
        }
        // Column 0 is full: further drops rejected.
        assertFalse(g.drop(0))
        assertTrue(g.drop(4))
    }

    /** True when [cells] contains no CONNECT run of a single player. */
    private fun hasNoFourRun(cells: IntArray): Boolean {
        val dirs = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)
        for (r in 0 until 6) {
            for (c in 0 until 7) {
                dirs.forEach { (dr, dc) ->
                    var count = 0
                    var rr = r; var cc = c
                    while (rr in 0 until 6 && cc in 0 until 7) {
                        val v = cells[rr * 7 + cc]
                        count = if (v != ConnectFourGame.EMPTY && v == cells[r * 7 + c]) count + 1 else 1
                        if (count >= 4) return false
                        rr += dr; cc += dc
                    }
                }
            }
        }
        return true
    }

    @Test
    fun `a full board with no winner is a draw and is over`() {
        val g = game()
        val cells = IntArray(42)
        // Column-pair pattern: even columns fill bottom-up R,R,Y,Y,R,R; odd
        // columns Y,Y,R,R,Y,Y. Rows alternate; diagonals flip every step.
        for (row in 0 until 6) {
            for (c in 0 until 7) {
                // index from bottom: 0 = bottom row
                val fromBottom = 5 - row
                val evenCol = c % 2 == 0
                cells[row * 7 + c] = if (
                    ((fromBottom / 2) % 2 == 0) == evenCol
                ) ConnectFourGame.RED else ConnectFourGame.YELLOW
            }
        }
        assertTrue("fixture must not contain a four-run", hasNoFourRun(cells))
        g.restore(cells, ConnectFourGame.RED)
        assertTrue(g.isFull)
        assertTrue(g.isOver)
        assertEquals(ConnectFourGame.EMPTY, g.winner)
    }

    @Test
    fun `restore reproduces position and current player`() {
        val g = game()
        g.drop(0); g.drop(3)
        val r = game()
        r.restore(g.cells.copyOf(), g.current)
        assertTrue(r.cells.contentEquals(g.cells))
        assertEquals(g.current, r.current)
        assertTrue(r.drop(2))
    }

    @Test
    fun `exactly one cell changes per legal drop`() {
        val g = game()
        val before = g.cells.copyOf()
        assertTrue(g.drop(4))
        val changed = g.cells.withIndex().count { it.value != before[it.index] }
        assertEquals(1, changed)
    }

    @Test
    fun `random playouts always terminate with a legal result`() {
        for (seed in 1L..30L) {
            val g = game()
            val rng = Random(seed)
            var drops = 0
            while (!g.isOver && drops < 42) {
                val playable = (0 until 7).filter { g.landingRow(it) >= 0 }
                assertTrue(playable.isNotEmpty())
                val chosen = playable.random(rng)
                if (g.drop(chosen)) drops++
            }
            assertTrue(g.isOver)
        }
    }
}

class ConnectFourAiDeepTest {

    @Test
    fun `AI takes its own immediate winning column`() {
        // YELLOW three in a row horizontally with open fourth.
        val g = ConnectFourGame()
        val cells = IntArray(42)
        // YELLOW at (5,1) (5,2) (5,3); the winning cell (5,0) is open.
        cells[5 * 7 + 1] = ConnectFourGame.YELLOW
        cells[5 * 7 + 2] = ConnectFourGame.YELLOW
        cells[5 * 7 + 3] = ConnectFourGame.YELLOW
        cells[4 * 7 + 5] = ConnectFourGame.RED
        g.restore(cells, ConnectFourGame.YELLOW)
        val move = ConnectFourAi(g).bestMove()
        assertTrue(g.drop(move))
        assertEquals("AI missed its own win at col 0", ConnectFourGame.YELLOW, g.winner)
    }

    @Test
    fun `AI blocks the opponent's immediate winning column`() {
        val g = ConnectFourGame()
        val cells = IntArray(42)
        // RED threatens (5,3) via (5,0) (5,1) (5,2).
        cells[5 * 7 + 0] = ConnectFourGame.RED
        cells[5 * 7 + 1] = ConnectFourGame.RED
        cells[5 * 7 + 2] = ConnectFourGame.RED
        cells[4 * 7 + 0] = ConnectFourGame.YELLOW
        cells[4 * 7 + 1] = ConnectFourGame.YELLOW
        g.restore(cells, ConnectFourGame.YELLOW)
        val move = ConnectFourAi(g).bestMove()
        // After AI's move, RED must have no immediate win.
        assertTrue(g.drop(move))
        if (g.winner == ConnectFourGame.EMPTY) {
            val redWinsNow = (0 until 7).any { c ->
                val probe = ConnectFourGame()
                probe.restore(g.cells.copyOf(), ConnectFourGame.RED)
                probe.drop(c) && probe.winner == ConnectFourGame.RED
            }
            assertFalse("RED still has an immediate win", redWinsNow)
        }
    }

    @Test
    fun `AI never plays a full column`() {
        val g = ConnectFourGame()
        val cells = IntArray(42)
        // Column 3 completely full.
        for (r in 0 until 6) cells[r * 7 + 3] = if (r % 2 == 0) ConnectFourGame.RED else ConnectFourGame.YELLOW
        g.restore(cells, ConnectFourGame.YELLOW)
        val move = ConnectFourAi(g).bestMove()
        assertTrue(move in 0..6)
        assertTrue(move != 3)
        assertTrue(g.drop(move))
    }
}
