package com.micro.gameportal

import android.app.Activity
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.Window
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Confirmation dialog shown before any destructive game reset (New game,
 * board-size change, opponent toggle, etc.). Matches the visual style of
 * [GameHelp] and [ResultOverlay]: dimmed background, rounded surface card,
 * a title, a detail line and two actions.
 */
object ConfirmDialog {

    private var current: Dialog? = null

    fun dismiss() {
        current?.dismiss()
        current = null
    }

    /**
     * Shows a confirmation dialog. [onConfirm] runs only when the user taps
     * the affirmative action; dismissing (back, outside tap, or the negative
     * action) leaves the game untouched.
     */
    fun show(
        activity: Activity,
        title: String,
        detail: String,
        confirmLabel: String = "Reset",
        cancelLabel: String = "Keep playing",
        onConfirm: () -> Unit,
    ) {
        dismiss()
        val palette = Ui.theme(activity)
        val inner = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        val card = com.google.android.material.card.MaterialCardView(activity).apply {
            setCardBackgroundColor(palette.surface)
            radius = Ui.dp(activity, GameThemeSpec.radiusSheet.value).toFloat()
            cardElevation = Ui.dp(activity, 6f).toFloat()
            setPadding(
                Ui.dp(activity, GameThemeSpec.spaceXl.value),
                Ui.dp(activity, GameThemeSpec.spaceXl.value),
                Ui.dp(activity, GameThemeSpec.spaceXl.value),
                Ui.dp(activity, GameThemeSpec.spaceLg.value),
            )
            addView(
                inner,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        inner.addView(
            TextView(activity).apply {
                text = title
                textSize = GameThemeSpec.typeTitle.value
                setTextColor(palette.text)
                gravity = Gravity.CENTER
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        inner.addView(
            TextView(activity).apply {
                text = detail
                textSize = GameThemeSpec.typeButton.value
                setTextColor(palette.textDim)
                gravity = Gravity.CENTER
                setPadding(
                    0,
                    Ui.dp(activity, GameThemeSpec.spaceSm.value),
                    0,
                    Ui.dp(activity, GameThemeSpec.spaceLg.value),
                )
            },
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ),
        )
        val actions = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        actions.addView(
            Ui.button(activity, cancelLabel, size = Ui.ButtonSize.COMPACT, quiet = true) {
                dismiss()
            }.apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = Ui.dp(activity, 8f)
            },
        )
        actions.addView(
            Ui.button(activity, confirmLabel, size = Ui.ButtonSize.MEDIUM) {
                dismiss()
                onConfirm()
            },
        )
        inner.addView(actions)
        val dialog = Dialog(activity).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(card)
            window?.apply {
                setBackgroundDrawable(ColorDrawable(0x99000000.toInt()))
                setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                setWindowAnimations(R.style.GameDialogAnimation)
            }
        }
        dialog.show()
        current = dialog
    }
}