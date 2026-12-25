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
            assertEquals(listOf(Board.of(m)), Board.forRun(run, today = "QWERTY"))
        }
        assertEquals(listOf(Board.DAILY), Board.forRun(SeedKey.dailyRun()))
        // A daily begun before the day turned would land on the new day's board under the old course: it is kept home.
        val yesterday = SeedKey.newRun(SeedKey.daily(SeedKey.today() - 1), GameMode.DAILY)
        assertEquals(emptyList(), Board.forRun(yesterday))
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
        val full = tagFor(30, true, true, SeedKey.dailyNow(), "kim", "no")
        assertEquals("L30.M.P.iKIM.cNO.${SeedKey.dailyNow()}", full)
        assertTrue(full.all { it.isLetterOrDigit() || it in "-._~" } && full.length <= 64)
        assertTrue(full.endsWith(SeedKey.dailyNow()), "the seed stays last, where 0.4 looks for it")
        assertEquals("L3", tagFor(3, false, false, "", "!!", "NOR"), "nothing that is not three letters or two")
    }

    @Test
    fun tagsReadBackWhatTheySay() {
        val t = ScoreTag.parse("L30.M.P.iKIM.cNO.ABCDEF")
        assertEquals(30, t.level); assertTrue(t.mastered); assertTrue(t.pure)
        assertEquals("KIM", t.initials); assertEquals("NO", t.country); assertEquals("ABCDEF", t.seed)
        // The 0.4 tags, with no initials or country.
        val old = ScoreTag.parse("L12.ABCDEF")
        assertEquals(12, old.level); assertEquals("ABCDEF", old.seed); assertEquals("", old.initials); assertEquals("", old.country)
        // A seed key can look like a level.
        val odd = ScoreTag.parse("L4.L23456")
        assertEquals(4, odd.level); assertEquals("L23456", odd.seed)
        assertEquals("", ScoreTag.parse(null).seed)
        assertEquals(0, ScoreTag.parse("junk.?!").level)
    }

    @Test
    fun worldRowsShowTheInitialsAndTheName() {
        fun row(player: String, initials: String) = WorldRow(1, player, 10, ScoreTag(initials = initials))
        assertEquals("KIM (Allwise)", row("Allwise", "KIM").label())
        assertEquals("Allwise", row("Allwise", "").label())
        assertEquals("KIM", row("kim", "KIM").label())
        assertEquals("ORB (orbit_the_great.)", row("orbit_the_great_and_long", "ORB").label())
        assertEquals("ZOE (Zo)", row("Zo\u00eb", "ZOE").label(), "the font has ASCII only")
        assertTrue(row("x".repeat(40), "ABC").label().length <= 22)
    }

    @Test
    fun aSeededWorldListKeepsItsOwnSeedAndCountsAfresh() {
        val raw = listOf(
            RawScore(1, "A", 900, "L9.iAAA.ABCDEF", false),
            RawScore(2, "B", 800, "L9.iBBB.ZZZZZZ", false),
            RawScore(3, "C", 700, "L9.iCCC.ABCDEF", false),
            RawScore(4, "D", 600, "L9.iDDD.ZZZZZZ", false),
            RawScore(5, "E", 500, "L9.iEEE.ABCDEF", false),
        )
        val top = worldTop(raw, null, "ABCDEF", total = 5)
        assertEquals(listOf("A", "C", "E"), top.rows.map { it.player })
        assertEquals(listOf(1, 2, 3), top.rows.map { it.rank }, "numbered afresh, no gaps")
        assertEquals(3, top.total, "the count leaves out the other seeds")
        // Without a seed, the service's own places stand.
        assertEquals(listOf(1, 2, 3, 4, 5), worldTop(raw, null, null).rows.map { it.rank })
        // Your own score below the page: its place less the other seeds' scores above it.
        val own = RawScore(40, "ME", 100, "L2.iKIM.ABCDEF", true)
        val withMe = worldTop(raw, own, "ABCDEF", limit = 3)
        assertEquals(3, withMe.rows.size)
        assertEquals(38, withMe.mine!!.rank)
        assertEquals("ME", withMe.rows.last().player)
        // On another seed it is not shown.
        assertEquals(null, worldTop(raw, RawScore(40, "ME", 100, "L2.QQQQQQ", true), "ABCDEF").mine)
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
        assertTrue(got!!.rows.all { it.tag.seed == "ABCDEF" }, "the pretend board's stray seed is filtered out")
        assertEquals(got!!.rows.indices.map { it + 1 }, got!!.rows.map { it.rank })
        Games.None.loadTop(Board.DAILY, null) { got = it }
        assertTrue(got!!.rows.isEmpty() && got!!.error != null, "no service, no board, and it says so")
    }

    @Test
    fun aFailedRefreshKeepsTheListThatIsUp() {
        val good = WorldTop(emptyList())
        val bad = WorldTop(emptyList(), "NO CONNECTION")
        val newer = WorldTop(emptyList(), total = 5)
        assertTrue(good.orBetter(bad) === good)
        assertTrue(good.orBetter(newer) === newer)
        assertTrue(bad.orBetter(good) === good)
        assertTrue(bad.orBetter(WorldTop(emptyList(), "SIGN IN")).error == "SIGN IN")
    }
}
