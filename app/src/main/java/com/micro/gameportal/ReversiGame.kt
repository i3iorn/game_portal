package com.micro.gameportal

/**
 * Reversi (Othello) on an 8x8 board, pure logic with no Android imports.
 *
 * Cells are row-major: index = row * 8 + col. 0 = empty, 1 = dark
 * (first player / human), 2 = light (second player / AI).
 */
class ReversiGame {

    companion object {
        const val EMPTY = 0
        const val DARK = 1
        const val LIGHT = 2
        const val SIZE = 8

        private val DIRECTIONS = listOf(
            -1 to -1, -1 to 0, -1 to 1,
            0 to -1, 0 to 1,
            1 to -1, 1 to 0, 1 to 1,
        )
    }

    /** Board contents; 0 empty, 1 dark, 2 light. */
    var cells: IntArray = IntArray(64)
        private set

    /** Color to move next: [DARK] first. */
    var current: Int = DARK
        private set

    /** True when the current player's turn came via an opponent pass. */
    var passed: Boolean = false
        private set

    /** Discs flipped by the most recent move (for the 400ms highlight). */
    var lastFlips: List<Int> = emptyList()
        private set
    /** Change in Dark's disc count caused by the most recent move. */
    var lastDarkDelta: Int = 0
        private set

    /** True when neither side has a legal move. */
    val isOver: Boolean
        get() = legalMoves(DARK).isEmpty() && legalMoves(LIGHT).isEmpty()

    val darkCount: Int get() = cells.count { it == DARK }
    val lightCount: Int get() = cells.count { it == LIGHT }

    init {
        newGame()
    }

    /** Standard start: light on (3,3) and (4,4), dark on (4,3) and (3,4). */
    fun newGame() {
        cells = IntArray(64)
        setCell(3, 3, LIGHT)
        setCell(4, 4, LIGHT)
        setCell(4, 3, DARK)
        setCell(3, 4, DARK)
        current = DARK
        passed = false
        lastFlips = emptyList()
        lastDarkDelta = 0
    }

    /** Restores a previously saved state without validation (trust the saver). */
    fun restore(cells: IntArray, current: Int) {
        this.cells = cells.copyOf()
        this.current = current
        this.passed = false
        lastFlips = emptyList()
        lastDarkDelta = 0
    }

    /** 0 = draw, otherwise the color with more discs. */
    fun winner(): Int = when {
        darkCount > lightCount -> DARK
        lightCount > darkCount -> LIGHT
        else -> EMPTY
    }

    fun hasAnyMove(player: Int): Boolean = legalMoves(player).isNotEmpty()

    /** Empty cells where placing [player] would flip at least one opposing disc. */
    fun legalMoves(player: Int): List<Int> {
        val moves = ArrayList<Int>()
        for (index in 0 until 64) {
            if (cells[index] == EMPTY && flipsFor(player, index).isNotEmpty()) {
                moves.add(index)
            }
        }
        return moves
    }

    /** Discs that would flip if [player] placed on [index]; empty when illegal. */
    fun flipsFor(player: Int, index: Int): List<Int> {
        if (cells[index] != EMPTY || index !in 0 until 64) return emptyList()
        val opponent = opponentOf(player)
        val row = index / 8
        val col = index % 8
        val flipped = ArrayList<Int>()
        for ((dr, dc) in DIRECTIONS) {
            var r = row + dr
            var c = col + dc
            val line = ArrayList<Int>()
            while (r in 0 until 8 && c in 0 until 8) {
                val value = cells[r * 8 + c]
                if (value == opponent) {
                    line.add(r * 8 + c)
                } else {
                    if (value == player && line.isNotEmpty()) flipped.addAll(line)
                    break
                }
                r += dr
                c += dc
            }
        }
        return flipped
    }

    /**
     * Places the current player's disc on [index], flips, then advances the
     * turn. Handles passes: the next player is skipped when they cannot move
     * but the mover still can ([passed] exposes that to the UI); when neither
     * side can move the game is simply over. Returns false on an illegal move.
     */
    fun play(index: Int): Boolean {
        if (isOver) return false
        val flips = flipsFor(current, index)
        if (flips.isEmpty()) return false
        val beforeDark = darkCount
        cells[index] = current
        for (flip in flips) cells[flip] = current
        lastFlips = flips
        lastDarkDelta = darkCount - beforeDark

        val opponent = opponentOf(current)
        current = opponent
        passed = false
        if (!hasAnyMove(opponent)) {
            if (hasAnyMove(current)) {
                // Opponent passes: hand the turn straight back.
                current = opponentOf(opponent)
                passed = true
            }
            // else: neither can move — isOver becomes true.
        }
        return true
    }

    /**
     * Skips the current player's turn when they have no legal move but the
     * opponent does (sets [passed]). Call at the start of a turn; returns
     * whether a pass happened.
     */
    fun passIfNoMove(): Boolean {
        if (isOver) return false
        val opponent = opponentOf(current)
        if (!hasAnyMove(current) && hasAnyMove(opponent)) {
            current = opponent
            passed = true
            return true
        }
        return false
    }

    private fun setCell(row: Int, col: Int, value: Int) {
        cells[row * 8 + col] = value
    }

    private fun opponentOf(player: Int) = if (player == DARK) LIGHT else DARK
}

/**
 * Greedy one-ply helper: picks the legal move with the best positional weight,
 * breaking ties by immediate disc differential. Corners are huge, edges high,
 * the X/C squares next to corners are negative.
 */
fun reversiBestMove(game: ReversiGame): Int {
    val moves = game.legalMoves(game.current)
    if (moves.isEmpty()) return -1

    val weights = IntArray(64)
    for (row in 0 until 8) {
        for (col in 0 until 8) {
            val onEdgeH = row == 0 || row == 7
            val onEdgeV = col == 0 || col == 7
            weights[row * 8 + col] = when {
                onEdgeH && onEdgeV -> 50 // corner
                onEdgeH || onEdgeV -> 8  // edge
                else -> 0
            }
        }
    }
    // X/C squares flanking corners score negatively.
    val negative = intArrayOf(1, 6, 8, 9, 14, 15, 48, 49, 54, 55, 57, 62)
    for (index in negative) weights[index] = -12
    // C squares on the edges themselves (adjacent to corners along an edge).
    for (index in intArrayOf(2, 5, 16, 23, 40, 47, 58, 61)) weights[index] = -6

    var best = moves.first()
    var bestScore = Int.MIN_VALUE
    for (move in moves) {
        val flips = game.flipsFor(game.current, move)
        var score = weights[move] * 4 + flips.size
        if (score > bestScore) {
            bestScore = score
            best = move
        }
    }
    return best
}
