package com.micro.gameportal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NonogramGameTest {

    @Test
    fun `clues match the solution runs`() {
        val game = NonogramGame(size = 5, seed = 42)
        listOf('r' to true, 'c' to false).forEach { (axis, isRow) ->
            val clues = if (isRow) game.rowClues() else game.colClues()
            assertEquals(5, clues.size)
            clues.forEachIndexed { i, clue ->
                val line = (0 until 5).map { j ->
                    if (isRow) game.solution[i * 5 + j] else game.solution[j * 5 + i]
                }
                val expected = ArrayList<Int>()
                var run = 0
                line.forEach { filled ->
                    if (filled) run++ else { if (run > 0) expected.add(run); run = 0 }
                }
                if (run > 0) expected.add(run)
                assertEquals("axis ${if (isRow) "row" else "col"} $i", expected, clue)
            }
        }
    }

    @Test
    fun `solution is neither empty nor full`() {
        val game = NonogramGame(size = 5, seed = 7)
        val filled = game.solution.count { it }
        assertTrue(filled in 1..24)
    }

    @Test
    fun `solving by filling solution cells reports solved`() {
        val game = NonogramGame(size = 5, seed = 11)
        game.solution.forEachIndexed { i, v ->
            if (v) game.tap(i)
        }
        assertTrue(game.isSolved)
        assertEquals(game.solution.count { it }, game.filledCount)
    }

    @Test
    fun `marks do not count as fills and clearing works`() {
        val game = NonogramGame(size = 5, seed = 3)
        val cell = 0
        assertFalse(game.solution[cell] == true && game.filled[cell])
        game.mark(cell)
        assertFalse(game.filled[cell])
        assertTrue(game.marked[cell])
        game.mark(cell)
        assertFalse(game.marked[cell])
        game.tap(cell)
        assertTrue(game.filled[cell])
        assertFalse(game.marked[cell])
    }

    @Test
    fun `restore reproduces serialized state`() {
        val game = NonogramGame(size = 5, seed = 5)
        game.tap(0)
        game.mark(3)
        val restored = NonogramGame(size = 5, seed = 1)
        restored.restore(game.solution.copyOf(), game.filled.copyOf(), game.marked.copyOf())
        assertTrue(restored.solution.contentEquals(game.solution))
        assertTrue(restored.filled.contentEquals(game.filled))
        assertTrue(restored.marked.contentEquals(game.marked))
    }
}
