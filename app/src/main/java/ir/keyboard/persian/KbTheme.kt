package ir.keyboard.persian

import android.graphics.Color

/** Relative luminance of a color's RGB (alpha ignored), 0 black .. 1 white. */
private fun lumOf(c: Int): Float =
    (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)) / 255f

data class KbTheme(
    val background: Int,
    val key: Int,
    val fnKey: Int,
    val pressed: Int,
    val text: Int,
    val hint: Int,
    val shadow: Int,
    val primary: Int = 0xFF6750A4.toInt(),
    /** Key corner radius (dp) — part of the theme's shape, not just its colors. */
    val keyRadius: Float = 9f,
    /** Depth of the raised-key bottom edge (dp); 0 = perfectly flat keys. */
    val shadowDp: Float = 2f,
    /** Optional key outline color; 0 = no outline. */
    val border: Int = 0,
    /** Optional background gradient end color; 0 = flat background. */
    val bgEnd: Int = 0,
    /** Scales the gaps between keys (tighter = bigger keys). */
    val gapScale: Float = 1f,
) {
    /**
     * Text color for elements drawn directly on the background (toolbar,
     * panel headers, dashboard labels, messages). Nearly every theme's
     * [text] already contrasts with its background, so this is just [text].
     * Inverted themes like Black White — dark text meant for white keys,
     * on a black background — would otherwise render all that chrome
     * invisible (dark on black: Ali's "the toolbar items are gone").
     */
    val onBgText: Int
        get() = if (kotlin.math.abs(lumOf(text) - lumOf(background)) >= 0.28f) {
            text
        } else if (lumOf(background) < 0.5f) {
            0xFFF5F5F7.toInt()
        } else {
            0xFF141416.toInt()
        }

    /** [onBgText]'s quieter sibling, for hints/labels on the background. */
    val onBgHint: Int
        get() = if (kotlin.math.abs(lumOf(hint) - lumOf(background)) >= 0.22f) {
            hint
        } else {
            (onBgText and 0x00FFFFFF) or 0x99000000.toInt()
        }

    companion object {
        val LIGHT = KbTheme(
            background = 0xFFE9E9EB.toInt(),
            key = 0xFFFFFFFF.toInt(),
            fnKey = 0xFFD2D3D7.toInt(),
            pressed = 0xFFC4C5CA.toInt(),
            text = 0xFF141416.toInt(),
            hint = 0xFF76777C.toInt(),
            shadow = 0x22000000,
        )

        val DARK = KbTheme(
            background = 0xFF101011.toInt(),
            key = 0xFF2C2C2E.toInt(),
            fnKey = 0xFF1D1D1F.toInt(),
            pressed = 0xFF4A4A4D.toInt(),
            text = 0xFFF3F3F4.toInt(),
            hint = 0xFFA3A3A9.toInt(),
            shadow = 0x99000000.toInt(),
        )
    }
}

/** A named, selectable theme. */
data class ThemeDef(val id: String, val name: String, val theme: KbTheme)

object Themes {
    private fun t(
        bg: Long, key: Long, fn: Long, pressed: Long, text: Long, hint: Long, primary: Long,
        radius: Float = 9f, shadowDp: Float = 2f, border: Long = 0, bgEnd: Long = 0, gap: Float = 1f,
    ) = KbTheme(
        background = bg.toInt(), key = key.toInt(), fnKey = fn.toInt(), pressed = pressed.toInt(),
        text = text.toInt(), hint = hint.toInt(), shadow = 0x33000000,
        primary = primary.toInt(),
        keyRadius = radius, shadowDp = shadowDp, border = border.toInt(),
        bgEnd = bgEnd.toInt(), gapScale = gap,
    )

    val ALL: List<ThemeDef> = listOf(
        ThemeDef("light", "روشن", KbTheme.LIGHT),
        ThemeDef("dark", "تیره", KbTheme.DARK),
        ThemeDef("flat", "تخت مدرن", t(0xFFECECF0, 0xFFFFFFFF, 0xFFDDDDE3, 0xFFC9C9D1, 0xFF16161A, 0xFF71717A, 0xFF6750A4, radius = 14f, shadowDp = 0f, gap = 0.7f)),
        ThemeDef("classic", "کلاسیک سه‌بعدی", t(0xFFB8C4CE, 0xFFF4F7FA, 0xFF9FB0BE, 0xFFD3DCE4, 0xFF14202B, 0xFF5A7186, 0xFF33658A, radius = 5f, shadowDp = 3.5f)),
        ThemeDef("outline", "حاشیه‌دار", t(0xFF17102B, 0xFF1D1438, 0xFF150E2C, 0xFF2C1D55, 0xFFF1EAFF, 0xFF9A86C8, 0xFF9B7EDE, radius = 10f, shadowDp = 0f, border = 0xFF7C5CBF)),
        ThemeDef("neon", "نئون", t(0xFF050508, 0xFF0A0A14, 0xFF07070F, 0xFF12202B, 0xFFE6FFFF, 0xFF5FB8B8, 0xFF00E5FF, radius = 8f, shadowDp = 0f, border = 0xFF00B8CC)),
        ThemeDef("glass", "شیشه‌ای", t(0xFF2B3A8F, 0x2EFFFFFF, 0x22FFFFFF, 0x55FFFFFF, 0xFFFFFFFF, 0xCCFFFFFF, 0xFF8FA8FF, radius = 13f, shadowDp = 1f, bgEnd = 0xFF7B2D8B)),
        ThemeDef("sunsetgrad", "گرادیان غروب", t(0xFF3A1C71, 0x33000000, 0x2B000000, 0x55000000, 0xFFFFF5EC, 0xFFD9BBA6, 0xFFE8734A, radius = 11f, shadowDp = 1f, bgEnd = 0xFFD76D77)),
        ThemeDef("matrix", "ماتریکس", t(0xFF020604, 0xFF061206, 0xFF040D04, 0xFF0B240B, 0xFF8CF79A, 0xFF3E9B4F, 0xFF00C853, radius = 6f, shadowDp = 0f, border = 0xFF14521F)),
        ThemeDef("paper", "کاغذی", t(0xFFF3EBD7, 0xFFFFFBF0, 0xFFE9DCC0, 0xFFDECFAC, 0xFF3D3220, 0xFF97876A, 0xFFA8873C, radius = 3f, shadowDp = 1f, border = 0xFFD8C9A3)),
        ThemeDef("midnight", "نیمه‌شب", t(0xFF0B1026, 0xFF1B2340, 0xFF141A33, 0xFF2A3560, 0xFFE8EBFF, 0xFF8A93B8, 0xFF5B8DEF)),
        ThemeDef("ocean", "اقیانوس", t(0xFF062A3A, 0xFF0E4258, 0xFF0A3549, 0xFF155A75, 0xFFE3F4FA, 0xFF7FB2C4, 0xFF2E9CC4)),
        ThemeDef("forest", "جنگل", t(0xFF0E241A, 0xFF1B3A2A, 0xFF142C20, 0xFF26503A, 0xFFE6F4EC, 0xFF84AC97, 0xFF3FA46A)),
        ThemeDef("rose", "صورتی", t(0xFFFBE9F0, 0xFFFFFFFF, 0xFFF5CFE0, 0xFFEEB3CD, 0xFF571F36, 0xFFA86B84, 0xFFD14D7E)),
        ThemeDef("gold", "طلایی", t(0xFF211A05, 0xFF382D0A, 0xFF2C2408, 0xFF4A3D10, 0xFFFBF3D9, 0xFFBFA95E, 0xFFD9A92B)),
    )

    /** Material You: a theme built from the phone's own system colors (Android 12+). */
    fun dynamicFrom(ctx: android.content.Context): KbTheme {
        val night = ctx.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        if (android.os.Build.VERSION.SDK_INT < 31) return if (night) KbTheme.DARK else KbTheme.LIGHT
        return try {
            val r = ctx.resources
            fun c(id: Int) = r.getColor(id, ctx.theme)
            if (night) {
                KbTheme(
                    background = c(android.R.color.system_neutral1_900),
                    key = c(android.R.color.system_neutral1_800),
                    fnKey = c(android.R.color.system_neutral1_900),
                    pressed = c(android.R.color.system_neutral1_700),
                    text = c(android.R.color.system_neutral1_50),
                    hint = c(android.R.color.system_neutral1_400),
                    shadow = 0x99000000.toInt(),
                    primary = c(android.R.color.system_accent1_200),
                )
            } else {
                KbTheme(
                    background = c(android.R.color.system_neutral1_100),
                    key = c(android.R.color.system_neutral1_0),
                    fnKey = c(android.R.color.system_accent1_100),
                    pressed = c(android.R.color.system_neutral1_200),
                    text = c(android.R.color.system_neutral1_900),
                    hint = c(android.R.color.system_neutral1_500),
                    shadow = 0x22000000,
                    primary = c(android.R.color.system_accent1_600),
                )
            }
        } catch (e: Exception) {
            if (night) KbTheme.DARK else KbTheme.LIGHT
        }
    }

    /** The user's own two-color gradient theme from شخصی‌سازی. */
    fun gradient(a: Int, b: Int, key: Int): KbTheme {
        val bg = if (a != 0) a else 0xFF0F2027.toInt()
        val bg2 = if (b != 0) b else 0xFF2C5364.toInt()
        val k = if (key != 0) key else 0x2EFFFFFF
        val lum = 0.299 * android.graphics.Color.red(bg) +
            0.587 * android.graphics.Color.green(bg) +
            0.114 * android.graphics.Color.blue(bg)
        val text = if (lum > 150) 0xFF141416.toInt() else 0xFFFFFFFF.toInt()
        val hint = (text and 0x00FFFFFF) or 0xA6000000.toInt()
        return KbTheme(
            background = bg, key = k, fnKey = k, pressed = 0x55FFFFFF,
            text = text, hint = hint, shadow = 0x33000000,
            primary = 0xFF64D2FF.toInt(), keyRadius = 11f, shadowDp = 1f, bgEnd = bg2,
        )
    }

    fun byId(id: String): KbTheme? =
        ALL.firstOrNull { it.id == id }?.theme
            ?: ClinkThemes.ALL.firstOrNull { it.id == id }?.theme

    fun nameOf(id: String): String =
        ALL.firstOrNull { it.id == id }?.name
            ?: ClinkThemes.ALL.firstOrNull { it.id == id }?.name
            ?: id
}
