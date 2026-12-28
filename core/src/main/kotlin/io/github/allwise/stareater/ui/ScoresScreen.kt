package io.github.allwise.stareater.ui

import com.badlogic.gdx.Input.Keys
import com.badlogic.gdx.utils.Align
import io.github.allwise.stareater.Board
import io.github.allwise.stareater.StarEaterGame
import io.github.allwise.stareater.audio.Tune
import io.github.allwise.stareater.gfx.Gfx
import io.github.allwise.stareater.gfx.Pal
import io.github.allwise.stareater.meta.Profile
import io.github.allwise.stareater.meta.ScoreEntry
import io.github.allwise.stareater.meta.SeedKey
import io.github.allwise.stareater.sim.GameMode

/**
 * The high-score boards: one for each mode, the daily's diary, and the campaign's runs on one seed.
 * Where there is a games service the world's board for the same tab sits on the right.
 *
 * Two marks, rather than more boards. A gold star is a campaign run played with the whole skill
 * tree; a diamond is an arcade or endless run that never used anything out of its pockets.
 */
class ScoresScreen(game: StarEaterGame, private var tab: Int = 0) : Screen(game) {
    private val tabs = ArrayList<Button>()
    private val panel = BoardPanel(game.gfx)
    private val world = game.worldBoards

    /** The world boards asked for so far, by tab (and seed): asked once each, then kept while the screen is up. */
    private val feeds = HashMap<String, WorldFeed>()

    /** The seed tab's seeds, most recently played first, and which one is up. */
    private val seeds = game.profile.campaignSeeds()
    private var seedAt = seeds.indexOf(game.profile.lastSeed).coerceAtLeast(0)
    private lateinit var older: Button
    private lateinit var newer: Button

    /** The rows drawn this frame that carry a seed: tap one to play that seed, in that mode. */
    /** Compared by what it holds: the list is made afresh every frame, between a finger going down and coming up. */
    private data class Hit(val x: Float, val w: Float, val y: Float, val h: Float, val seed: String, val mode: GameMode)
    private val hits = ArrayList<Hit>()
    private var downOn: Hit? = null

    override fun show() {
        game.audio.tune(Tune.MENU)
        button(16f, Gfx.H - 50f, 110f, 36f, "BACK") { back() }.small = true
        val names = listOf("CAMPAIGN", "MATRIX", "FLOW", "ENDLESS", "DAILY", "SEED")
        val accents = listOf(Pal.CYAN, Pal.GREEN, Pal.PURPLE, Pal.ORANGE, Pal.STAR, Pal.PINK)
        val w = 140f
        val x0 = Gfx.W / 2f - (w * names.size + 10f * (names.size - 1)) / 2f
        for ((i, name) in names.withIndex()) {
            tabs += button(x0 + i * (w + 10f), 428f, w, 38f, name) { tab = i }.also { it.accent = accents[i]; it.small = true }
        }
        // Added last: screens index into the buttons by position, and BACK and the tabs come first.
        button(Gfx.W - 166f, Gfx.H - 50f, 150f, 36f, "GOOGLE PLAY") {
            game.showWorldBoard(if (tab == SEED) Board.CAMPAIGN else Board.of(GameMode.values()[tab]))
        }.also { it.small = true; it.accent = Pal.GOLD; it.visible = world }
        // The seed tab's picker, either side of its title: back to older seeds, on to newer ones.
        val lx = leftX()
        older = button(lx + 10f, TOP - 36f, 40f, 30f, "<") { seedAt = Math.floorMod(seedAt + 1, seeds.size) }.also { it.small = true; it.accent = Pal.PINK }
        newer = button(lx + leftW() - 50f, TOP - 36f, 40f, 30f, ">") { seedAt = Math.floorMod(seedAt - 1, seeds.size) }.also { it.small = true; it.accent = Pal.PINK }
        focus = 1 + tab
    }

    override fun back() = game.go(MenuScreen(game, more = true))

    override fun keyDown(key: Int): Boolean {
        if (key == Keys.TAB) { tab = (tab + 1) % tabs.size; return true }
        return super.keyDown(key)
    }

    private fun leftX(): Float = if (world) 20f else 150f
    private fun leftW(): Float = if (world) 470f else Gfx.W - 300f

    private fun seed(): String? = seeds.getOrNull(seedAt)

    override fun render(dt: Float) {
        age += dt
        g.rect(0f, 0f, Gfx.W, Gfx.H, Pal.BG)
        title("HIGH SCORES")
        val seedTab = tab == SEED
        older.visible = seedTab && seeds.size > 1
        newer.visible = seedTab && seeds.size > 1
        val current = tabs[tab]

        val p = game.profile
        val mode = if (seedTab) GameMode.CAMPAIGN else GameMode.values()[tab]
        val diary = mode == GameMode.DAILY && !seedTab
        val seed = seed()

        // Yours, on the left (or across the middle, where there is no world to show).
        // The diary has fewer columns: it gives the world's list some of its room.
        val x = leftX()
        val w = if (diary && world) DIARY_W else leftW()
        val worldX = if (diary) x + w + 20f else PANEL_X
        val rows: List<PanelRow>
        val title: String
        // Each row's seed, and the mode to play it in (a day of the daily is dealt like Endless).
        val seedsOf: List<Pair<String, GameMode>>
        hits.clear()
        if (diary) {
            // A diary: one row a day, newest first, the best of its tries, and the world place last seen.
            val days = p.dailyHistory(10)
            val bestDay = days.maxByOrNull { it.score }
            seedsOf = days.map { it.seed to GameMode.ENDLESS }
            rows = days.map { e ->
                val today = e.seed == SeedKey.dailyNow()
                val place = p.dailyRank(e.seed)?.let { (r, n) -> if (n > 0) "#$r/$n" else "#$r" }
                val note = listOfNotNull(place, "LV ${e.level}").joinToString("  ")
                PanelRow(if (today) "TODAY" else SeedKey.dayLabel(e.epochMs), "", e.score.toString(), note, highlight = today, shimmer = e === bestDay && !today, sub = SeedKey.pretty(e.seed))
            }
            title = "YOUR DAYS"
        } else {
            val list = if (seedTab) seed?.let { p.seedScores(it) } ?: emptyList() else p.topScores(mode)
            seedsOf = list.map { it.seed to mode }
            rows = list.mapIndexed { i, e -> PanelRow((i + 1).toString(), e.name, e.score.toString(), note(e, seedTab, mode), mastered = e.mastered, pure = e.pure, shimmer = i == 0) }
            title = if (seedTab) (seed?.let { "SEED ${SeedKey.pretty(it)}" } ?: "SEEDS") else "YOURS  -  ${mode.title}"
        }
        val empty = when {
            rows.isNotEmpty() -> null
            seedTab -> "PLAY A CAMPAIGN RUN AND ITS SEED SHOWS UP HERE."
            p.demo && mode !in Profile.DEMO_MODES -> "${mode.title} IS IN THE FULL GAME."
            !p.unlocked(mode) -> "LOCKED. BEAT THE BOSS ON LEVEL ${mode.unlockedBy}."
            mode == GameMode.CAMPAIGN -> "NO SCORES YET. THE STARS ARE NOT GOING TO EAT THEMSELVES."
            diary -> "NO DAILY RUNS YET."
            else -> "NOBODY YET. IT IS OPEN, AND IT IS WAITING."
        }
        val drawn = panel.draw(x, w, TOP, BOTTOM, title, current.accent, rows, empty, age = age, rowH = ROW_H, noteX = w - 100f, who = if (diary) p.initials else null, subX = 104f)
        for ((i, y) in drawn.withIndex()) seedsOf.getOrNull(i)?.let { (s, m) -> hit(x, w, y, s, m) }
        if (seedTab && seeds.size > 1) g.text(g.tiny, "${seedAt + 1} OF ${seeds.size}", x + w / 2f, TOP - 44f, Pal.DIM, 1f, Align.center)

        // The world's, on the right.
        if (world) {
            val board = if (seedTab) Board.CAMPAIGN else Board.of(mode)
            val worldSeed = if (seedTab) seed else if (diary) SeedKey.dailyNow() else null
            val feed = if (seedTab && seed == null) null else feeds.getOrPut("$tab/$worldSeed") { WorldFeed(game, board, worldSeed) }
            feed?.update(dt)
            val top = feed?.top
            val wt = when { diary -> "TODAY'S WORLD TOP"; seedTab -> "WORLD  -  THIS SEED"; else -> "WORLD  -  ${mode.title}" }
            val msg = if (feed == null) "NO SEED YET." else BoardPanel.worldMessage(top, when { diary -> "NO SCORES YET TODAY"; seedTab -> "NONE IN THE WORLD TOP ON THIS SEED"; else -> "NO SCORES YET" })
            val wrows = if (top == null || msg != null) emptyList() else BoardPanel.fit(top.rows, 10).map { PanelRow.of(it) }
            val wdrawn = panel.draw(worldX, Gfx.W - worldX - 20f, TOP, BOTTOM, wt, Pal.GOLD, wrows, msg, if (top?.error != null) Pal.ORANGE else Pal.DIM, age, rowH = ROW_H, flagged = true)
            val shown = if (top == null || msg != null) emptyList() else BoardPanel.fit(top.rows, 10)
            val worldMode = if (seedTab) GameMode.CAMPAIGN else if (diary) GameMode.ENDLESS else mode
            for ((i, y) in wdrawn.withIndex()) shown.getOrNull(i)?.let { hit(worldX, Gfx.W - worldX - 20f, y, it.tag.seed, worldMode) }
        }
        drawButtons()
        g.rect(current.x, current.y - 5f, current.w, 3f, current.accent)

        val legend = when {
            diary -> "YOUR BEST TRY EACH DAY, AND ITS WORLD PLACE WHEN LAST SEEN."
            seedTab -> "CAMPAIGN RUNS ON ONE SEED."
            mode == GameMode.CAMPAIGN -> "A GOLD STAR MARKS A RUN WITH THE WHOLE SKILL TREE."
            else -> "A DIAMOND MARKS A PURE RUN."
        } + "  TAP A RUN TO PLAY ITS SEED."
        g.text(g.tiny, game.gamesNote ?: legend, Gfx.W / 2f, 30f, if (game.gamesNote != null) Pal.ORANGE else Pal.DIM, 1f, Align.center)
    }

    private fun hit(x: Float, w: Float, y: Float, seed: String, mode: GameMode) {
        if (SeedKey.isValid(seed)) hits += Hit(x, w, y - ROW_H + 6f, ROW_H, seed, mode)
    }

    private fun hitAt(x: Float, y: Float): Hit? = hits.firstOrNull { x >= it.x && x <= it.x + it.w && y >= it.y && y <= it.y + it.h }

    override fun touchDown(x: Float, y: Float, pointer: Int) {
        downOn = if (buttons.any { it.usable && it.contains(x, y) }) null else hitAt(x, y)
        super.touchDown(x, y, pointer)
    }

    override fun touchCancelled() {
        super.touchCancelled()
        downOn = null
    }

    override fun touchUp(x: Float, y: Float, pointer: Int) {
        val h = downOn
        downOn = null
        // A tap on a run: the seeded-run screen, on its key and in its mode, coming back to this tab.
        if (h != null && hitAt(x, y) == h) {
            val back = tab
            game.audio.play(io.github.allwise.stareater.audio.Sfx.UI_OK)
            game.go(SeedScreen(game, h.seed, h.mode) { game.go(ScoresScreen(game, back)) })
            return
        }
        super.touchUp(x, y, pointer)
    }

    /** A row's small column: the seed and the level (the seed tab already says the seed). */
    private fun note(e: ScoreEntry, seedTab: Boolean, mode: GameMode): String {
        val lv = (if (mode == GameMode.ENDLESS) "W" else "LV") + " ${e.level}"
        return if (seedTab || e.seed.isEmpty()) lv else "${if (e.seed == SeedKey.dailyNow()) "TODAY" else SeedKey.pretty(e.seed)}  $lv"
    }

    private companion object {
        const val SEED = 5
        const val TOP = 410f
        const val BOTTOM = 46f
        const val PANEL_X = 510f
        const val ROW_H = 29f
        const val DIARY_W = 430f
    }
}
