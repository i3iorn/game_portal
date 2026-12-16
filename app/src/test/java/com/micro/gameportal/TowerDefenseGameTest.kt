package com.micro.gameportal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TowerDefenseGameTest {

    /** Fine-grid index of a 2x2 tower anchor. */
    private fun cell(col: Int, row: Int) = row * TowerDefenseGame.COLS + col

    /** A game restored with custom money, for deterministic economy assertions. */
    private fun gameWithMoney(money: Int): TowerDefenseGame =
        TowerDefenseGame().apply { restore("v1|$money|20|0|0|0|0|1|0|||") }

    @Test
    fun `corridor runs from entry to exit through adjacent blocks`() {
        val path = TowerDefenseGame.PATH
        assertEquals(29, path.size)
        assertEquals(0.5f, path.first().x, 1e-5f)
        assertEquals(0.5f, path.first().y, 1e-5f)
        assertEquals(14.5f, path.last().x, 1e-5f)
        assertEquals(18.5f, path.last().y, 1e-5f)
        // Consecutive spine points are exactly one beta cell (2 fine cells).
        path.zipWithNext().forEach { (a, b) ->
            val d = kotlin.math.sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y))
            assertEquals("points $a and $b must be one beta cell apart", 2f, d, 1e-4f)
        }
        // The 2-wide corridor covers exactly 4 fine cells per spine point.
        assertEquals(29 * 4, TowerDefenseGame.ROAD_CELLS.size)
        TowerDefenseGame.PATH.forEach { p ->
            val col = p.x.toInt()
            val row = p.y.toInt()
            listOf(
                row * TowerDefenseGame.COLS + col,
                row * TowerDefenseGame.COLS + col + 1,
                (row + 1) * TowerDefenseGame.COLS + col,
                (row + 1) * TowerDefenseGame.COLS + col + 1,
            ).forEach { c -> assertTrue("cell $c must be road", TowerDefenseGame.isPath(c)) }
        }
    }

    @Test
    fun `build rejects road overlaps duplicates bad types and broke players`() {
        val g = TowerDefenseGame()
        assertTrue(g.build(TowerDefenseGame.GUN, cell(1, 2)))
        // Same anchor, or any overlapping footprint, is rejected.
        assertFalse(g.build(TowerDefenseGame.GUN, cell(1, 2)))
        assertFalse(g.build(TowerDefenseGame.GUN, cell(2, 2)))
        assertFalse(g.build(TowerDefenseGame.GUN, cell(1, 3)))
        // A disjoint anchor next to it is fine — more configurations than before.
        assertTrue(g.build(TowerDefenseGame.GUN, cell(4, 2)))
        // Footprints may not touch the road corridor or leave the board.
        assertFalse(g.build(TowerDefenseGame.GUN, cell(0, 0)))
        assertFalse(g.build(TowerDefenseGame.GUN, cell(15, 5)))
        assertFalse(g.build(TowerDefenseGame.GUN, cell(5, 19)))
        assertFalse(g.build(99, cell(6, 2)))
        assertFalse(g.build(TowerDefenseGame.CANNON, cell(6, 2)))
        assertEquals(120 - 80, g.money)
    }

    @Test
    fun `sell refunds seventy percent`() {
        val g = gameWithMoney(300)
        assertTrue(g.build(TowerDefenseGame.GUN, cell(1, 2)))
        assertEquals(300 - 40, g.money)
        assertEquals(28, g.sell(cell(1, 2)))
        assertEquals(300 - 40 + 28, g.money)
        assertEquals(-1, g.sell(cell(1, 2)))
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
        // The 33-point wave-1 clear bonus still pays out when everything leaks.
        assertEquals(TowerDefenseGame.START_MONEY + 33, g.money)
        assertEquals(33, g.score)
        assertEquals(TowerDefenseGame.STATUS_PLAYING, g.status)
    }

    @Test
    fun `frost towers slow enemies inside range`() {
        val g = TowerDefenseGame()
        assertTrue(g.build(TowerDefenseGame.FROST, cell(2, 2)))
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
        assertTrue(g.build(TowerDefenseGame.CANNON, cell(0, 2)))
        assertTrue(g.build(TowerDefenseGame.CANNON, cell(2, 2)))
        assertTrue(g.build(TowerDefenseGame.CANNON, cell(4, 2)))
        assertEquals(1000 - 270, g.money)
        assertTrue(g.startWave())
        repeat(5000) { if (g.waveInProgress) g.tick() }
        assertTrue(g.enemies.isEmpty())
        assertEquals(1, g.wave)
        assertEquals(TowerDefenseGame.START_LIVES, g.lives)
        // 7 normals at bounty 9 plus the 33-point wave clear bonus.
        assertEquals(1000 - 270 + 7 * 9 + 33, g.money)
        assertEquals(7 * 9 + 33, g.score)
        assertFalse(g.waveInProgress)
    }

    @Test
    fun `targeting picks the enemy furthest along the path`() {
        val g = TowerDefenseGame().apply {
            restore("v1|500|20|0|1|0|0|3|0||1,0,50,30,2000,70,0;2,0,50,30,4000,70,0|")
        }
        assertTrue(g.build(TowerDefenseGame.CANNON, cell(10, 2)))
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
    fun `wave composition grows and includes every special kind`() {
        assertEquals(7, TowerDefenseGame.waveKinds(1).size)
        assertTrue(TowerDefenseGame.waveKinds(3).contains(TowerDefenseGame.ENEMY_FAST))
        assertTrue(TowerDefenseGame.waveKinds(5).contains(TowerDefenseGame.ENEMY_TANK))
        assertTrue(TowerDefenseGame.waveKinds(5).contains(TowerDefenseGame.ENEMY_BOSS))
        assertFalse(TowerDefenseGame.waveKinds(4).contains(TowerDefenseGame.ENEMY_BOSS))
        assertTrue(TowerDefenseGame.waveKinds(7).contains(TowerDefenseGame.ENEMY_HEALER))
        assertFalse(TowerDefenseGame.waveKinds(6).contains(TowerDefenseGame.ENEMY_HEALER))
        assertTrue(TowerDefenseGame.waveKinds(9).contains(TowerDefenseGame.ENEMY_SHIELDER))
        assertFalse(TowerDefenseGame.waveKinds(8).contains(TowerDefenseGame.ENEMY_SHIELDER))
        assertTrue(TowerDefenseGame.waveKinds(0).isEmpty())
        assertTrue(TowerDefenseGame.waveKinds(21).isEmpty())
        // hp scales with wave number.
        assertTrue(TowerDefenseGame.enemyHp(TowerDefenseGame.ENEMY_NORMAL, 5) >
            TowerDefenseGame.enemyHp(TowerDefenseGame.ENEMY_NORMAL, 1))
    }

    @Test
    fun `save and restore round-trip state exactly`() {
        val a = gameWithMoney(300)
        assertTrue(a.build(TowerDefenseGame.GUN, cell(1, 2)))
        assertTrue(a.build(TowerDefenseGame.FROST, cell(4, 2)))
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
    fun `tesla arcs chain to up to three enemies in range`() {
        // Five enemies march in range of a Tesla anchored at (6,2); the arc
        // hits only the leading three. Enemy save format: id,kind,maxHp,hp,
        // progress*1000,speed*1000,slowTicks.
        val g = TowerDefenseGame().apply {
            restore(
                "v1|1000|20|0|0|0|0|1|0||" +
                    "1,0,50,50,7000,70,0;2,0,50,50,6000,70,0;3,0,50,50,5000,70,0;" +
                    "4,0,50,50,4000,70,0;5,0,50,50,3000,70,0|",
            )
        }
        assertTrue(g.build(TowerDefenseGame.TESLA, cell(6, 2)))
        g.tick()
        assertEquals(3, g.shots.size)
        val damaged = g.enemies.count { it.hp == 47 }
        val untouched = g.enemies.count { it.hp == 50 }
        assertEquals(3, damaged)
        assertEquals(2, untouched)
    }

    @Test
    fun `upgrade raises stats costs money and stops at max level`() {
        val g = gameWithMoney(1000)
        assertTrue(g.build(TowerDefenseGame.GUN, cell(1, 2)))
        assertEquals(1000 - 40, g.money)
        // L2 costs 40*1/2 = 20; damage 2→3, range 3.4→3.9 fine cells.
        assertTrue(g.upgrade(cell(1, 2)))
        assertEquals(1000 - 40 - 20, g.money)
        assertEquals(3, TowerDefenseGame.damageOf(TowerDefenseGame.GUN, 2))
        assertEquals(3.9f, TowerDefenseGame.rangeOf(TowerDefenseGame.GUN, 2), 1e-5f)
        assertEquals(2, g.towers.first().level)
        // L3 costs 40*2/2 = 40; damage 2→4.
        assertTrue(g.upgrade(cell(1, 2)))
        assertEquals(1000 - 40 - 20 - 40, g.money)
        assertEquals(4, TowerDefenseGame.damageOf(TowerDefenseGame.GUN, 3))
        assertEquals(3, g.towers.first().level)
        // L4 costs 40*3/2 = 60; damage 2→6.
        assertTrue(g.upgrade(cell(1, 2)))
        assertEquals(1000 - 160, g.money)
        assertEquals(6, TowerDefenseGame.damageOf(TowerDefenseGame.GUN, 4))
        assertEquals(4, g.towers.first().level)
        // Maxed out: further upgrades change nothing.
        assertFalse(g.upgrade(cell(1, 2)))
        assertEquals(1000 - 160, g.money)
        // Broke players cannot upgrade: 55 buys the tower but not the upgrade.
        val broke = gameWithMoney(55)
        assertTrue(broke.build(TowerDefenseGame.GUN, cell(1, 2)))
        assertFalse(broke.upgrade(cell(1, 2)))
        assertEquals(55 - 40, broke.money)
        // No tower under the cell: no-op.
        assertFalse(broke.upgrade(cell(6, 2)))
    }

    @Test
    fun `sell refund reflects upgrade investment`() {
        val g = gameWithMoney(300)
        assertTrue(g.build(TowerDefenseGame.GUN, cell(1, 2)))
        assertTrue(g.upgrade(cell(1, 2))) // +20
        assertTrue(g.upgrade(cell(1, 2))) // +40
        // Invested 40+20+40 = 100 → 70% refund.
        assertEquals(70, g.sell(cell(1, 2)))
        assertEquals(300 - 100 + 70, g.money)
    }

    @Test
    fun `v3 saves keep towers and beta saves migrate their cells`() {
        val a = gameWithMoney(1000)
        assertTrue(a.build(TowerDefenseGame.GUN, cell(1, 2)))
        repeat(3) { assertTrue(a.upgrade(cell(1, 2))) }
        val b = TowerDefenseGame().apply { restore(a.save()) }
        assertEquals(4, b.towers.first().level)
        assertEquals(a.save(), b.save())
        // Beta-era v1 autosaves: coarse cell 9 = (1,1) migrates to anchor (2,2).
        val c = TowerDefenseGame().apply { restore("v1|100|20|0|0|0|0|1|0|0,9,5||") }
        assertEquals(1, c.towers.first().level)
        assertEquals(cell(2, 2), c.towers.first().cell)
        // v2 saves migrate too and keep their level.
        val d = TowerDefenseGame().apply { restore("v2|100|20|0|0|0|0|1|0|0,9,5,2||") }
        assertEquals(2, d.towers.first().level)
        assertEquals(cell(2, 2), d.towers.first().cell)
    }

    @Test
    fun `render interpolation sits between the last two ticks`() {
        val g = TowerDefenseGame()
        assertTrue(g.startWave())
        repeat(12) { g.tick() } // spawn at tick 9, three walk ticks since
        val e = g.enemies.first()
        // Each tick advances exactly one speed step; prev trails by one step.
        assertEquals(0.07f, e.progress - e.prevProgress, 1e-4f)
        val prev = g.enemyRenderPosition(e, 0f).first
        val mid = g.enemyRenderPosition(e, 0.5f).first
        val now = g.enemyRenderPosition(e, 1f).first
        assertTrue(prev < mid && mid < now)
        assertEquals(g.enemyPosition(e).first, now, 1e-5f)
        // Fine-grid positions are 2x the beta progress plus the corridor offset.
        assertEquals(prev + 0.07f, mid, 1e-4f)
        assertEquals(prev + 0.14f, now, 1e-4f)
    }

    @Test
    fun `restore rejects malformed saves`() {
        val g = TowerDefenseGame()
        listOf(
            "garbage", "v9|1|20|0|0|0|0|1|0|||", "v1|-5|20|0|0|0|0|1|0|||",
            // Correct shape but a tower on an out-of-range cell, and a bad enemy kind.
            "v1|1|20|0|0|0|0|1|0|0,999,0||",
            "v1|1|20|0|0|0|0|1|0|||99,0,5,5,0,70,0|",
            // v3 anchors may not sit on the road or hang off the board.
            "v3|1|20|0|0|0|0|1|0|0,0,0,1,0,0||",
            "v3|1|20|0|0|0|0|1|0|0,319,0,1,0,0||",
            // Targeting mode and kill counters are validated too.
            "v3|1|20|0|0|0|0|1|0|0,34,0,1,7,0||",
            "v3|1|20|0|0|0|0|1|0|0,34,0,1,0,-2||",
            // Enemy shields may not be negative.
            "v3|1|20|0|0|0|0|1|0|||1,0,5,5,0,70,0,-3|",
        )
            .forEach { bad ->
                try {
                    g.restore(bad)
                    throw AssertionError("expected IllegalArgumentException for '$bad'")
                } catch (_: IllegalArgumentException) {
                }
            }
    }

    @Test
    fun `targeting modes pick first strongest and last in range`() {
        // Three stationary enemies at progress 4 (hp 50), 5 (hp 60) and
        // 6 (hp 30), all within the cannon's 4.8 range from anchor (10,2).
        val g = TowerDefenseGame().apply {
            restore(
                "v1|1000|20|0|0|0|0|1|0||" +
                    "1,0,50,50,4000,0,0;2,0,60,60,5000,0,0;3,0,30,30,6000,0,0|",
            )
        }
        assertTrue(g.build(TowerDefenseGame.CANNON, cell(10, 2)))

        // Default FIRST: the leading enemy (progress 6) is hit.
        g.tick()
        assertEquals(23, g.enemies.first { it.id == 3 }.hp)

        // Cycle to STRONG; the cannon re-fires 23 ticks after its last shot.
        assertEquals(TowerDefenseGame.TARGET_STRONG, g.cycleTargeting(cell(10, 2)))
        repeat(23) { g.tick() }
        assertEquals(53, g.enemies.first { it.id == 2 }.hp)

        // Cycle to LAST: the rearmost in-range enemy (progress 4) is hit.
        assertEquals(TowerDefenseGame.TARGET_LAST, g.cycleTargeting(cell(10, 2)))
        repeat(23) { g.tick() }
        assertEquals(43, g.enemies.first { it.id == 1 }.hp)

        // Cycle back to FIRST.
        assertEquals(TowerDefenseGame.TARGET_FIRST, g.cycleTargeting(cell(10, 2)))
    }

    @Test
    fun `healers mend their most damaged neighbour in range`() {
        // Restored at tick 9 so the first tick is the pulse tick (10).
        val g = TowerDefenseGame().apply {
            restore(
                "v1|1000|20|0|5|0|5|1|9||" +
                    // healer at (3,0); patient at (4,0) in range; far one at (1,3).
                    "1,4,50,50,3000,0,0;2,0,50,20,4000,0,0;3,0,50,10,10000,0,0|",
            )
        }
        assertTrue(g.build(TowerDefenseGame.GUN, cell(0, 18))) // no interference
        g.tick()
        // Wave 5 heal amount 3+5/3 = 4 tops up the near, most damaged enemy.
        assertEquals(24, g.enemies.first { it.id == 2 }.hp)
        // The enemy beyond HEAL_RANGE is untouched.
        assertEquals(10, g.enemies.first { it.id == 3 }.hp)
        assertTrue(g.effects.any { it.kind == TowerDefenseGame.EFFECT_HEAL })
    }

    @Test
    fun `shielders absorb damage before their hp drops`() {
        // Stationary shielder in gun range, wave 5 → 20 shield.
        val g = TowerDefenseGame().apply {
            restore("v1|1000|20|0|5|0|5|1|0||1,5,50,50,1000,0,0|")
        }
        assertTrue(g.build(TowerDefenseGame.GUN, cell(2, 2)))
        g.tick()
        // First 2-damage shot is fully absorbed by the shield.
        assertEquals(18, g.enemies.first().shield)
        assertEquals(50, g.enemies.first().hp)
        // The gun re-fires every 9 ticks; 12 shots by tick 100 deal 24 damage.
        repeat(99) { g.tick() }
        assertEquals(0, g.enemies.first().shield)
        assertEquals(46, g.enemies.first().hp)
    }

    @Test
    fun `starting a wave mid-wave rushes the next one for a bonus`() {
        val g = gameWithMoney(500)
        assertTrue(g.build(TowerDefenseGame.GUN, cell(1, 2)))
        val before = g.money
        assertTrue(g.startWave())
        assertEquals(1, g.wave)
        repeat(10) { g.tick() } // enemies on the board now
        assertTrue(g.waveInProgress)
        val during = g.money
        // Rushing wave 2 pays earlySendBonus(2) = 21 and queues its spawns.
        assertTrue(g.startWave())
        assertEquals(2, g.wave)
        assertEquals(during + TowerDefenseGame.earlySendBonus(2), g.money)
        assertEquals(before + 21, g.money)
        assertEquals(TowerDefenseGame.waveKinds(3).size, g.nextWaveEnemyCount)
    }

    @Test
    fun `kills are attributed to towers and counted per wave`() {
        // A stationary 7-hp normal dies to a single cannon shot (damage 7).
        val g = TowerDefenseGame().apply {
            restore("v1|1000|20|0|0|0|0|1|0||1,0,7,7,1000,0,0|")
        }
        assertTrue(g.build(TowerDefenseGame.CANNON, cell(2, 2)))
        val before = g.money
        g.tick()
        assertEquals(1, g.waveKills)
        assertEquals(9, g.waveBounty)
        assertEquals(before + 9, g.money)
        assertEquals(1, g.towers.first().kills)
        assertTrue(g.effects.any { it.kind == TowerDefenseGame.EFFECT_DEATH })
        assertTrue(g.enemies.isEmpty())
    }

    /**
     * Balance regression: a disciplined but greedy build — two opening guns,
     * an early frost, cannon/Tesla cores, upgrades in priority order — must
     * survive all 20 waves with a few lives to spare. This pins the wave HP
     * curve, bounties, healer/shielder tuning and the level-4 upgrade ceiling
     * together; if it fails, the economy or enemy stats drifted.
     */
    @Test
    fun `a disciplined greedy build survives all twenty waves`() {
        val g = TowerDefenseGame()
        // Beta-layout coordinates, doubled to fine-grid anchors.
        fun c(col: Int, row: Int) = cell(2 * col, 2 * row)
        val plan = mutableListOf<() -> Boolean>(
            { g.build(TowerDefenseGame.GUN, c(3, 1)) },
            { g.build(TowerDefenseGame.GUN, c(2, 3)) },
            { g.upgrade(c(3, 1)) },
            { g.upgrade(c(2, 3)) },
            { g.build(TowerDefenseGame.FROST, c(5, 3)) },
            { g.upgrade(c(5, 3)) },
            { g.build(TowerDefenseGame.CANNON, c(5, 6)) },
            { g.upgrade(c(5, 6)) },
            { g.upgrade(c(3, 1)) },
            { g.build(TowerDefenseGame.TESLA, c(4, 6)) },
            { g.upgrade(c(4, 6)) },
            { g.build(TowerDefenseGame.GUN, c(2, 8)) },
            { g.upgrade(c(2, 8)) },
            { g.upgrade(c(5, 6)) },
            { g.upgrade(c(2, 3)) },
            { g.build(TowerDefenseGame.FROST, c(4, 8)) },
            { g.upgrade(c(4, 8)) },
            { g.upgrade(c(3, 1)) },
            { g.build(TowerDefenseGame.CANNON, c(5, 5)) },
            { g.upgrade(c(5, 5)) },
            { g.build(TowerDefenseGame.GUN, c(6, 8)) },
            { g.upgrade(c(6, 8)) },
            { g.upgrade(c(5, 3)) },
            { g.upgrade(c(2, 8)) },
            { g.upgrade(c(4, 6)) },
            { g.upgrade(c(2, 3)) },
            { g.build(TowerDefenseGame.GUN, c(6, 3)) },
            { g.upgrade(c(4, 6)) },
            { g.upgrade(c(5, 6)) },
            { g.build(TowerDefenseGame.TESLA, c(0, 1)) },
            { g.upgrade(c(0, 1)) },
            { g.build(TowerDefenseGame.TESLA, c(1, 1)) },
            { g.upgrade(c(1, 1)) },
            { g.build(TowerDefenseGame.CANNON, c(7, 5)) },
            { g.upgrade(c(7, 5)) },
            { g.build(TowerDefenseGame.GUN, c(0, 2)) },
            { g.upgrade(c(0, 2)) },
            { g.build(TowerDefenseGame.CANNON, c(1, 5)) },
            { g.upgrade(c(1, 5)) },
            { g.build(TowerDefenseGame.TESLA, c(2, 1)) },
            { g.upgrade(c(2, 1)) },
            { g.build(TowerDefenseGame.TESLA, c(2, 9)) },
            { g.upgrade(c(2, 9)) },
            { g.build(TowerDefenseGame.GUN, c(0, 3)) },
            { g.upgrade(c(0, 3)) },
            { g.build(TowerDefenseGame.GUN, c(5, 0)) },
            { g.upgrade(c(5, 0)) },
            { g.build(TowerDefenseGame.CANNON, c(7, 3)) },
            { g.upgrade(c(7, 3)) },
            { g.build(TowerDefenseGame.GUN, c(2, 5)) },
            { g.upgrade(c(2, 5)) },
            { g.build(TowerDefenseGame.GUN, c(7, 6)) },
            { g.upgrade(c(7, 6)) },
            { g.build(TowerDefenseGame.GUN, c(5, 1)) },
            { g.upgrade(c(5, 1)) },
            { g.upgrade(c(6, 8)) },
            { g.upgrade(c(6, 3)) },
            { g.upgrade(c(5, 5)) },
            { g.upgrade(c(0, 1)) },
            { g.upgrade(c(1, 1)) },
            { g.upgrade(c(7, 5)) },
            { g.upgrade(c(5, 3)) },
            { g.upgrade(c(4, 8)) },
            { g.upgrade(c(0, 2)) },
            { g.upgrade(c(0, 1)) },
            { g.upgrade(c(1, 1)) },
            { g.upgrade(c(7, 5)) },
            { g.upgrade(c(1, 5)) },
            { g.upgrade(c(2, 1)) },
            { g.upgrade(c(4, 6)) },
            { g.upgrade(c(2, 8)) },
            { g.upgrade(c(6, 8)) },
            { g.upgrade(c(3, 1)) },
            { g.upgrade(c(2, 3)) },
            { g.upgrade(c(5, 6)) },
            { g.upgrade(c(4, 6)) },
            { g.upgrade(c(5, 3)) },
            { g.upgrade(c(5, 5)) },
            { g.upgrade(c(2, 8)) },
            { g.upgrade(c(4, 8)) },
            { g.upgrade(c(6, 8)) },
            { g.upgrade(c(6, 3)) },
            { g.upgrade(c(0, 1)) },
            { g.upgrade(c(1, 1)) },
            { g.upgrade(c(7, 5)) },
            { g.upgrade(c(0, 2)) },
            { g.upgrade(c(1, 5)) },
            { g.upgrade(c(2, 1)) },
            { g.upgrade(c(2, 9)) },
            { g.upgrade(c(0, 3)) },
            { g.upgrade(c(5, 0)) },
            { g.upgrade(c(7, 3)) },
            { g.upgrade(c(2, 5)) },
            { g.upgrade(c(7, 6)) },
            { g.upgrade(c(5, 1)) },
            // Late-path reinforcements the fine grid makes possible.
            { g.build(TowerDefenseGame.TESLA, c(5, 5)) },
            { g.upgrade(c(5, 5)) },
            { g.build(TowerDefenseGame.GUN, c(5, 6)) },
            { g.upgrade(c(5, 6)) },
            { g.build(TowerDefenseGame.GUN, c(1, 5)) },
            { g.upgrade(c(1, 5)) },
            { g.build(TowerDefenseGame.GUN, c(4, 8)) },
            { g.upgrade(c(4, 8)) },
            { g.build(TowerDefenseGame.TESLA, c(5, 8)) },
            { g.upgrade(c(5, 8)) },
            { g.upgrade(c(5, 5)) },
            { g.upgrade(c(5, 6)) },
            { g.upgrade(c(1, 5)) },
            { g.upgrade(c(4, 8)) },
            { g.upgrade(c(5, 8)) },
        )

        fun spend() {
            while (true) {
                val i = plan.indexOfFirst { it() }
                if (i == -1) break
                plan.removeAt(i)
            }
        }

        spend()
        for (wave in 1..TowerDefenseGame.FINAL_WAVE) {
            assertTrue(g.startWave())
            var guard = 0
            while (g.waveInProgress && guard < 20000) {
                g.tick()
                guard++
            }
            assertFalse("wave $wave must end deterministically", g.waveInProgress)
            if (g.isOver) break
            spend()
        }
        assertEquals(TowerDefenseGame.STATUS_WON, g.status)
        assertTrue("final wave must leave a few lives, was ${g.lives}", g.lives >= 5)
    }
}
