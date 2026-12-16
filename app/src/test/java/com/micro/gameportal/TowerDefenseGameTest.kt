package com.micro.gameportal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TowerDefenseGameTest {

    private fun cell(col: Int, row: Int) = row * TowerDefenseGame.COLS + col

    /** A game restored with custom money, for deterministic economy assertions. */
    private fun gameWithMoney(money: Int): TowerDefenseGame =
        TowerDefenseGame().apply { restore("v1|$money|20|0|0|0|0|1|0|||") }

    @Test
    fun `path runs from entry to exit through adjacent unique cells`() {
        val path = TowerDefenseGame.PATH_CELLS
        assertEquals(29, path.size)
        assertEquals(0, path.first())
        assertEquals(cell(7, 9), path.last())
        assertEquals(path.size, path.toSet().size)
        path.zipWithNext().forEach { (a, b) ->
            val dCol = Math.abs(a % TowerDefenseGame.COLS - b % TowerDefenseGame.COLS)
            val dRow = Math.abs(a / TowerDefenseGame.COLS - b / TowerDefenseGame.COLS)
            assertEquals("cells $a and $b must be adjacent", 1, dCol + dRow)
        }
    }

    @Test
    fun `build rejects path cells duplicates bad types and broke players`() {
        val g = TowerDefenseGame()
        assertTrue(g.build(TowerDefenseGame.GUN, cell(1, 1)))
        assertFalse(g.build(TowerDefenseGame.GUN, cell(1, 1)))
        assertFalse(g.build(TowerDefenseGame.GUN, TowerDefenseGame.ENTRY_CELL))
        assertFalse(g.build(TowerDefenseGame.GUN, TowerDefenseGame.EXIT_CELL))
        assertFalse(g.build(99, cell(2, 1)))
        assertFalse(g.build(TowerDefenseGame.CANNON, cell(2, 1)))
        assertEquals(120 - 40, g.money)
    }

    @Test
    fun `sell refunds seventy percent`() {
        val g = gameWithMoney(300)
        assertTrue(g.build(TowerDefenseGame.GUN, cell(1, 1)))
        assertEquals(300 - 40, g.money)
        assertEquals(28, g.sell(cell(1, 1)))
        assertEquals(300 - 40 + 28, g.money)
        assertEquals(-1, g.sell(cell(1, 1)))
    }

    @Test
    fun `enemies walk the path and each escape costs a life`() {
        val g = TowerDefenseGame()
        assertTrue(g.startWave())
        assertEquals(7, TowerDefenseGame.waveKinds(1).size)
        repeat(64) { g.tick() } // all 7 wave-1 normals have spawned by tick 63
        assertEquals(7, g.enemies.size)
        repeat(500) { g.tick() }
        assertTrue(g.enemies.isEmpty())
        assertEquals(TowerDefenseGame.START_LIVES - 7, g.lives)
        // The 27-point wave-1 clear bonus still pays out when everything leaks.
        assertEquals(TowerDefenseGame.START_MONEY + 27, g.money)
        assertEquals(27, g.score)
        assertEquals(TowerDefenseGame.STATUS_PLAYING, g.status)
    }

    @Test
    fun `frost towers slow enemies inside range`() {
        val g = TowerDefenseGame()
        assertTrue(g.build(TowerDefenseGame.FROST, cell(1, 1)))
        assertTrue(g.startWave())
        repeat(12) { g.tick() } // spawn at tick 9, then frost fires by tick 12
        assertTrue(g.enemies.isNotEmpty())
        assertTrue(g.enemies.first().slowTicks > 0)
        // At 0.07 cells/tick slowed to 0.0315, a few walk ticks stay under 0.25.
        assertTrue(g.enemies.first().progress < 0.25f)
    }

    @Test
    fun `towers kill enemies pay bounties and the wave bonus clears`() {
        val g = gameWithMoney(1000)
        assertTrue(g.build(TowerDefenseGame.CANNON, cell(0, 1)))
        assertTrue(g.build(TowerDefenseGame.CANNON, cell(1, 1)))
        assertTrue(g.build(TowerDefenseGame.CANNON, cell(2, 1)))
        assertEquals(1000 - 270, g.money)
        assertTrue(g.startWave())
        repeat(5000) { if (g.waveInProgress) g.tick() }
        assertTrue(g.enemies.isEmpty())
        assertEquals(1, g.wave)
        assertEquals(TowerDefenseGame.START_LIVES, g.lives)
        // 7 normals at bounty 8 plus the 27-point wave clear bonus.
        assertEquals(1000 - 270 + 7 * 8 + 27, g.money)
        assertEquals(7 * 8 + 27, g.score)
        assertFalse(g.waveInProgress)
    }

    @Test
    fun `targeting picks the enemy furthest along the path`() {
        val g = TowerDefenseGame().apply {
            restore("v1|500|20|0|1|0|0|3|0||1,0,50,30,2000,70,0;2,0,50,30,4000,70,0|")
        }
        assertTrue(g.build(TowerDefenseGame.CANNON, cell(5, 1)))
        val before = g.enemies.map { it.hp }
        g.tick()
        val after = g.enemies.map { it.hp }
        // The leading enemy (progress 4.0) is in range, the laggard (2.0) is not.
        assertEquals(before[0], after[0])
        assertEquals(before[1] - 7, after[1])
    }

    @Test
    fun `losing every life ends the game and ticks no-op afterwards`() {
        val g = TowerDefenseGame()
        g.startWave()
        repeat(600) { g.tick() }
        assertEquals(TowerDefenseGame.START_LIVES - 7, g.lives)
        g.startWave()
        repeat(800) { if (g.waveInProgress) g.tick() }
        assertEquals(TowerDefenseGame.START_LIVES - 7 - 8, g.lives)
        g.startWave()
        repeat(2000) { if (g.waveInProgress) g.tick() }
        assertTrue(g.isOver)
        assertEquals(TowerDefenseGame.STATUS_LOST, g.status)
        assertEquals(0, g.lives)
        val snapshot = g.save()
        repeat(10) { g.tick() }
        assertEquals(snapshot, g.save())
    }

    @Test
    fun `clearing the final wave wins with a life bonus`() {
        val g = TowerDefenseGame().apply {
            restore("v1|500|20|0|20|0|20|1|0|||")
        }
        assertFalse(g.isOver)
        g.tick()
        assertTrue(g.isOver)
        assertEquals(TowerDefenseGame.STATUS_WON, g.status)
        assertEquals(20 * 50, g.score)
    }

    @Test
    fun `wave composition grows and includes fasts tanks and bosses`() {
        assertEquals(7, TowerDefenseGame.waveKinds(1).size)
        assertTrue(TowerDefenseGame.waveKinds(3).contains(TowerDefenseGame.ENEMY_FAST))
        assertTrue(TowerDefenseGame.waveKinds(5).contains(TowerDefenseGame.ENEMY_TANK))
        assertTrue(TowerDefenseGame.waveKinds(5).contains(TowerDefenseGame.ENEMY_BOSS))
        assertFalse(TowerDefenseGame.waveKinds(4).contains(TowerDefenseGame.ENEMY_BOSS))
        assertTrue(TowerDefenseGame.waveKinds(0).isEmpty())
        assertTrue(TowerDefenseGame.waveKinds(21).isEmpty())
        // hp scales with wave number.
        assertTrue(TowerDefenseGame.enemyHp(TowerDefenseGame.ENEMY_NORMAL, 5) >
            TowerDefenseGame.enemyHp(TowerDefenseGame.ENEMY_NORMAL, 1))
    }

    @Test
    fun `save and restore round-trip state exactly`() {
        val a = gameWithMoney(300)
        assertTrue(a.build(TowerDefenseGame.GUN, cell(1, 1)))
        assertTrue(a.build(TowerDefenseGame.FROST, cell(3, 1)))
        assertTrue(a.startWave())
        repeat(30) { a.tick() }
        val snapshot = a.save()
        val b = TowerDefenseGame()
        b.restore(snapshot)
        assertEquals(snapshot, b.save())
        assertEquals(a.money, b.money)
        assertEquals(a.lives, b.lives)
        assertEquals(a.wave, b.wave)
        assertEquals(a.enemies.size, b.enemies.size)
        assertEquals(a.towers.size, b.towers.size)
    }

    @Test
    fun `restore rejects malformed saves`() {
        val g = TowerDefenseGame()
        listOf(
            "garbage", "v9|1|20|0|0|0|0|1|0|||", "v1|-5|20|0|0|0|0|1|0|||",
            // Correct shape but a tower on an out-of-range cell, and a bad enemy kind.
            "v1|1|20|0|0|0|0|1|0|0,999,0||",
            "v1|1|20|0|0|0|0|1|0|||5,0,5,5,0,70,0|",
        )
            .forEach { bad ->
                try {
                    g.restore(bad)
                    throw AssertionError("expected IllegalArgumentException for '$bad'")
                } catch (_: IllegalArgumentException) {
                }
            }
    }
}