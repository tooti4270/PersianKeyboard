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
