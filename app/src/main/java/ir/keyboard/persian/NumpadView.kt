package ir.keyboard.persian

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets

/**
 * The number pad Ali supplied (the "gold numpad" code), with its colors
 * taken from the current keyboard theme instead of the original gold
 * (Ali: «فقط رنگ شو بزار پیش فرض کیبورد باشه»). Layout, icons and touch
 * behaviour are the supplied design: an editing toolbar on top, a bar
 * with settings / emoji / input-method / language keys, an 8-symbol
 * strip down the left edge, the digit grid, and a function column
 * (delete, digit-script toggle, space, enter).
 */
@SuppressLint("ViewConstructor")
class NumpadView(context: Context) : View(context) {

    enum class Action {
        TEXT, BACK, SPACE, ENTER, LETTERS, SYMBOLS, TOGGLE_DIGITS,
        CLOSE, SELECT_ALL, COPY, CUT, PASTE, LEFT, RIGHT,
        SETTINGS, EMOJI, GLOBE, LANG_EN, LANG_FA,
    }

    interface Listener {
        fun onNumpad(action: Action, text: String?)
    }

    var listener: Listener? = null

    private enum class Look { TOOL, PLAIN, GOLD, BLACK, STRIP }

    private enum class Icon {
        CLOSE, SELECT_ALL, COPY, CUT, LEFT, RIGHT, PASTE,
        GEAR, EMOJI, GLOBE, BACK, SPACE, LETTERS, ENTER,
    }

    private class Btn(
        val rect: RectF,
        val action: Action,
        val look: Look,
        val text: String? = null,
        val icon: Icon? = null,
        val digit: Boolean = false,
    )

    private val btns = mutableListOf<Btn>()
    private var stripRect = RectF()

    private var lang = Lang.FA
    private var persianDigits = false
    private var typeface: Typeface = Typeface.DEFAULT

    // ---- colors: always the current keyboard theme ----
    private var theme: KbTheme = KbTheme.LIGHT
    private val ink get() = theme.text
    private val barInk get() = theme.onBgText
    private val barHint get() = theme.onBgHint
    private var bgShader: Shader? = null

    // ---- sizes ----
    private val toolH = dp(46f)
    private val barH = dp(52f)
    private val rowH = dp(62f)
    private val gap = dp(9f)
    private val sideCol = dp(64f)
    private val pad = dp(8f)
    private var radius = dp(9f)
    private var bottomInset = 0

    // ---- paints ----
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val tmp = RectF()

    // ---- touch ----
    private val handler = Handler(Looper.getMainLooper())
    private var active: Btn? = null
    private var consumed = false
    private val repeatDelete = object : Runnable {
        override fun run() {
            if (active?.action != Action.BACK) return
            listener?.onNumpad(Action.BACK, null)
            handler.postDelayed(this, 50)
        }
    }

    fun setState(lang: Lang, persianDigits: Boolean, typeface: Typeface, theme: KbTheme) {
        this.lang = lang
        this.persianDigits = persianDigits
        this.typeface = typeface
        if (this.theme != theme) {
            this.theme = theme
            radius = dp(theme.keyRadius)
            makeBgShader()
        }
        invalidate()
    }

    private fun makeBgShader() {
        bgShader = if (theme.bgEnd != 0 && height > 0) {
            LinearGradient(
                0f, 0f, 0f, height.toFloat(),
                theme.background, theme.bgEnd, Shader.TileMode.CLAMP,
            )
        } else {
            null
        }
    }

    // ---------------------------------------------------------------- layout

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = toolH + barH + dp(4f) + 4 * rowH + 3 * gap + dp(12f) + bottomInset
        setMeasuredDimension(w, h.toInt())
    }

    override fun onApplyWindowInsets(insets: WindowInsets): WindowInsets {
        val bottom = if (Build.VERSION.SDK_INT >= 30) {
            insets.getInsets(WindowInsets.Type.navigationBars()).bottom
        } else 0
        if (bottom != bottomInset) {
            bottomInset = bottom
            requestLayout()
        }
        return insets
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        makeBgShader()
        layoutButtons()
    }

    private fun layoutButtons() {
        btns.clear()
        val w = width.toFloat()
        if (w == 0f) return

        // toolbar
        val tools = listOf(
            Action.CLOSE to Icon.CLOSE, Action.SELECT_ALL to Icon.SELECT_ALL,
            Action.COPY to Icon.COPY, Action.CUT to Icon.CUT,
            Action.LEFT to Icon.LEFT, Action.RIGHT to Icon.RIGHT,
            Action.PASTE to Icon.PASTE,
        )
        val cell = (w - 2 * pad) / tools.size
        val s = toolH - dp(8f)
        tools.forEachIndexed { i, (a, ic) ->
            val cx = pad + cell * i + cell / 2
            btns += Btn(RectF(cx - s / 2, dp(4f), cx + s / 2, dp(4f) + s), a, Look.TOOL, icon = ic)
        }

        // bar (settings / emoji / globe / language)
        val barTop = toolH
        val bs = dp(42f)
        val by = barTop + (barH - bs) / 2
        btns += Btn(RectF(dp(12f), by, dp(12f) + bs, by + bs), Action.SETTINGS, Look.PLAIN, icon = Icon.GEAR)
        btns += Btn(RectF(dp(66f), by, dp(66f) + bs, by + bs), Action.EMOJI, Look.PLAIN, icon = Icon.EMOJI)
        val faW = dp(48f)
        val faH = dp(40f)
        val faY = barTop + (barH - faH) / 2
        val faRight = w - dp(10f)
        btns += Btn(RectF(faRight - faW, faY, faRight, faY + faH), Action.LANG_FA, Look.PLAIN, text = "فا")
        val enRight = faRight - faW - dp(6f)
        btns += Btn(RectF(enRight - faW, faY, enRight, faY + faH), Action.LANG_EN, Look.PLAIN, text = "En")
        val gRight = enRight - faW - dp(8f)
        btns += Btn(RectF(gRight - bs, by, gRight, by + bs), Action.GLOBE, Look.PLAIN, icon = Icon.GLOBE)

        // key grid
        val top = barTop + barH + dp(4f)
        val mid = (w - 2 * pad - 2 * sideCol - 4 * gap) / 3
        val c0 = pad
        val c1 = c0 + sideCol + gap
        val c2 = c1 + mid + gap
        val c3 = c2 + mid + gap
        val c4 = c3 + mid + gap
        fun ry(i: Int) = top + i * (rowH + gap)

        stripRect = RectF(c0, top, c0 + sideCol, ry(3) + rowH)
        val symbols = listOf(".", "+", "×", "/", "-", ",", ":", "@")
        val sh = stripRect.height() / symbols.size
        symbols.forEachIndexed { i, ch ->
            btns += Btn(RectF(c0, top + i * sh, c0 + sideCol, top + (i + 1) * sh), Action.TEXT, Look.STRIP, text = ch)
        }

        val cols = floatArrayOf(c1, c2, c3)
        val digits = listOf("123", "456", "789")
        digits.forEachIndexed { row, line ->
            line.forEachIndexed { col, d ->
                val x = cols[col]
                btns += Btn(RectF(x, ry(row), x + mid, ry(row) + rowH), Action.TEXT, Look.BLACK, text = d.toString(), digit = true)
            }
        }
        fun side(row: Int) = RectF(c4, ry(row), c4 + sideCol, ry(row) + rowH)
        btns += Btn(side(0), Action.BACK, Look.GOLD, icon = Icon.BACK)
        btns += Btn(side(1), Action.TOGGLE_DIGITS, Look.GOLD)
        btns += Btn(side(2), Action.SPACE, Look.GOLD, icon = Icon.SPACE)
        btns += Btn(side(3), Action.ENTER, Look.GOLD, icon = Icon.ENTER)

        btns += Btn(RectF(c1, ry(3), c1 + mid, ry(3) + rowH), Action.LETTERS, Look.GOLD, icon = Icon.LETTERS)
        btns += Btn(RectF(c2, ry(3), c2 + mid, ry(3) + rowH), Action.TEXT, Look.BLACK, text = "0", digit = true)
        btns += Btn(RectF(c3, ry(3), c3 + mid, ry(3) + rowH), Action.SYMBOLS, Look.GOLD, text = "@?!")
    }

    private fun digitText(d: String): String =
        if (persianDigits) "۰۱۲۳۴۵۶۷۸۹"[d[0] - '0'].toString() else d

    // ---------------------------------------------------------------- drawing

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()

        // background (the toolbar strip and the pad share the theme's)
        fill.shader = bgShader
        fill.color = theme.background
        canvas.drawRect(0f, 0f, w, h, fill)
        fill.shader = null
        fill.color = theme.hint
        canvas.drawRect(0f, toolH - dp(1f), w, toolH, fill)

        // symbol strip background
        drawFnKey(canvas, stripRect, pressed = false)
        val stripBtns = btns.filter { it.look == Look.STRIP }
        stroke.color = if (theme.border != 0) theme.border else theme.hint
        stroke.strokeWidth = dp(1f)
        stripBtns.dropLast(1).forEach {
            canvas.drawLine(it.rect.left + dp(4f), it.rect.bottom, it.rect.right - dp(4f), it.rect.bottom, stroke)
        }

        for (b in btns) drawBtn(canvas, b)
    }

    private fun drawBtn(canvas: Canvas, b: Btn) {
        val pressed = b === active
        val r = b.rect
        when (b.look) {
            Look.TOOL -> {
                if (pressed) {
                    fill.color = theme.pressed
                    canvas.drawRoundRect(r, radius, radius, fill)
                }
                if (b.icon == Icon.CLOSE) {
                    stroke.color = barHint
                    stroke.strokeWidth = dp(1f)
                    canvas.drawCircle(r.centerX(), r.centerY(), r.width() / 2 - dp(2f), stroke)
                }
                drawIcon(canvas, b.icon!!, r, dp(26f), barHint)
            }

            Look.PLAIN -> {
                val selected = (b.action == Action.LANG_FA && lang == Lang.FA) ||
                    (b.action == Action.LANG_EN && lang == Lang.EN)
                if (selected) drawFnKey(canvas, r, pressed)
                else if (pressed) {
                    fill.color = theme.pressed
                    canvas.drawRoundRect(r, radius, radius, fill)
                }
                if (b.icon != null) drawIcon(canvas, b.icon, r, dp(28f), barInk)
                if (b.text != null) drawText(canvas, b.text, r, if (b.action == Action.LANG_FA) 22f else 24f, if (selected) ink else barInk)
            }

            Look.GOLD -> {
                if (b.action == Action.TOGGLE_DIGITS && persianDigits) {
                    drawThemedKey(canvas, r, theme.primary, pressed)
                    drawText(canvas, "۱۲۳۴", r, 17f, onPrimary)
                    return
                }
                drawFnKey(canvas, r, pressed)
                when {
                    b.action == Action.TOGGLE_DIGITS ->
                        drawText(canvas, if (persianDigits) "۱۲۳۴" else "1234", r, 17f, ink)
                    b.icon != null -> drawIcon(canvas, b.icon, r, dp(32f), ink)
                    b.text != null -> drawText(canvas, b.text, r, 20f, ink)
                }
            }

            Look.BLACK -> {
                drawDigitKey(canvas, r, pressed)
                drawText(canvas, digitText(b.text!!), r, 30f, ink)
            }

            Look.STRIP -> {
                if (pressed) {
                    fill.color = theme.pressed
                    canvas.drawRect(r, fill)
                }
                drawText(canvas, b.text!!, r, 17f, ink)
            }
        }
    }

    /** Readable text color on top of the theme's primary color. */
    private val onPrimary: Int
        get() {
            val c = theme.primary
            val lum = (0.299 * android.graphics.Color.red(c) +
                0.587 * android.graphics.Color.green(c) +
                0.114 * android.graphics.Color.blue(c)) / 255.0
            return if (lum < 0.55) 0xFFFFFFFF.toInt() else 0xFF141416.toInt()
        }

    /** A function key in the theme's colors (was the gold gradient). */
    private fun drawFnKey(canvas: Canvas, r: RectF, pressed: Boolean) =
        drawThemedKey(canvas, r, theme.fnKey, pressed)

    /** A digit key in the theme's colors (was the black gradient). */
    private fun drawDigitKey(canvas: Canvas, r: RectF, pressed: Boolean) =
        drawThemedKey(canvas, r, theme.key, pressed)

    private fun drawThemedKey(canvas: Canvas, r: RectF, color: Int, pressed: Boolean) {
        if (theme.shadowDp > 0f) {
            fill.color = theme.shadow
            tmp.set(r.left, r.top + dp(theme.shadowDp), r.right, r.bottom + dp(theme.shadowDp))
            canvas.drawRoundRect(tmp, radius, radius, fill)
        }
        fill.color = color
        canvas.drawRoundRect(r, radius, radius, fill)
        if (theme.border != 0) {
            stroke.color = theme.border
            stroke.strokeWidth = dp(1f)
            canvas.drawRoundRect(r, radius, radius, stroke)
        }
        if (pressed) {
            fill.color = theme.pressed
            canvas.drawRoundRect(r, radius, radius, fill)
        }
    }

    private fun drawText(canvas: Canvas, s: String, r: RectF, sizeSp: Float, color: Int) {
        text.typeface = typeface
        text.color = color
        text.textSize = sp(sizeSp)
        val fm = text.fontMetrics
        canvas.drawText(s, r.centerX(), r.centerY() - (fm.ascent + fm.descent) / 2, text)
    }

    // ---------------------------------------------------------------- icons (24-unit box)

    private fun drawIcon(canvas: Canvas, ic: Icon, r: RectF, size: Float, color: Int) {
        canvas.save()
        canvas.translate(r.centerX() - size / 2, r.centerY() - size / 2)
        canvas.scale(size / 24f, size / 24f)
        icon.color = color
        icon.style = Paint.Style.STROKE
        icon.strokeWidth = 1.6f
        val p = Path()
        when (ic) {
            Icon.CLOSE -> { p.moveTo(7f, 7f); p.lineTo(17f, 17f); p.moveTo(17f, 7f); p.lineTo(7f, 17f) }
            Icon.SELECT_ALL -> {
                p.addRoundRect(RectF(5f, 6f, 19f, 18f), 1.5f, 1.5f, Path.Direction.CW)
                for ((x, y) in listOf(2f to 4f, 2f to 17f, 22f to 4f, 22f to 17f)) { p.moveTo(x, y); p.lineTo(x, y + 3f) }
                for ((x, y) in listOf(4f to 2f, 17f to 2f, 4f to 22f, 17f to 22f)) { p.moveTo(x, y); p.lineTo(x + 3f, y) }
            }
            Icon.COPY -> {
                p.addRoundRect(RectF(3f, 8f, 16f, 20f), 1.5f, 1.5f, Path.Direction.CW)
                p.moveTo(7f, 8f); p.lineTo(7f, 4f); p.lineTo(21f, 4f); p.lineTo(21f, 16f); p.lineTo(16f, 16f)
            }
            Icon.CUT -> {
                p.addCircle(7f, 18f, 3f, Path.Direction.CW)
                p.addCircle(17f, 18f, 3f, Path.Direction.CW)
                p.moveTo(9f, 16f); p.lineTo(18f, 3f); p.moveTo(15f, 16f); p.lineTo(6f, 3f)
            }
            Icon.LEFT -> { p.moveTo(15f, 4f); p.lineTo(7f, 12f); p.lineTo(15f, 20f) }
            Icon.RIGHT -> { p.moveTo(9f, 4f); p.lineTo(17f, 12f); p.lineTo(9f, 20f) }
            Icon.PASTE -> {
                p.addRoundRect(RectF(5f, 4f, 19f, 22f), 2f, 2f, Path.Direction.CW)
                p.addRect(RectF(9f, 2f, 15f, 6f), Path.Direction.CW)
                p.moveTo(9f, 12f); p.lineTo(15f, 12f); p.moveTo(9f, 16f); p.lineTo(13f, 16f)
            }
            Icon.GEAR -> {
                icon.strokeWidth = 2f
                p.addCircle(12f, 12f, 6.5f, Path.Direction.CW)
                p.addCircle(12f, 12f, 2.6f, Path.Direction.CW)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    p.moveTo(12f + 6.5f * Math.cos(a).toFloat(), 12f + 6.5f * Math.sin(a).toFloat())
                    p.lineTo(12f + 10f * Math.cos(a).toFloat(), 12f + 10f * Math.sin(a).toFloat())
                }
            }
            Icon.EMOJI -> {
                icon.strokeWidth = 1.8f
                p.addCircle(12f, 12f, 9.5f, Path.Direction.CW)
                p.moveTo(7.5f, 13.5f); p.quadTo(12f, 19f, 16.5f, 13.5f); p.close()
                p.moveTo(8f, 9.5f); p.lineTo(10f, 9.5f); p.moveTo(14f, 9.5f); p.lineTo(16f, 9.5f)
            }
            Icon.GLOBE -> {
                p.addCircle(12f, 12f, 9.5f, Path.Direction.CW)
                p.addOval(RectF(8f, 2.5f, 16f, 21.5f), Path.Direction.CW)
                p.moveTo(2.5f, 12f); p.lineTo(21.5f, 12f)
                p.moveTo(4.5f, 7f); p.lineTo(19.5f, 7f); p.moveTo(4.5f, 17f); p.lineTo(19.5f, 17f)
            }
            Icon.BACK -> {
                icon.style = Paint.Style.FILL
                p.moveTo(8.5f, 5f); p.lineTo(21.5f, 5f); p.lineTo(21.5f, 19f); p.lineTo(8.5f, 19f); p.lineTo(2.5f, 12f); p.close()
                canvas.drawPath(p, icon)
                icon.style = Paint.Style.STROKE
                icon.color = theme.fnKey
                icon.strokeWidth = 1.8f
                p.reset()
                p.moveTo(11.5f, 9.5f); p.lineTo(16.5f, 14.5f); p.moveTo(16.5f, 9.5f); p.lineTo(11.5f, 14.5f)
            }
            Icon.SPACE -> {
                icon.strokeWidth = 2.2f
                p.moveTo(4f, 9f); p.lineTo(4f, 15f); p.lineTo(20f, 15f); p.lineTo(20f, 9f)
            }
            Icon.LETTERS -> {
                icon.style = Paint.Style.FILL
                p.moveTo(10f, 5f); p.lineTo(3f, 11.5f); p.lineTo(10f, 18f); p.lineTo(10f, 14f)
                p.cubicTo(15f, 14f, 18.5f, 15.5f, 21f, 19f)
                p.cubicTo(20f, 13.5f, 16.5f, 9f, 10f, 8f); p.close()
            }
            Icon.ENTER -> {
                icon.style = Paint.Style.FILL
                p.moveTo(18f, 5f); p.lineTo(21f, 5f); p.lineTo(21f, 14f); p.lineTo(9f, 14f)
                p.lineTo(9f, 18f); p.lineTo(2f, 12.5f); p.lineTo(9f, 7f); p.lineTo(9f, 11f); p.lineTo(18f, 11f); p.close()
            }
        }
        canvas.drawPath(p, icon)
        canvas.restore()
    }

    // ---------------------------------------------------------------- touch

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> press(e.x, e.y)
            MotionEvent.ACTION_POINTER_DOWN -> {
                release(true)
                press(e.getX(e.actionIndex), e.getY(e.actionIndex))
            }
            MotionEvent.ACTION_UP -> release(true)
            MotionEvent.ACTION_CANCEL -> release(false)
        }
        return true
    }

    private fun press(x: Float, y: Float) {
        val b = btns.lastOrNull { it.rect.contains(x, y) } ?: return
        active = b
        consumed = false
        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (b.action == Action.BACK) {
            listener?.onNumpad(Action.BACK, null)
            consumed = true
            handler.postDelayed(repeatDelete, 380)
        }
        if (b.action == Action.TOGGLE_DIGITS) {
            // fire on press, not release: the pad flips the very moment
            // the button is touched (Ali: it switched the typing but
            // the screen never showed the change)
            persianDigits = !persianDigits
            listener?.onNumpad(Action.TOGGLE_DIGITS, null)
            consumed = true
        }
        invalidate()
    }

    private fun release(commit: Boolean) {
        handler.removeCallbacks(repeatDelete)
        val b = active
        active = null
        if (commit && b != null && !consumed) {
            val t = when {
                b.digit -> digitText(b.text!!)
                b.action == Action.TEXT -> b.text
                else -> null
            }
            listener?.onNumpad(b.action, t)
        }
        consumed = false
        invalidate()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
    }

    private fun dp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun sp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
}
