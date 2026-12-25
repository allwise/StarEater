package io.github.allwise.stareater.meta

import io.github.allwise.stareater.sim.Arcade
import io.github.allwise.stareater.sim.GameMode
import io.github.allwise.stareater.sim.RunState
import kotlin.random.Random

/**
 * A run's seed, as six characters a human can read out over voice chat. Two players who start a
 * run from the same key get the same sequence of levels, rules, rosters and layouts, which is what
 * makes scores on a key comparable.
 */
object SeedKey {
    /** No I, O, 0 or 1: nothing that can be misread. 32 symbols = 5 bits each. */
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LENGTH = 6

    fun random(rng: Random = Random.Default): String = encode(rng.nextInt() and MASK)

    /** The same key for everyone on a given day (see [today]). */
    fun daily(epochDay: Long): String = encode((mix(epochDay * 0x9E3779B97F4A7C15uL.toLong() + 0x5EED) and MASK.toLong()).toInt())

    fun dailyNow(nowMs: Long = System.currentTimeMillis()): String = daily(today(nowMs))

    private const val DAY_MS = 86_400_000L

    /**
     * Where the day turns over, for everyone: midnight Pacific time, when Google Play Games resets its
     * daily leaderboards (about 09:00 in Norway). The seed, the board and the countdown change together.
     */
    private val dayZone: java.util.TimeZone get() = java.util.TimeZone.getTimeZone("America/Los_Angeles")

    /** Today, counted in days from 1970-01-01 as they fall on Play's clock (Pacific time): when the daily seed turns over. */
    fun today(nowMs: Long = System.currentTimeMillis()): Long = Math.floorDiv(nowMs + dayZone.getOffset(nowMs), DAY_MS)

    /** Milliseconds until the daily seed turns over. */
    fun untilTomorrow(nowMs: Long = System.currentTimeMillis()): Long {
        val zone = dayZone
        val midnight = (today(nowMs) + 1) * DAY_MS
        // The offset can differ between now and then (the clocks change in the small hours, never at midnight, but be exact).
        val target = midnight - zone.getOffset(midnight - zone.getOffset(nowMs))
        return (target - nowMs).coerceAtLeast(0L)
    }

    /** `10 Dec`: the daily's day a moment falls on (Pacific time). */
    fun dayLabel(ms: Long): String =
        java.text.SimpleDateFormat("d MMM", java.util.Locale.ENGLISH).apply { timeZone = dayZone }.format(java.util.Date(ms))

    /** `7:42:10`: a countdown, from milliseconds. */
    fun countdown(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0L)
        // ROOT: some phones write their own digits, which the font does not have.
        return "%d:%02d:%02d".format(java.util.Locale.ROOT, s / 3600, s / 60 % 60, s % 60)
    }

    /** A line to paste into a chat: the daily's date, the score and how far it got. */
    fun shareLine(score: Int, level: Int, nowMs: Long = System.currentTimeMillis()): String {
        return "STAR EATER DAILY ${dayLabel(nowMs)} - $score - LEVEL $level - allwise.dev/stareater"
    }

    /** A run of the daily mode on today's seed: the same field for everyone, arcade kit, level 1. */
    fun dailyRun(nowMs: Long = System.currentTimeMillis()): RunState = newRun(dailyNow(nowMs), GameMode.DAILY).also { it.startedMs = nowMs }

    fun isValid(key: String): Boolean = key.length == LENGTH && key.all { it in ALPHABET }

    /** Upper-cases and maps the look-alikes people will inevitably type. Returns null if still not a key. */
    fun normalise(raw: String): String? {
        val cleaned = raw.uppercase().filter { it.isLetterOrDigit() }.map {
            when (it) {
                'I', '1' -> 'L'
                'O', '0' -> 'Q'
                else -> it
            }
        }.joinToString("")
        return cleaned.takeIf { isValid(it) }
    }

    /** `ABCDEF` -> `ABC-DEF`. */
    fun pretty(key: String): String = if (key.length == LENGTH) key.substring(0, 3) + "-" + key.substring(3) else key

    /**
     * A fresh run on a key. Only the campaign can begin anywhere but level 1 (from a checkpoint);
     * the other modes carry their own kit instead of the skill tree.
     */
    fun newRun(key: String, mode: GameMode = GameMode.CAMPAIGN, level: Int = 1): RunState =
        RunState(seedOf(key), key).also {
            it.mode = mode
            if (mode.arcade) it.arcade = Arcade(tiered = mode.waves)
            it.level = if (mode == GameMode.CAMPAIGN) level.coerceAtLeast(1) else 1
            it.startLevel = it.level
        }

    private fun encode(value: Int): String {
        val sb = StringBuilder(LENGTH)
        for (i in LENGTH - 1 downTo 0) sb.append(ALPHABET[(value ushr (i * 5)) and 31])
        return sb.toString()
    }

    /** The 64-bit seed a key stands for. */
    fun seedOf(key: String): Long {
        var v = 0L
        for (c in key) v = (v shl 5) or ALPHABET.indexOf(c).coerceAtLeast(0).toLong()
        return mix(v + 0x51A2EA7E2L)
    }

    /** splitmix64 finaliser: spreads 30 bits of key over the whole seed. */
    private fun mix(x: Long): Long {
        var z = x
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    private const val MASK = (1 shl (LENGTH * 5)) - 1
}
