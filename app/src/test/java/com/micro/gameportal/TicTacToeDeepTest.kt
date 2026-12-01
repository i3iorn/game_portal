package com.micro.gameportal

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TicTacToeAiStrengthTest {

    private fun ai(game: TicTacToeGame, difficulty: TicTacToeAi.Difficulty) =
        TicTacToeAi(game, difficulty)

    private val lines = listOf(
        intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
        intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
        intArrayOf(0, 4, 8), intArrayOf(2, 4, 6),
    )

    @Test
    fun `AI takes an immediate winning move on every line`() {
        lines.forEach { line ->
            val game = TicTacToeGame()
            val others = (0..8).filter { it !in line.toList() }.take(2)
            game.forcePlay(line[0], TicTacToeGame.O)
            game.forcePlay(line[1], TicTacToeGame.O)
            others.forEach { game.forcePlay(it, TicTacToeGame.X) }
            game.restore(game.cells, TicTacToeGame.O)
            val move = ai(game, TicTacToeAi.Difficulty.HARD).bestMove()
            assertTrue(game.play(move))
            assertEquals("line " + line.toList(), TicTacToeGame.O, game.winner)
        }
    }

    @Test
    fun `AI never leaves an opponent winning move open - blocks every threat`() {
        lines.forEach { line ->
            val game = TicTacToeGame()
            val others = (0..8).filter { it !in line.toList() }
            game.forcePlay(line[0], TicTacToeGame.X)
            game.forcePlay(line[1], TicTacToeGame.X)
            others.take(2).forEach { game.forcePlay(it, TicTacToeGame.O) }
            game.restore(game.cells, TicTacToeGame.O)
            val move = ai(game, TicTacToeAi.Difficulty.HARD).bestMove()
            assertTrue(game.play(move))
            if (game.winner == TicTacToeGame.EMPTY) {
                val xWin = game.cells.withIndex().any { (i, v) ->
                    v == TicTacToeGame.EMPTY &&
                        TicTacToeGame(game.cells, TicTacToeGame.X)
                            .also { it.forcePlay(i, TicTacToeGame.X) }.winner == TicTacToeGame.X
                }
                assertFalse("line " + line.toList() + " left X's win open", xWin)
            }
        }
    }

    @Test
    fun `AI answers a centre opening with a corner`() {
        val game = TicTacToeGame()
        assertTrue(game.play(4))
        val move = ai(game, TicTacToeAi.Difficulty.HARD).bestMove()
        assertTrue(listOf(0, 2, 6, 8).contains(move))
    }

    @Test
    fun `HARD AI never loses against random play over many games`() {
        val rng = Random(42)
        repeat(150) { trial ->
            val game = TicTacToeGame()
            var turn = TicTacToeGame.X
            while (game.winner == TicTacToeGame.EMPTY && !game.isFull) {
                if (turn == TicTacToeGame.X) {
                    val open = game.cells.withIndex().filter { it.value == TicTacToeGame.EMPTY }.map { it.index }
                    if (!game.play(open.random(rng))) continue
                } else {
                    if (!game.play(ai(game, TicTacToeAi.Difficulty.HARD).bestMove())) continue
                }
                turn = if (turn == TicTacToeGame.X) TicTacToeGame.O else TicTacToeGame.X
            }
            assertFalse("trial=$trial AI lost", game.winner == TicTacToeGame.X)
        }
    }

    @Test
    fun `MEDIUM AI always wins or blocks when one move decides the game`() {
        lines.forEach { line ->
            val game = TicTacToeGame()
            val others = (0..8).filter { it !in line.toList() }
            game.forcePlay(line[0], TicTacToeGame.O)
            game.forcePlay(line[1], TicTacToeGame.O)
            others.take(2).forEach { game.forcePlay(it, TicTacToeGame.X) }
            game.restore(game.cells, TicTacToeGame.O)
            val move = ai(game, TicTacToeAi.Difficulty.MEDIUM).bestMove()
            assertTrue(game.play(move))
            assertEquals("line " + line.toList(), TicTacToeGame.O, game.winner)
        }
    }

    @Test
    fun `EASY AI still plays only legal moves`() {
        repeat(50) { trial ->
            val game = TicTacToeGame()
            val rng = Random(trial.toLong())
            var turn = TicTacToeGame.X
            while (game.winner == TicTacToeGame.EMPTY && !game.isFull) {
                val move = if (turn == TicTacToeGame.X) {
                    game.cells.withIndex().filter { it.value == TicTacToeGame.EMPTY }.map { it.index }.random(rng)
                } else {
                    ai(game, TicTacToeAi.Difficulty.EASY).bestMove()
                }
                assertTrue("illegal move " + move, game.play(move))
                turn = if (turn == TicTacToeGame.X) TicTacToeGame.O else TicTacToeGame.X
            }
        }
    }
}

class TicTacToeRulesExtraTest {

    private val lines = listOf(
        intArrayOf(0, 1, 2), intArrayOf(3, 4, 5), intArrayOf(6, 7, 8),
        intArrayOf(0, 3, 6), intArrayOf(1, 4, 7), intArrayOf(2, 5, 8),
        intArrayOf(0, 4, 8), intArrayOf(2, 4, 6),
    )

    @Test
    fun `all eight three-in-a-row directions are detected for both players`() {
        listOf(TicTacToeGame.X, TicTacToeGame.O).forEach { player ->
            lines.forEach { line ->
                val g = TicTacToeGame()
                line.forEach { g.forcePlay(it, player) }
                assertEquals(line.toList().toString(), player, g.winner)
                assertTrue(g.winningLine()?.contentEquals(line) == true)
            }
        }
    }

    @Test
    fun `full board without a line is a draw`() {
        val g = TicTacToeGame()
        val layout = listOf("X", "O", "X", "X", "O", "O", "O", "X", "X")
        layout.forEachIndexed { i, cell ->
            g.forcePlay(i, if (cell == "X") TicTacToeGame.X else TicTacToeGame.O)
        }
        assertTrue(g.isFull)
        assertEquals(TicTacToeGame.EMPTY, g.winner)
        assertNull(g.winningLine())
    }

    @Test
    fun `restore reproduces a position with the right player to move`() {
        val g = TicTacToeGame()
        assertTrue(g.play(0))
        assertTrue(g.play(4))
        val r = TicTacToeGame(g.cells, g.current)
        assertTrue(r.cells.contentEquals(g.cells))
        assertEquals(g.current, r.current)
        assertTrue(r.play(1))
    }

    @Test
    fun `illegal plays are rejected without changing state`() {
        val g = TicTacToeGame()
        assertTrue(g.play(0))
        assertFalse(g.play(0))
        assertFalse(g.play(-1))
        assertFalse(g.play(9))
        assertEquals(listOf(TicTacToeGame.X, 0, 0, 0, 0, 0, 0, 0, 0), g.cells.toList())
        assertEquals(TicTacToeGame.O, g.current)
    }
}
