package io.github.allwise.stareater.android

import android.app.Activity
import com.google.android.gms.games.PlayGames
import com.google.android.gms.games.PlayGamesSdk
import io.github.allwise.stareater.Board
import io.github.allwise.stareater.Games
import io.github.allwise.stareater.GamesListener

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
                if (ok) open(board) else listener?.note("COULD NOT SIGN IN TO GOOGLE PLAY GAMES")
            }
        }
    }

    private fun open(board: Board?) {
        val client = PlayGames.getLeaderboardsClient(activity)
        val id = board?.let { idOf(it) }?.takeIf { it.isNotBlank() }
        val intent = if (id != null) client.getLeaderboardIntent(id) else client.getAllLeaderboardsIntent()
        intent.addOnSuccessListener { activity.startActivityForResult(it, RC_BOARD) }
            .addOnFailureListener { listener?.note("COULD NOT OPEN THE BOARD - TRY AGAIN LATER") }
    }

    private companion object {
        const val RC_BOARD = 9001
    }
}
