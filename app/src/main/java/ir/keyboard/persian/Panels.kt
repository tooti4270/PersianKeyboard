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

enum class PanelMode { EMOJI, CLIPBOARD, EDIT, CALC, DASHBOARD }

/** Actions of the toolbar strip shown above the keyboard. */
enum class ToolbarAction { CLIPBOARD, EMOJI, EDIT, CALC, COPY, CUT, PASTE, CURSOR_LEFT, CURSOR_RIGHT, SETTINGS }

/** The toolbar strip shown above the keyboard: clipboard, emoji, cursor keys, settings. */
class ToolbarView(context: Context, private val theme: KbTheme) : View(context) {

    var onAction: ((ToolbarAction) -> Unit)? = null

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    var showEdit: Boolean = false
        set(v) { field = v; invalidate() }
    var showCalc: Boolean = false
        set(v) { field = v; invalidate() }

    private fun slots(): List<Pair<String, ToolbarAction>> {
        val list = mutableListOf(
            "📋" to ToolbarAction.CLIPBOARD,
            "😊" to ToolbarAction.EMOJI,
        )
        if (showEdit) list += "✎" to ToolbarAction.EDIT
        if (showCalc) list += "🧮" to ToolbarAction.CALC
        list += "کپی" to ToolbarAction.COPY
        list += "برش" to ToolbarAction.CUT
        list += "پیست" to ToolbarAction.PASTE
        list += "‹" to ToolbarAction.CURSOR_LEFT
        list += "›" to ToolbarAction.CURSOR_RIGHT
        list += "⚙" to ToolbarAction.SETTINGS
        return list
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(46f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.background)
        val slots = slots()
        val slot = width / slots.size.toFloat()
        paint.color = theme.hint
        slots.forEachIndexed { i, (label, action) ->
            paint.textSize = when {
                action == ToolbarAction.CURSOR_LEFT || action == ToolbarAction.CURSOR_RIGHT -> dp(30f)
                label.length > 2 -> dp(11.5f)
                else -> dp(21f)
            }
            val baseline = height / 2f - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(label, slot * i + slot / 2f, baseline, paint)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            val slots = slots()
            val slot = width / slots.size.toFloat()
            val i = (e.x / slot).toInt().coerceIn(0, slots.size - 1)
            onAction?.invoke(slots[i].second)
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

/** Slim bar above the toolbar suggesting the just-copied text for one-tap paste. */
class ChipView(context: Context, private val theme: KbTheme) : View(context) {

    var text: String = ""
        set(v) { field = v; invalidate() }
    var onPaste: (() -> Unit)? = null
    var onDismiss: (() -> Unit)? = null

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(40f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.background)
        paint.color = theme.key
        rect.set(dp(8f), dp(4f), width - dp(8f), height - dp(4f))
        canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
        paint.color = theme.text
        paint.textSize = dp(14f)
        paint.textAlign = Paint.Align.RIGHT
        var t = "📋 چسباندن: " + text.replace("\n", " ")
        val maxW = width - dp(70f)
        while (t.length > 1 && paint.measureText(t) > maxW) t = t.dropLast(1)
        canvas.drawText(t, width - dp(44f), height / 2f + dp(5f), paint)
        paint.textAlign = Paint.Align.CENTER
        paint.color = theme.hint
        paint.textSize = dp(16f)
        canvas.drawText("✕", width - dp(22f), height / 2f + dp(6f), paint)
        paint.textAlign = Paint.Align.LEFT
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            if (e.x > width - dp(44f)) onDismiss?.invoke() else onPaste?.invoke()
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

/** Horizontal strip of tappable items: emoji search results or word suggestions. */
class StripView(context: Context, private val theme: KbTheme) : View(context) {

    var items: List<String> = emptyList()
        set(v) { field = v; invalidate() }
    var hintText: String = ""
        set(v) { field = v; invalidate() }
    var onItem: ((String) -> Unit)? = null
    var onDone: (() -> Unit)? = null

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(42f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.background)
        paint.textAlign = Paint.Align.CENTER
        // "done" cell at the left edge ends search mode
        paint.color = theme.primary
        paint.textSize = dp(14f)
        canvas.drawText("تمام", dp(28f), height / 2f + dp(5f), paint)
        if (items.isEmpty()) {
            paint.color = theme.hint
            paint.textSize = dp(13f)
            canvas.drawText(hintText, width / 2f, height / 2f + dp(5f), paint)
        } else {
            val startX = dp(56f)
            val cellW = (width - startX) / maxOf(1, min(items.size, 8)).toFloat()
            paint.color = theme.text
            items.take(8).forEachIndexed { i, item ->
                paint.textSize = if (item.length > 2) dp(13f) else dp(24f)
                val baseline = height / 2f - (paint.descent() + paint.ascent()) / 2f
                canvas.drawText(item, startX + cellW * i + cellW / 2f, baseline, paint)
            }
        }
        paint.textAlign = Paint.Align.LEFT
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            if (e.x < dp(56f)) {
                onDone?.invoke()
            } else if (items.isNotEmpty()) {
                val startX = dp(56f)
                val cellW = (width - startX) / maxOf(1, min(items.size, 8)).toFloat()
                val i = ((e.x - startX) / cellW).toInt().coerceIn(0, min(items.size, 8) - 1)
                onItem?.invoke(items[i])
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

/** One row of the dashboard panel: a section header or a tappable entry. */
sealed class DashEntry {
    data class Header(val text: String) : DashEntry()
    data class Entry(val label: String, val value: String, val id: Int) : DashEntry()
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
    var onClipItem: ((String) -> Unit)? = null
    var onClearHistory: (() -> Unit)? = null
    var onPinToggle: ((String) -> Unit)? = null
    var onDeleteClip: ((String) -> Unit)? = null

    var clipItems: List<String> = emptyList()
    var clipPinned: List<String> = emptyList()
    var emojiRecents: List<String> = emptyList()

    var showKaomojiTab: Boolean = false
    var showSkinTones: Boolean = false
    var showSearchButton: Boolean = false
    var incognitoNote: Boolean = false
    var onSearch: (() -> Unit)? = null

    var dashEntries: List<DashEntry> = emptyList()
    var onDashEntry: ((Int) -> Unit)? = null
    private var dashPage = 0
    private val dashRowsPerPage = 7

    /** Labels for the text-editing panel buttons; taps report the index. */
    var editButtons: List<String> = emptyList()
    var onEditAction: ((Int) -> Unit)? = null
    var onCalcInsert: ((String) -> Unit)? = null

    private var calcExpr: String = ""
    private var toneBase: String? = null
    private var toneFired = false
    private var downCellEmoji: String? = null
    private val toneRunnable = Runnable {
        val e = downCellEmoji ?: return@Runnable
        if (showSkinTones && e in EmojiData.TONEABLE) {
            toneBase = e
            toneFired = true
            invalidate()
        }
    }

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
        toneBase = null
        dashPage = 0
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
            PanelMode.EDIT -> headerH + ((editButtons.size + 2) / 3) * dp(58f) + dp(10f)
            PanelMode.CALC -> headerH + dp(54f) + dp(54f) * 5
            PanelMode.DASHBOARD -> headerH + clipRowH * dashRowsPerPage + pagerH
        }
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h.toInt())
    }

    // ------------------------------------------------------------- emoji data

    private fun currentEmojis(): List<String> =
        if (tab == 0) emojiRecents else EmojiData.CATEGORIES[tab - 1].emojis

    private val kaomojiTabIndex get() = EmojiData.CATEGORIES.size + 1
    private val isKaomojiTab get() = showKaomojiTab && tab == kaomojiTabIndex
    private val totalTabs get() = EmojiData.CATEGORIES.size + 1 + if (showKaomojiTab) 1 else 0

    private fun pageCount(): Int {
        if (isKaomojiTab) return maxOf(1, (EmojiData.KAOMOJI.size + 9) / 10)
        val n = currentEmojis().size
        return maxOf(1, (n + 39) / 40)
    }

    private fun tabTitle(): String = when {
        isKaomojiTab -> "شکلک متنی"
        tab == 0 -> "اخیرها"
        else -> EmojiData.CATEGORIES[tab - 1].title
    }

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
        canvas.drawColor(theme.background)
        when (mode) {
            PanelMode.EMOJI -> drawEmoji(canvas)
            PanelMode.CLIPBOARD -> drawClipboard(canvas)
            PanelMode.EDIT -> drawEdit(canvas)
            PanelMode.CALC -> drawCalc(canvas)
            PanelMode.DASHBOARD -> drawDashboard(canvas)
        }
    }

    private fun drawHeaderBackTitle(canvas: Canvas, title: String) {
        paint.textAlign = Paint.Align.LEFT
        paint.textSize = dp(15f)
        paint.color = theme.primary
        canvas.drawText("⌨ بازگشت", dp(14f), headerH / 2f + dp(5f), paint)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(16f)
        paint.color = theme.text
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
        val tb = toneBase
        if (tb != null) {
            drawToneBar(canvas, tb)
        } else {
            drawHeaderBackTitle(canvas, tabTitle())
            if (showSearchButton) {
                paint.textAlign = Paint.Align.RIGHT
                paint.textSize = dp(14f)
                paint.color = theme.primary
                canvas.drawText("🔍 جستجو", width - dp(14f), headerH / 2f + dp(5f), paint)
                paint.textAlign = Paint.Align.LEFT
            }
        }
        if (isKaomojiTab) {
            drawKaomojiGrid(canvas)
            drawPager(canvas, headerH + cellH * 5, page, pageCount())
            drawTabs(canvas)
            return
        }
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
        drawTabs(canvas)
    }

    private fun drawTabs(canvas: Canvas) {
        val tabsTop = headerH + cellH * 5 + pagerH
        val n = totalTabs
        val tabW = width / n.toFloat()
        paint.textAlign = Paint.Align.CENTER
        for (t in 0 until n) {
            val glyph = when {
                t == 0 -> "🕘"
                showKaomojiTab && t == kaomojiTabIndex -> "(ツ)"
                else -> EmojiData.CATEGORIES[t - 1].tabGlyph
            }
            if (t == tab) {
                paint.color = theme.key
                rect.set(tabW * t + dp(4f), tabsTop + dp(4f), tabW * (t + 1) - dp(4f), tabsTop + tabsH - dp(4f))
                canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
            }
            paint.color = theme.text
            paint.textSize = if (glyph.length > 2) dp(13f) else dp(21f)
            val baseline = tabsTop + tabsH / 2f - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(glyph, tabW * t + tabW / 2f, baseline, paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawKaomojiGrid(canvas: Canvas) {
        val cols = 2
        val rows = 5
        val cellW = width / cols.toFloat()
        val rowH = cellH
        paint.textAlign = Paint.Align.CENTER
        paint.color = theme.text
        paint.textSize = dp(17f)
        val start = page * 10
        for (i in 0 until 10) {
            val idx = start + i
            if (idx >= EmojiData.KAOMOJI.size) break
            val r = i / cols
            val c = i % cols
            val cx = cellW * c + cellW / 2f
            val cy = headerH + rowH * r + rowH / 2f
            val baseline = cy - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(EmojiData.KAOMOJI[idx], cx, baseline, paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawToneBar(canvas: Canvas, base: String) {
        val variants = EmojiData.TONES.map { tone -> withTone(base, tone) }
        val w = width / variants.size.toFloat()
        paint.textAlign = Paint.Align.CENTER
        variants.forEachIndexed { i, v ->
            paint.color = theme.key
            rect.set(w * i + dp(4f), dp(6f), w * (i + 1) - dp(4f), headerH - dp(6f))
            canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
            paint.color = theme.text
            paint.textSize = dp(24f)
            val baseline = headerH / 2f - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(v, w * i + w / 2f, baseline, paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    private fun withTone(emoji: String, tone: String): String {
        if (tone.isEmpty()) return emoji
        return if (emoji.endsWith("\uFE0F")) {
            emoji.dropLast(1) + tone + "\uFE0F"
        } else {
            emoji + tone
        }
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
            canvas.drawText(if (incognitoNote) "حالت ناشناس فعال است" else "چیزی کپی نشده", width / 2f, headerH + clipRowH * 3, paint)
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
                    paint.color = theme.key
                    rect.set(dp(8f), top + dp(4f), width - dp(8f), top + clipRowH - dp(4f))
                    canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
                    paint.color = theme.text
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
            paint.color = theme.key
            rect.set(w * i + dp(6f), dp(8f), w * (i + 1) - dp(6f), headerH - dp(8f))
            canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
            paint.color = theme.text
            paint.textSize = dp(13.5f)
            canvas.drawText(label, w * i + w / 2f, headerH / 2f + dp(5f), paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    // ------------------------------------------------------------- dashboard

    private fun dashPageCount(): Int = maxOf(1, (dashEntries.size + dashRowsPerPage - 1) / dashRowsPerPage)

    private fun drawDashboard(canvas: Canvas) {
        drawHeaderBackTitle(canvas, "داشبورد")
        val start = dashPage * dashRowsPerPage
        for (i in 0 until dashRowsPerPage) {
            val entry = dashEntries.getOrNull(start + i) ?: break
            val top = headerH + clipRowH * i
            when (entry) {
                is DashEntry.Header -> {
                    paint.textAlign = Paint.Align.RIGHT
                    paint.color = theme.primary
                    paint.textSize = dp(13f)
                    canvas.drawText(entry.text, width - dp(16f), top + clipRowH / 2f + dp(4f), paint)
                    paint.textAlign = Paint.Align.LEFT
                }
                is DashEntry.Entry -> {
                    paint.color = theme.key
                    rect.set(dp(8f), top + dp(4f), width - dp(8f), top + clipRowH - dp(4f))
                    canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
                    paint.color = theme.text
                    paint.textSize = dp(15f)
                    paint.textAlign = Paint.Align.RIGHT
                    canvas.drawText(entry.label, width - dp(18f), top + clipRowH / 2f + dp(5f), paint)
                    if (entry.value.isNotEmpty()) {
                        paint.color = theme.hint
                        paint.textAlign = Paint.Align.LEFT
                        canvas.drawText(entry.value, dp(18f), top + clipRowH / 2f + dp(5f), paint)
                    }
                    paint.textAlign = Paint.Align.LEFT
                }
            }
        }
        drawPager(canvas, headerH + clipRowH * dashRowsPerPage, dashPage, dashPageCount())
    }

    // ------------------------------------------------------------- edit & calc panels

    private fun drawEdit(canvas: Canvas) {
        drawHeaderBackTitle(canvas, "ویرایش متن")
        val cols = 3
        val cellW = width / cols.toFloat()
        val cellH = dp(58f)
        paint.textAlign = Paint.Align.CENTER
        editButtons.forEachIndexed { i, label ->
            val r = i / cols
            val c = i % cols
            paint.color = theme.key
            rect.set(cellW * c + dp(5f), headerH + cellH * r + dp(5f), cellW * (c + 1) - dp(5f), headerH + cellH * (r + 1) - dp(5f))
            canvas.drawRoundRect(rect, dp(12f), dp(12f), paint)
            paint.color = theme.text
            paint.textSize = dp(14.5f)
            val cy = headerH + cellH * r + cellH / 2f
            val baseline = cy - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(label, cellW * c + cellW / 2f, baseline, paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    private val calcRows = listOf(
        listOf("C", "⌫", "÷", "×"),
        listOf("7", "8", "9", "−"),
        listOf("4", "5", "6", "+"),
        listOf("1", "2", "3", "="),
        listOf("0", ".", "درج", ""),
    )

    private fun drawCalc(canvas: Canvas) {
        drawHeaderBackTitle(canvas, "ماشین‌حساب")
        // display
        paint.color = theme.key
        rect.set(dp(8f), headerH + dp(4f), width - dp(8f), headerH + dp(50f))
        canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
        paint.color = theme.text
        paint.textAlign = Paint.Align.RIGHT
        paint.textSize = dp(24f)
        canvas.drawText(if (calcExpr.isEmpty()) "0" else calcExpr, width - dp(20f), headerH + dp(38f), paint)
        paint.textAlign = Paint.Align.CENTER
        val gridTop = headerH + dp(54f)
        val cellW = width / 4f
        val cellH = dp(54f)
        calcRows.forEachIndexed { r, row ->
            row.forEachIndexed { c, label ->
                if (label.isEmpty()) return@forEachIndexed
                paint.color = if (label == "=" || label == "درج") theme.primary else theme.key
                rect.set(cellW * c + dp(4f), gridTop + cellH * r + dp(4f), cellW * (c + 1) - dp(4f), gridTop + cellH * (r + 1) - dp(4f))
                canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
                paint.color = if (label == "=" || label == "درج") 0xFFFFFFFF.toInt() else theme.text
                paint.textSize = dp(19f)
                val cy = gridTop + cellH * r + cellH / 2f
                val baseline = cy - (paint.descent() + paint.ascent()) / 2f
                canvas.drawText(label, cellW * c + cellW / 2f, baseline, paint)
            }
        }
        paint.textAlign = Paint.Align.LEFT
    }

    private fun calcTap(label: String) {
        when (label) {
            "C" -> calcExpr = ""
            "⌫" -> calcExpr = calcExpr.dropLast(1)
            "=" -> calcExpr = evaluate(calcExpr) ?: calcExpr
            "درج" -> {
                val v = evaluate(calcExpr) ?: calcExpr
                if (v.isNotEmpty()) onCalcInsert?.invoke(v)
            }
            else -> {
                val ops = "+−×÷"
                if (label.length == 1 && label[0] in ops && calcExpr.isNotEmpty() && calcExpr.last() in ops) {
                    calcExpr = calcExpr.dropLast(1) + label
                } else {
                    calcExpr += label
                }
            }
        }
        invalidate()
    }

    private fun evaluate(expr: String): String? {
        if (expr.isBlank()) return null
        val tokens = mutableListOf<Any>()
        var i = 0
        var num = StringBuilder()
        fun flush() {
            if (num.isNotEmpty()) {
                tokens += num.toString().toDoubleOrNull() ?: return
                num = StringBuilder()
            }
        }
        while (i < expr.length) {
            val ch = expr[i]
            if (ch.isDigit() || ch == '.') {
                num.append(ch)
            } else if (ch in "+−×÷") {
                flush()
                if (tokens.isEmpty() && ch == '−') {
                    num.append('-')
                } else {
                    tokens += ch
                }
            }
            i++
        }
        flush()
        if (tokens.isEmpty() || tokens.first() !is Double || tokens.last() !is Double) return null
        // pass 1: × ÷
        val pass = mutableListOf<Any>()
        var j = 0
        while (j < tokens.size) {
            val t = tokens[j]
            if (t == '×' || t == '÷') {
                val a = pass.removeAt(pass.size - 1) as Double
                val b = tokens[j + 1] as Double
                pass += if (t == '×') a * b else if (b != 0.0) a / b else return null
                j += 2
            } else {
                pass += t
                j++
            }
        }
        // pass 2: + −
        var result = pass[0] as Double
        var k = 1
        while (k < pass.size) {
            val op = pass[k]
            val b = pass[k + 1] as Double
            result = if (op == '+') result + b else result - b
            k += 2
        }
        return if (result == result.toLong().toDouble()) result.toLong().toString()
        else String.format("%.6f", result).trimEnd('0').trimEnd('.')
    }

    // ------------------------------------------------------------- touch

    private fun emojiCellAt(x: Float, y: Float): String? {
        if (y < headerH || isKaomojiTab) return null
        val pagerTop = headerH + cellH * 5
        if (y >= pagerTop) return null
        val cols = 8
        val cellW = width / cols.toFloat()
        val c = (x / cellW).toInt().coerceIn(0, cols - 1)
        val r = ((y - headerH) / cellH).toInt().coerceIn(0, 4)
        val idx = page * 40 + r * cols + c
        return currentEmojis().getOrNull(idx)
    }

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
                    if (pendingItem != null) handler.postDelayed(longPress, 300)
                }
                if (mode == PanelMode.EMOJI && toneBase == null) {
                    downCellEmoji = emojiCellAt(e.x, e.y)
                    if (downCellEmoji != null) handler.postDelayed(toneRunnable, 300)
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
                handler.removeCallbacks(toneRunnable)
                if (mode == PanelMode.EMOJI && toneBase != null) {
                    val base = toneBase
                    toneBase = null
                    downCellEmoji = null
                    toneFired = false
                    if (e.y < headerH && base != null) {
                        val variants = EmojiData.TONES.map { t -> withTone(base, t) }
                        val idx = (e.x / (width / variants.size.toFloat())).toInt().coerceIn(0, variants.size - 1)
                        onEmoji?.invoke(variants[idx])
                    }
                    invalidate()
                    performClick()
                    return true
                }
                if (mode == PanelMode.EMOJI && toneFired) {
                    toneFired = false
                    downCellEmoji = null
                    performClick()
                    return true
                }
                downCellEmoji = null
                val wasPending = pendingItem
                pendingItem = null
                if (actionItem == null && wasPending != null && clipItemAt(e.x, e.y) == wasPending) {
                    onClipItem?.invoke(wasPending.text)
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

    private fun handleEmojiGridTap(x: Float, y: Float) {
        if (isKaomojiTab) {
            val cols = 2
            val cellW = width / cols.toFloat()
            val c = (x / cellW).toInt().coerceIn(0, cols - 1)
            val r = ((y - headerH) / cellH).toInt().coerceIn(0, 4)
            val idx = page * 10 + r * cols + c
            EmojiData.KAOMOJI.getOrNull(idx)?.let { onEmoji?.invoke(it) }
            return
        }
        val emojis = currentEmojis()
        if (emojis.isEmpty()) return
        val cols = 8
        val cellW = width / cols.toFloat()
        val c = (x / cellW).toInt().coerceIn(0, cols - 1)
        val r = ((y - headerH) / cellH).toInt().coerceIn(0, 4)
        val idx = page * 40 + r * cols + c
        emojis.getOrNull(idx)?.let { onEmoji?.invoke(it) }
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
        // near the header/grid boundary, an emoji cell wins over the header buttons
        if (mode == PanelMode.EMOJI && toneBase == null && y >= headerH - dp(14f) && y < headerH + cellH) {
            handleEmojiGridTap(x, y)
            return
        }
        // header: back (left) / clear-history (right, clipboard) / search (right, emoji)
        if (y < headerH) {
            if (x < dp(120f)) {
                onBack?.invoke()
            } else if (mode == PanelMode.CLIPBOARD && x > width - dp(170f)) {
                onClearHistory?.invoke()
            } else if (mode == PanelMode.EMOJI && showSearchButton && x > width - dp(120f)) {
                onSearch?.invoke()
            }
            return
        }
        when (mode) {
            PanelMode.EMOJI -> {
                val pagerTop = headerH + cellH * 5
                val tabsTop = pagerTop + pagerH
                when {
                    y >= tabsTop -> {
                        val n = totalTabs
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
                    else -> handleEmojiGridTap(x, y)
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
            PanelMode.EDIT -> {
                val cols = 3
                val cellW = width / cols.toFloat()
                val cellH = dp(58f)
                val c = (x / cellW).toInt().coerceIn(0, cols - 1)
                val r = ((y - headerH) / cellH).toInt()
                val idx = r * cols + c
                if (idx in editButtons.indices) onEditAction?.invoke(idx)
            }
            PanelMode.DASHBOARD -> {
                val pagerTop = headerH + clipRowH * dashRowsPerPage
                if (y >= pagerTop) {
                    if (x < width / 3f) {
                        if (dashPage > 0) { dashPage--; invalidate() }
                    } else if (x > width * 2f / 3f) {
                        if (dashPage < dashPageCount() - 1) { dashPage++; invalidate() }
                    }
                } else {
                    val i = ((y - headerH) / clipRowH).toInt()
                    if (i in 0 until dashRowsPerPage) {
                        val entry = dashEntries.getOrNull(dashPage * dashRowsPerPage + i)
                        if (entry is DashEntry.Entry) onDashEntry?.invoke(entry.id)
                    }
                }
            }
            PanelMode.CALC -> {
                val gridTop = headerH + dp(54f)
                if (y >= gridTop) {
                    val cellW = width / 4f
                    val cellH = dp(54f)
                    val c = (x / cellW).toInt().coerceIn(0, 3)
                    val r = ((y - gridTop) / cellH).toInt().coerceIn(0, 4)
                    val label = calcRows[r][c]
                    if (label.isNotEmpty()) calcTap(label)
                }
            }
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
