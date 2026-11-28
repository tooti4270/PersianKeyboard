package ir.keyboard.persian

import android.content.res.Configuration
import android.graphics.Typeface
import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo

class KeyboardService : InputMethodService(), KeyboardView.Listener {

    private lateinit var prefs: Prefs
    private var keyboardView: KeyboardView? = null

    private var lang = Lang.FA
    private var symbols = false
    private var shift = ShiftState.OFF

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
        val view = KeyboardView(this)
        view.listener = this
        keyboardView = view
        refresh()
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        symbols = false
        shift = ShiftState.OFF
        refresh()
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
        keyboardView?.setState(
            rows = Layouts.get(lang, symbols),
            theme = currentTheme(),
            lang = lang,
            symbols = symbols,
            shiftState = shift,
            typeface = if (lang == Lang.FA) persianTypeface else englishTypeface,
        )
    }

    override fun onKey(key: Key, useAlt: Boolean) {
        val ic = currentInputConnection ?: return
        when (key.type) {
            KeyType.CHAR -> {
                val shifted = shift != ShiftState.OFF && !symbols
                val text = when {
                    useAlt -> key.alt ?: key.label
                    shifted && lang == Lang.EN -> key.label.uppercase()
                    shifted && lang == Lang.FA -> key.alt ?: key.label
                    else -> key.label
                }
                ic.commitText(text, 1)
                if (shift == ShiftState.ONCE) {
                    shift = ShiftState.OFF
                    refresh()
                }
            }

            KeyType.SPACE -> ic.commitText(" ", 1)

            KeyType.BACK -> {
                val selected = ic.getSelectedText(0)
                if (!selected.isNullOrEmpty()) ic.commitText("", 1)
                else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            }

            KeyType.ENTER -> handleEnter()

            KeyType.SHIFT -> {
                shift = when (shift) {
                    ShiftState.OFF -> ShiftState.ONCE
                    ShiftState.ONCE -> ShiftState.LOCK
                    ShiftState.LOCK -> ShiftState.OFF
                }
                refresh()
            }

            KeyType.SYMBOLS -> {
                symbols = !symbols
                shift = ShiftState.OFF
                refresh()
            }

            KeyType.LANG -> {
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
}
