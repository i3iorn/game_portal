package com.micro.gameportal

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryGameFlowTest {

    private fun pairIndexOf(game: MemoryGame, face: String): List<Int> =
        game.faces.withIndex().filter { it.value == face }.map { it.index }

    @Test
    fun `deck holds exactly two of each face`() {
        repeat(20) { i ->
            val game = MemoryGame(seed = i.toLong())
            MemoryGame.DEFAULT_FACES.forEach { face ->
                assertEquals(2, game.faces.count { it == face })
            }
        }
    }

    @Test
    fun `matching a pair keeps both cards open and counts the pair`() {
        val game = MemoryGame(seed = 1)
        val (a, b) = pairIndexOf(game, "🍀")
        assertTrue(game.flip(a) is MemoryGame.FlipResult.First)
        val result = game.flip(b)
        assertTrue(result is MemoryGame.FlipResult.Matched)
        assertEquals(MemoryGame.CardState.MATCHED, game.states[a])
        assertEquals(MemoryGame.CardState.MATCHED, game.states[b])
        assertEquals(1, game.matchedPairs)
    }

    @Test
    fun `mismatch locks the board until hideMismatch`() {
        val game = MemoryGame(seed = 2)
        val (a, b) = pairIndexOf(game, "🍀")
        val (c, _) = pairIndexOf(game, "🚀")
        game.flip(a)
        val result = game.flip(c)
        assertTrue(result is MemoryGame.FlipResult.Mismatched)
        // Locked: further flips ignored.
        assertTrue(game.flip(b) is MemoryGame.FlipResult.Ignored)
        assertTrue(game.flip(c) is MemoryGame.FlipResult.Ignored)
        game.hideMismatch(a, c)
        assertTrue(game.flip(b) is MemoryGame.FlipResult.First)
    }

    @Test
    fun `mismatched cards flip back to hidden`() {
        val game = MemoryGame(seed = 3)
        val (a, b) = pairIndexOf(game, "🍀")
        val (c, _) = pairIndexOf(game, "🚀")
        game.flip(a)
        game.flip(c)
        game.hideMismatch(a, c)
        assertEquals(MemoryGame.CardState.HIDDEN, game.states[a])
        assertEquals(MemoryGame.CardState.HIDDEN, game.states[c])
    }

    @Test
    fun `flipping the same card twice is ignored`() {
        val game = MemoryGame(seed = 4)
        val a = pairIndexOf(game, "🍀")[0]
        assertTrue(game.flip(a) is MemoryGame.FlipResult.First)
        assertTrue(game.flip(a) is MemoryGame.FlipResult.Ignored)
    }

    @Test
    fun `matched cards cannot be flipped again`() {
        val game = MemoryGame(seed = 5)
        val (a, b) = pairIndexOf(game, "🍀")
        game.flip(a)
        game.flip(b)
        assertTrue(game.flip(a) is MemoryGame.FlipResult.Ignored)
        assertTrue(game.flip(b) is MemoryGame.FlipResult.Ignored)
    }

    @Test
    fun `clearing all pairs completes the game`() {
        val game = MemoryGame(seed = 6)
        MemoryGame.DEFAULT_FACES.forEach { face ->
            val (a, b) = pairIndexOf(game, face)
            game.flip(a)
            game.flip(b)
        }
        assertTrue(game.isCleared)
        assertEquals(8, game.matchedPairs)
        // Nothing more to flip.
        game.faces.indices.forEach { assertTrue(game.flip(it) is MemoryGame.FlipResult.Ignored) }
    }

    @Test
    fun `matched mask round-trips through restore`() {
        val game = MemoryGame(seed = 7)
        val (a, b) = pairIndexOf(game, "🍀")
        val (c, d) = pairIndexOf(game, "🚀")
        game.flip(a); game.flip(b)   // match
        game.flip(c); game.flip(d)   // match
        val restored = MemoryGame(seed = 8)
        restored.restoreDeck(game.faces, game.matchedMask())
        assertTrue(restored.faces == game.faces)
        assertEquals(2, restored.matchedPairs)
        assertTrue(restored.isCleared.not())
        // The matched pair stays matched; the other cards are playable.
        assertTrue(restored.flip(a) is MemoryGame.FlipResult.Ignored)
        val e = restored.faces.indices.first { restored.states[it] == MemoryGame.CardState.HIDDEN }
        assertTrue(restored.flip(e) is MemoryGame.FlipResult.First)
    }

    @Test
    fun `mid-flip state with one card open does not survive restore as locked`() {
        val game = MemoryGame(seed = 9)
        val a = pairIndexOf(game, "🍀")[0]
        game.flip(a)
        val restored = MemoryGame(seed = 10)
        restored.restoreDeck(game.faces, game.matchedMask())
        // firstOpen is reset; all cards playable again.
        assertTrue(restored.flip(a) is MemoryGame.FlipResult.First)
    }

    @Test
    fun `random play with optimal memory never deadlocks`() {
        for (seed in 1L..30L) {
            val game = MemoryGame(seed = seed)
            val known = mutableMapOf<String, Int>()
            var flips = 0
            while (!game.isCleared && flips < 500) {
                // Pick a card whose partner we know is still hidden, else a hidden card.
                val knownPair = known.entries.firstOrNull { (face, idx) ->
                    val partner = game.faces.withIndex().firstOrNull {
                        it.value == face && it.index != idx && game.states[it.index] == MemoryGame.CardState.HIDDEN
                    }
                    partner != null && game.states[idx] == MemoryGame.CardState.HIDDEN
                }
                val first = knownPair?.value
                    ?: game.states.withIndex().first { it.value == MemoryGame.CardState.HIDDEN }.index
                val r1 = game.flip(first)
                assertTrue(r1 !is MemoryGame.FlipResult.Ignored)
                val second = game.faces.withIndex().first {
                    it.value == game.faces[first] && it.index != first && game.states[it.index] == MemoryGame.CardState.HIDDEN
                }.index
                val r2 = game.flip(second)
                flips += 2
                when (r2) {
                    is MemoryGame.FlipResult.Matched -> { known.remove(game.faces[first]) }
                    is MemoryGame.FlipResult.Mismatched -> {
                        game.hideMismatch(r2.first, r2.second)
                        known[game.faces[r2.first]] = r2.first
                    }
                    else -> {}
                }
            }
            assertTrue("seed=$seed deadlocked", game.isCleared)
        }
    }
}
