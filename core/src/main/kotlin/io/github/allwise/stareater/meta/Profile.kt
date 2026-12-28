package io.github.allwise.stareater.meta

import io.github.allwise.stareater.sim.GameMode
import io.github.allwise.stareater.sim.Loadout
import io.github.allwise.stareater.sim.RunState

/** The tiny bit of persistence the game needs, so core never touches a platform API directly. */
interface KeyValueStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun flush()
}

class MemoryStore : KeyValueStore {
    private val map = HashMap<String, String>()
    override fun get(key: String): String? = map[key]
    override fun put(key: String, value: String) { map[key] = value }
    override fun flush() {}
}

data class ScoreEntry(
    val name: String, val score: Int, val level: Int, val mastered: Boolean, val epochMs: Long,
    val seed: String = "",
    /** Each mode has a board of its own: the scores are not comparable. */
    val mode: GameMode = GameMode.CAMPAIGN,
    /** An arcade or endless run that never used anything out of its pockets. */
    val pure: Boolean = false,
)

/** Everything that survives between runs: stardust, skills, settings and the high-score boards. */
class Profile(private val store: KeyValueStore) {
    var stardust = 0
        private set
    var totalRuns = 0
        private set
    var bestLevel = 0
        private set
    var initials = "AAA"

    /** The day (see [SeedKey.today]) a daily run was last started, or -1 for never. */
    var dailyDay = -1L
        private set

    /** How many daily runs have been started on [dailyDay], and the best score of the day. */
    var dailyTries = 0
        private set
    var dailyBest = 0
        private set

    /** Key of the seed most recently played or looked up. */
    var lastSeed = ""
    var musicOn = true
    var sfxOn = true

    /** Volumes, 0 to [VOLUME_MAX]. [VOLUME_DEFAULT] is the level the game was mixed at. */
    var musicVol = VOLUME_DEFAULT
        set(v) { field = v.coerceIn(0, VOLUME_MAX) }
    var sfxVol = VOLUME_DEFAULT
        set(v) { field = v.coerceIn(0, VOLUME_MAX) }

    /** Where the picture sits on a screen wider than the game: -1 left, 0 centre, 1 right. */
    var screenAlign = DEFAULT_ALIGN
        set(v) { field = v.coerceIn(-1, 1) }

    /** Steer by tilting the device, and how eager that is (0 gentle, 1 normal, 2 twitchy). */
    var tilt = false
    var tiltSens = 1
        set(v) { field = v.coerceIn(0, 2) }

    /** Little taps through the vibration motor. */
    var haptics = true

    /** The picture jolts when something big happens. Off unless asked for: not everyone likes it. */
    var shake = false

    /** The highest boss level beaten so far (10, 20, ...). Beating one opens a start on the level after it. */
    var checkpoint = 0
        private set

    /** Where new runs begin: level 1, or the level after any boss already beaten (and open in the demo). */
    var startLevel = 1
        get() = if (field in startLevels()) field else 1
        set(v) { field = if (v in startLevels()) v else 1 }

    /** True once the full game has been bought (as the store last said; kept for playing offline). */
    var fullGame = false

    /** Set at start-up where there is a store: only then is there a demo at all. Not saved. */
    var storeSells = false

    /** Playing the free part only: campaign levels 1 to [DEMO_LAST_LEVEL] and Arcade Matrix. */
    val demo: Boolean get() = storeSells && !fullGame

    /**
     * Five seed keys kept for coming back to, in slots that work like the preset buttons on a car
     * radio: hold one to store, tap it to recall.
     */
    val saved = arrayOfNulls<String>(SAVE_SLOTS)
    val owned: MutableSet<Skill> = LinkedHashSet()
    private val scores = ArrayList<ScoreEntry>()

    /** The daily's world board, as last seen for each day's seed: place, and how many were on it (0 unknown). */
    private val dailyRanks = LinkedHashMap<String, Pair<Int, Int>>()

    /** How far any run of each mode has got (level or wave). The boards only keep the best scores, so it is kept apart. */
    private val modeBest = HashMap<GameMode, Int>()

    /** Skins bought or earned (the plain looks are not in here: everyone has those). */
    private val skins: MutableSet<Cosmetic> = LinkedHashSet()

    /** Skins earned and not yet looked at in the shop. */
    private val freshSkins: MutableSet<Cosmetic> = LinkedHashSet()

    /** The feats of skill done so far. */
    private val feats: MutableSet<Feat> = LinkedHashSet()
    private var worn = Look()

    /** What the o is wearing. In the demo anything else put on in the full game waits, like the skills do. */
    val look: Look get() = if (!demo) worn else Slot.values().map { worn[it] }.filter { available(it) }.fold(Look()) { l, c -> l.with(c) }

    /** What day it is, for the seasonal skins. */
    var calendar: () -> Day = { Day.now() }

    /** Fully kitted out. Mastered runs compete on a level playing field. */
    val mastered: Boolean get() = owned.size == Skill.values().size

    init {
        stardust = store.get(K_DUST)?.toIntOrNull() ?: 0
        totalRuns = store.get(K_RUNS)?.toIntOrNull() ?: 0
        bestLevel = store.get(K_BEST)?.toIntOrNull() ?: 0
        initials = store.get(K_NAME)?.takeIf { it.length == 3 } ?: "AAA"
        lastSeed = store.get(K_SEED)?.takeIf { SeedKey.isValid(it) } ?: ""
        dailyDay = store.get(K_DAILY)?.toLongOrNull() ?: -1L
        dailyTries = store.get(K_DAILY_TRIES)?.toIntOrNull() ?: 0
        dailyBest = store.get(K_DAILY_BEST)?.toIntOrNull() ?: 0
        musicOn = store.get(K_MUSIC) != "0"
        sfxOn = store.get(K_SFX) != "0"
        musicVol = store.get(K_MUSIC_VOL)?.toIntOrNull() ?: VOLUME_DEFAULT
        sfxVol = store.get(K_SFX_VOL)?.toIntOrNull() ?: VOLUME_DEFAULT
        screenAlign = store.get(K_ALIGN)?.toIntOrNull() ?: DEFAULT_ALIGN
        tilt = store.get(K_TILT) == "1"
        tiltSens = store.get(K_TILT_SENS)?.toIntOrNull() ?: 1
        haptics = store.get(K_HAPTICS) != "0"
        fullGame = store.get(K_FULL) == "1"
        shake = store.get(K_SHAKE) == "1"
        checkpoint = (store.get(K_CHECKPOINT)?.toIntOrNull() ?: 0).coerceAtLeast(0)
        // A save from before bosses were recorded: having reached level 11 means the first boss fell, and so on.
        checkpoint = maxOf(checkpoint, minOf(GameMode.CAMPAIGN_LENGTH, (bestLevel - 1).coerceAtLeast(0) / CHECKPOINT_EVERY * CHECKPOINT_EVERY))
        startLevel = store.get(K_START)?.toIntOrNull() ?: 1
        store.get(K_SAVED)?.split(',')?.forEachIndexed { i, text ->
            // (An earlier version also wrote a level after a colon; only the key is kept now.)
            val key = text.substringBefore(':')
            if (i < SAVE_SLOTS && SeedKey.isValid(key)) saved[i] = key
        }
        store.get(K_DAILY_RANKS)?.split(',')?.forEach { text ->
            val bits = text.split(':')
            val rank = bits.getOrNull(1)?.toIntOrNull() ?: return@forEach
            if (SeedKey.isValid(bits[0]) && rank > 0) dailyRanks[bits[0]] = rank to (bits.getOrNull(2)?.toIntOrNull() ?: 0)
        }
        store.get(K_SKILLS)?.split(',')?.forEach { id ->
            Skill.values().firstOrNull { it.name == id }?.let { owned += it }
        }
        store.get(K_SCORES)?.lineSequence()?.forEach { line ->
            val f = line.split('|')
            if (f.size >= 5) {
                val score = f[1].toIntOrNull()
                val level = f[2].toIntOrNull()
                val time = f[4].toLongOrNull()
                val seed = f.getOrNull(5) ?: ""
                if (score != null && level != null && time != null) {
                    // Field 7 used to be a plain arcade flag ("1"), from before the arcade was split in two.
                    val mode = when (val m = f.getOrNull(6) ?: "") { "1" -> GameMode.FLOW; "", "0" -> GameMode.CAMPAIGN; else -> GameMode.byId(m) }
                    scores += ScoreEntry(f[0], score, level, f[3] == "1", time, seed, mode, f.getOrNull(7) == "1")
                }
            }
        }
        collapseDailies()
        sortScores()
        store.get(K_MODE_BEST)?.split(',')?.forEach { text ->
            val mode = GameMode.values().firstOrNull { it.id == text.substringBefore(':') } ?: return@forEach
            modeBest[mode] = text.substringAfter(':').toIntOrNull() ?: 0
        }
        // A save from before the skins: the boards say how far at least some of the runs got.
        for (e in scores) if (e.level > bestIn(e.mode)) modeBest[e.mode] = e.level
        skins += skinsNamed(store.get(K_SKINS)).filter { !it.plain }
        freshSkins += skinsNamed(store.get(K_SKINS_NEW)).filter { it in skins }
        for (c in skinsNamed(store.get(K_LOOK))) if (has(c)) worn = worn.with(c)
        store.get(K_FEATS)?.split(',')?.forEach { id -> Feat.values().firstOrNull { it.name == id }?.let { feats += it } }
        // The boards remember pure runs from before the feats.
        if (scores.any { it.pure && it.level >= FEAT_LEVEL }) feats += Feat.PURE_TEN
    }

    private fun skinsNamed(text: String?): List<Cosmetic> =
        text?.split(',')?.mapNotNull { id -> Cosmetic.values().firstOrNull { it.name == id } } ?: emptyList()

    /** What the ship has. In the demo a skill owned from the full game (or an older build) waits, unused, until the unlock. */
    fun loadout(): Loadout = Skill.loadout(owned.filter { available(it) }.toSet())

    /** True until today's daily run has been started. */
    fun dailyWaiting(today: Long): Boolean = dailyDay != today

    /** Notes that a daily run has been started today: one more try. A new day starts the count again. */
    fun startedDaily(today: Long) {
        if (dailyDay != today) {
            dailyDay = today
            dailyTries = 0
            dailyBest = 0
        }
        dailyTries++
        save()
    }

    /** Tries left today: unlimited in the full game, [DEMO_DAILY_TRIES] a day in the demo. */
    fun dailyTriesLeft(today: Long): Int =
        if (!demo) Int.MAX_VALUE else (DEMO_DAILY_TRIES - (if (dailyDay == today) dailyTries else 0)).coerceAtLeast(0)

    /** The best score of today's daily runs on this device, or 0. */
    fun dailyBestToday(today: Long): Int = if (dailyDay == today) dailyBest else 0

    /** Notes the score of a daily run that has just ended, if it was one of today's. */
    fun finishedDaily(today: Long, score: Int) {
        if (dailyDay != today || score <= dailyBest) return
        dailyBest = score
        save()
    }

    /** Whether a skill is on offer: the whole tree in the full game, only [DEMO_SKILLS] in the demo. */
    fun available(s: Skill): Boolean = !demo || s in DEMO_SKILLS

    fun canBuy(s: Skill): Boolean = available(s) && s !in owned && stardust >= s.cost && (s.requires == null || s.requires in owned)

    fun unlocked(s: Skill): Boolean = s.requires == null || s.requires in owned

    fun buy(s: Skill): Boolean {
        if (!canBuy(s)) return false
        stardust -= s.cost
        owned += s
        save()
        return true
    }

    /** The furthest level (or wave) any run of [mode] has reached, or 0. */
    fun bestIn(mode: GameMode): Int = modeBest[mode] ?: 0

    /** Notes how far a run of [mode] got. */
    fun reached(mode: GameMode, level: Int) {
        if (level <= bestIn(mode)) return
        modeBest[mode] = level
        save()
    }

    fun has(c: Cosmetic): Boolean = c.plain || c in skins

    /** Whether a skin is on offer: all of them in the full game, only [DEMO_SKINS] (and the plain looks) in the demo. */
    fun available(c: Cosmetic): Boolean = !demo || c.plain || c in DEMO_SKINS

    /** Whether it is the time of year for it. */
    fun inSeason(c: Cosmetic): Boolean = c.season?.isOpen(calendar()) ?: true

    fun canBuy(c: Cosmetic): Boolean = available(c) && inSeason(c) && !has(c) && c.goal == null && stardust >= c.price

    fun hasDone(f: Feat): Boolean = f in feats

    /** Notes a feat of skill. */
    fun did(f: Feat) {
        if (feats.add(f)) save()
    }

    /** Notes the feats a finished run shows for itself. (Beating a boss untouched is seen as it happens.) */
    fun noteFeats(run: RunState) {
        if (run.topComboTime >= FEAT_HOLD) did(Feat.TOP_COMBO)
        if (run.mode.pockets && run.pure && run.level >= FEAT_LEVEL) did(Feat.PURE_TEN)
        if (run.mode == GameMode.CAMPAIGN && run.won && run.startLevel == 1) did(Feat.ONE_RUN)
    }

    /** Buys a skin and puts it on. The ones with a goal are not for sale. */
    fun buy(c: Cosmetic): Boolean {
        if (!canBuy(c)) return false
        stardust -= c.price
        skins += c
        worn = worn.with(c)
        save()
        return true
    }

    /** Puts on something owned; the plain one of a slot takes off whatever was there. */
    fun wear(c: Cosmetic): Boolean {
        if (!has(c) || !available(c)) return false
        worn = worn.with(c)
        save()
        return true
    }

    /** For the developer switches: owns and wears whatever is named, bought or not. */
    fun devWear(names: List<String>) {
        for (c in skinsNamed(names.joinToString(","))) {
            if (!c.plain) skins += c
            worn = worn.with(c)
        }
    }

    /**
     * Hands over every skin whose goal has been reached, and returns the ones that are new. Once
     * handed over it is kept, whatever happens to the goal later. In the demo only what the demo has:
     * the rest is remembered, and handed over with the full game.
     */
    fun claimSkins(): List<Cosmetic> {
        val got = Cosmetic.values().filter { it !in skins && available(it) && it.goal?.done?.invoke(this) == true }
        if (got.isEmpty()) return got
        skins += got
        freshSkins += got
        save()
        return got
    }

    /** Whether there is an earned skin (this one, or any at all) that has not been looked at yet. */
    fun isFresh(c: Cosmetic): Boolean = c in freshSkins
    val anyFresh: Boolean get() = freshSkins.isNotEmpty()

    /** The skins in [slot] have been looked at. */
    fun seen(slot: Slot) {
        if (freshSkins.removeAll { it.slot == slot }) save()
    }

    /** What a run's stardust is worth in the bank: the demo pays [DEMO_DUST_SHARE] of it, so the small tree takes a few runs. */
    fun bankable(dust: Int): Int = if (demo) (dust * DEMO_DUST_SHARE).toInt() else dust

    /** Banks the proceeds of a finished run. [level] is how far a campaign run got; 0 for the other modes. */
    fun finishRun(dust: Int, level: Int) {
        stardust += dust
        totalRuns++
        if (level > bestLevel) bestLevel = level
        save()
    }

    /** Every level a campaign run may start on, lowest first: 1, and the level after each boss beaten short of the last. */
    fun startLevels(): List<Int> =
        (0..checkpoint / CHECKPOINT_EVERY).map { it * CHECKPOINT_EVERY + 1 }.filter { it < GameMode.CAMPAIGN_LENGTH && (!demo || it <= DEMO_LAST_LEVEL) }

    /** Matrix opens with the first boss, Flow with the second, Endless with the third - and the last two only in the full game. */
    fun unlocked(mode: GameMode): Boolean = checkpoint >= mode.unlockedBy && (!demo || mode in DEMO_MODES)

    /** True if a campaign run that has just cleared [level] has reached the end of the demo. */
    fun demoEndsAfter(level: Int): Boolean = demo && level >= DEMO_LAST_LEVEL

    /** Takes stardust out of the bank, if there is enough. */
    fun spend(amount: Int): Boolean {
        if (amount > stardust) return false
        stardust -= amount
        save()
        return true
    }

    /** Records a beaten boss. Returns the level that just became a starting point, or 0 if it already was. */
    fun beatBoss(level: Int, mode: GameMode = GameMode.CAMPAIGN): Int {
        // Matrix and Flow have bosses on the same levels, but only the campaign's open anything.
        if (mode != GameMode.CAMPAIGN || level <= checkpoint || level % CHECKPOINT_EVERY != 0) return 0
        checkpoint = level
        save()
        return level + 1
    }

    fun store(slot: Int, key: String) {
        saved[slot] = key
        save()
    }

    fun grantDust(amount: Int) {
        stardust += amount
        save()
    }

    /** Top scores of one mode, best first. With [masteredOnly], only runs played with the full skill tree. */
    fun topScores(mode: GameMode = GameMode.CAMPAIGN, masteredOnly: Boolean = false, limit: Int = BOARD_SIZE): List<ScoreEntry> =
        scores.asSequence().filter { it.mode == mode && (!masteredOnly || it.mastered) }.take(limit).toList()

    /** Top scores set on one particular seed key, in the campaign or another [mode]. */
    fun seedScores(seed: String, limit: Int = BOARD_SIZE, mode: GameMode = GameMode.CAMPAIGN): List<ScoreEntry> =
        scores.asSequence().filter { it.mode == mode && it.seed == seed }.take(limit).toList()

    /** 1-based rank a score would get on its mode's board, or 0 if it would not make it. */
    fun rankFor(score: Int, mode: GameMode = GameMode.CAMPAIGN): Int {
        if (score <= 0) return 0
        val rank = scores.count { it.mode == mode && it.score >= score } + 1
        return if (rank <= BOARD_SIZE) rank else 0
    }

    /** 1-based rank a campaign score would get among runs on the same seed, or 0. */
    fun seedRankFor(seed: String, score: Int): Int {
        if (score <= 0 || seed.isEmpty()) return 0
        val rank = scores.count { it.mode == GameMode.CAMPAIGN && it.seed == seed && it.score >= score } + 1
        return if (rank <= BOARD_SIZE) rank else 0
    }

    /** The daily runs kept, one a day (the best of that day), newest first. */
    fun dailyHistory(limit: Int = DAILY_KEEP): List<ScoreEntry> =
        scores.asSequence().filter { it.mode == GameMode.DAILY }.sortedByDescending { it.epochMs }.take(limit).toList()

    /**
     * Notes a finished daily run. The history keeps one row for each day's seed, the best of its tries,
     * so a worse run changes nothing. True if this one is now the day's best.
     */
    fun recordDaily(name: String, score: Int, level: Int, nowMs: Long, seed: String): Boolean {
        if (score <= 0) return false
        val old = scores.firstOrNull { it.mode == GameMode.DAILY && it.seed == seed }
        if (old != null && old.score >= score) return false
        if (old != null) scores.remove(old)
        addScore(name, score, level, false, nowMs, seed, GameMode.DAILY)
        return true
    }

    /** Puts new initials on a day's row of the diary: it is written before they are asked for, and may be sent to the world later. */
    fun signDaily(name: String, seed: String) {
        val i = scores.indexOfFirst { it.mode == GameMode.DAILY && it.seed == seed }
        if (i >= 0) scores[i] = scores[i].copy(name = name)
        initials = name
        save()
    }

    /** Puts initials on the score that went onto [mode]'s board at [epochMs]: it goes in before they are asked for. */
    fun signScore(name: String, epochMs: Long, mode: GameMode) {
        val i = scores.indexOfFirst { it.mode == mode && it.epochMs == epochMs }
        if (i >= 0) scores[i] = scores[i].copy(name = name)
        initials = name
        save()
    }

    /** The best score on a day's seed, or 0. */
    fun dailyBestOn(seed: String): Int = scores.firstOrNull { it.mode == GameMode.DAILY && it.seed == seed }?.score ?: 0

    /**
     * Notes where the player stands on the world's daily board for [seed], as just read from it. The
     * board only ever shows today, so for an older day this is the last place seen, not the final one.
     */
    fun noteDailyRank(seed: String, rank: Int, total: Int) {
        if (!SeedKey.isValid(seed) || rank <= 0) return
        if (dailyRanks[seed] == rank to total) return
        dailyRanks.remove(seed)
        dailyRanks[seed] = rank to total
        // Only the days the diary still has.
        val kept = scores.filter { it.mode == GameMode.DAILY }.map { it.seed }.toSet()
        dailyRanks.keys.retainAll { it in kept || it == seed }
        while (dailyRanks.size > DAILY_KEEP) dailyRanks.remove(dailyRanks.keys.first())
        save()
    }

    /** The world place last seen for a day's seed, and how many were on that board (0 if not known); null if never seen. */
    fun dailyRank(seed: String): Pair<Int, Int>? = dailyRanks[seed]

    /** The seeds with campaign scores on them, the most recently played first. */
    fun campaignSeeds(): List<String> =
        scores.filter { it.mode == GameMode.CAMPAIGN && it.seed.isNotEmpty() }.sortedByDescending { it.epochMs }.map { it.seed }.distinct()

    /** One row a day: earlier saves, from before the daily kept only the best, may have several. */
    private fun collapseDailies() {
        val best = HashMap<String, ScoreEntry>()
        for (e in scores) if (e.mode == GameMode.DAILY) {
            val b = best[e.seed]
            if (b == null || e.score > b.score) best[e.seed] = e
        }
        scores.removeAll { it.mode == GameMode.DAILY && best[it.seed] !== it }
    }

    /** The best score ever set in a mode, or 0. */
    fun bestScore(mode: GameMode): Int = scores.firstOrNull { it.mode == mode }?.score ?: 0

    fun addScore(
        name: String, score: Int, level: Int, mastered: Boolean, nowMs: Long, seed: String = "",
        mode: GameMode = GameMode.CAMPAIGN, pure: Boolean = false,
    ): ScoreEntry {
        val entry = ScoreEntry(name, score, level, mastered, nowMs, seed, mode, pure)
        scores += entry
        sortScores()
        // Keep enough history that the smaller boards are not starved by open-board entries, and
        // never drop the best score on any seed.
        var i = scores.size - 1
        while (scores.size > KEEP && i >= 0) {
            val e = scores[i]
            val campaign = e.mode == GameMode.CAMPAIGN
            val bestOnSeed = campaign && e.seed.isNotEmpty() && scores.first { it.mode == GameMode.CAMPAIGN && it.seed == e.seed } === e
            // The other modes' boards are small next to the campaign's: keep them whole.
            // The daily is a diary, not a board: the last [DAILY_KEEP] days stay whatever they scored.
            val onItsBoard = if (e.mode == GameMode.DAILY) scores.count { it.mode == GameMode.DAILY && it.epochMs > e.epochMs } < DAILY_KEEP
            else !campaign && scores.count { it.mode == e.mode && it.score >= e.score } <= BOARD_SIZE
            if (!bestOnSeed && !onItsBoard) scores.removeAt(i)
            i--
        }
        initials = name
        save()
        return entry
    }

    fun reset() {
        stardust = 0
        totalRuns = 0
        bestLevel = 0
        checkpoint = 0
        startLevel = 1
        owned.clear()
        scores.clear()
        modeBest.clear()
        skins.clear()
        freshSkins.clear()
        feats.clear()
        worn = Look()
        // The day and its tries stay as they are: a wipe is not a way round the demo's five a day.
        dailyBest = 0
        dailyRanks.clear()
        save()
    }

    private fun sortScores() {
        scores.sortWith(compareByDescending<ScoreEntry> { it.score }.thenBy { it.epochMs })
    }

    /** Writes this profile into another store (export / tests). */
    fun copyInto(target: KeyValueStore) {
        Profile(target).also {
            it.stardust = stardust; it.totalRuns = totalRuns; it.bestLevel = bestLevel
            it.initials = initials; it.lastSeed = lastSeed; it.musicOn = musicOn; it.sfxOn = sfxOn
            it.musicVol = musicVol; it.sfxVol = sfxVol; it.screenAlign = screenAlign
            it.tilt = tilt; it.tiltSens = tiltSens; it.haptics = haptics; it.shake = shake; it.fullGame = fullGame
            it.checkpoint = checkpoint; it.startLevel = startLevel; it.dailyDay = dailyDay; it.dailyTries = dailyTries; it.dailyBest = dailyBest
            saved.copyInto(it.saved)
            it.owned += owned; it.scores += scores; it.dailyRanks += dailyRanks
            it.modeBest.clear(); it.modeBest += modeBest
            it.skins.clear(); it.skins += skins
            it.freshSkins.clear(); it.freshSkins += freshSkins
            it.feats.clear(); it.feats += feats
            it.worn = worn
            it.save()
        }
    }

    fun save() {
        store.put(K_DUST, stardust.toString())
        store.put(K_RUNS, totalRuns.toString())
        store.put(K_BEST, bestLevel.toString())
        store.put(K_NAME, initials)
        store.put(K_SEED, lastSeed)
        store.put(K_DAILY, dailyDay.toString())
        store.put(K_DAILY_TRIES, dailyTries.toString())
        store.put(K_DAILY_BEST, dailyBest.toString())
        store.put(K_MUSIC, if (musicOn) "1" else "0")
        store.put(K_SFX, if (sfxOn) "1" else "0")
        store.put(K_MUSIC_VOL, musicVol.toString())
        store.put(K_SFX_VOL, sfxVol.toString())
        store.put(K_ALIGN, screenAlign.toString())
        store.put(K_TILT, if (tilt) "1" else "0")
        store.put(K_TILT_SENS, tiltSens.toString())
        store.put(K_HAPTICS, if (haptics) "1" else "0")
        store.put(K_SHAKE, if (shake) "1" else "0")
        store.put(K_FULL, if (fullGame) "1" else "0")
        store.put(K_CHECKPOINT, checkpoint.toString())
        store.put(K_START, startLevel.toString())
        store.put(K_SAVED, saved.joinToString(",") { it ?: "" })
        store.put(K_SKILLS, owned.joinToString(",") { it.name })
        store.put(K_DAILY_RANKS, dailyRanks.entries.joinToString(",") { "${it.key}:${it.value.first}:${it.value.second}" })
        store.put(K_MODE_BEST, modeBest.entries.joinToString(",") { "${it.key.id}:${it.value}" })
        store.put(K_SKINS, skins.joinToString(",") { it.name })
        store.put(K_SKINS_NEW, freshSkins.joinToString(",") { it.name })
        store.put(K_LOOK, Slot.values().joinToString(",") { worn[it].name })
        store.put(K_FEATS, feats.joinToString(",") { it.name })
        store.put(K_SCORES, scores.joinToString("\n") { "${it.name}|${it.score}|${it.level}|${if (it.mastered) 1 else 0}|${it.epochMs}|${it.seed}|${it.mode.id}|${if (it.pure) 1 else 0}" })
        store.flush()
    }

    companion object {
        /** Where the picture sits on a wide screen on a fresh install: left, so a thumb has somewhere to rest (-1 left, 0 centre, 1 right). */
        const val DEFAULT_ALIGN = -1
        const val BOARD_SIZE = 10
        const val VOLUME_MAX = 10
        const val VOLUME_DEFAULT = 8
        const val SAVE_SLOTS = 5

        /** Same as the gap between bosses: every boss is a checkpoint. */
        const val CHECKPOINT_EVERY = 10
        private const val K_CHECKPOINT = "checkpoint"
        private const val K_START = "startLevel"
        private const val K_SAVED = "savedLevels" // the name is from when a level was kept as well
        private const val K_MUSIC_VOL = "musicVol"
        private const val K_SFX_VOL = "sfxVol"
        private const val K_ALIGN = "screenAlign"
        private const val K_TILT = "tilt"
        private const val K_TILT_SENS = "tiltSens"
        private const val K_HAPTICS = "haptics"
        private const val K_SHAKE = "shake"
        private const val K_FULL = "fullGame"

        /** The demo is the campaign up to and including the first boss, plus the mode that boss opens. */
        const val DEMO_LAST_LEVEL = 10
        val DEMO_MODES = setOf(GameMode.CAMPAIGN, GameMode.MATRIX, GameMode.DAILY)

        /** The demo's daily runs: this many a day. */
        const val DEMO_DAILY_TRIES = 5

        /** How many days of daily scores the local history keeps. */
        const val DAILY_KEEP = 60

        /** The demo's skill tree: one shield, one maw and two thrusters. The rest comes with the full game. */
        val DEMO_SKILLS = setOf(Skill.AEGIS_1, Skill.MAW_1, Skill.THRUST_1, Skill.THRUST_2)

        /** The demo's skin shop: one hat to buy, and the colour the demo's own boss earns. The rest can be looked at. */
        val DEMO_SKINS = setOf(Cosmetic.PARTY_HAT, Cosmetic.ICE)

        /** What the feats ask for. */
        const val FEAT_HOLD = 15f
        const val FEAT_LEVEL = 10

        /** The share of a run's stardust the demo banks. */
        const val DEMO_DUST_SHARE = 0.6f
        private const val KEEP = 120
        private const val K_SEED = "lastSeed"
        private const val K_DAILY = "dailyDay"
        private const val K_DAILY_TRIES = "dailyTries"
        private const val K_DAILY_BEST = "dailyBest"
        private const val K_MUSIC = "music"
        private const val K_SFX = "sfx"
        private const val K_DUST = "stardust"
        private const val K_RUNS = "runs"
        private const val K_BEST = "bestLevel"
        private const val K_NAME = "initials"
        private const val K_SKILLS = "skills"
        private const val K_SCORES = "scores"
        private const val K_MODE_BEST = "modeBest"
        private const val K_SKINS = "skins"
        private const val K_SKINS_NEW = "skinsNew"
        private const val K_LOOK = "look"
        private const val K_FEATS = "feats"
        private const val K_DAILY_RANKS = "dailyRanks"
    }
}
