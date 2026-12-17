package io.github.allwise.stareater.sim

/**
 * The collectables of arcade mode. There is no skill tree in an arcade run: everything you have, you
 * picked up off the field.
 *
 *  - Permanent ones last the whole run and stack, up to [max].
 *  - Timed ones run for [seconds] and are topped back up by picking another.
 *  - A supply drop is neither: it puts something in an empty pocket.
 */
enum class PowerUp(val title: String, val blurb: String, val seconds: Float, val max: Int, val weight: Float, val burst: Float = 0f) {
    SPEED("THRUSTERS", "Permanent. Move 8% faster, up to four times over.", 0f, 4, 1f),
    FRENZY("FRENZY", "Permanent. Combos last longer.", 0f, 3, 0.8f),
    LUCK("LUCKY STARS", "Permanent. Rare stars turn up more often.", 0f, 3, 0.8f),
    SHIELD("SHIELD", "Soaks one hit. Fades after 20 seconds.", 20f, 1, 1.2f, burst = 7f),
    MAGNET("MAGNET", "Stars drift towards you for 15 seconds.", 15f, 1, 1.1f, burst = 15f),
    OVERDRIVE("OVERDRIVE", "30% faster for 8 seconds.", 8f, 1, 0.9f, burst = 8f),
    ECHO("WRAP ECHO", "For 20 seconds, wrapping leaves a decoy behind.", 20f, 1, 0.6f),
    SUPPLY("SUPPLY DROP", "Puts something in an empty pocket.", 0f, 1, 0.7f);

    val timed: Boolean get() = seconds > 0f
    val permanent: Boolean get() = !timed && this != SUPPLY
}

/** A power-up lying on the field, waiting to be flown into. */
class Capsule(val kind: PowerUp) : Body() {
    var age = 0f

    /** Seconds until it gives up and vanishes, or 0 for "stays until it scrolls away". */
    var ttl = 0f
}

/**
 * What an arcade run has collected so far. It owns the run's [loadout] and rewrites it whenever
 * something is picked up or runs out, so the rest of the sim never needs to know which mode it is in.
 *
 * With [tiered] (the daily and Endless: one long level), the shield, the magnet and overdrive come in
 * two levels. The first pickup is level 1 and stays: a shield until it takes a hit, a magnet and a
 * small boost for good. Another one on top is level 2 for a while ([PowerUp.burst] seconds): seven
 * seconds of invincibility, a stronger magnet, full overdrive. Then it drops back to level 1.
 */
class Arcade(val tiered: Boolean = false) {
    val loadout = Loadout()
    private val stacks = IntArray(PowerUp.values().size)
    private val timers = FloatArray(PowerUp.values().size)
    private val held = BooleanArray(PowerUp.values().size)

    fun stacks(p: PowerUp): Int = stacks[p.ordinal]

    /** True where this power-up comes in two levels in this run. */
    fun twoLevels(p: PowerUp): Boolean = tiered && p in TIERED

    /** 0 = none, 1 = held, 2 = held and boosted for a while. Other power-ups are 0 or 1. */
    fun level(p: PowerUp): Int = when {
        twoLevels(p) -> if (!held[p.ordinal]) 0 else if (timers[p.ordinal] > 0f) 2 else 1
        active(p) -> 1
        else -> 0
    }

    /** Seconds left on a timed power-up (or on level 2 of a two-level one); 0 when it is not running. */
    fun left(p: PowerUp): Float = timers[p.ordinal]

    /** How long the clock on [p] runs when full: its own seconds, or its level 2 for a two-level one. */
    fun clock(p: PowerUp): Float = if (twoLevels(p)) p.burst else p.seconds

    fun active(p: PowerUp): Boolean = when {
        twoLevels(p) -> held[p.ordinal]
        p.timed -> timers[p.ordinal] > 0f
        p == PowerUp.SUPPLY -> false
        else -> stacks[p.ordinal] > 0
    }

    /** False once a power-up has nothing more to give, so the field stops offering it. */
    fun wants(p: PowerUp): Boolean = when {
        p.timed || p == PowerUp.SUPPLY -> true
        else -> stacks[p.ordinal] < p.max
    }

    fun grant(p: PowerUp) {
        when {
            twoLevels(p) -> if (!held[p.ordinal]) held[p.ordinal] = true else timers[p.ordinal] = p.burst
            p.timed -> timers[p.ordinal] = p.seconds
            p == PowerUp.SUPPLY -> {}
            else -> stacks[p.ordinal] = minOf(p.max, stacks[p.ordinal] + 1)
        }
        refresh()
    }

    /** Ends a timed power-up early: a shield that took its hit. */
    fun spend(p: PowerUp) {
        if (p.timed) timers[p.ordinal] = 0f
        if (twoLevels(p)) held[p.ordinal] = false
        refresh()
    }

    /** Runs the clocks down. Calls [expired] for each power-up that just ran out (or dropped back to level 1). */
    inline fun tick(dt: Float, expired: (PowerUp) -> Unit) {
        for (p in PowerUp.values()) {
            if (!p.timed || left(p) <= 0f) continue
            if (drain(p, dt)) expired(p)
        }
    }

    /** Returns true if that was the last of it. */
    fun drain(p: PowerUp, dt: Float): Boolean {
        timers[p.ordinal] -= dt
        if (timers[p.ordinal] > 0f) return false
        timers[p.ordinal] = 0f
        refresh()
        return true
    }

    /** How much faster overdrive makes you: none, the small level 1 boost, or the full one. */
    val boost: Float get() = when (level(PowerUp.OVERDRIVE)) {
        0 -> 1f
        1 -> if (twoLevels(PowerUp.OVERDRIVE)) BOOST_1 else BOOST_2
        else -> BOOST_2
    }

    private fun refresh() {
        val l = loadout
        l.speed = 1f + 0.08f * stacks(PowerUp.SPEED)
        l.comboTime = 1f + 0.2f * stacks(PowerUp.FRENZY)
        l.luck = 0.5f * stacks(PowerUp.LUCK)
        l.shields = if (active(PowerUp.SHIELD)) 1 else 0
        l.magnet = when (level(PowerUp.MAGNET)) { 0 -> 0f; 1 -> MAGNET_1; else -> if (twoLevels(PowerUp.MAGNET)) MAGNET_2 else MAGNET_1 }
        l.echo = active(PowerUp.ECHO)
    }

    companion object {
        /** The power-ups that come in two levels in a tiered run. */
        val TIERED = setOf(PowerUp.SHIELD, PowerUp.MAGNET, PowerUp.OVERDRIVE)

        /** Magnet reach in tiles, level 1 and level 2. */
        const val MAGNET_1 = 3.4f
        const val MAGNET_2 = 5.2f

        /** Overdrive's speed: the small level 1 boost of a tiered run, and the full one. */
        const val BOOST_1 = 1.1f
        const val BOOST_2 = 1.3f
    }
}
