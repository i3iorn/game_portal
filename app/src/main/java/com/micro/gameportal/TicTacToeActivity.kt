package com.micro.gameportal

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.Button
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** Tic-tac-toe: two players locally, or a built-in opponent at three strengths. */
class TicTacToeActivity : Activity() {

    private companion object {
        const val AI_DELAY_MS = 350L
        const val STATE_CELLS = "cells"
        const val STATE_CURRENT = "current"
        const val STATE_MODE = "mode"
    }

    private lateinit var game: TicTacToeGame
    private lateinit var board: TicTacToeBoardView
    private lateinit var status: TextView
    private lateinit var opponentButton: Button
    private val settings by lazy { GameSettings(this) }

    private var mode = TicTacToeAi.Difficulty.HUMAN
    private var pendingAi: Runnable? = null
    private var hintView: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Ui.setupEnter(this)
        val scaffold = Ui.gameScaffold(this)
        val root = scaffold.root
        scaffold.controls.addView(Ui.topBar(this, "Tic-Tac-Toe", { Ui.back(this) }, { GameHelp.show(this, "ttt") }))
        status = Ui.status(this).apply { setTextColor(Ui.theme(this@TicTacToeActivity).textDim) }
        board = TicTacToeBoardView(this).apply { background = Ui.rounded(this@TicTacToeActivity, Ui.theme(this@TicTacToeActivity).surface, radiusDp = 14f, ripple = false) }
        board.onCellTapped = ::onCellTapped
        scaffold.controls.addView(status)
        if (!GameSettings(this).hintSeen("ttt")) {
            hintView = Ui.hint(this, "Get three in a row before your opponent")
            scaffold.controls.addView(hintView)
        }
        scaffold.board.addView(board, SquareGridLayout.fillLayoutParams())
        opponentButton = Ui.button(this, "", size = Ui.ButtonSize.WIDE) { cycleOpponent() }
        Ui.addCentered(scaffold.controls, opponentButton)
        Ui.addCentered(scaffold.controls, Ui.button(this, "New game", size = Ui.ButtonSize.WIDE) {
            ConfirmDialog.show(
                this,
                "New game?",
                "Your current progress will be lost.",
                confirmLabel = "New game",
                cancelLabel = "Cancel",
            ) {
                game.reset()
                board.game = game
                render()
                scheduleAiMove()
            }
        })
        setContentView(root)
        restoreOrStart(savedInstanceState)
        if (savedInstanceState == null && Autosave.exists(this, "ttt", "cells")) {
            val autosave = Autosave.prefs(this, "ttt")
            val cells = autosave.getString("cells", "")!!.split(",").map { it.toInt() }.toIntArray()
            game.restore(cells, autosave.getInt("current", TicTacToeGame.X))
            board.game = game
            render()
            scheduleAiMove()
        }
    }

    override fun onPause() {
        super.onPause()
        if (game.winner != TicTacToeGame.EMPTY || game.isFull) {
            Autosave.clear(this, "ttt")
        } else {
            Autosave.prefs(this, "ttt").edit()
                .putString("cells", game.cells.joinToString(","))
                .putInt("current", game.current)
                .putInt("mode", mode.ordinal)
                .apply()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray(STATE_CELLS, game.cells)
        outState.putInt(STATE_CURRENT, game.current)
        outState.putInt(STATE_MODE, mode.ordinal)
    }

    private fun restoreOrStart(saved: Bundle?) {
        val savedOrdinal = saved?.getInt(STATE_MODE, -1) ?: -1
        mode = TicTacToeAi.Difficulty.entries.getOrElse(
            if (savedOrdinal >= 0) savedOrdinal else settings.ticTacToeOpponent,
        ) { TicTacToeAi.Difficulty.HUMAN }
        opponentButton.text = "Opponent: ${modeLabel()}"
        game = TicTacToeGame()
        val cells = saved?.getIntArray(STATE_CELLS)
        if (cells != null) {
            game.restore(cells, saved.getInt(STATE_CURRENT))
        }
        board.game = game
        render()
        scheduleAiMove()
    }

    private fun cycleOpponent() {
        ConfirmDialog.show(
                    this,
                    "Switch opponent?",
                    "The current game will reset to ${TicTacToeAi.Difficulty.entries[(mode.ordinal + 1) % TicTacToeAi.Difficulty.entries.size].name.lowercase()}.",
                    confirmLabel = "Switch",
                    cancelLabel = "Cancel",
                ) {
            val next = TicTacToeAi.Difficulty.entries[(mode.ordinal + 1) % TicTacToeAi.Difficulty.entries.size]
            mode = next
            settings.ticTacToeOpponent = next.ordinal
            opponentButton.text = "Opponent: ${modeLabel()}"
            game.reset()
            board.game = game
            render()
            scheduleAiMove()
        }
    }

    private fun modeLabel(): String = when (mode) {
        TicTacToeAi.Difficulty.HUMAN -> "2 players"
        TicTacToeAi.Difficulty.EASY -> "Easy"
        TicTacToeAi.Difficulty.MEDIUM -> "Medium"
        TicTacToeAi.Difficulty.HARD -> "Hard"
    }

    private fun onCellTapped(index: Int) {
        if (mode != TicTacToeAi.Difficulty.HUMAN && game.current == TicTacToeGame.O) return
        if (!game.play(index)) return
        hintView?.let {
            GameSettings(this).markHintSeen("ttt")
            it.visibility = View.GONE
            hintView = null
        }
        Feedback.haptic(board, Feedback.HapticStrength.LIGHT)
        board.invalidate()
        render()
        scheduleAiMove()
    }

    /** Queues the AI's move (non-HUMAN modes play O), cancelling any pending one. */
    private fun scheduleAiMove() {
        pendingAi?.let { board.removeCallbacks(it) }
        pendingAi = null
        if (mode == TicTacToeAi.Difficulty.HUMAN || game.winner != TicTacToeGame.EMPTY || game.isFull) return
        val runnable = Runnable {
            pendingAi = null
            // Only ever move as O, and only if the position is still live (guards
            // against stale callbacks firing after a reset or a human move).
            if (mode == TicTacToeAi.Difficulty.HUMAN || game.current != TicTacToeGame.O) return@Runnable
            if (game.winner != TicTacToeGame.EMPTY || game.isFull) return@Runnable
            val move = TicTacToeAi(game, mode).bestMove()
            if (move >= 0 && game.play(move)) {
                Feedback.haptic(board, Feedback.HapticStrength.LIGHT)
                board.invalidate()
                render()
            }
        }
        pendingAi = runnable
        board.postDelayed(runnable, AI_DELAY_MS)
    }

    private fun render() {
        status.text = when {
            game.winner != TicTacToeGame.EMPTY ->
                if (game.winner == TicTacToeGame.X) "X wins!" else "O wins!"
            game.isFull -> "Draw — board is full."
            else -> if (game.current == TicTacToeGame.X) "X to move" else "O to move"
        }
        if (game.winner != TicTacToeGame.EMPTY || game.isFull) {
            Feedback.play(this, Feedback.Sound.SUCCESS)
            GameStats.recordEnd(this, "ttt", won = game.winner == TicTacToeGame.X)
            ResultOverlay.show(
                this,
                when {
                    game.winner == TicTacToeGame.X -> "X wins!"
                    game.winner == TicTacToeGame.O -> "O wins!"
                    else -> "Draw"
                },
                "Tap New game below for a rematch",
            ) { }
        }
    }
}
