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

enum class PanelMode { EMOJI, CLIPBOARD, EDIT, CALC, DASHBOARD, TRANSLATE }

/**
 * Clipboard-history entries starting with this marker are copied IMAGES;
 * the rest of the entry is the file name under filesDir/clips (the image
 * itself is copied into private storage at capture time, because content
 * URIs lose their read permission soon after copying).
 */
const val CLIP_IMAGE_PREFIX = "\u0002IMG:"

fun clipImageName(entry: String): String? =
    if (entry.startsWith(CLIP_IMAGE_PREFIX)) entry.removePrefix(CLIP_IMAGE_PREFIX) else null

/** Actions of the toolbar strip shown above the keyboard. */
enum class ToolbarAction { CLIPBOARD, EMOJI, EDIT, CALC, TRANSLATE, COPY, CUT, PASTE, CURSOR_LEFT, CURSOR_RIGHT, SETTINGS }

/** The toolbar strip shown above the keyboard: clipboard, emoji, cursor keys, settings. */
class ToolbarView(context: Context, private val theme: KbTheme) : View(context) {

    var onAction: ((ToolbarAction) -> Unit)? = null

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    var showEdit: Boolean = false
        set(v) { field = v; invalidate() }
    var showCalc: Boolean = false
        set(v) { field = v; invalidate() }
    var showTranslate: Boolean = false
        set(v) { field = v; invalidate() }

    private fun slots(): List<Pair<String, ToolbarAction>> {
        val list = mutableListOf(
            "📋" to ToolbarAction.CLIPBOARD,
            "😊" to ToolbarAction.EMOJI,
        )
        if (showEdit) list += "✎" to ToolbarAction.EDIT
        if (showCalc) list += "🧮" to ToolbarAction.CALC
        if (showTranslate) list += "ترجمه" to ToolbarAction.TRANSLATE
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
        paint.color = theme.onBgHint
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
        val t = ellipsizeToWidth("📋 چسباندن: " + text.replace("\n", " "), paint, width - dp(70f))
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
            paint.color = theme.onBgHint
            paint.textSize = dp(13f)
            canvas.drawText(hintText, width / 2f, height / 2f + dp(5f), paint)
        } else {
            val startX = dp(56f)
            val cellW = (width - startX) / maxOf(1, min(items.size, 8)).toFloat()
            paint.color = theme.onBgText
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

/**
 * Always-visible strip of the user's most-used emojis directly above the
 * keys (flagship-style, Ali's KBoard reference): one tap inserts. The item
 * order is frozen while the keyboard is up — the service only refreshes it
 * when the keyboard opens, so an emoji never moves under the user's finger.
 */
class EmojiStripView(context: Context, private val theme: KbTheme) : View(context) {

    var items: List<String> = emptyList()
        set(v) { field = v; invalidate() }
    var onItem: ((String) -> Unit)? = null

    private fun dp(v: Float) = v * resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(42f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(theme.background)
        if (items.isEmpty() || width == 0) return
        val shown = items.take(10)
        val cellW = width / shown.size.toFloat()
        paint.textSize = dp(22f)
        val baseline = height / 2f - (paint.descent() + paint.ascent()) / 2f
        shown.forEachIndexed { i, e ->
            canvas.drawText(e, cellW * i + cellW / 2f, baseline, paint)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP && items.isNotEmpty()) {
            val shown = items.take(10)
            val cellW = width / shown.size.toFloat()
            val i = (e.x / cellW).toInt().coerceIn(0, shown.size - 1)
            onItem?.invoke(shown[i])
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

/** Action ids reported by the dashboard panel. */
object DashIds {
    const val CLIP = 1
    const val EMOJI = 2
    const val EDIT = 3
    const val CALC = 4
    const val INCOGNITO = 6
    const val ONEHAND = 7
    const val FLOAT = 8
    const val SETTINGS = 10
    const val VOICE = 11
    const val HEIGHT_PLUS = 12
    const val HEIGHT_MINUS = 13
    const val VIBRATION = 14
    const val SOUND = 15
    const val DOUBLE_TAP = 16
    const val COPY = 17
    const val PASTE = 18
}

data class DashTile(val icon: String, val label: String, val id: Int)
data class DashPill(val label: String, val on: Boolean, val id: Int)

/** Everything the dashboard needs, rebuilt by the service whenever it changes. */
data class DashModel(
    val tools: List<DashTile>,
    val themeIds: List<String>,
    val currentTheme: String,
    val currentThemeName: String,
    val heightPercent: Int,
    val pills1: List<DashPill>,
    val pills2: List<DashPill>,
)

private sealed class ClipRow {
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
    var onDelete: (() -> Unit)? = null

    private var deleteHeld = false
    private val deleteRepeat = object : Runnable {
        override fun run() {
            if (deleteHeld) {
                onDelete?.invoke()
                handler.postDelayed(this, 55)
            }
        }
    }

    private fun deleteZone(x: Float, y: Float): Boolean =
        (mode == PanelMode.EMOJI || mode == PanelMode.CLIPBOARD) &&
            y >= height - bottomBarH &&
            x >= width / 2f - dp(90f) && x <= width / 2f + dp(90f)

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        // a hold in progress must never outlive the view: deleteRepeat only
        // stops on touch events, and a detached view receives none — without
        // this, dismissing the keyboard mid-hold could keep deleting the
        // editor's text forever (audit finding)
        deleteHeld = false
        handler.removeCallbacks(deleteRepeat)
        handler.removeCallbacks(flingRunnable)
        handler.removeCallbacks(clipFlingRunnable)
        handler.removeCallbacks(longPress)
        handler.removeCallbacks(toneRunnable)
        handler.removeCallbacks(undoHide)
    }
    var onEmoji: ((String) -> Unit)? = null
    var onClipItem: ((String) -> Unit)? = null
    var onClearHistory: (() -> Unit)? = null
    var onUndoClear: (() -> Unit)? = null

    // FrostKeys-style undo bar after "clear history": the clear is not
    // final until the bar times out; tapping it brings everything back.
    private var undoClearVisible = false
    private var undoTapPending = false
    private val undoHide = Runnable {
        undoClearVisible = false
        invalidate()
    }

    fun showClipUndo() {
        undoClearVisible = true
        handler.removeCallbacks(undoHide)
        handler.postDelayed(undoHide, 5000)
        invalidate()
    }

    private fun hideClipUndo() {
        undoClearVisible = false
        handler.removeCallbacks(undoHide)
    }

    private fun undoBarRect(): RectF? {
        if (!undoClearVisible || mode != PanelMode.CLIPBOARD) return null
        val h = dp(42f)
        val bottom = height - bottomBarH - dp(8f)
        return RectF(dp(12f), bottom - h, width - dp(12f), bottom)
    }
    var onPinToggle: ((String) -> Unit)? = null
    var onDeleteClip: ((String) -> Unit)? = null

    var clipItems: List<String> = emptyList()
    var clipPinned: List<String> = emptyList()

    var emojiRecents: List<String> = emptyList()
        set(v) {
            field = v
            // Outside the emoji panel the shown grid stays in sync; while
            // the panel is open it must NOT follow these updates (below).
            if (mode != PanelMode.EMOJI) freezeRecents()
        }

    /** Usage counts per emoji — Recents lead with his most-used. */
    var emojiCounts: Map<String, Int> = emptyMap()
    var onRecentRemove: ((String) -> Unit)? = null
    var onRecentsClear: (() -> Unit)? = null

    /**
     * Snapshot the Recents grid: most-used first (ties keep MRU order, and
     * the sort is stable), so his top emojis hold their positions instead
     * of reshuffling after every tap.
     */
    private fun freezeRecents() {
        recentsShown = emojiRecents.sortedByDescending { emojiCounts[it] ?: 0 }
    }

    fun removeFromRecentsShown(e: String) {
        recentsShown = recentsShown.filter { it != e }
        invalidate()
    }

    fun clearRecentsShown() {
        recentsShown = emptyList()
        invalidate()
    }

    /**
     * The Recents grid as actually drawn and hit-tested. It is a snapshot,
     * refreshed only when the panel opens or the Recents tab is re-entered:
     * the stored list re-sorts most-recent-first on EVERY tap, and if the
     * grid followed it live, the emoji under his finger would jump away
     * mid-typing — tapping ❤️ then 🙏 by position produced 🙏🙏 instead.
     */
    private var recentsShown: List<String> = emptyList()

    // favorites (⭐) tab + compact grid — flagship emoji panel extras
    var showFavoritesTab: Boolean = false
    var emojiFavorites: List<String> = emptyList()

    // set view of emojiFavorites for per-frame membership checks
    private var favSetSource: List<String>? = null
    private var favSetCache: Set<String> = emptySet()
    var onFavoriteToggle: ((String) -> Unit)? = null
    var compactGrid: Boolean = false

    private val favCount get() = if (showFavoritesTab) 1 else 0
    private val favTabIndex get() = if (showFavoritesTab) 1 else -1
    private val isFavTab get() = showFavoritesTab && tab == 1

    /** Category index for a tab, skipping Recents (and Favorites when on). */
    private fun catIndex(t: Int) = t - 1 - favCount

    var showKaomojiTab: Boolean = false
    var showGifTab: Boolean = false
    var onGifTabShown: (() -> Unit)? = null
    var onGifTap: ((Int) -> Unit)? = null

    /** Downloaded GIF preview bitmaps (null = still loading). */
    var gifThumbs: List<android.graphics.Bitmap?> = emptyList()
        set(v) { field = v; invalidate() }

    /** Status/instruction text shown in the GIF tab while it has no results. */
    var gifMessage: String? = null
        set(v) { field = v; invalidate() }

    fun gifTabActive(): Boolean = mode == PanelMode.EMOJI && isGifTab

    /** Jump straight to the GIF tab (used after a GIF search). */
    fun openGifTab() {
        if (!showGifTab) return
        tab = gifTabIndex
        emojiScrollY = 0f
        invalidate()
    }

    // translate panel state
    var translateSource: String = ""
        set(v) { field = v; invalidate() }
    var translateResult: String = ""
        set(v) { field = v; invalidate() }
    var translateDirText: String = "فارسی ← انگلیسی"
        set(v) { field = v; invalidate() }
    var translateBusy: Boolean = false
        set(v) { field = v; invalidate() }
    var onTranslateAction: ((String) -> Unit)? = null
    var showSkinTones: Boolean = false
    var showSearchButton: Boolean = false
    var incognitoNote: Boolean = false
    var onSearch: (() -> Unit)? = null

    var dashModel: DashModel? = null
    var onDashEntry: ((Int) -> Unit)? = null
    var onDashTheme: ((String) -> Unit)? = null
    var onDashPageChanged: ((Int) -> Unit)? = null
    private var dashPage = 0

    fun restoreDashPage(page: Int) {
        dashPage = page.coerceIn(0, 1)
    }

    /** Labels for the text-editing panel buttons; taps report the index. */
    var editButtons: List<String> = emptyList()
    var onEditAction: ((Int) -> Unit)? = null
    var onCalcInsert: ((String) -> Unit)? = null

    private var calcExpr: String = ""
    private var toneBase: String? = null
    private var toneFired = false
    private var favFired = false
    private var recentActionBase: String? = null
    private var recentActionFired = false
    private var downCellEmoji: String? = null
    private val toneRunnable = Runnable {
        val e = downCellEmoji ?: return@Runnable
        if (downCellTab == 0 && !(showSkinTones && e in EmojiData.TONEABLE)) {
            // in Recents, a long-press manages the entry instead
            // (favorite / remove / clear-all bar in the header)
            recentActionBase = e
            recentActionFired = true
            invalidate()
        } else if (showSkinTones && e in EmojiData.TONEABLE) {
            toneBase = e
            toneFired = true
            invalidate()
        } else if (showFavoritesTab) {
            // long-press on any other emoji pins/unpins it as a favorite
            favFired = true
            onFavoriteToggle?.invoke(e)
            invalidate()
        }
    }

    // emoji scrolling state
    private var emojiScrollY = 0f
    private var scrollMoved = false
    private var downTouchY = 0f
    private var lastTouchY = 0f
    private var velocityTracker: android.view.VelocityTracker? = null
    private var flingVel = 0f
    private val flingRunnable = object : Runnable {
        override fun run() {
            emojiScrollY = (emojiScrollY + flingVel * 0.016f).coerceIn(0f, maxEmojiScroll())
            flingVel *= 0.94f
            syncTabToScroll()
            invalidate()
            if (kotlin.math.abs(flingVel) > 40f &&
                emojiScrollY > 0f && emojiScrollY < maxEmojiScroll()
            ) {
                handler.postDelayed(this, 16)
            }
        }
    }

    private fun stopFling() {
        handler.removeCallbacks(flingRunnable)
        flingVel = 0f
    }

    /** One category block in the FrostKeys-style continuous emoji stream. */
    private data class EmojiSection(val tabIndex: Int, val title: String, val emojis: List<String>)

    private val emojiHeaderH get() = dp(30f)

    /**
     * The emoji stream: Recents, Favorites (when its tab is on), then every
     * category back to back — one continuous scroll like FrostKeys' emoji
     * list, instead of a separate grid per tab. Kaomoji and GIF keep their
     * own tabs (they are not emoji categories).
     */
    private fun emojiSections(): List<EmojiSection> {
        val list = mutableListOf<EmojiSection>()
        list += EmojiSection(0, "اخیرها", recentsShown)
        if (showFavoritesTab) list += EmojiSection(favTabIndex, "موردعلاقه‌ها", emojiFavorites)
        EmojiData.CATEGORIES.forEachIndexed { i, cat ->
            list += EmojiSection(i + 1 + favCount, cat.title, cat.emojis)
        }
        return list
    }

    private fun sectionRows(count: Int) = (count + gridCols - 1) / gridCols

    /** Header + grid rows; an empty section still gets one note row. */
    private fun sectionHeight(s: EmojiSection): Float =
        emojiHeaderH + (if (s.emojis.isEmpty()) cellH else sectionRows(s.emojis.size) * cellH)

    private fun sectionOffset(sections: List<EmojiSection>, tabIndex: Int): Float {
        var y = 0f
        for (s in sections) {
            if (s.tabIndex == tabIndex) return y
            y += sectionHeight(s)
        }
        return 0f
    }

    /** The stream section at the top of the viewport (drives the tab pill). */
    private fun streamTabAtScroll(): Int {
        val sections = emojiSections()
        var y = 0f
        for (s in sections) {
            val h = sectionHeight(s)
            if (emojiScrollY < y + h - emojiHeaderH) return s.tabIndex
            y += h
        }
        return sections.lastOrNull()?.tabIndex ?: 0
    }

    private fun syncTabToScroll() {
        if (mode != PanelMode.EMOJI || isKaomojiTab || isGifTab) return
        val t = streamTabAtScroll()
        if (t != tab) tab = t
    }

    private fun emojiContentH(): Float {
        if (isGifTab) return ((gifThumbs.size + 3) / 4) * cellH
        if (isKaomojiTab) return ((EmojiData.KAOMOJI.size + 1) / 2) * cellH
        return emojiSections().fold(0f) { acc, s -> acc + sectionHeight(s) }
    }

    private fun maxEmojiScroll(): Float = maxOf(0f, emojiContentH() - cellH * 5)

    private var tab = 0 // 0 = recents, 1.. = EmojiData.CATEGORIES
    private var page = 0

    // clipboard tabs + smooth scrolling (replaced the old paged list)
    private var clipTab = 0 // 0 = history (main page), 1 = saved (pinned)
    private var clipScrollY = 0f
    private var clipFlingVel = 0f
    private val clipFlingRunnable = object : Runnable {
        override fun run() {
            clipScrollY = (clipScrollY + clipFlingVel * 0.016f).coerceIn(0f, maxClipScroll())
            clipFlingVel *= 0.94f
            invalidate()
            if (kotlin.math.abs(clipFlingVel) > 40f &&
                clipScrollY > 0f && clipScrollY < maxClipScroll()
            ) {
                handler.postDelayed(this, 16)
            }
        }
    }

    private fun stopClipFling() {
        handler.removeCallbacks(clipFlingRunnable)
        clipFlingVel = 0f
    }

    // clipboard action mode (after long-press on an item)
    private var actionItem: String? = null
    private var actionPinned = false

    /** Full text of a clipboard item being previewed (long-press → مشاهده). */
    private var previewItem: String? = null

    private val srcRect = android.graphics.Rect()
    private val thumbCache = mutableMapOf<String, android.graphics.Bitmap?>()

    private fun clipThumb(name: String): android.graphics.Bitmap? {
        if (thumbCache.containsKey(name)) return thumbCache[name]
        val bmp = try {
            val f = java.io.File(context.filesDir, "clips/$name")
            if (f.exists()) android.graphics.BitmapFactory.decodeFile(f.absolutePath) else null
        } catch (e: Exception) {
            null
        }
        if (thumbCache.size > 24) thumbCache.clear()
        thumbCache[name] = bmp
        return bmp
    }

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
    private val cellH get() = if (compactGrid) dp(44f) else dp(50f)
    private val gridCols get() = if (compactGrid) 10 else 8
    private val clipTabsH get() = dp(46f)
    private val clipCardH get() = dp(62f)
    private val clipGap get() = dp(8f)
    private val clipListH get() = dp(300f)
    private val bottomBarH get() = dp(48f)

    fun showMode(m: PanelMode) {
        mode = m
        hideClipUndo()
        freezeRecents() // freeze the Recents order for this visit
        // Ali's rule: the emoji panel ALWAYS reopens on the Recents tab,
        // whichever category was used last time. (Resetting unconditionally
        // also keeps tab valid when the kaomoji/GIF toggles move indices.)
        tab = 0
        page = 0
        clipTab = 0
        clipScrollY = 0f
        stopClipFling()
        actionItem = null
        previewItem = null
        recentActionBase = null
        recentActionFired = false
        toneBase = null
        emojiScrollY = 0f
        stopFling()
        requestLayout()
        invalidate()
    }

    fun refreshData() {
        val pc = pageCount()
        if (page >= pc) page = (pc - 1).coerceAtLeast(0)
        clipScrollY = clipScrollY.coerceIn(0f, maxClipScroll())
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = when (mode) {
            PanelMode.EMOJI -> headerH + cellH * 5 + bottomBarH
            PanelMode.CLIPBOARD -> headerH + clipTabsH + clipListH + bottomBarH
            PanelMode.EDIT -> headerH + ((editButtons.size + 2) / 3) * dp(58f) + dp(10f) + bottomBarH
            PanelMode.CALC -> headerH + dp(54f) + dp(54f) * 5 + bottomBarH
            PanelMode.DASHBOARD -> headerH +
                maxOf(dashContentH(0), dashContentH(1), dp(288f)) + pagerH + bottomBarH
            PanelMode.TRANSLATE -> headerH + dp(224f) + bottomBarH
        }
        var w = MeasureSpec.getSize(widthMeasureSpec)
        if (w <= 0) w = resources.displayMetrics.widthPixels
        setMeasuredDimension(w, h.toInt())
    }

    // ------------------------------------------------------------- emoji data

    private fun currentEmojis(): List<String> = when {
        isFavTab -> emojiFavorites
        tab == 0 -> recentsShown
        else -> EmojiData.CATEGORIES[catIndex(tab)].emojis
    }

    private val kaomojiTabIndex get() = EmojiData.CATEGORIES.size + 1 + favCount
    private val isKaomojiTab get() = showKaomojiTab && tab == kaomojiTabIndex
    private val gifTabIndex get() = EmojiData.CATEGORIES.size + 1 + favCount + if (showKaomojiTab) 1 else 0
    private val isGifTab get() = showGifTab && tab == gifTabIndex
    private val totalTabs get() = EmojiData.CATEGORIES.size + 1 + favCount +
        (if (showKaomojiTab) 1 else 0) + (if (showGifTab) 1 else 0)

    private fun pageCount(): Int {
        if (isKaomojiTab) return maxOf(1, (EmojiData.KAOMOJI.size + 9) / 10)
        val n = currentEmojis().size
        return maxOf(1, (n + 39) / 40)
    }

    private fun tabTitle(): String = when {
        isKaomojiTab -> "شکلک متنی"
        isFavTab -> "موردعلاقه‌ها"
        tab == 0 -> "اخیرها"
        else -> EmojiData.CATEGORIES[catIndex(tab)].title
    }

    // ------------------------------------------------------------- clipboard data

    /** Items of the active clipboard tab: history (main page) or saved. */
    private fun clipTabItems(): List<String> =
        if (clipTab == 1) clipPinned else clipItems

    /** FrostKeys shows clipboard entries as a two-column card grid. */
    private val clipCols = 2

    private fun clipCardW(): Float = (width - dp(20f) - clipGap * (clipCols - 1)) / clipCols

    private fun clipListViewH(): Float =
        if (height > 0) height - headerH - clipTabsH - bottomBarH else clipListH

    private fun clipContentH(): Float {
        val n = clipTabItems().size
        if (n == 0) return 0f
        val rows = (n + clipCols - 1) / clipCols
        return rows * clipCardH + (rows - 1) * clipGap
    }

    private fun maxClipScroll(): Float = maxOf(0f, clipContentH() - clipListViewH())

    /** Splits [text] into a first line that fits [maxW] and the ellipsized rest. */
    private fun wrapTwoLines(text: String, paint: Paint, maxW: Float): Pair<String, String?> {
        if (paint.measureText(text) <= maxW) return text to null
        val words = text.split(WHITESPACE_SPLIT).filter { it.isNotEmpty() }
        var l1 = ""
        var idx = 0
        while (idx < words.size) {
            val cand = if (l1.isEmpty()) words[idx] else "$l1 ${words[idx]}"
            if (paint.measureText(cand) > maxW) break
            l1 = cand
            idx++
        }
        if (l1.isEmpty()) {
            // one giant word: hard-cut the first line by characters
            var lo = 0
            var hi = text.length
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                if (paint.measureText(text.substring(0, mid)) <= maxW) lo = mid else hi = mid - 1
            }
            l1 = text.substring(0, lo.coerceAtLeast(1))
            val rest = text.substring(l1.length).trim()
            return l1 to if (rest.isEmpty()) null else ellipsizeToWidth(rest, paint, maxW)
        }
        val rest = words.drop(idx).joinToString(" ")
        return l1 to if (rest.isEmpty()) null else ellipsizeToWidth(rest, paint, maxW)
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
            PanelMode.TRANSLATE -> drawTranslate(canvas)
        }
        drawBottomBar(canvas)
    }

    /** FrostKeys-style bottom bar: back to the keyboard on the right, emoji search on the left. */
    private fun drawBottomBar(canvas: Canvas) {
        val top = height - bottomBarH
        paint.color = theme.onBgHint
        paint.alpha = 60
        canvas.drawRect(0f, top, width.toFloat(), top + 1f, paint)
        paint.alpha = 255
        paint.textAlign = Paint.Align.RIGHT
        paint.textSize = dp(15f)
        paint.color = theme.primary
        canvas.drawText("⌨ بازگشت", width - dp(16f), top + bottomBarH / 2f + dp(5f), paint)
        if (mode == PanelMode.EMOJI && showSearchButton && toneBase == null) {
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText("🔍 جستجو", dp(16f), top + bottomBarH / 2f + dp(5f), paint)
        }
        if (mode == PanelMode.EMOJI || mode == PanelMode.CLIPBOARD) {
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = dp(16f)
            paint.color = theme.onBgText
            canvas.drawText("⌫ حذف", width / 2f, top + bottomBarH / 2f + dp(5f), paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawHeaderBackTitle(canvas: Canvas, title: String) {
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = dp(16f)
        paint.color = theme.onBgText
        canvas.drawText(title, width / 2f, headerH / 2f + dp(5f), paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawPager(canvas: Canvas, top: Float, page: Int, count: Int) {
        paint.color = theme.onBgHint
        paint.textSize = dp(22f)
        paint.textAlign = Paint.Align.CENTER
        canvas.drawText("‹", dp(30f), top + pagerH / 2f + dp(7f), paint)
        canvas.drawText("›", width - dp(30f), top + pagerH / 2f + dp(7f), paint)
        paint.textSize = dp(12f)
        canvas.drawText("${page + 1} / $count", width / 2f, top + pagerH / 2f + dp(4f), paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawGif(canvas: Canvas) {
        drawTabs(canvas)
        val top = headerH
        val viewH = cellH * 5
        if (gifThumbs.isEmpty()) {
            paint.textAlign = Paint.Align.CENTER
            paint.color = theme.onBgHint
            paint.textSize = dp(14f)
            val lines = (gifMessage ?: "…").split("\n")
            lines.forEachIndexed { i, line ->
                canvas.drawText(line, width / 2f, top + dp(52f) + i * dp(24f), paint)
            }
            paint.textAlign = Paint.Align.LEFT
            return
        }
        val cols = 4
        val cellW = width / cols.toFloat()
        canvas.save()
        canvas.clipRect(0f, top, width.toFloat(), top + viewH)
        val firstRow = (emojiScrollY / cellH).toInt()
        val rowsVisible = 6
        for (r in firstRow until firstRow + rowsVisible) {
            for (c in 0 until cols) {
                val idx = r * cols + c
                if (idx >= gifThumbs.size) break
                val x0 = c * cellW + dp(3f)
                val y0 = top + r * cellH - emojiScrollY + dp(3f)
                val x1 = (c + 1) * cellW - dp(3f)
                val y1 = top + (r + 1) * cellH - emojiScrollY - dp(3f)
                val bmp = gifThumbs[idx]
                if (bmp != null && !bmp.isRecycled) {
                    val scale = maxOf((x1 - x0) / bmp.width, (y1 - y0) / bmp.height)
                    val dw = bmp.width * scale
                    val dh = bmp.height * scale
                    val dx = x0 + (x1 - x0 - dw) / 2f
                    val dy = y0 + (y1 - y0 - dh) / 2f
                    canvas.save()
                    canvas.clipRect(x0, y0, x1, y1)
                    canvas.drawBitmap(bmp, dx, dy, paint)
                    canvas.restore()
                    paint.color = theme.key
                    canvas.drawRoundRect(x0, y1 - dp(16f), x0 + dp(30f), y1, dp(4f), dp(4f), paint)
                    paint.color = theme.text
                    paint.textSize = dp(9f)
                    paint.textAlign = Paint.Align.CENTER
                    canvas.drawText("GIF", x0 + dp(15f), y1 - dp(4f), paint)
                    paint.textAlign = Paint.Align.LEFT
                } else {
                    paint.color = theme.key
                    canvas.drawRoundRect(x0, y0, x1, y1, dp(8f), dp(8f), paint)
                    paint.color = theme.hint
                    paint.textSize = dp(12f)
                    paint.textAlign = Paint.Align.CENTER
                    canvas.drawText("…", (x0 + x1) / 2f, (y0 + y1) / 2f + dp(4f), paint)
                    paint.textAlign = Paint.Align.LEFT
                }
            }
        }
        canvas.restore()
        if (maxEmojiScroll() > 0f) {
            val trackH = viewH
            val thumbH = maxOf(dp(24f), trackH * viewH / emojiContentH())
            val y = top + (emojiScrollY / maxEmojiScroll()) * (trackH - thumbH)
            paint.color = theme.onBgHint
            paint.alpha = 110
            canvas.drawRoundRect(width - dp(5f), y, width - dp(2f), y + thumbH, dp(2f), dp(2f), paint)
            paint.alpha = 255
        }
    }

    private fun drawTranslate(canvas: Canvas) {
        drawHeaderBackTitle(canvas, "ترجمه")
        val pad = dp(14f)
        val tp = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG)
        tp.color = theme.onBgHint
        tp.textSize = dp(12f)
        canvas.drawText("متن:", width - pad, headerH + dp(18f), tp)
        tp.color = theme.onBgText
        tp.textSize = dp(15f)
        val srcLayout = android.text.StaticLayout.Builder
            .obtain(translateSource, 0, translateSource.length, tp, (width - 2 * pad).toInt())
            .setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(3)
            .build()
        canvas.save()
        canvas.translate(pad, headerH + dp(24f))
        srcLayout.draw(canvas)
        canvas.restore()
        val resultTop = headerH + dp(24f) + srcLayout.height + dp(16f)
        tp.color = theme.onBgHint
        tp.textSize = dp(12f)
        canvas.drawText("ترجمه ($translateDirText):", width - pad, resultTop, tp)
        tp.color = theme.onBgText
        tp.textSize = dp(15f)
        val shown = if (translateBusy) "… در حال ترجمه" else translateResult
        val resLayout = android.text.StaticLayout.Builder
            .obtain(shown, 0, shown.length, tp, (width - 2 * pad).toInt())
            .setAlignment(android.text.Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(3)
            .build()
        canvas.save()
        canvas.translate(pad, resultTop + dp(6f))
        resLayout.draw(canvas)
        canvas.restore()
        // action buttons row just above the bottom bar
        val btnH = dp(44f)
        val btnTop = height - bottomBarH - btnH - dp(6f)
        val labels = listOf("جایگزینی", "درج", translateDirText)
        val third = width / 3f
        paint.textAlign = Paint.Align.CENTER
        for (i in labels.indices) {
            paint.color = theme.key
            rect.set(third * i + dp(5f), btnTop, third * (i + 1) - dp(5f), btnTop + btnH)
            canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
            paint.color = theme.text
            paint.textSize = dp(13f)
            canvas.drawText(labels[i], third * i + third / 2f, btnTop + btnH / 2f + dp(5f), paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawEmoji(canvas: Canvas) {
        if (isGifTab) {
            drawGif(canvas)
            return
        }
        val tb = toneBase
        if (tb != null) {
            drawToneBar(canvas, tb)
        } else if (recentActionBase != null) {
            drawRecentActionBar(canvas)
        } else {
            drawTabs(canvas)
        }
        val top = headerH
        val viewH = cellH * 5
        canvas.save()
        canvas.clipRect(0f, top, width.toFloat(), top + viewH)
        canvas.translate(0f, top - emojiScrollY)
        // only the visible rows are drawn: iterating the whole category on
        // every frame (hundreds of drawText calls per fling frame) dropped
        // frames while scrolling (audit finding)
        val firstRow = (emojiScrollY / cellH).toInt().coerceAtLeast(0)
        val lastRow = ((emojiScrollY + viewH) / cellH).toInt() + 1
        if (isKaomojiTab) {
            val cols = 2
            val cellW = width / cols.toFloat()
            paint.textAlign = Paint.Align.CENTER
            paint.color = theme.onBgText
            paint.textSize = dp(17f)
            val from = firstRow * cols
            val to = minOf(EmojiData.KAOMOJI.size, (lastRow + 1) * cols)
            for (idx in from until to) {
                val r = idx / cols
                val c = idx % cols
                val cx = cellW * c + cellW / 2f
                val cy = r * cellH + cellH / 2f
                val baseline = cy - (paint.descent() + paint.ascent()) / 2f
                canvas.drawText(EmojiData.KAOMOJI[idx], cx, baseline, paint)
            }
            paint.textAlign = Paint.Align.LEFT
        } else {
            drawEmojiStream(canvas, viewH)
        }
        canvas.restore()
        // scrollbar
        val content = emojiContentH()
        if (content > viewH) {
            val trackTop = top + dp(4f)
            val trackH = viewH - dp(8f)
            val thumbH = maxOf(dp(24f), trackH * viewH / content)
            val thumbY = trackTop + (trackH - thumbH) * (emojiScrollY / maxEmojiScroll())
            paint.color = theme.onBgHint
            paint.alpha = 110
            rect.set(width - dp(5f), thumbY, width - dp(2f), thumbY + thumbH)
            canvas.drawRoundRect(rect, dp(2f), dp(2f), paint)
            paint.alpha = 255
        }
        // press preview: a big look at the emoji under his finger
        val held = downCellEmoji
        if (held != null && toneBase == null && recentActionBase == null && !scrollMoved) {
            val bw = dp(84f)
            val left = (width - bw) / 2f
            val topP = headerH + dp(6f)
            paint.color = theme.key
            rect.set(left, topP, left + bw, topP + bw)
            canvas.drawRoundRect(rect, dp(16f), dp(16f), paint)
            paint.color = theme.text
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = dp(52f)
            val baseline = topP + bw / 2f - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(held, width / 2f, baseline, paint)
            paint.textAlign = Paint.Align.LEFT
        }
    }

    /**
     * The continuous emoji stream (canvas already translated into content
     * coordinates): every section draws its header, then its visible grid
     * rows. Sections outside the window are skipped whole.
     */
    private fun drawEmojiStream(canvas: Canvas, viewH: Float) {
        val cols = gridCols
        val cellW = width / cols.toFloat()
        val winTop = emojiScrollY
        val winBottom = emojiScrollY + viewH
        // favorites membership as a set, rebuilt only when the list
        // instance changes (was a linear scan per emoji per frame)
        if (emojiFavorites !== favSetSource) {
            favSetSource = emojiFavorites
            favSetCache = emojiFavorites.toHashSet()
        }
        val emojiSize = if (compactGrid) dp(24f) else dp(29f)
        var y = 0f
        for (s in emojiSections()) {
            val h = sectionHeight(s)
            if (y + h >= winTop && y <= winBottom) {
                paint.textAlign = Paint.Align.RIGHT
                paint.color = theme.onBgHint
                paint.textSize = dp(12.5f)
                canvas.drawText(s.title, width - dp(14f), y + emojiHeaderH / 2f + dp(4.5f), paint)
                if (s.emojis.isEmpty()) {
                    paint.textAlign = Paint.Align.CENTER
                    paint.textSize = dp(14f)
                    canvas.drawText(
                        if (s.tabIndex == 0) "هنوز ایموجی‌ای استفاده نکردی"
                        else "هنوز موردعلاقه‌ای نداری؛ روی یک ایموجی نگه دار تا اینجا بیاید",
                        width / 2f, y + emojiHeaderH + cellH / 2f + dp(5f), paint,
                    )
                } else {
                    paint.textAlign = Paint.Align.CENTER
                    paint.color = theme.onBgText
                    paint.textSize = emojiSize
                    val rows = sectionRows(s.emojis.size)
                    val firstRow = ((winTop - y - emojiHeaderH) / cellH).toInt().coerceAtLeast(0)
                    val lastRow = minOf(rows - 1, ((winBottom - y - emojiHeaderH) / cellH).toInt())
                    if (lastRow >= firstRow) {
                        for (r in firstRow..lastRow) {
                            for (c in 0 until cols) {
                                val idx = r * cols + c
                                if (idx >= s.emojis.size) break
                                val e = s.emojis[idx]
                                val cx = cellW * c + cellW / 2f
                                val cy = y + emojiHeaderH + r * cellH + cellH / 2f
                                val baseline = cy - (paint.descent() + paint.ascent()) / 2f
                                canvas.drawText(e, cx, baseline, paint)
                                // a tiny star marks his favorites in every section
                                if (showFavoritesTab && e in favSetCache) {
                                    paint.textSize = dp(9f)
                                    canvas.drawText("⭐", cx + cellW / 2f - dp(8f), cy - cellH / 2f + dp(11f), paint)
                                    paint.textSize = emojiSize
                                }
                            }
                        }
                    }
                }
            }
            y += h
            if (y > winBottom) break
        }
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawTabs(canvas: Canvas) {
        val tabsTop = 0f
        val n = totalTabs
        val tabW = width / n.toFloat()
        paint.textAlign = Paint.Align.CENTER
        for (t in 0 until n) {
            val glyph = when {
                t == 0 -> "🕘"
                showFavoritesTab && t == favTabIndex -> "⭐"
                showKaomojiTab && t == kaomojiTabIndex -> "(ツ)"
                showGifTab && t == gifTabIndex -> "GIF"
                else -> EmojiData.CATEGORIES[catIndex(t)].tabGlyph
            }
            if (t == tab) {
                paint.color = theme.key
                rect.set(tabW * t + dp(4f), tabsTop + dp(4f), tabW * (t + 1) - dp(4f), tabsTop + headerH - dp(4f))
                canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
            }
            // the selected tab's glyph sits on a key-colored pill (key text),
            // the rest sit directly on the background
            paint.color = if (t == tab) theme.text else theme.onBgText
            paint.textSize = if (glyph.length > 2) dp(13f) else dp(21f)
            val baseline = tabsTop + headerH / 2f - (paint.descent() + paint.ascent()) / 2f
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
        paint.color = theme.onBgText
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

    /** Header bar for managing a Recents entry: favorite / remove / clear all / cancel. */
    private fun drawRecentActionBar(canvas: Canvas) {
        val labels = listOf("⭐ موردعلاقه", "🗑 حذف", "🧹 پاک‌کردن همه", "✖")
        val w = width / labels.size.toFloat()
        paint.textAlign = Paint.Align.CENTER
        labels.forEachIndexed { i, label ->
            paint.color = theme.key
            rect.set(w * i + dp(4f), dp(6f), w * (i + 1) - dp(4f), headerH - dp(6f))
            canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
            paint.color = theme.text
            paint.textSize = dp(12.5f)
            val baseline = headerH / 2f - (paint.descent() + paint.ascent()) / 2f
            canvas.drawText(label, w * i + w / 2f, baseline, paint)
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
        val preview = previewItem
        if (preview != null) {
            drawHeaderBackTitle(canvas, "پیش‌نمایش")
            drawClipPreview(canvas, preview)
            return
        }
        if (acting != null) {
            drawActionHeader(canvas)
        } else {
            drawHeaderBackTitle(canvas, "کلیپ‌بورد")
            if (clipTab == 0) {
                paint.textAlign = Paint.Align.RIGHT
                paint.textSize = dp(13f)
                paint.color = theme.onBgHint
                canvas.drawText("پاک‌کردن تاریخچه", width - dp(14f), headerH / 2f + dp(5f), paint)
                paint.textAlign = Paint.Align.LEFT
            }
        }
        drawClipTabs(canvas)
        val items = clipTabItems()
        val listTop = headerH + clipTabsH
        val listBottom = height - bottomBarH
        if (items.isEmpty()) {
            paint.textAlign = Paint.Align.CENTER
            paint.color = theme.onBgHint
            val cy = (listTop + listBottom) / 2f
            if (clipTab == 1) {
                paint.textSize = dp(15f)
                canvas.drawText("هنوز چیزی ذخیره نکرده‌ای", width / 2f, cy - dp(2f), paint)
                paint.textSize = dp(12.5f)
                canvas.drawText("روی هر مورد نگه دار و «سنجاق‌کردن» را بزن", width / 2f, cy + dp(22f), paint)
            } else {
                paint.textSize = dp(15f)
                canvas.drawText(
                    if (incognitoNote) "حالت ناشناس فعال است" else "چیزی کپی نشده",
                    width / 2f, cy + dp(5f), paint
                )
            }
            paint.textAlign = Paint.Align.LEFT
            drawClipUndoBar(canvas)
            return
        }
        clipScrollY = clipScrollY.coerceIn(0f, maxClipScroll())
        canvas.save()
        canvas.clipRect(0f, listTop, width.toFloat(), listBottom)
        val pinnedSet = clipPinned.toSet()
        val cardW = clipCardW()
        items.forEachIndexed { i, item ->
            val row = i / clipCols
            val col = i % clipCols // col 0 is the rightmost card (RTL first)
            val left = width - dp(10f) - cardW - col * (cardW + clipGap)
            val top = listTop + row * (clipCardH + clipGap) - clipScrollY
            if (top + clipCardH < listTop || top > listBottom) return@forEachIndexed
            drawClipCard(canvas, item, left, top, cardW, badge = clipTab == 0 && item in pinnedSet)
        }
        canvas.restore()
        val maxScroll = maxClipScroll()
        if (maxScroll > 0f) {
            val viewH = listBottom - listTop
            val thumbH = maxOf(dp(28f), viewH * viewH / clipContentH())
            val thumbY = listTop + (viewH - thumbH) * (clipScrollY / maxScroll)
            paint.color = theme.onBgHint
            rect.set(width - dp(5f), thumbY, width - dp(2f), thumbY + thumbH)
            canvas.drawRoundRect(rect, dp(2f), dp(2f), paint)
        }
        drawClipUndoBar(canvas)
    }

    /** The undo bar shown for a few seconds after clearing the history. */
    private fun drawClipUndoBar(canvas: Canvas) {
        val r = undoBarRect() ?: return
        paint.color = theme.fnKey
        rect.set(r)
        canvas.drawRoundRect(rect, dp(12f), dp(12f), paint)
        paint.color = theme.text
        paint.textSize = dp(13f)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText("تاریخچه پاک شد", r.right - dp(14f), r.centerY() + dp(5f), paint)
        paint.textAlign = Paint.Align.LEFT
        paint.isFakeBoldText = true
        canvas.drawText("برگرداندن", r.left + dp(14f), r.centerY() + dp(5f), paint)
        paint.isFakeBoldText = false
    }

    /** The two clipboard tabs: تاریخچه (right, RTL first) and ذخیره‌شده‌ها. */
    private fun drawClipTabs(canvas: Canvas) {
        val half = width / 2f
        paint.textSize = dp(13.5f)
        paint.textAlign = Paint.Align.CENTER
        for (i in 0..1) {
            val label = if (i == 0) "تاریخچه" else "ذخیره‌شده‌ها"
            val cx = if (i == 0) width - half / 2f else half / 2f
            if (i == clipTab) {
                paint.color = theme.key
                rect.set(
                    cx - half / 2f + dp(10f), headerH + dp(6f),
                    cx + half / 2f - dp(10f), headerH + clipTabsH - dp(6f)
                )
                canvas.drawRoundRect(rect, dp(17f), dp(17f), paint)
                paint.color = theme.text
                paint.isFakeBoldText = true
            } else {
                paint.color = theme.onBgText
                paint.isFakeBoldText = false
            }
            canvas.drawText(label, cx, headerH + clipTabsH / 2f + dp(5f), paint)
        }
        paint.isFakeBoldText = false
        paint.textAlign = Paint.Align.LEFT
    }

    /** One clipboard card in the grid: two-line text, or a thumbnail + label for images. */
    private fun drawClipCard(canvas: Canvas, item: String, left: Float, top: Float, w: Float, badge: Boolean) {
        paint.color = theme.key
        rect.set(left, top, left + w, top + clipCardH)
        canvas.drawRoundRect(rect, dp(12f), dp(12f), paint)
        paint.color = theme.text
        paint.textAlign = Paint.Align.RIGHT
        val imgName = clipImageName(item)
        if (imgName != null) {
            val side = clipCardH - dp(18f)
            val thumbLeft = left + w - dp(9f) - side
            val bmp = clipThumb(imgName)
            if (bmp != null) {
                srcRect.set(0, 0, bmp.width, bmp.height)
                rect.set(thumbLeft, top + dp(9f), thumbLeft + side, top + dp(9f) + side)
                canvas.drawBitmap(bmp, srcRect, rect, paint)
            } else {
                paint.color = theme.fnKey
                rect.set(thumbLeft, top + dp(9f), thumbLeft + side, top + dp(9f) + side)
                canvas.drawRoundRect(rect, dp(8f), dp(8f), paint)
                paint.color = theme.text
            }
            paint.textSize = dp(13f)
            canvas.drawText("🖼 تصویر", thumbLeft - dp(8f), top + clipCardH / 2f + dp(5f), paint)
        } else {
            paint.textSize = dp(14f)
            var badgeW = 0f
            if (badge) {
                paint.textSize = dp(10f)
                badgeW = paint.measureText("ذخیره‌شده") + dp(14f)
                paint.textSize = dp(14f)
            }
            val maxW = w - dp(24f) - if (badge) badgeW + dp(6f) else 0f
            val (l1, l2) = wrapTwoLines(item.replace("\n", " "), paint, maxW)
            val x = left + w - dp(13f)
            if (l2 == null) {
                canvas.drawText(l1, x, top + clipCardH / 2f + dp(5f), paint)
            } else {
                canvas.drawText(l1, x, top + dp(24f), paint)
                paint.alpha = 150
                paint.textSize = dp(12.5f)
                canvas.drawText(l2, x, top + dp(47f), paint)
                paint.alpha = 255
            }
            if (badge) {
                val bh = dp(20f)
                val bTop = top + clipCardH - bh - dp(6f)
                paint.color = theme.text
                paint.alpha = 24
                rect.set(left + dp(8f), bTop, left + dp(8f) + badgeW, bTop + bh)
                canvas.drawRoundRect(rect, bh / 2f, bh / 2f, paint)
                paint.alpha = 175
                paint.textSize = dp(10f)
                paint.textAlign = Paint.Align.CENTER
                canvas.drawText("ذخیره‌شده", left + dp(8f) + badgeW / 2f, bTop + bh / 2f + dp(3.5f), paint)
                paint.alpha = 255
                paint.color = theme.text
            }
        }
        paint.textAlign = Paint.Align.LEFT
    }

    /** Word-wrapped full text of a clipboard item (long-press → مشاهده). */
    private fun drawClipPreview(canvas: Canvas, text: String) {
        paint.color = theme.onBgText
        paint.textSize = dp(15f)
        paint.textAlign = Paint.Align.RIGHT
        val maxW = width - dp(32f)
        val lineH = dp(23f)
        val maxLines = ((height - headerH - bottomBarH - dp(16f)) / lineH).toInt().coerceAtLeast(1)
        var y = headerH + dp(28f)
        var lines = 0
        var line = ""
        fun flush() {
            canvas.drawText(line, width - dp(16f), y, paint)
            y += lineH
            lines++
            line = ""
        }
        for (w in text.split(WHITESPACE_SPLIT)) {
            if (w.isEmpty()) continue
            val cand = if (line.isEmpty()) w else "$line $w"
            if (paint.measureText(cand) > maxW && line.isNotEmpty()) {
                flush()
                if (lines >= maxLines) {
                    line = ""
                    break
                }
                line = w
            } else {
                line = cand
            }
        }
        if (line.isNotEmpty() && lines < maxLines) flush()
        paint.textAlign = Paint.Align.LEFT
    }

    private fun drawActionHeader(canvas: Canvas) {
        // pills: pin/unpin, [preview — text items only], delete, cancel
        val item = actionItem
        val hasPreview = item != null && clipImageName(item) == null
        val labels = if (hasPreview) {
            listOf(
                if (actionPinned) "📌 برداشتن سنجاق" else "📌 سنجاق‌کردن",
                "👁 مشاهده",
                "🗑 حذف",
                "✖ لغو",
            )
        } else {
            listOf(
                if (actionPinned) "📌 برداشتن سنجاق" else "📌 سنجاق‌کردن",
                "🗑 حذف",
                "✖ لغو",
            )
        }
        val w = width / labels.size.toFloat()
        paint.textAlign = Paint.Align.CENTER
        labels.forEachIndexed { i, label ->
            paint.color = theme.key
            rect.set(w * i + dp(6f), dp(8f), w * (i + 1) - dp(6f), headerH - dp(8f))
            canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
            paint.color = theme.text
            paint.textSize = if (hasPreview) dp(12.5f) else dp(13.5f)
            canvas.drawText(label, w * i + w / 2f, headerH / 2f + dp(5f), paint)
        }
        paint.textAlign = Paint.Align.LEFT
    }

    // ------------------------------------------------------------- dashboard

    private fun dashPageCount(): Int = 2

    private sealed class DashBlock {
        data class Label(val text: String) : DashBlock()
        data class Tiles(val items: List<DashTile>) : DashBlock()
        object Swatches : DashBlock()
        object Stepper : DashBlock()
        data class Pills(val items: List<DashPill>) : DashBlock()
        data class Button(val label: String, val id: Int) : DashBlock()
    }

    private fun dashBlocks(): List<DashBlock> = dashBlocks(dashPage)

    private fun dashBlocks(page: Int): List<DashBlock> {
        val m = dashModel ?: return emptyList()
        return if (page == 0) {
            listOf(
                DashBlock.Label("ابزارها"),
                DashBlock.Tiles(m.tools),
                DashBlock.Stepper,
            )
        } else {
            listOf(
                DashBlock.Label("سفارشی‌سازی"),
                DashBlock.Pills(m.pills1),
                DashBlock.Pills(m.pills2),
                DashBlock.Label("تنظیمات"),
                DashBlock.Button("⚙  تنظیمات کامل", DashIds.SETTINGS),
                DashBlock.Button("🔤  میانبرهای متنی", DashIds.SETTINGS),
            )
        }
    }

    private fun dashBlockH(b: DashBlock): Float = when (b) {
        is DashBlock.Label -> dp(30f)
        // KBoard-style: a grid of big pills, 4 per row, label under each pill
        is DashBlock.Tiles -> ((b.items.size + 3) / 4).coerceAtLeast(1) * dp(96f)
        DashBlock.Swatches -> dp(104f)
        DashBlock.Stepper -> dp(52f)
        is DashBlock.Pills -> dp(52f)
        is DashBlock.Button -> dp(56f)
    }

    private fun dashContentH(page: Int): Float =
        dashBlocks(page).sumOf { dashBlockH(it).toDouble() }.toFloat()

    private fun drawDashboard(canvas: Canvas) {
        drawHeaderBackTitle(canvas, "داشبورد")
        val m = dashModel ?: return
        var y = headerH
        for (block in dashBlocks()) {
            val h = dashBlockH(block)
            when (block) {
                is DashBlock.Label -> {
                    paint.textAlign = Paint.Align.RIGHT
                    paint.color = theme.primary
                    paint.textSize = dp(13.5f)
                    canvas.drawText(block.text, width - dp(16f), y + h / 2f + dp(5f), paint)
                    paint.textAlign = Paint.Align.LEFT
                }
                is DashBlock.Tiles -> {
                    // KBoard-style dashboard (Ali's reference): big rounded
                    // pills in a 4-wide grid, icon inside the pill, label under it
                    val cols = 4
                    val cellW = width / cols.toFloat()
                    val rowH = dp(96f)
                    paint.textAlign = Paint.Align.CENTER
                    block.items.forEachIndexed { i, tile ->
                        val r = i / cols
                        val c = i % cols
                        val cx = cellW * c + cellW / 2f
                        val top = y + rowH * r
                        paint.color = theme.key
                        rect.set(cellW * c + dp(6f), top + dp(6f), cellW * (c + 1) - dp(6f), top + dp(68f))
                        canvas.drawRoundRect(rect, dp(31f), dp(31f), paint)
                        paint.color = theme.text
                        paint.textSize = dp(25f)
                        val fm = paint.fontMetrics
                        canvas.drawText(tile.icon, cx, top + dp(37f) - (fm.ascent + fm.descent) / 2, paint)
                        paint.textSize = dp(11.5f)
                        paint.color = theme.onBgHint
                        canvas.drawText(tile.label, cx, top + dp(88f), paint)
                    }
                    paint.textAlign = Paint.Align.LEFT
                }
                DashBlock.Swatches -> {
                    val cols = 7
                    val cellW = width / cols.toFloat()
                    val rowH = h / 3f
                    m.themeIds.forEachIndexed { i, id ->
                        val r = i / cols
                        val c = i % cols
                        val cx = cellW * c + cellW / 2f
                        val cy = y + rowH * r + rowH / 2f
                        val rad = dp(12f)
                        if (id == "system") {
                            paint.color = KbTheme.LIGHT.background
                            canvas.drawCircle(cx, cy, rad, paint)
                            paint.color = KbTheme.DARK.background
                            canvas.drawArc(cx - rad, cy - rad, cx + rad, cy + rad, -90f, 180f, true, paint)
                        } else {
                            val t = Themes.byId(id) ?: return@forEachIndexed
                            paint.color = t.background
                            canvas.drawCircle(cx, cy, rad, paint)
                            paint.color = t.primary
                            paint.style = Paint.Style.STROKE
                            paint.strokeWidth = dp(3f)
                            canvas.drawCircle(cx, cy, rad - dp(1.5f), paint)
                            paint.style = Paint.Style.FILL
                        }
                        if (id == m.currentTheme) {
                            paint.color = theme.onBgText
                            paint.style = Paint.Style.STROKE
                            paint.strokeWidth = dp(2f)
                            canvas.drawCircle(cx, cy, rad + dp(3f), paint)
                            paint.style = Paint.Style.FILL
                        }
                    }
                }
                DashBlock.Stepper -> {
                    paint.textAlign = Paint.Align.CENTER
                    paint.color = theme.key
                    rect.set(width - dp(64f), y + dp(6f), width - dp(8f), y + h - dp(6f))
                    canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
                    rect.set(dp(8f), y + dp(6f), dp(64f), y + h - dp(6f))
                    canvas.drawRoundRect(rect, dp(10f), dp(10f), paint)
                    paint.color = theme.text
                    paint.textSize = dp(22f)
                    canvas.drawText("＋", width - dp(36f), y + h / 2f + dp(8f), paint)
                    canvas.drawText("−", dp(36f), y + h / 2f + dp(8f), paint)
                    // the caption between the buttons sits on the background
                    paint.color = theme.onBgText
                    paint.textSize = dp(14.5f)
                    canvas.drawText("ارتفاع صفحه‌کلید: ${m.heightPercent}٪", width / 2f, y + h / 2f + dp(5f), paint)
                    paint.textAlign = Paint.Align.LEFT
                }
                is DashBlock.Pills -> {
                    val n = block.items.size.coerceAtLeast(1)
                    val pw = width / n.toFloat()
                    paint.textAlign = Paint.Align.CENTER
                    block.items.forEachIndexed { i, pill ->
                        paint.color = if (pill.on) theme.primary else theme.key
                        rect.set(pw * i + dp(5f), y + dp(6f), pw * (i + 1) - dp(5f), y + h - dp(6f))
                        canvas.drawRoundRect(rect, dp(20f), dp(20f), paint)
                        paint.color = if (pill.on) 0xFFFFFFFF.toInt() else theme.text
                        paint.textSize = dp(13f)
                        canvas.drawText(pill.label, pw * i + pw / 2f, y + h / 2f + dp(5f), paint)
                    }
                    paint.textAlign = Paint.Align.LEFT
                }
                is DashBlock.Button -> {
                    paint.color = theme.key
                    rect.set(dp(8f), y + dp(5f), width - dp(8f), y + h - dp(5f))
                    canvas.drawRoundRect(rect, dp(12f), dp(12f), paint)
                    paint.color = theme.text
                    paint.textSize = dp(15f)
                    paint.textAlign = Paint.Align.CENTER
                    canvas.drawText(block.label, width / 2f, y + h / 2f + dp(5f), paint)
                    paint.textAlign = Paint.Align.LEFT
                }
            }
            y += h
        }
        drawPager(canvas, headerH + dashContentH(dashPage), dashPage, dashPageCount())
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
        if (label == ".") {
            // a second '.' in one number made evaluate() give up silently
            val seg = calcExpr.takeLastWhile { it.isDigit() || it == '.' }
            if (seg.contains('.')) return
        }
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

    /** Section tab of the most recently pressed emoji cell (stream mode). */
    private var downCellTab = 0

    private fun emojiCellAt(x: Float, y: Float): String? {
        if (y < headerH || isKaomojiTab || isGifTab) return null
        if (y >= headerH + cellH * 5) return null
        val cols = gridCols
        val cellW = width / cols.toFloat()
        val c = (x / cellW).toInt().coerceIn(0, cols - 1)
        val contentY = y - headerH + emojiScrollY
        var acc = 0f
        for (s in emojiSections()) {
            val h = sectionHeight(s)
            if (contentY < acc + h) {
                val local = contentY - acc - emojiHeaderH
                if (local < 0f) return null // the section header itself
                val r = (local / cellH).toInt()
                downCellTab = s.tabIndex
                return s.emojis.getOrNull(r * cols + c)
            }
            acc += h
        }
        return null
    }

    private fun clipItemAt(x: Float, y: Float): ClipRow.Item? {
        val top = headerH + clipTabsH
        if (y < top || y >= height - bottomBarH) return null
        val rel = y - top + clipScrollY
        val row = (rel / (clipCardH + clipGap)).toInt()
        if (rel - row * (clipCardH + clipGap) > clipCardH) return null // the gap between rows
        // RTL grid: the first card hugs the right edge
        val fromRight = width - dp(10f) - x
        if (fromRight < 0f) return null
        val cardW = clipCardW()
        val col = (fromRight / (cardW + clipGap)).toInt()
        if (col >= clipCols) return null
        if (fromRight - col * (cardW + clipGap) > cardW) return null // the gap between cards
        val item = clipTabItems().getOrNull(row * clipCols + col) ?: return null
        return ClipRow.Item(item, item in clipPinned)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (deleteZone(e.x, e.y)) {
                    deleteHeld = true
                    onDelete?.invoke()
                    handler.postDelayed(deleteRepeat, 400)
                    return true
                }
                stopFling()
                stopClipFling()
                scrollMoved = false
                downTouchY = e.y
                lastTouchY = e.y
                if (mode == PanelMode.CLIPBOARD && undoBarRect()?.contains(e.x, e.y) == true) {
                    undoTapPending = true
                    return true
                }
                velocityTracker?.recycle()
                velocityTracker = android.view.VelocityTracker.obtain()
                velocityTracker?.addMovement(e)
                if (mode == PanelMode.CLIPBOARD && actionItem == null && previewItem == null) {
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
                if (deleteHeld && !deleteZone(e.x, e.y)) {
                    deleteHeld = false
                    handler.removeCallbacks(deleteRepeat)
                }
                velocityTracker?.addMovement(e)
                if (mode == PanelMode.EMOJI && toneBase == null) {
                    if (!scrollMoved &&
                        kotlin.math.abs(e.y - downTouchY) > dp(10f) &&
                        downTouchY >= headerH && downTouchY < headerH + cellH * 5
                    ) {
                        scrollMoved = true
                        handler.removeCallbacks(toneRunnable)
                        downCellEmoji = null
                    }
                    if (scrollMoved) {
                        emojiScrollY = (emojiScrollY - (e.y - lastTouchY)).coerceIn(0f, maxEmojiScroll())
                        syncTabToScroll()
                        invalidate()
                    }
                }
                if (mode == PanelMode.CLIPBOARD && actionItem == null && previewItem == null) {
                    if (!scrollMoved &&
                        kotlin.math.abs(e.y - downTouchY) > dp(10f) &&
                        downTouchY >= headerH + clipTabsH && downTouchY < height - bottomBarH
                    ) {
                        scrollMoved = true
                        handler.removeCallbacks(longPress)
                        pendingItem = null
                    }
                    if (scrollMoved) {
                        clipScrollY = (clipScrollY - (e.y - lastTouchY)).coerceIn(0f, maxClipScroll())
                        invalidate()
                    }
                }
                lastTouchY = e.y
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
                deleteHeld = false
                undoTapPending = false
                handler.removeCallbacks(deleteRepeat)
                handler.removeCallbacks(longPress)
                handler.removeCallbacks(toneRunnable)
                toneBase = null
                toneFired = false
                favFired = false
                recentActionBase = null
                recentActionFired = false
                downCellEmoji = null
                pendingItem = null
                scrollMoved = false
                velocityTracker?.recycle()
                velocityTracker = null
                return true
            }
            MotionEvent.ACTION_UP -> {
                deleteHeld = false
                handler.removeCallbacks(deleteRepeat)
                handler.removeCallbacks(longPress)
                handler.removeCallbacks(toneRunnable)
                if (scrollMoved) {
                    scrollMoved = false
                    velocityTracker?.addMovement(e)
                    velocityTracker?.computeCurrentVelocity(1000)
                    val vy = velocityTracker?.yVelocity ?: 0f
                    velocityTracker?.recycle()
                    velocityTracker = null
                    if (kotlin.math.abs(vy) > 350f) {
                        if (mode == PanelMode.CLIPBOARD) {
                            clipFlingVel = (-vy).coerceIn(-4000f, 4000f)
                            handler.post(clipFlingRunnable)
                        } else {
                            flingVel = (-vy).coerceIn(-4000f, 4000f)
                            handler.post(flingRunnable)
                        }
                    }
                    performClick()
                    return true
                }
                velocityTracker?.recycle()
                velocityTracker = null
                if (undoTapPending) {
                    undoTapPending = false
                    hideClipUndo()
                    onUndoClear?.invoke()
                    invalidate()
                    performClick()
                    return true
                }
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
                if (mode == PanelMode.EMOJI && recentActionBase != null) {
                    val base = recentActionBase
                    recentActionBase = null
                    recentActionFired = false
                    downCellEmoji = null
                    if (e.y < headerH && base != null) {
                        when ((e.x / (width / 4f)).toInt().coerceIn(0, 3)) {
                            0 -> onFavoriteToggle?.invoke(base)
                            1 -> onRecentRemove?.invoke(base)
                            2 -> onRecentsClear?.invoke()
                            else -> Unit
                        }
                    }
                    invalidate()
                    performClick()
                    return true
                }
                if (mode == PanelMode.EMOJI && recentActionFired) {
                    recentActionFired = false
                    downCellEmoji = null
                    performClick()
                    return true
                }
                if (mode == PanelMode.EMOJI && toneFired) {
                    toneFired = false
                    downCellEmoji = null
                    performClick()
                    return true
                }
                if (mode == PanelMode.EMOJI && favFired) {
                    favFired = false
                    downCellEmoji = null
                    performClick()
                    return true
                }
                downCellEmoji = null
                if (mode == PanelMode.CLIPBOARD && previewItem != null) {
                    previewItem = null
                    pendingItem = null
                    invalidate()
                    performClick()
                    return true
                }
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
        if (y < headerH || y >= headerH + cellH * 5) return
        val r = ((y - headerH + emojiScrollY) / cellH).toInt()
        if (isGifTab) {
            val cols = 4
            val cellW = width / cols.toFloat()
            val c = (x / cellW).toInt().coerceIn(0, cols - 1)
            val idx = r * cols + c
            if (idx in gifThumbs.indices) onGifTap?.invoke(idx)
            return
        }
        if (isKaomojiTab) {
            val cols = 2
            val cellW = width / cols.toFloat()
            val c = (x / cellW).toInt().coerceIn(0, cols - 1)
            val idx = r * cols + c
            EmojiData.KAOMOJI.getOrNull(idx)?.let { onEmoji?.invoke(it) }
            return
        }
        emojiCellAt(x, y)?.let { onEmoji?.invoke(it) }
    }

    private fun handleDashTap(x: Float, y: Float) {
        val m = dashModel ?: return
        var top = headerH
        for (block in dashBlocks()) {
            val h = dashBlockH(block)
            if (y >= top && y < top + h) {
                when (block) {
                    is DashBlock.Tiles -> {
                        val cols = 4
                        val cellW = width / cols.toFloat()
                        val c = (x / cellW).toInt().coerceIn(0, cols - 1)
                        val r = ((y - top) / dp(96f)).toInt().coerceAtLeast(0)
                        block.items.getOrNull(r * cols + c)?.let { onDashEntry?.invoke(it.id) }
                    }
                    DashBlock.Swatches -> {
                        val cols = 7
                        val cellW = width / cols.toFloat()
                        val rowH = h / 3f
                        val c = (x / cellW).toInt().coerceIn(0, cols - 1)
                        val r = ((y - top) / rowH).toInt().coerceIn(0, 2)
                        m.themeIds.getOrNull(r * cols + c)?.let { onDashTheme?.invoke(it) }
                    }
                    DashBlock.Stepper -> {
                        if (x > width - dp(72f)) onDashEntry?.invoke(DashIds.HEIGHT_PLUS)
                        else if (x < dp(72f)) onDashEntry?.invoke(DashIds.HEIGHT_MINUS)
                    }
                    is DashBlock.Pills -> {
                        val n = block.items.size.coerceAtLeast(1)
                        val i = (x / (width / n.toFloat())).toInt().coerceIn(0, n - 1)
                        block.items.getOrNull(i)?.let { onDashEntry?.invoke(it.id) }
                    }
                    is DashBlock.Button -> onDashEntry?.invoke(block.id)
                    is DashBlock.Label -> Unit
                }
                return
            }
            top += h
        }
    }

    private fun handleTap(x: Float, y: Float) {
        // clipboard preview: any tap goes back to the list
        if (mode == PanelMode.CLIPBOARD && previewItem != null) {
            previewItem = null
            invalidate()
            return
        }
        // clipboard action-mode header
        if (mode == PanelMode.CLIPBOARD && actionItem != null) {
            if (y < headerH) {
                val item = actionItem ?: return
                val hasPreview = clipImageName(item) == null
                val n = if (hasPreview) 4 else 3
                when ((x / (width / n.toFloat())).toInt().coerceIn(0, n - 1)) {
                    0 -> onPinToggle?.invoke(item)
                    1 -> if (hasPreview) {
                        previewItem = item
                    } else {
                        onDeleteClip?.invoke(item)
                    }
                    2 -> if (hasPreview) onDeleteClip?.invoke(item)
                    3 -> Unit
                }
                actionItem = null
                invalidate()
            }
            return
        }
        // translate panel action buttons (bottom-bar taps fall through to بازگشت)
        if (mode == PanelMode.TRANSLATE && y < height - bottomBarH) {
            val btnH = dp(44f)
            val btnTop = height - bottomBarH - btnH - dp(6f)
            if (y >= btnTop) {
                when ((x / (width / 3f)).toInt().coerceIn(0, 2)) {
                    0 -> onTranslateAction?.invoke("replace")
                    1 -> onTranslateAction?.invoke("insert")
                    2 -> onTranslateAction?.invoke("swap")
                }
            }
            return
        }
        // bottom bar: back to the keyboard (right) / emoji search (left)
        if (y >= height - bottomBarH) {
            if (x > width - dp(170f)) {
                onBack?.invoke()
            } else if (mode == PanelMode.EMOJI && showSearchButton && x < dp(130f)) {
                onSearch?.invoke()
            }
            return
        }
        // header zone: emoji category tabs / clipboard clear-history
        if (y < headerH) {
            if (mode == PanelMode.EMOJI) {
                val n = totalTabs
                val t = (x / (width / n.toFloat())).toInt().coerceIn(0, n - 1)
                if (t != tab || isKaomojiTab || isGifTab) {
                    tab = t
                    if (t == 0) freezeRecents() // re-entering Recents: refresh the snapshot
                    page = 0
                    stopFling()
                    // stream tabs scroll the river to their section (the
                    // FrostKeys tab jump); kaomoji/GIF keep their own page
                    emojiScrollY = if (isKaomojiTab || isGifTab) 0f
                    else sectionOffset(emojiSections(), t).coerceIn(0f, maxEmojiScroll())
                    invalidate()
                    if (isGifTab) onGifTabShown?.invoke()
                }
            } else if (mode == PanelMode.CLIPBOARD && clipTab == 0 && x > width - dp(170f)) {
                onClearHistory?.invoke()
            }
            return
        }
        // clipboard tabs row (RTL: the right half is tab 0 = history)
        if (mode == PanelMode.CLIPBOARD && y >= headerH && y < headerH + clipTabsH) {
            val t = if (x > width / 2f) 0 else 1
            if (t != clipTab) {
                clipTab = t
                clipScrollY = 0f
                stopClipFling()
                invalidate()
            }
            return
        }
        when (mode) {
            PanelMode.TRANSLATE -> Unit // translate buttons are handled above
            PanelMode.EMOJI -> handleEmojiGridTap(x, y)
            PanelMode.CLIPBOARD -> Unit // item taps are handled on ACTION_UP via pendingItem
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
                // must match where drawDashboard actually draws the pager —
                // the fixed 288dp constant predated the content-driven panel
                // height and left a dead strip at the pager's top
                val pagerTop = headerH + dashContentH(dashPage)
                if (y >= pagerTop) {
                    if (x < width / 3f) {
                        if (dashPage > 0) { dashPage--; onDashPageChanged?.invoke(dashPage); invalidate() }
                    } else if (x > width * 2f / 3f) {
                        if (dashPage < dashPageCount() - 1) { dashPage++; onDashPageChanged?.invoke(dashPage); invalidate() }
                    }
                } else {
                    handleDashTap(x, y)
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

private val WHITESPACE_SPLIT = Regex("\\s+")

/**
 * Longest prefix of [text] that fits [maxW] under [paint], with "…" when
 * anything was cut. Binary search — the old char-by-char dropLast loop
 * was O(n²) measure/copy work inside onDraw on long clipboard items.
 */
private fun ellipsizeToWidth(text: String, paint: Paint, maxW: Float): String {
    if (text.length <= 1 || paint.measureText(text) <= maxW) return text
    var lo = 0
    var hi = text.length
    while (lo < hi) {
        val mid = (lo + hi + 1) / 2
        if (paint.measureText(text.substring(0, mid) + "…") <= maxW) lo = mid else hi = mid - 1
    }
    return text.substring(0, lo) + "…"
}
