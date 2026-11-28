package ir.keyboard.persian

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import kotlin.math.min

enum class PanelMode { EMOJI, CLIPBOARD }

/** The toolbar strip shown above the keyboard: clipboard, emoji, cursor keys, settings. */
class ToolbarView(context: Context, private val theme: KbTheme) : View(context) {

    var onClipboard: (() -> Unit)? = null
    var onEmoji: (() -> Unit)? = null
    var onCursorLeft: (() -> Unit)? = null
    var onCursorRight: (() -> Unit)? = null
    var onSettings: (() -> Unit)? = null

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    // five equal slots: clipboard, emoji, cursor-left, cursor-right, settings
    private val labels = listOf("📋", "😊", "‹", "›", "⚙")

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(46f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.bg)
        val slot = width / labels.size.toFloat()
        paint.color = theme.hint
        labels.forEachIndexed { i, label ->
            paint.textSize = if (i >= 2 && i <= 3) dp(30f) else dp(21f)
            val baseline = height / 2f - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(label, slot * i + slot / 2f, baseline, paint)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            val slot = width / labels.size.toFloat()
            when ((e.x / slot).toInt().coerceIn(0, labels.size - 1)) {
                0 -> onClipboard?.invoke()
                1 -> onEmoji?.invoke()
                2 -> onCursorLeft?.invoke()
                3 -> onCursorRight?.invoke()
                4 -> onSettings?.invoke()
            }
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

private sealed class ClipRow {
    data class Label(val text: String) : ClipRow()
    data class Item(val text: String, val pinned: Boolean) : ClipRow()
}

/**
 * Full-width panel replacing the keyboard: emoji (categorized, with a recents tab)
 * or clipboard (pinned section + history, long-press an item to pin/delete it).
 */
class PanelView(context: Context, private val theme: KbTheme) : View(context) {

    var mode: PanelMode = PanelMode.EMOJI
        private set

    var onBack: (() -> Unit)? = null
    var onEmoji: ((String) -> Unit)? = null
    var onPasteClip: ((String) -> Unit)? = null
    var onClearHistory: (() -> Unit)? = null
    var onPinToggle: ((String) -> Unit)? = null
    var onDeleteClip: ((String) -> Unit)? = null

    var clipItems: List<String> = emptyList()
    var clipPinned: List<String> = emptyList()
    var emojiRecents: List<String> = emptyList()

    private var tab = 0 // 0 = recents, 1.. = EmojiData.CATEGORIES
    private var page = 0
    private var clipPage = 0

    // clipboard action mode (after long-press on an item)
    private var actionItem: String? = null
    private var actionPinned = false

    private val handler = Handler(Looper.getMainLooper())
    private var pendingItem: ClipRow.Item? = null
    private val longPress = Runnable {
        val item = pendingItem ?: return@Runnable
        actionItem = item.text
        actionPinned = item.pinned
        invalidate()
    }

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    private val headerH get() = dp(52f)
    private val pagerH get() = dp(30f)
    private val tabsH get() = dp(46f)
    private val cellH get() = dp(50f)
    private val clipRowH get() = dp(48f)
    private val clipRowsPerPage = 6

    fun showMode(m: PanelMode) {
        mode = m
        page = 0
        clipPage = 0
        actionItem = null
        requestLayout()
        invalidate()
    }

    fun refreshData() {
        val pc = pageCount()
        if (page >= pc) page = (pc - 1).coerceAtLeast(0)
        val cc = clipPageCount()
        if (clipPage >= cc) clipPage = (cc - 1).coerceAtLeast(0)
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = when (mode) {
            PanelMode.EMOJI -> headerH + cellH * 5 + pagerH + tabsH
            PanelMode.CLIPBOARD -> headerH + clipRowH * clipRowsPerPage + pagerH
        }
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h.toInt())
    }

    // ------------------------------------------------------------- emoji data

    private fun currentEmojis(): List<String> =
        if (tab == 0) emojiRecents else EmojiData.CATEGORIES[tab - 1].emojis

    private fun pageCount(): Int {
        val n = currentEmojis().size
        return maxOf(1, (n + 39) / 40)
    }

    private fun tabTitle(): String =
        if (tab == 0) "اخیرها" else EmojiData.CATEGORIES[tab - 1].title

    // ------------------------------------------------------------- clipboard data

    private fun clipRows(): List<ClipRow> {
        val rows = mutableListOf<ClipRow>()
        if (clipPinned.isNotEmpty()) {
            rows += ClipRow.Label("📌 سنجاق‌شده")
            clipPinned.forEach { rows += ClipRow.Item(it, true) }
        }
        val hist = clipItems.filter { it !in clipPinned }
        if (hist.isNotEmpty()) {
            rows += ClipRow.Label("تاریخچه")
            hist.forEach { rows += ClipRow.Item(it, false) }
        }
        return rows
    }

    private fun clipPageCount(): Int {
        val n = clipRows().size
        return maxOf(1, (n + clipRowsPerPage - 1) / clipRowsPerPage)
    }

    // ------------------------------------------------------------- drawing

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.bg)
        when (mode) {
            PanelMode.EMOJI -> drawEmoji(canvas)
            PanelMode.CLIPBOARD -> drawClipboard(canvas)
        }
    }

    private fun drawHeaderBackTitle(canvas: Canvas, title: String) {
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = dp(15f)
        paint.color = theme.primary
        canvas.drawText("⌨ بازگشت", dp(14f), headerH / 2f + dp(5f), paint)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(16f)
        paint.color = theme.label
        canvas.drawText(title, width / 2f, headerH / 2f + dp(5f), paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawPager(canvas: Canvas, top: Float, page: Int, count: Int) {
        paint.color = theme.hint
        paint.textSize = dp(22f)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("‹", dp(30f), top + pagerH / 2f + dp(7f), paint)
        canvas.drawText("›", width - dp(30f), top + pagerH / 2f + dp(7f), paint)
        paint.textSize = dp(12f)
        canvas.drawText("${page + 1} / $count", width / 2f, top + pagerH / 2f + dp(4f), paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawEmoji(canvas: Canvas) {
        drawHeaderBackTitle(canvas, tabTitle())
        val emojis = currentEmojis()
        if (emojis.isEmpty()) {
            paint.textAlign = Paint.Align.CENTER
            paint.color = theme.hint
            paint.textSize = dp(15f)
            canvas.drawText("هنوز ایموجی‌ای استفاده نکردی", width / 2f, headerH + cellH * 2.5f, paint)
            paint.textAlign = Paint.Align.LEFT
        } else {
            val cols = 8
            val cellW = width / cols.toFloat()
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = dp(29f)
            val start = page * 40
            for (i in 0 until 40) {
                val idx = start + i
                if (idx >= emojis.size) break
                val r = i / cols
                val c = i % cols
                val cx = cellW * c + cellW / 2f
                val cy = headerH + cellH * r + cellH / 2f
                val baseline = cy - (paint.descent() + paint.ascent()) / 2f
                canvas.drawText(emojis[idx], cx, baseline, paint)
            }
            paint.textAlign = Paint.Align.LEFT
        }
        val pagerTop = headerH + cellH * 5
        drawPager(canvas, pagerTop, page, pageCount())
        // category tabs
        val tabsTop = pagerTop + pagerH
        val n = EmojiData.CATEGORIES.size + 1
        val tabW = width / n.toFloat()
        paint.textAlign = Paint.Align.CENTER
        for (t in 0 until n) {
            val glyph = if (t == 0) "🕘" else EmojiData.CATEGORIES[t - 1].tabGlyph
            if (t == tab) {
                paint.color = theme.keyBg
                rect.set(tabW * t + dp(4f), tabsTop + dp(4f), tabW * (t + 1) - dp(4f), tabsTop + tabsH - dp(4f))
                canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
            }
            paint.color = theme.label
            paint.textSize = dp(21f)
            val baseline = tabsTop + tabsH / 2f - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(glyph, tabW * t + tabW / 2f, baseline, paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawClipboard(canvas: Canvas) {
        val acting = actionItem
        if (acting != null) {
            drawActionHeader(canvas)
        } else {
            drawHeaderBackTitle(canvas, "کلیپ‌بورد")
            paint.textAlign = Paint.Align.RIGHT
            paint.textSize = dp(13f)
            paint.color = theme.hint
            canvas.drawText("پاک‌کردن تاریخچه", width - dp(14f), headerH / 2f + dp(5f), paint)
            paint.textAlign = Paint.Align.LEFT
        }
        val rows = clipRows()
        if (rows.isEmpty()) {
            paint.textAlign = Paint.Align.CENTER
            paint.color = theme.hint
            paint.textSize = dp(15f)
            canvas.drawText("چیزی کپی نشده", width / 2f, headerH + clipRowH * 3, paint)
            paint.textAlign = Paint.Align.LEFT
            return
        }
        val start = clipPage * clipRowsPerPage
        for (i in 0 until clipRowsPerPage) {
            val idx = start + i
            if (idx >= rows.size) break
            val top = headerH + clipRowH * i
            when (val row = rows[idx]) {
                is ClipRow.Label -> {
                    paint.textAlign = Paint.Align.RIGHT
                    paint.color = theme.hint
                    paint.textSize = dp(13f)
                    canvas.drawText(row.text, width - dp(16f), top + clipRowH / 2f + dp(4f), paint)
                    paint.textAlign = Paint.Align.LEFT
                }
                is ClipRow.Item -> {
                    paint.color = theme.keyBg
                    rect.set(dp(8f), top + dp(4f), width - dp(8f), top + clipRowH - dp(4f))
                    canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
                    paint.color = theme.label
                    paint.textSize = dp(15f)
                    paint.textAlign = Paint.Align.RIGHT
                    val prefix = if (row.pinned) "📌 " else ""
                    val maxW = width - dp(36f)
                    var text = prefix + row.text.replace("\n", " ")
                    while (text.length > 1 && paint.measureText(text) > maxW) {
                        text = text.dropLast(1)
                    }
                    if (text.length < prefix.length + row.text.length) text += "…"
                    canvas.drawText(text, width - dp(18f), top + clipRowH / 2f + dp(5f), paint)
                    paint.textAlign = Paint.Align.LEFT
                }
            }
        }
        drawPager(canvas, headerH + clipRowH * clipRowsPerPage, clipPage, clipPageCount())
    }

    private fun drawActionHeader(canvas: Canvas) {
        // three pills: pin/unpin, delete, cancel
        val labels = listOf(
            if (actionPinned) "📌 برداشتن سنجاق" else "📌 سنجاق‌کردن",
            "🗑 حذف",
            "✖ لغو",
        )
        val w = width / 3f
        paint.textAlign = Paint.Align.CENTER
        labels.forEachIndexed { i, label ->
            paint.color = theme.keyBg
            rect.set(w * i + dp(6f), dp(8f), w * (i + 1) - dp(6f), headerH - dp(8f))
            canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
            paint.color = theme.label
            paint.textSize = dp(13.5f)
            canvas.drawText(label, w * i + w / 2f, headerH / 2f + dp(5f), paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    // ------------------------------------------------------------- touch

    private fun clipItemAt(x: Float, y: Float): ClipRow.Item? {
        if (y < headerH) return null
        val i = ((y - headerH) / clipRowH).toInt()
        if (i < 0 || i >= clipRowsPerPage) return null
        val rows = clipRows()
        val idx = clipPage * clipRowsPerPage + i
        return rows.getOrNull(idx) as? ClipRow.Item
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (mode == PanelMode.CLIPBOARD && actionItem == null) {
                    pendingItem = clipItemAt(e.x, e.y)
                    if (pendingItem != null) handler.postDelayed(longPress, 450)
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (pendingItem != null) {
                    val item = clipItemAt(e.x, e.y)
                    if (item != pendingItem) {
                        handler.removeCallbacks(longPress)
                        pendingItem = null
                    }
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPress)
                pendingItem = null
                return true
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longPress)
                val wasPending = pendingItem
                pendingItem = null
                if (actionItem == null && wasPending != null && clipItemAt(e.x, e.y) == wasPending) {
                    onPasteClip?.invoke(wasPending.text)
                    performClick()
                    return true
                }
                handleTap(e.x, e.y)
                performClick()
                return true
            }
        }
        return true
    }

    private fun handleTap(x: Float, y: Float) {
        // clipboard action-mode header
        if (mode == PanelMode.CLIPBOARD && actionItem != null) {
            if (y < headerH) {
                val item = actionItem ?: return
                when ((x / (width / 3f)).toInt().coerceIn(0, 2)) {
                    0 -> onPinToggle?.invoke(item)
                    1 -> onDeleteClip?.invoke(item)
                    2 -> Unit
                }
                actionItem = null
                invalidate()
            }
            return
        }
        // header: back (left) / clear-history (right, clipboard only)
        if (y < headerH) {
            if (x < dp(150f)) {
                onBack?.invoke()
            } else if (mode == PanelMode.CLIPBOARD && x > width - dp(170f)) {
                onClearHistory?.invoke()
            }
            return
        }
        when (mode) {
            PanelMode.EMOJI -> {
                val pagerTop = headerH + cellH * 5
                val tabsTop = pagerTop + pagerH
                when {
                    y >= tabsTop -> {
                        val n = EmojiData.CATEGORIES.size + 1
                        val t = (x / (width / n.toFloat())).toInt().coerceIn(0, n - 1)
                        if (t != tab) {
                            tab = t
                            page = 0
                            invalidate()
                        }
                    }
                    y >= pagerTop -> {
                        if (x < width / 3f) {
                            if (page > 0) { page--; invalidate() }
                        } else if (x > width * 2f / 3f) {
                            if (page < pageCount() - 1) { page++; invalidate() }
                        }
                    }
                    else -> {
                        val emojis = currentEmojis()
                        if (emojis.isEmpty()) return
                        val cols = 8
                        val cellW = width / cols.toFloat()
                        val c = (x / cellW).toInt().coerceIn(0, cols - 1)
                        val r = ((y - headerH) / cellH).toInt().coerceIn(0, 4)
                        val idx = page * 40 + r * cols + c
                        emojis.getOrNull(idx)?.let { onEmoji?.invoke(it) }
                    }
                }
            }
            PanelMode.CLIPBOARD -> {
                val pagerTop = headerH + clipRowH * clipRowsPerPage
                if (y >= pagerTop) {
                    if (x < width / 3f) {
                        if (clipPage > 0) { clipPage--; invalidate() }
                    } else if (x > width * 2f / 3f) {
                        if (clipPage < clipPageCount() - 1) { clipPage++; invalidate() }
                    }
                }
                // item taps are handled on ACTION_UP via pendingItem
            }
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
