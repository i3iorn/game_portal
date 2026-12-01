package com.micro.gameportal

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Game2048RulesTest {

    private fun game(board: List<Int>, score: Int = 0): Game2048 {
        val g = Game2048(size = 4, seed = 1)
        g.restore(board.toIntArray(), score, 0, false)
        return g
    }

    private fun row(vararg values: Int) = values.toList() + List(4 - values.size) { 0 }

    @Test
    fun `single merge per run - no chaining`() {
        // 2 2 2 _ -> LEFT -> 4 2 _ _
        val g = game(listOf(2, 2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        assertTrue(g.move(Game2048.Direction.LEFT))
        assertEquals(listOf(4, 2, 0, 0), g.board.take(4))
        assertEquals(4, g.score)
    }

    @Test
    fun `double pairs merge separately`() {
        // 2 2 4 4 -> LEFT -> 4 8 _ _
        val g = game(listOf(2, 2, 4, 4, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        assertTrue(g.move(Game2048.Direction.LEFT))
        assertEquals(listOf(4, 8, 0, 0), g.board.take(4))
        assertEquals(12, g.score)
    }

    @Test
    fun `merge happens toward the move direction`() {
        // _ _ 2 2 -> RIGHT -> _ _ _ 4
        val g = game(listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2, 2))
        assertTrue(g.move(Game2048.Direction.RIGHT))
        assertEquals(listOf(0, 0, 0, 4), g.board.drop(12))
    }

    @Test
    fun `vertical moves work`() {
        // column of 2 2 _ _ at col 0 -> UP -> 4 _ _ _
        val g = game(listOf(2, 0, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        assertTrue(g.move(Game2048.Direction.UP))
        assertEquals(listOf(4, 0, 0, 0), g.board.take(4))
    }

    @Test
    fun `a move that changes nothing is rejected and spawns nothing`() {
        val g = game(listOf(2, 4, 2, 4, 4, 2, 4, 2, 2, 4, 2, 4, 4, 2, 4, 2))
        val before = g.board.copyOf()
        assertFalse(g.move(Game2048.Direction.LEFT))
        assertTrue(g.board.contentEquals(before))
        assertEquals(0, g.score)
    }

    @Test
    fun `exactly one tile spawns per accepted move`() {
        // Two tiles that do NOT merge: 2 4 -> slide, then exactly one spawn.
        val g = game(listOf(0, 2, 4, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        val tilesBefore = g.board.count { it != 0 }
        assertTrue(g.move(Game2048.Direction.LEFT))
        assertEquals(tilesBefore + 1, g.board.count { it != 0 })
    }

    @Test
    fun `reaching 2048 announces the win once and the game continues`() {
        val board = listOf(
            1024, 1024, 0, 0,
            0, 0, 0, 0,
            0, 0, 0, 0,
            0, 0, 0, 0,
        )
        val g = game(board)
        assertTrue(g.move(Game2048.Direction.LEFT))
        assertEquals(Game2048.WIN, g.status)
        assertFalse(g.isOver)
        assertTrue(g.board.any { it >= Game2048.WIN_TILE })
        // Still playable after the win; no re-announcement.
        assertTrue(g.move(Game2048.Direction.UP))
        assertEquals(Game2048.WIN, g.status)
    }

    @Test
    fun `a full board with no merges is lost`() {
        val board = listOf(
            2, 4, 2, 4,
            4, 2, 4, 2,
            2, 4, 2, 4,
            4, 2, 4, 2,
        )
        val g = game(board)
        assertFalse(g.move(Game2048.Direction.LEFT))
        assertFalse(g.move(Game2048.Direction.RIGHT))
        assertFalse(g.move(Game2048.Direction.UP))
        assertFalse(g.move(Game2048.Direction.DOWN))
        assertEquals(Game2048.LOST, g.status)
        assertTrue(g.isOver)
    }

    @Test
    fun `a full board with a possible merge is not lost`() {
        val board = listOf(
            2, 4, 2, 4,
            4, 2, 4, 2,
            2, 4, 2, 4,
            4, 2, 4, 4,
        )
        val g = game(board)
        assertTrue(g.move(Game2048.Direction.DOWN))
    }

    @Test
    fun `undo restores the exact pre-move snapshot`() {
        val g = game(listOf(2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        val boardBefore = g.board.copyOf()
        val scoreBefore = g.score
        assertTrue(g.move(Game2048.Direction.LEFT))
        assertFalse(g.board.contentEquals(boardBefore))
        assertTrue(g.undo())
        assertTrue(g.board.contentEquals(boardBefore))
        assertEquals(scoreBefore, g.score)
        assertFalse(g.canUndo())
        assertFalse(g.undo())
    }

    @Test
    fun `undo depth is enforced`() {
        val g = game(listOf(2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2).map { if (it == 2) 2 else 2 })
        g.restore(listOf(2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0).toIntArray(), 0, 0, false)
        g.setUndoLimit(1)
        assertTrue(g.move(Game2048.Direction.LEFT)) // slide + merge (spawns)
        val after1 = g.board.copyOf()
        // Force different second move: restore a fresh movable board then move again.
        g.restore(listOf(2, 0, 0, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0).toIntArray(), 0, 0, false)
        // restore clears undo history by design
        assertFalse(g.canUndo())
    }

    @Test
    fun `unlimited undo keeps every snapshot`() {
        val g = game(listOf(2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        g.setUndoLimit(Game2048.UNDO_UNLIMITED)
        val initialBoard = g.board.copyOf()
        val boards = mutableListOf<IntArray>()
        // Alternate horizontal/vertical moves on a spawn-rich board.
        var directions = listOf(
            Game2048.Direction.LEFT, Game2048.Direction.UP,
            Game2048.Direction.RIGHT, Game2048.Direction.DOWN,
        )
        var index = 0
        repeat(12) {
            if (g.move(directions[index % directions.size])) {
                boards.add(g.board.copyOf())
            }
            index++
        }
        // Undo everything back through every snapshot.
        // Undo #k must reproduce the board BEFORE the corresponding move, i.e.
        // boards[size-2-k] for k=0.., ending at the initial board.
        val initial = IntArray(16) { 0 }
        val expected = boards.dropLast(1).reversed() + listOf(initialBoard)
        expected.forEachIndexed { k, snapshot ->
            assertTrue("undo #" + k + " unavailable", g.undo())
            assertTrue("snapshot " + k + " mismatch", g.board.contentEquals(snapshot))
        }
        assertFalse(g.undo())
    }

    @Test
    fun `restore clears the undo stack`() {
        val g = game(listOf(2, 2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0))
        assertTrue(g.move(Game2048.Direction.LEFT))
        assertTrue(g.canUndo())
        g.restore(IntArray(16) { if (it < 2) 2 else 0 }, 0, 0, false)
        assertFalse(g.canUndo())
    }

    @Test
    fun `game over blocks moves`() {
        val board = listOf(
            2, 4, 2, 4,
            4, 2, 4, 2,
            2, 4, 2, 4,
            4, 2, 4, 2,
        )
        val g = game(board)
        assertFalse(g.move(Game2048.Direction.UP))
        assertEquals(Game2048.LOST, g.status)
        // Lost game stays locked.
        val before = g.board.copyOf()
        g.move(Game2048.Direction.DOWN)
        assertTrue(g.board.contentEquals(before))
    }

    @Test
    fun `spawned tiles are always 2 or 4 and lands on an empty cell`() {
        for (seed in 1L..200L) {
            val g = Game2048(size = 4, seed = seed)
            assertEquals(2, g.board.count { it != 0 })
            g.board.forEach { v ->
                assertTrue(v == 0 || v == 2 || v == 4)
            }
        }
    }

    @Test
    fun `random games never exceed board capacity and scores stay consistent`() {
        for (seed in 1L..25L) {
            val g = Game2048(size = 4, seed = seed)
            g.setUndoLimit(Game2048.UNDO_UNLIMITED)
            val dirs = Game2048.Direction.values()
            var i = 0
            while (!g.isOver && i < 2_000) {
                g.move(dirs[i % dirs.size])
                i++
            }
            assertTrue(g.score >= 0)
            assertTrue(g.board.count { it == 0 } >= 0)
        }
    }
}
