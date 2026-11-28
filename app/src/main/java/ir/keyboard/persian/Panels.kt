package ir.keyboard.persian

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View

enum class ToolbarAction { EMOJI, CLIPBOARD, SETTINGS, CURSOR_LEFT, CURSOR_RIGHT }

/** Fixed toolbar strip shown above the keys: clipboard, emoji, cursor arrows, settings. */
@SuppressLint("ViewConstructor")
class ToolbarView(context: Context, private val theme: KbTheme) : View(context) {

    var onAction: ((ToolbarAction) -> Unit)? = null

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private data class Btn(val action: ToolbarAction, val glyph: String)

    private val buttons = listOf(
        Btn(ToolbarAction.CLIPBOARD, "\uD83D\uDCCB"),   // 📋
        Btn(ToolbarAction.EMOJI, "\uD83D\uDE0A"),       // 😊
        Btn(ToolbarAction.CURSOR_LEFT, "‹"),
        Btn(ToolbarAction.CURSOR_RIGHT, "›"),
        Btn(ToolbarAction.SETTINGS, "⚙"),
    )

    private fun dp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun sp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(46f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(theme.background)
        val n = buttons.size
        val w = width / n.toFloat()
        paint.color = theme.text
        for ((i, b) in buttons.withIndex()) {
            paint.textSize = sp(if (b.glyph.length > 1) 21f else 26f)
            val fm = paint.fontMetrics
            val baseline = height / 2f - (fm.ascent + fm.descent) / 2
            canvas.drawText(b.glyph, w * (i + 0.5f), baseline, paint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            val n = buttons.size
            val idx = (e.x / (width / n.toFloat())).toInt().coerceIn(0, n - 1)
            onAction?.invoke(buttons[idx].action)
        }
        return true
    }
}

enum class PanelMode { EMOJI, CLIPBOARD }

/** Full-area panel replacing the keys: emoji pages or clipboard items. */
@SuppressLint("ViewConstructor")
class PanelView(context: Context, private val theme: KbTheme) : View(context) {

    var mode: PanelMode = PanelMode.EMOJI
    var onBack: (() -> Unit)? = null
    var onEmoji: ((String) -> Unit)? = null
    var onClipItem: ((String) -> Unit)? = null
    var onClearHistory: (() -> Unit)? = null

    var clipItems: List<String> = emptyList()

    private var page = 0

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tmpRect = RectF()

    private fun dp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private fun sp(v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    fun showMode(m: PanelMode) {
        mode = m
        page = 0
        requestLayout()
        invalidate()
    }

    private fun panelHeight(): Int {
        // roughly the keyboard's height so the input window does not jump
        val rows = if (mode == PanelMode.EMOJI) 5 else 6
        return (dp(52f) + rows * dp(52f)).toInt()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), panelHeight())
    }

    private val headerH get() = dp(52f)

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(theme.background)
        drawHeader(canvas)
        if (mode == PanelMode.EMOJI) drawEmoji(canvas) else drawClipboard(canvas)
    }

    private fun drawHeader(canvas: Canvas) {
        // back button (right side in RTL thinking: drawn left, a keyboard glyph + label)
        paint.color = theme.text
        paint.typeface = Typeface.DEFAULT
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = sp(15f)
        val title = if (mode == PanelMode.EMOJI) "ایموجی" else "کلیپ‌بورد"
        val fm = paint.fontMetrics
        val baseline = headerH / 2 - (fm.ascent + fm.descent) / 2
        canvas.drawText("⌨ بازگشت", dp(14f), baseline, paint)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = sp(16f)
        canvas.drawText(title, width / 2f, baseline, paint)
        if (mode == PanelMode.CLIPBOARD && clipItems.isNotEmpty()) {
            paint.textAlign = Paint.Align.RIGHT
            paint.textSize = sp(14f)
            paint.color = theme.hint
            canvas.drawText("پاک‌کردن همه", width - dp(14f), baseline, paint)
            paint.textAlign = Paint.Align.CENTER
        }
        // divider
        bgPaint.color = theme.fnKey
        canvas.drawRect(0f, headerH - dp(1f), width.toFloat(), headerH, bgPaint)
    }

    // ------------------------------------------------------------ emoji

    private val emojiCols = 8
    private val emojiRows = 5

    private fun emojiPageItems(): List<String> {
        val all = EMOJIS
        val per = emojiCols * emojiRows
        val start = page * per
        if (start >= all.size) return emptyList()
        return all.subList(start, minOf(start + per, all.size))
    }

    private fun emojiPages(): Int {
        val per = emojiCols * emojiRows
        return (EMOJIS.size + per - 1) / per
    }

    private fun drawEmoji(canvas: Canvas) {
        paint.textAlign = Paint.Align.CENTER
        val items = emojiPageItems()
        val cellW = width / emojiCols.toFloat()
        val cellH = dp(52f)
        paint.typeface = Typeface.DEFAULT
        paint.color = theme.text
        paint.textSize = sp(27f)
        val fm = paint.fontMetrics
        for ((i, em) in items.withIndex()) {
            val col = i % emojiCols
            val row = i / emojiCols
            val cx = cellW * (col + 0.5f)
            val cy = headerH + cellH * (row + 0.5f)
            canvas.drawText(em, cx, cy - (fm.ascent + fm.descent) / 2, paint)
        }
        // page arrows at the bottom corners
        paint.textSize = sp(22f)
        paint.color = theme.hint
        val y = headerH + cellH * emojiRows + dp(26f)
        if (page > 0) canvas.drawText("‹ قبلی", dp(52f), y, paint)
        if (page < emojiPages() - 1) {
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText("بعدی ›", width - dp(52f), y, paint)
            paint.textAlign = Paint.Align.CENTER
        }
    }

    // ------------------------------------------------------------ clipboard

    private fun drawClipboard(canvas: Canvas) {
        if (clipItems.isEmpty()) {
            paint.textAlign = Paint.Align.CENTER
            paint.color = theme.hint
            paint.typeface = Typeface.DEFAULT
            paint.textSize = sp(15f)
            canvas.drawText("کلیپ‌بورد خالی است", width / 2f, headerH + dp(60f), paint)
            return
        }
        val rowH = dp(52f)
        val maxRows = 6
        paint.textAlign = Paint.Align.RIGHT
        for ((i, item) in clipItems.withIndex()) {
            if (i >= maxRows) break
            val top = headerH + rowH * i
            if (i % 2 == 0) {
                bgPaint.color = theme.key
                canvas.drawRect(0f, top, width.toFloat(), top + rowH, bgPaint)
            }
            paint.color = theme.text
            paint.typeface = Typeface.DEFAULT
            paint.textSize = sp(15f)
            val oneLine = item.replace('\n', ' ').let {
                if (it.length > 60) it.substring(0, 60) + "…" else it
            }
            val fm = paint.fontMetrics
            canvas.drawText(oneLine, width - dp(14f), top + rowH / 2 - (fm.ascent + fm.descent) / 2, paint)
        }
        paint.textAlign = Paint.Align.CENTER
    }

    // ------------------------------------------------------------ touch

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked != MotionEvent.ACTION_UP) return true
        val x = e.x
        val y = e.y
        if (y < headerH) {
            if (x < width * 0.4f) {
                onBack?.invoke()
            } else if (mode == PanelMode.CLIPBOARD && x > width * 0.7f && clipItems.isNotEmpty()) {
                onClearHistory?.invoke()
            }
            return true
        }
        if (mode == PanelMode.EMOJI) {
            val cellW = width / emojiCols.toFloat()
            val cellH = dp(52f)
            val pagerY = headerH + cellH * emojiRows
            if (y > pagerY) {
                if (x < width / 2 && page > 0) page--
                else if (x >= width / 2 && page < emojiPages() - 1) page++
                invalidate()
                return true
            }
            val col = (x / cellW).toInt()
            val row = ((y - headerH) / cellH).toInt()
            val idx = row * emojiCols + col
            val items = emojiPageItems()
            if (idx in items.indices) onEmoji?.invoke(items[idx])
        } else {
            val rowH = dp(52f)
            val idx = ((y - headerH) / rowH).toInt()
            if (idx in clipItems.indices && idx < 6) onClipItem?.invoke(clipItems[idx])
        }
        return true
    }

    companion object {
        val EMOJIS: List<String> = listOf(
            "😀", "😁", "😂", "🤣", "😊", "😍", "😘", "😎",
            "😉", "😋", "😜", "🤪", "😇", "🙂", "😴", "😷",
            "🤔", "🤨", "😐", "🙄", "😏", "😌", "😔", "😢",
            "😭", "😱", "😳", "🥺", "😤", "😡", "🤯", "🥳",
            "😈", "💀", "💩", "🤡", "👻", "👽", "🤖", "🎃",
            "👍", "👎", "👌", "✌️", "🤞", "🙏", "👏", "🙌",
            "💪", "🖐️", "👋", "🤝", "✊", "👊", "🫶", "❤️",
            "🧡", "💛", "💚", "💙", "💜", "🖤", "🤍", "💔",
            "💯", "🔥", "✨", "⭐", "🌟", "⚡", "💥", "🎉",
            "🎊", "🎁", "🎂", "🍰", "☕", "🍕", "🍔", "🍟",
            "🌹", "🌸", "🌺", "🌻", "🍀", "🌙", "☀️", "🌈",
            "⚽", "🏀", "🎮", "🎧", "🎵", "🎸", "🚗", "✈️",
            "🏠", "💰", "💎", "📱", "💻", "⌚", "📚", "✏️",
            "✅", "❌", "❓", "❗", "💤", "👀", "🫡", "🤷",
        )
    }
}
