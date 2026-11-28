package ir.keyboard.persian

import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout

class KeyboardService : InputMethodService(), KeyboardView.Listener {

    private lateinit var prefs: Prefs
    private var keyboardView: KeyboardView? = null
    private var toolbarView: ToolbarView? = null
    private var panelView: PanelView? = null
    private var rootView: LinearLayout? = null
    private var builtTheme: KbTheme? = null
    private var panelShown = false

    private var lang = Lang.FA
    private var symbols = false
    private var shift = ShiftState.OFF

    // double-tap on a paired letter types its alt (e.g. ص ص -> ض)
    private var lastCommitted: String? = null
    private var lastCommitTime = 0L

    private val persianTypeface: Typeface by lazy {
        loadFont("fonts/persian.ttf") ?: Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val englishTypeface: Typeface by lazy {
        loadFont("fonts/english.ttf") ?: Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        lang = prefs.lang
    }

    override fun onCreateInputView(): View {
        buildViews()
        refresh()
        return rootView!!
    }

    private fun buildViews() {
        val theme = currentTheme()
        builtTheme = theme

        val kb = KeyboardView(this)
        kb.listener = this
        keyboardView = kb

        val tb = ToolbarView(this, theme)
        tb.onAction = { action -> onToolbarAction(action) }
        toolbarView = tb

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(tb)
        root.addView(kb)
        rootView = root

        val pv = PanelView(this, theme)
        pv.onBack = { showKeyboard() }
        pv.emojiRecents = prefs.emojiRecents
        pv.clipPinned = prefs.clipPinned
        pv.onEmoji = { emoji ->
            currentInputConnection?.commitText(emoji, 1)
            resetTap()
            prefs.emojiRecents = (listOf(emoji) + prefs.emojiRecents.filter { it != emoji }).take(40)
            pv.emojiRecents = prefs.emojiRecents
        }
        pv.onPinToggle = { item ->
            val pinned = prefs.clipPinned.toMutableList()
            if (item in pinned) pinned.remove(item) else pinned.add(0, item)
            prefs.clipPinned = pinned
            pv.clipPinned = pinned
            pv.refreshData()
        }
        pv.onDeleteClip = { item ->
            prefs.clipHistory = prefs.clipHistory.filter { it != item }
            val pinned = prefs.clipPinned.filter { it != item }
            prefs.clipPinned = pinned
            pv.clipPinned = pinned
            pv.clipItems = pv.clipItems.filter { it != item }
            pv.refreshData()
        }
        pv.onClipItem = { item ->
            currentInputConnection?.commitText(item, 1)
            resetTap()
            showKeyboard()
        }
        pv.onClearHistory = {
            prefs.clipHistory = emptyList()
            pv.clipItems = currentClipText()?.let { listOf(it) } ?: emptyList()
            pv.refreshData()
        }
        panelView = pv
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        symbols = false
        shift = ShiftState.OFF
        resetTap()
        captureClip()
        if (panelShown) showKeyboard() else refresh()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refresh()
    }

    private fun currentTheme(): KbTheme = when (prefs.theme) {
        "light" -> KbTheme.LIGHT
        "dark" -> KbTheme.DARK
        else -> {
            val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            if (night == Configuration.UI_MODE_NIGHT_YES) KbTheme.DARK else KbTheme.LIGHT
        }
    }

    private fun refresh() {
        if (builtTheme != currentTheme()) {
            val wasPanel = panelShown
            buildViews()
            if (wasPanel) {
                panelView?.let { setInputView(it) }
            } else {
                rootView?.let { setInputView(it) }
            }
        }
        keyboardView?.setState(
            rows = Layouts.get(lang, symbols),
            theme = currentTheme(),
            lang = lang,
            symbols = symbols,
            shiftState = shift,
            typeface = if (lang == Lang.FA) persianTypeface else englishTypeface,
        )
    }

    // ------------------------------------------------------------ toolbar & panels

    private fun onToolbarAction(action: ToolbarAction) {
        when (action) {
            ToolbarAction.EMOJI -> showPanel(PanelMode.EMOJI)
            ToolbarAction.CLIPBOARD -> showPanel(PanelMode.CLIPBOARD)
            ToolbarAction.SETTINGS -> {
                val intent = Intent(this, MainActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            }
            ToolbarAction.CURSOR_LEFT -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
            ToolbarAction.CURSOR_RIGHT -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
        }
    }

    private fun showPanel(mode: PanelMode) {
        val pv = panelView ?: return
        if (mode == PanelMode.CLIPBOARD) {
            captureClip()
            pv.clipItems = mergedClipItems()
            pv.clipPinned = prefs.clipPinned
        }
        if (mode == PanelMode.EMOJI) {
            pv.emojiRecents = prefs.emojiRecents
        }
        pv.showMode(mode)
        panelShown = true
        setInputView(pv)
    }

    private fun showKeyboard() {
        panelShown = false
        rootView?.let { setInputView(it) }
        refresh()
    }

    // ------------------------------------------------------------ clipboard

    private fun currentClipText(): String? = try {
        val cm = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = cm?.primaryClip
        if (clip != null && clip.itemCount > 0) {
            clip.getItemAt(0)?.coerceToText(this)?.toString()?.takeIf { it.isNotBlank() }
        } else null
    } catch (e: Exception) {
        null
    }

    /** Save the current clipboard content into the history (newest first, max 50). */
    private fun captureClip() {
        val current = currentClipText() ?: return
        val history = prefs.clipHistory
        if (history.firstOrNull() == current) return
        prefs.clipHistory = (listOf(current) + history.filter { it != current }).take(50)
    }

    private fun mergedClipItems(): List<String> {
        val history = prefs.clipHistory
        val current = currentClipText()
        return if (current != null && history.firstOrNull() != current) {
            (listOf(current) + history).distinct()
        } else history
    }

    // ------------------------------------------------------------ keys

    private fun resetTap() {
        lastCommitted = null
        lastCommitTime = 0L
    }

    override fun onKey(key: Key, useAlt: Boolean) {
        val ic = currentInputConnection ?: return
        when (key.type) {
            KeyType.CHAR -> {
                // double-tap: ص then ص again quickly becomes ض
                if (!useAlt && !symbols && shift == ShiftState.OFF && key.alt != null) {
                    val now = SystemClock.uptimeMillis()
                    val prev = try {
                        ic.getTextBeforeCursor(1, 0)?.toString()
                    } catch (e: Exception) {
                        null
                    }
                    if (lastCommitted == key.label && prev == key.label &&
                        now - lastCommitTime < DOUBLE_TAP_MS
                    ) {
                        ic.deleteSurroundingText(1, 0)
                        ic.commitText(key.alt, 1)
                        resetTap()
                        return
                    }
                }
                val shifted = shift != ShiftState.OFF && !symbols
                val text = when {
                    useAlt -> key.alt ?: key.label
                    shifted && lang == Lang.EN -> key.label.uppercase()
                    shifted && lang == Lang.FA -> key.alt ?: key.label
                    else -> key.label
                }
                ic.commitText(text, 1)
                lastCommitted = text
                lastCommitTime = SystemClock.uptimeMillis()
                if (shift == ShiftState.ONCE) {
                    shift = ShiftState.OFF
                    refresh()
                }
            }

            KeyType.SPACE -> {
                if (useAlt) {
                    // long-press on space switches language
                    lang = if (lang == Lang.FA) Lang.EN else Lang.FA
                    prefs.lang = lang
                    symbols = false
                    shift = ShiftState.OFF
                    resetTap()
                    refresh()
                } else {
                    ic.commitText(" ", 1)
                    resetTap()
                }
            }

            KeyType.BACK -> {
                resetTap()
                val selected = ic.getSelectedText(0)
                if (!selected.isNullOrEmpty()) ic.commitText("", 1)
                else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }

            KeyType.ENTER -> {
                resetTap()
                handleEnter()
            }

            KeyType.SHIFT -> {
                resetTap()
                shift = if (useAlt) {
                    // long-press: lock (or unlock if already locked)
                    if (shift == ShiftState.LOCK) ShiftState.OFF else ShiftState.LOCK
                } else {
                    when (shift) {
                        ShiftState.OFF -> ShiftState.ONCE
                        ShiftState.ONCE -> ShiftState.LOCK
                        ShiftState.LOCK -> ShiftState.OFF
                    }
                }
                refresh()
            }

            KeyType.SYMBOLS -> {
                resetTap()
                symbols = !symbols
                shift = ShiftState.OFF
                refresh()
            }

            KeyType.LANG -> {
                resetTap()
                lang = if (lang == Lang.FA) Lang.EN else Lang.FA
                prefs.lang = lang
                symbols = false
                shift = ShiftState.OFF
                refresh()
            }
        }
    }

    private fun handleEnter() {
        val ic = currentInputConnection ?: return
        val info = currentInputEditorInfo
        val options = info?.imeOptions ?: 0
        val action = options and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (options and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (!noEnterAction &&
            action != EditorInfo.IME_ACTION_NONE &&
            action != EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            ic.performEditorAction(action)
        } else {
            sendKeyChar('\n')
        }
    }

    private fun loadFont(path: String): Typeface? = try {
        Typeface.createFromAsset(assets, path)
    } catch (e: Exception) {
        null
    }

    companion object {
        private const val DOUBLE_TAP_MS = 400L
    }
}
