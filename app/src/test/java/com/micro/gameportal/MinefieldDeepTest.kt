package com.micro.gameportal

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MinefieldSafetyTest {

    @Test
    fun `first tap never hits a mine and plants the exact mine count`() {
        repeat(50) { i ->
            val field = Minefield(rows = 8, cols = 8, mineCount = 10, seed = i.toLong())
            val first = (i * 7) % 64
            val hit = field.tap(first)
            assertFalse("seed=$i first tap hit a mine", hit)
            assertTrue(field.planted)
            assertFalse("seed=$i mine on tapped cell", field.mines[first])
            assertEquals(10, field.mines.count { it })
        }
    }

    @Test
    fun `first tap on a zero cell floods a connected region`() {
        val field = Minefield(rows = 8, cols = 8, mineCount = 5, seed = 3)
        field.tap(0)
        // Everything revealed must be connected to the tapped cell through zeros.
        assertTrue(field.states[0] == Minefield.REVEALED)
        val revealed = field.states.withIndex().filter { it.value == Minefield.REVEALED }.map { it.index }
        assertTrue(revealed.isNotEmpty())
        revealed.forEach { idx ->
            // No revealed cell may be a mine.
            assertFalse(field.mines[idx])
            // A revealed number cell must have a zero (or be the origin).
            if (field.adjacentMines(idx) > 0 && idx != 0) {
                val touchesZero = field.neighbors(idx).any {
                    field.states[it] == Minefield.REVEALED && field.adjacentMines(it) == 0
                }
                assertTrue("cell $idx revealed but isolated", touchesZero || idx == 0)
            }
        }
        // Adjacency numbers are consistent with the mine layout.
        revealed.forEach { idx ->
            assertEquals(field.neighbors(idx).count { field.mines[it] }, field.adjacentMines(idx))
        }
    }

    @Test
    fun `flags toggle and block reveal, but cannot flag revealed cells`() {
        val field = Minefield(rows = 8, cols = 8, mineCount = 10, seed = 4)
        val index = 27
        assertTrue(field.toggleFlag(index))
        assertEquals(Minefield.FLAGGED, field.states[index])
        assertFalse("tap on a flagged cell must be rejected", field.tap(index))
        field.toggleFlag(index)
        assertEquals(Minefield.HIDDEN, field.states[index])
        field.tap(index)
        if (field.states[index] == Minefield.REVEALED) {
            assertFalse(field.toggleFlag(index))
        }
    }

    @Test
    fun `tapping a mine ends the game and blocks further taps`() {
        // Force a known mine: plant happens on first tap elsewhere; instead use a
        // dense board where most taps hit.
        val field = Minefield(rows = 4, cols = 4, mineCount = 14, seed = 8)
        var foundMine = false
        for (i in 0 until 16) {
            if (field.states[i] == Minefield.REVEALED) continue
            if (field.tap(i)) {
                foundMine = true
                assertEquals(Minefield.BLAST, field.states[i])
                break
            }
        }
        assertTrue(foundMine)
        assertTrue(field.isOver)
        assertTrue(field.hitMine)
        assertFalse(field.isWon)
        // further taps ignored
        for (i in 0 until 16) assertFalse(field.tap(i))
    }

    @Test
    fun `revealing every safe cell wins even with mines unflagged`() {
        val field = Minefield(rows = 4, cols = 4, mineCount = 5, seed = 12)
        field.tap(0) // plants
        // Reveal all cells known to be safe (everything except actual mines).
        val safe = (0 until 16).filter { !field.mines[it] }
        safe.forEach { idx ->
            if (field.states[idx] != Minefield.REVEALED) {
                if (field.toggleFlag(idx)) field.toggleFlag(idx) // unflag if flagged by flood? flood only reveals
                field.tap(idx)
            }
        }
        assertTrue(field.isWon)
        assertFalse(field.hitMine)
        assertTrue(field.isOver)
    }

    @Test
    fun `dense mine count is honoured exactly`() {
        val field = Minefield(rows = 4, cols = 4, mineCount = 15, seed = 6)
        field.tap(0)
        assertEquals(15, field.mines.count { it })
    }

    @Test
    fun `neighbors cover the correct ring at corners, edges and centre`() {
        val field = Minefield(rows = 3, cols = 3, mineCount = 1, seed = 1)
        field.tap(0)
        assertEquals(3, field.neighbors(0).size)      // corner
        assertEquals(listOf(1, 3, 4), field.neighbors(0).sorted())
        assertEquals(5, field.neighbors(1).size)      // edge
        assertEquals(listOf(0, 2, 3, 4, 5), field.neighbors(1).sorted())
        assertEquals(8, field.neighbors(4).size)      // centre
        assertEquals(listOf(0, 1, 2, 3, 5, 6, 7, 8), field.neighbors(4).sorted())
    }

    @Test
    fun `restore reproduces mid-game state`() {
        val field = Minefield(rows = 8, cols = 8, mineCount = 10, seed = 9)
        field.tap(0)
        val restored = Minefield(rows = 8, cols = 8, mineCount = 10, seed = 99)
        restored.restore(field.mines, field.states, field.planted, field.hitMine)
        assertTrue(restored.mines.contentEquals(field.mines))
        assertTrue(restored.states.contentEquals(field.states))
        assertEquals(field.planted, restored.planted)
        assertEquals(field.hitMine, restored.hitMine)
    }
}
