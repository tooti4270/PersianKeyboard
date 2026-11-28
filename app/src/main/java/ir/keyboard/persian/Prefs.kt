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
}
