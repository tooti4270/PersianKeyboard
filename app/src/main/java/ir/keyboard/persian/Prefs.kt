package ir.keyboard.persian

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("keyboard", Context.MODE_PRIVATE)

    /** "system", "light" or "dark" */
    var theme: String
        get() = sp.getString("theme", "system") ?: "system"
        set(value) = sp.edit().putString("theme", value).apply()

    var lang: Lang
        get() = if (sp.getString("lang", "fa") == "en") Lang.EN else Lang.FA
        set(value) = sp.edit().putString("lang", if (value == Lang.EN) "en" else "fa").apply()

    /** Clipboard history, most recent first. Items are joined with \u0001. */
    var clipHistory: List<String>
        get() = sp.getString("clip_history", "")
            ?.split("\u0001")
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        set(value) = sp.edit().putString("clip_history", value.joinToString("\u0001")).apply()

    /** Pinned clipboard items, shown in their own section and never auto-removed. */
    var clipPinned: List<String>
        get() = sp.getString("clip_pinned", "")
            ?.split("\u0001")
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        set(value) = sp.edit().putString("clip_pinned", value.joinToString("\u0001")).apply()

    /** Recently used emojis, most recent first. */
    var emojiRecents: List<String>
        get() = sp.getString("emoji_recents", "")
            ?.split("\u0001")
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        set(value) = sp.edit().putString("emoji_recents", value.joinToString("\u0001")).apply()

    /** Emoji usage counts: "emoji\u0002N" entries joined with \u0001. */
    var emojiCountsRaw: String
        get() = sp.getString("emoji_counts", "") ?: ""
        set(v) = sp.edit().putString("emoji_counts", v).apply()

    /** Emojis he pinned as favorites (long-press in the emoji panel). */
    var emojiFavorites: List<String>
        get() = sp.getString("emoji_favorites", "")
            ?.split("\u0001")
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        set(value) = sp.edit().putString("emoji_favorites", value.joinToString("\u0001")).apply()

    /** تب ایموجی‌های موردعلاقه (ستاره‌دارها، با نگه‌داشتن روی ایموجی) */
    var emojiFavoritesOn: Boolean
        get() = bool("f_emoji_favorites")
        set(v) = boolSet("f_emoji_favorites", v)

    /** شبکهٔ فشردهٔ ایموجی (ستون‌های بیشتر، خانه‌های کوچک‌تر) */
    var emojiCompact: Boolean
        get() = bool("f_emoji_compact")
        set(v) = boolSet("f_emoji_compact", v)

    /** ذخیره و چسباندن تصویرهای کپی‌شده در کلیپ‌بورد */
    var clipImages: Boolean
        get() = bool("f_clip_images")
        set(v) = boolSet("f_clip_images", v)

    /** کلیپ‌های حساس (مثل رمزها) در تاریخچه ذخیره نشوند */
    var clipSkipSensitive: Boolean
        get() = bool("f_clip_sensitive")
        set(v) = boolSet("f_clip_sensitive", v)

    /** بعد از چسباندن از کلیپ‌بورد، پنل باز بماند */
    var clipStay: Boolean
        get() = bool("f_clip_stay")
        set(v) = boolSet("f_clip_stay", v)

    // ---------------------------------------------------------------
    // Feature toggles — everything OFF by default (Ali's rule:
    // nothing is enabled unless he turns it on in settings).
    // ---------------------------------------------------------------

    private fun bool(key: String, def: Boolean = false) = sp.getBoolean(key, def)
    private fun boolSet(key: String, v: Boolean) = sp.edit().putBoolean(key, v).apply()

    /** پیشنهاد کلیپ‌بورد بالای کیبورد */
    var clipSuggestion: Boolean
        get() = bool("f_clip_suggestion")
        set(v) = boolSet("f_clip_suggestion", v)

    /** پنل ویرایش متن در نوار ابزار */
    var editPanel: Boolean
        get() = bool("f_edit_panel")
        set(v) = boolSet("f_edit_panel", v)

    /** دکمه تایپ صوتی در پنل ویرایش */
    var voiceInput: Boolean
        get() = bool("f_voice")
        set(v) = boolSet("f_voice", v)

    /** انتخاب رنگ پوست ایموجی با نگه‌داشتن */
    var skinTones: Boolean
        get() = bool("f_skin_tones")
        set(v) = boolSet("f_skin_tones", v)

    /** جستجوی ایموجی با تایپ‌کردن */
    var emojiSearch: Boolean
        get() = bool("f_emoji_search")
        set(v) = boolSet("f_emoji_search", v)

    /** پیشنهاد ایموجی بر اساس کلمه‌ای که تایپ می‌شود */
    var emojiWordSuggest: Boolean
        get() = bool("f_emoji_word")
        set(v) = boolSet("f_emoji_word", v)

    /** تب شکلک‌های متنی (کائوموجی) */
    var kaomoji: Boolean
        get() = bool("f_kaomoji")
        set(v) = boolSet("f_kaomoji", v)

    /** ماشین‌حساب */
    var calculator: Boolean
        get() = bool("f_calc")
        set(v) = boolSet("f_calc", v)

    /** میانبرهای متنی */
    var textShortcuts: Boolean
        get() = bool("f_shortcuts")
        set(v) = boolSet("f_shortcuts", v)

    /** حالت ناشناس: نه کلیپ‌بورد ذخیره می‌شود نه ایموجی‌های اخیر */
    var incognito: Boolean
        get() = bool("f_incognito")
        set(v) = boolSet("f_incognito", v)

    /** کیبورد شناور */
    var floating: Boolean
        get() = bool("f_floating")
        set(v) = boolSet("f_floating", v)

    /** حالت یک‌دستی */
    var oneHanded: Boolean
        get() = bool("f_one_handed")
        set(v) = boolSet("f_one_handed", v)

    /** اصلاح خودکار فاصله‌گذاری علائم نگارشی */
    var autoSpacing: Boolean
        get() = bool("f_auto_spacing")
        set(v) = boolSet("f_auto_spacing", v)

    /** دو فاصله پشت سر هم = نقطه */
    var doubleSpacePeriod: Boolean
        get() = bool("f_double_space")
        set(v) = boolSet("f_double_space", v)

    /** شروع خودکار جمله با حرف بزرگ (انگلیسی) */
    var autoCapitalize: Boolean
        get() = bool("f_auto_cap")
        set(v) = boolSet("f_auto_cap", v)

    /** دکمه واگرد برای برگرداندن متن پاک‌شده */
    var undoButton: Boolean
        get() = bool("f_undo")
        set(v) = boolSet("f_undo", v)

    /** پاک‌کردن با کشیدن از دکمه حذف */
    var dragDelete: Boolean
        get() = bool("f_drag_delete")
        set(v) = boolSet("f_drag_delete", v)

    /** تایپ با کشیدن انگشت (گلاید) */
    var glideTyping: Boolean
        get() = bool("f_glide")
        set(v) = boolSet("f_glide", v)

    /** تصحیح خودکار کلمه هنگام فاصله‌زدن */
    var autoCorrect: Boolean
        get() = bool("f_autocorrect")
        set(v) = boolSet("f_autocorrect", v)

    /** دوضربه روی یک حرف، جفتش را تایپ می‌کند (ص ص ← ض) — پیش‌فرض روشن */
    var doubleTapAlt: Boolean
        get() = bool("double_tap_alt", true)
        set(v) = boolSet("double_tap_alt", v)

    /** "right" or "left" — which side the one-handed keyboard sticks to */
    var oneHandedSide: String
        get() = sp.getString("one_handed_side", "right") ?: "right"
        set(v) = sp.edit().putString("one_handed_side", v).apply()

    /** Keyboard height scale, percent 80..120 */
    var heightPercent: Int
        get() = sp.getInt("height_percent", 100)
        set(v) = sp.edit().putInt("height_percent", v).apply()

    var keySound: Boolean
        get() = bool("key_sound", true)
        set(v) = boolSet("key_sound", v)

    var keyVibration: Boolean
        get() = bool("key_vibration", true)
        set(v) = boolSet("key_vibration", v)

    /** Vibration strength, percent 20..100 */
    var vibrationStrength: Int
        get() = sp.getInt("vibration_strength", 100)
        set(v) = sp.edit().putInt("vibration_strength", v).apply()

    /** Key-press sound preset: 0 = system default, 1..50 = synthesized sounds. */
    var keySoundPreset: Int
        get() = sp.getInt("key_sound_preset", 0)
        set(v) = sp.edit().putInt("key_sound_preset", v).apply()

    // ---------------------------------------------------------------
    // Batch 1 of the FrostKeys copy: fine-grained behaviour settings.
    // Display preferences that mirror FrostKeys' defaults keep the
    // current behaviour as their default; new behaviours stay OFF.
    // ---------------------------------------------------------------

    /** Long-press timeout in ms (FrostKeys: key_longpress_timeout). */
    var longPressMs: Int
        get() = sp.getInt("long_press_ms", 200)
        set(v) = sp.edit().putInt("long_press_ms", v).apply()

    /** Key-press sound volume, percent 0..100 (FrostKeys: keypress_sound_volume). */
    var soundVolume: Int
        get() = sp.getInt("sound_volume", 100)
        set(v) = sp.edit().putInt("sound_volume", v).apply()

    /** Side padding scale, percent 0..200 (FrostKeys: side_padding_scale). */
    var sidePadding: Int
        get() = sp.getInt("side_padding", 100)
        set(v) = sp.edit().putInt("side_padding", v).apply()

    /** Bottom padding scale, percent 0..200 (FrostKeys: bottom_padding_scale). */
    var bottomPadding: Int
        get() = sp.getInt("bottom_padding", 100)
        set(v) = sp.edit().putInt("bottom_padding", v).apply()

    /** Show the number row on the letters layout (FrostKeys: show_number_row). */
    var showNumberRow: Boolean
        get() = bool("show_number_row", true)
        set(v) = boolSet("show_number_row", v)

    /** Show the number row on the symbols pages (FrostKeys: show_number_row_in_symbols). */
    var showNumberRowSymbols: Boolean
        get() = bool("show_number_row_symbols", true)
        set(v) = boolSet("show_number_row_symbols", v)

    /** Show the small long-press hints on keys (FrostKeys: show_hints). */
    var showHints: Boolean
        get() = bool("show_hints", true)
        set(v) = boolSet("show_hints", v)

    /** Narrower gaps between keys (FrostKeys: narrow_key_gaps). */
    var narrowGaps: Boolean
        get() = bool("f_narrow_gaps")
        set(v) = boolSet("f_narrow_gaps", v)

    /** Space-trackpad sensitivity, percent 50..200 (FrostKeys: touchpad_sensitivity). */
    var trackpadSensitivity: Int
        get() = sp.getInt("trackpad_sensitivity", 100)
        set(v) = sp.edit().putInt("trackpad_sensitivity", v).apply()

    /** After picking an emoji, jump straight back to letters (FrostKeys: abc_after_emoji). */
    var abcAfterEmoji: Boolean
        get() = bool("f_abc_after_emoji")
        set(v) = boolSet("f_abc_after_emoji", v)

    /** Clipboard retention in hours; 0 = forever (FrostKeys: clipboard_history_retention_time). */
    var clipRetentionHours: Int
        get() = sp.getInt("clip_retention_hours", 0)
        set(v) = sp.edit().putInt("clip_retention_hours", v).apply()

    /** Capture time (epoch ms) per clipHistory entry, same order, comma-joined. */
    var clipTimes: List<Long>
        get() = sp.getString("clip_times", "")
            ?.split(",")
            ?.mapNotNull { it.toLongOrNull() }
            ?: emptyList()
        set(value) = sp.edit().putString("clip_times", value.joinToString(",")).apply()

    /** Check for a newer build each time the app opens (in-app update). */
    var autoUpdateCheck: Boolean
        get() = bool("auto_update_check", false)
        set(v) = boolSet("auto_update_check", v)

    /** Custom colors overriding the theme; 0 = use the theme's color. */
    var customBg: Int
        get() = sp.getInt("custom_bg", 0)
        set(v) = sp.edit().putInt("custom_bg", v).apply()

    var customKey: Int
        get() = sp.getInt("custom_key", 0)
        set(v) = sp.edit().putInt("custom_key", v).apply()

    var customText: Int
        get() = sp.getInt("custom_text", 0)
        set(v) = sp.edit().putInt("custom_text", v).apply()

    /** Absolute path of the user's background photo ("" = none). */
    var customBgImage: String
        get() = sp.getString("custom_bg_image", "") ?: ""
        set(v) = sp.edit().putString("custom_bg_image", v).apply()

    /** Absolute path of the user's key texture photo ("" = none). */
    var customKeyImage: String
        get() = sp.getString("custom_key_image", "") ?: ""
        set(v) = sp.edit().putString("custom_key_image", v).apply()

    /** Mechanical sound pack id (assets/sounds/<id>), from the kbsim pack set. */
    var keySoundPack: String
        get() = sp.getString("key_sound_pack", "mxblue") ?: "mxblue"
        set(v) = sp.edit().putString("key_sound_pack", v).apply()

    /** Smart autocorrect: guess fixes from neighbouring keys on the layout. */
    var smartCorrect: Boolean
        get() = sp.getBoolean("smart_correct", false)
        set(v) = sp.edit().putBoolean("smart_correct", v).apply()

    /**
     * Words the user has taught the keyboard — by undoing a correction or
     * by simply typing them repeatedly. They are never "corrected" away
     * and count as valid correction targets. Stored \u0001-joined.
     */
    var learnedWords: String
        get() = sp.getString("learned_words", "") ?: ""
        set(v) = sp.edit().putString("learned_words", v).apply()

    /** Key letter font: default | vazir | shabnam | sahel | samim. */
    var keyFont: String
        get() = sp.getString("key_font", "default") ?: "default"
        set(v) = sp.edit().putString("key_font", v).apply()

    /** User gradient theme colors (0 = built-in default). */
    var gradA: Int
        get() = sp.getInt("grad_a", 0)
        set(v) = sp.edit().putInt("grad_a", v).apply()

    var gradB: Int
        get() = sp.getInt("grad_b", 0)
        set(v) = sp.edit().putInt("grad_b", v).apply()

    var gradKey: Int
        get() = sp.getInt("grad_key", 0)
        set(v) = sp.edit().putInt("grad_key", v).apply()

    /** Edit-panel buttons for today's Jalali date and the current time. */
    var dateTimeInsert: Boolean
        get() = sp.getBoolean("datetime_insert", false)
        set(v) = sp.edit().putBoolean("datetime_insert", v).apply()

    /** Edit-panel button that cleans up messy Persian text. */
    var textFixer: Boolean
        get() = sp.getBoolean("text_fixer", false)
        set(v) = sp.edit().putBoolean("text_fixer", v).apply()

    /** Dragging on the space bar moves the cursor instead of switching language. */
    var spaceTrackpad: Boolean
        get() = sp.getBoolean("space_trackpad", false)
        set(v) = sp.edit().putBoolean("space_trackpad", v).apply()

    /** In password fields: no clipboard capture, suggestions or autocorrect. */
    var passwordPrivacy: Boolean
        get() = sp.getBoolean("password_privacy", false)
        set(v) = sp.edit().putBoolean("password_privacy", v).apply()

    /** GIF tab inside the emoji panel (Tenor). */
    var gifPanel: Boolean
        get() = sp.getBoolean("gif_panel", false)
        set(v) = sp.edit().putBoolean("gif_panel", v).apply()

    /** The user's own free Tenor API key (GIF search needs one). */
    var gifKey: String
        get() = sp.getString("gif_key", "") ?: ""
        set(v) = sp.edit().putString("gif_key", v).apply()

    /** Translate tool in the toolbar (selection -> translation panel). */
    var translateTool: Boolean
        get() = sp.getBoolean("translate_tool", false)
        set(v) = sp.edit().putBoolean("translate_tool", v).apply()

    /** Ask for the device lock when opening the app / the clipboard panel. */
    var appLock: Boolean
        get() = sp.getBoolean("app_lock", false)
        set(v) = sp.edit().putBoolean("app_lock", v).apply()

    /** Epoch ms until which the app/clipboard stay unlocked after a lock check. */
    var unlockedUntil: Long
        get() = sp.getLong("unlocked_until", 0L)
        set(v) = sp.edit().putLong("unlocked_until", v).apply()

    /** All stored values, for the backup file. */
    fun exportAll(): Map<String, Any?> = HashMap(sp.all)

    private val INT_KEYS = setOf(
        "height_percent", "vibration_strength", "key_sound_preset",
        "custom_bg", "custom_key", "custom_text",
        "grad_a", "grad_b", "grad_key",
        "last_seen_version", "pending_whatsnew_code", "key_text_scale",
    )
    private val LONG_KEYS = setOf("unlocked_until")
    private val BOOL_KEYS = setOf(
        "f_clip_suggestion", "f_edit_panel", "f_voice", "f_skin_tones",
        "f_emoji_search", "f_emoji_word", "f_kaomoji", "f_calc", "f_shortcuts",
        "f_incognito", "f_floating", "f_one_handed", "f_auto_spacing",
        "f_emoji_favorites", "f_emoji_compact", "f_clip_images",
        "f_clip_sensitive", "f_clip_stay",
        "f_double_space", "f_auto_cap", "f_undo", "f_drag_delete", "f_glide",
        "f_autocorrect", "double_tap_alt", "key_sound", "key_vibration",
        "auto_update_check", "smart_correct", "datetime_insert", "text_fixer",
        "space_trackpad", "password_privacy", "gif_panel", "translate_tool",
        "app_lock",
    )
    private val STRING_KEYS = setOf(
        "theme", "lang", "clip_history", "clip_pinned", "emoji_recents",
        "emoji_favorites", "emoji_counts",
        "one_handed_side", "custom_bg_image", "custom_key_image",
        "key_sound_pack", "key_font", "gif_key", "pending_whatsnew",
        "key_shape", "shortcuts", "learned_words",
    )

    /**
     * Restore a backup written by exportAll. Only known keys with the type
     * their getter expects are written — a hand-edited or cross-version
     * backup used to be able to store e.g. a String under an Int key, after
     * which every getInt threw ClassCastException and the app crash-looped.
     * The store is cleared first, so a restore is a restore, not a merge.
     */
    /**
     * Restores a backup. Returns false (and changes NOTHING) when the map
     * holds none of our keys — a valid-JSON-but-not-a-backup file must never
     * wipe the store (audit finding: the clear used to run unconditionally).
     * Range-limited ints are clamped so a hand-edited backup cannot store
     * a 0-height or 50x-text keyboard.
     */
    fun importAll(values: Map<String, Any?>): Boolean {
        val recognized = values.keys.any {
            it in INT_KEYS || it in LONG_KEYS || it in BOOL_KEYS || it in STRING_KEYS
        }
        if (!recognized) return false
        val e = sp.edit()
        e.clear()
        for ((k, v) in values) {
            when {
                k in INT_KEYS -> (v as? Number)?.let { e.putInt(k, clampedInt(k, it.toInt())) }
                k in LONG_KEYS -> (v as? Number)?.let { e.putLong(k, it.toLong()) }
                k in BOOL_KEYS -> (v as? Boolean)?.let { e.putBoolean(k, it) }
                k in STRING_KEYS -> (v as? String)?.let { e.putString(k, it) }
                else -> Unit
            }
        }
        e.apply()
        return true
    }

    private fun clampedInt(key: String, value: Int): Int = when (key) {
        "height_percent" -> value.coerceIn(80, 120)
        "key_text_scale" -> value.coerceIn(70, 140)
        "vibration_strength" -> value.coerceIn(0, 100)
        else -> value
    }

    /**
     * True when the store already holds real user state — i.e. this is an
     * upgrade, not a brand-new install. Used by the what's-new dialog: a
     * fresh install stays silent, an upgrade always gets its notes.
     */
    fun hasPriorState(): Boolean = sp.all.keys.any {
        it != "last_seen_version" && it != "pending_whatsnew" &&
            it != "pending_whatsnew_code"
    }

    /** Last app versionCode the user has seen (for the post-update dialog). */
    var lastSeenVersion: Int
        get() = sp.getInt("last_seen_version", 0)
        set(v) = sp.edit().putInt("last_seen_version", v).apply()

    /** Release notes saved at download time, shown once after the update lands. */
    var pendingWhatsNew: String
        get() = sp.getString("pending_whatsnew", "") ?: ""
        set(v) = sp.edit().putString("pending_whatsnew", v).apply()

    var pendingWhatsNewCode: Int
        get() = sp.getInt("pending_whatsnew_code", 0)
        set(v) = sp.edit().putInt("pending_whatsnew_code", v).apply()

    /** Key label size, percent (70-140). */
    var keyTextScale: Int
        get() = sp.getInt("key_text_scale", 100)
        set(v) = sp.edit().putInt("key_text_scale", v).apply()

    /** Key shape: theme | square | round | circle. */
    var keyShape: String
        get() = sp.getString("key_shape", "theme") ?: "theme"
        set(v) = sp.edit().putString("key_shape", v).apply()

    /**
     * Text shortcuts: entries "shortcut\u0002expansion" joined with \u0001.
     * The parse is cached against the raw stored string — this getter runs
     * on every spacebar press, and re-splitting every time was pure churn;
     * keying the cache by the raw value keeps it always fresh.
     */
    private var shortcutsRaw: String? = null
    private var shortcutsParsed: List<Pair<String, String>> = emptyList()

    var shortcuts: List<Pair<String, String>>
        get() {
            val raw = sp.getString("shortcuts", "") ?: ""
            if (raw != shortcutsRaw) {
                shortcutsRaw = raw
                shortcutsParsed = raw
                    .split("\u0001")
                    .filter { it.isNotEmpty() }
                    .mapNotNull { e ->
                        val i = e.indexOf('\u0002')
                        if (i > 0) e.substring(0, i) to e.substring(i + 1) else null
                    }
            }
            return shortcutsParsed
        }
        set(value) = sp.edit().putString(
            "shortcuts",
            value.joinToString("\u0001") { "${it.first}\u0002${it.second}" }
        ).apply()
}
