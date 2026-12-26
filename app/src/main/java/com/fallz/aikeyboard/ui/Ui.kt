package com.fallz.aikeyboard.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/** Pembuat view kecil-kecil, dipakai semua panel keyboard. */
class Ui(val context: Context, val theme: Theme) {

    fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()

    fun rounded(color: Int, radiusDp: Int = 8): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
    }

    fun pressable(color: Int, radiusDp: Int = 8, pressed: Int = theme.keyPressed): Drawable =
        StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), rounded(pressed, radiusDp))
            addState(intArrayOf(), rounded(color, radiusDp))
        }

    fun label(text: CharSequence, sizeDp: Int = 14, color: Int = theme.text): TextView = TextView(context).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp.toFloat())
        setTextColor(color)
    }

    fun button(
        text: CharSequence,
        background: Int = theme.key,
        color: Int = theme.text,
        sizeDp: Int = 14,
        onClick: () -> Unit
    ): TextView = label(text, sizeDp, color).apply {
        gravity = Gravity.CENTER
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dp(10), 0, dp(10), 0)
        this.background = pressable(background, 8)
        isClickable = true
        isFocusable = true
        setOnClickListener { onClick() }
    }

    fun row(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun column(): LinearLayout = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

    fun weighted(heightDp: Int, weight: Float = 1f, marginDp: Int = 2): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(0, dp(heightDp), weight).apply { setMargins(dp(marginDp), 0, dp(marginDp), 0) }

    fun wrap(heightDp: Int, marginDp: Int = 2): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(heightDp))
            .apply { setMargins(dp(marginDp), 0, dp(marginDp), 0) }

    fun fullWidth(height: Int = ViewGroup.LayoutParams.WRAP_CONTENT): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height)

    /** Judul panel + tombol-tombol di kanan. */
    fun header(title: String, vararg actions: Pair<String, () -> Unit>): LinearLayout = row().apply {
        setPadding(dp(4), dp(2), dp(4), dp(4))
        addView(label(title, 14).apply {
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        actions.forEach { (text, action) -> addView(button(text, theme.keySpecial, onClick = action), wrap(34)) }
    }

    /** Ulangi [action] selama view ditahan (untuk tombol hapus di luar keyboard utama). */
    @SuppressLint("ClickableViewAccessibility")
    fun repeatOnHold(view: View, action: () -> Unit) {
        val handler = Handler(Looper.getMainLooper())
        var repeated = false
        val repeater = object : Runnable {
            override fun run() {
                repeated = true
                action()
                handler.postDelayed(this, 60)
            }
        }
        view.setOnClickListener { action() }
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    repeated = false
                    v.isPressed = true
                    handler.postDelayed(repeater, 400)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(repeater)
                    v.isPressed = false
                    if (event.actionMasked == MotionEvent.ACTION_UP && !repeated) v.performClick()
                }
            }
            true
        }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) = handler.removeCallbacks(repeater)
        })
    }
}
