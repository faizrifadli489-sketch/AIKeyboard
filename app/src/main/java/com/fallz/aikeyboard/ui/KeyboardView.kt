package com.fallz.aikeyboard.ui

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.fallz.aikeyboard.core.Key
import com.fallz.aikeyboard.core.KeyType
import kotlin.math.abs

enum class ShiftState { OFF, ONCE, LOCKED }

/**
 * Papan tombol. Tombolnya TextView biasa (tetap terbaca TalkBack), tapi semua sentuhan
 * diurus di sini supaya: tidak ada celah mati antar tombol, ketik cepat dua jari tidak
 * tertukar, tekan-lama memunculkan karakter lain, dan geser spasi memindahkan kursor.
 */
@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class KeyboardView(
    private val ui: Ui,
    private val options: Options,
    private val listener: Listener
) : LinearLayout(ui.context) {

    interface Listener {
        fun onText(text: String)
        fun onFunction(type: KeyType)
        fun onShift()
        fun onBackspace(wholeWord: Boolean)
        fun onCursorMove(steps: Int)
        fun onSpaceLongPress()
        fun onFeedback(type: KeyType)
    }

    data class Options(val rowHeight: Int, val preview: Boolean, val haptic: Boolean, val enterLabel: String)

    private val theme = ui.theme
    private val keys = mutableListOf<KeyView>()
    private val touches = LinkedHashMap<Int, Touch>()
    private var shift = ShiftState.OFF

    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = theme.textDim
        textAlign = Paint.Align.RIGHT
        textSize = ui.dp(10).toFloat()
    }
    private val popupPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val popupText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    private inner class KeyView(val key: Key) : TextView(ui.context) {
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (key.showHint) {
                key.alternates.firstOrNull()?.let {
                    canvas.drawText(it, width - ui.dp(4).toFloat(), ui.dp(12).toFloat(), hintPaint)
                }
            }
        }
    }

    private inner class Touch(var view: KeyView, val downX: Float) {
        var cursorX = downX
        var done = false
        var swiping = false
        var popup: List<String>? = null
        var popupLeft = 0f
        var popupCell = 0f
        var selected = 0
        var repeats = 0
        var timer: Runnable? = null
    }

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
    }

    fun setRows(rows: List<List<Key>>) {
        cancelAll()
        removeAllViews()
        keys.clear()
        rows.forEach { row ->
            val line = LinearLayout(context).apply { orientation = HORIZONTAL }
            row.forEach { key ->
                val view = createKey(key)
                keys.add(view)
                line.addView(view, LayoutParams(0, LayoutParams.MATCH_PARENT, key.weight).apply {
                    setMargins(ui.dp(2), ui.dp(3), ui.dp(2), ui.dp(3))
                })
            }
            addView(line, LayoutParams(LayoutParams.MATCH_PARENT, options.rowHeight))
        }
        applyShift()
    }

    fun setShift(state: ShiftState) {
        if (shift == state) return
        shift = state
        applyShift()
    }

    private fun createKey(key: Key): KeyView = KeyView(key).apply {
        gravity = Gravity.CENTER
        includeFontPadding = false
        maxLines = 1
        text = if (key.type == KeyType.ENTER) options.enterLabel else key.label
        val size = when {
            key.type == KeyType.SPACE || key.type == KeyType.SYMBOL_PAGE -> 13
            key.type != KeyType.CHAR -> 17
            key.label.length > 1 -> 17
            else -> 23
        }
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, size.toFloat())
        setTextColor(
            when (key.type) {
                KeyType.ENTER -> theme.onAccent
                KeyType.SPACE -> theme.textDim
                else -> theme.text
            }
        )
        background = keyBackground(key)
        contentDescription = when (key.type) {
            KeyType.SPACE -> "Spasi"
            KeyType.SHIFT -> "Shift"
            KeyType.BACKSPACE -> "Hapus"
            KeyType.ENTER -> "Enter"
            KeyType.EMOJI -> "Emoji"
            else -> null
        }
        // Dipakai layanan aksesibilitas (klik tanpa sentuhan langsung).
        setOnClickListener {
            when (key.type) {
                KeyType.SHIFT -> listener.onShift()
                KeyType.BACKSPACE -> listener.onBackspace(false)
                else -> fire(key)
            }
        }
    }

    private fun keyBackground(key: Key) = ui.pressable(
        when (key.type) {
            KeyType.CHAR, KeyType.SPACE -> theme.key
            KeyType.ENTER -> theme.accent
            else -> theme.keySpecial
        }
    )

    /** Hanya tombol huruf yang ikut Shift; simbol seperti π tetap apa adanya. */
    private fun cased(key: Key, value: String): String =
        if (key.showHint && shift != ShiftState.OFF && value.length == 1 && value[0].isLetter()) {
            value[0].uppercaseChar().toString()
        } else {
            value
        }

    private fun applyShift() {
        keys.forEach { view ->
            when (view.key.type) {
                KeyType.CHAR -> view.text = cased(view.key, view.key.label)
                KeyType.SHIFT -> {
                    view.text = when (shift) {
                        ShiftState.OFF -> "⇧"
                        ShiftState.ONCE -> "⬆"
                        ShiftState.LOCKED -> "⇪"
                    }
                    view.background = ui.pressable(if (shift == ShiftState.LOCKED) theme.accent else theme.keySpecial)
                    view.setTextColor(if (shift == ShiftState.LOCKED) theme.onAccent else theme.text)
                }
                else -> Unit
            }
        }
    }

    // ---------- Sentuhan ----------

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = true

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val index = event.actionIndex
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN ->
                down(event.getPointerId(index), event.getX(index), event.getY(index))
            MotionEvent.ACTION_MOVE ->
                for (i in 0 until event.pointerCount) move(event.getPointerId(i), event.getX(i), event.getY(i))
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> up(event.getPointerId(index))
            MotionEvent.ACTION_CANCEL -> cancelAll()
        }
        return true
    }

    private fun down(id: Int, x: Float, y: Float) {
        val view = keyAt(x, y) ?: return
        // Jari sebelumnya belum diangkat: ketik dulu supaya urutan hurufnya benar.
        touches.values.toList().forEach { commitHeld(it) }

        val touch = Touch(view, x)
        touches[id] = touch
        view.isPressed = true
        listener.onFeedback(view.key.type)
        when (view.key.type) {
            KeyType.BACKSPACE -> {
                touch.done = true
                startRepeat(touch)
                listener.onBackspace(false)
            }
            KeyType.SHIFT -> {
                touch.done = true
                listener.onShift()
            }
            else -> startLongPress(touch)
        }
        invalidate()
    }

    private fun move(id: Int, x: Float, y: Float) {
        val touch = touches[id] ?: return
        val popup = touch.popup
        if (popup != null) {
            if (abs(x - touch.downX) > ui.dp(8)) {
                val selected = ((x - touch.popupLeft) / touch.popupCell).toInt().coerceIn(0, popup.lastIndex)
                if (selected != touch.selected) {
                    touch.selected = selected
                    invalidate()
                }
            }
            return
        }
        if (touch.view.key.type == KeyType.SPACE) {
            val step = ui.dp(12)
            if (!touch.swiping && !touch.done && abs(x - touch.downX) > ui.dp(16)) {
                touch.swiping = true
                touch.cursorX = x
                stopTimer(touch)
            }
            if (touch.swiping) {
                val steps = ((x - touch.cursorX) / step).toInt()
                if (steps != 0) {
                    touch.cursorX += steps * step
                    listener.onCursorMove(steps)
                }
            }
            return
        }
        // Jari bergeser ke huruf sebelah sebelum diangkat: pakai huruf yang baru.
        if (!touch.done && touch.view.key.type == KeyType.CHAR) {
            val over = keyAt(x, y) ?: return
            if (over !== touch.view && over.key.type == KeyType.CHAR && distance(touch.view, x, y) > ui.dp(10)) {
                stopTimer(touch)
                touch.view.isPressed = false
                touch.view = over
                over.isPressed = true
                startLongPress(touch)
                invalidate()
            }
        }
    }

    private fun up(id: Int) {
        val touch = touches.remove(id) ?: return
        finish(touch)
        invalidate()
    }

    private fun finish(touch: Touch) {
        stopTimer(touch)
        touch.view.isPressed = false
        if (touch.done || touch.swiping) return
        touch.done = true
        val popup = touch.popup
        if (popup != null) listener.onText(cased(touch.view.key, popup[touch.selected])) else fire(touch.view.key)
    }

    private fun commitHeld(touch: Touch) {
        val type = touch.view.key.type
        if (type == KeyType.CHAR || type == KeyType.SPACE) finish(touch)
    }

    private fun fire(key: Key) {
        when (key.type) {
            KeyType.CHAR -> listener.onText(cased(key, key.output))
            KeyType.SPACE -> listener.onText(" ")
            else -> listener.onFunction(key.type)
        }
    }

    fun cancelAll() {
        touches.values.forEach {
            stopTimer(it)
            it.done = true
            it.view.isPressed = false
        }
        touches.clear()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        cancelAll()
        super.onDetachedFromWindow()
    }

    private fun stopTimer(touch: Touch) {
        touch.timer?.let { removeCallbacks(it) }
        touch.timer = null
    }

    private fun startRepeat(touch: Touch) {
        val repeater = object : Runnable {
            override fun run() {
                if (touch.timer !== this) return
                touch.repeats++
                // Ditahan lama: hapus per kata.
                val wholeWord = touch.repeats > 24
                listener.onBackspace(wholeWord)
                if (touch.timer === this) postDelayed(this, if (wholeWord) 180L else 55L)
            }
        }
        touch.timer = repeater
        postDelayed(repeater, 400)
    }

    private fun startLongPress(touch: Touch) {
        val key = touch.view.key
        if (key.type != KeyType.SPACE && key.alternates.isEmpty()) return
        val task = Runnable {
            touch.timer = null
            if (options.haptic) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            if (key.type == KeyType.SPACE) {
                touch.done = true
                listener.onSpaceLongPress()
            } else {
                openPopup(touch)
                invalidate()
            }
        }
        touch.timer = task
        postDelayed(task, if (key.type == KeyType.SPACE) 550L else 320L)
    }

    private fun openPopup(touch: Touch) {
        val bounds = boundsOf(touch.view)
        var items = touch.view.key.alternates
        val cell = minOf(maxOf(bounds.width(), ui.dp(42).toFloat()), width.toFloat() / items.size)
        // Tombol di sisi kanan membuka daftar ke arah kiri.
        val toLeft = bounds.centerX() > width / 2f
        if (toLeft) items = items.reversed()
        val start = bounds.centerX() - cell / 2 - if (toLeft) (items.size - 1) * cell else 0f
        touch.popup = items
        touch.popupCell = cell
        touch.popupLeft = start.coerceIn(0f, maxOf(0f, width - cell * items.size))
        touch.selected = if (toLeft) items.lastIndex else 0
    }

    // ---------- Posisi tombol ----------

    private fun boundsOf(view: View): RectF {
        val row = view.parent as View
        val left = (row.left + view.left).toFloat()
        val top = (row.top + view.top).toFloat()
        return RectF(left, top, left + view.width, top + view.height)
    }

    private fun distance(view: View, x: Float, y: Float): Float {
        val r = boundsOf(view)
        val dx = maxOf(r.left - x, 0f, x - r.right)
        val dy = maxOf(r.top - y, 0f, y - r.bottom)
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    private fun keyAt(x: Float, y: Float): KeyView? = keys.minByOrNull { distance(it, x, y) }

    // ---------- Popup ----------

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        touches.values.forEach { touch ->
            val popup = touch.popup
            val key = touch.view.key
            if (popup != null && !touch.done) {
                drawPopup(canvas, touch, popup)
            } else if (options.preview && !touch.done && key.type == KeyType.CHAR && key.label.length == 1) {
                drawPreview(canvas, touch.view)
            }
        }
    }

    private fun drawPreview(canvas: Canvas, view: KeyView) {
        val key = boundsOf(view)
        val half = maxOf(key.width() * 0.65f, ui.dp(24).toFloat())
        val center = key.centerX().coerceIn(half, maxOf(half, width - half))
        val box = RectF(center - half, key.top - ui.dp(58), center + half, key.top - ui.dp(4))
        popupPaint.color = theme.keyPressed
        canvas.drawRoundRect(box, ui.dp(10).toFloat(), ui.dp(10).toFloat(), popupPaint)
        popupText.color = theme.text
        popupText.textSize = ui.dp(30).toFloat()
        canvas.drawText(view.text.toString(), box.centerX(), baseline(box.centerY()), popupText)
    }

    private fun drawPopup(canvas: Canvas, touch: Touch, items: List<String>) {
        val key = boundsOf(touch.view)
        val top = key.top - ui.dp(58)
        val bottom = key.top - ui.dp(4)
        val box = RectF(touch.popupLeft, top, touch.popupLeft + touch.popupCell * items.size, bottom)
        popupPaint.color = theme.keySpecial
        canvas.drawRoundRect(box, ui.dp(10).toFloat(), ui.dp(10).toFloat(), popupPaint)
        items.forEachIndexed { i, item ->
            val cell = RectF(box.left + i * touch.popupCell, top, box.left + (i + 1) * touch.popupCell, bottom)
            if (i == touch.selected) {
                popupPaint.color = theme.accent
                canvas.drawRoundRect(cell, ui.dp(10).toFloat(), ui.dp(10).toFloat(), popupPaint)
            }
            popupText.color = if (i == touch.selected) theme.onAccent else theme.text
            popupText.textSize = ui.dp(if (item.length > 2) 15 else 22).toFloat()
            canvas.drawText(cased(touch.view.key, item), cell.centerX(), baseline(cell.centerY()), popupText)
        }
    }

    private fun baseline(centerY: Float) = centerY - (popupText.ascent() + popupText.descent()) / 2
}
