package com.micro.gameportal

import kotlin.math.pow

/**
 * Pure tower-defence logic on a fine 16x20 map. Deterministic fixed-step
 * simulation: the UI calls [tick] at a constant rate (1 tick = 100ms of game
 * time, scaled by the speed toggle). There is no randomness — saves replay
 * exactly and the whole class is unit-testable on the JVM. No Android imports.
 *
 * The road is a 2-cell-wide corridor; towers are 2x2 footprints that may be
 * anchored at any cell, giving many build configurations. Four tower types
 * (upgradable to level 4), six enemy kinds across 20 waves, rush/auto-start
 * pacing, per-tower targeting and a sell/bounty economy.
 */
class TowerDefenseGame {

    /** Static tower description. Range is in cell units. */
    data class TowerType(
        val id: Int,
        val label: String,
        val cost: Int,
        val damage: Int,
        val cooldownTicks: Int,
        val range: Float,
        val slowFactor: Float = 1f,
        val slowTicks: Int = 0,
    )

    /** A placed tower. [cell] is a grid index, never a path cell. */
    class Tower(val type: Int, val cell: Int, var level: Int = 1) {
        var cooldown = 0
            internal set
        /** Targeting mode: TARGET_FIRST / TARGET_STRONG / TARGET_LAST. */
        var targeting = TARGET_FIRST
            internal set
        /** Enemies this tower has killed. */
        var kills = 0
            internal set
    }

    /** One enemy walking the path. [progress] is the float index along it. */
    class Enemy(
        val id: Int,
        val kind: Int,
        val maxHp: Int,
        val speed: Float,
        val bounty: Int,
        val livesCost: Int,
    ) {
        var hp = maxHp
            internal set
        var progress = 0f
            internal set
        /** [progress] at the previous tick; UI interpolates between the two. */
        var prevProgress = 0f
            internal set
        var slowTicks = 0
            internal set
        /** Remaining shield absorption (shielders). */
        var shield = 0
            internal set
        /** Ticks left to draw the hit flash (0 = none). */
        var flash = 0
            internal set
        /** Damage taken this tick; the UI shows it as a floating number. */
        var pendingDamage = 0
            internal set
    }

    /** Tracer effect for the UI; tower centre to target position, in cell units. */
    class Shot(
        val fromX: Float,
        val fromY: Float,
        val toX: Float,
        val toY: Float,
    ) {
        var life = 2
            internal set
    }

    /**
     * Transient visual event for the UI: death poofs, heal pulses and
     * floating damage numbers. Never saved; capped at [MAX_EFFECTS].
     */
    class Effect(val kind: Int, val x: Float, val y: Float, val text: String) {
        var life = 3
            internal set
    }

    companion object {
        /**
         * Fine grid: each logical square from the beta layout is split into
         * 2x2, so the road is a 2-cell-wide corridor and towers occupy a 2x2
         * footprint anchored at any [TOWER_SIZE]-aligned-or-not cell, which
         * allows far more build configurations than the coarse grid.
         */
        const val COLS = 16
        const val ROWS = 20
        const val CELL_COUNT = COLS * ROWS
        const val TOWER_SIZE = 2

        /** Coarse beta grid the corridor spine and save migration come from. */
        private const val SPINE_COLS = 8
        private const val SPINE_ROWS = 10

        const val STATUS_PLAYING = 0
        const val STATUS_WON = 1
        const val STATUS_LOST = 2

        const val START_MONEY = 120
        const val START_LIVES = 20
        const val FINAL_WAVE = 20

        /** Ticks between spawns within a wave. */
        const val SPAWN_INTERVAL_TICKS = 9

        const val GUN = 0
        const val FROST = 1
        const val CANNON = 2
        const val TESLA = 3

        /** Levels 1..[MAX_TOWER_LEVEL]; upgrades raise damage and range. */
        const val MAX_TOWER_LEVEL = 4

        /** How many enemies a Tesla arc can hit per shot. */
        const val TESLA_CHAIN = 3

        /** Targeting modes, cycled per tower in the UI. */
        const val TARGET_FIRST = 0
        const val TARGET_STRONG = 1
        const val TARGET_LAST = 2

        const val ENEMY_NORMAL = 0
        const val ENEMY_FAST = 1
        const val ENEMY_TANK = 2
        const val ENEMY_BOSS = 3
        const val ENEMY_HEALER = 4
        const val ENEMY_SHIELDER = 5

        /** Healers pulse every [HEAL_INTERVAL] ticks within [HEAL_RANGE] cells. */
        const val HEAL_INTERVAL = 10L
        const val HEAL_RANGE = 4f

        /** Effect kinds for the transient [Effect] list. */
        const val EFFECT_DEATH = 0
        const val EFFECT_HEAL = 1
        const val EFFECT_DAMAGE = 2

        /** Hard cap on live effects so the draw cost stays bounded. */
        const val MAX_EFFECTS = 48

        val TOWERS: List<TowerType> = listOf(
            TowerType(GUN, "Gun", 40, 2, 8, 1.7f),
            TowerType(FROST, "Frost", 65, 1, 12, 2.0f, slowFactor = 0.45f, slowTicks = 30),
            TowerType(CANNON, "Cannon", 90, 7, 22, 2.4f),
            TowerType(TESLA, "Tesla", 130, 3, 14, 1.8f),
        )

        fun towerType(id: Int): TowerType = TOWERS[id]

        /** Damage of a [level]-tower of [type]. L2 +50%, L3 doubled, L4 tripled. */
        fun damageOf(type: Int, level: Int): Int = when (level) {
            2 -> (TOWERS[type].damage * 3 + 1) / 2
            3 -> TOWERS[type].damage * 2
            4 -> TOWERS[type].damage * 3
            else -> TOWERS[type].damage
        }

        /** Range of a [level]-tower of [type]; +0.25 cells per level above 1. */
        fun rangeOf(type: Int, level: Int): Float =
            (TOWERS[type].range + 0.25f * (level - 1)) * 2f

        /** Slow ticks a [level]-frost tower applies (other types: 0). */
        fun slowTicksOf(type: Int, level: Int): Int =
            if (type == FROST) TOWERS[FROST].slowTicks + 10 * (level - 1) else 0

        /** Cost to take a level-[fromLevel] tower of [type] to the next level. */
        fun upgradeCost(type: Int, fromLevel: Int): Int = TOWERS[type].cost * fromLevel / 2

        /** Total coins sunk into a [level]-tower of [type]; basis for the refund. */
        fun investedOf(type: Int, level: Int): Int {
            var total = TOWERS[type].cost
            for (l in 1 until level) total += upgradeCost(type, l)
            return total
        }

        /**
         * Corridor spine: centre-line points of the road, in fine-grid cell
         * units (a point (x, y) sits at the centre of cell (x, y) corners).
         * Generated from the beta layout's 8x10 spine, shifted half a fine
         * cell so it runs down the middle of the 2-cell-wide road corridor.
         */
        data class PathPoint(val x: Float, val y: Float)

        private val SPINE_CELLS: List<Int> = buildList {
            fun h(row: Int, from: Int, to: Int) {
                val step = if (to >= from) 1 else -1
                var c = from
                while (true) {
                    add(row * SPINE_COLS + c)
                    if (c == to) break
                    c += step
                }
            }
            fun v(col: Int, from: Int, to: Int) {
                val step = if (to >= from) 1 else -1
                var r = from
                while (true) {
                    add(r * SPINE_COLS + col)
                    if (r == to) break
                    r += step
                }
            }
            h(0, 0, 4); v(4, 1, 2); h(2, 3, 1); v(1, 3, 4)
            h(4, 2, 6); v(6, 5, 7); h(7, 5, 3); v(3, 8, 9)
            h(9, 4, 7)
        }

        /** Road centre-line in walking order; entry first, exit last. */
        val PATH: List<PathPoint> = SPINE_CELLS.map {
            PathPoint(2f * (it % SPINE_COLS) + 0.5f, 2f * (it / SPINE_COLS) + 0.5f)
        }
        val ENTRY: PathPoint = PATH.first()
        val EXIT: PathPoint = PATH.last()

        /** Fine-grid cells covered by the 2-wide road corridor. */
        val ROAD_CELLS: Set<Int> = SPINE_CELLS.flatMap { spine ->
            val col = 2 * (spine % SPINE_COLS)
            val row = 2 * (spine / SPINE_COLS)
            listOf(
                row * COLS + col, row * COLS + col + 1,
                (row + 1) * COLS + col, (row + 1) * COLS + col + 1,
            )
        }.toSet()

        fun isPath(cell: Int): Boolean = cell in ROAD_CELLS

        /** Centre of a tower's 2x2 footprint, in spine point units. */
        fun towerCenter(anchor: Int): PathPoint =
            PathPoint((anchor % COLS) + 1f, (anchor / COLS) + 1f)

        /** True when the 2x2 footprint at [anchor] is on the board and road-free. */
        fun footprintOnBoard(anchor: Int): Boolean {
            val col = anchor % COLS
            val row = anchor / COLS
            if (col > COLS - TOWER_SIZE || row > ROWS - TOWER_SIZE) return false
            for (dc in 0 until TOWER_SIZE) {
                for (dr in 0 until TOWER_SIZE) {
                    if ((row + dr) * COLS + col + dc in ROAD_CELLS) return false
                }
            }
            return true
        }

        /** True when two 2x2 footprints share any cell. */
        fun footprintsOverlap(a: Int, b: Int): Boolean {
            val ac = a % COLS
            val ar = a / COLS
            val bc = b % COLS
            val br = b / COLS
            return ac < bc + TOWER_SIZE && bc < ac + TOWER_SIZE &&
                ar < br + TOWER_SIZE && br < ar + TOWER_SIZE
        }

        /** Maps a beta-save coarse cell (8x10) to a fine-grid tower anchor. */
        fun migrateCell(oldCell: Int): Int =
            2 * (oldCell % SPINE_COLS) + 2 * (oldCell / SPINE_COLS) * COLS

        /** hp of one enemy of [kind] in wave [n] (1-based). Deterministic. */
        fun enemyHp(kind: Int, n: Int): Int {
            val base = 14.0 * 1.125.pow((n - 1).toDouble())
            val factor = when (kind) {
                ENEMY_FAST -> 0.7
                ENEMY_TANK -> 2.6
                ENEMY_BOSS -> 10.0
                ENEMY_HEALER -> 1.2
                ENEMY_SHIELDER -> 1.5
                else -> 1.0
            }
            return (base * factor).toInt().coerceAtLeast(1)
        }

        fun enemySpeed(kind: Int): Float = when (kind) {
            ENEMY_FAST -> 0.12f
            ENEMY_TANK -> 0.05f
            ENEMY_BOSS -> 0.045f
            ENEMY_HEALER -> 0.055f
            ENEMY_SHIELDER -> 0.05f
            else -> 0.07f
        }

        fun enemyBounty(kind: Int): Int = when (kind) {
            ENEMY_FAST -> 11
            ENEMY_TANK -> 24
            ENEMY_BOSS -> 70
            ENEMY_HEALER -> 20
            ENEMY_SHIELDER -> 22
            else -> 9
        }

        /** Lives lost when this enemy reaches the exit. */
        fun enemyLivesCost(kind: Int): Int = when (kind) {
            ENEMY_TANK -> 2
            ENEMY_BOSS -> 5
            ENEMY_HEALER -> 2
            ENEMY_SHIELDER -> 2
            else -> 1
        }

        /** Shield absorption a fresh [kind] enemy carries in wave [n]. */
        fun enemyShield(kind: Int, n: Int): Int =
            if (kind == ENEMY_SHIELDER) 10 + 2 * n else 0

        /** Coins for rushing wave [n] while another wave is on the board. */
        fun earlySendBonus(n: Int): Int = 15 + 3 * n

        /** Kind order of enemies in wave [n]; specials interleaved. */
        fun waveKinds(n: Int): List<Int> {
            if (n < 1 || n > FINAL_WAVE) return emptyList()
            val normals = 6 + n
            val fasts = if (n >= 3) n / 2 else 0
            val tanks = if (n >= 5) n / 3 else 0
            val healers = if (n >= 7) n / 4 else 0
            val shielders = if (n >= 9) n / 5 else 0
            val result = mutableListOf<Int>()
            repeat(normals) { result.add(ENEMY_NORMAL) }
            repeat(fasts) { f -> result.add(minOf(1 + f * 2, result.size), ENEMY_FAST) }
            repeat(tanks) { t -> result.add(minOf(3 + t * 4, result.size), ENEMY_TANK) }
            repeat(healers) { h -> result.add(minOf(5 + h * 5, result.size), ENEMY_HEALER) }
            repeat(shielders) { s -> result.add(minOf(4 + s * 6, result.size), ENEMY_SHIELDER) }
            if (n % 5 == 0) result.add(ENEMY_BOSS)
            return result
        }
    }

    var money = START_MONEY
        private set
    var lives = START_LIVES
        private set
    var score = 0
        private set
    /** Waves started so far (the wave currently on the board included). */
    var wave = 0
        private set
    var status = STATUS_PLAYING
        private set
    val isOver: Boolean get() = status != STATUS_PLAYING

    /** Highest wave that already paid its clear bonus. */
    var bonusPaidFor = 0
        private set

    private var nextId = 1
    private var tickCount = 0L
    private val pendingSpawns = ArrayDeque<Int>()
    private val enemyList = mutableListOf<Enemy>()
    private val towerList = mutableListOf<Tower>()
    private val shotList = mutableListOf<Shot>()
    private val effectList = mutableListOf<Effect>()

    /** Kills and coins earned during the current (or last) wave; not saved. */
    var waveKills = 0
        private set
    var waveBounty = 0
        private set

    val tickNumber: Long get() = tickCount
    val enemies: List<Enemy> get() = enemyList
    val towers: List<Tower> get() = towerList
    val shots: List<Shot> get() = shotList
    val effects: List<Effect> get() = effectList

    /** True while the current wave still has spawns coming or live enemies. */
    val waveInProgress: Boolean get() = pendingSpawns.isNotEmpty() || enemyList.isNotEmpty()

    /** Number of enemies the next unsent wave will contain (0 when finished). */
    val nextWaveEnemyCount: Int get() = waveKinds(wave + 1).size

    /**
     * Starts wave [wave + 1]; fails once finished. Calling it mid-wave rushes
     * the next wave early for an [earlySendBonus]: unspawned enemies of the
     * current wave are skipped and both waves share the board.
     */
    fun startWave(): Boolean {
        if (isOver || wave >= FINAL_WAVE) return false
        val early = waveInProgress
        wave++
        pendingSpawns.clear()
        waveKills = 0
        waveBounty = 0
        waveKinds(wave).forEach { pendingSpawns.addLast(it) }
        if (early) {
            val bonus = earlySendBonus(wave)
            money += bonus
            score += bonus
            waveBounty += bonus
        }
        return true
    }

    /** Builds a tower whose 2x2 footprint is anchored at [cell] (top-left). */
    fun build(type: Int, cell: Int): Boolean {
        if (isOver || type !in TOWERS.indices || cell !in 0 until CELL_COUNT) return false
        if (!footprintOnBoard(cell) || towerList.any { footprintsOverlap(it.cell, cell) }) return false
        val spec = TOWERS[type]
        if (money < spec.cost) return false
        money -= spec.cost
        towerList.add(Tower(type, cell))
        return true
    }

    /** The tower whose 2x2 footprint contains [cell], if any. */
    private fun towerAt(cell: Int): Tower? =
        towerList.firstOrNull { footprintsOverlap(it.cell, cell) }

    /** Sells the tower whose footprint contains [cell]; -1 when there is none. */
    fun sell(cell: Int): Int {
        val tower = towerAt(cell) ?: return -1
        val refund = investedOf(tower.type, tower.level) * 7 / 10
        towerList.remove(tower)
        money += refund
        return refund
    }

    /** Upgrades the tower under [cell] one level; false when maxed/unaffordable. */
    fun upgrade(cell: Int): Boolean {
        if (isOver) return false
        val tower = towerAt(cell) ?: return false
        if (tower.level >= MAX_TOWER_LEVEL) return false
        val cost = upgradeCost(tower.type, tower.level)
        if (money < cost) return false
        money -= cost
        tower.level++
        return true
    }

    /** Advances the simulation one fixed step. No-op once the game is over. */
    fun tick() {
        if (isOver) return
        tickCount++
        if (pendingSpawns.isNotEmpty() && tickCount % SPAWN_INTERVAL_TICKS == 0L) {
            val kind = pendingSpawns.removeFirst()
            enemyList.add(
                Enemy(nextId++, kind, enemyHp(kind, wave), enemySpeed(kind), enemyBounty(kind), enemyLivesCost(kind))
                    .also { it.shield = enemyShield(kind, wave) },
            )
        }

        // Enemies advance; anyone past the exit cell costs lives and leaves.
        val escaped = mutableListOf<Enemy>()
        for (enemy in enemyList) {
            enemy.prevProgress = enemy.progress
            val speedFactor = if (enemy.slowTicks > 0) TOWERS[FROST].slowFactor else 1f
            enemy.progress += enemy.speed * speedFactor
            if (enemy.slowTicks > 0) enemy.slowTicks--
            if (enemy.progress >= SPINE_CELLS.lastIndex) {
                escaped.add(enemy)
                lives -= enemy.livesCost
            }
        }
        enemyList.removeAll(escaped)

        // Healers pulse on a fixed cadence, mending the most damaged
        // neighbour in range — kill them first or waves grind on forever.
        if (tickCount % HEAL_INTERVAL == 0L) {
            for (healer in enemyList.filter { it.kind == ENEMY_HEALER }) {
                val (hx, hy) = positionAtProgress(healer.progress)
                var target: Enemy? = null
                var bestMissing = 0
                for (other in enemyList) {
                    if (other === healer) continue
                    val missing = other.maxHp - other.hp
                    if (missing <= bestMissing) continue
                    val (ox, oy) = positionAtProgress(other.progress)
                    val dx = ox - hx
                    val dy = oy - hy
                    if (dx * dx + dy * dy <= HEAL_RANGE * HEAL_RANGE) {
                        target = other
                        bestMissing = missing
                    }
                }
                val patient = target
                if (patient != null) {
                    patient.hp = minOf(patient.maxHp, patient.hp + 3 + wave / 3)
                    addEffect(EFFECT_HEAL, hx, hy, "")
                }
            }
        }

        // Towers fire at the leading enemy in range; Tesla arcs chain to the
        // leading [TESLA_CHAIN] enemies in range at once. The per-tower
        // targeting mode reorders the pool: first (default), strongest, last.
        for (tower in towerList) {
            if (tower.cooldown > 0) {
                tower.cooldown--
                continue
            }
            val range = rangeOf(tower.type, tower.level)
            val center = towerCenter(tower.cell)
            val pool = enemyList.filter {
                val pos = positionAtProgress(it.progress)
                val dx = pos.first - center.x
                val dy = pos.second - center.y
                dx * dx + dy * dy <= range * range
            }
            if (pool.isEmpty()) continue
            val ordered = when (tower.targeting) {
                TARGET_STRONG -> pool.sortedByDescending { it.hp }
                TARGET_LAST -> pool.sortedBy { it.progress }
                else -> pool.sortedByDescending { it.progress }
            }
            val targets = ordered.take(if (tower.type == TESLA) TESLA_CHAIN else 1)
            val damage = damageOf(tower.type, tower.level)
            val slowTicks = slowTicksOf(tower.type, tower.level)
            tower.cooldown = TOWERS[tower.type].cooldownTicks
            for (target in targets) {
                val (tx, ty) = positionAtProgress(target.progress)
                shotList.add(Shot(center.x, center.y, tx, ty))
                target.pendingDamage += dealDamage(target, damage)
                target.flash = 3
                if (slowTicks > 0) target.slowTicks = maxOf(target.slowTicks, slowTicks)
                if (target.hp <= 0) killEnemy(target, tower)
            }
        }

        // Decay flashes, emit floating damage numbers, age effects.
        for (enemy in enemyList) {
            if (enemy.pendingDamage > 0) {
                val (ex, ey) = positionAtProgress(enemy.progress)
                addEffect(EFFECT_DAMAGE, ex, ey, enemy.pendingDamage.toString())
                enemy.pendingDamage = 0
            }
            if (enemy.flash > 0) enemy.flash--
        }
        shotList.removeAll { it.life-- <= 0 }
        effectList.removeAll { it.life-- <= 0 }

        // Wave clear: pay the bonus once, or win when the last wave is done.
        if (pendingSpawns.isEmpty() && enemyList.isEmpty() && wave > 0) {
            if (wave >= FINAL_WAVE) {
                status = STATUS_WON
                score += lives * 50
            } else if (bonusPaidFor < wave) {
                bonusPaidFor = wave
                val bonus = 30 + 3 * wave
                money += bonus
                score += bonus
            }
        }
        if (lives <= 0) {
            lives = 0
            status = STATUS_LOST
        }
    }

    /** Applies [damage] minus shield absorption; returns the hp actually lost. */
    private fun dealDamage(enemy: Enemy, damage: Int): Int {
        var dealt = damage
        if (enemy.shield > 0) {
            val absorbed = minOf(enemy.shield, dealt)
            enemy.shield -= absorbed
            dealt -= absorbed
        }
        enemy.hp -= dealt
        return dealt
    }

    private fun killEnemy(enemy: Enemy, tower: Tower) {
        enemyList.remove(enemy)
        money += enemy.bounty
        score += enemy.bounty
        waveKills++
        waveBounty += enemy.bounty
        tower.kills++
        val (ex, ey) = positionAtProgress(enemy.progress)
        addEffect(EFFECT_DEATH, ex, ey, "")
    }

    /** Records a transient UI effect, dropping the oldest past the cap. */
    private fun addEffect(kind: Int, x: Float, y: Float, text: String) {
        if (effectList.size >= MAX_EFFECTS) effectList.removeAt(0)
        effectList.add(Effect(kind, x, y, text).also { it.life = if (kind == EFFECT_HEAL) 2 else 3 })
    }

    /** Cycles the targeting mode of the tower under [cell]; returns the mode. */
    fun cycleTargeting(cell: Int): Int {
        val tower = towerAt(cell) ?: return TARGET_FIRST
        tower.targeting = (tower.targeting + 1) % 3
        return tower.targeting
    }

    /** Enemy position (x, y) in fine-grid cell units; UI adds +0.5 per axis. */
    fun enemyPosition(enemy: Enemy): Pair<Float, Float> =
        positionAtProgress(enemy.progress)

    /**
     * Enemy position for smooth rendering: [alpha] in 0..1 interpolates
     * between the enemy's position at the previous tick (0) and now (1).
     */
    fun enemyRenderPosition(enemy: Enemy, alpha: Float): Pair<Float, Float> =
        positionAtProgress(enemy.prevProgress + (enemy.progress - enemy.prevProgress) * alpha)

    /**
     * Position along the corridor spine at [progress] (beta-scale cells).
     * Returns fine-grid cell units: the beta centre (c, r) maps to
     * (2c + 0.5, 2r + 0.5), the middle of the 2-wide corridor.
     */
    private fun positionAtProgress(progress: Float): Pair<Float, Float> {
        val p = progress.coerceIn(0f, SPINE_CELLS.lastIndex.toFloat())
        val i = p.toInt()
        val f = p - i
        val a = SPINE_CELLS[i]
        val b = SPINE_CELLS[minOf(i + 1, SPINE_CELLS.lastIndex)]
        val ax = 2f * (a % SPINE_COLS) + 0.5f
        val ay = 2f * (a / SPINE_COLS) + 0.5f
        val bx = 2f * (b % SPINE_COLS) + 0.5f
        val by = 2f * (b / SPINE_COLS) + 0.5f
        return Pair(ax + (bx - ax) * f, ay + (by - ay) * f)
    }

    /** Resets to a fresh game with the starting money and lives. */
    fun newGame() {
        money = START_MONEY
        lives = START_LIVES
        score = 0
        wave = 0
        status = STATUS_PLAYING
        bonusPaidFor = 0
        nextId = 1
        tickCount = 0
        pendingSpawns.clear()
        enemyList.clear()
        towerList.clear()
        shotList.clear()
        effectList.clear()
        waveKills = 0
        waveBounty = 0
    }

    /**
     * Full-state snapshot for autosave; [restore] accepts exactly this format.
     * v3 stores fine-grid 2x2 tower anchors.
     */
    fun save(): String {
        val towers = towerList.joinToString(";") {
            "${it.type},${it.cell},${it.cooldown},${it.level},${it.targeting},${it.kills}"
        }
        val enemies = enemyList.joinToString(";") {
            "${it.id},${it.kind},${it.maxHp},${it.hp},${(it.progress * 1000).toInt()},${(it.speed * 1000).toInt()},${it.slowTicks},${it.shield}"
        }
        val pending = pendingSpawns.joinToString(";")
        return listOf(
            "v3", money, lives, score, wave, status, bonusPaidFor, nextId, tickCount,
            towers, enemies, pending,
        ).joinToString("|")
    }

    /**
     * Restores a snapshot produced by [save]; throws on malformed input.
     * Accepts v3 (fine-grid anchors) and migrates v1/v2 beta saves, whose
     * coarse 8x10 tower cells map to fine-grid 2x2 anchors.
     */
    fun restore(state: String) {
        val parts = state.split("|")
        require(
            parts.size == 12 &&
                (parts[0] == "v1" || parts[0] == "v2" || parts[0] == "v3"),
        ) { "Malformed tower defence save" }
        val v3 = parts[0] == "v3"
        val restoredMoney = parts[1].toInt()
        val restoredLives = parts[2].toInt()
        val restoredWave = parts[4].toInt()
        val restoredStatus = parts[5].toInt()
        require(restoredMoney >= 0 && restoredLives >= 0 && restoredWave in 0..FINAL_WAVE &&
            restoredStatus in STATUS_PLAYING..STATUS_LOST) { "Malformed tower defence save" }
        money = restoredMoney
        lives = restoredLives
        score = parts[3].toInt()
        wave = restoredWave
        status = restoredStatus
        bonusPaidFor = parts[6].toInt()
        nextId = parts[7].toInt()
        tickCount = parts[8].toLong()
        towerList.clear()
        parts[9].split(";").filter { it.isNotEmpty() }.forEach { seg ->
            val f = seg.split(",")
            val type = f[0].toInt()
            val cell = if (v3) f[1].toInt() else migrateCell(f[1].toInt())
            require(type in TOWERS.indices && footprintOnBoard(cell) &&
                towerList.none { footprintsOverlap(it.cell, cell) }) {
                "Malformed tower defence save"
            }
            val level = if (f.size > 3) f[3].toInt() else 1
            require(level in 1..MAX_TOWER_LEVEL) { "Malformed tower defence save" }
            val targeting = if (f.size > 4) f[4].toInt() else TARGET_FIRST
            require(targeting in TARGET_FIRST..TARGET_LAST) { "Malformed tower defence save" }
            val kills = if (f.size > 5) f[5].toInt() else 0
            require(kills >= 0) { "Malformed tower defence save" }
            towerList.add(
                Tower(type, cell, level).also {
                    it.cooldown = f[2].toInt()
                    it.targeting = targeting
                    it.kills = kills
                },
            )
        }
        enemyList.clear()
        parts[10].split(";").filter { it.isNotEmpty() }.forEach { seg ->
            val f = seg.split(",")
            val kind = f[1].toInt()
            require(kind in ENEMY_NORMAL..ENEMY_SHIELDER) { "Malformed tower defence save" }
            val shield = if (f.size > 7) f[7].toInt() else enemyShield(kind, restoredWave)
            require(shield >= 0) { "Malformed tower defence save" }
            enemyList.add(
                Enemy(f[0].toInt(), kind, f[2].toInt(), f[5].toInt() / 1000f, enemyBounty(kind), enemyLivesCost(kind))
                    .also {
                        it.hp = f[3].toInt()
                        it.progress = f[4].toInt() / 1000f
                        it.prevProgress = it.progress
                        it.slowTicks = f[6].toInt()
                        it.shield = shield
                    },
            )
        }
        pendingSpawns.clear()
        parts[11].split(";").filter { it.isNotEmpty() }.forEach { pendingSpawns.addLast(it.toInt()) }
        effectList.clear()
        waveKills = 0
        waveBounty = 0
    }
}