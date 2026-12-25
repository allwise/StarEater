package io.github.allwise.stareater.ui

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input.Keys
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.Align
import io.github.allwise.stareater.Board
import io.github.allwise.stareater.StarEaterGame
import io.github.allwise.stareater.WorldTop
import io.github.allwise.stareater.audio.Sfx
import io.github.allwise.stareater.audio.Tune
import io.github.allwise.stareater.gfx.Gfx
import io.github.allwise.stareater.gfx.Pal
import io.github.allwise.stareater.gfx.Sparkles
import io.github.allwise.stareater.gfx.WorldRenderer
import io.github.allwise.stareater.meta.SeedKey
import io.github.allwise.stareater.sim.GameMode
import io.github.allwise.stareater.sim.RunState
import kotlin.math.exp

/**
 * End of a run: bank the stardust, and take three initials if the score made a board.
 *
 * The initials are three wheels. Slide a finger up or down - anywhere - to turn the lit one, tap to
 * the left or right of them to move along (or tap a wheel to pick it). A keyboard can just type.
 */
class GameOverScreen(game: StarEaterGame, private val run: RunState) : Screen(game) {
    private val mode = run.mode

    /** The daily earns no stardust: it is for the board. */
    private val dust = if (mode == GameMode.DAILY) 0 else game.profile.bankable(run.dust.toInt())
    private val mastered = !mode.arcade && game.profile.mastered

    /** An arcade or endless run that never touched its pockets. */
    private val pure = mode.pockets && run.pure
    private val sparkles = Sparkles(game.gfx)
    private var rank = 0
    private var seedRank = 0
    private var entering = false
    private val name = CharArray(3)
    private var slot = 0

    /** The share line has been put on the clipboard. */
    private var copied = false

    private val daily = mode == GameMode.DAILY

    /** Skins this run earned, to say so once. */
    private var earned = ""

    /** This run is the best of today's daily tries so far (and so is on the local list). */
    private var newBest = false

    /** A daily run belongs to the day it was started on, even if that is over by now. */
    private val startedMs = if (run.startedMs > 0) run.startedMs else System.currentTimeMillis()
    private val dayOver: Boolean get() = run.key != SeedKey.dailyNow()

    /**
     * This mode's world board (today's, for the daily), asked for now and again a little later: the
     * score just sent needs a moment to land. The daily always shows it; the others on the WORLD toggle.
     */
    private val feed: WorldFeed? = if (game.worldBoards) WorldFeed(game, Board.of(mode), if (daily) SeedKey.dailyNow() else null, WORLD_ASKS) else null
    private var showWorld = daily || game.devWorld
    private val panel = BoardPanel(game.gfx)

    /** When this run went onto the local board, to find it there again; 0 while it has not. */
    private var savedAt = 0L

    /** The middle of the left half: this run. The right half is a board. */
    private val cx = LEFT_CX

    /** Each wheel's position in letters; a whole number when it is at rest on one. */
    private val wheel = FloatArray(3)
    private var dragPointer = -1
    private var dragY = 0f
    private var dragFrom = 0f
    private var dragMoved = false
    private var dragOnSlot = false
    private var lastY = 0f
    private var lastT = 0f
    private var spinning = 0f
    private lateinit var slots: SavedSlots

    override val typing: Boolean get() = entering

    override fun show() {
        val p = game.profile
        // The daily keeps one row a day, the best of its tries, and asks nobody's initials.
        rank = if (daily) 0 else p.rankFor(run.score, mode)
        seedRank = if (mode.arcade) 0 else p.seedRankFor(run.key, run.score)
        if (daily) newBest = p.recordDaily(p.initials, run.score, run.level, startedMs, run.key)
        p.finishRun(dust, if (mode == GameMode.CAMPAIGN) run.level else 0)
        p.reached(mode, run.level)
        p.noteFeats(run)
        earned = p.claimSkins().joinToString("  -  ") { "NEW ${it.slot.one}: ${it.title}" }
        if (mode == GameMode.DAILY && run.key == SeedKey.dailyNow()) p.finishedDaily(SeedKey.today(), run.score)
        // The seed tab of the high scores is the campaign's: the other modes leave it be.
        if (mode == GameMode.CAMPAIGN && run.key.isNotEmpty()) p.lastSeed = run.key
        // A score is worth initials if it makes the open board or the board for its own seed.
        // The daily asks too, whenever the run is the day's best (the one the world board keeps).
        entering = if (daily) newBest else rank > 0 || seedRank > 0
        // The world gets the initials too, so a run that asks for them is sent once they are in.
        if (!entering) game.submitRun(run, mastered, pure, p.initials)
        p.initials.toCharArray().copyInto(name)
        for (i in 0 until 3) wheel[i] = (name[i] - 'A').toFloat()
        // The jingle gets the room to itself, then the quiet tune creeps in underneath.
        val salute = rank in 1..3 || seedRank == 1 || run.won || newBest
        game.audio.play(if (salute) Sfx.HIGH_SCORE else Sfx.GAME_OVER)
        game.audio.tune(Tune.AFTER, after = if (salute) 2.7f else 1.5f, fadeIn = 2.5f)

        // The left half is this run, under two rows of two buttons; the right half is a board.
        val y = 34f
        val bw = 230f
        val bx0 = cx - bw - 5f
        val bx1 = cx + 5f
        if (daily) {
            val left = p.dailyTriesLeft(SeedKey.today())
            button(bx0, y + 52f, bw, 44f, if (left == Int.MAX_VALUE) "TRY AGAIN" else if (left > 0) "TRY AGAIN ($left LEFT)" else "NO TRIES LEFT") { game.startDaily() }.enabled = left > 0
            button(bx1, y + 52f, bw, 44f, "COPY SCORE") {
                Gdx.app.clipboard.contents = SeedKey.shareLine(run.score, run.level, startedMs)
                copied = true
            }
            button(bx0, y, bw, 44f, "GOOGLE PLAY") { game.showWorldBoard(Board.DAILY) }.accent = Pal.GOLD
            button(bx1, y, bw, 44f, "MENU") { game.go(MenuScreen(game)) }
        } else {
            button(bx0, y + 52f, bw, 44f, "NEW RUN") { again(SeedKey.random(), p.startLevel) }
            // The same run again, from wherever this one began.
            button(bx1, y + 52f, bw, 44f, "SAME SEED") { again(run.key, run.startLevel) }.enabled = SeedKey.isValid(run.key)
            button(bx0, y, bw, 44f, if (p.mastered) "SKIN SHOP" else "SKILL TREE") { game.go(if (p.mastered) SkinScreen(game) else SkillScreen(game)) }
            button(bx1, y, bw, 44f, "MENU") { game.go(MenuScreen(game)) }
        }
        button(cx + 70f, SLOT_Y + 4f, 110f, 44f, "OK") { confirm() }.accent = Pal.GOLD
        // Added after the four above and OK, before the slots: screens index into the buttons by position.
        if (!daily) {
            // The board's own two buttons, along the bottom of the panel: yours or the world's, and Play's own list.
            button(PANEL_X + 16f, PANEL_BOTTOM + 14f, 190f, 40f, "WORLD") {
                showWorld = !showWorld
                buttons[5].label = if (showWorld) "YOURS" else "WORLD"
            }.also { it.small = true; it.accent = Pal.GOLD; if (showWorld) it.label = "YOURS" }
            button(PANEL_X + PANEL_W - 206f, PANEL_BOTTOM + 14f, 190f, 40f, "GOOGLE PLAY") { game.showWorldBoard(Board.of(mode)) }.also { it.small = true }
        }
        // Hold a slot to keep this run's seed, to come back to it later.
        slots = SavedSlots(this, game, cx - 122f, SLOTS_Y, wide = false, current = { run.key.takeIf { SeedKey.isValid(it) } })
        refresh()
    }

    /** Another go in the same mode: straight in for the campaign, by way of the pockets for the others. */
    private fun again(key: String, level: Int) {
        val next = SeedKey.newRun(key, mode, level)
        game.go(if (mode.arcade) PocketShop(game, next, pitStop = false) else IntroScreen(game, next))
    }

    private fun refresh() {
        for ((i, b) in buttons.withIndex()) b.visible = if (i == 4) entering else !entering
        // No world board where there is no service (the desktop).
        if (daily) buttons[2].visible = buttons[2].visible && game.worldBoards
        else {
            buttons[5].visible = buttons[5].visible && feed != null
            buttons[6].visible = buttons[6].visible && game.worldBoards
        }
        slots.visible = !entering && !daily
        focus = if (entering) 4 else 0
    }

    private fun confirm() {
        if (!entering) return
        val p = game.profile
        savedAt = System.currentTimeMillis()
        // The daily's diary row is already in: only the initials change.
        if (daily) p.signDaily(String(name), run.key)
        else p.addScore(String(name), run.score, run.level, mastered, savedAt, run.key, mode, pure)
        game.submitRun(run, mastered, pure, String(name))
        feed?.again()
        entering = false
        dragPointer = -1
        refresh()
    }

    override fun back() {
        if (entering) confirm() else game.go(MenuScreen(game))
    }

    /** Turns a wheel by whole letters (the keyboard's way of doing it). */
    private fun spin(i: Int, by: Int) {
        slot = i
        spinning = 0f
        setWheel(i, MathUtils.round(wheel[i]) + by.toFloat())
    }

    /** Moves a wheel, and clicks - softly, in the ear and in the hand - each time a new letter comes up. */
    private fun setWheel(i: Int, pos: Float) {
        wheel[i] = pos
        val letter = 'A' + Math.floorMod(MathUtils.round(pos), 26)
        if (letter == name[i]) return
        name[i] = letter
        game.audio.play(Sfx.UI_TICK)
        game.buzz()
    }

    private fun select(i: Int) {
        val next = Math.floorMod(i, 3)
        if (next == slot) return
        // Leave the old wheel sitting squarely on its letter.
        wheel[slot] = MathUtils.round(wheel[slot]).toFloat()
        spinning = 0f
        slot = next
        game.audio.play(Sfx.UI_TICK, 1.35f)
        game.buzz()
    }

    /** A released wheel coasts, slows, and settles onto the nearest letter. */
    private fun coast(dt: Float) {
        if (dragPointer >= 0) return
        val pos = wheel[slot]
        if (kotlin.math.abs(spinning) > 1.5f) {
            setWheel(slot, pos + spinning * dt)
            spinning *= exp(-3.2f * dt)
        } else {
            spinning = 0f
            val rest = MathUtils.round(pos).toFloat()
            if (pos != rest) wheel[slot] = if (kotlin.math.abs(rest - pos) < 0.01f) rest else pos + (rest - pos) * (1f - exp(-20f * dt))
        }
    }

    override fun render(dt: Float) {
        age += dt
        if (entering) coast(dt)
        feed?.update(dt)
        val party = rank > 0 || seedRank == 1 || run.won || newBest
        g.rect(0f, 0f, Gfx.W, Gfx.H, Pal.BG)
        g.glow(cx, 470f, 360f, if (party) Pal.GOLD else Pal.RED, 0.14f)
        if (party) sparkles.celebrate(dt)
        sparkles.draw(dt)
        val heading = when { run.won -> "CAMPAIGN COMPLETE"; run.demoEnd -> "DEMO COMPLETE"; else -> "GAME OVER" }
        val headColor = if (party || run.demoEnd) rainbow(age * 0.6f) else Pal.RED
        // The half is too narrow for the long headings in the huge letters.
        if (g.width(g.huge, heading) <= LEFT_W) g.text(g.huge, heading, cx, 518f, headColor, 1f, Align.center)
        else g.text(g.big, heading, cx, 500f, headColor, 1f, Align.center)
        val sub = when {
            run.demoEnd -> "BOSS 1 DOWN. THE REST IS IN THE FULL GAME."
            run.won -> "ALL THREE BOSSES DOWN. EVERY MODE IS OPEN."
            mode.arcade -> if (pure) "${mode.title}  -  A PURE RUN" else mode.title
            else -> null
        }
        if (sub != null) g.text(g.small, sub, cx, 452f, if (run.demoEnd || run.won) Pal.GOLD else if (pure) Pal.SHIELD else Pal.DIM, 1f, Align.center)

        // The score counts up, because of course it does.
        val shown = (run.score * (age / 0.8f).coerceAtMost(1f)).toInt()
        g.text(g.big, shown.toString(), cx, 418f, Pal.TEXT, 1f, Align.center)
        g.text(g.tiny, "SCORE", cx, 382f, Pal.DIM, 1f, Align.center)

        if (daily) {
            stat(cx - 165f, "LEVEL", run.level.toString())
            stat(cx - 55f, "STARS", run.starsEaten.toString())
            stat(cx + 55f, "BEST COMBO", "x${run.bestCombo}")
            if (dayOver) stat(cx + 165f, "BEST ${SeedKey.dayLabel(startedMs).uppercase()}", game.profile.dailyBestOn(run.key).toString(), Pal.STAR)
            else stat(cx + 165f, "BEST TODAY", game.profile.dailyBestToday(SeedKey.today()).toString(), Pal.STAR)
        } else {
            stat(cx - 192f, if (mode == GameMode.ENDLESS) "WAVE" else "LEVEL", run.level.toString())
            stat(cx - 96f, "STARS", run.starsEaten.toString())
            stat(cx, "BEST COMBO", "x${run.bestCombo}")
            stat(cx + 96f, "STARDUST", "+$dust", Pal.STAR)
            stat(cx + 192f, "SEED", if (run.key.isEmpty()) "-" else SeedKey.pretty(run.key), Pal.CYAN)
        }

        val pulse = 0.75f + 0.25f * MathUtils.sin(age * 6f)
        if (earned.isNotEmpty()) g.text(g.tiny, earned, cx, 295f, Pal.GOLD, pulse, Align.center)
        if (daily) {
            if (newBest) g.text(g.body, "NEW BEST FOR ${if (dayOver) SeedKey.dayLabel(startedMs).uppercase() else "TODAY"}!", cx, 276f, rainbow(age * 0.9f), pulse, Align.center)
            if (!entering) g.text(g.small, if (copied) "COPIED. A NEW DAILY IN ${SeedKey.countdown(SeedKey.untilTomorrow())}." else "A NEW DAILY IN ${SeedKey.countdown(SeedKey.untilTomorrow())}.", cx, if (newBest) 244f else 270f, Pal.DIM, 1f, Align.center)
        }
        when {
            rank > 0 -> {
                g.text(g.body, "HIGH SCORE!  RANK #$rank", cx, 276f, rainbow(age * 0.9f), pulse, Align.center)
                val extra = listOfNotNull("MASTERED".takeIf { mastered }, "#$seedRank ON THIS SEED".takeIf { seedRank > 0 }).joinToString("  -  ")
                if (extra.isNotEmpty()) g.text(g.small, extra, cx, 250f, Pal.GOLD, 1f, Align.center)
            }
            seedRank > 0 -> g.text(g.body, "#$seedRank ON SEED ${SeedKey.pretty(run.key)}", cx, 276f, Pal.CYAN, pulse, Align.center)
            daily -> {}
            else -> g.text(g.small, "${game.profile.stardust} STARDUST BANKED. GO SPEND IT.", cx, 270f, Pal.DIM, 1f, Align.center)
        }

        if (entering) {
            val hint = if (game.keyHints) "TYPE YOUR INITIALS, THEN ENTER" else "SLIDE TO TURN  -  TAP TO MOVE ALONG"
            g.text(g.tiny, hint, cx, 230f, Pal.DIM, 1f, Align.center)
            val cy = SLOT_Y + SLOT_H / 2f
            for (i in 0 until 3) {
                val x = slotX(i)
                val on = i == slot
                g.rect(x - SLOT_W / 2f, SLOT_Y, SLOT_W, SLOT_H, if (on) Pal.PANEL_HI else Pal.PANEL)
                g.frame(x - SLOT_W / 2f, SLOT_Y, SLOT_W, SLOT_H, 2f, if (on) Pal.GOLD else Pal.LINE)
                // The wheel: the letter in the window, and its neighbours fading away above and below.
                // Sliding up brings the next letter up from underneath.
                val pos = wheel[i]
                val at = MathUtils.round(pos)
                val off = pos - at
                for (k in -2..2) {
                    val dy = (off - k) * WHEEL_ROW
                    val fade = 1f - kotlin.math.abs(dy) / (WHEEL_ROW * 1.7f)
                    if (fade <= 0f) continue
                    val letter = 'A' + Math.floorMod(at + k, 26)
                    val centred = kotlin.math.abs(dy) < WHEEL_ROW / 2f
                    g.glyphAt(g.big, letter, x, cy + dy, if (centred) Pal.TEXT else Pal.DIM, if (centred) 1f else fade * (if (on) 0.8f else 0.3f))
                }
                if (on) {
                    val nudge = 2f * MathUtils.sin(age * 5f)
                    g.triangle(x - 8f, SLOT_Y + SLOT_H + 36f + nudge, x + 8f, SLOT_Y + SLOT_H + 36f + nudge, x, SLOT_Y + SLOT_H + 46f + nudge, Pal.GOLD)
                    g.triangle(x - 8f, SLOT_Y - 36f - nudge, x + 8f, SLOT_Y - 36f - nudge, x, SLOT_Y - 46f - nudge, Pal.GOLD)
                }
            }
        }
        if (showWorld) worldPanel() else yourPanel()
        slots.update(dt)
        drawButtons()
        if (daily) return
        val keep = if (SeedKey.isValid(run.key)) "HOLD A SLOT TO KEEP ${SeedKey.pretty(run.key)}" else "SAVED SEEDS"
        slots.caption(g, keep, cx, SLOTS_Y + 62f, Align.center)
    }

    /** The right half: the world's top for this mode (today's, for the daily), or your last days where there is no service. */
    private fun worldPanel() {
        val f = feed
        if (f == null) {
            val days = game.profile.dailyHistory(10)
            val rows = days.map { e ->
                val today = e.seed == SeedKey.dailyNow()
                PanelRow(if (today) "TODAY" else SeedKey.dayLabel(e.epochMs), "", e.score.toString(), note = "LV ${e.level}", highlight = today, sub = SeedKey.pretty(e.seed))
            }
            // Without a name column the date sits where the place would.
            panel.draw(PANEL_X, PANEL_W, PANEL_TOP, PANEL_BOTTOM, "YOUR LAST DAYS", Pal.GOLD, rows, if (rows.isEmpty()) "NO DAILY RUNS YET." else null, rowH = 34f, noteX = 300f, who = game.profile.initials, subX = 120f)
            return
        }
        val top = f.top
        val title = if (daily) "TODAY'S WORLD TOP" else "WORLD TOP  -  ${mode.title}"
        val msg = BoardPanel.worldMessage(top, if (daily) "NO SCORES YET TODAY" else "NO SCORES YET")
        val rows = if (top == null || msg != null) emptyList() else BoardPanel.fit(top.rows, 10).map { PanelRow.of(it) }
        panel.draw(PANEL_X, PANEL_W, PANEL_TOP, PANEL_BOTTOM, title, Pal.GOLD, rows, msg, if (top?.error != null) Pal.ORANGE else Pal.DIM, age, rowH = if (daily) 34f else ROW_H, flagged = true)
        if (top != null && top.total > 0 && msg == null) g.text(g.tiny, "${top.total} ON THE BOARD", PANEL_X + PANEL_W / 2f, PANEL_BOTTOM + (if (daily) 22f else 78f), Pal.DIM, 1f, Align.center)
    }

    /**
     * The right half for the modes with a board of their own: your top ten, with this run lit up in
     * it (spelled out as the wheels turn while the initials go in), or under it when it did not make it.
     */
    private fun yourPanel() {
        val p = game.profile
        val board = p.topScores(mode, limit = BOARD_ROWS)
        val rows = ArrayList<PanelRow>()
        val live = if (entering) String(name) else p.initials
        val mine = if (savedAt > 0) board.firstOrNull { it.epochMs == savedAt && it.score == run.score } else null
        fun row(place: Int, e: io.github.allwise.stareater.meta.ScoreEntry, hi: Boolean) =
            PanelRow(place.toString(), e.name, e.score.toString(), note(e.seed, e.level), highlight = hi, mastered = e.mastered, pure = e.pure, shimmer = place == 1 && !hi)
        val thisRun = PanelRow(if (rank > 0) rank.toString() else "-", live, run.score.toString(), note(run.key, run.level), highlight = true, mastered = mastered, pure = pure, gap = true)
        if (entering && rank in 1..BOARD_ROWS) {
            // Not on the board yet: drawn in where it is going.
            val before = board.take(rank - 1)
            before.forEachIndexed { i, e -> rows += row(i + 1, e, false) }
            rows += PanelRow(rank.toString(), live, run.score.toString(), note(run.key, run.level), highlight = true, mastered = mastered, pure = pure)
            board.drop(rank - 1).take(BOARD_ROWS - rank).forEachIndexed { i, e -> rows += row(rank + 1 + i, e, false) }
        } else {
            board.forEachIndexed { i, e -> rows += row(i + 1, e, e === mine) }
            if (mine == null) rows += thisRun
        }
        panel.draw(PANEL_X, PANEL_W, PANEL_TOP, PANEL_BOTTOM, "YOUR TOP $BOARD_ROWS  -  ${mode.title}", Pal.STAR, rows, age = age, rowH = ROW_H, noteX = 318f)
        if (!game.worldBoards) return
    }

    /** A board row's small column: the seed and the level. */
    private fun note(seed: String, level: Int): String {
        val lv = (if (mode == GameMode.ENDLESS) "W" else "LV") + " $level"
        return if (SeedKey.isValid(seed)) "${SeedKey.pretty(seed)}  $lv" else lv
    }

    /** Cycles smoothly through the party palette. */
    private fun rainbow(t: Float): Color {
        val colors = WorldRenderer.PARTY
        val f = ((t % 1f) + 1f) % 1f * colors.size
        val i = f.toInt() % colors.size
        return g.mix(colors[i], colors[(i + 1) % colors.size], f - f.toInt())
    }

    private fun stat(x: Float, label: String, value: String, c: Color = Pal.TEXT) {
        g.text(g.body, value, x, 340f, c, 1f, Align.center)
        g.text(g.tiny, label, x, 312f, Pal.DIM, 1f, Align.center)
    }

    private fun slotX(i: Int): Float = cx - 60f + (i - 1) * (SLOT_W + 12f)

    override fun keyDown(key: Int): Boolean {
        if (!entering) return super.keyDown(key)
        when (key) {
            Keys.LEFT -> select(slot - 1)
            Keys.RIGHT -> select(slot + 1)
            Keys.UP -> spin(slot, 1)
            Keys.DOWN -> spin(slot, -1)
            Keys.BACKSPACE -> select(slot - 1)
            Keys.ENTER, Keys.NUMPAD_ENTER, Keys.ESCAPE, Keys.BACK -> { game.audio.play(Sfx.UI_OK); confirm() }
            else -> return false
        }
        return true
    }

    override fun keyTyped(c: Char) {
        if (!entering || !c.isLetter()) return
        val up = c.uppercaseChar()
        if (up !in 'A'..'Z') return
        spinning = 0f
        name[slot] = up
        wheel[slot] = (up - 'A').toFloat()
        slot = (slot + 1).coerceAtMost(2)
    }

    private fun slotAt(x: Float): Int = (0 until 3).firstOrNull { kotlin.math.abs(x - slotX(it)) <= SLOT_W / 2f + 6f } ?: -1

    override fun touchDown(x: Float, y: Float, pointer: Int) {
        // The buttons keep working as buttons; everywhere else on the screen is the wheel.
        if (!entering || buttons.any { it.usable && it.contains(x, y) }) {
            super.touchDown(x, y, pointer)
            return
        }
        if (dragPointer >= 0) return
        val hit = slotAt(x)
        dragOnSlot = hit >= 0
        if (dragOnSlot) select(hit)
        dragPointer = pointer
        dragY = y
        dragFrom = wheel[slot]
        dragMoved = false
        lastY = y
        lastT = age
        spinning = 0f
    }

    override fun touchDragged(x: Float, y: Float, pointer: Int) {
        if (pointer != dragPointer) return
        if (kotlin.math.abs(y - dragY) > DRAG_SLOP) dragMoved = true
        if (!dragMoved) return
        setWheel(slot, dragFrom + (y - dragY) / WHEEL_STEP)
        // Remember how fast the finger is going, for the flick at the end.
        val dt = age - lastT
        if (dt > 0.001f) {
            val v = (y - lastY) / WHEEL_STEP / dt
            spinning = if (dt > 0.12f) v else spinning * 0.5f + v * 0.5f
            lastY = y
            lastT = age
        }
    }

    override fun touchUp(x: Float, y: Float, pointer: Int) {
        if (pointer != dragPointer) {
            super.touchUp(x, y, pointer)
            return
        }
        dragPointer = -1
        if (dragMoved) {
            // A finger that stopped before lifting was placing the letter, not flicking it.
            if (age - lastT > 0.09f) spinning = 0f
            spinning = spinning.coerceIn(-MAX_FLICK, MAX_FLICK)
        } else if (!dragOnSlot) {
            // A plain tap beside the wheels: step to the next one on that side.
            select(if (x < cx - 60f) slot - 1 else slot + 1)
        }
    }

    private companion object {
        /** The middle of the left half, and how wide it is. */
        const val LEFT_CX = 250f
        const val LEFT_W = 490f

        /** The board on the right. */
        const val PANEL_X = 510f
        const val PANEL_W = Gfx.W - PANEL_X - 20f
        const val PANEL_TOP = 500f
        const val PANEL_BOTTOM = 40f

        /** Your own board's length here, and where the seed slots sit. */
        const val BOARD_ROWS = 10

        /** Row spacing on the right when the panel's own buttons share it. */
        const val ROW_H = 29f
        const val SLOTS_Y = 150f

        /** When, in seconds on this screen, the daily asks the service for today's top (the score just sent needs a moment to land). */
        val WORLD_ASKS = floatArrayOf(0.4f, 3.5f, 10f)
        const val SLOT_W = 54f
        const val SLOT_H = 52f
        const val SLOT_Y = 138f

        /** Canvas pixels of finger travel per letter, and the spacing the letters are drawn at. */
        const val WHEEL_STEP = 26f
        const val WHEEL_ROW = 40f
        const val DRAG_SLOP = 7f
        const val MAX_FLICK = 40f
    }
}
