package com.micro.gameportal

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Solvability is the core promise of the shuffle: it is produced by legal
 * slides from the solved board, so it must always be solvable. Verified via
 * the standard parity criterion:
 *  - odd N: solvable iff inversion count is even
 *  - even N: solvable iff inversions + row-of-blank-counted-from-bottom is odd
 */
class SlidingPuzzleSolvabilityTest {

    private fun inversionCount(board: IntArray, blank: Int): Int {
        var count = 0
        for (i in board.indices) {
            for (j in i + 1 until board.size) {
                if (board[i] != blank && board[j] != blank && board[i] > board[j]) count++
            }
        }
        return count
    }

    private fun solvable(board: IntArray, size: Int): Boolean {
        val inversions = inversionCount(board, SlidingPuzzleGame.emptyValue(size))
        return if (size % 2 == 1) {
            inversions % 2 == 0
        } else {
            val blankRowFromBottom = size - (board.indexOf(size * size) / size)
            (inversions + blankRowFromBottom) % 2 == 1
        }
    }

    @Test
    fun `fresh games are solvable across many seeds and sizes`() {
        for (size in intArrayOf(3, 4, 5)) {
            repeat(50) { i ->
                val game = SlidingPuzzleGame(size = size, seed = 1_000L * size + i)
                assertTrue("size=$size seed=${1_000L * size + i}", solvable(game.board, size))
            }
        }
    }

    @Test
    fun `newGame reshuffles into a solvable position`() {
        val game = SlidingPuzzleGame(size = 4, seed = 7)
        repeat(30) { i ->
            game.newGame(seed = 100L + i)
            assertTrue("seed=${100L + i}", solvable(game.board, 4))
        }
    }

    @Test
    fun `shuffle actually scrambles the board`() {
        repeat(20) { i ->
            val game = SlidingPuzzleGame(size = 4, seed = i.toLong())
            assertFalse("seed=$i produced a solved board", game.isSolved)
        }
    }
}

class SlidingPuzzleRulesTest {

    private fun solved(size: Int) = SlidingPuzzleGame(size = size, seed = 1)

    @Test
    fun `taps are only legal next to the empty slot`() {
        val game = SlidingPuzzleGame(size = 3, seed = 42)
        val emptyIndex = game.board.indexOf(SlidingPuzzleGame.emptyValue(3))
        val er = emptyIndex / 3
        val ec = emptyIndex % 3
        // A cell two columns away in the same row is never adjacent.
        val farCol = if (ec <= 1) ec + 2 else ec - 2
        val nonAdjacent = er * 3 + farCol
        assertFalse("non-adjacent tap must be rejected", game.tap(nonAdjacent))
        assertEquals(emptyIndex, game.board.indexOf(SlidingPuzzleGame.emptyValue(3)))
    }

    @Test
    fun `restoring the solved board reports solved`() {
        val game = SlidingPuzzleGame(size = 3, seed = 5)
        val solved = IntArray(9) { it + 1 }.also { it[8] = 9 }
        game.restore(solved, 123)
        assertTrue(game.isSolved)
        assertEquals(123, game.moves)
    }

    @Test
    fun `solved board rejects taps`() {
        val game = solved(3)
        val solved = IntArray(9) { it + 1 }.also { it[8] = 9 }
        game.restore(solved, 0)
        assertFalse(game.tap(7))
    }

    @Test
    fun `a legal slide moves the tile into the empty slot and counts the move`() {
        val game = SlidingPuzzleGame(size = 3, seed = 11)
        val emptyIndex = game.board.indexOf(SlidingPuzzleGame.emptyValue(3))
        val before = game.board.copyOf()
        val movesBefore = game.moves
        val adjacent = listOf(
            emptyIndex - 3, emptyIndex + 3,
            if (emptyIndex % 3 > 0) emptyIndex - 1 else -1,
            if (emptyIndex % 3 < 2) emptyIndex + 1 else -1,
        ).first { it in game.board.indices }
        assertTrue(game.tap(adjacent))
        assertEquals(before[adjacent], game.board[emptyIndex])
        assertEquals(before[emptyIndex], game.board[adjacent])
        assertEquals(movesBefore + 1, game.moves)
    }
}
