package com.micro.gameportal

import kotlin.random.Random

/**
 * Pure 2048 logic on an NxN grid (default 4x4). Slides and merges tiles per
 * move, spawns 2s (90%) and 4s (10%), tracks score, win/lose state and an
 * undo stack limited to [undoLimit] moves (set [setUndoLimit]).
 */
class Game2048(
    val size: Int = 4,
    seed: Long = System.nanoTime(),
) {
    enum class Direction { LEFT, RIGHT, UP, DOWN }

    companion object {
        const val WIN_TILE = 2048
        const val WIN = -1 // sentinel: game won but continues
        const val LOST = -2
        const val UNDO_UNLIMITED = -1
    }

    val cellCount: Int = size * size

    var board = IntArray(cellCount)
        private set
    var score = 0
        private set
    /** EMPTY while playing; WIN when 2048 reached (game continues); LOST when no moves remain. */
    var status = 0
        private set
    val isOver: Boolean get() = status == LOST

    private var random = Random(seed)
    private var winAnnounced = false

    /** Undo history depth; UNDO_UNLIMITED keeps every snapshot of this game. */
    private var undoLimit = 1
    private val undoStack = ArrayDeque<Snapshot>()

    private data class Snapshot(
        val board: IntArray,
        val score: Int,
        val status: Int,
        val winAnnounced: Boolean,
    )

    init {
        require(size >= 3) { "Board must be at least 3x3" }
        spawn()
        spawn()
    }

    /** Public read-only view of the undo depth, for UI labels. */
    val undoDepth: Int get() = undoLimit

    fun setUndoLimit(limit: Int) {
        undoLimit = limit
        trimUndo()
    }

    fun newGame(seed: Long = System.nanoTime()) {
        random = Random(seed)
        board = IntArray(cellCount)
        score = 0
        status = 0
        winAnnounced = false
        clearUndo()
        spawn()
        spawn()
    }

    fun restore(savedBoard: IntArray, savedScore: Int, savedStatus: Int, savedWinAnnounced: Boolean) {
        require(savedBoard.size == cellCount) { "Board must have $cellCount cells" }
        board = savedBoard.copyOf()
        score = savedScore
        status = savedStatus
        winAnnounced = savedWinAnnounced
        clearUndo()
    }

    /** True when an undo is available. */
    fun canUndo(): Boolean = undoStack.isNotEmpty()

    /** Reverts the most recent move (no tile respawn); returns true when undone. */
    fun undo(): Boolean {
        val snapshot = undoStack.removeLastOrNull() ?: return false
        board = snapshot.board.copyOf()
        score = snapshot.score
        status = snapshot.status
        winAnnounced = snapshot.winAnnounced
        return true
    }

    private fun clearUndo() {
        undoStack.clear()
    }

    private fun trimUndo() {
        if (undoLimit != UNDO_UNLIMITED) {
            while (undoStack.size > undoLimit) undoStack.removeFirst()
        }
    }

    /** Applies one move; returns true when the board changed (and a tile spawns). */
    fun move(direction: Direction): Boolean {
        if (isOver) return false
        val snapshot = Snapshot(board.copyOf(), score, status, winAnnounced)
        var changed = false
        var gained = 0
        for (line in lines(direction)) {
            val result = collapse(line.map { board[it] })
            if (!changed && result.values != line.map { board[it] }) changed = true
            gained += result.gained
            result.values.forEachIndexed { i, v -> board[line[i]] = v }
        }
        if (changed) {
            undoStack.addLast(snapshot)
            trimUndo()
            score += gained
            spawn()
        }
        if (!winAnnounced && board.any { it >= WIN_TILE }) {
            status = WIN
            winAnnounced = true
        } else if (!hasMoves()) {
            status = LOST
        }
        return changed
    }

    /** Compacts a line toward index 0, merging equal neighbours once each. */
    private fun collapse(values: List<Int>): CollapseResult {
        val tiles = values.filter { it != 0 }.toMutableList()
        var gained = 0
        var i = 0
        while (i < tiles.size - 1) {
            if (tiles[i] == tiles[i + 1]) {
                tiles[i] *= 2
                gained += tiles[i]
                tiles.removeAt(i + 1)
            }
            i++
        }
        val merged = tiles + List(values.size - tiles.size) { 0 }
        return CollapseResult(merged, gained)
    }

    private data class CollapseResult(val values: List<Int>, val gained: Int)

    /** Cell indices of each line, ordered from the edge the tiles move toward. */
    private fun lines(direction: Direction): List<List<Int>> {
        val result = mutableListOf<List<Int>>()
        for (k in 0 until size) {
            val line = mutableListOf<Int>()
            for (j in 0 until size) {
                when (direction) {
                    Direction.LEFT -> line.add(k * size + j)
                    Direction.RIGHT -> line.add(k * size + (size - 1 - j))
                    Direction.UP -> line.add(j * size + k)
                    Direction.DOWN -> line.add((size - 1 - j) * size + k)
                }
            }
            result.add(line)
        }
        return result
    }

    private fun spawn() {
        val empty = board.indices.filter { board[it] == 0 }
        if (empty.isEmpty()) return
        board[empty.random(random)] = if (random.nextInt(10) < 9) 2 else 4
    }

    private fun hasMoves(): Boolean {
        if (board.any { it == 0 }) return true
        for (row in 0 until size) {
            for (col in 0 until size) {
                val v = board[row * size + col]
                if (col < size - 1 && board[row * size + col + 1] == v) return true
                if (row < size - 1 && board[(row + 1) * size + col] == v) return true
            }
        }
        return false
    }
}
