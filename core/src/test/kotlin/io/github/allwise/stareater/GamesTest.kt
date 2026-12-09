package io.github.allwise.stareater

import io.github.allwise.stareater.meta.SeedKey
import io.github.allwise.stareater.sim.GameMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GamesTest {
    private val today = "ABCDEF"

    @Test
    fun everyModeHasItsOwnBoard() {
        val boards = GameMode.values().map { Board.of(it) }
        assertEquals(GameMode.values().size, boards.toSet().size)
        assertFalse(Board.DAILY in boards, "the daily board belongs to no mode")
    }

    @Test
    fun aRunGoesOnItsModesBoard() {
        for (m in GameMode.values()) {
            val run = SeedKey.newRun("QWERTY", m)
            assertEquals(listOf(Board.of(m)), Board.forRun(run, today))
        }
    }

    @Test
    fun theDailyRunGoesOnTheDailyBoardAsWell() {
        assertEquals(listOf(Board.CAMPAIGN, Board.DAILY), Board.forRun(SeedKey.newRun(today), today))
        // Today's seed from a checkpoint is not the daily run (that always starts at level 1).
        assertEquals(listOf(Board.CAMPAIGN), Board.forRun(SeedKey.newRun(today, level = 11), today))
        // The other modes have no daily.
        assertEquals(listOf(Board.MATRIX), Board.forRun(SeedKey.newRun(today, GameMode.MATRIX), today))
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
}
