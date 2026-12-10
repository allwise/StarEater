package io.github.allwise.stareater.android

import android.app.Activity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.games.PlayGames
import com.google.android.gms.games.PlayGamesSdk
import com.google.android.gms.games.leaderboard.LeaderboardVariant
import io.github.allwise.stareater.Board
import io.github.allwise.stareater.Games
import io.github.allwise.stareater.GamesListener
import io.github.allwise.stareater.WorldRow
import io.github.allwise.stareater.WorldTop

/**
 * The world leaderboards through Google Play Games Services (the v2 SDK).
 *
 * Signing in is the player's business and Play's: the SDK tries on its own at launch, with Play's
 * own consent card the first time. This never pops a sign-in over the game; only pressing WORLD
 * on the high-score screen asks again, if the player is not in yet. A score that cannot be sent
 * (not signed in) is simply not sent: [io.github.allwise.stareater.StarEaterGame] sends each mode's
 * best again whenever a session signs in, and the board keeps only the best, so nothing is lost.
 *
 * Until the ids in `res/values/games_ids.xml` are filled in, [available] is false and none of the
 * Play Games SDK is touched.
 */
class PlayGamesBoards(private val activity: Activity) : Games {
    private val appId = activity.getString(R.string.games_app_id)
    override val available: Boolean get() = appId.isNotBlank()

    private var listener: GamesListener? = null

    @Volatile
    private var signedIn = false

    private fun idOf(board: Board): String = activity.getString(
        when (board) {
            Board.CAMPAIGN -> R.string.lb_campaign
            Board.MATRIX -> R.string.lb_matrix
            Board.FLOW -> R.string.lb_flow
            Board.ENDLESS -> R.string.lb_endless
            Board.DAILY -> R.string.lb_daily
        }
    )

    /** Called once, on the UI thread, before the game starts. */
    fun init() {
        if (available) PlayGamesSdk.initialize(activity)
    }

    override fun connect(listener: GamesListener) {
        this.listener = listener
        if (!available) return
        activity.runOnUiThread {
            PlayGames.getGamesSignInClient(activity).isAuthenticated().addOnCompleteListener { task ->
                setSignedIn(task.isSuccessful && task.result.isAuthenticated())
            }
        }
    }

    private fun setSignedIn(yes: Boolean) {
        signedIn = yes
        listener?.signedIn(yes)
    }

    override fun submit(board: Board, score: Int, tag: String) {
        val id = idOf(board)
        if (!available || !signedIn || id.isBlank()) return
        // Play queues a score sent without a connection and delivers it later.
        activity.runOnUiThread { PlayGames.getLeaderboardsClient(activity).submitScore(id, score.toLong(), tag) }
    }

    override fun show(board: Board?) {
        if (!available) return
        activity.runOnUiThread {
            if (signedIn) open(board)
            else PlayGames.getGamesSignInClient(activity).signIn().addOnCompleteListener { task ->
                val ok = task.isSuccessful && task.result.isAuthenticated()
                setSignedIn(ok)
                if (ok) open(board) else listener?.note("COULD NOT SIGN IN TO GOOGLE PLAY GAMES${why(task.exception)}")
            }
        }
    }

    private fun open(board: Board?) {
        val client = PlayGames.getLeaderboardsClient(activity)
        val id = board?.let { idOf(it) }?.takeIf { it.isNotBlank() }
        val intent = if (id != null) client.getLeaderboardIntent(id) else client.getAllLeaderboardsIntent()
        intent.addOnSuccessListener { activity.startActivityForResult(it, RC_BOARD) }
            .addOnFailureListener { listener?.note("COULD NOT OPEN THE BOARD${why(it)}") }
    }

    /** Play's status code, for the note on screen: 10 means the console setup does not match this build (SHA-1, package or ids). */
    private fun why(e: Exception?): String = (e as? ApiException)?.let { " (CODE ${it.statusCode})" } ?: ""

    /**
     * The top of a board for the game's own screens. With [seed], only scores whose tag ends in that seed
     * (Play's "today" is its own window, not the game's day), and the player's own row is added at the end
     * if it is not among them.
     */
    override fun loadTop(board: Board, seed: String?, onResult: (WorldTop) -> Unit) {
        val id = idOf(board)
        if (!available || id.isBlank()) { onResult(WorldTop(emptyList(), "NO WORLD BOARD HERE")); return }
        if (!signedIn) { onResult(WorldTop(emptyList(), "NOT SIGNED IN TO PLAY GAMES - PRESS WORLD")); return }
        activity.runOnUiThread {
            val client = PlayGames.getLeaderboardsClient(activity)
            val span = LeaderboardVariant.TIME_SPAN_DAILY
            val collection = LeaderboardVariant.COLLECTION_PUBLIC
            PlayGames.getPlayersClient(activity).currentPlayer.addOnCompleteListener { me ->
                val myId = if (me.isSuccessful) me.result?.playerId else null
                client.loadTopScores(id, span, collection, 25).addOnCompleteListener { top ->
                    val rows = if (top.isSuccessful) readRows(top.result?.get(), seed, myId) else null
                    if (rows == null) { onResult(WorldTop(emptyList(), "COULD NOT READ THE WORLD BOARD${why(top.exception)}")); return@addOnCompleteListener }
                    if (rows.any { it.mine }) { onResult(WorldTop(rows.take(8))); return@addOnCompleteListener }
                    // Not in the top: add the player's own row, with its own rank.
                    client.loadPlayerCenteredScores(id, span, collection, 1).addOnCompleteListener { mine ->
                        val own = if (mine.isSuccessful) readRows(mine.result?.get(), seed, myId)?.filter { it.mine } ?: emptyList() else emptyList()
                        onResult(WorldTop(rows.take(7) + own))
                    }
                }
            }
        }
    }

    /** Copies a page of scores out and gives the buffer back. Null if there was none to read. */
    private fun readRows(data: com.google.android.gms.games.LeaderboardsClient.LeaderboardScores?, seed: String?, myId: String?): List<WorldRow>? {
        if (data == null) return null
        val buffer = data.scores
        try {
            val rows = ArrayList<WorldRow>()
            for (i in 0 until buffer.count) {
                val s = buffer.get(i)
                if (seed != null && !s.scoreTag.endsWith(seed)) continue
                val mine = myId != null && s.scoreHolder?.playerId == myId
                rows += WorldRow(s.displayRank, s.scoreHolderDisplayName, s.displayScore, mine)
            }
            return rows
        } finally {
            buffer.release()
            data.release()
        }
    }

    private companion object {
        const val RC_BOARD = 9001
    }
}
