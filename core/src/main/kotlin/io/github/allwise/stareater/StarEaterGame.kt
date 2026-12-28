package io.github.allwise.stareater

import com.badlogic.gdx.Application
import com.badlogic.gdx.ApplicationAdapter
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.utils.ScreenUtils
import io.github.allwise.stareater.audio.Audio
import io.github.allwise.stareater.gfx.Gfx
import io.github.allwise.stareater.gfx.Pal
import io.github.allwise.stareater.input.Buzz
import io.github.allwise.stareater.input.Haptics
import io.github.allwise.stareater.meta.Day
import io.github.allwise.stareater.meta.KeyValueStore
import io.github.allwise.stareater.meta.MemoryStore
import io.github.allwise.stareater.meta.Profile
import io.github.allwise.stareater.meta.Skill
import io.github.allwise.stareater.sim.Arcade
import io.github.allwise.stareater.sim.Enemies
import io.github.allwise.stareater.sim.GameMode
import io.github.allwise.stareater.sim.Item
import io.github.allwise.stareater.sim.LevelGen
import io.github.allwise.stareater.sim.MoveKind
import io.github.allwise.stareater.sim.PowerUp
import io.github.allwise.stareater.sim.RunState
import io.github.allwise.stareater.ui.GameOverScreen
import io.github.allwise.stareater.ui.HelpScreen
import io.github.allwise.stareater.ui.IntroScreen
import io.github.allwise.stareater.ui.MenuScreen
import io.github.allwise.stareater.ui.OptionsScreen
import io.github.allwise.stareater.ui.PlayScreen
import io.github.allwise.stareater.ui.PocketShop
import io.github.allwise.stareater.ui.ScoresScreen
import io.github.allwise.stareater.ui.Screen
import io.github.allwise.stareater.ui.SeedScreen
import io.github.allwise.stareater.ui.SkillScreen
import io.github.allwise.stareater.ui.SkinScreen
import io.github.allwise.stareater.ui.UnlockScreen
import java.util.zip.Deflater

/**
 * Developer switches, parsed from a `key=value;key=value` string (see the README). Lets a build be
 * dropped straight into a given screen or rule set, driven by the bot, and screenshotted.
 */
class DevOptions(spec: String) {
    private val map = spec.split(';').mapNotNull { part ->
        val i = part.indexOf('=')
        if (i <= 0) null else part.substring(0, i).trim() to part.substring(i + 1).trim()
    }.toMap()

    val screen: String = map["screen"] ?: "menu"
    val level: Int = map["level"]?.toIntOrNull() ?: 1
    val move: MoveKind? = map["move"]?.let { m -> MoveKind.values().firstOrNull { it.name.equals(m, true) } }
    val mods: List<String>? = map["mods"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
    val roster: List<String>? = map["roster"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
    val boss: String? = map["boss"]
    val bot: Boolean = map["bot"] == "1"
    val auto: Boolean = map["auto"] == "1"

    /** Pretend to be a phone with a store: the demo, and a pretend purchase that goes through. */
    val trial: Boolean = map["trial"] == "1"

    /** Pretend today's daily run has already been started. */
    val dailyDone: Boolean = map["daily"] == "done"

    /** `tab=4`: which tab of the high scores to open on (0 campaign ... 4 daily, 5 seed). */
    val scoresTab: Int = map["tab"]?.toIntOrNull() ?: 0

    /** `dailyhist=8`: that many days of pretend daily scores, newest yesterday, for trying the diary. */
    val dailyHistory: Int = map["dailyhist"]?.toIntOrNull() ?: 0

    /** With `screen=over`: `full=1` fills the mode's board above the run (no initials to ask), `world=1` opens on the world's list. */
    val boardFull: Boolean = map["full"] == "1"
    val world: Boolean = map["world"] == "1"

    /** With `screen=play`: open on the pause menu. */
    val paused: Boolean = map["paused"] == "1"

    /** Pretend to be a phone: touch wording, and the tilt and vibration options a desktop does not have. */
    val phone: Boolean = map["phone"] == "1"
    val allSkills: Boolean = map["skills"] == "all"
    val dust: Int = map["dust"]?.toIntOrNull() ?: -1

    /** `wear=HALO,ROGUE`: owns and wears these skins (the constants in `Cosmetic`). `tab=` picks the shop's tab. */
    val wear: List<String> = map["wear"]?.split(',')?.map { it.trim() } ?: emptyList()

    /** `date=2027-10-31`: pretend it is that day, for the seasonal skins. */
    val date: Day? = map["date"]?.split('-')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == 3 }?.let { Day(it[0], it[1], it[2]) }
    val seed: Long = map["seed"]?.toLongOrNull() ?: 1L

    /** The seed key shown in the HUD and briefing (for screenshots); DEVRUN otherwise. */
    val key: String = map["key"]?.uppercase()?.takeIf { it.length == 6 } ?: "DEVRUN"
    val mode: GameMode = when (map["mode"]?.lowercase()) {
        "matrix" -> GameMode.MATRIX
        "flow" -> GameMode.FLOW
        "endless" -> GameMode.ENDLESS
        "daily" -> GameMode.DAILY
        else -> if (map["arcade"] == "1") GameMode.FLOW else GameMode.CAMPAIGN
    }
    val items: List<String> = map["items"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
    val won: Boolean = map["won"] == "1"
    val powers: List<String> = map["powers"]?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()
    val align: Int = map["align"]?.toIntOrNull() ?: 0

    /** Pretend every boss up to this level has been beaten (and fill a couple of saved slots). */
    val checkpoint: Int = map["checkpoint"]?.toIntOrNull() ?: 0

    /** Window size as `1600x720`, for trying out screens that are not 16:9. */
    val window: Pair<Int, Int>? = map["window"]?.split('x')?.mapNotNull { it.trim().toIntOrNull() }?.takeIf { it.size == 2 }?.let { it[0] to it[1] }
    val shots: List<Float> = map["shots"]?.split(',')?.mapNotNull { it.trim().toFloatOrNull() } ?: emptyList()
    val out: String = map["out"] ?: "."

    /** `film=4-9`: film those seconds, see [Film]. */
    val film: Pair<Float, Float>? = map["film"]?.split('-')?.mapNotNull { it.toFloatOrNull() }?.takeIf { it.size == 2 }?.let { it[0] to it[1] }
}

/** The few things only the platform can do. On desktop none of them mean anything. */
interface Platform {
    /**
     * Holds the screen in the landscape way round it has now, or lets it turn between the two again.
     * Tilt steering leans the phone about, and a level is no time for the picture to flip over. Held
     * while a level is played, free in its pause menu and on every other screen.
     */
    fun lockOrientation(locked: Boolean) {}

    /** Where the full game is bought. None on desktop. */
    val store: Store get() = Store.None

    /** Where the world leaderboards live. None on desktop. */
    val games: Games get() = Games.None
}

class PrefsStore : KeyValueStore {
    private val prefs = Gdx.app.getPreferences("stareater")
    override fun get(key: String): String? = if (prefs.contains(key)) prefs.getString(key) else null
    override fun put(key: String, value: String) { prefs.putString(key, value) }
    override fun flush() = prefs.flush()
}

class StarEaterGame(private val dev: DevOptions? = null, val platform: Platform = object : Platform {}) : ApplicationAdapter(), InputProcessor {
    lateinit var gfx: Gfx
        private set
    lateinit var profile: Profile
        private set
    lateinit var audio: Audio
        private set
    private var screen: Screen? = null
    private val point = Vector2()
    private var devTime = 0f
    private val film: Film? by lazy { dev?.film?.let { (from, to) -> Film(from, to, dev.out) } }
    private var shotIndex = 0

    val devBot: Boolean get() = dev?.bot == true
    val devAuto: Boolean get() = dev?.auto == true
    val devPaused: Boolean get() = dev?.paused == true
    val devWorld: Boolean get() = dev?.world == true

    private val store: Store by lazy { if (dev?.trial == true) PretendStore() else platform.store }

    /** The unlock's price, formatted by the store, once it has said. */
    var storePrice: String? = null
        private set

    /** The store's last word worth showing: a pending payment, no connection. Cleared by a purchase. */
    var storeNote: String? = null
        private set

    fun buyFullGame() {
        storeNote = null
        store.buy()
    }

    fun restoreFullGame() {
        storeNote = null
        store.restore()
    }

    private val games: Games by lazy { if (dev?.trial == true) PretendGames() else platform.games }

    /**
     * Starts today's daily run - the one way in, from the title screen, the seed screen and the end of a run.
     * In the demo only a few a day are allowed; past that it is the unlock page instead.
     */
    fun startDaily() {
        val today = io.github.allwise.stareater.meta.SeedKey.today()
        if (profile.dailyTriesLeft(today) <= 0) {
            go(UnlockScreen(this))
            return
        }
        profile.startedDaily(today)
        go(IntroScreen(this, io.github.allwise.stareater.meta.SeedKey.dailyRun()))
    }

    /** True where there are world leaderboards to send scores to and look at. */
    val worldBoards: Boolean get() = games.available

    /** The games service's last word worth showing: could not sign in, no connection. */
    var gamesNote: String? = null
        private set

    /** Whether the games service has the player signed in (the world lists ask again when this turns true). */
    var gamesSignedIn = false
        private set

    /** The phone's country, from its region setting: two letters that travel with a score, for the flag on the world lists. */
    val country: String = java.util.Locale.getDefault().country.uppercase().takeIf { it.length == 2 && it.all { c -> c in 'A'..'Z' } } ?: ""

    /** Sends a finished run's score to the world boards it belongs on (see [Board.forRun]), under [initials]. Nothing happens when there are none. */
    fun submitRun(run: RunState, mastered: Boolean, pure: Boolean, initials: String) {
        if (!games.available || run.score <= 0) return
        val tag = tagFor(run.level, mastered, pure, run.key, initials, country)
        for (b in Board.forRun(run)) games.submit(b, run.score, tag)
    }

    /**
     * Reads the top of a world board for one of the game's screens; the answer comes back on the game's
     * own thread. A look at today's daily board also notes the player's place on it, for the diary.
     */
    fun loadWorld(board: Board, seed: String? = null, onResult: (WorldTop) -> Unit) {
        if (!games.available) { onResult(WorldTop(emptyList(), "NO WORLD BOARD HERE")); return }
        games.loadTop(board, seed) { top ->
            Gdx.app.postRunnable {
                val mine = top.mine
                if (board == Board.DAILY && seed != null && mine != null) profile.noteDailyRank(seed, mine.rank, top.total)
                onResult(top)
            }
        }
    }

    /** Opens the service's own leaderboard: [board], or the list of all of them. */
    fun showWorldBoard(board: Board?) {
        gamesNote = null
        games.show(board)
    }

    /** True where there is a keyboard to hint at. */
    val keyHints: Boolean get() = Gdx.app.type == Application.ApplicationType.Desktop && dev?.phone != true

    /** True on a device that can be steered by tilting it. */
    val canTilt: Boolean by lazy { dev?.phone == true || Gdx.input.isPeripheralAvailable(Input.Peripheral.Accelerometer) }

    /** True where there is a motor to tap the player's fingers with. */
    val canBuzz: Boolean by lazy {
        dev?.phone == true || Gdx.input.isPeripheralAvailable(Input.Peripheral.HapticFeedback) || Gdx.input.isPeripheralAvailable(Input.Peripheral.Vibrator)
    }

    private val haptics = Haptics { ms, strength ->
        try {
            // Where the phone cannot vary the strength, it falls back to its one setting.
            Gdx.input.vibrate(ms, strength, true)
        } catch (e: Exception) {
            // No permission, no motor, an odd device: the game is fine without it.
        }
    }

    /** A feel through the vibration motor, where there is one and the player has not turned it off. */
    fun buzz(b: Buzz = Buzz.TAP) {
        if (!profile.haptics || !canBuzz) return
        haptics.play(b)
    }

    override fun create() {
        gfx = Gfx()
        gfx.resize(Gdx.graphics.width, Gdx.graphics.height)
        // Dev runs use a throwaway save so they never touch real progress.
        profile = Profile(if (dev != null) MemoryStore() else PrefsStore())
        if (dev != null) profile.screenAlign = dev.align
        profile.storeSells = store.sells
        // What an older save had already earned. Only now is it known whether this is the demo.
        profile.claimSkins()
        dev?.date?.let { d -> profile.calendar = { d } }
        if (store.sells) {
            // The store answers on its own threads; everything it says is handed to the game's.
            store.connect(object : StoreListener {
                override fun owned(full: Boolean) = Gdx.app.postRunnable {
                    if (full) storeNote = null
                    if (profile.fullGame != full) {
                        profile.fullGame = full
                        // Whatever was earned in the demo and had to wait.
                        if (full) profile.claimSkins()
                        profile.save()
                    }
                }
                override fun price(text: String) = Gdx.app.postRunnable { storePrice = text }
                override fun note(text: String) = Gdx.app.postRunnable { storeNote = text }
            })
        }
        if (games.available) {
            games.connect(object : GamesListener {
                override fun signedIn(yes: Boolean) = Gdx.app.postRunnable {
                    val first = yes && !gamesSignedIn
                    gamesSignedIn = yes
                    if (yes) gamesNote = null
                    // Scores from before the service was there, or from while it was not: the board keeps only the best.
                    if (first) for (m in GameMode.values()) {
                        // The daily board is for today's seed only: an older day's best has no business on it.
                        val best = (if (m == GameMode.DAILY) profile.dailyHistory(1).firstOrNull()?.takeIf { it.seed == io.github.allwise.stareater.meta.SeedKey.dailyNow() } else profile.topScores(m, limit = 1).firstOrNull()) ?: continue
                        games.submit(Board.of(m), best.score, tagFor(best.level, best.mastered, best.pure, best.seed, best.name, country))
                    }
                }
                override fun note(text: String) = Gdx.app.postRunnable { gamesNote = text }
            })
        }
        audio = Audio(profile, film?.let { f -> f::note })
        audio.load()
        Gdx.input.inputProcessor = this
        Gdx.input.setCatchKey(Input.Keys.BACK, true)
        if (dev != null) startDev(dev) else go(MenuScreen(this))
    }

    private fun startDev(d: DevOptions) {
        if (d.dust >= 0) profile.grantDust(d.dust)
        for (boss in 10..d.checkpoint step 10) profile.beatBoss(boss)
        if (d.dailyDone) profile.startedDaily(io.github.allwise.stareater.meta.SeedKey.today())
        for (i in 1..d.dailyHistory) {
            val day = io.github.allwise.stareater.meta.SeedKey.today() - i
            profile.recordDaily("KIM", 3000 + (i * 7919) % 9000, 3 + i % 6, (day * 86_400_000L) + 43_200_000L - 3_600_000L, io.github.allwise.stareater.meta.SeedKey.daily(day))
            // Every other day with a world place, as a look at the board would have noted it.
            if (i % 2 == 1) profile.noteDailyRank(io.github.allwise.stareater.meta.SeedKey.daily(day), 1 + i, 12 + i * 3)
        }
        if (d.checkpoint > 0) {
            profile.store(0, "STAR22")
            profile.store(2, "MQQN99")
        }
        if (d.allSkills) {
            profile.grantDust(Skill.totalCost)
            var bought = true
            while (bought) {
                bought = false
                for (s in Skill.values()) if (profile.buy(s)) bought = true
            }
        }
        profile.devWear(d.wear)
        val run = RunState(d.seed, d.key)
        run.level = d.level
        run.mode = d.mode
        if (d.mode.arcade) {
            run.arcade = Arcade(tiered = run.mode.waves).also { a -> for (p in d.powers) PowerUp.values().firstOrNull { it.name.equals(p, true) }?.let { a.grant(it) } }
            for ((i, name) in d.items.take(Item.POCKETS).withIndex()) run.pockets[i] = Item.values().firstOrNull { it.name.equals(name, true) }
        }
        val spec = if (d.boss != null) {
            LevelGen.bossLevel(d.level, kotlin.random.Random(d.seed), Enemies.byId(d.boss), d.move)
        } else if (d.move != null || d.mods != null || d.roster != null) {
            val roster = d.roster?.map { Enemies.byId(it) } ?: Enemies.roster.filter { it.minLevel <= d.level }
            LevelGen.build(d.level, d.move ?: MoveKind.GRID, d.mods ?: emptyList(), roster)
        } else null
        when (d.screen) {
            "play" -> go(PlayScreen(this, run, spec ?: IntroScreen.roll(run)))
            "intro" -> go(IntroScreen(this, run, spec))
            "over" -> {
                val over = RunState(d.seed, "STAR22")
                over.mode = d.mode
                over.won = d.won
                if (d.mode.arcade) over.arcade = Arcade(tiered = d.mode.waves)
                over.level = 9; over.score = 12340; over.dust = 87f; over.starsEaten = 64; over.bestCombo = 6
                profile.addScore("ACE", 30000, 12, true, 1L, "MQQN99")
                profile.addScore("BOB", 9000, 6, false, 2L, "STAR22")
                if (d.boardFull) for (i in 0 until Profile.BOARD_SIZE) profile.addScore("AC$i", 40000 - i * 2000, 14, false, 3L + i, "MQQN99", d.mode)
                go(GameOverScreen(this, over))
            }
            "skills" -> go(SkillScreen(this))
            "skins" -> go(SkinScreen(this, d.scoresTab))
            "scores" -> {
                val names = listOf("KIM", "ACE", "ZED", "BOB", "EVE", "SAM", "MAX")
                for ((i, n) in names.withIndex()) profile.addScore(n, 42000 - i * 5300, 14 - i, i % 2 == 0, i.toLong(), if (i % 3 == 0) "STAR22" else "MQQN99")
                profile.lastSeed = "STAR22"
                go(ScoresScreen(this, d.scoresTab))
            }
            "help" -> go(HelpScreen(this))
            "options" -> go(OptionsScreen(this))
            "unlock" -> go(UnlockScreen(this, if (d.won) run.also { it.level = 11 } else null))
            "pack" -> go(PocketShop(this, run.also { it.level = 1 }, pitStop = false))
            "pitstop" -> go(PocketShop(this, run.also { it.dust = if (d.dust >= 0) d.dust.toFloat() else 180f }, pitStop = true))
            "seed" -> {
                profile.addScore("KIM", 8200, 7, false, 1L, "STAR22")
                profile.addScore("ACE", 15100, 11, true, 2L, "STAR22")
                profile.lastSeed = "STAR22"
                go(SeedScreen(this))
            }
            "more" -> go(MenuScreen(this, more = true))
            else -> go(MenuScreen(this))
        }
    }

    fun go(next: Screen) {
        screen = next
        platform.lockOrientation(next is PlayScreen)
        // The picture slides to one side only for the level itself, to leave a bar for the thumb.
        // Every other screen sits in the middle of the window, and its backdrop runs out to the edges.
        gfx.align = if (next is PlayScreen) profile.screenAlign else 0
        next.show()
    }

    override fun resize(width: Int, height: Int) {
        if (width > 0 && height > 0) gfx.resize(width, height)
    }

    override fun render() {
        // Dev runs step at a fixed rate so bot runs and screenshots are repeatable.
        val dt = if (dev != null) 1f / 60f else minOf(Gdx.graphics.deltaTime, 1f / 30f)
        audio.update(dt)
        haptics.update(dt)
        // Beside the field the bars are black, so its edges - which wrap - stay plain to see. The pause
        // menu is a menu like the others: centred, on the plain background.
        val s = screen
        if (s is PlayScreen && !s.isPaused) ScreenUtils.clear(0f, 0f, 0f, 1f) else ScreenUtils.clear(Pal.BG)
        gfx.begin()
        screen?.render(dt)
        gfx.overlay()
        screen?.overlay()
        gfx.end()
        if (dev != null) devFrame(dev, dt)
        film?.frame(dt)
    }

    private fun devFrame(d: DevOptions, dt: Float) {
        devTime += dt
        if (shotIndex < d.shots.size && devTime >= d.shots[shotIndex]) {
            val pm = Pixmap.createFromFrameBuffer(0, 0, Gdx.graphics.backBufferWidth, Gdx.graphics.backBufferHeight)
            // The framebuffer's alpha channel is leftover blend state, not coverage: make the shot opaque.
            val px = pm.pixels
            for (i in 3 until px.limit() step 4) px.put(i, 0xFF.toByte())
            PixmapIO.writePNG(Gdx.files.absolute("${d.out}/shot_$shotIndex.png"), pm, Deflater.DEFAULT_COMPRESSION, true)
            pm.dispose()
            shotIndex++
            if (shotIndex >= d.shots.size) Gdx.app.exit()
        }
    }

    override fun pause() {
        if (::profile.isInitialized) profile.save()
        if (::audio.isInitialized) audio.pause()
        // Fingers still down as the app goes away are never reported as lifted.
        screen?.touchCancelled()
        (screen as? PlayScreen)?.pauseGame()
    }

    override fun resume() {
        if (::audio.isInitialized) audio.resume()
    }

    override fun dispose() {
        film?.close()
        audio.dispose()
        gfx.dispose()
    }

    // --- Input: translate to canvas coordinates and hand to the current screen --------------

    private fun canvas(x: Int, y: Int): Vector2 = gfx.viewport.unproject(point.set(x.toFloat(), y.toFloat()))

    override fun keyDown(keycode: Int): Boolean {
        if (keycode == Input.Keys.F11) {
            if (Gdx.graphics.isFullscreen) Gdx.graphics.setWindowedMode(1280, 720)
            else Gdx.graphics.setFullscreenMode(Gdx.graphics.displayMode)
            return true
        }
        if (keycode == Input.Keys.M && screen?.typing != true) {
            audio.toggleMusic()
            return true
        }
        return screen?.keyDown(keycode) ?: false
    }
    override fun keyUp(keycode: Int): Boolean { screen?.keyUp(keycode); return true }
    override fun keyTyped(character: Char): Boolean { screen?.keyTyped(character); return true }

    override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        val p = canvas(screenX, screenY)
        screen?.touchDown(p.x, p.y, pointer)
        return true
    }

    override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        val p = canvas(screenX, screenY)
        screen?.touchUp(p.x, p.y, pointer)
        return true
    }

    override fun touchCancelled(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        // libGDX names one finger here even when several were down, so this always means all of them.
        screen?.touchCancelled()
        return true
    }

    override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
        val p = canvas(screenX, screenY)
        screen?.touchDragged(p.x, p.y, pointer)
        return true
    }

    override fun mouseMoved(screenX: Int, screenY: Int): Boolean {
        val p = canvas(screenX, screenY)
        screen?.mouseMoved(p.x, p.y)
        return true
    }

    override fun scrolled(amountX: Float, amountY: Float): Boolean = false

}
