package io.github.allwise.stareater.gfx

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.MathUtils
import com.badlogic.gdx.utils.Align
import io.github.allwise.stareater.meta.Cosmetic
import io.github.allwise.stareater.meta.Look
import io.github.allwise.stareater.meta.Slot

/**
 * Draws the o in whatever it is wearing (see [Cosmetic]): the level, the shop's cards and its
 * preview all come through here. Trails are [TrailArt]'s.
 *
 * Every symbol fills about the same space as the plain o, so none of them lies about its size.
 */
class PlayerArt(private val g: Gfx) {
    private val tmp = Color()

    /** One colour to stand for the whole skin: for bursts, and anything else that cannot shimmer. */
    fun solid(look: Look): Color = when (look[Slot.COLOUR]) {
        Cosmetic.ICE -> ICE
        Cosmetic.AMETHYST -> AMETHYST
        Cosmetic.PHOSPHOR -> PHOSPHOR
        Cosmetic.ROSE -> ROSE
        Cosmetic.MINT, Cosmetic.AURORA -> MINT
        Cosmetic.PEACH -> PEACH
        Cosmetic.CHROME -> CHROME
        Cosmetic.GILDED -> GILT
        else -> Pal.PLAYER
    }

    private fun shimmers(c: Cosmetic): Boolean = c == Cosmetic.SUPERNOVA || c == Cosmetic.CHROME || c == Cosmetic.AURORA || c == Cosmetic.GILDED

    /** The skin's colour at an angle round the body: the shimmering ones run round it. Good until the next call. */
    private fun colour(look: Look, deg: Float, time: Float): Color = when (look[Slot.COLOUR]) {
        Cosmetic.SUPERNOVA -> tmp.fromHsv((((deg + time * 160f) % 360f) + 360f) % 360f, 0.5f, 1f).also { it.a = 1f }
        Cosmetic.CHROME -> tmp.set(STEEL).lerp(Color.WHITE, glint(deg * 2f, time * 200f))
        Cosmetic.GILDED -> tmp.set(GILT).lerp(Color.WHITE, glint(deg, time * 240f))
        Cosmetic.AURORA -> tmp.set(MINT).lerp(AMETHYST, 0.5f + 0.5f * MathUtils.sinDeg(deg + time * 90f))
        else -> solid(look)
    }

    /** A narrow highlight sweeping round, 0 to 1. */
    private fun glint(deg: Float, at: Float): Float {
        val c = (0.5f + 0.5f * MathUtils.cosDeg(deg - at))
        return c * c * c
    }

    /** The o, hat and all. [scale] 1 is its size in the game; [dirX], [dirY] is the way it is facing. */
    fun draw(look: Look, x: Float, y: Float, scale: Float, time: Float, a: Float = 1f, dirX: Float = 1f, dirY: Float = 0f) {
        body(look, x, y, scale, time, a, dirX, dirY)
        hat(look[Slot.HAT], x, y, scale, time, a)
    }

    /** Just the symbol. [flash] is a colour that overrides the skin's own (being invincible does that). */
    fun body(look: Look, x: Float, y: Float, scale: Float, time: Float, a: Float = 1f, dirX: Float = 1f, dirY: Float = 0f, flash: Color? = null) {
        val s = scale
        val whole = flash ?: colour(look, 90f, time)
        when (look[Slot.SYMBOL]) {
            Cosmetic.SQUARE -> {
                g.rect(x - 9f * s, y - 9f * s, 18f * s, 18f * s, Pal.BG, a)
                g.frame(x - 9.5f * s, y - 9.5f * s, 19f * s, 19f * s, 4.5f * s, whole, a)
            }
            Cosmetic.QUESTION -> glyph("?", x, y, s, whole, a)
            Cosmetic.ROGUE -> glyph("@", x, y, s, whole, a)
            Cosmetic.SMILEY -> {
                g.circle(x, y, 10.75f * s, whole, a)
                val ex = x + dirX * 2.2f * s
                val ey = y + dirY * 2.2f * s
                g.circle(ex - 3.6f * s, ey + 2.6f * s, 1.8f * s, Pal.BG, a)
                g.circle(ex + 3.6f * s, ey + 2.6f * s, 1.8f * s, Pal.BG, a)
                g.ring(ex, ey - 0.6f * s, 5f * s, 1.8f * s, Pal.BG, a, 205f, 130f)
            }
            Cosmetic.HEART -> {
                g.circle(x - 4.8f * s, y + 3.4f * s, 5.7f * s, whole, a)
                g.circle(x + 4.8f * s, y + 3.4f * s, 5.7f * s, whole, a)
                g.triangle(x - 10f * s, y + 1.1f * s, x + 10f * s, y + 1.1f * s, x, y - 11f * s, whole, a)
            }
            Cosmetic.DIAMOND -> {
                diamond(x, y, 13f * s, whole, a)
                diamond(x, y, 6f * s, Pal.BG, a)
            }
            Cosmetic.SATURN -> {
                orbit(x, y, s, flash ?: Pal.GOLD, a * 0.75f, back = true)
                ringBody(look, x, y, s * 0.88f, time, a, flash)
                orbit(x, y, s, flash ?: Pal.GOLD, a, back = false)
            }
            else -> ringBody(look, x, y, s, time, a, flash)
        }
    }

    private fun ringBody(look: Look, x: Float, y: Float, s: Float, time: Float, a: Float, flash: Color?) {
        g.circle(x, y, 8.5f * s, Pal.BG, a)
        val still = flash ?: if (shimmers(look[Slot.COLOUR])) null else solid(look)
        // Cut into wedges that meet exactly: smooth at the shop's sizes, and nothing overlaps when it fades.
        val r0 = 6.25f * s
        val r1 = 10.75f * s
        for (i in 0 until WEDGES) {
            val d0 = i * 360f / WEDGES
            val d1 = d0 + 360f / WEDGES
            val c = still ?: colour(look, d0, time)
            val ax = MathUtils.cosDeg(d0)
            val ay = MathUtils.sinDeg(d0)
            val bx = MathUtils.cosDeg(d1)
            val by = MathUtils.sinDeg(d1)
            g.triangle(x + ax * r0, y + ay * r0, x + ax * r1, y + ay * r1, x + bx * r1, y + by * r1, c, a)
            g.triangle(x + ax * r0, y + ay * r0, x + bx * r1, y + by * r1, x + bx * r0, y + by * r0, c, a)
        }
    }

    private fun diamond(x: Float, y: Float, r: Float, c: Color, a: Float) {
        g.triangle(x - r, y, x + r, y, x, y + r, c, a)
        g.triangle(x - r, y, x + r, y, x, y - r, c, a)
    }

    private fun glyph(ch: String, x: Float, y: Float, s: Float, c: Color, a: Float) {
        g.textScaled(g.glyph, ch, x, y + g.glyph.capHeight / 2f, s, c, a, Align.center)
    }

    /** Half of Saturn's ring, tilted: the far half goes behind the body, the near one in front. */
    private fun orbit(x: Float, y: Float, s: Float, c: Color, a: Float, back: Boolean) {
        var px = 0f
        var py = 0f
        for (i in 0..12) {
            val t = (if (back) 0f else 180f) + i * 15f
            val u = MathUtils.cosDeg(t) * 17f * s
            val v = MathUtils.sinDeg(t) * 4.5f * s
            val nx = x + u * 0.94f - v * 0.34f
            val ny = y + u * 0.34f + v * 0.94f
            if (i > 0) g.line(px, py, nx, ny, 2.4f * s, c, a)
            px = nx; py = ny
        }
    }

    /** A hat on the head of an o centred on [x], [y]. */
    fun hat(hat: Cosmetic, x: Float, y: Float, scale: Float, time: Float, a: Float = 1f) {
        val s = scale
        // Where a brim sits.
        val b = y + 8f * s
        fun tri(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, c: Color) =
            g.triangle(x + x1 * s, b + y1 * s, x + x2 * s, b + y2 * s, x + x3 * s, b + y3 * s, c, a)
        fun box(x1: Float, y1: Float, w: Float, h: Float, c: Color) = g.rect(x + x1 * s, b + y1 * s, w * s, h * s, c, a)
        fun dot(x1: Float, y1: Float, r: Float, c: Color) = g.circle(x + x1 * s, b + y1 * s, r * s, c, a)
        fun stroke(x1: Float, y1: Float, x2: Float, y2: Float, w: Float, c: Color) =
            g.line(x + x1 * s, b + y1 * s, x + x2 * s, b + y2 * s, w * s, c, a)
        when (hat) {
            Cosmetic.PARTY_HAT -> {
                tri(-7f, 0f, 7f, 0f, 0f, 17f, Pal.PINK)
                stroke(-5f, 4.5f, 4.2f, 7f, 2f, Pal.CYAN)
                stroke(-3f, 9f, 2.4f, 11f, 2f, Pal.GOLD)
                dot(0f, 17f, 2.8f, Pal.WHITE)
            }
            Cosmetic.NISSE -> {
                // The tip flops over, and swings a little.
                val sway = MathUtils.sin(time * 3f) * 1.5f
                tri(-8f, 1f, 8f, 1f, 3f, 14f, NISSE_RED)
                tri(-1f, 9f, 6f, 6f, 11f + sway, 9f, NISSE_RED)
                stroke(-8.5f, 1f, 8.5f, 1f, 4.5f, Pal.WHITE)
                dot(11.5f + sway, 8f, 3f, Pal.WHITE)
            }
            Cosmetic.BUNNY -> for (side in SIDES) {
                val tip = side * (6f + MathUtils.sin(time * 2.5f) * 0.8f)
                stroke(side * 3.5f, 1f, tip, 14f, 6f, Pal.WHITE)
                dot(tip, 14f, 3f, Pal.WHITE)
                stroke(side * 3.8f, 3f, tip, 13f, 2.4f, Pal.PINK)
            }
            Cosmetic.RUSS -> {
                box(-8f, 2f, 16f, 4f, NISSE_RED)
                tri(-8f, 6f, 8f, 6f, -11f, 11f, NISSE_RED)
                tri(8f, 6f, 11f, 11f, -11f, 11f, NISSE_RED)
                box(-9f, 0f, 20f, 2.8f, FELT)
                val sway = MathUtils.sin(time * 3f) * 1.5f
                stroke(0f, 11f, -12f + sway, 4f, 1.4f, Pal.WHITE)
                dot(-12f + sway, 3f, 2.4f, Pal.WHITE)
            }
            Cosmetic.FLOWERS -> {
                for (i in 0 until 6) stroke(-9f + i * 3f, LEAF[i], -6f + i * 3f, LEAF[i + 1], 3f, STALK)
                for (i in 0..4) {
                    val fx = -8.4f + i * 4.2f
                    val fy = 2f + 2.2f * (1f - (i - 2) * (i - 2) / 4f)
                    dot(fx, fy, 3.2f, if (i % 2 == 0) Pal.WHITE else Pal.PINK)
                    dot(fx, fy, 1.3f, Pal.GOLD)
                }
            }
            Cosmetic.WITCH -> {
                tri(-7.5f, 1f, 7.5f, 1f, 2f, 13f, HEX)
                tri(-2.6f, 9f, 4.4f, 9f, 8f, 17f, HEX)
                box(-6.8f, 2.4f, 13.4f, 2.8f, Pal.ORANGE)
                box(-13f, 0f, 26f, 2.6f, HEX)
            }
            Cosmetic.HORNS -> for (side in SIDES) {
                tri(side * 3f, 1f, side * 9f, -2f, side * 10f, 6f, NISSE_RED)
                tri(side * 5.5f, 3f, side * 10f, 3f, side * 8f, 13f, NISSE_RED)
            }
            Cosmetic.LAUREL -> for (side in SIDES) for (i in 0 until 5) {
                // Leaves in pairs up each side, open at the top.
                val deg = 90f + side * (28f + i * 24f)
                val lx = MathUtils.cosDeg(deg) * 13f
                val ly = MathUtils.sinDeg(deg) * 13f - 8f
                val lean = deg - side * 60f
                stroke(lx, ly, lx + MathUtils.cosDeg(lean) * 6f, ly + MathUtils.sinDeg(lean) * 6f, 3f, Pal.GOLD)
                stroke(lx, ly, lx - side * MathUtils.sinDeg(deg) * -5f, ly - side * MathUtils.cosDeg(deg) * 5f, 2.4f, GILT)
            }
            Cosmetic.ANTENNAE -> {
                val w = MathUtils.sin(time * 7f) * 1.2f
                stroke(-3f, 0f, -7f + w, 11f, 1.8f, Pal.DIM)
                stroke(3f, 0f, 7f + w, 11f, 1.8f, Pal.DIM)
                dot(-7f + w, 12f, 2.8f, Pal.GREEN)
                dot(7f + w, 12f, 2.8f, Pal.GREEN)
            }
            Cosmetic.TOP_HAT -> {
                box(-6.5f, 1f, 13f, 14f, FELT)
                box(-6.5f, 3f, 13f, 3f, Pal.RED)
                box(-10.5f, 0f, 21f, 2.6f, FELT)
            }
            Cosmetic.VIKING -> {
                for (side in SIDES) {
                    stroke(side * 7f, 3f, side * 12f, 5f, 4f, BONE)
                    tri(side * 10.5f, 3.5f, side * 14f, 5.5f, side * 13f, 14f, BONE)
                }
                // A dome, cut off flat by the rim.
                for (i in 0 until 8) {
                    val d0 = i * 22.5f
                    val d1 = d0 + 22.5f
                    tri(0f, 0f, MathUtils.cosDeg(d0) * 8.5f, MathUtils.sinDeg(d0) * 8.5f, MathUtils.cosDeg(d1) * 8.5f, MathUtils.sinDeg(d1) * 8.5f, STEEL)
                }
                box(-1.4f, 0f, 2.8f, 8.5f, Pal.GOLD)
                box(-9.5f, -1f, 19f, 3f, Pal.GOLD)
            }
            Cosmetic.CROWN -> {
                box(-8f, 0f, 16f, 5f, Pal.GOLD)
                tri(-8f, 4f, -2.6f, 4f, -8f, 13f, Pal.GOLD)
                tri(-4.5f, 4f, 4.5f, 4f, 0f, 14.5f, Pal.GOLD)
                tri(2.6f, 4f, 8f, 4f, 8f, 13f, Pal.GOLD)
                dot(0f, 2.6f, 1.7f, Pal.RED)
                dot(-5f, 2.6f, 1.3f, Pal.CYAN)
                dot(5f, 2.6f, 1.3f, Pal.CYAN)
                // A jewel's wink every couple of seconds.
                val wink = 1f - ((time % 2.2f) / 0.4f)
                if (wink > 0f) g.star(x - 8f * s, b + 13f * s, 6f * s * wink, 1.4f * s * wink, 4, 90f, Pal.WHITE, a)
            }
            Cosmetic.HALO -> {
                val bob = MathUtils.sin(time * 2.4f) * 1.2f
                g.glow(x, b + (9f + bob) * s, 15f * s, Pal.STAR, 0.5f * a)
                var px = 9f
                var py = 9f + bob
                for (i in 1..16) {
                    val nx = MathUtils.cosDeg(i * 22.5f) * 9f
                    val ny = 9f + bob + MathUtils.sinDeg(i * 22.5f) * 2.8f
                    stroke(px, py, nx, ny, 2.2f, Pal.STAR)
                    px = nx; py = ny
                }
            }
            Cosmetic.PROPELLER -> {
                for (i in 0 until 6) {
                    val d0 = i * 30f
                    val d1 = d0 + 30f
                    tri(0f, 0f, MathUtils.cosDeg(d0) * 8f, MathUtils.sinDeg(d0) * 7.5f, MathUtils.cosDeg(d1) * 8f, MathUtils.sinDeg(d1) * 7.5f, if (i % 2 == 0) Pal.CYAN else Pal.GOLD)
                }
                stroke(0f, 7f, 0f, 11f, 1.8f, Pal.DIM)
                // The blade seen from the side: it narrows and widens as it turns.
                val w = 2f + 8f * kotlin.math.abs(MathUtils.sin(time * 9f))
                stroke(-w, 11.5f, w, 11.5f, 2.4f, Pal.RED)
            }
            Cosmetic.GRADUATE -> {
                box(-5.5f, 0f, 11f, 5f, FELT)
                tri(-12f, 7f, 12f, 7f, 0f, 12f, FELT_HI)
                tri(-12f, 7f, 12f, 7f, 0f, 2f, FELT_HI)
                stroke(0f, 7f, 9f, 5.5f, 1.4f, Pal.GOLD)
                stroke(9f, 5.5f, 9f + MathUtils.sin(time * 3f), -1f, 1.4f, Pal.GOLD)
                dot(9f + MathUtils.sin(time * 3f), -1.5f, 1.8f, Pal.GOLD)
            }
            else -> {}
        }
    }

    companion object {
        private val SIDES = intArrayOf(-1, 1)
        private val LEAF = floatArrayOf(1.5f, 3f, 4f, 4.3f, 4f, 3f, 1.5f)
        private val STALK = Color.valueOf("4fae5b")
        private val HEX = Color.valueOf("7a5bb8")
        private const val WEDGES = 32
        val ICE: Color = Color.valueOf("7fc4ff")
        val AMETHYST: Color = Color.valueOf("c79bff")
        private val PHOSPHOR = Color.valueOf("8dffa0")
        private val ROSE = Color.valueOf("ffabc8")
        private val MINT = Color.valueOf("8ff5d2")
        private val PEACH = Color.valueOf("ffc9a3")
        private val STEEL = Color.valueOf("7f8ca8")
        private val CHROME = Color.valueOf("c4cfe2")
        private val GILT = Color.valueOf("e8b03a")
        private val NISSE_RED = Color.valueOf("e0303f")
        private val BONE = Color.valueOf("f3ead2")

        /** Black felt would vanish against space: this is as dark as a hat can go and still be seen. */
        private val FELT = Color.valueOf("4a5688")
        private val FELT_HI = Color.valueOf("6473ad")
    }
}
