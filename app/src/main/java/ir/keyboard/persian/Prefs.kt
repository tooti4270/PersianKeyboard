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
}
