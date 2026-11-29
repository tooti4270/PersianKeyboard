package ir.keyboard.persian

enum class KeyType { CHAR, SHIFT, BACK, ENTER, SPACE, SYMBOLS, LANG, NUMBERS, SYMBOLS2 }

enum class KeySize { NORMAL, NUMBER, SMALL }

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
     * Two symbol sub-pages, flagship-style (Ali, from the KBoard reference):
     * the =\< key on page 1 opens page 2 with the advanced symbols, =\> returns.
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
                Row(chars("@#\$_&-+()/")),
                Row(chars("*\"':;!~=%")),
                Row(listOf(symSwitch("=\\<")) + chars(if (fa) "`|<>{}؟" else "`|<>{}?") + back()),
                bottomRow,
            )
        } else {
            listOf(
                digits("1234567890"),
                Row(chars("~`|•√π÷×¶∆")),
                Row(chars("£€\$¢^°=[]")),
                Row(listOf(symSwitch("=\\>")) + chars("\\©®™%§") + back()),
                bottomRow,
            )
        }
    }

    /**
     * The 123 page as a flagship PHONE-DIALER pad (Ali): big English digits
     * in a 3-wide grid, a strip of extra symbols on top, the dot beside the
     * zero, and delete on the same row.
     */
    fun numbers(lang: Lang): List<Row> {
        val fa = lang == Lang.FA
        // a tidy pad: one uniform 3-column grid (columns line up 1-4-7-. /
        // 2-5-8-0 / 3-6-9-⌫), taller rows, a slight side inset, and the
        // extra symbols small in a short strip on top
        val gridInset = 0.05f
        return listOf(
            Row("-/:;()\$&@\"".map { Key(it.toString(), size = KeySize.SMALL) }, short = true),
            Row(chars("123"), tall = true, inset = gridInset),
            Row(chars("456"), tall = true, inset = gridInset),
            Row(chars("789"), tall = true, inset = gridInset),
            Row(
                listOf(k("."), k("0"), Key("", type = KeyType.BACK, weight = 1f)),
                tall = true, inset = gridInset,
            ),
            Row(
                listOf(
                    Key(
                        if (fa) "الف" else "ABC",
                        type = KeyType.SYMBOLS, weight = 1.35f, size = KeySize.SMALL, fn = true,
                    ),
                    // the separator key, in the same spot the comma holds on
                    // the letters page (Ali: numbers need their separator too)
                    k(if (fa) "،" else ","),
                    Key(if (fa) "فارسی" else "English", type = KeyType.SPACE, weight = 3.6f),
                    Key("", type = KeyType.ENTER, weight = 1.5f, fn = true),
                )
            ),
        )
    }

    fun get(
        lang: Lang,
        symbols: Boolean,
        numbers: Boolean = false,
        symbols2: Boolean = false,
    ): List<Row> = when {
        numbers -> numbers(lang)
        symbols -> symbols(lang, symbols2)
        lang == Lang.FA -> persian
        else -> english
    }
}
