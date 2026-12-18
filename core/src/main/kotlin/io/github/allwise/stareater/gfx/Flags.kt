package io.github.allwise.stareater.gfx

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.utils.Align

/** Paints a flag into a box: left, bottom, width, height. */
private typealias Painter = (Gfx, Float, Float, Float, Float) -> Unit

/**
 * Small flags for the world lists, drawn in code like everything else (the font has no emoji, and
 * the game has no pictures). A country without one here gets its two letters in a little box.
 * They are simplified on purpose: at 24 by 16 pixels a coat of arms is a smudge anyway.
 */
class Flags(private val g: Gfx) {

    /** Draws the flag for [code] with its bottom-left corner at [x], [y]. */
    fun draw(code: String, x: Float, y: Float, w: Float = W, h: Float = H) {
        val f = FLAGS[code]
        if (f == null) {
            if (code.length != 2) return
            g.frame(x, y, w, h, 1f, Pal.LINE)
            g.text(g.tiny, code, x + w / 2f, y + h - 3f, Pal.DIM, 1f, Align.center)
            return
        }
        f(g, x, y, w, h)
        g.frame(x, y, w, h, 1f, Pal.BG, 0.6f)
    }

    companion object {
        const val W = 24f
        const val H = 16f

        private fun c(hex: String): Color = Color.valueOf(hex)
        private val RED = c("d52b1e")
        private val WHITE = c("ffffff")
        private val BLUE = c("00247d")
        private val YELLOW = c("fecc00")
        private val GREEN = c("009246")
        private val BLACK = c("000000")
        private val ORANGE = c("ff8200")
        private val SKY = c("74acdf")
        private val GOLD = c("ffce00")

        /** Three stripes side by side. */
        private fun vertical(a: Color, b: Color, c: Color): Painter = { g, x, y, w, h ->
            g.rect(x, y, w / 3f, h, a); g.rect(x + w / 3f, y, w / 3f, h, b); g.rect(x + 2f * w / 3f, y, w - 2f * w / 3f, h, c)
        }

        /** Stripes stacked from the top down, equal unless [weights] says otherwise. */
        private fun horizontal(vararg colors: Color, weights: FloatArray? = null): Painter = { g, x, y, w, h ->
            val ws = weights ?: FloatArray(colors.size) { 1f }
            val sum = ws.sum()
            var top = y + h
            for ((i, col) in colors.withIndex()) {
                val sh = h * ws[i] / sum
                g.rect(x, top - sh, w, sh, col)
                top -= sh
            }
        }

        /** A Nordic cross, set towards the hoist, with an optional cross inside it. */
        private fun nordic(field: Color, cross: Color, inner: Color? = null): Painter = { g, x, y, w, h ->
            g.rect(x, y, w, h, field)
            val cx = x + w * 0.36f
            val t = h * 0.26f
            g.rect(cx - t / 2f, y, t, h, cross); g.rect(x, y + h / 2f - t / 2f, w, t, cross)
            if (inner != null) {
                val i = t * 0.5f
                g.rect(cx - i / 2f, y, i, h, inner); g.rect(x, y + h / 2f - i / 2f, w, i, inner)
            }
        }

        private fun union(g: Gfx, x: Float, y: Float, w: Float, h: Float) {
            g.rect(x, y, w, h, BLUE)
            g.line(x, y, x + w, y + h, h * 0.2f, WHITE); g.line(x, y + h, x + w, y, h * 0.2f, WHITE)
            g.line(x, y, x + w, y + h, h * 0.08f, RED); g.line(x, y + h, x + w, y, h * 0.08f, RED)
            g.rect(x + w / 2f - h * 0.17f, y, h * 0.34f, h, WHITE); g.rect(x, y + h / 2f - h * 0.17f, w, h * 0.34f, WHITE)
            g.rect(x + w / 2f - h * 0.1f, y, h * 0.2f, h, RED); g.rect(x, y + h / 2f - h * 0.1f, w, h * 0.2f, RED)
        }

        private val FLAGS: Map<String, Painter> = mapOf(
            "NO" to nordic(c("ba0c2f"), WHITE, c("00205b")),
            "SE" to nordic(c("006aa7"), c("fecc00")),
            "DK" to nordic(c("c8102e"), WHITE),
            "FI" to nordic(WHITE, c("002f6c")),
            "IS" to nordic(c("02529c"), WHITE, c("dc1e35")),
            "FO" to nordic(WHITE, c("0065bd"), c("ef303e")),
            "FR" to vertical(c("0055a4"), WHITE, c("ef4135")),
            "IT" to vertical(GREEN, WHITE, c("ce2b37")),
            "IE" to vertical(c("169b62"), WHITE, ORANGE),
            "BE" to vertical(BLACK, c("fdda24"), c("ef3340")),
            "RO" to vertical(c("002b7f"), c("fcd116"), c("ce1126")),
            "MX" to vertical(c("006847"), WHITE, c("ce1126")),
            "NG" to vertical(c("008751"), WHITE, c("008751")),
            "PE" to vertical(c("d91023"), WHITE, c("d91023")),
            "DE" to horizontal(BLACK, c("dd0000"), GOLD),
            "NL" to horizontal(c("ae1c28"), WHITE, c("21468b")),
            "RU" to horizontal(WHITE, c("0039a6"), c("d52b1e")),
            "AT" to horizontal(c("ed2939"), WHITE, c("ed2939")),
            "HU" to horizontal(c("ce2939"), WHITE, c("477050")),
            "BG" to horizontal(WHITE, c("00966e"), c("d62612")),
            "LT" to horizontal(c("fdb913"), c("006a44"), c("c1272d")),
            "LV" to horizontal(c("9e3039"), WHITE, c("9e3039"), weights = floatArrayOf(2f, 1f, 2f)),
            "EE" to horizontal(c("0072ce"), BLACK, WHITE),
            "LU" to horizontal(c("ed2939"), WHITE, c("00a1de")),
            "ES" to horizontal(c("aa151b"), c("f1bf00"), c("aa151b"), weights = floatArrayOf(1f, 2f, 1f)),
            "CO" to horizontal(c("fcd116"), c("003893"), c("ce1126"), weights = floatArrayOf(2f, 1f, 1f)),
            "AR" to horizontal(SKY, WHITE, SKY),
            "PL" to horizontal(WHITE, c("dc143c")),
            "UA" to horizontal(c("0057b7"), c("ffd700")),
            "ID" to horizontal(c("ce1126"), WHITE),
            "IN" to { g, x, y, w, h ->
                horizontal(c("ff9933"), WHITE, c("138808"))(g, x, y, w, h)
                g.circle(x + w / 2f, y + h / 2f, h * 0.13f, c("000080"))
            },
            "JP" to { g, x, y, w, h -> g.rect(x, y, w, h, WHITE); g.circle(x + w / 2f, y + h / 2f, h * 0.3f, c("bc002d")) },
            "KR" to { g, x, y, w, h ->
                g.rect(x, y, w, h, WHITE)
                g.circle(x + w / 2f, y + h / 2f, h * 0.27f, c("cd2e3a"))
                g.rect(x + w / 2f - h * 0.27f, y + h / 2f - h * 0.27f, h * 0.54f, h * 0.27f, c("0047a0"))
            },
            "CN" to { g, x, y, w, h -> g.rect(x, y, w, h, c("de2910")); g.star(x + w * 0.22f, y + h * 0.7f, h * 0.2f, h * 0.08f, 5, 90f, GOLD) },
            "VN" to { g, x, y, w, h -> g.rect(x, y, w, h, c("da251d")); g.star(x + w / 2f, y + h / 2f, h * 0.3f, h * 0.12f, 5, 90f, GOLD) },
            "TR" to { g, x, y, w, h ->
                g.rect(x, y, w, h, c("e30a17"))
                g.circle(x + w * 0.38f, y + h / 2f, h * 0.27f, WHITE)
                g.circle(x + w * 0.43f, y + h / 2f, h * 0.22f, c("e30a17"))
                g.star(x + w * 0.62f, y + h / 2f, h * 0.13f, h * 0.05f, 5, 90f, WHITE)
            },
            "CH" to { g, x, y, w, h ->
                g.rect(x, y, w, h, c("da291c"))
                g.rect(x + w / 2f - h * 0.1f, y + h * 0.2f, h * 0.2f, h * 0.6f, WHITE)
                g.rect(x + w / 2f - h * 0.3f, y + h / 2f - h * 0.1f, h * 0.6f, h * 0.2f, WHITE)
            },
            "GB" to { g, x, y, w, h -> union(g, x, y, w, h) },
            "US" to { g, x, y, w, h ->
                for (i in 0 until 7) g.rect(x, y + h - (i + 1) * h / 7f, w, h / 7f, if (i % 2 == 0) c("b22234") else WHITE)
                g.rect(x, y + h - h * 4f / 7f, w * 0.42f, h * 4f / 7f, c("3c3b6e"))
            },
            "CA" to { g, x, y, w, h ->
                g.rect(x, y, w, h, WHITE)
                g.rect(x, y, w / 4f, h, c("d80621")); g.rect(x + w * 0.75f, y, w / 4f, h, c("d80621"))
                g.star(x + w / 2f, y + h / 2f, h * 0.28f, h * 0.12f, 5, 90f, c("d80621"))
            },
            "AU" to { g, x, y, w, h ->
                g.rect(x, y, w, h, c("012169")); union(g, x, y + h / 2f, w / 2f, h / 2f)
                g.star(x + w * 0.25f, y + h * 0.25f, h * 0.12f, h * 0.05f, 7, 90f, WHITE)
                g.star(x + w * 0.75f, y + h * 0.5f, h * 0.08f, h * 0.035f, 7, 90f, WHITE)
            },
            "NZ" to { g, x, y, w, h ->
                g.rect(x, y, w, h, c("012169")); union(g, x, y + h / 2f, w / 2f, h / 2f)
                g.star(x + w * 0.75f, y + h * 0.6f, h * 0.09f, h * 0.04f, 5, 90f, c("c8102e"))
                g.star(x + w * 0.68f, y + h * 0.3f, h * 0.09f, h * 0.04f, 5, 90f, c("c8102e"))
            },
            "BR" to { g, x, y, w, h ->
                g.rect(x, y, w, h, c("009c3b"))
                g.triangle(x + w * 0.1f, y + h / 2f, x + w / 2f, y + h * 0.88f, x + w * 0.9f, y + h / 2f, c("ffdf00"))
                g.triangle(x + w * 0.1f, y + h / 2f, x + w / 2f, y + h * 0.12f, x + w * 0.9f, y + h / 2f, c("ffdf00"))
                g.circle(x + w / 2f, y + h / 2f, h * 0.22f, c("002776"))
            },
            "PT" to { g, x, y, w, h ->
                g.rect(x, y, w * 0.4f, h, c("046a38")); g.rect(x + w * 0.4f, y, w * 0.6f, h, c("da291c"))
                g.circle(x + w * 0.4f, y + h / 2f, h * 0.22f, GOLD)
            },
            "GR" to { g, x, y, w, h ->
                for (i in 0 until 9) g.rect(x, y + h - (i + 1) * h / 9f, w, h / 9f, if (i % 2 == 0) c("0d5eaf") else WHITE)
                val s = h * 5f / 9f
                g.rect(x, y + h - s, s, s, c("0d5eaf"))
                g.rect(x + s / 2f - h / 18f, y + h - s, h / 9f, s, WHITE); g.rect(x, y + h - s / 2f - h / 18f, s, h / 9f, WHITE)
            },
            "CZ" to { g, x, y, w, h ->
                horizontal(WHITE, c("d7141a"))(g, x, y, w, h)
                g.triangle(x, y, x, y + h, x + w / 2f, y + h / 2f, c("11457e"))
            },
        )
    }
}
