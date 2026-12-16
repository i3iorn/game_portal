package com.micro.gameportal

import android.content.Context

/** Cross-launch game options persisted in shared preferences. */
class GameSettings(private val context: Context) {

    companion object {
        val MINESWEEPER_PRESETS = listOf(
            "Beginner (8x8, 10 mines)",
            "Intermediate (10x10, 20 mines)",
            "Expert (12x12, 30 mines)",
        )
        val PUZZLE_SIZES = listOf(3, 4, 5)
        val LIGHTS_OUT_SIZES = listOf(3, 4, 5, 6)
        val NONOGRAM_SIZES = listOf(5, 8, 10)
        val TTT_OPPONENTS = listOf("2 players", "Easy", "Medium", "Hard")
    }

    private val prefs = context.getSharedPreferences("game_settings", Context.MODE_PRIVATE)

    var puzzleSize: Int
        get() = prefs.getInt("puzzle_size", 4)
        set(value) = prefs.edit().putInt("puzzle_size", value).apply()

    var minesweeperPreset: Int
        get() = prefs.getInt("minesweeper_preset", 0).coerceIn(0, MINESWEEPER_PRESETS.lastIndex)
        set(value) = prefs.edit().putInt("minesweeper_preset", value).apply()

    var lightsOutSize: Int
        get() = prefs.getInt("lights_out_size", 5)
        set(value) = prefs.edit().putInt("lights_out_size", value).apply()

    /** TicTacToeAi.Difficulty ordinal used when a fresh game starts. */
    var ticTacToeOpponent: Int
        get() = prefs.getInt("ttt_opponent", 0)
        set(value) = prefs.edit().putInt("ttt_opponent", value).apply()

    /** Index into Palette.PRESETS — "change all app colors". */
    var colorTheme: Int
        get() = prefs.getInt("color_theme", 0)
        set(value) = prefs.edit().putInt("color_theme", value).apply()

    /** Material You: derive the palette from the system wallpaper (API 31+). */
    var dynamicColor: Boolean
        get() = prefs.getBoolean("dynamic_color", false)
        set(value) = prefs.edit().putBoolean("dynamic_color", value).apply()

    /** One-time hint bookkeeping, keyed per game. */
    fun hintSeen(key: String): Boolean = prefs.getBoolean("hint_$key", false)
    fun markHintSeen(key: String) = prefs.edit().putBoolean("hint_$key", true).apply()

    /** Nonogram grid edge length. */
    var nonogramSize: Int
        get() = prefs.getInt("nonogram_size", 5)
        set(value) = prefs.edit().putInt("nonogram_size", value).apply()

    /** 2048-specific: board size and undo depth. */
    var boardSize2048: Int
        get() = prefs.getInt("board_size_2048", 4)
        set(value) = prefs.edit().putInt("board_size_2048", value).apply()

    var undoLimit2048: Int
        get() = prefs.getInt("undo_limit_2048", 1)
        set(value) = prefs.edit().putInt("undo_limit_2048", value).apply()

    /** Global: haptic + tone feedback on game events. */
    var feedbackEnabled: Boolean
        get() = prefs.getBoolean("feedback_enabled", true)
        set(value) = prefs.edit().putBoolean("feedback_enabled", value).apply()

    /** Tower Defence: start the next wave automatically after a clear. */
    var tdAutoStart: Boolean
        get() = prefs.getBoolean("td_auto_start", false)
        set(value) = prefs.edit().putBoolean("td_auto_start", value).apply()

    /** Tower Defence: hit flashes, death poofs and heal pulses. */
    var tdEffects: Boolean
        get() = prefs.getBoolean("td_effects", true)
        set(value) = prefs.edit().putBoolean("td_effects", value).apply()

    /** Tower Defence: floating damage numbers over enemies. */
    var tdDamageNumbers: Boolean
        get() = prefs.getBoolean("td_damage_numbers", false)
        set(value) = prefs.edit().putBoolean("td_damage_numbers", value).apply()

    /** rows x cols x mines for the selected minesweeper preset. */
    fun minesweeperField(): Triple<Int, Int, Int> = when (minesweeperPreset) {
        1 -> Triple(10, 10, 20)
        2 -> Triple(12, 12, 30)
        else -> Triple(8, 8, 10)
    }
}
