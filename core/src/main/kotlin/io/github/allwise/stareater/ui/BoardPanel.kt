package io.github.allwise.stareater.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.Align
import io.github.allwise.stareater.Board
import io.github.allwise.stareater.StarEaterGame
import io.github.allwise.stareater.WorldRow
import io.github.allwise.stareater.WorldTop
import io.github.allwise.stareater.gfx.Flags
import io.github.allwise.stareater.gfx.Gfx
import io.github.allwise.stareater.gfx.Pal

/**
 * One line of a score panel. [note] is a small dim column (a seed, a level, a world place) drawn
 * right-aligned at the panel's note column; [sub] another, left-aligned at the panel's sub column
 * (the diary's seed keys); [gap] leaves a little room above the row, for a row
 * that is not part of the list above it (this run, when it did not make the list).
 */
class PanelRow(
    val rank: String, val name: String, val score: String,
    val note: String = "", val country: String = "",
    val highlight: Boolean = false, val mastered: Boolean = false, val pure: Boolean = false,
    val gap: Boolean = false, val shimmer: Boolean = false, val sub: String = "",
) {
    companion object {
        fun of(r: WorldRow): PanelRow = PanelRow(r.rank.toString(), r.label(), r.score.toString(), country = r.tag.country, highlight = r.mine, mastered = r.tag.mastered, pure = r.tag.pure)
    }
}

/**
 * The score panel of the daily's game-over screen, for every list of scores in the game: a framed
 * box, a title, a rule, and rows of place, flag, name, note and score. The player's own row is cyan.
 */
class BoardPanel(private val g: Gfx) {
    private val flags = Flags(g)

    /**
     * Draws the panel from [bottom] to [top]. With [message] (loading, an error, nobody yet) that is
     * shown instead of rows. [noteX] is where the note column ends, from the panel's left edge; with
     * [flagged] the names make room for a flag. [who] is put after the title, lit like the player's
     * own rows; [subX] is where the rows' [PanelRow.sub] column starts. Gives back where each row
     * was drawn (the top of its text), for a screen that lets the rows be tapped.
     */
    fun draw(
        x: Float, w: Float, top: Float, bottom: Float, title: String, titleColor: Color,
        rows: List<PanelRow>, message: String? = null, messageColor: Color = Pal.DIM,
        age: Float = 0f, rowH: Float = 34f, noteX: Float = 0f, flagged: Boolean = false,
        who: String? = null, subX: Float = 0f,
    ): List<Float> {
        g.rect(x, bottom, w, top - bottom, Pal.PANEL)
        g.frame(x, bottom, w, top - bottom, 2f, Pal.LINE)
        if (who == null) g.text(g.small, title, x + w / 2f, top - 22f, titleColor, 1f, Align.center)
        else {
            val head = "$title  -  "
            val left = x + w / 2f - (g.width(g.small, head) + g.width(g.small, who)) / 2f
            g.text(g.small, head, left, top - 22f, titleColor)
            g.text(g.small, who, left + g.width(g.small, head), top - 22f, Pal.CYAN)
        }
        g.rect(x + 16f, top - 40f, w - 32f, 1f, Pal.LINE)
        val first = top - 70f
        if (message != null) {
            g.paragraph(g.small, message, x + 24f, first - 30f, w - 48f, messageColor, 1f, Align.center)
            return emptyList()
        }
        val at = ArrayList<Float>()
        val charW = g.width(g.body, "0")
        val nameX = x + (if (flagged) 86f else 56f)
        var y = first
        for (r in rows) {
            if (r.gap) y -= rowH * 0.35f
            at += y
            val c = when {
                r.highlight -> Pal.CYAN
                r.shimmer -> g.mix(titleColor, Pal.WHITE, 0.25f + 0.25f * MathUtils.sin(age * 4f))
                else -> Pal.TEXT
            }
            // A row with no name has a date for a place (the daily's diary): that is the row's name.
            g.text(g.body, r.rank, x + 16f, y, if (r.name.isEmpty()) c else Pal.DIM)
            if (flagged && r.country.isNotEmpty()) flags.draw(r.country, x + 52f, y - 17f)
            // The name takes what room the note and the score leave it.
            val scoreW = g.width(g.body, r.score)
            val noteLeft = if (r.note.isNotEmpty() && noteX > 0f) x + noteX - g.width(g.small, r.note) - 10f else x + w - 16f - scoreW - 24f
            val fit = ((noteLeft - nameX) / charW).toInt().coerceAtLeast(3)
            val name = if (r.name.length > fit) r.name.take(fit - 1) + "." else r.name
            g.text(g.body, name, nameX, y, c)
            val markX = nameX + g.width(g.body, name) + 12f
            if (r.mastered) g.star(markX, y - 8f, 8f, 3.4f, 5, 90f + (if (r.shimmer) age * 60f else 0f), Pal.GOLD)
            else if (r.pure) g.star(markX, y - 8f, 8f, 5.6f, 2, 90f, Pal.SHIELD)
            if (r.sub.isNotEmpty() && subX > 0f) g.text(g.small, r.sub, x + subX, y - 3f, if (r.highlight) Pal.CYAN else Pal.DIM)
            if (r.note.isNotEmpty() && noteX > 0f) g.text(g.small, r.note, x + noteX, y - 3f, if (r.highlight) Pal.CYAN else Pal.DIM, 1f, Align.right)
            g.text(g.body, r.score, x + w - 16f, y, c, 1f, Align.right)
            y -= rowH
        }
        return at
    }

    companion object {
        /** The first [n] of [rows], keeping the player's own row if it is further down. */
        fun fit(rows: List<WorldRow>, n: Int): List<WorldRow> {
            if (rows.size <= n) return rows
            val mine = rows.firstOrNull { it.mine }
            val head = rows.take(n)
            return if (mine == null || mine in head) head else head.take(n - 1) + mine
        }

        /** What to say instead of rows, if anything, for a world board that is loading, failed, or empty. */
        fun worldMessage(top: WorldTop?, empty: String): String? = when {
            top == null -> "LOADING..."
            top.error != null -> top.error
            top.rows.isEmpty() -> empty
            else -> null
        }
    }
}

/**
 * Keeps one world board fresh for a screen: asks at the times in [asks] (seconds after it was made;
 * a score just sent takes a moment to land), and again whenever the player signs in.
 */
class WorldFeed(private val game: StarEaterGame, val board: Board, val seed: String?, private val asks: FloatArray = floatArrayOf(0.1f)) {
    var top: WorldTop? = null
        private set
    private var age = 0f
    private var asked = 0
    private var signedIn = game.gamesSignedIn
    private var gone = false

    fun update(dt: Float) {
        if (!game.worldBoards || gone) return
        age += dt
        if (game.gamesSignedIn && !signedIn) {
            // Just signed in: whatever was said before (not signed in) is out of date.
            asked = 0
            age = asks[0]
        }
        signedIn = game.gamesSignedIn
        if (asked < asks.size && age >= asks[asked]) {
            asked++
            game.loadWorld(board, seed) { if (!gone) top = top?.orBetter(it) ?: it }
        }
    }

    /** Asks again on the same schedule as at the start: a score has just been sent. */
    fun again() {
        asked = 0
        age = 0f
    }

    /** Stops listening: a screen that moved on to another board drops this one. */
    fun drop() {
        gone = true
    }
}
