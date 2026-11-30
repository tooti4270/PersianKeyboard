package ir.keyboard.persian

enum class KeyType { CHAR, SHIFT, BACK, ENTER, SPACE, SYMBOLS, LANG, NUMBERS, SYMBOLS2, DIGITS }

enum class KeySize { NORMAL, NUMBER, SMALL, DIALER }

data class Key(
    val label: String,
    val alt: String? = null,
    val type: KeyType = KeyType.CHAR,
    val weight: Float = 1f,
    val size: KeySize = KeySize.NORMAL,
    val fn: Boolean = type == KeyType.SHIFT || type == KeyType.BACK,
    /** When set, long-pressing this key opens a chooser popup with these strings instead of typing [alt]. */
    val popup: List<String>? = null,
)

/** [inset] is a fraction of the keyboard width added on each side (e.g. the "asdf" row). */
data class Row(
    val keys: List<Key>,
    val short: Boolean = false,
    val inset: Float = 0f,
    /** Taller than a normal row (the dialer pad's digit rows). */
    val tall: Boolean = false,
    /** Even taller than [tall] (the dialer pad's big digit rows). */
    val huge: Boolean = false,
    /** Half-height row gaps and slimmer key gaps (the dialer pad's tight, edge-to-edge grid). */
    val tight: Boolean = false,
)

enum class Lang { FA, EN }

object Layouts {

    private fun k(label: String, alt: String? = null) = Key(label, alt)

    private fun chars(s: String) = s.map { k(it.toString()) }

    private fun digits(s: String) =
        Row(s.map { Key(it.toString(), size = KeySize.NUMBER) }, short = true)

    private fun shift() = Key("", type = KeyType.SHIFT, weight = 1.45f)

    private fun back() = Key("", type = KeyType.BACK, weight = 1.45f)

    /** Arabic/Persian diacritics (حرکات) offered by long-pressing the comma key. */
    val HARAKAT: List<String> = listOf(
        "ً", "ُ", "ٌ", "ٍ", "َ", "ِ", "ّ", "ْ",
        "ء", "ـ", "ٰ", "ٔ",
    )

    private fun bottom(
        symbolsLabel: String,
        comma: String,
        spaceLabel: String,
        numbersKey: Boolean = true,
        commaPopup: List<String>? = null,
    ) = Row(
        listOfNotNull(
            Key(symbolsLabel, type = KeyType.SYMBOLS, weight = 1.35f, size = KeySize.SMALL, fn = true),
            // flagship-style 123 key beside the symbols key (Samsung has both):
            // opens a dedicated numbers page with ENGLISH digits
            if (numbersKey) {
                Key("123", type = KeyType.NUMBERS, weight = 1.05f, size = KeySize.SMALL, fn = true)
            } else {
                null
            },
            Key(comma, popup = commaPopup),
            // no separate language key (Ali asked to remove it):
            // long-pressing the space bar switches language instead
            Key(spaceLabel, type = KeyType.SPACE, weight = if (numbersKey) 3.6f else 4.6f),
            k("."),
            Key("", type = KeyType.ENTER, weight = 1.5f, fn = true),
        )
    )

    val persian: List<Row> = listOf(
        // Ali: the top number row is ENGLISH digits even in Persian mode
        digits("1234567890"),
        Row(
            listOf(
                k("ص", "ض"), k("ث"), k("ق"), k("ف"), k("ع", "غ"),
                k("ه"), k("خ"), k("ح"), k("ج"), k("چ"),
            )
        ),
        Row(
            listOf(
                k("ش"), k("س"), k("ی", "ئ"), k("ب"), k("ل"),
                k("ا", "آ"), k("ت"), k("ن"), k("م"), k("پ"),
            )
        ),
        Row(
            listOf(
                shift(), k("ط", "ظ"), k("ز", "ژ"), k("ر", "ز"), k("د", "ذ"),
                k("و", "ؤ"), k("ک"), k("گ", "ٕ"), back(),
            )
        ),
        bottom("!#1", "،", "فارسی", commaPopup = HARAKAT),
    )

    val english: List<Row> = listOf(
        digits("1234567890"),
        // no long-press digits/symbols on English letters (Ali): digits and
        // symbols live on the symbols page behind the !#1 key instead
        Row(
            listOf(
                k("q"), k("w"), k("e"), k("r"), k("t"),
                k("y"), k("u"), k("i"), k("o"), k("p"),
            )
        ),
        Row(
            listOf(
                k("a"), k("s"), k("d"), k("f"), k("g"),
                k("h"), k("j"), k("k"), k("l"),
            ),
            inset = 0.045f,
        ),
        Row(
            listOf(
                shift(), k("z"), k("x"), k("c"), k("v"),
                k("b"), k("n"), k("m"), back(),
            )
        ),
        bottom("!#1", ",", "English"),
    )

    private fun symSwitch(label: String) =
        Key(label, type = KeyType.SYMBOLS2, weight = 1.3f, size = KeySize.SMALL, fn = true)

    /**
     * A symbols-page key the FrostKeys way: the first popup becomes the
     * key's single long-press [Key.alt] (hint + preview + typed on release);
     * several popups open the chooser popup on long-press instead.
     */
    private fun sym(label: String, vararg popups: String): Key = when {
        popups.isEmpty() -> Key(label)
        popups.size == 1 -> Key(label, alt = popups[0])
        else -> Key(label, alt = popups[0], popup = popups.toList())
    }

    /**
     * Two symbol sub-pages copied from FrostKeys (HeliBoard's symbols +
     * symbols_shifted layouts, Arabic variant for the Persian page): the
     * =\< key on page 1 opens page 2 with the advanced symbols, =\> returns.
     * Almost every key carries its FrostKeys long-press popups.
     */
    fun symbols(lang: Lang, page2: Boolean = false): List<Row> {
        val fa = lang == Lang.FA
        val bottomRow = bottom(
            if (fa) "الف" else "ABC", if (fa) "،" else ",",
            if (fa) "فارسی" else "English", numbersKey = false,
        )
        return if (!page2) {
            listOf(
                digits("1234567890"),
                Row(
                    listOf(
                        sym("@"), sym("#"), sym("$"),
                        sym("_", "٪", "%", "‰"),
                        sym("&"),
                        sym("-", "–", "—", "·"),
                        sym("+", "±"),
                        sym("(", "<", "{", "[", "﴾"),
                        sym(")", ">", "}", "]", "﴿"),
                        sym("/"),
                    )
                ),
                Row(
                    listOf(symSwitch("=\\<")) +
                        listOf(
                            sym("*", "٭", "★", "†", "‡"),
                            sym("\""), sym("'"),
                            sym("«"), sym("»"),
                            sym(":"),
                            if (fa) sym("؛", ";") else sym(";"),
                            sym("!"),
                            if (fa) sym("؟") else sym("?"),
                        ) + back()
                ),
                Row(
                    listOf(
                        sym("٪", "%", "‰"),
                        sym("\\"), sym("|"),
                        sym("="),
                        sym("["), sym("]"),
                        sym("<"), sym(">"),
                        sym("{", "﴾"), sym("}", "﴿"),
                    )
                ),
                bottomRow,
            )
        } else {
            listOf(
                digits("1234567890"),
                Row(
                    listOf(
                        sym("~"), sym("`"),
                        sym("|", "•", "♪", "♥", "♠", "♦", "♣"),
                        sym("•"),
                        sym("√"),
                        sym("π", "Π"),
                        sym("÷"), sym("×"),
                        sym("¶", "§"),
                        sym("∆"),
                    )
                ),
                Row(
                    listOf(
                        sym("£"), sym("€"), sym("$"), sym("¢"),
                        sym("^", "↑", "↓", "←", "→"),
                        sym("°", "′", "″"),
                        sym("=", "≠", "⁼", "≈", "∞"),
                        sym("{"), sym("}"),
                        sym("\\"),
                    )
                ),
                Row(
                    listOf(symSwitch("=\\>")) +
                        listOf(
                            sym("©"), sym("®"), sym("™"),
                            sym("%", "℅"),
                            sym("["), sym("]"),
                            sym("<", "‹", "≤", "«"),
                            sym(">", "›", "≥", "»"),
                        ) + back()
                ),
                bottomRow,
            )
        }
    }

    /**
     * The 123 page as a phone dialer in the style Ali picked from a
     * reference keyboard: a narrow symbols strip down the left edge
     * (. + × and the separator), the big digit grid in the middle, and a
     * function column on the right — delete, a ۱۲۳۴/1234 key that flips
     * the pad between Persian and English digits, a compact space, and
     * enter. The bottom row keeps back-to-letters and an @?! key that
     * jumps to the symbols page.
     */
    fun numbers(lang: Lang, faDigits: Boolean = false): List<Row> {
        val fa = lang == Lang.FA
        val d = if (faDigits) "۱۲۳۴۵۶۷۸۹۰" else "1234567890"
        val stripW = 0.55f
        val colW = 1.15f
        fun stripPair(top: String, bottom: String) =
            Key(top + "\n" + bottom, weight = stripW, size = KeySize.SMALL)
        fun digKey(i: Int) = Key(d[i].toString(), weight = colW, size = KeySize.DIALER)
        val inset = 0f
        return listOf(
            Row(
                listOf(
                    stripPair(".", "+"),
                    digKey(0), digKey(1), digKey(2),
                    Key("", type = KeyType.BACK, weight = colW),
                ),
                huge = true, tight = true, inset = inset,
            ),
            Row(
                listOf(
                    stripPair("×", "/"),
                    digKey(3), digKey(4), digKey(5),
                    Key(
                        if (faDigits) "1234" else "۱۲۳۴",
                        type = KeyType.DIGITS, weight = colW, size = KeySize.SMALL, fn = true,
                    ),
                ),
                huge = true, tight = true, inset = inset,
            ),
            Row(
                listOf(
                    stripPair("−", if (fa) "،" else ","),
                    digKey(6), digKey(7), digKey(8),
                    Key("", type = KeyType.SPACE, weight = colW),
                ),
                huge = true, tight = true, inset = inset,
            ),
            Row(
                listOf(
                    stripPair(":", "@"),
                    Key(
                        "↩",
                        type = KeyType.SYMBOLS, weight = colW, size = KeySize.SMALL, fn = true,
                    ),
                    digKey(9),
                    Key("@?!", type = KeyType.SYMBOLS2, weight = colW, size = KeySize.SMALL, fn = true),
                    Key("", type = KeyType.ENTER, weight = colW, fn = true),
                ),
                huge = true, tight = true, inset = inset,
            ),
        )
    }

    fun get(
        lang: Lang,
        symbols: Boolean,
        numbers: Boolean = false,
        symbols2: Boolean = false,
        faDigits: Boolean = false,
    ): List<Row> = when {
        numbers -> numbers(lang, faDigits)
        symbols -> symbols(lang, symbols2)
        lang == Lang.FA -> persian
        else -> english
    }
}
