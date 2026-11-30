package ir.keyboard.persian

import android.content.ClipboardManager
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout

class KeyboardService : InputMethodService(), KeyboardView.Listener, NumpadView.Listener {

    private lateinit var prefs: Prefs
    private var keyboardView: KeyboardView? = null
    private var toolbarView: ToolbarView? = null
    private var panelView: PanelView? = null

    /** Clipboard history stashed by the last "clear history", for its undo bar. */
    private var clearedClipBackup: List<String>? = null
    private var chipView: ChipView? = null
    private var stripView: StripView? = null

    /** True while the strip shows emoji-for-word suggestions: tapping one
     *  must replace the typed word, not be appended after it. */
    private var stripReplacesWord = false
    private var bottomSpacer: View? = null
    private var rootView: LinearLayout? = null
    private var builtTheme: KbTheme? = null
    private var panelShown = false

    /** The supplied numpad view (theme-colored), shown in numbers mode. */
    private var numpadView: NumpadView? = null
    private var numpadShown = false

    // optional features (all gated by settings toggles)
    private var searchMode = false
    private var searchQuery = ""
    private var searchTargetGif = false
    private var undoBuffer = ""
    private var lastClipSuggested: String? = null
    private var editActions: List<() -> Unit> = emptyList()

    private var lang = Lang.FA
    private var symbols = false
    private var numbers = false
    private var symbols2 = false

    /** Numbers page digit script: false = English digits (Ali's default), true = Persian. */
    private var faDigits = false
    private var emojiStripView: EmojiStripView? = null
    private var shift = ShiftState.OFF

    // double-tap on a paired letter types its alt (e.g. ص ص -> ض)
    private var lastCommitted: String? = null
    private var lastCommitTime = 0L

    private val englishTypeface: Typeface by lazy {
        loadFont("fonts/english.ttf") ?: Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private var fontCacheId: String? = null
    private var fontCacheTf: Typeface? = null

    /** The user's chosen key font (وزیرمتن/شبنم/ساحل/صمیم), or the system font. */
    private fun faTypeface(): Typeface {
        val id = prefs.keyFont
        if (fontCacheId == id && fontCacheTf != null) return fontCacheTf!!
        val path = when (id) {
            "vazir" -> "fonts/vazirmatn.ttf"
            "shabnam" -> "fonts/shabnam.ttf"
            "sahel" -> "fonts/sahel.ttf"
            "samim" -> "fonts/samim.ttf"
            else -> null
        }
        val tf = path?.let { loadFont(it) } ?: Typeface.create("sans-serif", Typeface.NORMAL)
        fontCacheId = id
        fontCacheTf = tf
        return tf
    }

    /** True while typing in a password field with حریم خصوصی فیلد رمز on. */
    private var sessionPrivate = false

    /** True in email/URL fields: autocorrect never touches those. */
    private var sessionNoCorrect = false

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        lang = prefs.lang
        KeySounds.ensure(this)
    }

    override fun onCreateInputView(): View {
        buildViews()
        refresh()
        return rootView!!
    }

    /**
     * Games (PUBG and friends) run landscape, where Android otherwise
     * switches the IME into fullscreen extract mode and splits the screen
     * between a separate text area and the keyboard — the "keyboard broke
     * into pieces / shrank" behaviour of cheap keyboards. Never allow it:
     * the keyboard always stays a normal bottom sheet.
     */
    override fun onEvaluateFullscreenMode(): Boolean = false

    private fun buildViews() {
        val theme = currentTheme()
        builtTheme = theme

        val kb = KeyboardView(this)
        kb.listener = this
        keyboardView = kb

        val tb = ToolbarView(this, theme)
        tb.onAction = { action -> onToolbarAction(action) }
        tb.showEdit = prefs.editPanel
        tb.showCalc = prefs.calculator && !prefs.editPanel
        toolbarView = tb

        val strip = StripView(this, theme)
        strip.visibility = View.GONE
        strip.onItem = { item ->
            val ic = currentInputConnection
            if (ic != null) {
                if (!searchMode && stripReplacesWord) {
                    val w = currentWord()
                    if (w.isNotEmpty()) ic.deleteSurroundingText(w.length, 0)
                }
                ic.commitText(item, 1)
            }
            resetTap()
            if (!searchMode) strip.visibility = View.GONE
        }
        strip.onDone = {
            if (searchMode) exitSearch() else strip.visibility = View.GONE
        }
        stripView = strip

        val chip = ChipView(this, theme)
        chip.visibility = View.GONE
        chip.onPaste = {
            currentInputConnection?.commitText(chip.text, 1)
            lastClipSuggested = chip.text
            chip.visibility = View.GONE
            resetTap()
        }
        chip.onDismiss = {
            lastClipSuggested = chip.text
            chip.visibility = View.GONE
        }
        chipView = chip
        if (!clipListenerRegistered) {
            clipListenerRegistered = true
            (getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager)
                ?.addPrimaryClipChangedListener(clipChangedListener)
        }

        // flagship emoji quick strip directly above the keys (Ali): his
        // most-used emojis, one tap to insert; order frozen while typing
        val emojiStrip = EmojiStripView(this, theme)
        emojiStrip.onItem = { e ->
            currentInputConnection?.commitText(e, 1)
            resetTap()
            if (!prefs.incognito && !sessionPrivate) {
                prefs.emojiRecents = (listOf(e) + prefs.emojiRecents.filter { it != e }).take(40)
                panelView?.emojiRecents = prefs.emojiRecents
                bumpEmojiCount(e)
            }
        }
        emojiStripView = emojiStrip

        val spacer = View(this)
        spacer.visibility = View.GONE
        bottomSpacer = spacer

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.addView(strip)
        root.addView(chip)
        root.addView(tb)
        root.addView(emojiStrip)
        root.addView(kb)
        root.addView(spacer)
        rootView = root

        val pv = PanelView(this, theme)
        pv.onBack = { showKeyboard() }
        pv.onDelete = { deleteOneGlyph() }
        pv.emojiRecents = prefs.emojiRecents
        pv.clipPinned = prefs.clipPinned
        pv.onEmoji = { emoji ->
            currentInputConnection?.commitText(emoji, 1)
            resetTap()
            if (!prefs.incognito && !sessionPrivate) {
                prefs.emojiRecents = (listOf(emoji) + prefs.emojiRecents.filter { it != emoji }).take(40)
                pv.emojiRecents = prefs.emojiRecents
                bumpEmojiCount(emoji)
            }
            if (prefs.abcAfterEmoji) showKeyboard()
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
            clipImageName(item)?.let {
                try {
                    java.io.File(filesDir, "clips/$it").delete()
                } catch (e: Exception) {
                }
            }
            pv.refreshData()
        }
        pv.onClipItem = { item ->
            resetTap()
            val imgName = clipImageName(item)
            if (imgName != null) {
                sendClipImage(imgName)
            } else {
                currentInputConnection?.commitText(item, 1)
            }
            if (!prefs.clipStay) showKeyboard()
        }
        pv.onClearHistory = {
            clearedClipBackup = prefs.clipHistory
            prefs.clipHistory = emptyList()
            pv.clipItems = currentClipText()?.let { listOf(it) } ?: emptyList()
            // no pruneClipImages() here: the undo bar must be able to bring
            // image entries back whole — the next captured image prunes
            // orphaned files anyway
            pv.refreshData()
            pv.showClipUndo()
        }
        pv.onUndoClear = {
            val backup = clearedClipBackup
            if (backup != null) {
                clearedClipBackup = null
                prefs.clipHistory = backup
                pv.clipItems = mergedClipItems()
                pv.refreshData()
            }
        }
        pv.onSearch = { if (pv.gifTabActive()) enterGifSearch() else enterSearch() }
        pv.onGifTabShown = { onGifTabShown() }
        pv.onGifTap = { i -> sendGif(i) }
        pv.onTranslateAction = { a -> translateAction(a) }
        pv.onEditAction = { i -> editActions.getOrNull(i)?.invoke() }
        pv.onCalcInsert = { v ->
            currentInputConnection?.commitText(v, 1)
            resetTap()
            showKeyboard()
        }
        pv.onDashEntry = { id -> onDashAction(id) }
        pv.onDashTheme = { id -> onDashTheme(id) }
        pv.onDashPageChanged = { page -> dashPageState = page }
        panelView = pv

        val nv = NumpadView(this)
        nv.listener = this
        numpadView = nv
    }

    override fun onStartInput(info: EditorInfo?, restarting: Boolean) {
        super.onStartInput(info, restarting)
        val it = info?.inputType ?: 0
        val variation = it and android.text.InputType.TYPE_MASK_VARIATION
        val cls = it and android.text.InputType.TYPE_MASK_CLASS
        sessionPrivate = prefs.passwordPrivacy && (
            variation == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
                (cls == android.text.InputType.TYPE_CLASS_NUMBER &&
                    variation == android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD)
            )
        sessionNoCorrect =
            variation == android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
                variation == android.text.InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
                variation == android.text.InputType.TYPE_TEXT_VARIATION_URI
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        symbols = false
        numbers = false
        symbols2 = false
        shift = ShiftState.OFF
        resetTap()
        exitSearch()
        captureClip()
        pruneClipRetention()
        updateEmojiStrip()
        refreshClipChip()
        applyLayoutMode()
        if (panelShown) showKeyboard() else refresh()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refresh()
        // rotation (e.g. entering a landscape game) must re-measure the
        // whole input area, not just redraw it at the old size
        rootView?.requestLayout()
        panelView?.requestLayout()
    }

    private fun currentTheme(): KbTheme {
        var theme: KbTheme? = null
        when (prefs.theme) {
            "system" -> Unit
            "dynamic" -> theme = Themes.dynamicFrom(this)
            "gradient" -> theme = Themes.gradient(prefs.gradA, prefs.gradB, prefs.gradKey)
            else -> theme = Themes.byId(prefs.theme)
        }
        if (theme == null) {
            val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            theme = if (night == Configuration.UI_MODE_NIGHT_YES) KbTheme.DARK else KbTheme.LIGHT
        }
        // the user's own colors (شخصی‌سازی) override the theme's
        if (prefs.customBg != 0 || prefs.customKey != 0 || prefs.customText != 0) {
            theme = theme.copy(
                background = if (prefs.customBg != 0) prefs.customBg else theme.background,
                key = if (prefs.customKey != 0) prefs.customKey else theme.key,
                text = if (prefs.customText != 0) prefs.customText else theme.text,
                bgEnd = if (prefs.customBg != 0) 0 else theme.bgEnd,
            )
        }
        return theme
    }

    /** FrostKeys' number-row visibility settings, applied to the built rows. */
    private fun applyNumberRowPref(rows: List<Row>): List<Row> {
        if (numbers) return rows // the dialer page is all numbers by design
        val first = rows.firstOrNull() ?: return rows
        val isDigitRow = first.keys.isNotEmpty() && first.keys.all { it.size == KeySize.NUMBER }
        if (!isDigitRow) return rows
        val show = if (symbols) prefs.showNumberRowSymbols else prefs.showNumberRow
        return if (show) rows else rows.drop(1)
    }

    private fun refresh() {
        toolbarView?.showEdit = prefs.editPanel
        toolbarView?.showCalc = prefs.calculator && !prefs.editPanel
        toolbarView?.showTranslate = prefs.translateTool
        if (builtTheme != currentTheme()) {
            val wasPanel = panelShown
            buildViews()
            numpadShown = false
            if (wasPanel) {
                panelView?.let { setInputView(it) }
            } else {
                rootView?.let { setInputView(it) }
            }
        }
        keyboardView?.setState(
            rows = applyNumberRowPref(Layouts.get(lang, symbols, numbers, symbols2, faDigits)),
            theme = currentTheme(),
            lang = lang,
            symbols = symbols,
            shiftState = shift,
            typeface = if (lang == Lang.FA || prefs.keyFont == "vazir") faTypeface() else englishTypeface,
        )
        // the supplied numpad replaces the keyboard rows in numbers mode
        numpadView?.setState(
            lang, faDigits,
            if (lang == Lang.FA || prefs.keyFont == "vazir") faTypeface() else englishTypeface,
            currentTheme(),
        )
        if (!panelShown) {
            val wantNumpad = numbers
            if (wantNumpad != numpadShown) {
                numpadShown = wantNumpad
                if (wantNumpad) numpadView?.let { setInputView(it) }
                else rootView?.let { setInputView(it) }
            }
        }
        // buildViews() (on a theme change) creates a fresh unpadded root;
        // without this the one-handed/floating layout silently drops
        applyLayoutMode()
    }

    // ------------------------------------------------------------ toolbar & panels

    private fun onToolbarAction(action: ToolbarAction) {
        pendingOriginal = null
        pendingCorrected = null
        when (action) {
            ToolbarAction.EMOJI -> showPanel(PanelMode.EMOJI)
            ToolbarAction.CLIPBOARD -> showPanel(PanelMode.CLIPBOARD)
            ToolbarAction.EDIT -> showPanel(PanelMode.EDIT)
            ToolbarAction.CALC -> showPanel(PanelMode.CALC)
            ToolbarAction.TRANSLATE -> openTranslate()
            ToolbarAction.COPY -> currentInputConnection?.performContextMenuAction(android.R.id.copy)
            ToolbarAction.CUT -> currentInputConnection?.performContextMenuAction(android.R.id.cut)
            ToolbarAction.PASTE -> currentInputConnection?.performContextMenuAction(android.R.id.paste)
            ToolbarAction.SETTINGS -> showPanel(PanelMode.DASHBOARD)
            ToolbarAction.CURSOR_LEFT -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
            ToolbarAction.CURSOR_RIGHT -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
        }
    }

    /** Actions of the supplied numpad view, routed through the same
     *  handlers the keyboard rows and the toolbar use. */
    override fun onNumpad(action: NumpadView.Action, text: String?) {
        when (action) {
            NumpadView.Action.TEXT -> if (!text.isNullOrEmpty()) onKey(Key(text), false)
            NumpadView.Action.BACK -> onKey(Key("", type = KeyType.BACK), false)
            NumpadView.Action.SPACE -> onKey(Key("", type = KeyType.SPACE), false)
            NumpadView.Action.ENTER -> onKey(Key("", type = KeyType.ENTER), false)
            NumpadView.Action.LETTERS -> {
                resetTap()
                numbers = false
                refresh()
            }
            NumpadView.Action.SYMBOLS -> {
                resetTap()
                numbers = false
                symbols = true
                symbols2 = false
                refresh()
            }
            NumpadView.Action.TOGGLE_DIGITS -> {
                resetTap()
                faDigits = !faDigits
                refresh()
            }
            NumpadView.Action.CLOSE -> requestHideSelf(0)
            NumpadView.Action.SELECT_ALL ->
                currentInputConnection?.performContextMenuAction(android.R.id.selectAll)
            NumpadView.Action.COPY ->
                currentInputConnection?.performContextMenuAction(android.R.id.copy)
            NumpadView.Action.CUT ->
                currentInputConnection?.performContextMenuAction(android.R.id.cut)
            NumpadView.Action.PASTE ->
                currentInputConnection?.performContextMenuAction(android.R.id.paste)
            NumpadView.Action.LEFT -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
            NumpadView.Action.RIGHT -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
            NumpadView.Action.SETTINGS -> showPanel(PanelMode.DASHBOARD)
            NumpadView.Action.EMOJI -> showPanel(PanelMode.EMOJI)
            NumpadView.Action.GLOBE -> try {
                (getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager)
                    ?.showInputMethodPicker()
            } catch (e: Exception) {
            }
            NumpadView.Action.LANG_EN -> {
                lang = Lang.EN
                prefs.lang = lang
                symbols = false
                shift = ShiftState.OFF
                resetTap()
                refresh()
            }
            NumpadView.Action.LANG_FA -> {
                lang = Lang.FA
                prefs.lang = lang
                symbols = false
                shift = ShiftState.OFF
                resetTap()
                refresh()
            }
        }
    }

    private fun showPanel(mode: PanelMode) {
        val pv = panelView ?: return
        if (mode == PanelMode.CLIPBOARD && prefs.appLock &&
            System.currentTimeMillis() > prefs.unlockedUntil
        ) {
            val launched = try {
                startActivity(
                    android.content.Intent(this, LockActivity::class.java)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                true
            } catch (e: Exception) {
                false
            }
            if (launched) {
                android.widget.Toast.makeText(
                    this, "اول قفل را باز کن، بعد دوباره بزن", android.widget.Toast.LENGTH_SHORT,
                ).show()
                return
            }
            // if the lock screen cannot open, fall through to the panel
        }
        pv.showKaomojiTab = prefs.kaomoji
        pv.showGifTab = prefs.gifPanel
        pv.showSkinTones = prefs.skinTones
        pv.showSearchButton = prefs.emojiSearch
        pv.showFavoritesTab = prefs.emojiFavoritesOn
        pv.emojiFavorites = prefs.emojiFavorites
        pv.compactGrid = prefs.emojiCompact
        pv.onFavoriteToggle = { e ->
            val favs = prefs.emojiFavorites
            prefs.emojiFavorites =
                if (e in favs) favs.filter { it != e } else (favs + e).takeLast(60)
            pv.emojiFavorites = prefs.emojiFavorites
        }
        pv.emojiCounts = emojiCounts()
        pv.onRecentRemove = { e ->
            prefs.emojiRecents = prefs.emojiRecents.filter { it != e }
            emojiCounts().remove(e)
            saveEmojiCounts()
            pv.emojiRecents = prefs.emojiRecents
            pv.emojiCounts = emojiCounts()
            pv.removeFromRecentsShown(e)
        }
        pv.onRecentsClear = {
            prefs.emojiRecents = emptyList()
            emojiCounts().clear()
            saveEmojiCounts()
            pv.emojiRecents = emptyList()
            pv.emojiCounts = emojiCounts()
            pv.clearRecentsShown()
        }
        chipView?.visibility = View.GONE
        if (mode == PanelMode.CLIPBOARD) {
            if (prefs.incognito || sessionPrivate) {
                pv.clipItems = emptyList()
                pv.clipPinned = emptyList()
                pv.incognitoNote = true
            } else {
                pv.incognitoNote = false
                captureClip()
                pv.clipItems = mergedClipItems()
                pv.clipPinned = prefs.clipPinned
            }
        }
        if (mode == PanelMode.EMOJI) {
            pv.emojiRecents = prefs.emojiRecents
        }
        if (mode == PanelMode.EDIT) {
            buildEditButtons(pv)
        }
        if (mode == PanelMode.DASHBOARD) {
            buildDashboard(pv)
        }
        pv.showMode(mode)
        if (mode == PanelMode.DASHBOARD) pv.restoreDashPage(dashPageState)
        panelShown = true
        setInputView(pv)
    }

    private var dashPageState = 0

    private fun buildDashboard(pv: PanelView) {
        val tools = mutableListOf(
            DashTile("📋", "کلیپ‌بورد", DashIds.CLIP),
            DashTile("😊", "ایموجی", DashIds.EMOJI),
        )
        if (prefs.editPanel) tools += DashTile("✎", "ویرایش", DashIds.EDIT)
        if (prefs.calculator) tools += DashTile("🧮", "ماشین‌حساب", DashIds.CALC)
        if (prefs.voiceInput) tools += DashTile("🎤", "صوتی", DashIds.VOICE)
        // KBoard-style quick actions filling the tile grid (Ali's reference)
        tools += DashTile("⎘", "کپی", DashIds.COPY)
        tools += DashTile("📥", "چسباندن", DashIds.PASTE)
        tools += DashTile("⚙", "تنظیمات", DashIds.SETTINGS)
        pv.dashModel = DashModel(
            tools = tools,
            themeIds = run {
                val ids = listOf("system") + Themes.ALL.map { it.id }
                // keep the dashboard compact: curated themes, plus the active
                // Clink theme (of 183) so it stays visible/selected there
                if (prefs.theme.startsWith("clink-") && prefs.theme !in ids) {
                    ids + prefs.theme
                } else {
                    ids
                }
            },
            currentTheme = prefs.theme,
            currentThemeName = when (prefs.theme) {
                "system" -> "مطابق سیستم"
                "dynamic" -> "هماهنگ با گوشی"
                "gradient" -> "گرادیان من"
                else -> Themes.nameOf(prefs.theme)
            },
            heightPercent = prefs.heightPercent,
            pills1 = listOf(
                DashPill("ناشناس", prefs.incognito, DashIds.INCOGNITO),
                DashPill("یک‌دستی", prefs.oneHanded, DashIds.ONEHAND),
                DashPill("شناور", prefs.floating, DashIds.FLOAT),
            ),
            pills2 = listOf(
                DashPill("لرزش", prefs.keyVibration, DashIds.VIBRATION),
                DashPill("صدای کلید", prefs.keySound, DashIds.SOUND),
                DashPill("دوضربه", prefs.doubleTapAlt, DashIds.DOUBLE_TAP),
            ),
        )
    }

    private fun onDashAction(id: Int) {
        val pv = panelView ?: return
        when (id) {
            DashIds.CLIP -> showPanel(PanelMode.CLIPBOARD)
            DashIds.EMOJI -> showPanel(PanelMode.EMOJI)
            DashIds.EDIT -> showPanel(PanelMode.EDIT)
            DashIds.CALC -> showPanel(PanelMode.CALC)
            DashIds.VOICE -> startVoiceInput()
            DashIds.COPY -> {
                currentInputConnection?.performContextMenuAction(android.R.id.copy)
                showKeyboard()
            }
            DashIds.PASTE -> {
                currentInputConnection?.performContextMenuAction(android.R.id.paste)
                showKeyboard()
            }
            DashIds.INCOGNITO -> {
                prefs.incognito = !prefs.incognito
                buildDashboard(pv)
                pv.invalidate()
            }
            DashIds.ONEHAND -> {
                prefs.oneHanded = !prefs.oneHanded
                if (prefs.oneHanded) prefs.floating = false
                applyLayoutMode()
                buildDashboard(pv)
                pv.invalidate()
            }
            DashIds.FLOAT -> {
                prefs.floating = !prefs.floating
                if (prefs.floating) prefs.oneHanded = false
                applyLayoutMode()
                buildDashboard(pv)
                pv.invalidate()
            }
            DashIds.HEIGHT_PLUS -> {
                prefs.heightPercent = (prefs.heightPercent + 5).coerceAtMost(120)
                keyboardView?.requestLayout()
                buildDashboard(pv)
                pv.invalidate()
            }
            DashIds.HEIGHT_MINUS -> {
                prefs.heightPercent = (prefs.heightPercent - 5).coerceAtLeast(80)
                keyboardView?.requestLayout()
                buildDashboard(pv)
                pv.invalidate()
            }
            DashIds.VIBRATION -> {
                prefs.keyVibration = !prefs.keyVibration
                buildDashboard(pv)
                pv.invalidate()
            }
            DashIds.SOUND -> {
                prefs.keySound = !prefs.keySound
                buildDashboard(pv)
                pv.invalidate()
            }
            DashIds.DOUBLE_TAP -> {
                prefs.doubleTapAlt = !prefs.doubleTapAlt
                buildDashboard(pv)
                pv.invalidate()
            }
            DashIds.SETTINGS -> {
                val intent = Intent(this, MainActivity::class.java)
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
            }
        }
    }

    private fun onDashTheme(id: String) {
        prefs.theme = id
        refresh()
        showPanel(PanelMode.DASHBOARD)
    }

    /**
     * Conservative autocorrect: only replaces a word when it is missing from the
     * dictionary and a same-first-letter dictionary word is within a tiny edit
     * distance (fat-finger typos). Words with ZWNJ, digits or all-caps are left alone.
     */
    private var neighborCache: Map<Char, List<Char>> = emptyMap()
    private var neighborCacheLang: Lang? = null

    // the last correction applied, so one backspace can undo it seamlessly
    private var pendingOriginal: String? = null
    private var pendingCorrected: String? = null

    // Words the user has taught the keyboard: undoing a correction teaches
    // instantly; typing the same unknown word three times teaches it too.
    // Learned words are never corrected away and are valid fix targets.
    private var learnedCache: LinkedHashSet<String>? = null
    private val seenUnknown = mutableMapOf<String, Int>()

    private fun learnedSet(): LinkedHashSet<String> {
        learnedCache?.let { return it }
        val set = LinkedHashSet<String>()
        val raw = prefs.learnedWords
        if (raw.isNotEmpty()) set.addAll(raw.split('\u0001'))
        learnedCache = set
        return set
    }

    private fun learnWord(probeForm: String) {
        if (prefs.incognito || sessionPrivate) return
        if (probeForm.length < 3) return
        val set = learnedSet()
        if (!set.add(probeForm)) return
        while (set.size > 400) set.remove(set.first())
        prefs.learnedWords = set.joinToString("\u0001")
    }

    /** Count an unknown word he typed and left standing; the third time, learn it. */
    private fun noteUnknownWord(probeForm: String) {
        if (prefs.incognito || sessionPrivate) return
        if (learnedSet().contains(probeForm)) return
        if (seenUnknown.size > 500) seenUnknown.clear()
        val n = (seenUnknown[probeForm] ?: 0) + 1
        if (n >= 3) {
            seenUnknown.remove(probeForm)
            learnWord(probeForm)
        } else {
            seenUnknown[probeForm] = n
        }
    }

    /** Chars sitting next to each key on the current layout (fat-finger map). */
    private fun neighborMap(forLang: Lang): Map<Char, List<Char>> {
        if (neighborCacheLang == forLang && neighborCache.isNotEmpty()) return neighborCache
        val rows = Layouts.get(forLang, false)
        val grid = rows.map { row -> row.keys.map { it.label } }
        val map = mutableMapOf<Char, MutableList<Char>>()
        for (r in grid.indices) {
            for (c in grid[r].indices) {
                val label = grid[r][c]
                if (label.length != 1) continue
                val ch = label[0]
                val list = map.getOrPut(ch) { mutableListOf() }
                for (dr in -1..1) {
                    for (dc in -1..1) {
                        if (dr == 0 && dc == 0) continue
                        val other = grid.getOrNull(r + dr)?.getOrNull(c + dc)
                        if (other != null && other.length == 1 && other[0] != ch) {
                            if (!list.contains(other[0])) list.add(other[0])
                        }
                    }
                }
            }
        }
        neighborCache = map
        neighborCacheLang = forLang
        return map
    }

    /**
     * The smart engine (غلط‌یاب مجاورتی): a weighted edit distance where
     * swapping a letter for a NEIGHBOURING key's letter is cheap — a
     * fat-finger slip — while a random letter costs 1.0. That lets it fix
     * two slipped letters in one word, a slipped FIRST letter (the old
     * same-first-letter filter hid those completely), an extra letter
     * picked up on the way, or a transposition.
     *
     * The constants are tuned PER LANGUAGE on a typo simulator built from
     * this very layout and dictionary (thousands of generated slips),
     * scoring fix accuracy against "damage" — changing a valid word that
     * is merely missing from the dictionary. Two guards came out of that
     * tuning: a CONFIDENCE MARGIN (when two candidates score too close,
     * the word is left exactly as typed) and learned words (words he
     * taught the keyboard are valid targets too, so his own vocabulary
     * can win over the dictionary).
     */
    private fun smartFix(probe: String, dict: List<String>): String? {
        val neighbors = neighborMap(lang)
        val subCost: Float
        val transCost: Float
        val maxCost: Float
        val bonus: Float
        val margin: Float
        if (lang == Lang.FA) {
            subCost = 0.30f
            transCost = 0.70f
            maxCost = when {
                probe.length <= 3 -> 0.85f
                probe.length <= 5 -> 1.05f
                else -> 1.50f
            }
            bonus = 0.10f
            margin = 0.20f
        } else {
            subCost = 0.35f
            transCost = 0.75f
            maxCost = if (probe.length <= 5) 1.05f else 1.65f
            bonus = 0.05f
            margin = 0.30f
        }
        var best: String? = null
        var bestScore = Float.MAX_VALUE
        var secondScore = Float.MAX_VALUE
        fun consider(cand: String) {
            if (kotlin.math.abs(cand.length - probe.length) > 2) return
            val d = weightedDistance(probe, cand, neighbors, subCost, transCost)
            if (d <= 0f || d > maxCost) return
            val score = d - if (cand.firstOrNull() == probe.firstOrNull()) bonus else 0f
            if (score < bestScore - 0.001f) {
                secondScore = bestScore
                best = cand
                bestScore = score
            } else if (score < secondScore) {
                secondScore = score
            }
        }
        for (cand in dict) consider(cand)
        // his own taught words are valid targets too (same script only)
        val learned = learnedSet()
        if (learned.isNotEmpty()) {
            val dictSet = HashSet(dict)
            val probeFa = probe.firstOrNull()?.let { it in '\u0600'..'\u06FF' } ?: false
            for (cand in learned) {
                if (dictSet.contains(cand)) continue
                val candFa = cand.firstOrNull()?.let { it in '\u0600'..'\u06FF' } ?: false
                if (candFa == probeFa) consider(cand)
            }
        }
        if (best == null) return null
        // not confident enough: leave his word exactly as he typed it
        if (secondScore != Float.MAX_VALUE && bestScore + margin > secondScore) return null
        return best
    }

    /** Damerau-Levenshtein with keyboard-aware substitution costs. */
    private fun weightedDistance(
        a: String,
        b: String,
        neighbors: Map<Char, List<Char>>,
        subCost: Float,
        transCost: Float,
    ): Float {
        val n = a.length
        val m = b.length
        if (kotlin.math.abs(n - m) > 2) return 99f
        val dp = Array(n + 1) { FloatArray(m + 1) }
        for (i in 0..n) dp[i][0] = i.toFloat()
        for (j in 0..m) dp[0][j] = j.toFloat()
        for (i in 1..n) {
            for (j in 1..m) {
                val sub = when {
                    a[i - 1] == b[j - 1] -> 0f
                    neighbors[a[i - 1]]?.contains(b[j - 1]) == true -> subCost
                    else -> 1f
                }
                var v = minOf(dp[i - 1][j] + 1f, dp[i][j - 1] + 1f, dp[i - 1][j - 1] + sub)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    v = minOf(v, dp[i - 2][j - 2] + transCost)
                }
                dp[i][j] = v
            }
        }
        return dp[n][m]
    }

    private fun tryAutoCorrect(ic: InputConnection) {
        if (sessionPrivate || sessionNoCorrect) return
        try {
            val word = currentWord()
            if (word.length < 3) return
            if (word.contains('\u200C') || word.any { it.isDigit() }) return
            // a word he taught the keyboard is never touched again
            val probeForm = if (lang == Lang.EN) word.lowercase() else word
            if (learnedSet().contains(probeForm)) return
            if (lang == Lang.FA) {
                val normalized = word.replace('ي', 'ی').replace('ك', 'ک').replace('ة', 'ه')
                if (normalized != word) {
                    pendingOriginal = word
                    pendingCorrected = normalized
                    ic.deleteSurroundingText(word.length, 0)
                    ic.commitText(normalized, 1)
                    return
                }
            }
            if (lang == Lang.EN && word.length > 1 && word.all { it.isUpperCase() }) return
            val dict = if (lang == Lang.FA) Words.FA else Words.EN
            val probe = if (lang == Lang.EN) word.lowercase() else word
            if (dict.contains(probe)) return
            var fix: String? = null
            if (prefs.smartCorrect) {
                fix = smartFix(probe, dict)
            } else {
                val maxDist = if (probe.length >= 7) 2 else 1
                var bestDist = maxDist + 1
                for (cand in dict) {
                    if (cand.firstOrNull() != probe.firstOrNull()) continue
                    if (kotlin.math.abs(cand.length - probe.length) > maxDist) continue
                    val d = damerauLevenshtein(probe, cand)
                    if (d in 1..maxDist && d < bestDist) {
                        fix = cand
                        bestDist = d
                        if (d == 1) break
                    }
                }
            }
            if (fix == null) {
                // an unknown word he keeps typing is a word, not a typo
                noteUnknownWord(probe)
                return
            }
            ic.deleteSurroundingText(word.length, 0)
            val out = if (lang == Lang.EN && word.first().isUpperCase()) {
                fix.replaceFirstChar { it.uppercase() }
            } else {
                fix
            }
            // one backspace right after this restores what he actually typed
            pendingOriginal = word
            pendingCorrected = out
            ic.commitText(out, 1)
        } catch (e: Exception) {
            // autocorrect must never break typing
        }
    }

    private fun damerauLevenshtein(a: String, b: String): Int {
        val n = a.length
        val m = b.length
        if (kotlin.math.abs(n - m) > 2) return 3
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) dp[i][0] = i
        for (j in 0..m) dp[0][j] = j
        for (i in 1..n) {
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var v = minOf(dp[i - 1][j] + 1, dp[i][j - 1] + 1, dp[i - 1][j - 1] + cost)
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    v = minOf(v, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = v
            }
        }
        return dp[n][m]
    }

    private fun buildEditButtons(pv: PanelView) {
        val items = mutableListOf<Pair<String, () -> Unit>>()
        if (prefs.voiceInput) items += "🎤 تایپ صوتی" to { startVoiceInput() }
        if (prefs.undoButton) items += "↩ واگرد" to { doUndo() }
        if (prefs.calculator) items += "🧮 ماشین‌حساب" to { showPanel(PanelMode.CALC) }
        if (prefs.dateTimeInsert) {
            items += "📅 تاریخ امروز" to {
                currentInputConnection?.commitText(Jalali.todayLong(), 1)
            }
            items += "🗓 تاریخ عددی" to {
                currentInputConnection?.commitText(Jalali.todayNumeric(), 1)
            }
            items += "🕐 ساعت" to {
                currentInputConnection?.commitText(Jalali.nowTime(), 1)
            }
        }
        if (prefs.textFixer) items += "✨ اصلاح متن" to { fixSelectedText() }
        items += "انتخاب همه" to { currentInputConnection?.performContextMenuAction(android.R.id.selectAll) }
        items += "کپی" to { currentInputConnection?.performContextMenuAction(android.R.id.copy) }
        items += "برش" to { currentInputConnection?.performContextMenuAction(android.R.id.cut) }
        items += "چسباندن" to { currentInputConnection?.performContextMenuAction(android.R.id.paste) }
        items += "⬆ بالا" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_UP) }
        items += "⬇ پایین" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_DOWN) }
        items += "⬅ چپ" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT) }
        items += "➡ راست" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT) }
        items += "ابتدای خط" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_HOME) }
        items += "انتهای خط" to { sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_END) }
        items += "حذف کلمه" to { deleteWord() }
        pv.editButtons = items.map { it.first }
        editActions = items.map { it.second }
    }

    /** Clean up the selected text in place (needs a selection). */
    private fun fixSelectedText() {
        val ic = currentInputConnection ?: return
        val sel = try {
            ic.getSelectedText(0)?.toString()
        } catch (e: Exception) {
            null
        }
        if (sel.isNullOrEmpty()) {
            android.widget.Toast.makeText(
                this, "اول بخشی از متن را انتخاب کن", android.widget.Toast.LENGTH_SHORT,
            ).show()
            return
        }
        val fixed = TextFixer.fix(sel)
        if (fixed != sel) ic.commitText(fixed, 1)
    }

    override fun onCursorMove(steps: Int, rtl: Boolean) {
        val ic = currentInputConnection ?: return
        if (steps == 0) return
        val et = try {
            ic.getExtractedText(android.view.inputmethod.ExtractedTextRequest(), 0)
        } catch (e: Exception) {
            null
        }
        if (et?.text != null) {
            val cur = et.selectionStart.coerceAtLeast(0)
            val target = (cur + if (rtl) -steps else steps).coerceIn(0, et.text.length)
            if (target != cur) ic.setSelection(target, target)
        } else {
            val code = if (steps > 0) {
                KeyEvent.KEYCODE_DPAD_RIGHT
            } else {
                KeyEvent.KEYCODE_DPAD_LEFT
            }
            repeat(kotlin.math.abs(steps).coerceAtMost(30)) { sendDownUpKeyEvents(code) }
        }
    }

    private fun doUndo() {
        if (undoBuffer.isEmpty()) return
        currentInputConnection?.commitText(undoBuffer, 1)
        undoBuffer = ""
    }

    private fun deleteWord() {
        val ic = currentInputConnection ?: return
        val before = ic.getTextBeforeCursor(48, 0)?.toString() ?: return
        var i = before.length
        while (i > 0 && before[i - 1] == ' ') i--
        while (i > 0 && before[i - 1].isLetterOrDigit()) i--
        val n = before.length - i
        if (n <= 0) return
        if (prefs.undoButton) undoBuffer = (before.substring(i) + undoBuffer).take(200)
        ic.deleteSurroundingText(n, 0)
    }

    private fun startVoiceInput() {
        try {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            val voice = imm.inputMethodList.firstOrNull { it.id.contains("voice", ignoreCase = true) }
            if (voice != null && Build.VERSION.SDK_INT >= 28) {
                switchInputMethod(voice.id)
            } else {
                imm.showInputMethodPicker()
            }
        } catch (e: Exception) {
            // no voice IME available
        }
    }

    // ------------------------------------------------------------ emoji search / suggestions

    private fun enterSearch() {
        searchMode = true
        searchQuery = ""
        showKeyboard()
        stripView?.visibility = View.VISIBLE
        updateSearchStrip()
    }

    private fun exitSearch() {
        if (searchMode) {
            searchMode = false
            searchQuery = ""
            searchTargetGif = false
        }
        stripView?.visibility = View.GONE
    }

    private fun updateSearchStrip() {
        stripReplacesWord = false
        if (searchTargetGif) {
            stripView?.items = emptyList()
            stripView?.hintText = if (searchQuery.isEmpty()) {
                "اسم GIF را بنویس و Enter بزن…"
            } else {
                "جستجوی GIF: $searchQuery — Enter = جستجو"
            }
            return
        }
        val q = searchQuery
        val results = if (q.isEmpty()) {
            emptyList()
        } else {
            EmojiData.KEYWORDS.entries
                .filter { it.key.contains(q) }
                .flatMap { it.value }
                .distinct()
                .take(8)
        }
        stripView?.items = results
        stripView?.hintText = if (q.isEmpty()) "اسم ایموجی را بنویس…" else "جستجو: $q"
    }

    private fun currentWord(): String {
        val ic = currentInputConnection ?: return ""
        val before = ic.getTextBeforeCursor(24, 0)?.toString() ?: return ""
        var i = before.length
        while (i > 0 && before[i - 1].isLetter()) i--
        return before.substring(i)
    }

    private fun updateWordSuggestion() {
        if (searchMode) return
        val strip = stripView ?: return
        if (!prefs.emojiWordSuggest) {
            strip.visibility = View.GONE
            return
        }
        val matches = EmojiData.KEYWORDS[currentWord()]
        if (matches != null) {
            stripReplacesWord = true
            strip.items = matches
            strip.hintText = ""
            strip.visibility = View.VISIBLE
        } else {
            stripReplacesWord = false
            strip.visibility = View.GONE
        }
    }

    // ------------------------------------------------------------ layout modes

    private fun applyLayoutMode() {
        val root = rootView ?: return
        // the IME window's own width (in split-screen it is NOT the display's)
        val w = if (root.width > 0) root.width else resources.displayMetrics.widthPixels
        var left = 0
        var right = 0
        var bottom = 0
        if (prefs.oneHanded) {
            val pad = (w * 0.16f).toInt()
            if (prefs.oneHandedSide == "right") left = pad else right = pad
        } else if (prefs.floating) {
            val pad = (w * 0.10f).toInt()
            left = pad
            right = pad
            bottom = (90 * resources.displayMetrics.density).toInt()
        }
        root.setPadding(left, root.paddingTop, right, root.paddingBottom)
        bottomSpacer?.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, bottom
        )
        bottomSpacer?.visibility = if (bottom > 0) View.VISIBLE else View.GONE
    }

    /** While a panel is open, the system Back key returns to the typing page
     *  instead of closing the whole keyboard. The same applies to the dialer
     *  and symbols pages (Ali): Back there returns to the letters page. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && panelShown) return true
        if (keyCode == KeyEvent.KEYCODE_BACK && (numbers || symbols)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && panelShown) {
            showKeyboard()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_BACK && (numbers || symbols)) {
            numbers = false
            symbols = false
            symbols2 = false
            refresh()
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    private fun showKeyboard() {
        panelShown = false
        if (numbers) numpadView?.let { setInputView(it) } else rootView?.let { setInputView(it) }
        numpadShown = numbers
        refresh()
    }

    // ------------------------------------------------------------ GIF (Tenor)

    private var gifResults: List<Pair<String, String>> = emptyList() // preview -> full
    private var gifLoaded = false

    private fun enterGifSearch() {
        searchMode = true
        searchTargetGif = true
        searchQuery = ""
        showKeyboard()
        stripView?.visibility = View.VISIBLE
        updateSearchStrip()
    }

    private fun onGifTabShown() {
        val pv = panelView ?: return
        if (prefs.gifKey.isBlank()) {
            pv.gifMessage = "برای GIF یک کلید رایگان Tenor لازم است.\n" +
                "از console.cloud.google.com بساز\n" +
                "و در تنظیمات برنامه، بخش «کلید GIF» بگذار."
            return
        }
        if (!gifLoaded) loadGifTrending()
    }

    private fun httpGet(url: String): String? = try {
        val conn = java.net.URL(url).openConnection() as java.net.HttpURLConnection
        conn.connectTimeout = 9000
        conn.readTimeout = 9000
        conn.setRequestProperty("User-Agent", "PersianKeyboard")
        if (conn.responseCode in 200..299) {
            conn.inputStream.bufferedReader().use { it.readText() }
        } else {
            null
        }
    } catch (e: Exception) {
        null
    }

    private var tenorGen = 0

    private fun fetchTenor(endpoint: String, query: String?) {
        val pv = panelView ?: return
        pv.gifMessage = "… در حال بارگذاری"
        pv.gifThumbs = emptyList()
        // generation guard (same pattern as fetchTranslate): without it,
        // two overlapping searches race and the slower, older one can land
        // last and show its results under the newer query
        val gen = ++tenorGen
        Thread {
            val key = java.net.URLEncoder.encode(prefs.gifKey.trim(), "UTF-8")
            val url = if (query == null) {
                "https://tenor.googleapis.com/v2/featured?key=$key&limit=24&media_filter=tinygif,gif"
            } else {
                val q = java.net.URLEncoder.encode(query, "UTF-8")
                "https://tenor.googleapis.com/v2/search?q=$q&key=$key&limit=24&media_filter=tinygif,gif"
            }
            val json = httpGet(url)
            val results = mutableListOf<Pair<String, String>>()
            if (json != null) {
                try {
                    val arr = org.json.JSONObject(json).getJSONArray("results")
                    for (i in 0 until arr.length()) {
                        val formats = arr.getJSONObject(i).getJSONObject("media_formats")
                        val preview = formats.getJSONObject("tinygif").getString("url")
                        val full = formats.optJSONObject("gif")?.getString("url") ?: preview
                        results += preview to full
                    }
                } catch (e: Exception) {
                    // malformed response: handled by the empty-results message below
                }
            }
            val thumbs = results.map { (preview, _) ->
                try {
                    java.net.URL(preview).openStream().use {
                        android.graphics.BitmapFactory.decodeStream(it)
                    }
                } catch (e: Exception) {
                    null
                }
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                if (gen != tenorGen) return@post
                gifResults = results
                // only latch on success: one failed load used to brick the
                // tab with «چیزی پیدا نشد» until the service restarted
                gifLoaded = results.isNotEmpty()
                panelView?.gifThumbs = thumbs
                panelView?.gifMessage = if (results.isEmpty()) {
                    "چیزی پیدا نشد. کلید API یا اینترنت را بررسی کن."
                } else {
                    null
                }
            }
        }.start()
    }

    private fun loadGifTrending() = fetchTenor("featured", null)

    private fun searchGif(q: String) = fetchTenor("search", q)

    private fun sendGif(index: Int) {
        val ic = currentInputConnection ?: return
        val full = gifResults.getOrNull(index)?.second ?: return
        android.widget.Toast.makeText(this, "… در حال ارسال GIF", android.widget.Toast.LENGTH_SHORT).show()
        Thread {
            val file = try {
                val dir = java.io.File(cacheDir, "gifs").apply { mkdirs() }
                val f = java.io.File(dir, "gif_${System.currentTimeMillis()}.gif")
                java.net.URL(full).openStream().use { input ->
                    f.outputStream().use { out -> input.copyTo(out) }
                }
                // sent GIFs used to accumulate in the cache forever;
                // keep only the newest few
                dir.listFiles()
                    ?.sortedByDescending { it.lastModified() }
                    ?.drop(10)
                    ?.forEach { it.delete() }
                f
            } catch (e: Exception) {
                null
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                var sent = false
                val info = currentInputEditorInfo
                val conn = currentInputConnection
                if (file != null && info != null && conn != null) {
                    try {
                        val uri = androidx.core.content.FileProvider.getUriForFile(
                            this, packageName + ".fileprovider", file,
                        )
                        try {
                            grantUriPermission(
                                info.packageName, uri,
                                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        } catch (e: Exception) {
                            // some editors do not need the grant
                        }
                        val content = androidx.core.view.inputmethod.InputContentInfoCompat(
                            uri,
                            android.content.ClipDescription("GIF", arrayOf("image/gif")),
                            null,
                        )
                        sent = androidx.core.view.inputmethod.InputConnectionCompat
                            .commitContent(conn, info, content, 0, null)
                    } catch (e: Exception) {
                        sent = false
                    }
                }
                if (!sent) {
                    // the editor does not accept rich content: send the link instead
                    conn?.commitText(full, 1)
                }
            }
        }.start()
    }

    // ------------------------------------------------------------ translate

    private var translateSrc = ""
    private var translateGen = 0
    private var translateFromSelection = false
    private var translateFaToEn = true

    private fun openTranslate() {
        val ic = currentInputConnection ?: return
        val sel = try {
            ic.getSelectedText(0)?.toString()
        } catch (e: Exception) {
            null
        }
        if (!sel.isNullOrBlank()) {
            translateSrc = sel.trim()
            translateFromSelection = true
        } else {
            val before = try {
                ic.getTextBeforeCursor(200, 0)?.toString()
            } catch (e: Exception) {
                null
            } ?: ""
            val sentence = before.replace("\n", " ")
                .split('.', '؟', '!', '?', '؛')
                .lastOrNull { it.isNotBlank() }
                ?.trim()
                ?.takeLast(120)
                ?: ""
            if (sentence.isEmpty()) {
                android.widget.Toast.makeText(
                    this, "متنی برای ترجمه نیست؛ اول چیزی بنویس یا انتخاب کن",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
                return
            }
            translateSrc = sentence
            translateFromSelection = false
        }
        translateFaToEn = translateSrc.any { it.code in 0x600..0x6FF }
        showPanel(PanelMode.TRANSLATE)
        fetchTranslate()
    }

    private fun fetchTranslate() {
        val pv = panelView ?: return
        pv.translateSource = translateSrc
        pv.translateDirText = if (translateFaToEn) "فارسی ← انگلیسی" else "انگلیسی ← فارسی"
        pv.translateBusy = true
        pv.translateResult = ""
        val gen = ++translateGen
        val src = translateSrc
        val sl = if (translateFaToEn) "fa" else "en"
        val tl = if (translateFaToEn) "en" else "fa"
        Thread {
            val q = java.net.URLEncoder.encode(src, "UTF-8")
            val json = httpGet(
                "https://translate.googleapis.com/translate_a/single?client=gtx&sl=$sl&tl=$tl&dt=t&q=$q",
            )
            var out = ""
            if (json != null) {
                try {
                    val segments = org.json.JSONArray(json).getJSONArray(0)
                    val sb = StringBuilder()
                    for (i in 0 until segments.length()) {
                        sb.append(segments.getJSONArray(i).getString(0))
                    }
                    out = sb.toString()
                } catch (e: Exception) {
                    out = ""
                }
            }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                // a slower older request must not overwrite the newer one
                if (gen != translateGen) return@post
                panelView?.translateBusy = false
                panelView?.translateResult = if (out.isBlank()) {
                    "خطا در ترجمه؛ اینترنت را بررسی کن و دوباره بزن."
                } else {
                    out
                }
            }
        }.start()
    }

    private fun translateAction(action: String) {
        val pv = panelView ?: return
        val ic = currentInputConnection ?: return
        when (action) {
            "swap" -> {
                translateFaToEn = !translateFaToEn
                fetchTranslate()
            }
            "replace", "insert" -> {
                val result = pv.translateResult
                if (pv.translateBusy || result.isBlank() || result.startsWith("خطا")) return
                if (translateFromSelection) {
                    ic.commitText(result, 1)
                } else if (action == "replace") {
                    ic.deleteSurroundingText(translateSrc.length, 0)
                    ic.commitText(result, 1)
                } else {
                    ic.commitText(result, 1)
                }
                showKeyboard()
            }
        }
    }

    // ------------------------------------------------------------ emoji usage counts

    private var emojiCountsCache: MutableMap<String, Int>? = null

    /** How often each emoji was used — Recents lead with the most-used. */
    private fun emojiCounts(): MutableMap<String, Int> {
        emojiCountsCache?.let { return it }
        val map = mutableMapOf<String, Int>()
        val raw = prefs.emojiCountsRaw
        if (raw.isNotEmpty()) {
            for (part in raw.split('\u0001')) {
                val sep = part.lastIndexOf('\u0002')
                if (sep > 0) {
                    val n = part.substring(sep + 1).toIntOrNull()
                    if (n != null) map[part.substring(0, sep)] = n
                }
            }
        }
        emojiCountsCache = map
        return map
    }

    private fun saveEmojiCounts() {
        prefs.emojiCountsRaw = emojiCounts().entries
            .joinToString("\u0001") { "${it.key}\u0002${it.value}" }
    }

    private fun bumpEmojiCount(e: String) {
        val map = emojiCounts()
        map[e] = (map[e] ?: 0) + 1
        if (map.size > 200) {
            val keep = map.entries.sortedByDescending { it.value }.take(160)
            map.clear()
            keep.forEach { map[it.key] = it.value }
        }
        saveEmojiCounts()
        panelView?.emojiCounts = map
    }

    /**
     * The quick strip's emojis: most-used first (ties keep recents order, the
     * same rule as the flagship Recents tab). Refreshed only when the keyboard
     * opens, so the strip never reshuffles under the user's finger mid-typing.
     */
    private fun topEmojis(): List<String> {
        val counts = emojiCounts()
        val base = prefs.emojiRecents.ifEmpty {
            listOf("❤️", "🙏", "😂", "👍", "🌹", "😊", "🔥", "✨", "💔", "🤣")
        }
        return base.sortedByDescending { counts[it] ?: 0 }.take(10)
    }

    private fun updateEmojiStrip() {
        emojiStripView?.items = topEmojis()
    }

    // ------------------------------------------------------------ clipboard

    private var clipListenerRegistered = false

    private val clipChangedListener =
        ClipboardManager.OnPrimaryClipChangedListener { refreshClipChip(newCopy = true) }

    /**
     * Show or hide the paste-suggestion chip for the current clipboard
     * text. It used to be evaluated only in onStartInputView, so a copy
     * made while the keyboard was already open — or in an app that never
     * restarts its input view — never produced a suggestion (Ali: «بعضی
     * جاها نمایش نمیده»). A primary-clip listener now re-evaluates it the
     * moment anything is copied, and a fresh copy re-arms a suggestion
     * that was dismissed or pasted before.
     */
    private fun refreshClipChip(newCopy: Boolean = false) {
        val chip = chipView ?: return
        val cur = if (prefs.clipSuggestion && !prefs.incognito && !sessionPrivate) {
            currentClipText()
        } else {
            null
        }
        if (newCopy && cur != null) lastClipSuggested = null
        if (cur != null && cur != lastClipSuggested && !panelShown) {
            chip.text = cur
            chip.visibility = View.VISIBLE
        } else {
            chip.visibility = View.GONE
        }
    }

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
        if (prefs.incognito || sessionPrivate) return
        val cm = getSystemService(CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = cm.primaryClip
        if (prefs.clipSkipSensitive && clip != null && isSensitiveClip(clip)) return
        if (captureClipImage(cm)) return
        val current = currentClipText() ?: return
        val history = prefs.clipHistory
        if (history.firstOrNull() == current) return
        // keep the parallel capture-time list in sync for the retention rule
        val now = System.currentTimeMillis()
        val times = prefs.clipTimes
        val kept = history.mapIndexed { i, item -> item to (times.getOrNull(i) ?: now) }
            .filter { it.first != current }
        val merged = (listOf(current to now) + kept).take(50)
        prefs.clipHistory = merged.map { it.first }
        prefs.clipTimes = merged.map { it.second }
        pruneClipRetention()
    }

    /**
     * FrostKeys' clipboard retention: unpinned entries older than the set
     * window are dropped. If the time list ever falls out of sync with the
     * history (other writers), it is re-based to now instead of deleting
     * on wrong evidence.
     */
    private fun pruneClipRetention() {
        val hours = prefs.clipRetentionHours
        if (hours <= 0) return
        val history = prefs.clipHistory
        var times = prefs.clipTimes
        if (times.size != history.size) {
            prefs.clipTimes = List(history.size) { System.currentTimeMillis() }
            return
        }
        val cutoff = System.currentTimeMillis() - hours * 3600_000L
        val pinned = prefs.clipPinned.toSet()
        val kept = history.mapIndexed { i, item -> item to times[i] }
            .filter { it.second >= cutoff || it.first in pinned }
        if (kept.size != history.size) {
            prefs.clipHistory = kept.map { it.first }
            prefs.clipTimes = kept.map { it.second }
        }
    }

    /** Clips the copying app marked sensitive (Android 13+), e.g. one-time codes and passwords. */
    private fun isSensitiveClip(clip: android.content.ClipData): Boolean = try {
        android.os.Build.VERSION.SDK_INT >= 33 &&
            clip.description?.extras?.getBoolean(
                android.content.ClipDescription.EXTRA_IS_SENSITIVE, false,
            ) == true
    } catch (e: Exception) {
        false
    }

    /**
     * If the clipboard holds an image, copy it into private storage and
     * file it in the history (entry = CLIP_IMAGE_PREFIX + file name; the
     * name is a hash of the bytes, so copying the same image twice files
     * it once). The copy is downscaled — the panel shows a thumbnail and
     * pasting sends this file.
     */
    private var clipImageBusy = false
    private var lastClipImageUri: String? = null
    private var lastClipImageEntry: String? = null

    private fun captureClipImage(cm: ClipboardManager): Boolean {
        if (!prefs.clipImages) return false
        val uri = try {
            val clip = cm.primaryClip ?: return false
            if (clip.itemCount == 0) return false
            clip.getItemAt(0)?.uri ?: return false
        } catch (e: Exception) {
            return false
        }
        val uriStr = uri.toString()
        // the same image is still on the clipboard (the common case on
        // every keyboard open): it is already filed — just keep it at the
        // front of the history instead of re-reading its megabytes
        val known = lastClipImageEntry
        if (uriStr == lastClipImageUri && known != null) {
            val history = prefs.clipHistory
            if (history.firstOrNull() != known) {
                prefs.clipHistory =
                    (listOf(known) + history.filter { it != known }).take(50)
            }
            return true
        }
        val mime = try {
            contentResolver.getType(uri)
        } catch (e: Exception) {
            null
        } ?: return false
        if (!mime.startsWith("image/")) return false
        if (clipImageBusy) return true
        clipImageBusy = true
        // the byte read + hash + decode + file write used to run on the
        // main thread on EVERY keyboard open while an image sat on the
        // clipboard — a visible hitch (audit finding); now it is async
        Thread { storeClipImage(uri, uriStr) }.start()
        return true
    }

    /** Background half of captureClipImage: read, hash, downscale, file. */
    private fun storeClipImage(uri: android.net.Uri, uriStr: String) {
        try {
            val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return
            if (bytes.isEmpty() || bytes.size > 12 * 1024 * 1024) return
            val name = java.security.MessageDigest.getInstance("MD5")
                .digest(bytes).joinToString("") { "%02x".format(it) } + ".jpg"
            val dir = java.io.File(filesDir, "clips").apply { mkdirs() }
            val file = java.io.File(dir, name)
            if (!file.exists()) {
                val bmp = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: return
                val scale = minOf(1f, 1024f / maxOf(bmp.width, bmp.height))
                val out = if (scale < 1f) {
                    android.graphics.Bitmap.createScaledBitmap(
                        bmp,
                        (bmp.width * scale).toInt().coerceAtLeast(1),
                        (bmp.height * scale).toInt().coerceAtLeast(1),
                        true,
                    )
                } else {
                    bmp
                }
                java.io.FileOutputStream(file).use {
                    out.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it)
                }
            }
            val entry = CLIP_IMAGE_PREFIX + name
            val history = prefs.clipHistory
            if (history.firstOrNull() != entry) {
                prefs.clipHistory =
                    (listOf(entry) + history.filter { it != entry }).take(50)
            }
            pruneClipImages()
            lastClipImageUri = uriStr
            lastClipImageEntry = entry
            panelView?.post { panelView?.invalidate() }
        } catch (e: Exception) {
            // clipboard images are a bonus; never disturb typing
        } finally {
            clipImageBusy = false
        }
    }

    /** Delete stored clip images that are no longer in the history or pinned. */
    private fun pruneClipImages() {
        try {
            val keep = (prefs.clipHistory + prefs.clipPinned)
                .mapNotNull { clipImageName(it) }.toSet()
            java.io.File(filesDir, "clips").listFiles()?.forEach { f ->
                if (f.name !in keep) f.delete()
            }
        } catch (e: Exception) {
        }
    }

    /** Paste a stored clipboard image into the editor (same path as GIFs). */
    private fun sendClipImage(name: String) {
        val file = java.io.File(filesDir, "clips/$name")
        if (!file.exists()) return
        val info = currentInputEditorInfo
        val conn = currentInputConnection
        var sent = false
        if (info != null && conn != null) {
            try {
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    this, packageName + ".fileprovider", file,
                )
                try {
                    grantUriPermission(
                        info.packageName, uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                } catch (e: Exception) {
                }
                val content = androidx.core.view.inputmethod.InputContentInfoCompat(
                    uri,
                    android.content.ClipDescription("image", arrayOf("image/jpeg")),
                    null,
                )
                sent = androidx.core.view.inputmethod.InputConnectionCompat
                    .commitContent(conn, info, content, 0, null)
            } catch (e: Exception) {
                sent = false
            }
        }
        if (!sent) {
            android.widget.Toast.makeText(
                this, "این برنامه تصویر از کلیپ‌بورد قبول نمی‌کند",
                android.widget.Toast.LENGTH_SHORT,
            ).show()
        }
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
        // emoji search mode: typed letters build the query instead of text
        if (searchMode) {
            when (key.type) {
                KeyType.CHAR -> {
                    if (!useAlt) {
                        searchQuery += key.label
                        updateSearchStrip()
                    }
                    return
                }
                KeyType.BACK -> {
                    if (searchQuery.isEmpty()) exitSearch() else {
                        searchQuery = searchQuery.dropLast(1)
                        updateSearchStrip()
                    }
                    return
                }
                KeyType.SPACE -> {
                    if (searchTargetGif) {
                        searchQuery += " "
                        updateSearchStrip()
                    } else {
                        exitSearch()
                    }
                    return
                }
                KeyType.ENTER -> {
                    if (searchTargetGif) {
                        val q = searchQuery.trim()
                        exitSearch()
                        if (q.isNotEmpty()) {
                            showPanel(PanelMode.EMOJI)
                            panelView?.openGifTab()
                            searchGif(q)
                        }
                    } else {
                        exitSearch()
                    }
                    return
                }
                else -> Unit
            }
        }
        if (key.type != KeyType.BACK) {
            pendingOriginal = null
            pendingCorrected = null
        }
        when (key.type) {
            KeyType.CHAR -> {
                // sentence punctuation also closes a word: correct it first,
                // not only on space, so the fix feels invisible
                if (prefs.autoCorrect && !useAlt && !symbols &&
                    key.label.length == 1 && key.label[0] in ".,!?;:،؛؟"
                ) {
                    tryAutoCorrect(ic)
                }
                // double-tap: ص then ص again quickly becomes ض
                if (prefs.doubleTapAlt && !useAlt && !symbols && shift == ShiftState.OFF && key.alt != null) {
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
                // auto-spacing: after ، ؛ ؟ a following letter gets its space (Persian)
                if (prefs.autoSpacing && lang == Lang.FA && !useAlt && !symbols) {
                    val prev = ic.getTextBeforeCursor(1, 0)?.toString()
                    if (prev == "،" || prev == "؛" || prev == "؟") {
                        ic.commitText(" ", 1)
                    }
                }
                var autoCap = false
                if (prefs.autoCapitalize && lang == Lang.EN && shift == ShiftState.OFF && !symbols && !useAlt) {
                    val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
                    autoCap = before.isEmpty() || before.endsWith(". ") || before.endsWith("? ") ||
                        before.endsWith("! ") || before.endsWith("\n") || before == "\n"
                }
                val shifted = (shift != ShiftState.OFF || autoCap) && !symbols
                val text = when {
                    useAlt -> key.alt ?: key.label
                    shifted && lang == Lang.EN -> key.label.uppercase()
                    shifted && lang == Lang.FA -> key.alt ?: key.label
                    else -> key.label
                }
                ic.commitText(text, 1)
                updateWordSuggestion()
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
                    numbers = false
                    symbols2 = false
                    shift = ShiftState.OFF
                    resetTap()
                    refresh()
                } else {
                    // text shortcut: the word before the cursor expands
                    if (prefs.textShortcuts) {
                        val word = currentWord()
                        val expansion = prefs.shortcuts.firstOrNull { it.first == word }?.second
                        if (expansion != null && word.isNotEmpty()) {
                            ic.deleteSurroundingText(word.length, 0)
                            ic.commitText(expansion, 1)
                            ic.commitText(" ", 1)
                            resetTap()
                            return
                        }
                    }
                    // double space becomes ". "
                    if (prefs.doubleSpacePeriod) {
                        val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
                        if (before.length == 2 && before[1] == ' ' && (before[0].isLetterOrDigit())) {
                            ic.deleteSurroundingText(1, 0)
                            ic.commitText(". ", 1)
                            if (prefs.autoCapitalize && lang == Lang.EN && shift == ShiftState.OFF) {
                                shift = ShiftState.ONCE
                                refresh()
                            }
                            resetTap()
                            return
                        }
                    }
                    if (prefs.autoCorrect) tryAutoCorrect(ic)
                    ic.commitText(" ", 1)
                    resetTap()
                    stripView?.visibility = View.GONE
                }
            }

            KeyType.BACK -> {
                // seamless undo: one backspace right after an auto-correction
                // restores the word exactly as it was typed
                val orig = pendingOriginal
                val corr = pendingCorrected
                pendingOriginal = null
                pendingCorrected = null
                if (orig != null && corr != null) {
                    val tail = try {
                        ic.getTextBeforeCursor(corr.length + 1, 0)?.toString()
                    } catch (e: Exception) {
                        null
                    } ?: ""
                    val trailing = when {
                        tail == corr -> ""
                        tail.length == corr.length + 1 && tail.startsWith(corr) ->
                            tail.substring(corr.length)
                        else -> null
                    }
                    if (trailing != null &&
                        (trailing.isEmpty() || trailing == " " || trailing in ".,!?;:،؛؟")
                    ) {
                        ic.deleteSurroundingText(corr.length + trailing.length, 0)
                        ic.commitText(orig + trailing, 1)
                        // undoing a correction teaches the keyboard his word
                        learnWord(if (lang == Lang.EN) orig.lowercase() else orig)
                        resetTap()
                        if (!searchMode) stripView?.visibility = View.GONE
                        return
                    }
                }
                resetTap()
                val selected = ic.getSelectedText(0)
                if (prefs.undoButton) {
                    val gone = if (!selected.isNullOrEmpty()) {
                        selected.toString()
                    } else {
                        ic.getTextBeforeCursor(1, 0)?.toString() ?: ""
                    }
                    if (gone.isNotEmpty()) undoBuffer = (gone + undoBuffer).take(200)
                }
                if (!selected.isNullOrEmpty()) ic.commitText("", 1)
                else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                if (!searchMode) stripView?.visibility = View.GONE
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
                if (numbers) {
                    // on the numbers page this key is the way back to letters
                    numbers = false
                } else {
                    symbols = !symbols
                }
                symbols2 = false
                shift = ShiftState.OFF
                refresh()
            }

            KeyType.SYMBOLS2 -> {
                resetTap()
                if (numbers) {
                    // the @?! key on the numbers page: jump to the symbols page
                    numbers = false
                    symbols = true
                    symbols2 = false
                } else {
                    // the =\ key: flip between the two symbol sub-pages
                    symbols2 = !symbols2
                }
                refresh()
            }

            KeyType.DIGITS -> {
                // the ۱۲۳۴/1234 key on the numbers page: flip the pad's
                // digits between Persian and English (default English)
                resetTap()
                faDigits = !faDigits
                refresh()
            }

            KeyType.NUMBERS -> {
                resetTap()
                numbers = true
                symbols = false
                symbols2 = false
                shift = ShiftState.OFF
                refresh()
            }

            KeyType.LANG -> {
                resetTap()
                lang = if (lang == Lang.FA) Lang.EN else Lang.FA
                prefs.lang = lang
                symbols = false
                numbers = false
                symbols2 = false
                shift = ShiftState.OFF
                refresh()
            }
        }
    }

    /** Delete one visible glyph before the cursor (a whole emoji, not half). */
    private fun deleteOneGlyph() {
        val ic = currentInputConnection ?: return
        val before = try {
            ic.getTextBeforeCursor(16, 0)?.toString()
        } catch (e: Exception) {
            null
        } ?: ""
        if (before.isEmpty()) return
        var n = 0
        try {
            // grapheme clusters: ZWJ families, skin tones, flags, keycaps
            // and variation selectors delete as one unit, not code unit by unit
            val bi = java.text.BreakIterator.getCharacterInstance()
            bi.setText(before)
            val end = bi.last()
            val start = bi.previous()
            if (start != java.text.BreakIterator.DONE && end > start) n = end - start
        } catch (e: Exception) {
            n = 0
        }
        if (n <= 0) {
            val last = before.length - 1
            n = if (last >= 1 && before[last - 1].isHighSurrogate() &&
                before[last].isLowSurrogate()
            ) {
                2
            } else {
                1
            }
        }
        onDeleteChars(n)
    }

    override fun onDeleteChars(count: Int) {
        val ic = currentInputConnection ?: return
        if (count <= 0) return
        pendingOriginal = null
        pendingCorrected = null
        if (searchMode) {
            // drag-delete while searching edits the query, not the document
            repeat(count) {
                if (searchQuery.isEmpty()) {
                    exitSearch()
                    return
                }
                searchQuery = searchQuery.dropLast(1)
            }
            updateSearchStrip()
            return
        }
        if (prefs.undoButton) {
            val gone = ic.getTextBeforeCursor(count, 0)?.toString() ?: ""
            if (gone.isNotEmpty()) undoBuffer = (gone + undoBuffer).take(200)
        }
        ic.deleteSurroundingText(count, 0)
        resetTap()
    }

    override fun onGlide(chars: List<String>) {
        val ic = currentInputConnection ?: return
        if (chars.size < 2) return
        pendingOriginal = null
        pendingCorrected = null
        val dict = if (lang == Lang.FA) Words.FA else Words.EN
        val input = chars.map { it.lowercase() }
        var best: String? = null
        var bestScore = 0.0
        for (word in dict) {
            val w = word.map { it.toString().lowercase() }
            if (w.first() != input.first()) continue
            val lcs = lcsLength(input, w)
            var score = lcs.toDouble() / maxOf(input.size, w.size)
            if (w.last() == input.last()) score += 0.15
            if (score > bestScore) {
                bestScore = score
                best = word
            }
        }
        val chosen = best ?: return
        if (bestScore < 0.5) return
        var out = chosen
        if (lang == Lang.EN && shift != ShiftState.OFF) {
            out = out.replaceFirstChar { it.uppercase() }
        }
        ic.commitText("$out ", 1)
        resetTap()
        if (shift == ShiftState.ONCE) {
            shift = ShiftState.OFF
            refresh()
        }
    }

    private fun lcsLength(a: List<String>, b: List<String>): Int {
        val dp = IntArray(b.size + 1)
        for (i in 1..a.size) {
            var prev = 0
            for (j in 1..b.size) {
                val tmp = dp[j]
                dp[j] = if (a[i - 1] == b[j - 1]) prev + 1 else maxOf(dp[j], dp[j - 1])
                prev = tmp
            }
        }
        return dp[b.size]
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
        const val DASH_CLIP = 1
        const val DASH_EMOJI = 2
        const val DASH_EDIT = 3
        const val DASH_CALC = 4
        const val DASH_THEME = 5
        const val DASH_INCOGNITO = 6
        const val DASH_ONEHAND = 7
        const val DASH_FLOAT = 8
        const val DASH_HEIGHT = 9
        const val DASH_SETTINGS = 10
        private const val DOUBLE_TAP_MS = 400L
    }
}
