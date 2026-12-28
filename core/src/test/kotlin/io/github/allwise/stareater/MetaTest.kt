package io.github.allwise.stareater

import io.github.allwise.stareater.meta.Cosmetic
import io.github.allwise.stareater.meta.Day
import io.github.allwise.stareater.meta.Feat
import io.github.allwise.stareater.meta.MemoryStore
import io.github.allwise.stareater.meta.Profile
import io.github.allwise.stareater.meta.Season
import io.github.allwise.stareater.meta.SeedKey
import io.github.allwise.stareater.sim.LevelGen
import io.github.allwise.stareater.meta.Skill
import io.github.allwise.stareater.meta.Slot
import io.github.allwise.stareater.sim.GameMode
import io.github.allwise.stareater.sim.RunState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MetaTest {
    @Test
    fun skillsNeedDustAndPrerequisites() {
        val p = Profile(MemoryStore())
        assertFalse(p.buy(Skill.AEGIS_1), "cannot buy with no stardust")
        p.grantDust(10_000)
        assertFalse(p.buy(Skill.AEGIS_2), "needs AEGIS I first")
        assertTrue(p.buy(Skill.AEGIS_1))
        assertTrue(p.buy(Skill.AEGIS_2))
        assertFalse(p.buy(Skill.AEGIS_2), "cannot buy twice")
        assertEquals(10_000 - Skill.AEGIS_1.cost - Skill.AEGIS_2.cost, p.stardust)
        assertEquals(2, p.loadout().shields)
    }

    @Test
    fun everySkillIsReachableAndBuyingAllMeansMastered() {
        val p = Profile(MemoryStore())
        p.grantDust(Skill.totalCost)
        var progress = true
        while (progress) {
            progress = false
            for (s in Skill.values()) if (p.buy(s)) progress = true
        }
        assertTrue(p.mastered)
        assertEquals(0, p.stardust)
        val l = p.loadout()
        assertTrue(l.overdrive && l.overdriveBonus > 0f && l.overdriveCdMul < 1f && l.nova && l.echo && l.secondWind && l.shieldRegen)
        assertEquals(3.8f, l.magnet)
        assertEquals(1.24f, l.speed, 0.001f)
    }

    @Test
    fun profileSurvivesAReload() {
        val store = MemoryStore()
        val a = Profile(store)
        a.grantDust(500)
        a.buy(Skill.THRUST_1)
        a.finishRun(dust = 42, level = 7)
        a.addScore("KIM", 1200, 7, mastered = false, nowMs = 1L)
        a.addScore("BOT", 900, 5, mastered = true, nowMs = 2L)
        a.addScore("ZED", 3000, 9, mastered = true, nowMs = 3L)

        val b = Profile(store)
        assertEquals(500 - Skill.THRUST_1.cost + 42, b.stardust)
        assertEquals(setOf(Skill.THRUST_1), b.owned)
        assertEquals(7, b.bestLevel)
        assertEquals(1, b.totalRuns)
        assertEquals("ZED", b.initials)
        assertEquals(listOf("ZED", "KIM", "BOT"), b.topScores().map { it.name })
        assertEquals(listOf("ZED", "BOT"), b.topScores(masteredOnly = true).map { it.name })
        assertEquals(2, b.rankFor(2000))
        assertEquals(0, b.rankFor(0))
    }

    @Test
    fun seedKeysAreReadableAndStable() {
        repeat(200) {
            val key = SeedKey.random(kotlin.random.Random(it))
            assertTrue(SeedKey.isValid(key), key)
            assertEquals(key, SeedKey.normalise(key.lowercase()))
        }
        assertEquals("ABCDEF", SeedKey.normalise("abc-def"))
        assertEquals("LQLQAB", SeedKey.normalise("1 0 I O a b"), "look-alikes map onto real symbols")
        assertEquals(null, SeedKey.normalise("ABC"))
        assertEquals("ABC-DEF", SeedKey.pretty("ABCDEF"))
        assertEquals(SeedKey.daily(20_000), SeedKey.daily(20_000))
        assertTrue(SeedKey.daily(20_000) != SeedKey.daily(20_001))
    }

    /** The whole point of a key: the same key always deals the same run. */
    @Test
    fun sameKeySameRun() {
        fun deal(key: String): List<String> {
            val run = SeedKey.newRun(key)
            return (1..25).map { n ->
                run.level = n
                val spec = LevelGen.forRun(run)
                run.prevMove = spec.move
                "${spec.move} ${spec.modifiers} ${spec.roster.map { it.id }} ${spec.boss?.id}"
            }
        }
        assertEquals(deal("STAR22"), deal("STAR22"))
        assertTrue(deal("STAR22") != deal("STAR23"))
    }

    @Test
    fun seedBoardsOnlyShowTheirOwnSeed() {
        val p = Profile(MemoryStore())
        p.addScore("AAA", 500, 3, false, 1L, "STAR22")
        p.addScore("BBB", 900, 5, true, 2L, "STAR22")
        p.addScore("CCC", 9000, 9, false, 3L, "MQQN99")
        assertEquals(listOf("BBB", "AAA"), p.seedScores("STAR22").map { it.name })
        assertEquals(2, p.seedRankFor("STAR22", 700))
        assertEquals(1, p.seedRankFor("NEWKEY", 1))
        val reloaded = Profile(p.let { MemoryStore() }.also { store -> p.copyInto(store) })
        assertEquals(listOf("BBB", "AAA"), reloaded.seedScores("STAR22").map { it.name })
    }

    @Test
    fun everyModeHasABoardOfItsOwn() {
        val p = Profile(MemoryStore())
        p.addScore("AAA", 5000, 8, false, 1L, "STAR22")
        p.addScore("MAT", 9000, 9, false, 2L, "STAR22", GameMode.MATRIX, pure = true)
        p.addScore("FLO", 7000, 9, false, 3L, "STAR22", GameMode.FLOW)
        p.addScore("END", 99000, 31, false, 4L, "", GameMode.ENDLESS)
        p.addScore("BBB", 2000, 4, true, 5L)
        assertEquals(listOf("AAA", "BBB"), p.topScores().map { it.name })
        assertEquals(listOf("BBB"), p.topScores(masteredOnly = true).map { it.name })
        assertEquals(listOf("AAA"), p.seedScores("STAR22").map { it.name }, "the seed board is the campaign's")
        assertEquals(listOf("MAT"), p.topScores(GameMode.MATRIX).map { it.name })
        assertEquals(listOf("FLO"), p.topScores(GameMode.FLOW).map { it.name })
        assertEquals(listOf("END"), p.topScores(GameMode.ENDLESS).map { it.name })
        // A score is ranked against its own mode only.
        assertEquals(1, p.rankFor(6000))
        assertEquals(2, p.rankFor(6000, GameMode.MATRIX))
        assertEquals(1, p.rankFor(9500, GameMode.MATRIX))
        assertEquals(99000, p.bestScore(GameMode.ENDLESS))
        assertEquals(0, Profile(MemoryStore()).bestScore(GameMode.FLOW))

        val reloaded = Profile(MemoryStore().also { p.copyInto(it) })
        assertEquals(listOf("MAT"), reloaded.topScores(GameMode.MATRIX).map { it.name })
        assertTrue(reloaded.topScores(GameMode.MATRIX)[0].pure, "the pure mark must survive a reload")
        assertFalse(reloaded.topScores(GameMode.FLOW)[0].pure)
        assertEquals(listOf("AAA", "BBB"), reloaded.topScores().map { it.name })

        // Scores from before the arcade was split in two are kept, on the Flow board.
        val old = MemoryStore().also { it.put("scores", "OLD|4000|6|0|1|STAR22|1\nCAM|3000|5|1|2|STAR22|0") }
        assertEquals(listOf("OLD"), Profile(old).topScores(GameMode.FLOW).map { it.name })
        assertEquals(listOf("CAM"), Profile(old).topScores().map { it.name })

        val run = SeedKey.newRun("STAR22", GameMode.MATRIX, level = 11)
        assertTrue(run.arcade != null)
        assertEquals(1, run.level, "only the campaign has checkpoints")
        assertTrue(SeedKey.newRun("STAR22").arcade == null)
    }

    @Test
    fun theModesOpenOneBossAtATime() {
        val p = Profile(MemoryStore())
        assertTrue(p.unlocked(GameMode.CAMPAIGN))
        assertFalse(p.unlocked(GameMode.MATRIX) || p.unlocked(GameMode.FLOW) || p.unlocked(GameMode.ENDLESS))
        p.beatBoss(10)
        assertTrue(p.unlocked(GameMode.MATRIX) && !p.unlocked(GameMode.FLOW))
        p.beatBoss(20)
        assertTrue(p.unlocked(GameMode.FLOW) && !p.unlocked(GameMode.ENDLESS))
        p.beatBoss(30)
        assertTrue(p.unlocked(GameMode.ENDLESS))
        assertEquals(listOf(1, 11, 21), p.startLevels(), "there is no starting after the last boss: that is the end")

        // A save from before bosses were recorded still gets what it earned: level 14 means boss 1 fell.
        val old = MemoryStore().also { it.put("bestLevel", "14") }
        assertTrue(Profile(old).unlocked(GameMode.MATRIX) && !Profile(old).unlocked(GameMode.FLOW))

        p.grantDust(100)
        assertFalse(p.spend(101))
        assertTrue(p.spend(40))
        assertEquals(60, p.stardust)
    }

    @Test
    fun settingsSurviveAReload() {
        val store = MemoryStore()
        val a = Profile(store)
        assertEquals(Profile.VOLUME_DEFAULT, a.musicVol)
        assertEquals(Profile.DEFAULT_ALIGN, a.screenAlign)
        assertEquals(-1, Profile.DEFAULT_ALIGN, "a fresh install starts with the picture on the left")
        assertFalse(a.tilt)
        a.musicVol = 3
        a.sfxVol = 99 // clamped
        a.screenAlign = -1
        a.tilt = true
        a.tiltSens = 2
        a.haptics = false
        a.save()

        val b = Profile(store)
        assertEquals(3, b.musicVol)
        assertEquals(Profile.VOLUME_MAX, b.sfxVol)
        assertEquals(-1, b.screenAlign)
        assertTrue(b.tilt)
        assertEquals(2, b.tiltSens)
        assertFalse(b.haptics)
    }

    @Test
    fun beatingABossOpensAStartOnTheNextLevel() {
        val store = MemoryStore()
        val p = Profile(store)
        assertEquals(listOf(1), p.startLevels())
        p.startLevel = 11
        assertEquals(1, p.startLevel, "cannot start past a boss that has not been beaten")

        assertEquals(0, p.beatBoss(7), "only bosses count")
        assertEquals(11, p.beatBoss(10))
        assertEquals(0, p.beatBoss(10), "the same boss does not open anything twice")
        assertEquals(21, p.beatBoss(20))
        assertEquals(listOf(1, 11, 21), p.startLevels())
        p.startLevel = 21
        p.save()

        val again = Profile(store)
        assertEquals(20, again.checkpoint)
        assertEquals(21, again.startLevel)
        val run = SeedKey.newRun("STAR22", level = again.startLevel)
        assertEquals(21, run.level)
        assertEquals(21, run.startLevel)
        assertEquals(1, SeedKey.newRun("STAR22").level)
    }

    @Test
    fun fiveSavedSeedsSurviveAReload() {
        val store = MemoryStore()
        val p = Profile(store)
        assertEquals(5, p.saved.size)
        assertTrue(p.saved.all { it == null })
        p.store(0, "STAR22")
        p.store(3, "MQQN99")
        p.store(0, "ABCDEF") // storing again replaces
        assertEquals(listOf("ABCDEF", null, null, "MQQN99", null), Profile(store).saved.toList())

        // A save written back when slots also remembered a level still loads, as just its key.
        store.put("savedLevels", "STAR22:7:,,MQQN99:14:A,,")
        assertEquals(listOf("STAR22", null, "MQQN99", null, null), Profile(store).saved.toList())
    }

    /** The daily run: always from level 1, and the profile remembers which day it was last started. */
    @Test
    fun theDailyRunStartsAtLevelOneAndIsRememberedForTheDay() {
        val p = Profile(MemoryStore())
        p.beatBoss(10)
        p.startLevel = 11
        assertEquals(11, p.startLevel)
        val noon = 20_000L * 86_400_000L + 43_200_000L
        val run = SeedKey.dailyRun(noon)
        assertEquals(1, run.level, "a daily run never starts from a checkpoint")
        assertEquals(SeedKey.dailyNow(noon), run.key)
        assertEquals(20_000L, SeedKey.today(noon))

        val today = SeedKey.today(noon)
        assertTrue(p.dailyWaiting(today))
        p.startedDaily(today)
        assertFalse(p.dailyWaiting(today))
        assertTrue(p.dailyWaiting(today + 1), "and tomorrow there is a new one")
        val reloaded = Profile(MemoryStore().also { p.copyInto(it) })
        assertFalse(reloaded.dailyWaiting(today), "it survives a reload")
        // A save from before the daily was tracked has simply never played one.
        assertTrue(Profile(MemoryStore().also { it.put("stardust", "50") }).dailyWaiting(today))
    }

    /** Screen shake is off until asked for, and remembered once it is. */
    @Test
    fun screenShakeIsOffByDefault() {
        val p = Profile(MemoryStore())
        assertFalse(p.shake)
        assertTrue(p.haptics, "vibration, on the other hand, is on")
        p.shake = true
        assertTrue(Profile(MemoryStore().also { p.copyInto(it) }).shake)
    }

    /** The demo: campaign to the first boss and Arcade Matrix. Buying lifts every limit, and is remembered. */
    @Test
    fun theDemoStopsAtTheFirstBossUntilTheFullGameIsBought() {
        val p = Profile(MemoryStore())
        p.beatBoss(10); p.beatBoss(20); p.beatBoss(30)
        // No store (desktop): no demo, everything as before.
        assertFalse(p.demo)
        assertEquals(listOf(1, 11, 21), p.startLevels())
        p.startLevel = 21

        // On a phone, not bought yet.
        p.storeSells = true
        assertTrue(p.demo)
        assertEquals(listOf(1), p.startLevels(), "no starting past the demo")
        assertEquals(1, p.startLevel, "a start level from before falls back to 1")
        assertTrue(p.unlocked(GameMode.CAMPAIGN) && p.unlocked(GameMode.MATRIX))
        assertFalse(p.unlocked(GameMode.FLOW) || p.unlocked(GameMode.ENDLESS))
        assertFalse(p.demoEndsAfter(9))
        assertTrue(p.demoEndsAfter(10))

        // Bought: everything back, the old start level included.
        p.fullGame = true
        assertFalse(p.demo)
        assertEquals(21, p.startLevel)
        assertTrue(p.unlocked(GameMode.ENDLESS))
        assertFalse(p.demoEndsAfter(10))
        val reloaded = Profile(MemoryStore().also { p.copyInto(it) })
        assertTrue(reloaded.fullGame, "the purchase is remembered for playing offline")
        // And wiping progress does not take a purchase away.
        p.reset()
        assertTrue(p.fullGame)
    }

    /** The demo's skill tree is one maw, one shield and two thrusters, and its stardust comes in slower. */
    @Test
    fun theDemoSkillTreeIsCappedAndPaysLess() {
        val p = Profile(MemoryStore())
        p.storeSells = true
        p.grantDust(10_000)
        for (s in Skill.values()) assertEquals(s in Profile.DEMO_SKILLS, p.available(s), "$s")
        assertFalse(p.buy(Skill.MAW_2) || p.buy(Skill.AEGIS_2) || p.buy(Skill.DASH), "the rest is the full game's")
        for (s in listOf(Skill.AEGIS_1, Skill.MAW_1, Skill.THRUST_1, Skill.THRUST_2)) assertTrue(p.buy(s), "$s")
        assertFalse(p.buy(Skill.AEGIS_2), "Aegis II is out even with the stardust")
        assertEquals(1, p.loadout().shields)
        assertEquals(1.24f, p.loadout().speed, 0.001f)

        assertEquals(60, p.bankable(100))

        // The full game: nothing held back, and a skill owned beforehand was only waiting.
        p.fullGame = true
        assertTrue(p.available(Skill.NOVA))
        assertEquals(100, p.bankable(100))
        assertTrue(p.buy(Skill.AEGIS_2))
        assertEquals(2, p.loadout().shields)
    }

    /** Gravity Maw comes in three steps now: II was too cheap for the full pull, which is III's. */
    @Test
    fun gravityMawClimbsInThreeSteps() {
        val reach = listOf(setOf(Skill.MAW_1), setOf(Skill.MAW_1, Skill.MAW_2), setOf(Skill.MAW_1, Skill.MAW_2, Skill.MAW_3))
            .map { Skill.loadout(it).magnet }
        assertEquals(listOf(1.8f, 2.8f, 3.8f), reach)
        assertEquals(1f, Skill.loadout(setOf(Skill.MAW_1, Skill.MAW_2, Skill.MAW_3)).magnetPower)
        assertTrue(Skill.MAW_2.cost > 120 && Skill.MAW_3.cost > Skill.MAW_2.cost)
        assertEquals(Skill.MAW_2, Skill.MAW_3.requires)
        assertEquals(Skill.MAW_3, Skill.SIEVE.requires)
    }

    @Test
    fun aSkillOwnedBeforeTheCapWaitsInTheDemo() {
        val store = MemoryStore()
        val a = Profile(store)
        a.grantDust(10_000)
        assertTrue(a.buy(Skill.MAW_1) && a.buy(Skill.MAW_2))
        val b = Profile(store)
        b.storeSells = true
        assertTrue(Skill.MAW_2 in b.owned, "never taken away")
        assertEquals(1.8f, b.loadout().magnet, "but not used while it is the demo")
        b.fullGame = true
        assertEquals(2.8f, b.loadout().magnet)
    }

    @Test
    fun gravityMawOneIsGentlerThanTwo() {
        assertTrue(Skill.loadout(setOf(Skill.MAW_1)).magnetPower < 1f)
        assertTrue(Skill.loadout(setOf(Skill.MAW_1)).magnet < 2.2f)
        val two = Skill.loadout(setOf(Skill.MAW_1, Skill.MAW_2))
        assertEquals(2.8f, two.magnet)
        assertTrue(two.magnetPower < 1f)
    }

    /** The day turns over when Play resets its daily boards: midnight Pacific, 08:00 UTC in the winter, 07:00 UTC in the summer. */
    @Test
    fun theDailySeedTurnsOverWithPlaysDailyBoards() {
        fun utc(s: String) = java.time.Instant.parse(s).toEpochMilli()
        // Winter (PST, UTC-8)
        assertEquals(SeedKey.today(utc("2026-12-10T07:59:59Z")) + 1, SeedKey.today(utc("2026-12-10T08:00:00Z")))
        // Summer (PDT, UTC-7)
        assertEquals(SeedKey.today(utc("2026-07-10T06:59:59Z")) + 1, SeedKey.today(utc("2026-07-10T07:00:00Z")))
        // The same seed all day, and a different one the next.
        assertEquals(SeedKey.dailyNow(utc("2026-12-10T08:00:00Z")), SeedKey.dailyNow(utc("2026-12-11T07:59:59Z")))
        assertTrue(SeedKey.dailyNow(utc("2026-12-11T07:59:59Z")) != SeedKey.dailyNow(utc("2026-12-11T08:00:00Z")))
        // The countdown ends exactly there.
        assertEquals(1000L, SeedKey.untilTomorrow(utc("2026-12-11T07:59:59Z")))
        assertEquals(24 * 3600_000L, SeedKey.untilTomorrow(utc("2026-12-11T08:00:00Z")))
        assertEquals(3600_000L, SeedKey.untilTomorrow(utc("2026-07-10T06:00:00Z")))
        // The day the clocks go back is 25 hours long (2026-11-01 in California).
        assertEquals(25 * 3600_000L, SeedKey.untilTomorrow(utc("2026-11-01T07:00:00Z")))
    }

    @Test
    fun countdownsAndShareLinesRead() {
        assertEquals("0:00:00", SeedKey.countdown(0))
        assertEquals("0:00:59", SeedKey.countdown(59_999))
        assertEquals("7:42:10", SeedKey.countdown((7 * 3600 + 42 * 60 + 10) * 1000L))
        assertEquals("0:00:00", SeedKey.countdown(-5))
        val line = SeedKey.shareLine(12345, 7, java.time.Instant.parse("2026-12-10T12:00:00Z").toEpochMilli())
        assertEquals("STAR EATER DAILY 10 Dec - 12345 - LEVEL 7 - allwise.dev/stareater", line)
        assertTrue(line.all { it.code < 128 }, "the font only has ASCII")
    }

    @Test
    fun theDailyIsDealtLikeEndlessAndHasNoPockets() {
        val run = SeedKey.dailyRun()
        assertEquals(GameMode.DAILY, run.mode)
        assertTrue(run.arcade != null, "everyone gets the same arcade kit")
        assertTrue(GameMode.DAILY.waves && GameMode.ENDLESS.waves && !GameMode.FLOW.waves)
        assertFalse(GameMode.DAILY.pockets)
        assertTrue(GameMode.FLOW.pockets)
        val d = LevelGen.forSeed(1234L, 1, GameMode.DAILY)
        val e = LevelGen.forSeed(1234L, 1, GameMode.ENDLESS)
        assertEquals("${d.move} ${d.modifiers} ${d.roster.map { it.id }} ${d.quota}", "${e.move} ${e.modifiers} ${e.roster.map { it.id }} ${e.quota}")
        assertEquals(null, d.boss)
    }

    /** Five tries a day in the demo, none counted in the full game; a new day starts the count again. */
    @Test
    fun dailyTriesAndTheBestOfTheDay() {
        val store = MemoryStore()
        val p = Profile(store)
        assertEquals(Int.MAX_VALUE, p.dailyTriesLeft(100), "no store, no demo, no limit")
        p.storeSells = true
        assertEquals(Profile.DEMO_DAILY_TRIES, p.dailyTriesLeft(100))
        assertTrue(GameMode.DAILY in Profile.DEMO_MODES)
        repeat(3) { p.startedDaily(100) }
        assertEquals(2, p.dailyTriesLeft(100))
        p.finishedDaily(100, 500)
        p.finishedDaily(100, 300)
        assertEquals(500, p.dailyBestToday(100))
        repeat(2) { p.startedDaily(100) }
        assertEquals(0, p.dailyTriesLeft(100))
        p.finishedDaily(99, 9999) // a run that ended after the day turned over is not today's
        assertEquals(500, p.dailyBestToday(100))

        val again = Profile(MemoryStore().also { p.copyInto(it) }).also { it.storeSells = true }
        assertEquals(0, again.dailyTriesLeft(100), "the count survives a reload")
        assertEquals(500, again.dailyBestToday(100))
        assertEquals(Profile.DEMO_DAILY_TRIES, again.dailyTriesLeft(101), "a new day, a fresh five")
        assertEquals(0, again.dailyBestToday(101))
        again.startedDaily(101)
        assertEquals(4, again.dailyTriesLeft(101))
        assertEquals(0, again.dailyBestToday(101))

        again.fullGame = true
        assertEquals(Int.MAX_VALUE, again.dailyTriesLeft(101), "buying lifts the limit")
    }

    /** The local daily list is a diary: one row a day, the best of that day's tries, newest first. */
    @Test
    fun theDailyDiaryKeepsTheBestTryOfEachDay() {
        val store = MemoryStore()
        val p = Profile(store)
        val day = 86_400_000L
        val d1 = SeedKey.daily(100)
        val d2 = SeedKey.daily(101)
        assertTrue(p.recordDaily("KIM", 500, 3, 100 * day, d1))
        assertFalse(p.recordDaily("KIM", 400, 2, 100 * day + 1000, d1), "a worse try changes nothing")
        assertFalse(p.recordDaily("KIM", 500, 3, 100 * day + 2000, d1), "nor does an equal one")
        assertTrue(p.recordDaily("KIM", 900, 5, 100 * day + 3000, d1), "a better one replaces it")
        assertTrue(p.recordDaily("KIM", 300, 2, 101 * day, d2))
        assertFalse(p.recordDaily("KIM", 0, 1, 101 * day, d2), "a run that scored nothing is not a day's score")
        val h = p.dailyHistory()
        assertEquals(listOf(300, 900), h.map { it.score }, "one row a day, newest day first")
        assertEquals(listOf(d2, d1), h.map { it.seed })
        // Dailies are their own board: nothing leaks into the campaign's.
        assertEquals(emptyList(), p.topScores(GameMode.CAMPAIGN))
        assertEquals(900, p.bestScore(GameMode.DAILY))
        // It survives a reload.
        assertEquals(listOf(300, 900), Profile(MemoryStore().also { p.copyInto(it) }).dailyHistory().map { it.score })
    }

    /** Saves from the version that kept every try: they are folded down to the best of each day when loaded. */
    @Test
    fun oldDailySavesWithManyTriesPerDayAreFoldedDown() {
        val store = MemoryStore()
        val key = SeedKey.daily(100)
        val line = { name: String, score: Int, t: Long -> "$name|$score|4|0|$t|$key|D|0" }
        store.put("scores", listOf(line("AAA", 100, 1), line("BBB", 700, 2), line("CCC", 300, 3), "ZED|50|2|0|9|STAR22|C|0").joinToString("\n"))
        val p = Profile(store)
        assertEquals(listOf(700), p.dailyHistory().map { it.score })
        assertEquals(listOf(50), p.topScores(GameMode.CAMPAIGN).map { it.score })
    }

    @Test
    fun theDiaryKeepsTheLastTwoMonthsWhateverTheyScored() {
        val p = Profile(MemoryStore())
        val day = 86_400_000L
        // 150 days, the early ones the best: only the newest DAILY_KEEP should stay, and not the highest-scoring.
        for (d in 0 until 150) p.recordDaily("KIM", 10_000 - d * 10, 3, d * day, SeedKey.daily(d.toLong()))
        // Plenty of other entries to make the trimming run.
        for (i in 0 until 130) p.addScore("ACE", 100 + i, 2, false, 1_000_000L + i, "K${i}XXXX", GameMode.CAMPAIGN)
        val h = p.dailyHistory(1000)
        assertEquals(Profile.DAILY_KEEP, h.size)
        assertEquals(149L * day, h.first().epochMs)
        assertEquals(h.sortedByDescending { it.epochMs }, h)
    }

    /** The diary remembers the world place last seen for each of its days, and nothing for days it no longer has. */
    @Test
    fun theDiaryRemembersItsWorldPlaces() {
        val p = Profile(MemoryStore())
        val day = 86_400_000L
        val d1 = SeedKey.daily(100)
        val d2 = SeedKey.daily(101)
        p.recordDaily("KIM", 500, 3, 100 * day, d1)
        p.recordDaily("KIM", 300, 2, 101 * day, d2)
        p.noteDailyRank(d1, 4, 30)
        p.noteDailyRank(d1, 2, 31)
        p.noteDailyRank(d2, 7, 0)
        p.noteDailyRank("NOPE", 1, 1)
        assertEquals(2 to 31, p.dailyRank(d1), "the last place seen")
        assertEquals(7 to 0, p.dailyRank(d2))
        assertEquals(null, p.dailyRank("NOPE"))
        val again = Profile(MemoryStore().also { p.copyInto(it) })
        assertEquals(2 to 31, again.dailyRank(d1), "it survives a reload")
        assertEquals(7 to 0, again.dailyRank(d2))
    }

    /** The seed tab offers every campaign seed played, newest first, once each, and no daily or arcade seed. */
    @Test
    fun theSeedTabListsCampaignSeedsNewestFirst() {
        val p = Profile(MemoryStore())
        p.addScore("KIM", 100, 2, false, 1L, "AAAAAA")
        p.addScore("KIM", 200, 2, false, 2L, "BBBBBB")
        p.addScore("KIM", 300, 2, false, 3L, "AAAAAA")
        p.addScore("KIM", 400, 2, false, 4L, "CCCCCC", GameMode.MATRIX)
        p.recordDaily("KIM", 500, 2, 5L, SeedKey.daily(100))
        assertEquals(listOf("AAAAAA", "BBBBBB"), p.campaignSeeds())
        // The seeded-run screen shows your best on a key in the mode it is set to.
        assertEquals(listOf(300, 100), p.seedScores("AAAAAA").map { it.score })
        assertEquals(listOf(400), p.seedScores("CCCCCC", mode = GameMode.MATRIX).map { it.score })
        assertEquals(emptyList(), p.seedScores("CCCCCC"))
    }

    @Test
    fun everySkinIsEitherPlainForSaleOrEarnedAndFitsItsCard() {
        for (slot in Slot.values()) {
            val shelf = Cosmetic.of(slot)
            assertTrue(shelf.size <= 16, "$slot has more than the shop has cards for")
            assertEquals(listOf(shelf.first()), shelf.filter { it.plain }, "$slot needs exactly one plain look, first")
        }
        for (c in Cosmetic.values()) {
            assertFalse(c.price > 0 && c.goal != null, "${c.name} is both sold and earned")
            if (c.price > 0) assertTrue(c.price >= 350, "nothing goes for less than 350")
            if (c.slot == Slot.CELEBRATION && !c.plain) assertTrue(c.price >= 1500, "celebrations are a luxury")
            assertTrue(c.title.length <= 20 && (c.goal?.short?.length ?: 0) <= 20, "${c.name} does not fit a shop card")
            for (text in listOf(c.title, c.blurb, c.goal?.long ?: "")) assertTrue(text.all { it in ' '..'~' }, "the font only has ASCII: $text")
        }
    }

    @Test
    fun skinsAreBoughtWornAndSurviveAReload() {
        val store = MemoryStore()
        val p = Profile(store)
        assertFalse(p.buy(Cosmetic.TOP_HAT), "no stardust")
        assertFalse(p.wear(Cosmetic.TOP_HAT), "not owned")
        p.grantDust(1000)
        assertFalse(p.buy(Cosmetic.SUPERNOVA), "earned, never sold")
        assertTrue(p.buy(Cosmetic.TOP_HAT))
        assertFalse(p.buy(Cosmetic.TOP_HAT), "once is enough")
        assertEquals(1000 - Cosmetic.TOP_HAT.price, p.stardust)
        assertEquals(Cosmetic.TOP_HAT, p.look[Slot.HAT], "bought is worn")
        assertTrue(p.buy(Cosmetic.ROSE))

        val again = Profile(store)
        assertEquals(Cosmetic.TOP_HAT, again.look[Slot.HAT])
        assertEquals(Cosmetic.ROSE, again.look[Slot.COLOUR])
        assertEquals(Cosmetic.THE_O, again.look[Slot.SYMBOL])
        val copy = MemoryStore().also { again.copyInto(it) }
        assertEquals(Cosmetic.TOP_HAT, Profile(copy).look[Slot.HAT])
        // Every slot can be switched off, and the thing is still owned.
        assertTrue(again.wear(Cosmetic.NO_HAT))
        assertEquals(Cosmetic.NO_HAT, Profile(store).look[Slot.HAT])
        assertTrue(Profile(store).has(Cosmetic.TOP_HAT))
        again.reset()
        assertFalse(Profile(store).has(Cosmetic.TOP_HAT))
        assertEquals(Cosmetic.CLASSIC, Profile(store).look[Slot.COLOUR])
    }

    @Test
    fun bossesEarnTheCampaignColours() {
        val p = Profile(MemoryStore())
        assertTrue(p.claimSkins().isEmpty())
        for ((boss, skin) in listOf(10 to Cosmetic.ICE, 20 to Cosmetic.AMETHYST, 30 to Cosmetic.SUPERNOVA)) {
            p.beatBoss(boss)
            assertEquals(listOf(skin), p.claimSkins())
            assertTrue(p.claimSkins().isEmpty(), "handed over once")
        }
        assertTrue(p.anyFresh)
        p.seen(Slot.HAT)
        assertTrue(p.isFresh(Cosmetic.ICE), "looking at the hats is not looking at the colours")
        p.seen(Slot.COLOUR)
        assertFalse(p.anyFresh)
    }

    @Test
    fun theOtherModesAndTheTreeEarnSkinsToo() {
        val p = Profile(MemoryStore())
        p.reached(GameMode.MATRIX, 9)
        assertTrue(p.claimSkins().isEmpty())
        p.reached(GameMode.MATRIX, 10)
        assertEquals(listOf(Cosmetic.PHOSPHOR), p.claimSkins())
        p.reached(GameMode.FLOW, 12)
        assertEquals(listOf(Cosmetic.SLIPSTREAM), p.claimSkins())
        p.reached(GameMode.ENDLESS, 10)
        assertEquals(listOf(Cosmetic.HALO), p.claimSkins())
        for (day in 1L..7L) {
            assertTrue(p.claimSkins().isEmpty())
            p.recordDaily("KIM", 500, 2, day * 86_400_000L, SeedKey.daily(day))
        }
        assertEquals(listOf(Cosmetic.PROPELLER), p.claimSkins())
        p.grantDust(Skill.totalCost)
        while (Skill.values().any { p.buy(it) }) { /* down the tree */ }
        assertEquals(listOf(Cosmetic.GRADUATE), p.claimSkins())
    }

    @Test
    fun aSaveFromBeforeTheSkinsGetsWhatItHadAlreadyEarned() {
        val store = MemoryStore()
        store.put("checkpoint", "20")
        store.put("scores", "KIM|9000|11|0|5|STAR22|M|0")
        store.put("look", "SUPERNOVA,NOT_A_THING")
        val p = Profile(store)
        p.claimSkins() // as the game does at start-up
        assertTrue(p.has(Cosmetic.ICE) && p.has(Cosmetic.AMETHYST) && p.has(Cosmetic.PHOSPHOR))
        assertTrue(p.isFresh(Cosmetic.ICE), "and the shop says so")
        assertEquals(Cosmetic.CLASSIC, p.look[Slot.COLOUR], "cannot wear what is not owned")
        assertEquals(1, Profile(store).topScores(GameMode.MATRIX).size, "the rest of the save is untouched")
    }

    @Test
    fun theDemoShopHasOneHatToBuyAndOneColourToEarn() {
        val store = MemoryStore()
        val p = Profile(store).also { it.storeSells = true }
        p.grantDust(5000)
        for (c in Cosmetic.values()) if (c != Cosmetic.PARTY_HAT) assertFalse(p.canBuy(c), "${c.name} is not in the demo")
        assertTrue(p.buy(Cosmetic.PARTY_HAT))
        p.beatBoss(10)
        p.reached(GameMode.MATRIX, 12)
        assertEquals(listOf(Cosmetic.ICE), p.claimSkins(), "the rest waits")
        // The full game hands over what was earned meanwhile...
        p.fullGame = true
        assertEquals(listOf(Cosmetic.PHOSPHOR), p.claimSkins())
        assertTrue(p.wear(Cosmetic.PHOSPHOR))
        // ...and should it go away again, that is kept but not worn.
        p.fullGame = false
        assertEquals(Cosmetic.CLASSIC, p.look[Slot.COLOUR])
        assertEquals(Cosmetic.PARTY_HAT, p.look[Slot.HAT])
        assertFalse(p.wear(Cosmetic.PHOSPHOR))
        p.save()
        assertEquals(Cosmetic.PHOSPHOR, Profile(store).look[Slot.COLOUR])
    }

    @Test
    fun seasonalHatsAreSoldInSeasonAndKept() {
        val p = Profile(MemoryStore())
        p.grantDust(5000)
        p.calendar = { Day(2027, 7, 20) }
        for (c in Cosmetic.values()) if (c.season != null) assertFalse(p.buy(c), "${c.name} is out of season in late July")
        for ((c, d) in listOf(
            Cosmetic.NISSE to Day(2026, 12, 25), Cosmetic.BUNNY to Day(2027, 3, 28), Cosmetic.RUSS to Day(2027, 5, 17),
            Cosmetic.FLOWERS to Day(2027, 6, 23), Cosmetic.WITCH to Day(2027, 10, 31),
        )) {
            p.calendar = { d }
            assertTrue(p.buy(c), c.name)
        }
        p.calendar = { Day(2027, 7, 20) }
        assertTrue(p.wear(Cosmetic.NISSE), "bought is for good")
    }

    @Test
    fun seasonsKnowTheirDates() {
        assertTrue(Season.CHRISTMAS.isOpen(Day(2026, 12, 1)) && Season.CHRISTMAS.isOpen(Day(2027, 1, 6)))
        assertFalse(Season.CHRISTMAS.isOpen(Day(2027, 1, 7)) || Season.CHRISTMAS.isOpen(Day(2026, 11, 30)))
        assertEquals("UNTIL 6 JAN", Season.CHRISTMAS.label(Day(2026, 12, 25)))
        assertEquals("FROM 1 DEC", Season.CHRISTMAS.label(Day(2027, 2, 1)))
        // Easter Mondays: 6 April 2026, 29 March 2027, 17 April 2028.
        assertEquals(listOf(406, 329, 417), listOf(2026, 2027, 2028).map { Season.EASTER.closes(it) })
        assertEquals("FROM 14 MAR", Season.EASTER.label(Day(2026, 12, 25)))
    }

    @Test
    fun featsOfSkillEarnSkins() {
        val store = MemoryStore()
        val p = Profile(store)
        fun run(mode: GameMode, set: RunState.() -> Unit) = p.noteFeats(RunState(1L).also { it.mode = mode; it.set() })
        run(GameMode.CAMPAIGN) { bestCombo = 9; topComboTime = 14.9f; level = 30; won = true; startLevel = 21 }
        run(GameMode.FLOW) { level = 12; itemsUsed = 1 }
        run(GameMode.DAILY) { level = 12 }
        assertTrue(p.claimSkins().isEmpty(), "close, but no")
        run(GameMode.DAILY) { bestCombo = 9; topComboTime = 15f }
        assertEquals(listOf(Cosmetic.HOT_STREAK), p.claimSkins())
        run(GameMode.FLOW) { level = 10 }
        assertEquals(listOf(Cosmetic.DIAMOND), p.claimSkins())
        run(GameMode.CAMPAIGN) { level = 30; won = true }
        assertEquals(listOf(Cosmetic.LAUREL), p.claimSkins())
        p.did(Feat.UNTOUCHED_BOSS)
        assertTrue(Profile(store).hasDone(Feat.UNTOUCHED_BOSS))
        assertEquals(listOf(Cosmetic.HORNS), p.claimSkins())
    }

    @Test
    fun onlyCampaignBossesOpenThings() {
        val p = Profile(MemoryStore())
        assertEquals(0, p.beatBoss(20, GameMode.MATRIX))
        assertEquals(0, p.beatBoss(30, GameMode.FLOW))
        assertTrue(p.checkpoint == 0 && p.claimSkins().isEmpty())
        assertEquals(11, p.beatBoss(10, GameMode.CAMPAIGN))
    }

    @Test
    fun aWipeForgetsTheDailyButNotTheTries() {
        val store = MemoryStore()
        val p = Profile(store).also { it.storeSells = true }
        val seed = SeedKey.daily(100)
        p.startedDaily(100)
        p.recordDaily("KIM", 20_000, 5, 5L, seed)
        p.finishedDaily(100, 20_000)
        p.noteDailyRank(seed, 3, 40)
        val left = p.dailyTriesLeft(100)
        p.reset()
        for (q in listOf(p, Profile(store).also { it.storeSells = true })) {
            assertEquals(0, q.dailyBestToday(100))
            assertEquals(null, q.dailyRank(seed))
            assertEquals(left, q.dailyTriesLeft(100), "a wipe hands out no new tries")
        }
    }

    @Test
    fun theDailyRowTakesTheInitialsGivenAfterwards() {
        val store = MemoryStore()
        val p = Profile(store)
        p.recordDaily(p.initials, 500, 3, 5L, SeedKey.daily(100))
        p.signDaily("KIM", SeedKey.daily(100))
        val q = Profile(store)
        assertEquals("KIM", q.initials)
        assertEquals(listOf("KIM" to 500), q.dailyHistory(5).map { it.name to it.score })
    }

    @Test
    fun aScoreIsOnTheBoardBeforeItsInitialsAre() {
        val store = MemoryStore()
        val p = Profile(store)
        p.addScore("OLD", 900, 5, false, 5L, "STAR22")
        p.addScore(p.initials, 500, 3, false, 7L, "STAR22")
        assertEquals(listOf(900, 500), Profile(store).topScores().map { it.score }, "kept even if the game is closed at the wheels")
        p.signScore("KIM", 7L, GameMode.CAMPAIGN)
        val q = Profile(store)
        assertEquals("KIM", q.initials)
        assertEquals(listOf("OLD" to 900, "KIM" to 500), q.topScores().map { it.name to it.score })
    }

    @Test
    fun aDailyRunBelongsToTheDayItStarted() {
        // 08:55 in Norway: five minutes before the day turns.
        val start = java.time.Instant.parse("2026-12-10T07:55:00Z").toEpochMilli()
        val run = SeedKey.dailyRun(start)
        val end = start + 10 * 60_000L
        assertTrue(run.key != SeedKey.dailyNow(end), "the day has turned")
        assertEquals("9 Dec", SeedKey.dayLabel(run.startedMs))
        assertEquals("10 Dec", SeedKey.dayLabel(end))
        val p = Profile(MemoryStore())
        p.recordDaily("KIM", 700, 4, run.startedMs, run.key)
        assertEquals(700, p.dailyBestOn(run.key))
        assertEquals(0, p.dailyBestOn(SeedKey.dailyNow(end)))
    }

    @Test
    fun clocksUseTheFontsDigitsEverywhere() {
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-EG-u-nu-arab"))
            assertEquals("7:42:10", SeedKey.countdown((7 * 3600 + 42 * 60 + 10) * 1000L))
        } finally {
            java.util.Locale.setDefault(before)
        }
    }

    @Test
    fun aSaveWithSideJetsFromWhenTheySatAboveWrapEchoKeepsThem() {
        val store = MemoryStore()
        store.put("skills", "THRUST_1,THRUST_2,SIDE_JETS")
        val p = Profile(store)
        assertTrue(p.loadout().handling > 1f)
        p.grantDust(Skill.ECHO.cost)
        assertTrue(p.buy(Skill.ECHO), "and can still fill the gap")
        assertEquals(Skill.values().maxByOrNull { it.cost }, Skill.SIDE_JETS)
    }

    @Test
    fun aSaveWithWrapEchoFromBeforeSideJetsKeepsIt() {
        val store = MemoryStore()
        store.put("skills", "THRUST_1,THRUST_2,ECHO")
        val p = Profile(store)
        assertTrue(Skill.ECHO in p.owned && p.loadout().echo)
        p.grantDust(Skill.SIDE_JETS.cost)
        assertTrue(p.buy(Skill.SIDE_JETS), "and can still fill the gap")
        assertTrue(p.loadout().handling > 1f)
    }
}
