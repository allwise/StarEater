package io.github.allwise.stareater

import io.github.allwise.stareater.meta.SeedKey
import io.github.allwise.stareater.sim.GameMode
import io.github.allwise.stareater.sim.RunState

/** The world leaderboards: one for each mode, the daily run's among them. Google Play Games on Android. */
enum class Board {
    CAMPAIGN, MATRIX, FLOW, ENDLESS, DAILY;

    companion object {
        fun of(mode: GameMode): Board = when (mode) {
            GameMode.CAMPAIGN -> CAMPAIGN
            GameMode.MATRIX -> MATRIX
            GameMode.FLOW -> FLOW
            GameMode.ENDLESS -> ENDLESS
            GameMode.DAILY -> DAILY
        }

        /**
         * The boards a finished run goes on: its mode's, and only that. A daily run whose day has turned
         * while it was played ([today] is the seed of the day now) goes nowhere: the service's day has
         * moved on to another course, and the score would sit on it under the wrong seed.
         */
        fun forRun(run: RunState, today: String = SeedKey.dailyNow()): List<Board> =
            if (run.mode == GameMode.DAILY && run.key != today) emptyList() else listOf(of(run.mode))
    }
}

/**
 * Online leaderboards (and whatever else a games service gives later). Google Play Games on Android;
 * on desktop there is nothing, and the local high-score boards are all there is.
 *
 * Like [Store] it answers on whatever thread it likes, and [StarEaterGame] moves the answers over to
 * the game's own thread.
 */
interface Games {
    /** False where there is no service: desktop, or an Android build that has not been given its Play Console ids. */
    val available: Boolean

    /** Starts talking to the service, and signs in if the player has not said no. */
    fun connect(listener: GamesListener) {}

    /**
     * Sends a score. The service keeps only a player's best, so sending a worse one is harmless, and
     * one sent while offline waits for a connection. [tag] is a short note travelling with it (see [tagFor]).
     */
    fun submit(board: Board, score: Int, tag: String) {}

    /** Opens the service's own board for [board], or the list of all of them for null. Signs in first if need be. */
    fun show(board: Board?) {}

    /**
     * Reads the top of a board, for showing in the game's own screens: today's for the daily, of all
     * time for the rest. With [seed], only scores whose tag says they were set on that seed (see
     * [worldTop]). Answers on whatever thread it likes.
     */
    fun loadTop(board: Board, seed: String?, onResult: (WorldTop) -> Unit) {
        onResult(WorldTop(emptyList(), "NO WORLD BOARD HERE"))
    }

    object None : Games {
        override val available = false
    }
}

/**
 * One line of a world board: its place, the player's name on the service, the score, what its tag
 * says (initials, country, level...), and whether it is the player's own.
 */
class WorldRow(val rank: Int, val player: String, val score: Long, val tag: ScoreTag, val mine: Boolean = false) {
    /** The three letters if the score carries them, then the service's name: `KIM (allwise)`. ASCII only, as the font is. */
    fun label(max: Int = 22): String {
        val name = player.filter { it.code in 32..126 }.trim()
        val tla = tag.initials
        val full = when {
            tla.isEmpty() -> name.ifEmpty { "?" }
            name.isEmpty() || name.equals(tla, ignoreCase = true) -> tla
            else -> "$tla ($name)"
        }
        if (full.length <= max) return full
        return if (tla.isNotEmpty() && max >= tla.length + 5) "$tla (${name.take(max - tla.length - 4)}.)" else full.take(max)
    }
}

/** A world board's top, or why there is none ([error]); [total] is how many are on it, 0 if unknown. */
class WorldTop(val rows: List<WorldRow>, val error: String? = null, val total: Int = 0) {
    /** The player's own row, if they are on it. */
    val mine: WorldRow? get() = rows.firstOrNull { it.mine }

    /** What to show once [answer] has come in: that, unless it is a failure and this is not. */
    fun orBetter(answer: WorldTop): WorldTop = if (answer.error != null && error == null) this else answer
}

/** A score as the service hands it over, before [worldTop] sorts out what to show. */
class RawScore(val rank: Long, val player: String, val score: Long, val tag: String?, val mine: Boolean)

/**
 * Turns a page of the service's top scores (and the player's own, if it is not on the page) into what
 * the game shows. With [seed], only scores set on that seed are kept and they are numbered afresh
 * (the service's daily window can hold a run that began on yesterday's course, or one from an old
 * build whose day turned at another hour). [complete] says the page held the whole board; [total]
 * is the service's own count.
 */
fun worldTop(top: List<RawScore>, own: RawScore?, seed: String?, limit: Int = 10, complete: Boolean = false, total: Long = -1): WorldTop {
    fun fits(r: RawScore) = seed == null || ScoreTag.parse(r.tag).seed == seed
    val kept = top.filter { fits(it) }
    val rows = ArrayList<WorldRow>()
    for ((i, r) in kept.withIndex()) {
        val rank = if (seed == null) r.rank.toInt() else i + 1
        rows += WorldRow(rank, r.player, r.score, ScoreTag.parse(r.tag), r.mine)
    }
    var shown = rows.take(limit)
    val mine = rows.firstOrNull { it.mine }
    if (mine != null && mine !in shown) shown = shown.take(limit - 1) + mine
    if (mine == null && own != null && fits(own)) {
        // Below the page: its rank less the scores above it on the page that were left out.
        val above = top.count { it.rank < own.rank && !fits(it) }
        shown = shown.take(limit - 1) + WorldRow((own.rank - above).toInt(), own.player, own.score, ScoreTag.parse(own.tag), true)
    }
    val count = when {
        complete -> kept.size
        total > 0 -> (total - (top.size - kept.size)).toInt().coerceAtLeast(kept.size)
        else -> 0
    }
    return WorldTop(shown, total = count)
}

/**
 * What travels with a score. Written as dot-separated parts: `L12` the level, `M` a run with the full
 * skill tree, `P` a pure one, `iKIM` the initials, `cNO` the country, and the seed key last (builds
 * before 0.5 look for it at the end).
 */
class ScoreTag(
    val level: Int = 0, val mastered: Boolean = false, val pure: Boolean = false,
    val seed: String = "", val initials: String = "", val country: String = "",
) {
    companion object {
        fun parse(tag: String?): ScoreTag {
            if (tag.isNullOrEmpty()) return ScoreTag()
            var level = 0; var mastered = false; var pure = false
            var seed = ""; var initials = ""; var country = ""
            for (part in tag.split('.')) when {
                // A seed key first: one can look like a level (L23456).
                SeedKey.isValid(part) -> seed = part
                part.length > 1 && part[0] == 'L' && part.drop(1).all { it.isDigit() } -> level = part.drop(1).toIntOrNull() ?: 0
                part == "M" -> mastered = true
                part == "P" -> pure = true
                part.length in 2..4 && part[0] == 'i' -> initials = part.drop(1).filter { it in 'A'..'Z' }
                part.length == 3 && part[0] == 'c' -> country = part.drop(1).filter { it in 'A'..'Z' }.takeIf { it.length == 2 } ?: ""
            }
            return ScoreTag(level, mastered, pure, seed, initials, country)
        }
    }
}

interface GamesListener {
    /** Whether the player is signed in to the service now. */
    fun signedIn(yes: Boolean)

    /** Something worth telling the player: could not sign in, no connection. */
    fun note(text: String)
}

/** What travels with a score (see [ScoreTag]). URL-safe, as the service insists. */
fun tagFor(level: Int, mastered: Boolean, pure: Boolean, seed: String, initials: String = "", country: String = ""): String =
    buildString {
        append('L').append(level)
        if (mastered) append(".M")
        if (pure) append(".P")
        val tla = initials.uppercase().filter { it in 'A'..'Z' }.take(3)
        if (tla.isNotEmpty()) append(".i").append(tla)
        val cc = country.uppercase()
        if (cc.length == 2 && cc.all { it in 'A'..'Z' }) append(".c").append(cc)
        if (seed.isNotEmpty()) append('.').append(seed)
    }

/**
 * A pretend service for trying the world-board buttons on desktop (`trial=1`): signed in at once,
 * and what would have been sent is kept in [sent] for the tests.
 */
class PretendGames : Games {
    override val available = true
    private var listener: GamesListener? = null
    val sent = ArrayList<Triple<Board, Int, String>>()

    override fun connect(listener: GamesListener) {
        this.listener = listener
        listener.signedIn(true)
    }

    override fun submit(board: Board, score: Int, tag: String) {
        sent += Triple(board, score, tag)
    }

    override fun loadTop(board: Board, seed: String?, onResult: (WorldTop) -> Unit) {
        // A made-up board where one score is on another seed, to show the filtering at work.
        val s = seed ?: "QWERTY"
        val raw = listOf(
            RawScore(1, "Starry Nyx", 48210, tagFor(9, false, false, s, "STR", "NO"), false),
            RawScore(2, "Elsewhere", 45000, tagFor(8, false, false, "ZZZZZZ", "ZED", "US"), false),
            RawScore(3, "Novanaut", 40130, tagFor(8, false, false, s, "NOV", "SE"), false),
            RawScore(4, "Allwise", 36770, tagFor(7, true, false, s, "KIM", "NO"), true),
            RawScore(5, "orbit_the_great_and_long", 29900, tagFor(6, false, false, s, "ORB", "DE"), false),
            RawScore(6, "Zed", 21050, tagFor(5, false, false, s, "", "GB"), false),
            RawScore(7, "Pierre", 18800, tagFor(5, false, false, s, "PIE", "FR"), false),
        )
        onResult(worldTop(raw, null, seed, complete = true))
    }

    override fun show(board: Board?) {
        listener?.note("PRETEND: THE ${board?.name ?: "WHOLE"} BOARD WOULD OPEN HERE")
    }
}
