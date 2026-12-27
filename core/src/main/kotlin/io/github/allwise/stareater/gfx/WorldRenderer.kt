package io.github.allwise.stareater.gfx

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.Align
import io.github.allwise.stareater.meta.Cosmetic
import io.github.allwise.stareater.meta.Look
import io.github.allwise.stareater.meta.SeedKey
import io.github.allwise.stareater.meta.Slot
import io.github.allwise.stareater.sim.GameMode
import io.github.allwise.stareater.sim.Arcade
import io.github.allwise.stareater.sim.Body
import io.github.allwise.stareater.sim.Bouncer
import io.github.allwise.stareater.sim.Capsule
import io.github.allwise.stareater.sim.Devourer
import io.github.allwise.stareater.sim.Eater
import io.github.allwise.stareater.sim.Enemy
import io.github.allwise.stareater.sim.EnemyType
import io.github.allwise.stareater.sim.Fx
import io.github.allwise.stareater.sim.Geo
import io.github.allwise.stareater.sim.Hive
import io.github.allwise.stareater.sim.Item
import io.github.allwise.stareater.sim.Leviathan
import io.github.allwise.stareater.sim.LevelSpec
import io.github.allwise.stareater.sim.Mite
import io.github.allwise.stareater.sim.MoveKind
import io.github.allwise.stareater.sim.PowerUp
import io.github.allwise.stareater.sim.Rules
import io.github.allwise.stareater.sim.Stalker
import io.github.allwise.stareater.sim.Star
import io.github.allwise.stareater.sim.StarType
import io.github.allwise.stareater.sim.Sun
import io.github.allwise.stareater.sim.Warden
import io.github.allwise.stareater.sim.Warper
import io.github.allwise.stareater.sim.World
import io.github.allwise.stareater.sim.Zoomer
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Draws a [World] through a camera, and owns everything that is purely for show: particles,
 * shockwaves, score pop-ups, lightning, fireworks.
 *
 * The view is always 30x15 tiles. When the world is that size the camera sits still (the classic
 * look); when it is bigger the camera follows the player around the torus.
 */
class WorldRenderer(private val g: Gfx) {
    private class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, val maxLife: Float, val size: Float, val color: Color)
    private class Ring(val x: Float, val y: Float, val to: Float, var life: Float, val maxLife: Float, val color: Color)
    private class Floater(val text: String, val x: Float, var y: Float, var life: Float, val color: Color, val big: Boolean = false)

    /** A star's points on their way up to the score, in screen space. */
    private class Flyer(val x0: Float, val y0: Float, val points: Int, val kick: Float, val color: Color) {
        var age = 0f
    }
    private class Shard(var x: Float, var y: Float, var vx: Float, var vy: Float, var age: Float, val color: Color)
    private class Bolt(val x0: Float, val y0: Float, val x1: Float, val y1: Float, var life: Float, val color: Color)
    private class Pop(val text: String, var life: Float, val color: Color, val combo: Boolean = false) {
        var age = 0f

        /** How many lines newer banners have pushed it up, gliding there rather than jumping. */
        var line = 0f
    }
    private class Firework(val x: Float, val y: Float, var delay: Float, val color: Color)

    private val creatures = Creatures(g)
    private val powerArt = PowerArt(g)
    private val playerArt = PlayerArt(g)
    private val trailArt = TrailArt(g)
    private val partyArt = PartyArt(g)

    /** Seconds into the celebration, and where it is (in tiles); past its end when there is none. */
    private var partyAge = 99f
    private var partyX = 0f
    private var partyY = 0f

    /** What the o is wearing. Only ever for show. */
    var look = Look()
    private val particles = ArrayList<Particle>()
    private val rings = ArrayList<Ring>()
    private val floaters = ArrayList<Floater>()
    private val flyers = ArrayList<Flyer>()

    /** Points eaten but still flying up to the score; the HUD leaves them out until they land. */
    private var inFlight = 0
    private val shards = ArrayList<Shard>()
    private val bolts = ArrayList<Bolt>()
    private val pops = ArrayList<Pop>()
    private val fireworks = ArrayList<Firework>()
    private val rnd = Random(7)
    private val specks = FloatArray(SPECKS * 4) { rnd.nextFloat() }
    private val nebula = FloatArray(NEBULAE * 4)
    private val nebulaColors = arrayOfNulls<Color>(NEBULAE)
    private val tmp = Color()
    private val tmpClock = Color()

    private var time = 0f
    private var frameDt = 0f
    private var shake = 0f
    private var flash = 0f
    private val flashColor = Color(Color.WHITE)
    private var thrustAcc = 0f
    private var eatPulse = 0f
    private var hudPulse = 0f
    private var scoreBump = 0f

    /** The score as the HUD shows it: it rolls up to the real one rather than jumping. */
    private var shownScore = 0f

    /** How hard the score bumps on its next gain: more for a bigger combo. */
    private var scoreKick = 0f
    private var scoreTint: Color = Pal.GOLD

    /** The last ten thousand the shown score passed, and how much is left of its sparkle. */
    private var lastMilestone = 0
    private var milestone = 0f

    /** The combo cap last frame, and how much is left of the moment that shows it went up. */
    private var lastCap = 0
    private var capUp = 0f
    private var lastPop = 1
    private var meteorTime = 0f
    private var streakT = 4f
    private var streakAge = 1f
    private var streakX = 0f
    private var streakY = 0f
    private var sealSlam = 0f

    /** Seconds since this level's player beamed in. */
    private var arrive = 99f

    /** Which edge the action buttons are drawn on. */
    var buttonsLeft = false
    private var world: World? = null

    // Camera: centre of the view in tiles, and the size of the world it is looking at.
    private var camX = VIEW_COLS / 2f
    private var camY = VIEW_ROWS / 2f
    private var ww = VIEW_COLS.toFloat()
    private var wh = VIEW_ROWS.toFloat()
    private var follow = false
    private var wrapsY = true

    /** Whether the picture may shake at all. The events still set [shake]; this decides if it shows. */
    var shakeOn = false

    /** Screen shake offset this frame. */
    /** The best score of the day so far, shown in the HUD of a daily run; 0 for none. */
    var paceBest = 0

    private var ox = 0f
    private var oy = 0f

    // ----------------------------------------------------------------------------------------
    // Events -> effects
    // ----------------------------------------------------------------------------------------

    /** Turns the sim's events into effects. Call once per frame, before [draw]. */
    fun consume(w: World) {
        for (e in w.fx) when (e) {
            is Fx.StarEaten -> {
                val c = starColor(e.type)
                burst(e.x, e.y, min(30, 8 + e.type.value * 2), c, 3f + 0.25f * e.type.value)
                ring(e.x, e.y, 1.1f + 0.18f * e.type.value, 0.35f, c)
                floaters += Floater(if (e.combo > 1) "+${e.points} x${e.combo}" else "+${e.points}", e.x, e.y + 0.45f, 0.9f, c, e.combo >= 5)
                // A few shards fly up to the quota counter.
                if (world === w) {
                    repeat(min(6, 1 + e.type.value)) {
                        val a = rnd.nextFloat() * MathUtils.PI2
                        val s = 160f + 220f * rnd.nextFloat()
                        if (shards.size < 60) shards += Shard(px(e.x), py(e.y), MathUtils.cos(a) * s, MathUtils.sin(a) * s, 0f, c)
                    }
                }
                eatPulse = 1f
                // The points fly up to the score as a mote of light, and only count once they land.
                val kick = (e.combo.toFloat() / w.maxCombo).coerceIn(0.2f, 1f)
                val tint = if (e.combo > 1) comboColor(e.combo) else Pal.GOLD
                if (world === w && flyers.size < MAX_FLYERS) {
                    flyers += Flyer(px(e.x), py(e.y), e.points, kick, tint)
                    inFlight += e.points
                } else land(kick, tint)
                if (e.combo <= 1) lastPop = 1
                if (e.combo > lastPop && (e.combo == 3 || e.combo == 5 || e.combo == 7 || e.combo == w.maxCombo)) {
                    lastPop = e.combo
                    // The combo has one banner: a higher step takes over from the last.
                    pops.removeAll { it.combo }
                    pops += Pop(if (e.combo == w.maxCombo) "MAX COMBO!" else "COMBO x${e.combo}", 1.1f, comboColor(e.combo), combo = true)
                    flashWith(comboColor(e.combo), 0.12f)
                }
            }
            is Fx.StarLost -> burst(e.x, e.y, 5, Pal.DIM, 1.3f)
            is Fx.ShieldHit -> {
                shake = 7f
                ring(e.x, e.y, 3.5f, 0.45f, Pal.SHIELD)
                flashWith(Pal.SHIELD, 0.18f)
                lastPop = 1
            }
            is Fx.Revive -> {
                shake = 12f
                ring(e.x, e.y, 9f, 0.7f, Pal.GOLD)
                flashWith(Pal.GOLD, 0.4f)
                pops += Pop("SECOND WIND!", 1.3f, Pal.GOLD)
            }
            is Fx.Death -> {
                celebrate(e.x, e.y)
                shake = 16f
                burst(e.x, e.y, 60, playerArt.solid(look), 7f)
                burst(e.x, e.y, 30, Pal.RED, 4.5f)
                ring(e.x, e.y, 5f, 0.6f, Pal.RED)
                ring(e.x, e.y, 2.5f, 0.4f, playerArt.solid(look))
                flashWith(Pal.RED, 0.45f)
            }
            is Fx.Overdrive -> {
                burst(e.x, e.y, 16, Pal.CYAN, 5f)
                ring(e.x, e.y, 2f, 0.35f, Pal.CYAN)
                flashWith(Pal.CYAN, 0.1f)
            }
            is Fx.ItemUsed -> {
                val c = PowerArt.color(e.item)
                pops += Pop(e.item.title, 1f, c)
                when (e.item) {
                    Item.WIPE -> {
                        shake = max(shake, 12f)
                        flashWith(Pal.WHITE, 0.45f)
                    }
                    Item.FLARE -> {
                        flashWith(Pal.STAR, 0.5f)
                        ring(e.x, e.y, 14f, 0.8f, Pal.STAR)
                    }
                    Item.PULL -> {
                        ring(e.x, e.y, 9f, 0.5f, c)
                        flashWith(c, 0.15f)
                    }
                    Item.SHIELD -> ring(e.x, e.y, 2.2f, 0.4f, c)
                    else -> {}
                }
            }
            is Fx.Wave -> {
                pops += Pop("${if (w.run.mode == GameMode.DAILY) "LEVEL" else "WAVE"} ${e.number}", 1.3f, Pal.GOLD)
                flashWith(Pal.GOLD, 0.2f)
                val p = w.player
                repeat(4) { fireworks += Firework(p.x + rnd.nextFloat() * 14f - 7f, p.y + rnd.nextFloat() * 8f - 4f, 0.1f + 0.15f * it, PARTY[it % PARTY.size]) }
            }
            is Fx.Nova -> {
                ring(e.x, e.y, e.radius, 0.5f, Pal.GOLD)
                ring(e.x, e.y, e.radius * 0.6f, 0.4f, Pal.WHITE)
                burst(e.x, e.y, 24, Pal.GOLD, 8f)
                flashWith(Pal.GOLD, 0.15f)
            }
            is Fx.Wrap -> {
                burst(e.x0, e.y0, 8, Pal.CYAN, 2f)
                burst(e.x1, e.y1, 8, Pal.CYAN, 2f)
                ring(e.x1, e.y1, 1.4f, 0.3f, Pal.CYAN)
            }
            is Fx.EnemySpawn -> {}
            is Fx.EnemyGone -> burst(e.x, e.y, 6, Pal.RED, 1.6f)
            is Fx.Stun -> burst(e.x, e.y, 6, Pal.GOLD, 1.8f)
            is Fx.TailCut -> {
                burst(e.x, e.y, 6 + min(10, e.lost), Pal.SHIELD, 3f)
                ring(e.x, e.y, 1.2f, 0.3f, Pal.SHIELD)
            }
            is Fx.Alert -> ring(e.x, e.y, 1.6f, 0.3f, Pal.RED)
            is Fx.MeteorWarn -> {}
            is Fx.TimeUp -> flashWith(Pal.RED, 0.35f)
            is Fx.BossHit -> {
                bolts += Bolt(e.x, e.y, e.bossX, e.bossY, 0.28f, Pal.WHITE)
                burst(e.bossX, e.bossY, 14, Pal.WHITE, 5f)
                shake = max(shake, 4f)
            }
            is Fx.BossDead -> {
                shake = 22f
                flashWith(Pal.WHITE, 0.6f)
                for (i in 0 until 3) ring(e.x, e.y, 5f + i * 4f, 0.6f + i * 0.2f, if (i == 1) Pal.GOLD else Pal.WHITE)
                burst(e.x, e.y, 90, Pal.GOLD, 10f)
                burst(e.x, e.y, 60, Pal.RED, 7f)
                repeat(9) { fireworks += Firework(e.x + rnd.nextFloat() * 8f - 4f, e.y + rnd.nextFloat() * 6f - 3f, 0.15f * it, PARTY[it % PARTY.size]) }
                pops += Pop("BOSS DOWN!", 1.6f, Pal.GOLD)
            }
            is Fx.Cleared -> {
                flashWith(Pal.WHITE, 0.3f)
                val p = w.player
                celebrate(p.x, p.y)
                burst(p.x, p.y, 40, Pal.STAR, 7f)
                ring(p.x, p.y, 8f, 0.7f, Pal.STAR)
                repeat(7) { fireworks += Firework(p.x + rnd.nextFloat() * 16f - 8f, p.y + rnd.nextFloat() * 8f - 4f, 0.12f + 0.18f * it, PARTY[it % PARTY.size]) }
            }
            is Fx.Powered -> {
                val c = PowerArt.color(e.kind)
                burst(e.x, e.y, 26, c, 6f)
                ring(e.x, e.y, 2.6f, 0.45f, c)
                ring(e.x, e.y, 1.4f, 0.3f, Pal.WHITE)
                flashWith(c, 0.14f)
                val stack = w.arcade?.stacks(e.kind) ?: 0
                val gift = e.item
                val level = w.arcade?.level(e.kind) ?: 0
                val name = when {
                    gift != null -> "POCKETED: ${gift.title}"
                    e.kind.permanent -> "${e.kind.title}  x$stack"
                    level == 2 && e.kind == PowerUp.SHIELD -> "INVINCIBLE!"
                    level == 2 -> "${e.kind.title} II"
                    else -> e.kind.title
                }
                pops += Pop(name, 1.1f, c)
            }
            is Fx.PowerLost -> {
                val p = w.player
                ring(p.x, p.y, 1.6f, 0.35f, PowerArt.color(e.kind))
            }
            is Fx.EdgeWarn -> {
                flashWith(Pal.RED, 0.22f)
                shake = max(shake, 5f)
            }
            is Fx.EdgeSeal -> {
                shake = 14f
                flashWith(Pal.ORANGE, 0.4f)
                sealSlam = 1f
                pops += Pop("EDGES LOCKED", 1.2f, Pal.ORANGE)
            }
            is Fx.EdgeOpen -> {
                flashWith(Pal.CYAN, 0.25f)
                pops += Pop("EDGES OPEN", 1.1f, Pal.CYAN)
            }
        }
        w.fx.clear()
    }

    private fun celebrate(x: Float, y: Float) {
        partyAge = 0f
        partyX = x
        partyY = y
    }

    private fun flashWith(c: Color, amount: Float) {
        flashColor.set(c)
        flash = max(flash, amount)
    }

    /** Sparks flying outwards. Positions in tiles, [speed] in tiles per second. */
    private fun burst(x: Float, y: Float, n: Int, c: Color, speed: Float) {
        repeat(n) {
            val a = rnd.nextFloat() * MathUtils.PI2
            val s = speed * (0.3f + 0.7f * rnd.nextFloat())
            spark(x, y, MathUtils.cos(a) * s, MathUtils.sin(a) * s, 0.35f + 0.45f * rnd.nextFloat(), 2f + 2.2f * rnd.nextFloat(), c)
        }
    }

    private fun spark(x: Float, y: Float, vx: Float, vy: Float, life: Float, size: Float, c: Color) {
        if (particles.size >= MAX_PARTICLES) return
        particles += Particle(x, y, vx, vy, life, life, size, c)
    }

    private fun ring(x: Float, y: Float, radius: Float, life: Float, c: Color) {
        rings += Ring(x, y, radius, life, life, c)
    }

    // ----------------------------------------------------------------------------------------
    // Camera
    // ----------------------------------------------------------------------------------------

    private fun camera(w: World, dt: Float) {
        ww = w.w
        wh = w.h
        wrapsY = w.wrapY
        follow = w.cols != VIEW_COLS || w.rows != VIEW_ROWS
        val fresh = world !== w
        if (fresh) {
            world = w
            seedNebula(w)
            shards.clear(); bolts.clear(); pops.clear(); fireworks.clear()
            lastPop = 1
            arrive = 0f
            flyers.clear()
            trailArt.clear()
            partyAge = 99f
            inFlight = 0
            lastCap = w.maxCombo
            capUp = 0f
            lastMilestone = w.run.score / MILESTONE
            milestone = 0f
            shownScore = w.run.score.toFloat()
        }
        if (!follow) {
            camX = ww / 2f
            camY = wh / 2f
            return
        }
        // Look a little ahead of where the player is going.
        val p = w.player
        val tx = bx(w, p) + (p.vx * 0.22f).coerceIn(-2.5f, 2.5f)
        val ty = by(w, p) + (p.vy * 0.22f).coerceIn(-1.5f, 1.5f)
        if (fresh) {
            camX = Geo.wrap(tx, ww); camY = Geo.wrap(ty, wh)
        } else {
            // The shortest way round the torus, so crossing the seam is perfectly smooth.
            val k = 1f - exp(-5f * dt)
            camX = Geo.wrap(camX + Geo.wrapDelta(tx - camX, ww) * k, ww)
            camY = Geo.wrap(camY + Geo.wrapDelta(ty - camY, wh) * k, wh)
        }
    }

    /** Tile coordinate -> canvas pixel, via the camera. */
    private fun px(x: Float): Float = (Geo.wrapDelta(x - camX, ww) + VIEW_COLS / 2f) * T + ox

    private fun py(y: Float): Float =
        ((if (wrapsY) Geo.wrapDelta(y - camY, wh) else y - camY) + VIEW_ROWS / 2f) * T + oy

    /** Where a body is right now in tiles, including its hop animation. */
    private fun bx(w: World, b: Body): Float =
        if (b.tween >= 1f) b.x else b.x - w.dx(b.px, b.x, true) * (1f - ease(b.tween))

    private fun by(w: World, b: Body): Float =
        if (b.tween >= 1f) b.y else b.y - w.dy(b.py, b.y, true) * (1f - ease(b.tween))

    private fun ease(t: Float): Float = 1f - (1f - t) * (1f - t)

    /**
     * Runs [draw] at the on-screen position of a point in the world - and, when the world is exactly
     * as big as the view, again at the wrapped copy that pokes in from the opposite edge.
     */
    private inline fun at(x: Float, y: Float, margin: Float, draw: (Float, Float) -> Unit) {
        val sx = px(x)
        val sy = py(y)
        val wpx = ww * T
        val hpx = wh * T
        val dx = if (sx < margin && sx + wpx < FIELD_W + margin) wpx else if (sx > FIELD_W - margin && sx - wpx > -margin) -wpx else 0f
        val dy = if (!wrapsY) 0f else if (sy < margin && sy + hpx < FIELD_H + margin) hpx else if (sy > FIELD_H - margin && sy - hpx > -margin) -hpx else 0f
        val inX = sx > -margin && sx < FIELD_W + margin
        val inY = sy > -margin && sy < FIELD_H + margin
        if (inX && inY) draw(sx, sy)
        if (dx != 0f && inY) draw(sx + dx, sy)
        if (dy != 0f && inX) draw(sx, sy + dy)
        if (dx != 0f && dy != 0f) draw(sx + dx, sy + dy)
    }

    /** How visible something is, given the level's darkness and whatever is lighting it. */
    private fun vis(w: World, x: Float, y: Float): Float {
        if (w.fogRadius <= 0f) return 1f
        var v = ((w.fogRadius + 0.8f - w.dist(x, y, w.player.x, w.player.y)) / 1.6f).coerceIn(0f, 1f)
        for (f in w.flares) {
            if (v >= 1f) break
            val r = f.radius * min(1f, f.life / 2f)
            v = max(v, ((r + 0.8f - w.dist(x, y, f.x, f.y)) / 1.6f).coerceIn(0f, 1f))
        }
        // A sun is a light of its own. A black hole is not.
        for (well in w.wells) {
            if (v >= 1f) break
            if (well.light > 0f) v = max(v, ((well.light + 0.8f - w.dist(x, y, well.x, well.y)) / 1.6f).coerceIn(0f, 1f))
        }
        val sun = w.sun
        if (sun != null && sun.light > 0f && v < 1f) v = max(v, ((sun.light + 0.8f - w.dist(x, y, sun.x, sun.y)) / 1.6f).coerceIn(0f, 1f))
        return v
    }

    // ----------------------------------------------------------------------------------------
    // Frame
    // ----------------------------------------------------------------------------------------

    fun draw(w: World, dt: Float, dim: Float = 0f) {
        time += dt
        frameDt = dt
        shake = max(0f, shake - dt * 30f)
        flash = max(0f, flash - dt * 1.4f)
        eatPulse = max(0f, eatPulse - dt * 5f)
        hudPulse = max(0f, hudPulse - dt * 4f)
        scoreBump = max(0f, scoreBump - dt * 4f)
        sealSlam = max(0f, sealSlam - dt * 2.5f)
        // The moment the player finishes beaming in gets a little burst of its own.
        if (world === w && arrive < ARRIVE_TIME && arrive + dt >= ARRIVE_TIME) {
            burst(w.player.x, w.player.y, 18, Pal.CYAN, 4.5f)
            ring(w.player.x, w.player.y, 2.4f, 0.45f, Pal.CYAN)
        }
        arrive += dt
        // A jolt rather than a buzz: two out-of-step wobbles that die away, not fresh noise every frame.
        if (shakeOn && shake > 0f) {
            ox = MathUtils.sin(time * 47f) * shake * 0.5f
            oy = MathUtils.sin(time * 39f + 1.7f) * shake * 0.45f
        } else {
            ox = 0f; oy = 0f
        }
        camera(w, dt)

        background(w, dt)
        lights(w)
        edges(w)
        walls(w)
        meteors(w, dt)
        wells(w)
        w.sun?.let { sun(w, it) }
        tail(w)
        trail(w, dt)
        decoy(w)
        for (s in w.stars) star(w, s)
        for (c in w.capsules) capsule(w, c)
        for (e in w.enemies) enemy(w, e, dt)
        if (w.phase != World.Phase.DEAD) player(w, dt)
        partyAge += dt
        partyArt.draw(look[Slot.CELEBRATION], px(partyX), py(partyY), partyAge)
        effects(dt)
        if (follow) indicators(w)
        if (flash > 0f) g.rect(0f, 0f, FIELD_W, FIELD_H, flashColor, flash)
        clockWarning(w)
        if (w.sealing) sealNotice(w)
        pops(dt)
        if (dim > 0f) g.rect(0f, 0f, Gfx.W, Gfx.H, Pal.BG, dim)
    }

    // ----------------------------------------------------------------------------------------
    // Backdrop
    // ----------------------------------------------------------------------------------------

    private fun seedNebula(w: World) {
        val r = Random(w.spec.number * 131L + w.spec.move.ordinal * 17L + w.spec.modifiers.size)
        // Each level gets its own two-tone sky; boss levels burn red.
        val a = if (w.spec.boss != null) BOSS_SKY else SKIES[r.nextInt(SKIES.size)]
        val b = if (w.spec.boss != null) SKIES[3] else SKIES[r.nextInt(SKIES.size)]
        for (i in 0 until NEBULAE) {
            nebula[i * 4] = r.nextFloat()
            nebula[i * 4 + 1] = r.nextFloat()
            nebula[i * 4 + 2] = 230f + 230f * r.nextFloat()
            nebula[i * 4 + 3] = r.nextFloat() * 6.28f
            nebulaColors[i] = if (i % 2 == 0) a else b
        }
    }

    private fun background(w: World, dt: Float) {
        g.rect(0f, 0f, Gfx.W, Gfx.H, Pal.BG)
        val scroll = if (w.spec.move == MoveKind.SCROLL) w.scroll * T else 0f
        val camPxX = if (follow) camX * T else 0f
        val camPxY = if (follow) camY * T else 0f

        // Nebula clouds: big soft blobs, far away, glowing a little hotter as the combo climbs.
        val heat = (if (w.fogRadius > 0f) 0.45f else 1f) * (1f + 0.07f * (w.combo - 1))
        val spanX = FIELD_W + 700f
        val spanY = FIELD_H + 700f
        for (i in 0 until NEBULAE) {
            val c = nebulaColors[i] ?: continue
            val phase = nebula[i * 4 + 3]
            var x = nebula[i * 4] * spanX - camPxX * 0.12f + MathUtils.sin(time * 0.07f + phase) * 40f
            var y = nebula[i * 4 + 1] * spanY - (camPxY + scroll) * 0.12f + MathUtils.cos(time * 0.05f + phase) * 30f
            x = ((x % spanX) + spanX) % spanX - 350f
            y = ((y % spanY) + spanY) % spanY - 350f
            val breathe = 0.85f + 0.15f * MathUtils.sin(time * 0.4f + phase * 3f)
            g.glow(x, y, nebula[i * 4 + 2], c, 0.3f * heat * breathe)
        }

        // Distant stars, in layers. They slide past as the camera (or the scroller) moves.
        for (i in 0 until SPECKS) {
            val depth = 0.25f + specks[i * 4 + 2] * 0.75f
            var x = specks[i * 4] * FIELD_W - camPxX * depth * 0.3f
            var y = specks[i * 4 + 1] * FIELD_H - (camPxY * 0.5f + scroll) * depth * 0.6f
            x = ((x % FIELD_W) + FIELD_W) % FIELD_W
            y = ((y % FIELD_H) + FIELD_H) % FIELD_H
            val twinkle = 0.55f + 0.45f * MathUtils.sin(time * (0.6f + specks[i * 4 + 3] * 1.8f) + i)
            val size = 1f + depth * 1.6f
            g.rect(x + ox * 0.3f, y + oy * 0.3f, size, size, if (i % 9 == 0) Pal.CYAN else Pal.DIM, 0.55f * depth * twinkle)
        }

        // Now and then, a shooting star.
        streakT -= dt
        if (streakT <= 0f) {
            streakT = 5f + 6f * rnd.nextFloat()
            streakAge = 0f
            streakX = rnd.nextFloat() * FIELD_W
            streakY = FIELD_H * (0.4f + 0.6f * rnd.nextFloat())
        }
        if (streakAge < STREAK_TIME) {
            streakAge += dt
            val t = streakAge / STREAK_TIME
            val hx = streakX + 300f * t
            val hy = streakY - 140f * t
            g.line(hx - 80f, hy + 37f, hx, hy, 2f, Pal.TEXT, 0.55f * (1f - t), add = true)
        }

        // The lattice: dots on the tile corners, so the grid is visible without shouting.
        if (w.spec.move == MoveKind.GRID) {
            val x0 = MathUtils.floor(camX - VIEW_COLS / 2f)
            val y0 = MathUtils.floor(camY - VIEW_ROWS / 2f)
            for (cy in y0..y0 + VIEW_ROWS + 1) for (cx in x0..x0 + VIEW_COLS + 1) {
                val a = if (w.fogRadius > 0f) 0.2f + 0.8f * vis(w, cx.toFloat(), cy.toFloat()) else 1f
                val sx = (cx - camX + VIEW_COLS / 2f) * T + ox
                val sy = (cy - camY + VIEW_ROWS / 2f) * T + oy
                g.rect(sx - 1f, sy - 1f, 2f, 2f, Pal.LATTICE, a)
            }
        }
    }

    /** In a dark level: a pool of light around the player, and around each flare. */
    private fun lights(w: World) {
        if (w.fogRadius <= 0f) return
        val p = w.player
        at(bx(w, p), by(w, p), w.fogRadius * T * 1.6f) { x, y ->
            g.glow(x, y, w.fogRadius * T * 1.9f, FOG_LIGHT, 0.5f)
        }
        for (f in w.flares) {
            val fade = min(1f, f.life / 2f)
            at(f.x, f.y, f.radius * T * 1.5f) { x, y ->
                g.glow(x, y, f.radius * T * 1.6f * fade, FLARE_LIGHT, 0.17f * fade)
            }
        }
        for (well in w.wells) if (well.light > 0f) sunlight(well.x, well.y, well.light)
        w.sun?.let { if (it.light > 0f) sunlight(it.x, it.y, it.light) }
    }

    /** The pool of light a sun throws in a dark level, with a faint rim where it gives out. */
    private fun sunlight(sx: Float, sy: Float, radius: Float) {
        at(sx, sy, radius * T * 1.7f) { x, y ->
            g.glow(x, y, radius * T * 1.7f, FLARE_LIGHT, 0.3f)
            g.ring(x, y, radius * T, 1.5f, Pal.GOLD, 0.1f)
        }
    }

    /** Field edges: faint and dashed where you can wrap, solid and angry where you cannot. */
    private fun edges(w: World) {
        val wpx = ww * T
        val hpx = wh * T
        val x0 = px(0f)
        val y0 = if (wrapsY) py(0f) else oy
        val sealing = w.sealing
        for (k in -1..1) {
            val x = x0 + k * wpx
            if (x > -70f && x < FIELD_W + 70f) {
                if (sealing) barrier(w, x, 0f, x, FIELD_H) else edge(w.playerWrapX, x, 0f, x, FIELD_H)
            }
        }
        if (!wrapsY) {
            edge(false, 0f, y0, FIELD_W, y0)
            edge(false, 0f, y0 + hpx, FIELD_W, y0 + hpx)
        } else {
            for (k in -1..1) {
                val y = y0 + k * hpx
                if (y > -70f && y < FIELD_H + 70f) {
                    if (sealing) barrier(w, 0f, y, FIELD_W, y) else edge(w.playerWrapY, 0f, y, FIELD_W, y)
                }
            }
        }
    }

    /**
     * An edge under an edge block. While the warning runs it throbs red, faster and brighter as the
     * moment comes; once shut it is a wall of light with teeth, so there is no mistaking it for an
     * edge you can still slip through.
     */
    private fun barrier(w: World, x1: Float, y1: Float, x2: Float, y2: Float) {
        val horizontal = y1 == y2
        if (w.sealWarn > 0f) {
            val t = 1f - w.sealWarn / w.sealWarnTotal
            val pulse = 0.5f + 0.5f * MathUtils.sin(time * (9f + 22f * t))
            val a = (0.35f + 0.65f * t) * (0.35f + 0.65f * pulse)
            g.line(x1, y1, x2, y2, 130f * (0.4f + 0.6f * t), Pal.RED, 0.10f * a)
            g.line(x1, y1, x2, y2, 46f, Pal.RED, 0.22f * a)
            g.line(x1, y1, x2, y2, 14f + 8f * t, Pal.ORANGE, 0.9f * a)
            // Still open for now: keep the portal dashes under the glow.
            edge(true, x1, y1, x2, y2)
            return
        }
        val leaving = min(1f, w.sealTime / 0.8f)
        val slam = 1f + 1.4f * sealSlam
        g.line(x1, y1, x2, y2, 120f * slam, Pal.ORANGE, 0.10f * leaving)
        g.line(x1, y1, x2, y2, 50f * slam, Pal.ORANGE, 0.22f * leaving)
        g.line(x1, y1, x2, y2, 22f, Pal.RED, 0.95f * leaving)
        g.line(x1, y1, x2, y2, 8f, Pal.STAR, leaving)
        // Teeth marching along it, on both faces.
        val gap = 40f
        val crawl = (time * 30f) % gap
        val n = ((if (horizontal) x2 - x1 else y2 - y1) / gap).toInt() + 2
        for (i in -1 until n) {
            val d = i * gap + crawl
            if (horizontal) {
                g.triangle(x1 + d - 9f, y1 + 10f, x1 + d + 9f, y1 + 10f, x1 + d, y1 + 26f, Pal.RED, leaving)
                g.triangle(x1 + d - 9f, y1 - 10f, x1 + d + 9f, y1 - 10f, x1 + d, y1 - 26f, Pal.RED, leaving)
            } else {
                g.triangle(x1 + 10f, y1 + d - 9f, x1 + 10f, y1 + d + 9f, x1 + 26f, y1 + d, Pal.RED, leaving)
                g.triangle(x1 - 10f, y1 + d - 9f, x1 - 10f, y1 + d + 9f, x1 - 26f, y1 + d, Pal.RED, leaving)
            }
        }
    }

    /** The edge block spelled out across the top of the field: a countdown in, then a countdown out. */
    private fun sealNotice(w: World) {
        val cx = FIELD_W / 2f
        val y = FIELD_H - 34f
        val warning = w.sealWarn > 0f
        val c = if (warning) Pal.RED else Pal.ORANGE
        val left = if (warning) w.sealWarn else w.sealTime
        val frac = (if (warning) w.sealWarn / w.sealWarnTotal else w.sealTime / w.sealTotal).coerceIn(0f, 1f)
        val blink = if (warning) 0.65f + 0.35f * MathUtils.sin(time * 18f) else 1f
        val text = if (warning) "EDGES LOCKING IN %.1f".format(java.util.Locale.ROOT, max(0f, left)) else "EDGES LOCKED  %.1f".format(java.util.Locale.ROOT, max(0f, left))
        g.rect(cx - 190f, y - 30f, 380f, 42f, Pal.BG, 0.7f)
        g.frame(cx - 190f, y - 30f, 380f, 42f, 2f, c, blink)
        g.text(g.body, text, cx, y + 2f, c, blink, Align.center)
        g.rect(cx - 180f, y - 25f, 360f * frac, 5f, c, blink)
    }

    private fun edge(open: Boolean, x1: Float, y1: Float, x2: Float, y2: Float) {
        if (!open) {
            g.line(x1, y1, x2, y2, 5f, Pal.ORANGE, 0.75f)
            return
        }
        val dashes = 24
        // The dashes crawl, so a wrap edge reads as a portal rather than a wall.
        val crawl = (time * 0.4f) % 1f
        for (i in 0 until dashes) {
            val a = (i + crawl) / dashes
            val b = (i + crawl + 0.4f) / dashes
            g.line(x1 + (x2 - x1) * a, y1 + (y2 - y1) * a, x1 + (x2 - x1) * min(1f, b), y1 + (y2 - y1) * min(1f, b), 3f, Pal.CYAN, 0.3f)
        }
    }

    private fun walls(w: World) {
        if (!w.hasWalls) return
        val x0 = MathUtils.floor(camX - VIEW_COLS / 2f) - 1
        val y0 = MathUtils.floor(camY - VIEW_ROWS / 2f) - 1
        for (cy in y0..y0 + VIEW_ROWS + 2) for (cx in x0..x0 + VIEW_COLS + 2) {
            if (!w.isWall(cx, cy)) continue
            val a = if (w.fogRadius > 0f) 0.1f + 0.9f * vis(w, cx + 0.5f, cy + 0.5f) else 1f
            val x = (cx - camX + VIEW_COLS / 2f) * T + ox
            val y = (cy - camY + VIEW_ROWS / 2f) * T + oy
            g.rect(x + 1f, y + 1f, T - 2f, T - 2f, Pal.WALL, a)
            g.rect(x + 1f, y + T - 4f, T - 2f, 3f, Pal.WALL_HI, a)
            g.rect(x + 1f, y + 1f, 3f, T - 5f, Pal.WALL_HI, a * 0.5f)
        }
    }

    private fun meteors(w: World, dt: Float) {
        meteorTime += dt
        for (m in w.meteors) {
            if (m.warn > 0f) {
                // Warning: the doomed lane pulses, faster as impact gets closer.
                val pulse = 0.5f + 0.5f * MathUtils.sin(time * (10f + (1.3f - m.warn) * 14f))
                val a = 0.08f + 0.16f * pulse
                if (m.horizontal) {
                    val y = py(m.line + 0.5f)
                    g.rect(0f, y - T / 2f, FIELD_W, T, Pal.RED, a)
                    arrow(if (m.dir > 0) 12f else FIELD_W - 12f, y, m.dir * 9f, 0f, 0.5f + 0.5f * pulse)
                } else {
                    val x = px(m.line + 0.5f)
                    g.rect(x - T / 2f, 0f, T, FIELD_H, Pal.RED, a)
                    arrow(x, if (m.dir > 0) 12f else FIELD_H - 12f, 0f, m.dir * 9f, 0.5f + 0.5f * pulse)
                }
            } else {
                val tx = if (m.horizontal) -m.dir.toFloat() else 0f
                val ty = if (m.horizontal) 0f else -m.dir.toFloat()
                // A rock crosses once and is gone. It does not wrap, so it gets no copy at the opposite edge.
                val span = if (m.horizontal) ww else wh
                if (!follow) {
                    // The way in and out is off the screen: where it is, not wrapped back onto the field.
                    if (m.horizontal) rock((m.x - camX + VIEW_COLS / 2f) * T + ox, py(m.y), tx, ty, 1f)
                    else rock(px(m.x), (m.y - camY + VIEW_ROWS / 2f) * T + oy, tx, ty, 1f)
                } else {
                    // A field bigger than the screen has no edge to come in from: fade in and out there instead.
                    val past = max(-m.pos, m.pos - span)
                    at(m.x, m.y, 80f) { x, y -> rock(x, y, tx, ty, (1f - past).coerceIn(0f, 1f)) }
                }
                // Sparks fly back the way it came: not until there is room, or they would drift over the edge and wrap.
                val gone = if (m.dir > 0) m.pos else span - m.pos
                if (gone in 1.4f..span && rnd.nextFloat() < 0.6f) spark(m.x, m.y, tx * 3f + rnd.nextFloat() - 0.5f, ty * 3f + rnd.nextFloat() - 0.5f, 0.4f, 3f, Pal.RED)
            }
        }
    }

    /** Red-hot, so a rock never reads as a star: red trail and glow, an orange core. [tx], [ty] is where it came from. */
    private fun rock(x: Float, y: Float, tx: Float, ty: Float, a: Float) {
        for (i in 1..6) g.circle(x + tx * i * 9f, y + ty * i * 9f, 11f - i * 1.5f, if (i < 3) Pal.ORANGE else Pal.RED, (0.5f - i * 0.07f) * a)
        g.glow(x, y, 38f, Pal.RED, 0.9f * a)
        g.circle(x, y, 11f, Pal.RED, a)
        g.circle(x - 3f, y + 3f, 5f, Pal.ORANGE, 0.9f * a)
    }

    private fun arrow(x: Float, y: Float, dx: Float, dy: Float, a: Float) {
        g.triangle(x + dx, y + dy, x - dx - dy, y - dy - dx, x - dx + dy, y - dy + dx, Pal.RED, a)
    }

    private fun wells(w: World) {
        for (well in w.wells) {
            val r = well.radius * T
            at(well.x, well.y, r * 7f) { x, y -> if (well.blackHole) blackHole(x, y, r) else star(x, y, r, well.stage) }
        }
    }

    /**
     * A black hole, seen from above. [r] is its event horizon in pixels, and the black disc is drawn
     * exactly that size, because that disc is where you die. Around it: an accretion disc in broken
     * rings, turning faster the closer in they are, and matter spiralling down the drain.
     */
    private fun blackHole(x: Float, y: Float, r: Float) {
        g.glow(x, y, r * 6.5f, Pal.PURPLE, 0.4f)
        g.glow(x, y, r * 3f, Pal.PINK, 0.25f)
        for (i in 0 until 4) {
            val rr = r * (1.4f + i * 0.45f)
            val turn = time * (170f / (1f + i * 0.9f)) + i * 70f
            val c = when (i) { 0 -> Pal.STAR; 1 -> Pal.ORANGE; 2 -> Pal.PINK; else -> Pal.PURPLE }
            val a = 0.8f - i * 0.16f
            g.ring(x, y, rr, 3.4f - i * 0.6f, c, a, turn, 190f - i * 25f, add = true)
            g.ring(x, y, rr, 3.4f - i * 0.6f, c, a * 0.7f, turn + 215f, 85f - i * 10f, add = true)
        }
        // Streaks winding inwards: slow and faint far out, quick and bright at the brink.
        for (i in 0 until 18) {
            val t = (time * 0.4f + i / 18f) % 1f
            val a0 = i * 137.5f
            val r0 = r * (1f + 4.6f * (1f - t) * (1f - t))
            val t1 = min(1f, t + 0.05f)
            val r1 = r * (1f + 4.6f * (1f - t1) * (1f - t1))
            val ang0 = a0 + t * t * 560f
            val ang1 = a0 + t1 * t1 * 560f
            g.line(
                x + MathUtils.cosDeg(ang0) * r0, y + MathUtils.sinDeg(ang0) * r0,
                x + MathUtils.cosDeg(ang1) * r1, y + MathUtils.sinDeg(ang1) * r1,
                1f + 1.8f * t, if (i % 3 == 0) Pal.WHITE else Pal.PINK, 0.15f + 0.75f * t, add = true,
            )
        }
        // The horizon: nothing at all, with a hard bright rim and a hotter crescent sliding round it.
        g.circle(x, y, r, Color.BLACK)
        g.ring(x, y, r, 2.5f, Pal.WHITE, 0.95f)
        g.ring(x, y, r + 2.5f, 2.5f, Pal.PINK, 0.8f, -time * 70f, 140f, add = true)
    }

    /**
     * A sun of the given stage: a pale dwarf, a golden star, or a red giant. The redder and bigger,
     * the harder it pulls - but none of them hurt to touch.
     */
    private fun star(cx: Float, cy: Float, r: Float, stage: Int) {
        val outer = when (stage) { 1 -> Pal.GOLD; 2 -> Pal.ORANGE; else -> Pal.RED }
        val mid = when (stage) { 1 -> Pal.STAR; 2 -> Pal.GOLD; else -> Pal.ORANGE }
        val core = when (stage) { 1 -> Pal.WHITE; 2 -> Pal.STAR; else -> Pal.GOLD }
        val pulse = 1f + 0.04f * MathUtils.sin(time * 3f)
        g.glow(cx, cy, r * (4f + stage), outer, 0.5f)
        g.glow(cx, cy, r * 3f, mid, 0.8f)
        // Corona: flickering rays, longer and more of them on the bigger suns.
        val rays = 10 + stage * 2
        for (i in 0 until rays) {
            val ang = i * (360f / rays) + time * 12f
            val len = r * (1.25f + 0.08f * stage + 0.3f * MathUtils.sin(time * 5f + i * 1.7f))
            g.line(
                cx + MathUtils.cosDeg(ang) * r * 0.9f, cy + MathUtils.sinDeg(ang) * r * 0.9f,
                cx + MathUtils.cosDeg(ang) * len, cy + MathUtils.sinDeg(ang) * len, 3f, mid, 0.7f, add = true,
            )
        }
        g.circle(cx, cy, r * pulse, outer)
        g.circle(cx, cy, r * 0.8f * pulse, mid)
        g.circle(cx - r * 0.15f, cy + r * 0.15f, r * 0.5f, core)
    }

    /** The middle of an orbit level, and the tracks the stars ride around it. */
    private fun sun(w: World, s: Sun) {
        val cx = px(s.x)
        val cy = py(s.y)
        for (star in w.stars) {
            if (star.orbitR > 0f) g.ring(cx, cy, star.orbitR * T, 1.5f, Pal.DIM, 0.16f)
        }
        val r = s.radius * T
        if (s.blackHole) blackHole(cx, cy, r) else star(cx, cy, r, s.stage)
    }

    /**
     * The Serpent rule's tail, drawn as one body: a thick link from the o back through every segment,
     * so it is plain that it is joined up and that all of it bites. A link that crosses a wrapped
     * edge is drawn at both ends of the field rather than across it.
     */
    private fun tail(w: World) {
        if (!w.tailActive) return
        val n = w.tail.size
        if (n == 0) return
        var ax = bx(w, w.player)
        var ay = by(w, w.player)
        for (i in 0 until n) {
            val t = w.tail[i]
            val f = 1f - i / (n + 4f)
            val a = vis(w, t.x, t.y)
            val dx = w.dx(ax, t.x, true) * T
            val dy = w.dy(ay, t.y, true) * T
            if (a > 0f) {
                val width = 6f + 8f * f
                val alpha = a * (0.4f + 0.45f * f)
                at(ax, ay, T * 2f) { x, y -> g.line(x, y, x + dx, y + dy, width, Pal.SHIELD, alpha) }
                at(t.x, t.y, 16f) { x, y -> g.circle(x, y, width / 2f, Pal.SHIELD, alpha) }
            }
            ax = t.x
            ay = t.y
        }
    }

    /** The worn trail, if any. Not on a Serpent level: there a line behind the o is something that bites. */
    private fun trail(w: World, dt: Float) {
        val worn = look[Slot.TRAIL]
        val laying = w.phase == World.Phase.PLAYING && w.player.started && !w.tailActive
        trailArt.update(worn, bx(w, w.player), by(w, w.player), dt, laying)
        trailArt.draw(worn, time, ::px, ::py)
    }

    private fun decoy(w: World) {
        val d = w.decoy ?: return
        val a = min(1f, d.life) * (0.5f + 0.3f * MathUtils.sin(time * 30f))
        at(d.x, d.y, 40f) { x, y ->
            g.glow(x, y, 40f, Pal.CYAN, a)
            g.ring(x, y, 9f, 4f, Pal.CYAN, a)
            g.ring(x, y, 18f + 4f * MathUtils.sin(time * 8f), 2f, Pal.CYAN, a * 0.6f)
        }
    }

    // ----------------------------------------------------------------------------------------
    // Stars
    // ----------------------------------------------------------------------------------------

    private fun star(w: World, s: Star) {
        val c = starColor(s.type)
        var a = vis(w, s.x, s.y)
        // In the dark, far stars still glimmer so you know which way to head.
        if (w.fogRadius > 0f) a = max(a, 0.2f + 0.12f * MathUtils.sin(time * 5f + s.x * 3f))
        var scale = min(1f, s.age * 5f)
        // Pop in with a little overshoot.
        if (s.age < 0.35f) scale *= 1f + 0.5f * MathUtils.sin(s.age / 0.35f * MathUtils.PI)
        if (s.ttl > 0f) {
            val left = s.ttl - s.age
            if (left < 2f) {
                if (MathUtils.sin(time * (14f + (2f - left) * 12f)) < -0.2f) a *= 0.25f
                scale *= 0.6f + 0.2f * left
            }
        }
        if (!s.lit) a *= 0.16f
        val spin = time * 50f + s.x * 37f
        val pulse = 1f + 0.12f * MathUtils.sin(time * 5f + s.y * 2f)
        at(s.x, s.y, 50f) { x, y ->
            when (s.type) {
                StarType.COMMON -> {
                    g.glow(x, y, 22f * scale, c, a * 0.7f)
                    val r = 8.5f * scale * pulse
                    for (i in 0 until 3) {
                        val ang = spin * 0.4f + i * 60f
                        val dx = MathUtils.cosDeg(ang) * r
                        val dy = MathUtils.sinDeg(ang) * r
                        g.line(x - dx, y - dy, x + dx, y + dy, 3f, c, a)
                    }
                    g.circle(x, y, 2f * scale, Pal.WHITE, a)
                }
                StarType.GOLD -> {
                    g.glow(x, y, 34f * scale, c, a * 0.9f)
                    glint(x, y, 22f * scale, c, a * 0.5f, time * 20f)
                    g.star(x, y, 13f * scale * pulse, 5.6f * scale * pulse, 5, 90f + MathUtils.sin(time * 2f) * 12f, c, a)
                    g.circle(x, y, 3f * scale, Pal.WHITE, a * 0.8f)
                }
                StarType.PULSAR -> {
                    g.glow(x, y, 30f * scale, c, a * 0.9f)
                    g.star(x, y, 14f * scale, 3.2f * scale, 4, spin, c, a)
                    val t = (s.age % Star.PULSAR_PERIOD) / Star.PULSAR_PERIOD
                    g.ring(x, y, 6f + 16f * t, 2f, c, a * (1f - t))
                }
                StarType.COMET -> {
                    val vx = if (s.orbitR > 0f) -MathUtils.sin(s.orbitA) * s.orbitW * s.orbitR else s.vx
                    val vy = if (s.orbitR > 0f) MathUtils.cos(s.orbitA) * s.orbitW * s.orbitR else s.vy
                    for (i in 1..6) g.circle(x - vx * i * 3.2f, y - vy * i * 3.2f, 6.5f - i, c, a * (0.5f - i * 0.07f))
                    g.glow(x, y, 28f * scale, c, a * 0.9f)
                    g.star(x, y, 11f * scale, 4f * scale, 4, 45f, c, a)
                    g.circle(x, y, 3.5f * scale, Pal.WHITE, a)
                }
                StarType.NOVA -> {
                    g.glow(x, y, 50f * scale, c, a)
                    glint(x, y, 30f * scale, Pal.WHITE, a * 0.6f, -time * 30f)
                    g.star(x, y, 16f * scale * pulse, 5f * scale, 8, spin * 0.6f, c, a)
                    g.circle(x, y, 5f * scale, Pal.WHITE, a)
                    if (s.ttl > 0f) g.ring(x, y, 21f, 2f, Pal.WHITE, a * 0.8f, 90f, 360f * (1f - s.age / s.ttl))
                }
            }
        }
    }

    /** A four-point lens flare. */
    private fun glint(x: Float, y: Float, r: Float, c: Color, a: Float, rot: Float) {
        for (i in 0 until 2) {
            val ang = rot + i * 90f
            val dx = MathUtils.cosDeg(ang) * r
            val dy = MathUtils.sinDeg(ang) * r
            g.line(x - dx, y - dy, x + dx, y + dy, 1.5f, c, a, add = true)
        }
    }

    /** An arcade power-up on the field. */
    private fun capsule(w: World, c: Capsule) {
        var a = max(vis(w, c.x, c.y), if (w.fogRadius > 0f) 0.25f else 0f)
        a *= min(1f, c.age * 4f)
        // Blink out over the last three seconds.
        if (c.ttl > 0f) {
            val left = c.ttl - c.age
            if (left < 3f && MathUtils.sin(time * (10f + (3f - left) * 8f)) < 0f) a *= 0.3f
        }
        at(c.x, c.y, 50f) { x, y -> powerArt.capsule(c.kind, x, y, 15f, time + c.x, a) }
    }

    // ----------------------------------------------------------------------------------------
    // Enemies
    // ----------------------------------------------------------------------------------------

    private fun enemy(w: World, e: Enemy, dt: Float) {
        val boss = e.type.boss
        // The serpent's body is long: draw it even when the head is out of sight.
        if (e.type === Leviathan) serpentBody(w, e)
        val vis = if (boss) max(0.35f, vis(w, e.x, e.y)) else vis(w, e.x, e.y)
        val base = enemyColor(e.type)
        val ex = bx(w, e)
        val ey = by(w, e)
        if (w.fogRadius > 0f && vis < 0.3f && !boss) {
            // Out in the dark you cannot see what it is - but you can see that it is there. A pair of
            // eyes, brighter the nearer they are, so nothing arrives out of nowhere.
            val near = (1f - (w.dist(e.x, e.y, w.player.x, w.player.y) - w.fogRadius) / 9f).coerceIn(0f, 1f)
            val glint = (0.3f + 0.7f * near) * (if (e.spawnT > 0f) 0.5f + 0.5f * MathUtils.sin(time * 20f) else 1f)
            if (glint > 0.02f && vis <= 0.3f) {
                val blink = if (MathUtils.sin(time * 0.9f + e.seed * 7f) > 0.97f) 0.15f else 1f
                at(ex, ey, 20f) { x, y ->
                    g.glow(x, y, 14f, base, 0.35f * glint * blink)
                    g.circle(x - 3.5f, y + 1f, 1.8f, base, glint * blink)
                    g.circle(x + 3.5f, y + 1f, 1.8f, base, glint * blink)
                }
            }
            if (vis <= 0f) return
        }
        if (vis <= 0f) return
        val scale = if (boss) BOSS_SCALE else if (e.type === Mite) 0.6f else 1f
        val margin = 30f * scale
        // Letters on the grid, creatures everywhere else. Bosses are always creatures.
        val alive = boss || w.spec.move != MoveKind.GRID

        if (e.spawnT > 0f) {
            // Materialising: a closing ring gives fair warning before it can bite.
            val t = min(1f, e.spawnT)
            val blink = vis * (0.25f + 0.25f * MathUtils.sin(time * 22f))
            at(ex, ey, margin + 40f) { x, y ->
                g.ring(x, y, (10f + 26f * t) * scale, 2.5f, base, vis * (1f - t * 0.6f), time * 200f, 280f)
                if (alive) creatures.draw(e, x, y, e.heading, scale, 0f, 0f, base, blink)
                else g.glyphAt(g.glyph, e.type.glyph, x, y, base, blink)
            }
            return
        }

        // Face the way it is going. On the grid there is no velocity, so read the last hop instead.
        var hx = e.vx
        var hy = e.vy
        if (e.ballistic) { hx = e.dirX; hy = e.dirY }
        else if (w.spec.move == MoveKind.GRID) { hx = w.dx(e.px, e.x, true); hy = w.dy(e.py, e.y, true) }
        if ((e.type === Zoomer && e.state == Zoomer.AIM) || (e.type === Devourer && e.state == Devourer.AIM)) { hx = e.dirX; hy = e.dirY }
        if (hx * hx + hy * hy > 0.02f) {
            val target = MathUtils.atan2(hy, hx)
            var diff = target - e.heading
            while (diff > MathUtils.PI) diff -= MathUtils.PI2
            while (diff < -MathUtils.PI) diff += MathUtils.PI2
            e.heading += diff * (1f - exp(-10f * dt))
        }
        val stunned = e.stun > 0f
        if (!stunned) e.animT += dt * (if (e.slow > 0f) 0.4f else 1f)
        val hunger = (1f - w.dist(e.x, e.y, w.player.x, w.player.y) / 8f).coerceIn(0f, 1f)

        var a = vis
        if (e.life in 0f..1.5f) a *= e.life / 1.5f
        val winding = (e.type === Zoomer && e.state == Zoomer.AIM) || (e.type === Devourer && e.state == Devourer.AIM)
        if (winding) {
            // Telegraph the charge lane.
            val len = (if (boss) 10f else 13f) * T
            val width = if (boss) 80f else 10f
            val pulse = 0.5f + 0.5f * MathUtils.sin(time * 40f)
            at(ex, ey, len) { x, y ->
                g.line(x, y, x + e.dirX * len, y + e.dirY * len, width, base, a * (0.1f + 0.12f * pulse))
                g.line(x, y, x + e.dirX * len, y + e.dirY * len, 2f, base, a * 0.6f)
            }
        }
        val c = when {
            stunned -> Pal.STUN
            e.hurt > 0f -> g.mix(base, Pal.WHITE, min(1f, e.hurt * 3f))
            e.slow > 0f -> g.mix(base, Pal.STUN, 0.6f)
            else -> base
        }
        tmp.set(c)
        at(ex, ey, margin + 20f) { x, y ->
            g.glow(x, y, (if (stunned) 18f else 30f) * scale, tmp, a * (if (stunned) 0.4f else 0.75f))
            if (alive) {
                if (e.type === Leviathan) creatures.serpentHead(x, y, e.heading, 1.15f * T, e.animT, tmp, a)
                else creatures.draw(e, x, y, e.heading, scale, e.animT, hunger, tmp, a)
            } else {
                // A letter with a little life in it: it squashes as it lands each step.
                val bounce = if (e.tween < 1f) MathUtils.sin(e.tween * MathUtils.PI) * 3f else 0f
                g.glyphAt(g.glyph, e.type.glyph, x, y + bounce, tmp, a)
            }
            if (stunned || e.slow > 0f || (w.dazzle > 0f && !boss && !e.ballistic)) {
                for (i in 0 until 3) {
                    val ang = time * 260f + i * 120f
                    g.circle(x + MathUtils.cosDeg(ang) * 14f * scale, y + 10f * scale + MathUtils.sinDeg(ang) * 4f, 2f, Pal.GOLD, a)
                }
            }
        }
    }

    private fun serpentBody(w: World, e: Enemy) {
        val trail = e.trail ?: return
        val n = trail.size
        val base = if (e.hurt > 0f) Pal.WHITE else enemyColor(e.type)
        for (i in n - 1 downTo 0) {
            val t = trail[i]
            val f = 1f - i / (n + 2f)
            val a = max(0.35f, vis(w, t.x, t.y))
            val r = (0.35f + 0.6f * f) * T
            val wobble = MathUtils.sin(time * 6f - i * 0.6f) * 2f
            at(t.x, t.y, r + 10f) { x, y ->
                g.circle(x, y + wobble, r, if (i % 2 == 0) base else Pal.RED, a)
                g.circle(x, y + wobble, r * 0.55f, Pal.BG, a * 0.35f)
            }
        }
    }

    // ----------------------------------------------------------------------------------------
    // Player
    // ----------------------------------------------------------------------------------------

    private fun player(w: World, dt: Float) {
        val p = w.player
        val tint = comboColor(w.combo)
        // Exhaust in the free-flight modes: sells the glide. On the grid, a puff per hop.
        if (w.phase == World.Phase.PLAYING) {
            if (w.spec.move != MoveKind.GRID) {
                val speed = hypot(p.vx, p.vy)
                thrustAcc += dt * speed * 5f
                while (thrustAcc >= 1f) {
                    thrustAcc -= 1f
                    spark(p.x - p.faceX * 0.3f, p.y - p.faceY * 0.3f, -p.vx * 0.2f + rnd.nextFloat() - 0.5f, -p.vy * 0.2f + rnd.nextFloat() - 0.5f, 0.3f, 3f, tint)
                }
            } else if (p.tween < 1f && p.tween - dt / p.tweenDur <= 0f) {
                repeat(3) { spark(p.px, p.py, rnd.nextFloat() - 0.5f, rnd.nextFloat() - 0.5f, 0.3f, 2.5f, tint) }
            }
        }
        var a = 1f
        // Invincible (a second shield on top of one, in the daily and Endless): the o flashes through
        // bright colours the whole time and blinks out hard in the last second and a half, as a warning.
        val invincible = p.invuln > 0f && w.arcade?.level(PowerUp.SHIELD) == 2
        val flashing = if (invincible) INVINCIBLE[(time * 14f).toInt() % INVINCIBLE.size] else null
        if (invincible) {
            if (p.invuln < 1.5f && MathUtils.sin(time * 50f) < 0f) a = 0.25f
        } else if (p.invuln > 0f && MathUtils.sin(time * 40f) < 0f) a = 0.35f
        // Beaming in at the start of a level: the o swells out of nothing, overshoots and settles.
        val landing = (arrive / ARRIVE_TIME).coerceAtMost(1f)
        val waiting = landing >= 1f && !p.started && w.phase == World.Phase.PLAYING && arrive < 8f
        var gulp = 1f + 0.4f * eatPulse
        if (landing < 1f) gulp *= 1f + 2.7f * (landing - 1f) * (landing - 1f) * (landing - 1f) + 1.7f * (landing - 1f) * (landing - 1f)
        else if (waiting) gulp *= 1f + 0.1f * MathUtils.sin(time * 5f)
        at(bx(w, p), by(w, p), 40f) { x, y ->
            if (landing < 1f) {
                val k = 1f - landing
                // A shaft of light, and rings closing in on the spot.
                g.line(x, y, x, y + 30f + 300f * k, 3f + 16f * k, Pal.CYAN, 0.55f * k, add = true)
                for (i in 0 until 3) g.ring(x, y, 12f + (36f + i * 30f) * k, 2.5f, Pal.CYAN, landing * 0.9f, add = true)
                g.glow(x, y, 90f * k + 30f, Pal.CYAN, 0.8f * k)
            } else if (waiting) {
                // Until the first move: a ring breathing out, and a marker overhead. This one is you.
                val t = ((arrive - ARRIVE_TIME) % 1.2f) / 1.2f
                g.ring(x, y, 14f + 34f * t, 2f, Pal.CYAN, 0.75f * (1f - t), add = true)
                val top = y + (if (look[Slot.HAT] == Cosmetic.NO_HAT) 26f else 36f) + 4f * MathUtils.sin(time * 6f)
                g.triangle(x - 8f, top + 11f, x + 8f, top + 11f, x, top, Pal.CYAN, 0.9f)
            }
            if (w.boosting) {
                // Overdrive: afterimages strung out behind, and a hotter glow.
                for (i in 1..3) g.ring(x - p.faceX * i * 9f, y - p.faceY * i * 9f, 8.5f - i, 3f, Pal.CYAN, (0.5f - i * 0.13f) * a, add = true)
                g.glow(x, y, 60f, Pal.CYAN, 0.5f * a)
            }
            g.glow(x, y, 38f + 22f * eatPulse, tint, (0.6f + 0.3f * eatPulse) * a)
            if (w.combo > 2 && w.combo >= w.maxCombo) {
                // Holding the top of the combo: a ring breathing slowly around the o.
                val b = MathUtils.sin(time * 4f)
                g.ring(x, y, 21f + 3f * b, 2f, tint, (0.45f + 0.2f * b) * a, add = true)
                g.ring(x, y, 27f + 4f * b, 1.2f, tint, (0.18f + 0.1f * b) * a, add = true)
            }
            if (flashing != null) g.glow(x, y, 56f + 8f * MathUtils.sin(time * 20f), flashing, 0.7f * a)
            playerArt.body(look, x, y, gulp, time, a, p.faceX, p.faceY, flashing)
            for (i in 0 until p.shields) {
                g.ring(x, y, 15f + i * 4.5f, 2f, Pal.SHIELD, 0.85f * a, time * (90f + i * 40f), 290f)
            }
            playerArt.hat(look[Slot.HAT], x, y, gulp, time, a)
        }
    }

    // ----------------------------------------------------------------------------------------
    // Effects
    // ----------------------------------------------------------------------------------------

    private fun effects(dt: Float) {
        var i = fireworks.size - 1
        while (i >= 0) {
            val f = fireworks[i]
            f.delay -= dt
            if (f.delay <= 0f) {
                fireworks.removeAt(i)
                burst(f.x, f.y, 26, f.color, 6f)
                burst(f.x, f.y, 10, Pal.WHITE, 3f)
                ring(f.x, f.y, 2.6f, 0.45f, f.color)
            }
            i--
        }
        i = rings.size - 1
        while (i >= 0) {
            val r = rings[i]
            r.life -= dt
            if (r.life <= 0f) rings.removeAt(i)
            else {
                val t = 1f - r.life / r.maxLife
                val e = 1f - (1f - t) * (1f - t)
                g.ring(px(r.x), py(r.y), r.to * T * e, 4f * (1f - t) + 1f, r.color, (1f - t) * 0.9f, add = true)
            }
            i--
        }
        i = particles.size - 1
        while (i >= 0) {
            val p = particles[i]
            p.life -= dt
            if (p.life <= 0f) particles.removeAt(i)
            else {
                p.x += p.vx * dt; p.y += p.vy * dt
                p.vx *= 1f - 2.5f * dt; p.vy *= 1f - 2.5f * dt
                val t = p.life / p.maxLife
                val sx = px(p.x)
                val sy = py(p.y)
                if (sx > -8f && sx < FIELD_W + 8f && sy > -8f && sy < FIELD_H + 8f) {
                    g.circle(sx, sy, p.size * (0.4f + 0.6f * t), p.color, t, add = true)
                }
            }
            i--
        }
        i = bolts.size - 1
        while (i >= 0) {
            val b = bolts[i]
            b.life -= dt
            if (b.life <= 0f) bolts.removeAt(i) else lightning(b)
            i--
        }
        i = floaters.size - 1
        while (i >= 0) {
            val f = floaters[i]
            f.life -= dt
            if (f.life <= 0f) floaters.removeAt(i)
            else {
                f.y += 1.1f * dt
                val sx = px(f.x).coerceIn(30f, FIELD_W - 30f)
                val sy = min(py(f.y), FIELD_H - 4f)
                g.text(if (f.big) g.body else g.small, f.text, sx, sy, f.color, min(1f, f.life * 3f), Align.center)
            }
            i--
        }
    }

    /** A jagged arc from a point to the boss, redrawn differently every frame. */
    private fun lightning(b: Bolt) {
        val x0 = px(b.x0)
        val y0 = py(b.y0)
        // Take the short way round, like everything else on the torus.
        val x1 = x0 + Geo.wrapDelta(b.x1 - b.x0, ww) * T
        val y1 = y0 + (if (wrapsY) Geo.wrapDelta(b.y1 - b.y0, wh) else b.y1 - b.y0) * T
        val a = b.life / 0.28f
        val steps = 9
        var lx = x0
        var ly = y0
        for (s in 1..steps) {
            val t = s / steps.toFloat()
            val jitter = if (s == steps) 0f else 16f
            val nx = x0 + (x1 - x0) * t + (rnd.nextFloat() - 0.5f) * jitter
            val ny = y0 + (y1 - y0) * t + (rnd.nextFloat() - 0.5f) * jitter
            g.line(lx, ly, nx, ny, 5f, Pal.CYAN, a * 0.35f, add = true)
            g.line(lx, ly, nx, ny, 2f, b.color, a, add = true)
            lx = nx; ly = ny
        }
    }

    /** Arrows on the rim of the view pointing at things worth knowing about that are off-screen. */
    private fun indicators(w: World) {
        for (s in w.stars) if (s.lit) pointer(s.x, s.y, starColor(s.type), 7f)
        for (c in w.capsules) pointer(c.x, c.y, PowerArt.color(c.kind), 9f)
        w.boss?.let { pointer(it.x, it.y, Pal.RED, 11f) }
        w.sun?.let { pointer(it.x, it.y, Pal.GOLD, 9f) }
    }

    private fun pointer(x: Float, y: Float, c: Color, size: Float) {
        val dx = Geo.wrapDelta(x - camX, ww)
        val dy = if (wrapsY) Geo.wrapDelta(y - camY, wh) else y - camY
        val halfW = VIEW_COLS / 2f
        val halfH = VIEW_ROWS / 2f
        if (abs(dx) <= halfW && abs(dy) <= halfH) return
        // Slide along the ray from the centre until it meets the rim.
        val k = min((halfW - 0.6f) / max(abs(dx), 0.001f), (halfH - 0.6f) / max(abs(dy), 0.001f))
        val sx = FIELD_W / 2f + dx * k * T
        val sy = FIELD_H / 2f + dy * k * T
        val len = hypot(dx, dy)
        val ux = dx / len
        val uy = dy / len
        val a = (0.35f + 0.65f * (1f - (len - halfH) / 24f)).coerceIn(0.3f, 1f) * (0.8f + 0.2f * MathUtils.sin(time * 6f))
        g.triangle(sx + ux * size, sy + uy * size, sx - ux * size * 0.5f - uy * size * 0.7f, sy - uy * size * 0.5f + ux * size * 0.7f, sx - ux * size * 0.5f + uy * size * 0.7f, sy - uy * size * 0.5f - ux * size * 0.7f, c, a)
    }

    /** Big announcements across the middle of the field. */
    /** The banners: the newest at the bottom, the ones still showing above it, a line each. */
    private fun pops(dt: Float) {
        while (pops.size > MAX_POPS) pops.removeAt(0)
        var i = pops.size - 1
        while (i >= 0) {
            val p = pops[i]
            p.life -= dt
            p.age += dt
            if (p.life <= 0f) pops.removeAt(i)
            else {
                p.line += (pops.size - 1 - i - p.line) * min(1f, dt * 18f)
                val a = min(1f, p.life * 2.5f)
                val y = FIELD_H * 0.74f + min(p.age, 0.15f) / 0.15f * 14f + p.age * 10f + p.line * POP_LINE
                g.glow(FIELD_W / 2f, y - 12f, 220f, p.color, 0.22f * a)
                g.text(g.big, p.text, FIELD_W / 2f, y, p.color, a, Align.center)
            }
            i--
        }
    }

    // ----------------------------------------------------------------------------------------
    // HUD
    // ----------------------------------------------------------------------------------------

    /** Gold with time to spare, through orange to red over the last ten seconds. */
    private fun clockColor(left: Float): Color = when {
        left >= 10f -> Pal.GOLD
        left >= 5f -> tmpClock.set(Pal.ORANGE).lerp(Pal.GOLD, (left - 5f) / 5f)
        else -> tmpClock.set(Pal.RED).lerp(Pal.ORANGE, left / 5f * 0.4f)
    }

    /** Under five seconds on the clock the field's edges flash red on every tick, and the field with them. */
    private fun clockWarning(w: World) {
        val left = w.timeLeft
        if (left < 0f || left >= 5f || w.phase != World.Phase.PLAYING) return
        // Strongest the moment a second ticks over, dying away before the next.
        val beat = (left % 1f).let { it * it }
        // Harder as the last seconds go.
        val a = beat * (0.55f + 0.45f * (1f - left / 5f))
        g.rect(0f, 0f, FIELD_W, FIELD_H, Pal.RED, 0.16f * a)
        // The seconds left, huge and faint behind the action.
        g.textScaled(g.huge, (left.toInt() + 1).toString(), FIELD_W / 2f, FIELD_H / 2f + 34f, 1.6f + 0.5f * beat, Pal.RED, 0.12f + 0.3f * a, Align.center)
        for (i in 0 until 6) {
            val k = a * (0.95f - i * 0.15f)
            g.rect(0f, i * 7f, FIELD_W, 7f, Pal.RED, k)
            g.rect(0f, FIELD_H - (i + 1) * 7f, FIELD_W, 7f, Pal.RED, k)
            g.rect(i * 7f, 0f, 7f, FIELD_H, Pal.RED, k)
            g.rect(FIELD_W - (i + 1) * 7f, 0f, 7f, FIELD_H, Pal.RED, k)
        }
    }

    /** Points arriving at the score: it bumps, swelling more for a bigger combo. */
    private fun land(kick: Float, tint: Color) {
        scoreBump = 1f
        scoreKick = kick
        scoreTint = tint
    }

    /** The motes carrying points up to the score: up off the star, then curving in, faster as they go. */
    private fun flyers(tx: Float, ty: Float) {
        var i = flyers.size - 1
        while (i >= 0) {
            val f = flyers[i]
            f.age += frameDt
            if (f.age >= FLY_TIME) {
                inFlight -= f.points
                land(f.kick, f.color)
                flyers.removeAt(i)
            } else {
                for (k in 0..2) {
                    val t = ((f.age - k * 0.025f) / FLY_TIME).coerceIn(0f, 1f)
                    val e = t * t
                    // A quadratic curve through a point well above the star.
                    val cx = f.x0 + (tx - f.x0) * 0.15f
                    val cy = max(f.y0, ty) + 90f
                    val u = 1f - e
                    val x = u * u * f.x0 + 2f * u * e * cx + e * e * tx
                    val y = u * u * f.y0 + 2f * u * e * cy + e * e * ty
                    val a = 1f - k * 0.3f
                    if (k == 0) g.glow(x, y, 22f, f.color, 0.9f)
                    g.circle(x, y, 4f - k * 0.9f, if (k == 0) Pal.WHITE else f.color, a, add = true)
                }
            }
            i--
        }
    }

    /** The status strip above the field, plus the ability dials. */
    fun hud(w: World, keyHints: Boolean) {
        val top = Gfx.H
        g.rect(0f, FIELD_H, Gfx.W, top - FIELD_H, Pal.PANEL)
        g.rect(0f, FIELD_H, Gfx.W, 2f, if (w.combo > 1) comboColor(w.combo) else Pal.LINE)

        // Left: level, shields, active rules.
        g.text(g.big, "LV ${w.spec.number}", 14f, top - 8f, Pal.TEXT)
        val lvW = g.width(g.big, "LV ${w.spec.number}")
        var ix = 14f + lvW + 20f
        for (i in 0 until max(w.loadout.shields, w.player.shields)) {
            g.ring(ix, top - 20f, 7f, 2.5f, Pal.SHIELD, if (i < w.player.shields) 1f else 0.2f)
            ix += 20f
        }
        if (w.loadout.secondWind) {
            val a = if (w.run.secondWindUsed) 0.2f else 1f
            g.rect(ix - 2f, top - 28f, 4f, 16f, Pal.GOLD, a)
            g.rect(ix - 8f, top - 22f, 16f, 4f, Pal.GOLD, a)
        }
        val tags = StringBuilder(w.spec.move.title)
        for (m in w.spec.modifiers) tags.append("  +  ").append(Rules.byId(m).title)
        g.text(g.tiny, tags, 14f, FIELD_H + 18f, Pal.CYAN)
        var tx = 14f + g.width(g.tiny, tags) + 24f
        if (w.arcade != null) {
            val mode = if (w.run.mode.arcade) w.run.mode.title else "ARCADE"
            g.text(g.tiny, mode, tx, FIELD_H + 18f, Pal.GOLD)
            tx += g.width(g.tiny, mode) + 24f
        }
        if (w.run.key.isNotEmpty()) {
            val seed = "SEED ${SeedKey.pretty(w.run.key)}"
            g.text(g.tiny, seed, tx, FIELD_H + 18f, Pal.DIM, 0.8f)
            tx += g.width(g.tiny, seed)
        }
        val tagsEnd = tx
        w.arcade?.let { kit(it) }

        // Middle: the quota - or, on a boss level, how much boss is left.
        val qx = 318f
        val boss = w.spec.boss
        val frac = (w.collected.toFloat() / w.spec.quota).coerceIn(0f, 1f)
        val label = boss?.title ?: "${w.collected} / ${w.spec.quota}"
        if (boss == null) g.star(qx, top - 20f, 8f * (1f + 0.6f * hudPulse), 3.4f * (1f + 0.6f * hudPulse), 5, 90f, Pal.STAR)
        g.text(g.body, label, if (boss == null) qx + 16f else qx - 8f, top - 11f, if (boss != null) Pal.RED else Pal.TEXT)
        val bx = (if (boss == null) qx + 30f else qx + 6f) + g.width(g.body, label)
        val bw = 220f
        val by = top - 26f
        g.rect(bx, by, bw, 12f, Pal.PANEL_HI)
        if (boss != null) g.rect(bx, by, bw * (1f - frac), 12f, Pal.RED)
        else g.rect(bx, by, bw * frac, 12f, Pal.STAR)
        if (hudPulse > 0f) g.rect(bx, by, bw, 12f, Pal.WHITE, 0.45f * hudPulse)
        g.frame(bx - 1f, by - 1f, bw + 2f, 14f, 1f, Pal.LINE)
        if (w.timeLeft >= 0f) {
            // The countdown: big, gold while there is time, turning orange and then red over the last
            // ten seconds; under five it flashes white and kicks on every second.
            val left = max(0f, w.timeLeft)
            val c = clockColor(left)
            val kick = if (left < 5f) (left % 1f).let { it * it * it } else 0f
            g.textScaled(g.big, "%.1fs".format(java.util.Locale.ROOT, left), bx + bw + 14f, top - 8f, 1f + 0.22f * kick, g.mix(c, Pal.WHITE, kick * 0.7f), 1f)
        }

        // Right: score and combo.
        // The score rolls up to its new value over about half a second, and swells a little in the
        // combo's colour as it does - more for a bigger combo.
        flyers(Gfx.W - 40f, top - 22f)
        val target = (w.run.score - inFlight).toFloat()
        shownScore = if (target < shownScore || target - shownScore < 1f) target else target - (target - shownScore) * exp(-9f * frameDt)
        val rolling = ((target - shownScore) / 200f).coerceIn(0f, 1f)
        val warm = max(scoreBump, rolling)
        val swell = 1f + 0.18f * scoreKick * scoreBump
        g.textScaled(g.big, shownScore.toInt().toString(), Gfx.W - 14f, top - 8f + 3f * scoreBump, swell, g.mix(Pal.TEXT, if (milestone > 0f) Pal.GOLD else scoreTint, max(warm, milestone)), 1f, Align.right)
        // Every ten thousand points the score gives off a short sparkle: a ring and a few glints.
        val passed = shownScore.toInt() / MILESTONE
        if (passed > lastMilestone) milestone = 1f
        lastMilestone = passed
        if (milestone > 0f) {
            milestone = max(0f, milestone - frameDt * 1.25f)
            val k = 1f - milestone
            val cx = Gfx.W - 14f - g.width(g.big, shownScore.toInt().toString()) / 2f
            val cy = top - 22f
            g.glow(cx, cy, 70f, Pal.GOLD, 0.5f * milestone)
            g.ring(cx, cy, 14f + 70f * k, 2.5f, Pal.GOLD, milestone, add = true)
            for (j in 0 until 8) {
                val ang = j * 45f + 22.5f + 30f * k
                val r = 18f + 64f * k
                val gx = cx + MathUtils.cosDeg(ang) * r
                val gy = min(cy + MathUtils.sinDeg(ang) * r * 0.6f, top - 3f)
                g.star(gx, gy, 6f * milestone + 2f, 2.4f * milestone + 1f, 4, ang * 2f, Pal.GOLD, milestone)
            }
        }
        // Second row, from the right: the combo and its clock; in the daily also its cap, which grows
        // with the level (lit up gold for a moment when it does), and today's best beside it.
        val daily = w.run.mode == GameMode.DAILY
        if (w.maxCombo > lastCap && lastCap > 0) capUp = CAP_UP_TIME
        lastCap = w.maxCombo
        capUp = max(0f, capUp - frameDt)
        val lit = capUp / CAP_UP_TIME
        var right = Gfx.W - 14f
        val rowY = FIELD_H + 22f
        if (daily) {
            val cap = if (w.combo > 1) "/${w.maxCombo}" else "CAP x${w.maxCombo}"
            g.textScaled(g.small, cap, right, rowY, 1f + 0.35f * lit * lit, g.mix(Pal.DIM, Pal.GOLD, min(1f, lit * 3f)), 1f, Align.right)
            right -= g.width(g.small, cap) + (if (w.combo > 1) 2f else 12f)
        }
        if (w.combo > 1) {
            val t = (w.comboTimer / w.comboWindow).coerceIn(0f, 1f)
            val c = comboColor(w.combo)
            val label = "COMBO x${w.combo}"
            g.text(g.small, label, right, rowY, c, 1f, Align.right)
            right -= g.width(g.small, label) + 12f
            g.rect(Gfx.W - 14f - 90f * t, FIELD_H + 5f, 90f * t, 3f, c)
        }
        if (paceBest > 0) {
            val beating = w.run.score > paceBest
            val long = if (beating) "NEW BEST TODAY" else "BEST TODAY $paceBest"
            val short = if (beating) "NEW BEST" else "BEST $paceBest"
            val text = if (right - g.width(g.tiny, long) > tagsEnd + 16f) long else short
            if (right - g.width(g.tiny, text) > tagsEnd + 16f) g.text(g.tiny, text, right, FIELD_H + 18f, if (beating) Pal.GOLD else Pal.DIM, 1f, Align.right)
        }

        // The three action buttons, down one edge of the field: top, middle, bottom. They double as
        // touch buttons, and sit on the side away from the joystick pad.
        val bx0 = buttonX(buttonsLeft)
        if (w.run.mode.pockets) {
            for (i in 0 until Item.POCKETS) pocket(bx0, BUTTON_Y[i], w.run.pockets[i], if (keyHints) "${i + 1}" else "")
        } else if (!w.run.mode.arcade) {
            if (w.loadout.overdrive) {
                val on = w.overdrive > 0f
                val fill = if (on) w.overdrive / w.overdriveTime else 1f - (w.player.boostCd / w.overdriveCooldown).coerceIn(0f, 1f)
                dial(bx0, BUTTON_Y[0], fill, on, if (keyHints) "SPACE" else "", PowerArt.color(Item.OVERDRIVE)) { x, y, s, a ->
                    powerArt.item(Item.OVERDRIVE, x, y, s, time, a)
                }
            }
            if (w.loadout.nova) {
                val charge = w.player.novaCharge.toFloat() / World.NOVA_COST
                dial(bx0, BUTTON_Y[1], charge, false, if (keyHints) "E" else "", Pal.GOLD) { x, y, s, a -> powerArt.nova(x, y, s, time, a) }
            }
        }

        // Shards from eaten stars, homing in on the quota counter.
        var i = shards.size - 1
        while (i >= 0) {
            val s = shards[i]
            s.age += frameDt
            val tx = qx
            val ty = top - 20f
            val dx = tx - s.x
            val dy = ty - s.y
            val d = hypot(dx, dy)
            if (d < 14f || s.age > 1.4f) {
                shards.removeAt(i)
                hudPulse = 1f
            } else {
                // Drift outwards first, then get pulled in harder and harder.
                val pull = 600f + 5000f * s.age
                s.vx += dx / d * pull * frameDt; s.vy += dy / d * pull * frameDt
                val damp = 1f - 3.5f * frameDt
                s.vx *= damp; s.vy *= damp
                s.x += s.vx * frameDt; s.y += s.vy * frameDt
                g.glow(s.x, s.y, 12f, s.color, 0.7f)
                g.circle(s.x, s.y, 2.5f, Pal.WHITE, 0.9f)
            }
            i--
        }
    }

    /** One pocket: the item in it, or an empty ring. */
    private fun pocket(x: Float, y: Float, item: Item?, hint: String) {
        g.circle(x, y, DIAL_R, Pal.PANEL, 0.55f)
        if (item == null) {
            g.ring(x, y, DIAL_R, 2f, Pal.LINE, 0.5f)
            if (hint.isNotEmpty()) g.text(g.tiny, hint, x, y + 5f, Pal.DIM, 0.4f, Align.center)
            return
        }
        val c = PowerArt.color(item)
        g.ring(x, y, DIAL_R, 3.5f, c, 0.75f + 0.25f * MathUtils.sin(time * 5f))
        powerArt.item(item, x, y + 2f, 13f, time, 1f)
        if (hint.isNotEmpty()) g.text(g.tiny, hint, x + DIAL_R - 4f, y - DIAL_R + 12f, Pal.DIM, 0.8f, Align.center)
    }

    /** Arcade mode: what you are carrying, bottom left. Timed ones wear a ring that drains. */
    private fun kit(a: Arcade) {
        // Clear of the action buttons, if those are on this side.
        var x = if (buttonsLeft) 106f else 30f
        val y = 30f
        for (k in PowerUp.values()) {
            if (!a.active(k)) continue
            val c = PowerArt.color(k)
            g.circle(x, y, 17f, Pal.PANEL, 0.6f)
            if (a.twoLevels(k)) {
                // Level 1 is a steady ring with one pip; level 2 adds a second pip and a draining ring.
                val lv = a.level(k)
                val left = a.left(k)
                val fading = lv == 2 && left < 3f && MathUtils.sin(time * 14f) < 0f
                g.ring(x, y, 17f, 2f, c, 0.6f)
                if (lv == 2) g.ring(x, y, 17f, 3.5f, if (k == PowerUp.SHIELD) Pal.WHITE else c, if (fading) 0.35f else 0.95f, 90f, -360f * (left / a.clock(k)).coerceIn(0f, 1f))
                powerArt.icon(k, x, y + 2f, 7f, time, 1f)
                for (i in 0 until lv) g.rect(x - lv * 3f + i * 6f + 0.5f, y - 13f, 4f, 3f, c)
            } else if (k.timed) {
                val left = a.left(k)
                // Flicker for the last few seconds, so the end never comes as a surprise.
                val fading = left < 4f && MathUtils.sin(time * 14f) < 0f
                g.ring(x, y, 17f, 2f, Pal.LINE, 0.8f)
                g.ring(x, y, 17f, 3.5f, c, if (fading) 0.35f else 0.95f, 90f, -360f * (left / k.seconds).coerceIn(0f, 1f))
                powerArt.icon(k, x, y, 8f, time, if (fading) 0.45f else 1f)
            } else {
                g.ring(x, y, 17f, 2f, c, 0.6f)
                powerArt.icon(k, x, y + 2f, 7f, time, 1f)
                // One pip per stack.
                val n = a.stacks(k)
                for (i in 0 until n) g.rect(x - n * 3f + i * 6f + 0.5f, y - 13f, 4f, 3f, c)
            }
            x += 42f
        }
    }

    /**
     * A campaign action button: a picture in a ring that fills as it charges, the same look as a
     * pocket. The picture is dim while it charges, bright when it is ready, and throbs while it runs.
     */
    private fun dial(x: Float, y: Float, fill: Float, running: Boolean, hint: String, c: Color, picture: (Float, Float, Float, Float) -> Unit) {
        val ready = fill >= 1f
        g.circle(x, y, DIAL_R, Pal.PANEL, 0.55f)
        g.ring(x, y, DIAL_R, 3f, Pal.LINE, 0.8f)
        g.ring(x, y, DIAL_R, 4f, c, if (ready) 0.7f + 0.3f * MathUtils.sin(time * 6f) else 0.5f, 90f, -360f * fill)
        val a = if (running) 0.75f + 0.25f * MathUtils.sin(time * 14f) else if (ready) 1f else 0.4f
        picture(x, y + 2f, if (running) 14f else 13f, a)
        if (hint.isNotEmpty()) g.text(g.tiny, hint, x + DIAL_R - 4f, y - DIAL_R + 12f, Pal.DIM, 0.8f, Align.center)
    }

    companion object {
        /** Pixels per tile on the virtual canvas. */
        const val T = 32f

        /** The most banners at once, and how far apart they sit. */
        private const val MAX_POPS = 3
        private const val POP_LINE = 34f

        const val VIEW_COLS = LevelSpec.FIELD_W
        const val VIEW_ROWS = LevelSpec.FIELD_H
        const val FIELD_W = 960f
        const val FIELD_H = 480f
        const val DIAL_R = 30f

        /** The three action buttons: top, middle and bottom of the field. */
        val BUTTON_Y = floatArrayOf(404f, 240f, 76f)

        /** They hug the right-hand edge, unless the joystick pad is over there. */
        fun buttonX(left: Boolean): Float = if (left) 44f else Gfx.W - 44f
        const val BOSS_SCALE = 3.4f
        private const val SPECKS = 110
        private const val STREAK_TIME = 0.4f
        private const val ARRIVE_TIME = 0.55f
        private const val NEBULAE = 6
        private const val MAX_PARTICLES = 700
        private val FOG_LIGHT = Color.valueOf("3a55a8")
        private val FLARE_LIGHT = Color.valueOf("a8843a")
        private val BOSS_SKY = Color.valueOf("8c1f2a")
        private val SKIES = arrayOf(
            Color.valueOf("3b2a9c"), Color.valueOf("1d4fb8"), Color.valueOf("0f7f86"), Color.valueOf("8a2a86"), Color.valueOf("23339c"),
        )
        val PARTY = arrayOf(Pal.GOLD, Pal.CYAN, Pal.PINK, Pal.GREEN, Pal.ORANGE, Pal.PURPLE)

        fun starColor(t: StarType): Color = when (t) {
            StarType.COMMON -> Pal.STAR
            StarType.GOLD -> Pal.GOLD
            StarType.PULSAR -> Pal.PINK
            StarType.COMET -> Pal.CYAN
            StarType.NOVA -> Pal.ORANGE
        }

        /** Seconds a star's points take to fly up to the score, and the most in the air at once. */
        private const val FLY_TIME = 0.55f
        private const val MAX_FLYERS = 24

        /** The score gives off a sparkle each time it passes a multiple of this. */
        private const val MILESTONE = 10_000

        /** Seconds the daily's combo cap stays lit up after it grows. */
        private const val CAP_UP_TIME = 2.5f

        /** What the o flashes through while it is invincible. */
        private val INVINCIBLE = arrayOf(Pal.WHITE, Pal.GOLD, Pal.PINK, Pal.CYAN)

        /** The player (and the HUD) warm up from cyan through gold to pink as the combo climbs. */
        fun comboColor(combo: Int): Color = when {
            combo >= 7 -> Pal.PINK
            combo >= 5 -> Pal.ORANGE
            combo >= 3 -> Pal.GOLD
            else -> Pal.CYAN
        }

        fun enemyColor(t: EnemyType): Color = when (t) {
            Eater -> Pal.RED
            Stalker -> Pal.ORANGE
            Bouncer -> Pal.PURPLE
            Zoomer -> Pal.GREEN
            Warper -> Pal.VENOM
            Hive -> Pal.PINK
            Mite -> Pal.PINK
            Devourer -> Pal.RED
            Leviathan -> Pal.ORANGE
            Warden -> Pal.VENOM
            else -> Pal.RED
        }
    }
}
