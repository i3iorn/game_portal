package com.micro.gameportal

import kotlin.random.Random

/**
 * Nonogram (Picross) logic: fill cells to match the row/column clues.
 * Pure Kotlin, no Android imports, so it can be unit tested directly.
 *
 * Player state is two separate grids: `filled` (solid cells) and `marked`
 * (X placeholders). Tap toggles filled, long-press toggles marked; either
 * clears the other on the same cell.
 */
class NonogramGame(val size: Int, seed: Long = Random.nextLong()) {

    /** Mutable backing store; [solution] hands out defensive copies. */
    private val solutionData = BooleanArray(size * size)
    val solution: BooleanArray get() = solutionData.clone()
    val filled = BooleanArray(size * size)
    val marked = BooleanArray(size * size)

    private val targetPercent = if (size <= 5) 55 else 50

    init {
        regenerate(Random(seed))
    }

    private fun regenerate(random: Random) {
        do {
            for (i in solutionData.indices) {
                solutionData[i] = random.nextInt(100) < targetPercent
            }
        } while (solutionData.none { it } || solutionData.all { it })
    }

    /** Runs of consecutive filled cells in each row; empty line is [0]. */
    fun rowClues(): List<List<Int>> = (0 until size).map { row -> lineClues { i -> solution[row * size + i] } }

    /** Runs of consecutive filled cells in each column; empty line is [0]. */
    fun colClues(): List<List<Int>> = (0 until size).map { col -> lineClues { i -> solution[i * size + col] } }

    private inline fun lineClues(at: (Int) -> Boolean): List<Int> {
        val clues = mutableListOf<Int>()
        var run = 0
        for (i in 0 until size) {
            if (at(i)) {
                run++
            } else if (run > 0) {
                clues.add(run)
                run = 0
            }
        }
        if (run > 0) clues.add(run)
        return if (clues.isEmpty()) listOf(0) else clues
    }

    /** Toggle filled state at [index]; clears any X there. True when state changed. */
    fun tap(index: Int): Boolean {
        val wasFilled = filled[index]
        val wasMarked = marked[index]
        filled[index] = !wasFilled
        if (filled[index]) marked[index] = false
        return filled[index] != wasFilled || marked[index] != wasMarked
    }

    /** Toggle X mark at [index]; clears any fill there. True when state changed. */
    fun mark(index: Int): Boolean {
        val wasFilled = filled[index]
        val wasMarked = marked[index]
        marked[index] = !wasMarked
        if (marked[index]) filled[index] = false
        return marked[index] != wasMarked || filled[index] != wasFilled
    }

    /** True when every fill matches the solution exactly (X marks irrelevant). */
    val isSolved: Boolean
        get() = solution.indices.all { filled[it] == solution[it] }

    val filledCount: Int get() = filled.count { it }
    val targetCount: Int get() = solution.count { it }

    /** Start a fresh puzzle with a new random solution. */
    fun newGame() {
        regenerate(Random(Random.nextLong()))
        filled.fill(false)
        marked.fill(false)
    }

    /** Restore a puzzle in progress; arrays are copied. */
    fun restore(solution: BooleanArray, filled: BooleanArray, marked: BooleanArray) {
        require(solution.size == size * size && filled.size == size * size && marked.size == size * size)
        solution.copyInto(solutionData)
        filled.copyInto(this.filled)
        marked.copyInto(this.marked)
    }

    companion object {
        /** Booleans as a compact "1"/"0" string. */
        fun encode(values: BooleanArray): String =
            values.joinToString("") { if (it) "1" else "0" }

        /** Inverse of [encode]. */
        fun decode(text: String): BooleanArray = BooleanArray(text.length) { text[it] == '1' }
    }
}
