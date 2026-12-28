package io.github.allwise.stareater

import io.github.allwise.stareater.input.Controls
import io.github.allwise.stareater.sim.Dir
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tilt steering, fed with made-up accelerometer readings. The sensor reports, in the device's own
 * axes, which way "away from the ground" is - so a phone lying flat reads (0, 0, 9.8).
 */
class InputTest {
    private val g = 9.81f

    /**
     * A phone held in landscape (display rotation 90: its top edge is to the player's left), leaned
     * back by [pitch] degrees from flat and with its right-hand side dropped by [roll] degrees.
     * In that hold the device's +x points up the screen and its +y points to screen-left.
     */
    private fun feed(c: Controls, pitch: Float, roll: Float, frames: Int = 40, rotation: Int = 90, sensitivity: Float = 1f) {
        val p = Math.toRadians(pitch.toDouble())
        val r = Math.toRadians(roll.toDouble())
        val up = (sin(p) * cos(r)).toFloat() * g
        val left = sin(r).toFloat() * g
        val z = (cos(p) * cos(r)).toFloat() * g
        repeat(frames) {
            when (rotation) {
                90 -> c.tilt(up, left, z, 90, sensitivity, 1f / 60f)
                270 -> c.tilt(-up, -left, z, 270, sensitivity, 1f / 60f)
                else -> c.tilt(-left, up, z, 0, sensitivity, 1f / 60f)
            }
            c.update(1f / 60f)
        }
    }

    @Test
    fun howeverItIsHeldAtTheStartIsLevel() {
        for (hold in listOf(0f, 35f, 60f)) {
            val c = Controls()
            feed(c, hold, 0f)
            assertEquals(0f, c.state.moveX, 0.001f, "held at $hold")
            assertEquals(0f, c.state.moveY, 0.001f, "held at $hold")
        }
    }

    @Test
    fun leaningSteersTheWayYouLean() {
        val c = Controls()
        feed(c, 40f, 0f)
        feed(c, 40f, 20f)
        assertTrue(c.state.moveX > 0.9f, "right side down should fly right, got ${c.state.moveX}")
        assertEquals(0f, c.state.moveY, 0.05f)
        feed(c, 40f, -20f)
        assertTrue(c.state.moveX < -0.9f, "left side down should fly left, got ${c.state.moveX}")
        // Tipping the top edge away from you (flatter) is up; pulling it towards you is down.
        feed(c, 20f, 0f)
        assertTrue(c.state.moveY > 0.9f, "top edge away should fly up, got ${c.state.moveY}")
        feed(c, 60f, 0f)
        assertTrue(c.state.moveY < -0.9f, "top edge towards you should fly down, got ${c.state.moveY}")
    }

    @Test
    fun theSameLeanWorksWhicheverWayUpThePhoneIs() {
        for (rotation in listOf(0, 90, 270)) {
            val c = Controls()
            feed(c, 40f, 0f, rotation = rotation)
            feed(c, 25f, 15f, rotation = rotation)
            assertTrue(c.state.moveX > 0.5f && c.state.moveY > 0.5f, "rotation $rotation: got ${c.state.moveX}, ${c.state.moveY}")
        }
    }

    @Test
    fun aSmallWobbleIsIgnoredAndSensitivityScalesTheRest() {
        val still = Controls()
        feed(still, 40f, 0f)
        feed(still, 41f, 1.5f)
        assertEquals(0f, still.state.moveX, 0.001f)
        assertEquals(0f, still.state.moveY, 0.001f)

        val gentle = Controls()
        feed(gentle, 40f, 0f, sensitivity = 0.65f)
        feed(gentle, 40f, 9f, sensitivity = 0.65f)
        val twitchy = Controls()
        feed(twitchy, 40f, 0f, sensitivity = 1.6f)
        feed(twitchy, 40f, 9f, sensitivity = 1.6f)
        assertTrue(twitchy.state.moveX > gentle.state.moveX + 0.3f, "${twitchy.state.moveX} vs ${gentle.state.moveX}")
    }

    @Test
    fun aFirmLeanHoldsADirectionForTheClassicMode() {
        val c = Controls()
        feed(c, 40f, 0f)
        assertEquals(null, c.state.held)
        c.state.clearEdges()
        feed(c, 40f, 20f, frames = 30)
        assertEquals(Dir.RIGHT, c.state.held)
        assertEquals(listOf(Dir.RIGHT), c.state.taps.toList(), "one lean, one fresh step - not one per frame")
        // Recentring (a pause, a new level) forgets the lean until it has a new idea of level.
        c.recentre()
        feed(c, 40f, 20f, frames = 5)
        assertEquals(0f, c.state.moveX, 0.001f)
    }

    /** While tilt steers, a thumb on the glass presses buttons and nothing else: no stick, no step. */
    @Test
    fun withTiltOnTouchIsForTheButtonsOnly() {
        val c = Controls()
        c.playerX = 480f; c.playerY = 240f
        c.slotOn[0] = true
        feed(c, 30f, 0f)
        assertTrue(c.tilting)
        // A drag in the middle of the field: no stick appears and no step is taken.
        c.state.clearEdges()
        c.touchDown(200f, 200f, 0)
        c.touchDragged(300f, 200f, 0)
        c.touchUp(300f, 200f, 0)
        assertEquals(false, c.stickOn)
        assertTrue(c.state.taps.isEmpty(), "no step from a tap while tilting")
        // The top action button still works.
        c.touchDown(io.github.allwise.stareater.gfx.WorldRenderer.buttonX(false), io.github.allwise.stareater.gfx.WorldRenderer.BUTTON_Y[0], 1)
        assertTrue(c.state.slots[0])

        // Tilt off again: the stick is back.
        c.noTilt()
        c.touchDown(200f, 200f, 0)
        c.touchDragged(300f, 200f, 0)
        assertTrue(c.stickOn)
    }

    /** The vibration patterns: played out pulse by pulse, the big ones winning over the small. */
    @Test
    fun hapticsPlayPatternsAndKeepTheBigOnesBig() {
        val out = ArrayList<Pair<Int, Int>>()
        val h = io.github.allwise.stareater.input.Haptics { ms, s -> out += ms to s }
        h.play(io.github.allwise.stareater.input.Buzz.CRASH)
        assertEquals(1, out.size, "the first pulse goes straight away")
        // A star eaten in the moment you die does not cut the crash short.
        h.play(io.github.allwise.stareater.input.Buzz.STAR)
        assertEquals(1, out.size)
        repeat(30) { h.update(1f / 60f) }
        assertEquals(2, out.size, "the crash's second pulse follows after its rest")
        assertTrue(out[0].first > out[1].first && out[0].second > out[1].second)

        // A burst of star taps is thinned out rather than run together.
        out.clear()
        repeat(10) {
            h.play(io.github.allwise.stareater.input.Buzz.STAR)
            h.update(1f / 60f)
        }
        assertTrue(out.size in 2..4, "ten stars in a sixth of a second should be a few taps, got ${out.size}")

        // Every feel is short and within what the motor can take.
        for (b in io.github.allwise.stareater.input.Buzz.values()) {
            val total = b.pattern.sumOf { it.ms + it.restMs }
            assertTrue(total <= 600, "$b runs $total ms")
            for (p in b.pattern) assertTrue(p.strength in 1..255 && p.ms in 1..200, "$b")
        }
    }

    @Test
    fun aStickWhoseFingerIsNeverReportedLiftedDoesNotStick() {
        val c = Controls()
        c.touchDown(300f, 200f, 1)
        c.touchDragged(360f, 200f, 1)
        c.update(0.016f)
        assertTrue(c.state.moveX > 0.9f)
        // The system takes the touch over: the ship stops steering, and it was not a tap.
        c.state.clearEdges()
        c.letGo()
        c.update(0.016f)
        assertEquals(0f, c.state.moveX)
        assertTrue(c.state.taps.isEmpty())
        // The next finger down steers again, whichever it is...
        c.touchDown(300f, 200f, 0)
        c.touchDragged(240f, 200f, 0)
        c.update(0.016f)
        assertTrue(c.state.moveX < -0.9f)
        // ...and so does the same one coming down again with its lift lost.
        c.touchDown(500f, 200f, 0)
        c.touchDragged(560f, 200f, 0)
        c.update(0.016f)
        assertTrue(c.state.moveX > 0.9f)
    }
}
