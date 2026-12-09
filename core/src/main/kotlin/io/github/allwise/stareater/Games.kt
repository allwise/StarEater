package io.github.allwise.stareater

import io.github.allwise.stareater.meta.SeedKey
import io.github.allwise.stareater.sim.GameMode
import io.github.allwise.stareater.sim.RunState

/** The world leaderboards: one for each mode, and the daily run's. Google Play Games on Android. */
enum class Board {
    CAMPAIGN, MATRIX, FLOW, ENDLESS, DAILY;

    companion object {
        fun of(mode: GameMode): Board = values()[mode.ordinal]

        /**
         * The boards a finished run goes on. Every run goes on its mode's board. A campaign run on
         * today's seed from level 1 - the daily run - goes on the daily board as well. (A run that is
         * still going at midnight UTC has missed the daily, and that is fine.)
         */
        fun forRun(run: RunState, today: String = SeedKey.dailyNow()): List<Board> =
            buildList {
                add(of(run.mode))
                if (run.mode == GameMode.CAMPAIGN && run.key == today && run.startLevel == 1) add(DAILY)
            }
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

    object None : Games {
        override val available = false
    }
}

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

    override fun show(board: Board?) {
        listener?.note("PRETEND: THE ${board?.name ?: "WHOLE"} BOARD WOULD OPEN HERE")
    }
}
