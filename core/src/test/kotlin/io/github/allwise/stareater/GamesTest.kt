package io.github.allwise.stareater

import io.github.allwise.stareater.meta.SeedKey
import io.github.allwise.stareater.sim.GameMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GamesTest {
    @Test
    fun everyModeHasItsOwnBoard() {
        val boards = GameMode.values().map { Board.of(it) }
        assertEquals(GameMode.values().size, boards.toSet().size)
        assertEquals(Board.values().toSet(), boards.toSet(), "no more boards than modes")
    }

    @Test
    fun aRunGoesOnItsModesBoardAndNowhereElse() {
        for (m in GameMode.values()) {
            val run = SeedKey.newRun("QWERTY", m)
            assertEquals(listOf(Board.of(m)), Board.forRun(run))
        }
        assertEquals(listOf(Board.DAILY), Board.forRun(SeedKey.dailyRun()))
        // Today's seed played as a campaign run is just a campaign run.
        assertEquals(listOf(Board.CAMPAIGN), Board.forRun(SeedKey.newRun(SeedKey.dailyNow())))
    }

    @Test
    fun tagsAreUrlSafe() {
        assertEquals("L12", tagFor(12, false, false, ""))
        assertEquals("L30.M.ABCDEF", tagFor(30, true, false, "ABCDEF"))
        assertEquals("L7.P.ABCDEF", tagFor(7, false, true, "ABCDEF"))
        assertTrue(tagFor(30, true, true, SeedKey.dailyNow()).all { it.isLetterOrDigit() || it in "-._~" })
        assertTrue(tagFor(30, true, true, SeedKey.dailyNow()).length <= 64)
    }

    @Test
    fun theDesktopHasNoWorldBoards() {
        assertFalse(Games.None.available)
        val pretend = PretendGames()
        pretend.submit(Board.FLOW, 100, "L3")
        assertEquals(listOf(Triple(Board.FLOW, 100, "L3")), pretend.sent)
    }

    @Test
    fun theWorldTopComesBackThroughTheService() {
        var got: WorldTop? = null
        PretendGames().loadTop(Board.DAILY, "ABCDEF") { got = it }
        assertTrue(got!!.rows.isNotEmpty() && got!!.error == null)
        Games.None.loadTop(Board.DAILY, null) { got = it }
        assertTrue(got!!.rows.isEmpty() && got!!.error != null, "no service, no board, and it says so")
    }
}
