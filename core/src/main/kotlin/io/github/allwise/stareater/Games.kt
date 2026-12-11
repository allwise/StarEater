package io.github.allwise.stareater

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

        /** The boards a finished run goes on: its mode's, and only that. */
        fun forRun(run: RunState): List<Board> = listOf(of(run.mode))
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
     * Reads the top of a board, for showing in the game's own screens. With [seed], only scores whose
     * tag says they were set on that seed (the daily board's window is the service's, not ours).
     * Answers on whatever thread it likes.
     */
    fun loadTop(board: Board, seed: String?, onResult: (WorldTop) -> Unit) {
        onResult(WorldTop(emptyList(), "NO WORLD BOARD HERE"))
    }

    object None : Games {
        override val available = false
    }
}

/** One line of a world board: the rank as the service words it, the player's name, the score, and whether it is the player's own. */
class WorldRow(val rank: String, val name: String, val score: String, val mine: Boolean = false)

/** A world board's top, or why there is none ([error]). */
class WorldTop(val rows: List<WorldRow>, val error: String? = null)

interface GamesListener {
    /** Whether the player is signed in to the service now. */
    fun signedIn(yes: Boolean)

    /** Something worth telling the player: could not sign in, no connection. */
    fun note(text: String)
}

/** What travels with a score: the level reached, a `M` for a run with the full skill tree or a `P` for a pure one, and the seed. URL-safe, as the service insists. */
fun tagFor(level: Int, mastered: Boolean, pure: Boolean, seed: String): String =
    buildString {
        append('L').append(level)
        if (mastered) append(".M")
        if (pure) append(".P")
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
        onResult(WorldTop(listOf(WorldRow("1", "STARRY", "48210"), WorldRow("2", "NOVA", "40130"), WorldRow("3", "KIM", "36770", true), WorldRow("4", "ORBIT", "29900"), WorldRow("5", "ZED", "21050"))))
    }

    override fun show(board: Board?) {
        listener?.note("PRETEND: THE ${board?.name ?: "WHOLE"} BOARD WOULD OPEN HERE")
    }
}
