package ir.keyboard.persian

import java.util.Calendar

/** Latin digits -> Persian digits. */
fun String.faDigits(): String {
    val fa = "۰۱۲۳۴۵۶۷۸۹"
    val sb = StringBuilder(length)
    for (ch in this) {
        sb.append(if (ch in '0'..'9') fa[ch - '0'] else ch)
    }
    return sb.toString()
}

/**
 * Gregorian -> Jalali (Persian) calendar, a faithful port of the jalaali
 * algorithm; verified against the jdatetime library on leap-boundary dates.
 */
object Jalali {
    data class Date(val year: Int, val month: Int, val day: Int)

    private val breaks = intArrayOf(
        -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181,
        1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178,
    )

    private fun div(a: Int, b: Int) = a / b
    private fun mod(a: Int, b: Int) = a - div(a, b) * b

    private class Cal(val leap: Int, val gy: Int, val march: Int)

    private fun jalCal(jy: Int): Cal {
        val gy = jy + 621
        var leapJ = -14
        var jp = breaks[0]
        var jump = 0
        for (i in 1 until breaks.size) {
            val jm = breaks[i]
            jump = jm - jp
            if (jy < jm) break
            leapJ += div(jump, 33) * 8 + div(mod(jump, 33), 4)
            jp = jm
        }
        var n = jy - jp
        leapJ += div(n, 33) * 8 + div(mod(n, 33) + 3, 4)
        if (mod(jump, 33) == 4 && jump - n == 4) leapJ += 1
        val leapG = div(gy, 4) - div((div(gy, 100) + 1) * 3, 4) - 150
        val march = 20 + leapJ - leapG
        if (jump - n < 6) n = n - jump + div(jump + 4, 33) * 33
        var leap = mod(mod(n + 1, 33) - 1, 4)
        if (leap == -1) leap = 4
        return Cal(leap, gy, march)
    }

    private fun g2d(gy: Int, gm: Int, gd: Int): Int {
        val d = div((gy + div(gm - 8, 6) + 100100) * 1461, 4) +
            div(153 * mod(gm + 9, 12) + 2, 5) + gd - 34840408
        return d - div(div(gy + 100100 + div(gm - 8, 6), 100) * 3, 4) + 752
    }

    private fun d2g(jdn: Int): Triple<Int, Int, Int> {
        var j = 4 * jdn + 139361631
        j += div(div(4 * jdn + 183187720, 146097) * 3, 4) * 4 - 3908
        val i = div(mod(j, 1461), 4) * 5 + 308
        val gd = div(mod(i, 153), 5) + 1
        val gm = mod(div(i, 153), 12) + 1
        val gy = div(j, 1461) - 100100 + div(8 - gm, 6)
        return Triple(gy, gm, gd)
    }

    private fun d2j(jdn: Int): Date {
        val (gy, _, _) = d2g(jdn)
        var jy = gy - 621
        val r = jalCal(jy)
        val jdn1f = g2d(gy, 3, r.march)
        var k = jdn - jdn1f
        if (k >= 0) {
            if (k <= 185) return Date(jy, 1 + div(k, 31), mod(k, 31) + 1)
            k -= 186
        } else {
            jy -= 1
            k += 179
            if (r.leap == 1) k += 1
        }
        return Date(jy, 7 + div(k, 30), mod(k, 30) + 1)
    }

    fun fromGregorian(gy: Int, gm: Int, gd: Int): Date = d2j(g2d(gy, gm, gd))

    fun today(): Date {
        val c = Calendar.getInstance()
        return fromGregorian(
            c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH),
        )
    }

    private val months = arrayOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند",
    )

    /** e.g. «شنبه ۷ آذر ۱۴۰۵» */
    fun todayLong(): String {
        val c = Calendar.getInstance()
        val weekday = when (c.get(Calendar.DAY_OF_WEEK)) {
            Calendar.SATURDAY -> "شنبه"
            Calendar.SUNDAY -> "یکشنبه"
            Calendar.MONDAY -> "دوشنبه"
            Calendar.TUESDAY -> "سه‌شنبه"
            Calendar.WEDNESDAY -> "چهارشنبه"
            Calendar.THURSDAY -> "پنجشنبه"
            else -> "جمعه"
        }
        val d = today()
        return "$weekday ${d.day} ${months[d.month - 1]} ${d.year}".faDigits()
    }

    /** e.g. «۱۴۰۵/۹/۷» */
    fun todayNumeric(): String {
        val d = today()
        return "${d.year}/${d.month}/${d.day}".faDigits()
    }

    /** e.g. «۲۰:۴۹» */
    fun nowTime(): String {
        val c = Calendar.getInstance()
        val h = c.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
        val m = c.get(Calendar.MINUTE).toString().padStart(2, '0')
        return "$h:$m".faDigits()
    }
}

/**
 * One-tap cleanup of messy Persian text: Arabic ي/ك, stray tatweel,
 * Arabic-Indic digits, spacing around punctuation and ZWNJ for می/نمی
 * and ها/های suffixes.
 */
object TextFixer {
    fun fix(input: String): String {
        var s = input
            .replace('ي', 'ی')
            .replace('ك', 'ک')
            .replace('ة', 'ه')
            .replace("ـ", "")
        val sb = StringBuilder(s.length)
        for (ch in s) {
            sb.append(if (ch in '٠'..'٩') "۰۱۲۳۴۵۶۷۸۹"[ch - '٠'] else ch)
        }
        s = sb.toString()
        s = s.replace(Regex(" +"), " ")
        s = s.replace(Regex(" +([،.؛؟!:])"), "$1")
        // space after Persian punctuation; '.' and ':' only before
        // Arabic-script letters, so URLs/Latin text (example.com) stay intact
        s = s.replace(Regex("([،؛؟!])(\\p{L})"), "$1 $2")
        s = s.replace(Regex("([.:])([\u0600-\u06FF])"), "$1 $2")
        // می/نمی take a ZWNJ only as standalone verb prefixes; the old blind
        // replace also glued words that merely end in می (رسمی است → رسمی‌است)
        s = s.replace(Regex("(^|\\s)می\\s+"), "$1می\u200C")
        s = s.replace(Regex("(^|\\s)نمی\\s+"), "$1نمی\u200C")
        s = s.replace(Regex("(\\p{L}) (ها|های)(?=[\\s،.؛؟!:]|$)"), "$1\u200C$2")
        return s
    }
}
