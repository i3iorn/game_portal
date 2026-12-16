package com.micro.gameportal

import android.content.Context

/** Lightweight per-game counters: games played and games won. */
object GameStats {

    /** Autosave/stat keys for every game, shared by home and settings. */
    val GAME_KEYS = listOf(
        "ttt", "puzzle", "memory", "2048", "mines",
        "lights", "connect4", "reversi", "nonogram", "td",
    )

    private fun prefs(context: Context, game: String) =
        context.getSharedPreferences("stats_$game", Context.MODE_PRIVATE)

    /** Called when a game round ends. */
    fun recordEnd(context: Context, game: String, won: Boolean) {
        val prefs = prefs(context, game)
        prefs.edit()
            .putLong("played", prefs.getLong("played", 0) + 1)
            .putLong("won", prefs.getLong("won", 0) + if (won) 1 else 0)
            .apply()
    }

    /** Counters for one game, or null when nothing has been recorded yet. */
    data class Totals(val played: Long, val won: Long) {
        val winRate: Int get() = if (played == 0L) 0 else ((won * 100) / played).toInt()
    }

    fun totals(context: Context, game: String): Totals? {
        val prefs = prefs(context, game)
        if (!prefs.contains("played")) return null
        return Totals(prefs.getLong("played", 0), prefs.getLong("won", 0))
    }

    /** Clears one game's counters. */
    fun reset(context: Context, game: String) {
        prefs(context, game).edit().clear().apply()
    }

    /** Clears every game's counters. */
    fun resetAll(context: Context) {
        GAME_KEYS.forEach { reset(context, it) }
    }

    /** "Played N · Won M", or null when nothing has been recorded yet. */
    fun summary(context: Context, game: String): String? {
        val prefs = prefs(context, game)
        if (!prefs.contains("played")) return null
        val played = prefs.getLong("played", 0)
        val won = prefs.getLong("won", 0)
        return "Played $played · Won $won"
    }
}
