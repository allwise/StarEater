package io.github.allwise.stareater.ui

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.Align
import io.github.allwise.stareater.StarEaterGame
import io.github.allwise.stareater.audio.Sfx
import io.github.allwise.stareater.audio.Tune
import io.github.allwise.stareater.gfx.Gfx
import io.github.allwise.stareater.gfx.Pal
import io.github.allwise.stareater.gfx.PartyArt
import io.github.allwise.stareater.gfx.PlayerArt
import io.github.allwise.stareater.gfx.Sparkles
import io.github.allwise.stareater.gfx.TrailArt
import io.github.allwise.stareater.gfx.WorldRenderer
import io.github.allwise.stareater.input.Buzz
import io.github.allwise.stareater.meta.Cosmetic
import io.github.allwise.stareater.meta.Look
import io.github.allwise.stareater.meta.Slot

/**
 * The skin shop: a tab for each [Slot], a card for each thing in it, and an o flying round a panel
 * to try them on. Tapping something you own puts it on; tapping anything else only tries it on.
 * The first card of each tab is the plain look, which is how a slot is switched off.
 */
class SkinScreen(game: StarEaterGame, private val firstTab: Int = 0) : Screen(game) {
    private val art = PlayerArt(game.gfx)
    private val trail = TrailArt(game.gfx)
    private val party = PartyArt(game.gfx)
    private val sparkles = Sparkles(game.gfx)
    private val tabs = ArrayList<Button>()
    private val cards = ArrayList<Button>()
    private lateinit var act: Button
    private var slot = Slot.COLOUR
    private var selected = Cosmetic.CLASSIC

    private val shelf: List<Cosmetic> get() = SHELVES.getValue(slot)

    override fun show() {
        game.audio.tune(Tune.MENU)
        // A milestone passed somewhere that did not say so still counts.
        game.profile.claimSkins()
        button(16f, Gfx.H - 50f, 110f, 36f, "BACK") { back() }.small = true
        for ((i, s) in Slot.values().withIndex()) {
            tabs += button(16f + i * (TAB_W + GAP), TAB_Y, TAB_W, 36f, s.title) { open(s) }.also { it.small = true; it.accent = Pal.GOLD }
        }
        for (i in 0 until COLS * ROWS) {
            val x = 16f + (i % COLS) * (CARD_W + GAP)
            val y = CARDS_TOP - CARD_H - (i / COLS) * (CARD_H + GAP)
            cards += button(x, y, CARD_W, CARD_H, "") { tap(i) }.also { it.silent = true }
        }
        act = button(PANEL_X + 16f, 32f, PANEL_W - 32f, 46f, "") { act() }.also { it.silent = true; it.accent = Pal.GOLD }
        val waiting = Slot.values().firstOrNull { s -> SHELVES.getValue(s).any { game.profile.isFresh(it) } }
        open(if (firstTab > 0) Slot.values()[firstTab.coerceAtMost(Slot.values().size - 1)] else waiting ?: Slot.COLOUR)
        focus = buttons.indexOf(cards[shelf.indexOf(selected)])
    }

    private fun open(s: Slot) {
        // Leaving a tab is what counts as having looked at it, so its NEW marks stay up while it is open.
        if (s != slot) game.profile.seen(slot)
        slot = s
        selected = shelf.firstOrNull { game.profile.isFresh(it) } ?: game.profile.look[s]
        for ((i, b) in tabs.withIndex()) b.lit = Slot.values()[i] == s
        for ((i, b) in cards.withIndex()) b.visible = i < shelf.size
        trail.clear()
    }

    private fun tap(i: Int) {
        val c = shelf.getOrNull(i) ?: return
        selected = c
        game.audio.play(if (game.profile.wear(c)) Sfx.UI_OK else Sfx.UI_MOVE)
        trail.clear()
    }

    /** The button in the panel: buy it, wear it or take it off, whichever fits. */
    private fun act() {
        val p = game.profile
        val c = selected
        when {
            // Something only the full game has: the button is the way to the unlock page.
            !p.available(c) -> game.go(UnlockScreen(game))
            p.look[slot] == c -> { p.wear(Cosmetic.plain(slot)); selected = Cosmetic.plain(slot); game.audio.play(Sfx.UI_OK) }
            p.has(c) -> { p.wear(c); game.audio.play(Sfx.UI_OK) }
            p.buy(c) -> {
                val b = cards[shelf.indexOf(c)]
                sparkles.burst(b.cx, b.cy, Pal.GOLD, 26, 200f)
                game.audio.play(Sfx.UI_BUY)
                game.buzz(Buzz.POWER)
            }
            else -> game.audio.play(Sfx.UI_NO)
        }
    }

    override fun back() {
        game.profile.seen(slot)
        game.go(MenuScreen(game))
    }

    override fun render(dt: Float) {
        age += dt
        val p = game.profile
        g.rect(0f, 0f, Gfx.W, Gfx.H, Pal.BG)
        title("SKIN SHOP")
        val money = "${p.stardust} STARDUST"
        g.text(g.small, money, Gfx.W - 20f, Gfx.H - 26f, Pal.STAR, 1f, Align.right)
        g.star(Gfx.W - 34f - g.width(g.small, money), Gfx.H - 32f, 8f, 3.4f, 5, 90f, Pal.STAR)

        panel(dt)
        drawButtons()
        for ((i, s) in Slot.values().withIndex()) {
            if (SHELVES.getValue(s).any { p.isFresh(it) }) g.star(tabs[i].x + tabs[i].w - 12f, tabs[i].cy, 7f, 3f, 5, 90f + age * 60f, Pal.STAR)
        }
        if (p.demo) g.text(g.tiny, "MOST COME WITH THE FULL GAME", Gfx.W - 20f, Gfx.H - 48f, Pal.DIM, 1f, Align.right)
        for ((i, c) in shelf.withIndex()) card(c, cards[i])
        sparkles.draw(dt)
    }

    private fun card(c: Cosmetic, b: Button) {
        val p = game.profile
        val open = p.available(c)
        val has = p.has(c) && open
        val on = p.look[slot] == c
        if (on) g.rect(b.x + 2f, b.y + 2f, b.w - 4f, b.h - 4f, Pal.GOLD, 0.1f)
        if (c == selected) g.frame(b.x, b.y, b.w, b.h, 2.5f, Pal.WHITE)
        val y = b.y + if (slot == Slot.HAT) 54f else 62f
        if (slot == Slot.TRAIL) swatch(c, b.cx, y)
        else if (slot == Slot.CELEBRATION) {
            // Held at a moment that shows what it is; the panel plays it through.
            art.draw(Look(), b.cx, y, 0.8f, age)
            party.draw(c, b.cx, y, 0.75f, 0.1f)
        } else {
            // Only the thing itself, on an otherwise plain o: the panel shows it with the rest of the outfit.
            g.glow(b.cx, y, 36f, Pal.CYAN, 0.3f)
            art.draw(Look().with(c), b.cx, y, 1.35f, age)
        }
        g.text(g.tiny, c.title, b.cx, b.y + 33f, if (has) Pal.TEXT else Pal.DIM, 1f, Align.center)
        val goal = c.goal
        val line = when {
            on -> "WORN"
            has -> "OWNED"
            !open -> "FULL GAME"
            goal != null -> goal.short
            !p.inSeason(c) -> c.season!!.label(p.calendar())
            else -> c.price.toString()
        }
        val tint = when {
            on -> Pal.GOLD
            has -> Pal.GREEN
            !open -> Pal.DIM
            goal != null || !p.inSeason(c) -> Pal.CYAN
            p.canBuy(c) -> Pal.STAR
            else -> Pal.DIM
        }
        g.text(g.tiny, line, b.cx, b.y + 17f, tint, 1f, Align.center)
        if (p.isFresh(c)) g.text(g.tiny, "NEW", b.x + b.w - 8f, b.y + b.h - 8f, Pal.STAR, 0.7f + 0.3f * MathUtils.sin(age * 6f), Align.right)
        else if (!has && (!open || goal != null || !p.inSeason(c))) padlock(b.x + b.w - 15f, b.y + b.h - 18f)
    }

    /** A still of a trail for its card, in the trail's own colours. */
    private fun swatch(c: Cosmetic, cx: Float, cy: Float) {
        val x0 = cx - 44f
        for (i in 0 until 7) {
            val t = (i + 1) / 8f
            val x = x0 + i * 10f
            val wob = MathUtils.sin(age * 5f + i * 0.9f)
            when (c) {
                Cosmetic.STARDUST -> g.star(x, cy + wob * 5f, 5.5f * t, 1.3f, 4, 90f, if (i % 2 == 0) Pal.TEXT else Pal.STAR, t)
                Cosmetic.EMBERS -> g.circle(x, cy + wob * 3f, 1f + 3.5f * t, if (i < 3) Pal.RED else if (i < 5) Pal.ORANGE else Pal.GOLD, t)
                Cosmetic.BUBBLES -> g.ring(x, cy + wob * 4f, 6.5f - 3f * t, 1.3f, PlayerArt.ICE, 0.3f + 0.6f * t)
                Cosmetic.COMET -> { g.line(x, cy, x + 10f, cy, 14f * t, Pal.CYAN, 0.35f * t); g.line(x, cy, x + 10f, cy, 5f * t, Pal.WHITE, 0.8f * t) }
                Cosmetic.RAINBOW -> for ((k, col) in STRIPES.withIndex()) g.rect(x, cy - 7.5f + k * 3f, 10f, 3f, col, 0.8f * t)
                Cosmetic.SLIPSTREAM -> for (side in intArrayOf(-1, 1)) {
                    fun at(k: Int) = cy + side * (7f + 2.5f * MathUtils.sin(age * 5f + k * 0.9f))
                    g.line(x, at(i), x + 10f, at(i + 1), 2f, Pal.CYAN, t)
                }
                Cosmetic.HOT_STREAK -> g.line(x, cy, x + 10f, cy, 11f * t, if (i < 2) Pal.PINK else if (i < 5) Pal.ORANGE else Pal.GOLD, t)
                else -> if (i > 3) g.circle(x, cy + wob * 2f, 1f + t, Pal.CYAN, 0.6f * t)
            }
        }
        art.draw(Look(), cx + 32f, cy, 1.1f, age)
    }

    private fun padlock(x: Float, y: Float) {
        g.ring(x, y + 2f, 3.6f, 1.6f, Pal.DIM, 1f, 0f, 180f)
        g.rect(x - 5.5f, y - 6f, 11f, 8f, Pal.DIM)
    }

    /** The o in the whole outfit, flying a figure of eight, over what is known about the selected thing. */
    private fun panel(dt: Float) {
        val p = game.profile
        val c = selected
        val look = p.look.with(c)
        g.rect(PANEL_X, 16f, PANEL_W, PANEL_TOP - 16f, Pal.PANEL)
        g.rect(PANEL_X + 8f, VIEW_Y, PANEL_W - 16f, PANEL_TOP - VIEW_Y - 8f, Pal.BG)
        val cx = PANEL_X + PANEL_W / 2f
        val cy = (VIEW_Y + PANEL_TOP - 8f) / 2f - 6f
        val t = age * 1.5f
        // A celebration goes off round an o that holds still for it.
        val still = slot == Slot.CELEBRATION
        val x = if (still) cx else cx + 84f * MathUtils.sin(t)
        val y = if (still) cy else cy + 38f * MathUtils.sin(2f * t)
        val vx = 84f * MathUtils.cos(t)
        val vy = 76f * MathUtils.cos(2f * t)
        val v = kotlin.math.hypot(vx, vy).coerceAtLeast(0.01f)
        val unit = WorldRenderer.T
        if (still) party.draw(c, x, y, age % (PartyArt.LENGTH + 0.5f), 0.4f)
        trail.update(look[Slot.TRAIL], x / unit, y / unit, dt, !still)
        trail.draw(look[Slot.TRAIL], age, { it * unit }, { it * unit })
        g.glow(x, y, 62f, Pal.CYAN, 0.5f)
        art.draw(look, x, y, 2f, age, 1f, vx / v, vy / v)

        val left = PANEL_X + 18f
        val goal = c.goal
        val open = p.available(c)
        val has = p.has(c) && open
        val season = c.season
        g.text(g.body, c.title, left, 206f, if (has) Pal.TEXT else Pal.CYAN)
        val used = g.paragraph(g.tiny, c.blurb, left, 178f, PANEL_W - 36f, Pal.DIM)
        val status: String
        val tint: Color
        when {
            has -> { status = if (c.plain) "" else if (goal != null) "EARNED" else "OWNED"; tint = Pal.GREEN }
            goal != null -> { status = goal.long + if (open) "" else " IN THE FULL GAME."; tint = Pal.STAR }
            !open -> { status = "IN THE FULL GAME"; tint = Pal.STAR }
            season != null && !p.inSeason(c) -> { status = "ON SALE ${season.label(p.calendar())}. Yours for good once bought."; tint = Pal.CYAN }
            p.canBuy(c) -> { status = "COSTS ${c.price} STARDUST" + (season?.let { ". ON SALE ${it.label(p.calendar())}, yours for good." } ?: ""); tint = Pal.STAR }
            else -> { status = "YOU NEED ${c.price - p.stardust} MORE STARDUST"; tint = Pal.DIM }
        }
        if (status.isNotEmpty()) g.paragraph(g.tiny, status, left, 178f - used - 14f, PANEL_W - 36f, tint)
        val on = p.look[slot] == c
        act.label = when {
            !open -> "UNLOCK"
            on && c.plain -> "WORN"
            on -> "TAKE OFF"
            has -> "WEAR"
            goal != null || !p.inSeason(c) -> "LOCKED"
            else -> "BUY  ${c.price}"
        }
        act.enabled = !(on && c.plain) && (!open || has || p.canBuy(c))
        act.lit = act.enabled
    }

    private companion object {
        val SHELVES = Slot.values().associateWith { Cosmetic.of(it) }
        val STRIPES = arrayOf(Pal.PURPLE, Pal.CYAN, Pal.GREEN, Pal.GOLD, Pal.RED)
        const val COLS = 4
        const val ROWS = 4
        const val CARD_W = 150f
        const val CARD_H = 98f
        const val GAP = 7f
        const val TAB_W = 119f
        const val TAB_Y = 440f
        const val CARDS_TOP = 430f
        const val PANEL_X = 654f
        const val PANEL_W = Gfx.W - PANEL_X - 16f
        const val PANEL_TOP = 476f
        const val VIEW_Y = 222f
    }
}
