package io.github.allwise.stareater.gfx

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.MathUtils
import io.github.allwise.stareater.meta.Cosmetic
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min

/**
 * The celebrations: what goes off round the o when a level is cleared, or when it is eaten.
 *
 * Each is a pure function of its age, so there is nothing to keep track of and the shop can loop one.
 * They reach about 240 canvas pixels at [scale][draw] 1. Nothing flashes: it all moves smoothly.
 */
class PartyArt(private val g: Gfx) {
    private val tmp = Color()

    /** Draws [kind] centred on [x], [y], [age] seconds in. Nothing after [LENGTH]. */
    fun draw(kind: Cosmetic, x: Float, y: Float, age: Float, scale: Float = 1f) {
        if (kind.plain || age < 0f || age >= LENGTH) return
        val fade = min(1f, (LENGTH - age) / 0.5f)
        when (kind) {
            Cosmetic.CONFETTI -> confetti(x, y, age, scale, fade)
            Cosmetic.BALLOONS -> balloons(x, y, age, scale)
            Cosmetic.DISCO -> disco(x, y, age, scale, fade)
            Cosmetic.BIG_BANG -> bigBang(x, y, age, scale, fade)
            else -> {}
        }
    }

    /** The same "random" number, 0 to 1, for the same piece every frame. */
    private fun chance(i: Int, k: Int): Float {
        val v = kotlin.math.sin(i * 12.9898 + k * 78.233) * 43758.5453
        return (v - kotlin.math.floor(v)).toFloat()
    }

    private fun confetti(x: Float, y: Float, age: Float, s: Float, fade: Float) {
        for (i in 0 until 80) {
            val ang = chance(i, 0) * 360f
            val out = (70f + 170f * chance(i, 1)) * (1f - exp(-4f * age))
            val px = x + (MathUtils.cosDeg(ang) * out + MathUtils.sin(age * 5f + i) * 7f) * s
            val py = y + (MathUtils.sinDeg(ang) * out - 45f * age * age) * s
            // A bit of paper tumbling: it turns in the plane, and narrows as it turns away.
            val turn = chance(i, 2) * 360f + age * 200f
            val dx = MathUtils.cosDeg(turn) * 4.5f * s
            val dy = MathUtils.sinDeg(turn) * 4.5f * s
            val wide = (1.5f + 4f * abs(MathUtils.sin(age * 8f + i * 2f))) * s
            g.line(px - dx, py - dy, px + dx, py + dy, wide, WorldRenderer.PARTY[i % WorldRenderer.PARTY.size], fade)
        }
    }

    private fun balloons(x: Float, y: Float, age: Float, s: Float) {
        for (i in 0 until 9) {
            val pop = LENGTH - 0.75f + 0.55f * chance(i, 3)
            val spread = (i - 4) * 46f * (1f - exp(-3f * age))
            val px = x + (spread + MathUtils.sin(age * 3f + i * 1.7f) * 6f) * s
            val py = y + (-20f + (90f + 45f * chance(i, 4)) * age) * s
            val c = WorldRenderer.PARTY[i % WorldRenderer.PARTY.size]
            if (age < pop) {
                val r = 14f * min(1f, age * 5f) * s
                g.line(px, py - r, px + MathUtils.sin(age * 4f + i) * 4f * s, py - r - 22f * s, 1.3f * s, Pal.DIM, 0.8f)
                g.triangle(px - 3.5f * s, py - r - 3f * s, px + 3.5f * s, py - r - 3f * s, px, py - r + 2f * s, c)
                g.circle(px, py, r, c)
                g.circle(px - r * 0.35f, py + r * 0.35f, r * 0.2f, Pal.WHITE, 0.8f)
            } else {
                val t = (age - pop) / 0.2f
                if (t < 1f) g.star(px, py, (14f + 14f * t) * s, 8f * s * (1f - t), 9, i * 20f, c, 1f - t)
            }
        }
    }

    private fun disco(x: Float, y: Float, age: Float, s: Float, fade: Float) {
        val on = min(1f, age * 4f) * fade
        // The ball hangs over the o; its beams sweep slowly round.
        val by = y + (150f - 80f * min(1f, age * 2.5f)) * s
        for (i in 0 until 10) {
            val a0 = i * 36f + age * 40f
            val len = 230f * s
            g.triangle(x, by, x + MathUtils.cosDeg(a0) * len, by + MathUtils.sinDeg(a0) * len, x + MathUtils.cosDeg(a0 + 15f) * len, by + MathUtils.sinDeg(a0 + 15f) * len, WorldRenderer.PARTY[i % WorldRenderer.PARTY.size], 0.2f * on)
        }
        for (i in 0 until 26) {
            val a = chance(i, 5) * 360f - age * 55f
            val r = (60f + 165f * chance(i, 6)) * s
            g.circle(x + MathUtils.cosDeg(a) * r, by + MathUtils.sinDeg(a) * r * 0.8f, 5f * s, WorldRenderer.PARTY[i % WorldRenderer.PARTY.size], 0.7f * on, add = true)
        }
        g.line(x, by, x, by + 170f * s, 1.5f * s, Pal.DIM, on)
        g.circle(x, by, 21f * s, BALL, on)
        for (row in -2..2) {
            val half = kotlin.math.sqrt(1f - (row / 2.7f) * (row / 2.7f)) * 19f
            for (k in 0 until 5) {
                // Mirrors ride round the ball, bunching up towards its edges.
                val u = MathUtils.sinDeg(((k * 36f + age * 60f + row * 12f) % 180f) - 90f)
                g.rect(x + (u * half - 2.5f) * s, by + (row * 7f - 2.5f) * s, 5f * s, 5f * s, if ((k + row + 10) % 3 == 0) Pal.WHITE else Pal.CYAN, on * (1f - 0.6f * abs(u)))
            }
        }
    }

    private fun bigBang(x: Float, y: Float, age: Float, s: Float, fade: Float) {
        if (age < DRAW_IN) {
            // Everything is pulled in first.
            val t = age / DRAW_IN
            for (i in 0 until 40) {
                val r = (90f + 130f * chance(i, 7)) * (1f - t) * s
                val a = chance(i, 8) * 360f + t * 120f
                g.circle(x + MathUtils.cosDeg(a) * r, y + MathUtils.sinDeg(a) * r, 2.5f * s, hue(i * 9f), t, add = true)
            }
            g.glow(x, y, (20f + 40f * t) * s, Pal.WHITE, t)
            return
        }
        val t = (age - DRAW_IN) / (LENGTH - DRAW_IN)
        val out = 1f - (1f - t) * (1f - t) * (1f - t)
        g.glow(x, y, 230f * out * s, Pal.PURPLE, 0.7f * fade)
        g.glow(x, y, 130f * s * (1f - t), Pal.WHITE, 1f - t)
        for (k in 0..2) g.ring(x, y, (235f - k * 45f) * out * s, (5f - k) * (1f - t) * s + 1f, if (k == 1) Pal.GOLD else Pal.CYAN, 0.8f * (1f - t), add = true)
        // Two arms of a new galaxy, winding out.
        for (i in 0 until 110) {
            val r = 230f * chance(i, 9) * out
            val a = (i % 2) * 180f + r * 1.1f + t * 90f + (chance(i, 10) - 0.5f) * 38f
            g.circle(x + MathUtils.cosDeg(a) * r * s, y + MathUtils.sinDeg(a) * r * s, (1.4f + 2.4f * chance(i, 11)) * s, hue(r * 1.5f), fade, add = true)
        }
    }

    private fun hue(deg: Float): Color = tmp.fromHsv(deg % 360f, 0.55f, 1f).also { it.a = 1f }

    companion object {
        /** Seconds from start to finish: the moment between a level ending and the next screen. */
        const val LENGTH = 1.6f
        private const val DRAW_IN = 0.3f
        private val BALL = Color.valueOf("5c6a94")
    }
}
