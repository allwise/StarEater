package io.github.allwise.stareater.gfx

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.MathUtils
import io.github.allwise.stareater.meta.Cosmetic
import kotlin.math.hypot
import kotlin.random.Random

/**
 * What a worn trail leaves behind. Works in tiles, and is handed the way to turn those into canvas
 * pixels, so the shop can run one round a panel as easily as a level can across a wrapped field.
 */
class TrailArt(private val g: Gfx) {
    private class Mote(var x: Float, var y: Float, val vx: Float, val vy: Float, var life: Float, val maxLife: Float, val size: Float, val spin: Float)

    /** A place the o has been. [cut] when it jumped to get there (a wrap), so nothing joins it to the one before. */
    private class Spot(val x: Float, val y: Float, val cut: Boolean) {
        var age = 0f
    }

    private val motes = ArrayList<Mote>()
    private val path = ArrayList<Spot>()
    private val rnd = Random(11)
    private val tmp = Color()
    private var lastX = 0f
    private var lastY = 0f
    private var primed = false
    private var owed = 0f

    fun clear() {
        motes.clear()
        path.clear()
        primed = false
        owed = 0f
    }

    /** Moves everything on by [dt]. With [laying], the o is at [x], [y] and leaving a trail. */
    fun update(trail: Cosmetic, x: Float, y: Float, dt: Float, laying: Boolean) {
        for (i in motes.indices.reversed()) {
            val m = motes[i]
            m.life -= dt
            if (m.life <= 0f) motes.removeAt(i) else { m.x += m.vx * dt; m.y += m.vy * dt }
        }
        for (s in path) s.age += dt
        while (path.isNotEmpty() && path[0].age > PATH_LIFE) path.removeAt(0)
        if (!laying || trail.plain) {
            primed = false
            return
        }
        val moved = hypot(x - lastX, y - lastY)
        val cut = !primed || moved > JUMP
        if (!cut && moved < STEP) return
        lastX = x
        lastY = y
        primed = true
        when (trail) {
            Cosmetic.COMET, Cosmetic.RAINBOW, Cosmetic.SLIPSTREAM, Cosmetic.HOT_STREAK -> path += Spot(x, y, cut)
            else -> if (!cut) {
                owed = (owed + moved * MOTES_PER_TILE).coerceAtMost(4f)
                while (owed >= 1f) {
                    owed -= 1f
                    if (motes.size < MAX_MOTES) mote(trail, x, y)
                }
            }
        }
    }

    private fun mote(trail: Cosmetic, x: Float, y: Float) {
        val life = (if (trail == Cosmetic.BUBBLES) 0.9f else 0.65f) * (0.6f + 0.6f * rnd.nextFloat())
        val rise = if (trail == Cosmetic.STARDUST) -0.5f else 0.5f
        motes += Mote(
            x + (rnd.nextFloat() - 0.5f) * 0.5f, y + (rnd.nextFloat() - 0.5f) * 0.5f,
            (rnd.nextFloat() - 0.5f) * 0.9f, (rnd.nextFloat() - 0.5f) * 0.6f + rise,
            life, life, 0.6f + 0.6f * rnd.nextFloat(), rnd.nextFloat() * 360f,
        )
    }

    /** Draws it, with [sx] and [sy] turning tiles into canvas pixels. */
    fun draw(trail: Cosmetic, time: Float, sx: (Float) -> Float, sy: (Float) -> Float) {
        for (m in motes) {
            val x = sx(m.x)
            val y = sy(m.y)
            val t = m.life / m.maxLife
            when (trail) {
                Cosmetic.STARDUST -> {
                    // Four thin points, winking: nothing like a star worth eating.
                    val wink = 0.55f + 0.45f * MathUtils.sin(time * 14f + m.spin)
                    g.star(x, y, 5.5f * m.size * (0.4f + 0.6f * t), 1.2f, 4, 90f, if (m.spin < 180f) Pal.TEXT else Pal.STAR, t * wink)
                }
                Cosmetic.EMBERS -> g.circle(x, y, 3.8f * m.size * t + 0.6f, tmp.set(Pal.RED).lerp(Pal.GOLD, t), t * 0.9f, add = true)
                Cosmetic.BUBBLES -> {
                    val r = 2.5f + 4.5f * m.size * (1f - t)
                    g.ring(x, y, r, 1.3f, PlayerArt.ICE, 0.8f * t)
                    g.circle(x - r * 0.35f, y + r * 0.35f, 0.9f, Pal.WHITE, 0.8f * t)
                }
                else -> {}
            }
        }
        for (i in 1 until path.size) {
            val s = path[i]
            if (s.cut) continue
            val x0 = sx(path[i - 1].x)
            val y0 = sy(path[i - 1].y)
            val x1 = sx(s.x)
            val y1 = sy(s.y)
            val len = hypot(x1 - x0, y1 - y0)
            // The two ends came out on opposite sides of the picture: the seam runs between them.
            if (len < 0.01f || len > JUMP * WorldRenderer.T) continue
            val t = 1f - s.age / PATH_LIFE
            // Across the way it was going, for the ones made of several lines.
            val ux = -(y1 - y0) / len
            val uy = (x1 - x0) / len
            when (trail) {
                Cosmetic.COMET -> {
                    g.line(x0, y0, x1, y1, 15f * t, Pal.CYAN, 0.3f * t)
                    val shine = 0.6f + 0.4f * MathUtils.sin(time * 12f - i * 0.7f)
                    g.line(x0, y0, x1, y1, 6f * t, Pal.WHITE, 0.75f * t * shine)
                }
                Cosmetic.HOT_STREAK -> {
                    // The combo's own colours, gold at the o cooling through orange to pink.
                    val c = if (t > 0.5f) tmp.set(Pal.ORANGE).lerp(Pal.GOLD, t * 2f - 1f) else tmp.set(Pal.PINK).lerp(Pal.ORANGE, t * 2f)
                    g.line(x0, y0, x1, y1, (9f + 3f * MathUtils.sin(time * 16f - i * 0.8f)) * t, c, 0.35f + 0.55f * t)
                }
                Cosmetic.RAINBOW -> for (k in RAINBOW.indices) {
                    val o = (k - (RAINBOW.size - 1) / 2f) * 3f
                    g.line(x0 + ux * o, y0 + uy * o, x1 + ux * o, y1 + uy * o, 3f, RAINBOW[k], 0.75f * t)
                }
                Cosmetic.SLIPSTREAM -> for (side in SIDES) {
                    val o0 = side * (8f + 3f * MathUtils.sin(time * 9f - (i - 1) * 0.5f))
                    val o1 = side * (8f + 3f * MathUtils.sin(time * 9f - i * 0.5f))
                    g.line(x0 + ux * o0, y0 + uy * o0, x1 + ux * o1, y1 + uy * o1, 2f, Pal.CYAN, 0.85f * t)
                }
                else -> {}
            }
        }
    }

    private companion object {
        /** Seconds a ribbon lasts, tiles between its points, and the hop that counts as a jump. */
        const val PATH_LIFE = 0.5f
        const val STEP = 0.12f
        const val JUMP = 2f
        const val MOTES_PER_TILE = 3.5f
        const val MAX_MOTES = 90
        val SIDES = intArrayOf(-1, 1)
        val RAINBOW = arrayOf(Pal.PURPLE, Pal.CYAN, Pal.GREEN, Pal.GOLD, Pal.RED)
    }
}
