package com.micro.gameportal

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lights Out generation must only ever produce solvable boards. Verified by
 * solving the toggle system over GF(2): the board must be in the column space
 * of the "press cross" matrix, and pressing the computed solution must solve
 * the game.
 */
class LightsOutSolvabilityTest {

    /** Builds the press-cross matrix rows for an NxN board. */
    private fun pressMatrix(size: Int): MutableList<IntArray> {
        val cells = size * size
        val rows = MutableList(cells) { IntArray(cells) }
        for (i in 0 until cells) {
            val row = i / size
            val col = i % size
            rows[i][i] = 1
            if (row > 0) rows[i][i - size] = 1
            if (row < size - 1) rows[i][i + size] = 1
            if (col > 0) rows[i][i - 1] = 1
            if (col < size - 1) rows[i][i + 1] = 1
        }
        return rows
    }

    /** Gaussian elimination over GF(2): returns a press-set solving `board`, or null. */
    private fun solve(size: Int, board: BooleanArray): IntArray? {
        val matrix: MutableList<IntArray> = pressMatrix(size)
        val target = IntArray(board.size) { if (board[it]) 1 else 0 }
        val pivotOfCol = IntArray(size * size) { -1 }
        var rank = 0
        for (col in 0 until size * size) {
            val pivot = (rank until size * size).firstOrNull { matrix[it][col] == 1 } ?: continue
            matrix[rank] = matrix[pivot].also { matrix[pivot] = matrix[rank] }
            val t = target[rank]; target[rank] = target[pivot]; target[pivot] = t
            pivotOfCol[col] = rank
            for (r in 0 until size * size) {
                if (r != rank && matrix[r][col] == 1) {
                    for (c in 0 until size * size) matrix[r][c] = matrix[r][c] xor matrix[rank][c]
                    target[r] = target[r] xor target[rank]
                }
            }
            rank++
        }
        if (target.drop(rank).any { it == 1 }) return null
        val solution = IntArray(size * size)
        for (col in 0 until size * size) {
            val p = pivotOfCol[col]
            if (p >= 0) solution[col] = target[p]
        }
        return solution
    }

    @Test
    fun `every generated board is solvable across seeds and sizes`() {
        for (size in intArrayOf(3, 4, 5, 6)) {
            repeat(30) { i ->
                val seed = 500L * size + i
                val game = LightsOut(size = size, seed = seed)
                val solution = solve(size, game.lights)
                assertTrue("unsolvable: size=$size seed=$seed", solution != null)
            }
        }
    }

    @Test
    fun `pressing the computed solution actually solves the game`() {
        repeat(10) { i ->
            val game = LightsOut(size = 5, seed = 900L + i)
            val solution = solve(5, game.lights)!!
            val pressSet = solution.withIndex().filter { it.value == 1 }.map { it.index }
            pressSet.forEach { game.tap(it) }
            assertTrue(game.isSolved)
        }
    }

    @Test
    fun `generation never produces an already-solved board`() {
        repeat(30) { i ->
            val game = LightsOut(size = 5, seed = 3_000L + i)
            assertFalse("seed=${3_000L + i}", game.isSolved)
        }
    }
}

class LightsOutRulesTest {

    @Test
    fun `tapping is an involution on the cross pattern`() {
        val game = LightsOut(size = 5, seed = 1)
        val before = game.lights.copyOf()
        val index = 12
        assertTrue("first tap", game.tap(index))
        assertTrue("second tap", game.tap(index))
        val after = game.lights.copyOf()
        assertTrue("involution violated", before.contentEquals(after))
        assertEquals(2, game.moves)
    }

    @Test
    fun `a tap toggles exactly the cross`() {
        val game = LightsOut(size = 4, seed = 2)
        val before = game.lights.copyOf()
        val index = 5 // (row 1, col 1): centre, up, down, left, right
        game.tap(index)
        val expected = before.copyOf()
        listOf(index, index - 4, index + 4, index - 1, index + 1).forEach { expected[it] = !expected[it] }
        assertTrue(expected.contentEquals(game.lights))
    }

    @Test
    fun `restore reproduces a saved position`() {
        val game = LightsOut(size = 4, seed = 3)
        game.tap(0)
        game.tap(7)
        val restored = LightsOut(size = 4, seed = 4)
        restored.restore(game.lights, game.moves)
        assertTrue(restored.lights.contentEquals(game.lights))
        assertEquals(game.moves, restored.moves)
        assertEquals(game.isSolved, restored.isSolved)
    }

    @Test
    fun `out-of-range tap is rejected`() {
        val game = LightsOut(size = 3, seed = 5)
        assertFalse(game.tap(-1))
        assertFalse(game.tap(9))
        assertEquals(0, game.moves)
    }
}
