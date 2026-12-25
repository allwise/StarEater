package io.github.allwise.stareater.meta

import java.util.Calendar

/** A calendar date. (Not `java.time`: Android 7 does not have it.) */
class Day(val year: Int, val month: Int, val day: Int) {
    /** Month and day as one number that sorts: 1224 is Christmas Eve. */
    val inYear: Int get() = month * 100 + day

    companion object {
        /** Today, where the player is. */
        fun now(): Day = Calendar.getInstance().let { Day(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }
    }
}

/**
 * The times of year a seasonal hat is on sale. Both ends count, and a season may run over New Year.
 * What is bought is kept and can be worn all year. Easter moves, so it works its own dates out.
 */
enum class Season(private val from: Int, private val to: Int) {
    CHRISTMAS(1201, 106),
    EASTER(0, 0),
    RUSS(501, 520),
    MIDSUMMER(615, 705),
    HALLOWEEN(1015, 1102);

    fun opens(year: Int): Int = if (this == EASTER) easterMonday(year, -15) else from
    fun closes(year: Int): Int = if (this == EASTER) easterMonday(year, 0) else to

    fun isOpen(d: Day): Boolean {
        val a = opens(d.year)
        val b = closes(d.year)
        return if (a <= b) d.inYear in a..b else d.inYear >= a || d.inYear <= b
    }

    /** `UNTIL 6 JAN` while it is on, `FROM 1 DEC` while it is not. */
    fun label(d: Day): String {
        if (isOpen(d)) return "UNTIL " + text(closes(d.year))
        return "FROM " + text(if (d.inYear < opens(d.year)) opens(d.year) else opens(d.year + 1))
    }

    private fun text(inYear: Int): String = "${inYear % 100} ${MONTHS[inYear / 100 - 1]}"

    private companion object {
        val MONTHS = arrayOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")

        /** Easter Monday, moved by [shift] days, by the usual Gregorian reckoning. */
        fun easterMonday(year: Int, shift: Int): Int {
            val a = year % 19
            val b = year / 100
            val c = year % 100
            val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
            val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
            val m = (a + 11 * h + 22 * l) / 451
            val n = h + l - 7 * m + 114
            val cal = Calendar.getInstance()
            cal.clear()
            cal.set(year, n / 31 - 1, n % 31 + 1)
            cal.add(Calendar.DAY_OF_MONTH, 1 + shift)
            return (cal.get(Calendar.MONTH) + 1) * 100 + cal.get(Calendar.DAY_OF_MONTH)
        }
    }
}
