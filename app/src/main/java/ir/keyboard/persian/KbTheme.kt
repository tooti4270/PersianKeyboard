package ir.keyboard.persian

data class KbTheme(
    val background: Int,
    val key: Int,
    val fnKey: Int,
    val pressed: Int,
    val text: Int,
    val hint: Int,
    val shadow: Int,
    val primary: Int = 0xFF6750A4.toInt(),
) {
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
    ) = KbTheme(
        background = bg.toInt(), key = key.toInt(), fnKey = fn.toInt(), pressed = pressed.toInt(),
        text = text.toInt(), hint = hint.toInt(), shadow = 0x33000000,
        primary = primary.toInt(),
    )

    val ALL: List<ThemeDef> = listOf(
        ThemeDef("light", "روشن", KbTheme.LIGHT),
        ThemeDef("dark", "تیره", KbTheme.DARK),
        ThemeDef("amoled", "مشکی مطلق", t(0xFF000000, 0xFF1A1A1A, 0xFF111111, 0xFF333333, 0xFFFFFFFF, 0xFF888888, 0xFFBB86FC)),
        ThemeDef("midnight", "نیمه‌شب", t(0xFF0B1026, 0xFF1B2340, 0xFF141A33, 0xFF2A3560, 0xFFE8EBFF, 0xFF8A93B8, 0xFF5B8DEF)),
        ThemeDef("purple", "بنفش", t(0xFF1E1033, 0xFF322052, 0xFF281A45, 0xFF452A73, 0xFFF3EDFF, 0xFFA58FD6, 0xFF9B7EDE)),
        ThemeDef("lavender", "یاسی", t(0xFFEDE9F7, 0xFFFFFFFF, 0xFFDCD2F0, 0xFFC9B8EA, 0xFF2E2157, 0xFF7A6AA0, 0xFF7C5CBF)),
        ThemeDef("forest", "جنگل", t(0xFF0E241A, 0xFF1B3A2A, 0xFF142C20, 0xFF26503A, 0xFFE6F4EC, 0xFF84AC97, 0xFF3FA46A)),
        ThemeDef("ocean", "اقیانوس", t(0xFF062A3A, 0xFF0E4258, 0xFF0A3549, 0xFF155A75, 0xFFE3F4FA, 0xFF7FB2C4, 0xFF2E9CC4)),
        ThemeDef("sky", "آسمانی", t(0xFFE3F0FA, 0xFFFFFFFF, 0xFFCBE2F2, 0xFFAED2EC, 0xFF12314D, 0xFF5F87A3, 0xFF2E7FC4)),
        ThemeDef("sunset", "غروب", t(0xFF2B1408, 0xFF472610, 0xFF381C0C, 0xFF5F3415, 0xFFFDEEE2, 0xFFC99B78, 0xFFE8734A)),
        ThemeDef("rose", "صورتی", t(0xFFFBE9F0, 0xFFFFFFFF, 0xFFF5CFE0, 0xFFEEB3CD, 0xFF571F36, 0xFFA86B84, 0xFFD14D7E)),
        ThemeDef("crimson", "قرمز تیره", t(0xFF26060A, 0xFF42090F, 0xFF330710, 0xFF5C0E18, 0xFFFDECEC, 0xFFC47F88, 0xFFD93A4E)),
        ThemeDef("coffee", "قهوه‌ای", t(0xFF1E130C, 0xFF332216, 0xFF281A10, 0xFF45301E, 0xFFF5EAE0, 0xFFB08D6F, 0xFFC08A4D)),
        ThemeDef("cream", "کرم", t(0xFFF7F1E3, 0xFFFFFFFF, 0xFFEAE0CC, 0xFFDCCFB2, 0xFF3D3220, 0xFF97876A, 0xFFA8873C)),
        ThemeDef("olive", "زیتونی", t(0xFF23260F, 0xFF373B1B, 0xFF2C2F14, 0xFF4A4E24, 0xFFF2F3E4, 0xFFA3A878, 0xFF9AA83C)),
        ThemeDef("teal", "فیروزه‌ای", t(0xFF04231F, 0xFF08332D, 0xFF062A25, 0xFF0C4A41, 0xFFE2F5F1, 0xFF6FAFA4, 0xFF2BB3A3)),
        ThemeDef("gray", "خاکستری", t(0xFF1C1C1E, 0xFF2E2E30, 0xFF242426, 0xFF3E3E40, 0xFFF2F2F2, 0xFF9C9C9E, 0xFF8E8E93)),
        ThemeDef("navy", "سرمه‌ای", t(0xFF0A1428, 0xFF16263F, 0xFF101E33, 0xFF20365A, 0xFFE8EEF7, 0xFF7E93B3, 0xFF4A7FB5)),
        ThemeDef("gold", "طلایی", t(0xFF211A05, 0xFF382D0A, 0xFF2C2408, 0xFF4A3D10, 0xFFFBF3D9, 0xFFBFA95E, 0xFFD9A92B)),
        ThemeDef("mint", "نعنایی", t(0xFFE6F6EE, 0xFFFFFFFF, 0xFFCDEBDA, 0xFFB2DCC4, 0xFF143527, 0xFF5E8A72, 0xFF2E9E66)),
    )

    fun byId(id: String): KbTheme? = ALL.firstOrNull { it.id == id }?.theme
    fun nameOf(id: String): String = ALL.firstOrNull { it.id == id }?.name ?: id
}
