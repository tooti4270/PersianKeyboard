package ir.keyboard.persian

enum class KeyType { CHAR, SHIFT, BACK, ENTER, SPACE, SYMBOLS, LANG, NUMBERS }

enum class KeySize { NORMAL, NUMBER, SMALL }

data class Key(
    val label: String,
    val alt: String? = null,
    val type: KeyType = KeyType.CHAR,
    val weight: Float = 1f,
    val size: KeySize = KeySize.NORMAL,
    val fn: Boolean = type == KeyType.SHIFT || type == KeyType.BACK,
)

/** [inset] is a fraction of the keyboard width added on each side (e.g. the "asdf" row). */
data class Row(
    val keys: List<Key>,
    val short: Boolean = false,
    val inset: Float = 0f,
)

enum class Lang { FA, EN }

object Layouts {

    private fun k(label: String, alt: String? = null) = Key(label, alt)

    private fun chars(s: String) = s.map { k(it.toString()) }

    private fun digits(s: String) =
        Row(s.map { Key(it.toString(), size = KeySize.NUMBER) }, short = true)

    private fun shift() = Key("", type = KeyType.SHIFT, weight = 1.45f)

    private fun back() = Key("", type = KeyType.BACK, weight = 1.45f)

    private fun bottom(
        symbolsLabel: String,
        comma: String,
        spaceLabel: String,
        numbersKey: Boolean = true,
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
            k(comma),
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
        bottom("!#1", "،", "فارسی"),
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

    fun symbols(lang: Lang): List<Row> {
        val fa = lang == Lang.FA
        return listOf(
            digits("1234567890"),
            Row(chars("@#\$_&-+()/")),
            Row(chars("*\"':;!~=%")),
            Row(chars(if (fa) "`|<>[]{}؟" else "`|<>[]{}?") + back()),
            bottom(if (fa) "الف" else "ABC", if (fa) "،" else ",", if (fa) "فارسی" else "English", numbersKey = false),
        )
    }

    /** The 123 page: ENGLISH digits in both languages (Ali's request). */
    fun numbers(lang: Lang): List<Row> {
        val fa = lang == Lang.FA
        return listOf(
            digits("1234567890"),
            Row(chars("-/:;()\$&@\"")),
            Row(chars(".,?!'") + back()),
            bottom(if (fa) "الف" else "ABC", if (fa) "،" else ",", if (fa) "فارسی" else "English", numbersKey = false),
        )
    }

    fun get(lang: Lang, symbols: Boolean, numbers: Boolean = false): List<Row> = when {
        numbers -> numbers(lang)
        symbols -> symbols(lang)
        lang == Lang.FA -> persian
        else -> english
    }
}
