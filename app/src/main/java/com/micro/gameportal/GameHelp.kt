package com.micro.gameportal

import android.app.Activity
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.Window
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/** "How to play" dialog per game, opened from the top bar help button. */
object GameHelp {

    private val TEXTS = mapOf(
        "ttt" to ("Take turns claiming squares; first to line up three in a row — " +
            "across, down, or diagonally — wins. Play a friend or the built-in opponent."),
        "puzzle" to ("Tap a tile next to the empty slot to slide it. Order the tiles " +
            "1 through N with the blank at the bottom right. Fewest moves wins."),
        "memory" to ("Flip two cards per turn. Matching pairs stay face up. Find all " +
            "eight pairs to clear the board."),
        "2048" to ("Swipe to slide all tiles. Equal tiles merge into their sum. Reach " +
            "2048 — then keep going for a higher score."),
        "mines" to ("Tap a square to reveal it; numbers show adjacent mines. Long-press " +
            "to flag suspected mines. Clear every safe square to win — avoid the mines."),
        "lights" to ("Tapping a light toggles it and its four neighbours. Turn every " +
            "light off in as few moves as possible."),
        "connect4" to ("Tap a column to drop your disc; gravity fills the lowest free " +
            "slot. First to connect four in a row — across, up, or diagonally — wins. " +
            "RED always moves first."),
        "reversi" to ("Place a disc so it brackets one or more of the opponent's discs " +
            "in a straight line — every bracketed disc flips to your color. If you have " +
            "no legal move, your turn is skipped. Most discs on the board when neither " +
            "side can move wins."),
        "nonogram" to ("The numbers beside each row and column give the sizes of the " +
            "consecutive filled runs, in order. Tap to fill a cell, long-press to mark " +
            "it with an X when you know it must stay empty. Fill every correct cell to " +
            "solve the picture."),
        "td" to ("Pick a tower below and tap a grass tile to build it — each " +
            "tower fills a 2x2 patch that extends right and down from where " +
            "you tap, and it must not touch the road or another tower. Enemies " +
            "march from the entry marker to your base — every one that " +
            "arrives costs a life. Healers mend the most damaged enemy nearby " +
            "(kill them first) and shielders soak your first hits. Towers fire " +
            "automatically; Tesla arcs chain to several enemies. Tap a tower " +
            "to upgrade it (up to level 4), switch its targeting (first / " +
            "strongest / last) or sell it for 70% of what you invested. " +
            "Sending the next wave early earns a bonus, and auto-start is " +
            "available in Settings. Survive all 20 waves."),
    )

    fun show(activity: Activity, key: String, onDismiss: (() -> Unit)? = null) {
        val palette = Ui.theme(activity)
        val card = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = Ui.rounded(
                activity,
                palette.surface,
                radiusDp = GameThemeSpec.radiusSheet.value,
                ripple = false,
            )
            setPadding(
                Ui.dp(activity, GameThemeSpec.spaceXl.value),
                Ui.dp(activity, GameThemeSpec.spaceXl.value),
                Ui.dp(activity, GameThemeSpec.spaceXl.value),
                Ui.dp(activity, GameThemeSpec.spaceLg.value),
            )
        }
        card.addView(
            TextView(activity).apply {
                text = "How to play"
                textSize = GameThemeSpec.typeTitle.value
                setTextColor(palette.text)
                gravity = Gravity.CENTER
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        card.addView(
            TextView(activity).apply {
                text = TEXTS[key] ?: ""
                textSize = GameThemeSpec.typeButton.value
                setTextColor(palette.textDim)
                setPadding(
                    0,
                    Ui.dp(activity, GameThemeSpec.spaceMd.value),
                    0,
                    Ui.dp(activity, GameThemeSpec.spaceLg.value),
                )
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        var closeAction: (() -> Unit)? = null
        card.addView(Ui.button(activity, "Got it", size = Ui.ButtonSize.MEDIUM) { closeAction?.invoke() })
        val dialog = Dialog(activity).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(card)
            window?.apply {
                setBackgroundDrawable(ColorDrawable(0x99000000.toInt()))
                setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setWindowAnimations(R.style.GameDialogAnimation)
            }
        }
        closeAction = { dialog.dismiss() }
        if (onDismiss != null) {
            dialog.setOnDismissListener { onDismiss() }
        }
        dialog.show()
    }
}
