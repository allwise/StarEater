package io.github.allwise.stareater.sim

import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * One level in progress. Pure simulation: no rendering, no input devices, no files. Feed it an
 * [InputState] every frame and read its entities and [fx] back out.
 */
class World(val spec: LevelSpec, val loadout: Loadout, val run: RunState, seed: Long) {
    enum class Phase { PLAYING, CLEARED, DEAD }

    val rng = Random(seed)
    val cols = spec.width
    val rows = spec.height
    val w = cols.toFloat()
    val h = rows.toFloat()

    val movement: Movement = Movement.create(spec.move)
    val rules: List<Rule> = spec.modifiers.map { Rules.byId(it).create() }

    val player = Player()
    val enemies = ArrayList<Enemy>()
    val stars = ArrayList<Star>()
    val meteors = ArrayList<Meteor>()
    val wells = ArrayList<Well>()
    val tail = ArrayList<Pt>()
    val walls = BooleanArray(cols * rows)
    val fx = ArrayList<Fx>()
    val flares = ArrayList<Flare>()
    val capsules = ArrayList<Capsule>()
    var decoy: Decoy? = null
    var sun: Sun? = null

    /** The big one, on boss levels. */
    var boss: Enemy? = null

    // --- Knobs that rules turn -------------------------------------------------------------
    var hasWalls = false
    var fogRadius = 0f
    var playerWrapX = true
    var playerWrapY = spec.move != MoveKind.SCROLL
    var enemiesWrap = false
    var restless = false
    var tailActive = false

    /** Set by Shy Stars: stars back away, and a star magnet has a fight on its hands. */
    var shyStars = false

    /** Seconds of Overdrive left, from the button or from a pocket. */
    var overdrive = 0f
        private set

    /** Seconds the enemies stay dazzled by a flare: they have lost you and are milling about. */
    var dazzle = 0f
        private set

    /** How fast the player is right now, relative to a bare ship. */
    val playerSpeed: Float
        get() = loadout.speed * (if (overdrive > 0f) OVERDRIVE_BOOST else max(1f, arcade?.boost ?: 1f))

    /** True while any kind of Overdrive is running, for the presentation layer. */
    val boosting: Boolean get() = overdrive > 0f || (arcade?.boost ?: 1f) >= OVERDRIVE_BOOST

    /** Seconds on the Countdown clock, or negative when there is no clock. */
    var timeLeft = -1f

    /** Arcade runs collect their kit off the field; null in a normal run. */
    val arcade: Arcade? = run.arcade

    // --- Edge block ------------------------------------------------------------------------
    /** Seconds of warning left before the edges shut. */
    var sealWarn = 0f
        private set

    /** Seconds the edges stay shut, counted once the warning is over. */
    var sealTime = 0f
        private set
    var sealWarnTotal = 1f
        private set
    var sealTotal = 1f
        private set

    /** True while an edge block is anywhere between its first warning and reopening. */
    val sealing: Boolean get() = sealWarn > 0f || sealTime > 0f

    /** True while the edges are actually shut. */
    val sealed: Boolean get() = sealWarn <= 0f && sealTime > 0f
    private var openWrapX = true
    private var openWrapY = true

    /** Whether the field wraps top-to-bottom at all. The scroller only wraps sideways. */
    val wrapY = spec.move != MoveKind.SCROLL

    // --- Live state ------------------------------------------------------------------------
    var phase = Phase.PLAYING
    var phaseTime = 0f
    var time = 0f
    var collected = 0
    var combo = 1
    var comboTimer = 0f

    /** How long the combo has stood at x9 or more, unbroken. */
    private var topTime = 0f
    var scroll = 0f
    var iq = spec.iqBase
    var speedMul = 1f
    private var spawnTimer = spec.spawnInterval
    private var capsuleTimer = FIRST_CAPSULE
    private var spotX = 0.5f
    private var spotY = 0.5f

    /** What the enemies are chasing: you, or your Wrap Echo. */
    val targetX: Float get() = decoy?.x ?: player.x
    val targetY: Float get() = decoy?.y ?: player.y

    /**
     * How long the combo holds without another star. In the daily it is shorter the higher the combo
     * ([DAILY_COMBO_SHRINK]), and running out only knocks it down one step ([slides]), so the top is
     * hard to hold but a slip is not the end of it.
     */
    val comboWindow: Float get() = COMBO_WINDOW * loadout.comboTime / (if (slides) 1f + DAILY_COMBO_SHRINK * (combo - 1) else 1f)

    /** True where a combo that runs out slides down a step instead of dropping straight back to 1. */
    val slides: Boolean get() = run.mode == GameMode.DAILY

    /** The highest combo there is: [MAX_COMBO], except in the daily, where it starts at 5 and grows by one each level. */
    val maxCombo: Int get() = if (run.mode == GameMode.DAILY) DAILY_COMBO_BASE + run.level else MAX_COMBO

    /** Score for clearing this level. Bosses pay out properly. */
    val clearBonus: Int get() = if (spec.boss != null) 500 * (spec.number / LevelSpec.BOSS_EVERY) else 50 * spec.number

    init {
        if (spec.move == MoveKind.SCROLL) player.place(cols / 2 + 0.5f, 3.5f)
        else player.place(cols / 2 + 0.5f, rows / 2 + 0.5f)
        // Shields from the kit, plus any shield cells still switched on from earlier in the run.
        player.shields = loadout.shields + run.shieldCells
        // A level that starts with a shield on level 2 (only ever a developer switch) starts invincible too.
        arcade?.let { if (it.level(PowerUp.SHIELD) == 2) player.invuln = it.left(PowerUp.SHIELD) }
        movement.setup(this)
        for (r in rules) r.setup(this)
        repeat(spec.starsOnField) { spawnStar(initial = true) }
        repeat(spec.enemyStart) { spawnEnemy(1.6f) }
        spec.boss?.let {
            pickSpawnSpot()
            boss = spawnEnemyAt(it, spotX, spotY, 2.6f)
        }
    }

    // ----------------------------------------------------------------------------------------
    // Frame update
    // ----------------------------------------------------------------------------------------

    fun update(dt: Float, input: InputState) {
        if (phase != Phase.PLAYING) {
            phaseTime += dt
            player.tick(dt)
            for (e in enemies) e.tick(dt)
            return
        }
        time += dt
        run.time += dt
        iq = min(1f, spec.iqBase + time * spec.iqRamp)
        speedMul = 1f + min(spec.speedRampMax, time * spec.speedRamp)

        val p = player
        p.invuln = max(0f, p.invuln - dt)
        p.boostCd = max(0f, p.boostCd - dt)
        p.echoCd = max(0f, p.echoCd - dt)
        overdrive = max(0f, overdrive - dt)
        dazzle = max(0f, dazzle - dt)
        updateFlares(dt)
        if (loadout.shieldRegen && p.shields < loadout.shields) {
            p.shieldRegen += dt
            if (p.shieldRegen >= SHIELD_REGEN_TIME) {
                p.shieldRegen = 0f
                p.shields++
            }
        }

        arcade?.let { updateArcade(it, dt) }
        updateSeal(dt)
        movement.updatePlayer(this, input, dt)
        for (i in input.slots.indices) if (input.slots[i]) press(i)
        p.tick(dt)

        refreshFlow()
        movement.updateWorld(this, dt)
        for (r in rules) {
            r.update(this, dt)
            if (phase != Phase.PLAYING) return
        }
        updateMeteors(dt)
        if (phase != Phase.PLAYING) return

        decoy?.let {
            it.life -= dt
            if (it.life <= 0f) decoy = null
        }

        updateStars(dt)
        updateCapsules(dt)
        direct(dt)
        updateEnemies(dt)

        if (comboTimer > 0f) {
            comboTimer -= dt
            if (comboTimer <= 0f) {
                if (slides && combo > 2) {
                    combo--
                    comboTimer = comboWindow
                } else combo = 1
            }
        }
        topTime = if (combo >= MAX_COMBO) topTime + dt else 0f
        run.topComboTime = max(run.topComboTime, topTime)

        if (phase == Phase.PLAYING && collected >= spec.quota && run.mode.waves) {
            // Endless never clears: the quota is a wave, and each wave leaves the level harder.
            run.score += clearBonus
            run.dust += (3 + spec.number) * loadout.dustMul
            run.level++
            LevelGen.scale(spec, run.level)
            collected = 0
            dropsLeft = DAILY_DROPS_PER_WAVE
            fx += Fx.Wave(run.level)
        } else if (phase == Phase.PLAYING && collected >= spec.quota) {
            phase = Phase.CLEARED
            phaseTime = 0f
            run.score += clearBonus
            run.dust += (3 + spec.number) * loadout.dustMul * (if (spec.boss != null) 3f else 1f)
            boss?.let {
                fx += Fx.BossDead(it.x, it.y)
                enemies.remove(it)
                boss = null
            }
            // Whatever the boss had locked dies with it.
            sealWarn = 0f
            sealTime = 0f
            fx += Fx.Cleared()
        }
    }

    // ----------------------------------------------------------------------------------------
    // Geometry
    // ----------------------------------------------------------------------------------------

    /** Signed x distance from [from] to [to]: the wrapped shortest way if [wrap], else the plain way. */
    fun dx(from: Float, to: Float, wrap: Boolean): Float = if (wrap) Geo.wrapDelta(to - from, w) else to - from

    fun dy(from: Float, to: Float, wrap: Boolean): Float = if (wrap && wrapY) Geo.wrapDelta(to - from, h) else to - from

    /** Distance across the torus. Used for anything physical: touching, pickup, blast radius. */
    fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float = hypot(dx(ax, bx, true), dy(ay, by, true))

    fun isWall(cx: Int, cy: Int): Boolean = hasWalls && walls[Math.floorMod(cy, rows) * cols + Math.floorMod(cx, cols)]

    fun isWallAt(x: Float, y: Float): Boolean = isWall(floor(x).toInt(), floor(y).toInt())

    private fun boxHitsWall(cx: Float, cy: Float, half: Float): Boolean {
        val x0 = floor(cx - half).toInt()
        val x1 = floor(cx + half).toInt()
        val y0 = floor(cy - half).toInt()
        val y1 = floor(cy + half).toInt()
        for (ty in y0..y1) for (tx in x0..x1) if (isWall(tx, ty)) return true
        return false
    }

    /**
     * Moves a body by a small delta, sliding along walls and field edges.
     * Returns a bitmask: 1 = stopped horizontally, 2 = stopped vertically.
     */
    fun moveBody(b: Body, ddx: Float, ddy: Float, radius: Float, wrapX: Boolean, wrapYAxis: Boolean): Int {
        var hit = 0
        val half = radius * 0.85f
        // A body that somehow starts inside a wall is allowed to walk out rather than being glued in.
        val solid = hasWalls && !boxHitsWall(b.x, b.y, half)
        var nx = b.x + ddx
        if (wrapX) nx = Geo.wrap(nx, w)
        else if (nx < radius) { nx = radius; hit = hit or 1 }
        else if (nx > w - radius) { nx = w - radius; hit = hit or 1 }
        if (solid && boxHitsWall(nx, b.y, half)) { nx = b.x; hit = hit or 1 }
        b.x = nx

        var ny = b.y + ddy
        if (wrapYAxis && wrapY) ny = Geo.wrap(ny, h)
        else if (ny < radius) { ny = radius; hit = hit or 2 }
        else if (ny > h - radius) { ny = h - radius; hit = hit or 2 }
        if (solid && boxHitsWall(b.x, ny, half)) { ny = b.y; hit = hit or 2 }
        b.y = ny
        b.px = b.x; b.py = b.y; b.tween = 1f
        return hit
    }

    // ----------------------------------------------------------------------------------------
    // Pathfinding (only when there are walls)
    // ----------------------------------------------------------------------------------------

    private var flowCell = -1
    private val flow = IntArray(cols * rows)
    private val flowWrapped = IntArray(cols * rows)
    private val bfsQueue = IntArray(cols * rows)

    private fun refreshFlow() {
        if (!hasWalls) return
        val cell = floor(player.y).toInt().coerceIn(0, rows - 1) * cols + floor(player.x).toInt().coerceIn(0, cols - 1)
        if (cell == flowCell) return
        flowCell = cell
        bfs(flow, cell, false)
        bfs(flowWrapped, cell, true)
    }

    private fun bfs(out: IntArray, start: Int, wrap: Boolean) {
        out.fill(UNREACHABLE)
        var head = 0
        var tailIdx = 0
        out[start] = 0
        bfsQueue[tailIdx++] = start
        while (head < tailIdx) {
            val c = bfsQueue[head++]
            val cx = c % cols
            val cy = c / cols
            for (d in DIRS) {
                var nx = cx + d.dx
                var ny = cy + d.dy
                if (nx < 0 || nx >= cols) { if (!wrap) continue; nx = Math.floorMod(nx, cols) }
                if (ny < 0 || ny >= rows) { if (!wrap) continue; ny = Math.floorMod(ny, rows) }
                val n = ny * cols + nx
                if (walls[n] || out[n] != UNREACHABLE) continue
                out[n] = out[c] + 1
                bfsQueue[tailIdx++] = n
            }
        }
    }

    /** Points the enemy's desire down the flow field towards the player, if that beats going direct. */
    fun flowSteer(e: Enemy) {
        if (flowCell < 0) return
        val field = if (e.wraps) flowWrapped else flow
        val cx = floor(e.x).toInt().coerceIn(0, cols - 1)
        val cy = floor(e.y).toInt().coerceIn(0, rows - 1)
        val here = field[cy * cols + cx]
        if (here <= 1 || here == UNREACHABLE) return
        var best = here
        var bx = 0
        var by = 0
        for (d in DIRS) {
            var nx = cx + d.dx
            var ny = cy + d.dy
            if (nx < 0 || nx >= cols) { if (!e.wraps) continue; nx = Math.floorMod(nx, cols) }
            if (ny < 0 || ny >= rows) { if (!e.wraps || !wrapY) continue; ny = Math.floorMod(ny, rows) }
            val v = field[ny * cols + nx]
            if (v < best) { best = v; bx = d.dx; by = d.dy }
        }
        if (bx == 0 && by == 0) return
        e.desireX = (cx + bx + 0.5f) - e.x
        e.desireY = (cy + by + 0.5f) - e.y
    }

    // ----------------------------------------------------------------------------------------
    // Stars
    // ----------------------------------------------------------------------------------------

    fun spawnStar(initial: Boolean = false) {
        val s = Star(rollStarType())
        if (spec.move == MoveKind.SCROLL) {
            val x = 0.5f + rng.nextInt(cols)
            val y = if (initial) h * 0.35f + rng.nextFloat() * h * 0.65f else h + 0.6f
            s.place(x, y)
            if (s.type == StarType.COMET) s.vx = if (rng.nextBoolean()) 2.2f else -2.2f
        } else if (spec.move == MoveKind.ORBIT && sun != null) {
            // Stars ride circular orbits, slower the further out they are.
            val centre = sun!!
            val maxR = min(w, h) / 2f - 1.5f
            var bestScore = -1f
            for (attempt in 0 until 12) {
                val r = 3f + rng.nextFloat() * (maxR - 3f)
                val a = rng.nextFloat() * 6.2832f
                val x = centre.x + kotlin.math.cos(a) * r
                val y = centre.y + kotlin.math.sin(a) * r
                var score = min(dist(x, y, player.x, player.y), 6f)
                for (o in stars) score = min(score, dist(x, y, o.x, o.y) + 2f)
                if (score > bestScore) { bestScore = score; s.orbitR = r; s.orbitA = a; s.place(x, y) }
                if (score >= 4f) break
            }
            // Comets go round the wrong way, and faster.
            val spin = if (s.type == StarType.COMET) -1.8f else 1f
            s.orbitW = kotlin.math.sqrt(centre.gm / (s.orbitR * s.orbitR * s.orbitR)) * 0.55f * spin
        } else {
            var bx = 0.5f
            var by = 0.5f
            var bestScore = -1f
            for (attempt in 0 until 24) {
                val cx = rng.nextInt(cols)
                val cy = rng.nextInt(rows)
                if (isWall(cx, cy)) continue
                val x = cx + 0.5f
                val y = cy + 0.5f
                var score = min(dist(x, y, player.x, player.y), 6f)
                for (o in stars) score = min(score, dist(x, y, o.x, o.y) + 2f)
                if (score > bestScore) { bestScore = score; bx = x; by = y }
                if (score >= 4f) break
            }
            s.place(bx, by)
            if (s.type == StarType.COMET) {
                val a = rng.nextFloat() * 6.2832f
                val sp = 2.4f + rng.nextFloat()
                s.vx = kotlin.math.cos(a) * sp
                s.vy = kotlin.math.sin(a) * sp
            }
        }
        if (s.type == StarType.NOVA) s.ttl = 8f
        for (r in rules) r.onStarSpawn(this, s)
        stars += s
    }

    private fun rollStarType(): StarType {
        val types = StarType.values()
        var total = 0f
        for (t in types) total += starWeight(t)
        var r = rng.nextFloat() * total
        for (t in types) {
            r -= starWeight(t)
            if (r <= 0f) return t
        }
        return StarType.COMMON
    }

    private fun starWeight(t: StarType): Float {
        val base = spec.starWeights[t.ordinal]
        return if (t == StarType.COMMON) base else base * (1f + loadout.luck)
    }

    private fun updateStars(dt: Float) {
        val p = player
        var i = stars.size - 1
        while (i >= 0) {
            val s = stars[i]
            s.age += dt
            if (s.vx != 0f || s.vy != 0f) {
                s.x = Geo.wrap(s.x + s.vx * dt, w)
                if (wrapY) s.y = Geo.wrap(s.y + s.vy * dt, h)
            }
            val d = dist(s.x, s.y, p.x, p.y)
            if (s.pulled && d > 0.01f) {
                // A Star Pull: straight to the player, whatever it was doing.
                s.orbitR = 0f
                s.vx = 0f; s.vy = 0f
                val step = min(d, PULL_SPEED * dt)
                s.x = Geo.wrap(s.x + dx(s.x, p.x, true) / d * step, w)
                s.y += dy(s.y, p.y, true) / d * step
                if (wrapY) s.y = Geo.wrap(s.y, h)
            } else if (loadout.magnet > 0f && s.lit && d < loadout.magnet && d > 0.01f) {
                s.orbitR = 0f // the maw's pull beats the orbit
                val pull = magnetPull(s, d) * dt
                s.x = Geo.wrap(s.x + dx(s.x, p.x, true) / d * pull, w)
                s.y += dy(s.y, p.y, true) / d * pull
                if (wrapY) s.y = Geo.wrap(s.y, h)
            } else if (hasWalls && s.vx == 0f && s.vy == 0f && isWallAt(s.x, s.y)) {
                freeFromWall(s, dt)
            }
            if (s.ttl > 0f && s.age >= s.ttl) {
                fx += Fx.StarLost(s.x, s.y)
                stars.removeAt(i)
            } else if ((s.lit || s.pulled) && d < PICKUP) {
                stars.removeAt(i)
                eat(s)
            }
            i--
        }
        if (spec.move != MoveKind.SCROLL) {
            while (stars.size < spec.starsOnField) spawnStar()
        }
    }

    /**
     * A magnet pulls stars straight through wreckage. If it lets go halfway (it ran out, or you flew
     * off), the star would sit in the wall where nobody can reach it: it slides out to the nearest open tile.
     */
    private fun freeFromWall(s: Star, dt: Float) {
        val cx = floor(s.x).toInt()
        val cy = floor(s.y).toInt()
        var best = Float.MAX_VALUE
        var ox = 0f
        var oy = 0f
        for (ty in cy - WALL_ESCAPE..cy + WALL_ESCAPE) for (tx in cx - WALL_ESCAPE..cx + WALL_ESCAPE) {
            if (isWall(tx, ty)) continue
            val dx = tx + 0.5f - s.x
            val dy = ty + 0.5f - s.y
            val d = hypot(dx, dy)
            if (d < best) { best = d; ox = dx; oy = dy }
        }
        if (best == Float.MAX_VALUE) return
        val k = min(1f, WALL_ESCAPE_SPEED * dt / best)
        s.x = Geo.wrap(s.x + ox * k, w)
        s.y = Geo.wrap(s.y + oy * k, h)
    }

    /**
     * How fast the star magnet reels a star in, in tiles per second. Against a shy star both forces
     * are at work and you can see it: out in the far half of the magnet's reach the star still backs
     * away, only more slowly; get within half the reach and the pull wins, harder the closer it is.
     */
    private fun magnetPull(s: Star, d: Float): Float {
        if (!shyStars) return (3f + 9f * (1f - d / loadout.magnet)) * loadout.magnetPower
        val flee = ShyStarsRule.flee(d)
        val grip = loadout.magnet * SHY_GRIP
        return if (d > grip) flee * (0.45f + 0.55f * (loadout.magnet - d) / (loadout.magnet - grip))
        else flee + 1.5f + 6f * (1f - d / grip)
    }

    private fun eat(s: Star) {
        val before = combo
        combo = if (comboTimer > 0f) min(maxCombo, combo + 1) else 1
        comboTimer = comboWindow
        run.bestCombo = max(run.bestCombo, combo)
        val points = (s.type.value * 10 * combo * (1f + 0.15f * (spec.number - 1))).toInt()
        collected++
        run.score += points
        run.starsEaten++
        run.dust += s.type.value * loadout.dustMul
        if (loadout.nova) player.novaCharge = min(NOVA_COST, player.novaCharge + 1)
        fx += Fx.StarEaten(s.x, s.y, s.type, points, combo, combo == maxCombo && before < combo)
        boss?.let {
            it.hurt = 0.45f
            fx += Fx.BossHit(s.x, s.y, it.x, it.y)
        }
        if (s.type == StarType.NOVA) shockwave(s.x, s.y, 6f, 2.5f)
        for (r in rules) r.onStarEaten(this, s)
    }

    // ----------------------------------------------------------------------------------------
    // Enemies
    // ----------------------------------------------------------------------------------------

    /** Speed of an enemy right now, in tiles per second. */
    fun speedOf(e: Enemy): Float =
        spec.enemySpeed * speedMul * e.type.speed * e.pace * movement.enemySpeedFactor * (if (e.slow > 0f) 0.45f else 1f)

    /** The director: enemies start single and keep arriving until the level's cap. */
    private fun direct(dt: Float) {
        spawnTimer -= dt
        if (spawnTimer > 0f) return
        spawnTimer = spec.spawnInterval
        if (enemies.count { it.type.inRoster } < spec.enemyMax) spawnEnemy(1.4f)
    }

    private fun spawnEnemy(warmup: Float) {
        var total = 0f
        for (t in spec.roster) total += t.weight
        var r = rng.nextFloat() * total
        var type = spec.roster.last()
        for (t in spec.roster) {
            r -= t.weight
            if (r <= 0f) { type = t; break }
        }
        pickSpawnSpot()
        spawnEnemyAt(type, spotX, spotY, warmup)
    }

    /** Finds somewhere fair for an enemy to appear: off at a distance, but not half a galaxy away. */
    private fun pickSpawnSpot() {
        var bx = 0.5f
        var by = 0.5f
        if (spec.move == MoveKind.SCROLL) {
            // Mostly from ahead; from behind if the player is hugging the top.
            by = if (player.y > h - 4.5f) 0.5f else h - 0.5f
            var best = -1f
            for (attempt in 0 until 8) {
                val x = 0.5f + rng.nextInt(cols)
                val d = kotlin.math.abs(x - player.x)
                if (d > best) { best = d; bx = x }
                if (d > 6f) break
            }
        } else {
            var best = -1f
            for (attempt in 0 until 30) {
                val cx = rng.nextInt(cols)
                val cy = rng.nextInt(rows)
                if (isWall(cx, cy)) continue
                val x = cx + 0.5f
                val y = cy + 0.5f
                val d = dist(x, y, player.x, player.y)
                // Ideal is 9 to 15 tiles out; nearer is unfair, further is a long boring walk.
                var score = if (d > 15f) 15f - (d - 15f) * 0.5f else d
                if (enemies.any { dist(x, y, it.x, it.y) < 1.5f }) score *= 0.3f
                sun?.let { if (dist(x, y, it.x, it.y) < it.radius + 2f) score = -1f }
                if (score > best) { best = score; bx = x; by = y }
                if (d in 9f..15f && score > 0f) break
            }
        }
        spotX = bx
        spotY = by
    }

    fun spawnEnemyAt(type: EnemyType, x: Float, y: Float, warmup: Float): Enemy {
        val e = Enemy(type)
        e.place(x, y)
        e.spawnT = warmup
        e.wraps = (type.wrapAware || enemiesWrap) && !sealed
        e.seed = rng.nextFloat() * 100f
        type.init(this, e)
        enemies += e
        fx += Fx.EnemySpawn(x, y)
        return e
    }

    private fun updateEnemies(dt: Float) {
        val p = player
        var i = enemies.size - 1
        while (i >= 0) {
            val e = enemies[i]
            e.tick(dt)
            if (e.slow > 0f) e.slow -= dt
            if (e.hurt > 0f) e.hurt -= dt
            if (e.life > 0f) {
                e.life -= dt
                if (e.life <= 0f) {
                    fx += Fx.EnemyGone(e.x, e.y)
                    enemies.removeAt(i)
                    i--
                    continue
                }
            }
            if (e.spawnT > 0f) {
                e.spawnT -= dt
            } else if (e.stun > 0f) {
                e.stun -= dt
                e.vx = 0f; e.vy = 0f
            } else {
                if (dazzle > 0f && !e.type.boss && !e.ballistic) {
                    // Dazzled: no idea where you are. Mill about slowly until it wears off.
                    val a = time * 1.3f + e.seed
                    e.desireX = kotlin.math.cos(a)
                    e.desireY = kotlin.math.sin(a)
                    e.pace = 0.4f
                } else {
                    e.type.think(this, e, dt)
                }
                movement.moveEnemy(this, e, dt)
                if (dist(e.x, e.y, p.x, p.y) < PLAYER_RADIUS + e.radius) hitPlayer()
            }
            i--
        }
    }

    fun stun(e: Enemy, seconds: Float) {
        if (e.spawnT > 0f) return
        if (e.type.boss) {
            // Too big to stop; it only slows down.
            if (e.slow <= 0f) fx += Fx.Stun(e.x, e.y)
            e.slow = max(e.slow, seconds)
            return
        }
        if (e.stun <= 0f) fx += Fx.Stun(e.x, e.y)
        e.stun = max(e.stun, seconds)
    }

    // ----------------------------------------------------------------------------------------
    // Meteors
    // ----------------------------------------------------------------------------------------

    /** Schedules a rock to sweep a row or column after a warning. */
    fun callMeteor(horizontal: Boolean, line: Int, dir: Int = if (rng.nextBoolean()) 1 else -1) {
        val span = if (horizontal) w else h
        val wrapped = Math.floorMod(line, if (horizontal) rows else cols)
        meteors += Meteor(horizontal, wrapped, dir, METEOR_WARN, if (dir > 0) -1f else span + 1f)
        fx += Fx.MeteorWarn()
    }

    private fun updateMeteors(dt: Float) {
        var i = meteors.size - 1
        while (i >= 0) {
            val m = meteors[i]
            if (m.warn > 0f) {
                m.warn -= dt
            } else {
                m.pos += m.dir * METEOR_SPEED * dt
                val span = if (m.horizontal) w else h
                if (m.pos < -1.5f || m.pos > span + 1.5f) {
                    meteors.removeAt(i)
                } else {
                    if (hypot(player.x - m.x, player.y - m.y) < 0.75f) hitPlayer()
                    // Rocks are not picky about who they flatten.
                    for (e in enemies) {
                        if (e.active && !e.type.boss && hypot(e.x - m.x, e.y - m.y) < 0.75f) stun(e, 2.5f)
                    }
                }
            }
            i--
        }
    }

    /** Stuns every enemy within [radius] of a point. */
    fun shockwave(x: Float, y: Float, radius: Float, seconds: Float) {
        for (e in enemies) if (dist(x, y, e.x, e.y) <= radius) stun(e, seconds)
        fx += Fx.Nova(x, y, radius)
    }

    // ----------------------------------------------------------------------------------------
    // Player
    // ----------------------------------------------------------------------------------------

    /**
     * The player takes a hit. A [fatal] one - a black hole - goes straight through shields and any
     * moment of invulnerability; only a Second Wind cheats it.
     */
    fun hitPlayer(fatal: Boolean = false) {
        val p = player
        if (phase != Phase.PLAYING || (p.invuln > 0f && !fatal)) return
        combo = 1
        comboTimer = 0f
        when {
            p.shields > 0 && !fatal -> {
                p.shields--
                p.shieldRegen = 0f
                // Which shield took it? The one on a clock goes first; a shield cell is kept for last.
                val a = arcade
                if (a != null && a.active(PowerUp.SHIELD)) a.spend(PowerUp.SHIELD)
                else if (run.shieldCells > 0) run.shieldCells--
                p.invuln = 1.6f
                fx += Fx.ShieldHit(p.x, p.y)
                shockwave(p.x, p.y, 3.5f, 1.3f)
            }
            loadout.secondWind && !run.secondWindUsed -> {
                run.secondWindUsed = true
                p.invuln = 2.6f
                fx += Fx.Revive(p.x, p.y)
                shockwave(p.x, p.y, 9f, 2.8f)
            }
            else -> {
                phase = Phase.DEAD
                phaseTime = 0f
                fx += Fx.Death(p.x, p.y)
            }
        }
    }

    /** Called by the movement whenever the player crosses an edge. */
    fun onPlayerWrap(fromX: Float, fromY: Float) {
        val p = player
        fx += Fx.Wrap(fromX, fromY, p.x, p.y)
        if (loadout.echo && p.echoCd <= 0f) {
            decoy = Decoy(fromX, fromY, ECHO_TIME)
            p.echoCd = ECHO_COOLDOWN
        }
    }

    // ----------------------------------------------------------------------------------------
    // Buttons: Overdrive and the Nova in the campaign, the three pockets everywhere else
    // ----------------------------------------------------------------------------------------

    private fun press(slot: Int) {
        if (run.mode.arcade) useItem(slot)
        else when (slot) {
            0 -> overdriveButton()
            1 -> nova()
        }
    }

    /** Seconds Overdrive runs for from the button, and seconds from pressing it to being able to again. */
    val overdriveTime: Float get() = OVERDRIVE_TIME + loadout.overdriveBonus
    val overdriveCooldown: Float get() = overdriveTime + OVERDRIVE_REST * loadout.overdriveCdMul

    private fun overdriveButton() {
        val p = player
        if (!loadout.overdrive || p.boostCd > 0f) return
        overdrive = overdriveTime
        p.boostCd = overdriveCooldown
        fx += Fx.Overdrive(p.x, p.y)
    }

    private fun nova() {
        val p = player
        if (!loadout.nova || p.novaCharge < NOVA_COST) return
        p.novaCharge = 0
        shockwave(p.x, p.y, 7.5f, 3f)
        meteors.clear()
    }

    /** Uses whatever is in a pocket. One tap, one use, gone. */
    fun useItem(slot: Int) {
        val item = run.pockets.getOrNull(slot) ?: return
        val p = player
        run.pockets[slot] = null
        run.itemsUsed++
        when (item) {
            Item.OVERDRIVE -> {
                overdrive = max(overdrive, OVERDRIVE_TIME)
                fx += Fx.Overdrive(p.x, p.y)
            }
            Item.STUN -> {
                shockwave(p.x, p.y, 7.5f, 3f)
                meteors.clear()
            }
            Item.WIPE -> {
                var i = enemies.size - 1
                while (i >= 0) {
                    val e = enemies[i]
                    if (e.type.boss) {
                        stun(e, 4f)
                    } else {
                        fx += Fx.EnemyGone(e.x, e.y)
                        enemies.removeAt(i)
                    }
                    i--
                }
                meteors.clear()
                // And a moment's peace before the next one turns up.
                spawnTimer = max(spawnTimer, spec.spawnInterval)
                fx += Fx.Nova(p.x, p.y, 16f)
            }
            Item.FLARE -> {
                flares += Flare(p.x, p.y, 60f, FLARE_TIME, FLARE_TIME)
                dazzle = DAZZLE_TIME
            }
            Item.SHIELD -> {
                p.shields++
                run.shieldCells++
            }
            Item.PULL -> for (s in stars) s.pulled = true
        }
        fx += Fx.ItemUsed(p.x, p.y, item)
    }

    /** Patches of light fade whatever lit them: an eaten star in a Lights Out level, or a flare anywhere. */
    private fun updateFlares(dt: Float) {
        var i = flares.size - 1
        while (i >= 0) {
            val f = flares[i]
            f.life -= dt
            if (spec.move == MoveKind.SCROLL && f.radius < 30f) f.y -= spec.scrollSpeed * dt
            if (f.life <= 0f) flares.removeAt(i)
            i--
        }
    }

    // ----------------------------------------------------------------------------------------
    // Edge block
    // ----------------------------------------------------------------------------------------

    /**
     * Shuts every edge of the field: after [warn] seconds of warning nobody wraps, not you and not
     * them, for [hold] seconds. Asking again while one is already under way does nothing.
     */
    fun sealEdges(warn: Float, hold: Float) {
        if (sealing || phase != Phase.PLAYING) return
        sealWarn = warn
        sealWarnTotal = warn
        sealTime = hold
        sealTotal = hold
        fx += Fx.EdgeWarn()
    }

    private fun updateSeal(dt: Float) {
        if (sealWarn > 0f) {
            sealWarn -= dt
            if (sealWarn > 0f) return
            sealWarn = 0f
            openWrapX = playerWrapX
            openWrapY = playerWrapY
            playerWrapX = false
            playerWrapY = false
            for (e in enemies) e.wraps = false
            fx += Fx.EdgeSeal()
        } else if (sealTime > 0f) {
            sealTime -= dt
            if (sealTime > 0f) return
            sealTime = 0f
            playerWrapX = openWrapX
            playerWrapY = openWrapY
            for (e in enemies) e.wraps = e.type.wrapAware || enemiesWrap
            fx += Fx.EdgeOpen()
        }
    }

    // ----------------------------------------------------------------------------------------
    // Arcade power-ups
    // ----------------------------------------------------------------------------------------

    private fun updateArcade(a: Arcade, dt: Float) {
        // Like the countdown, the clocks only run once you have moved.
        if (!player.started) return
        a.tick(dt) { kind ->
            // A two-level shield only loses its invincibility here: the shield itself stays until it is hit.
            if (kind == PowerUp.SHIELD && !a.twoLevels(kind) && player.shields > 0) player.shields--
            fx += Fx.PowerLost(kind)
        }
    }

    private fun updateCapsules(dt: Float) {
        val a = arcade ?: return
        val scrolling = spec.move == MoveKind.SCROLL
        var i = capsules.size - 1
        while (i >= 0) {
            val c = capsules[i]
            c.age += dt
            if (scrolling) c.y -= spec.scrollSpeed * dt
            if (dist(c.x, c.y, player.x, player.y) < PICKUP) {
                capsules.removeAt(i)
                collect(c)
            } else if ((c.ttl > 0f && c.age >= c.ttl) || c.y < -0.8f) {
                capsules.removeAt(i)
            }
            i--
        }
        capsuleTimer -= dt
        if (capsuleTimer > 0f) return
        capsuleTimer = CAPSULE_EVERY * (0.75f + 0.5f * rng.nextFloat())
        if (capsules.size >= MAX_CAPSULES) return
        // The daily hands out a few drops a wave and no more, so that refills cannot make it endless.
        if (run.mode == GameMode.DAILY) {
            if (dropsLeft <= 0) return
            dropsLeft--
        }
        spawnCapsule(a)
    }

    private fun spawnCapsule(a: Arcade) {
        val kinds = PowerUp.values()
        var total = 0f
        for (k in kinds) total += capsuleWeight(a, k)
        if (total <= 0f) return
        var r = rng.nextFloat() * total
        var kind = kinds.last { capsuleWeight(a, it) > 0f }
        for (k in kinds) {
            r -= capsuleWeight(a, k)
            if (r <= 0f && capsuleWeight(a, k) > 0f) { kind = k; break }
        }
        val c = Capsule(kind)
        if (spec.move == MoveKind.SCROLL) {
            c.place(0.5f + rng.nextInt(cols), h + 0.6f)
        } else {
            var bx = 0.5f
            var by = 0.5f
            var best = -1f
            for (attempt in 0 until 24) {
                val cx = rng.nextInt(cols)
                val cy = rng.nextInt(rows)
                if (isWall(cx, cy)) continue
                val x = cx + 0.5f
                val y = cy + 0.5f
                // Worth a detour, but not a trek: somewhere 5 to 11 tiles away.
                val d = dist(x, y, player.x, player.y)
                var score = if (d > 11f) 11f - (d - 11f) * 0.5f else d
                val centre = sun
                if (centre != null && dist(x, y, centre.x, centre.y) < centre.radius + 2.5f) score = -1f
                if (score > best) { best = score; bx = x; by = y }
                if (d in 5f..11f && score > 0f) break
            }
            c.place(bx, by)
            c.ttl = CAPSULE_LIFE
        }
        capsules += c
    }

    /** Drops the daily may still send this wave. */
    private var dropsLeft = DAILY_DROPS_PER_WAVE

    private fun capsuleWeight(a: Arcade, k: PowerUp): Float = when {
        !a.wants(k) -> 0f
        // The daily has no pockets, so no supply drops.
        k == PowerUp.SUPPLY && !run.mode.pockets -> 0f
        // And with nothing between you and the next hit, a shield is what the field offers most.
        run.mode == GameMode.DAILY && k == PowerUp.SHIELD && !a.active(k) -> k.weight * 2.5f
        // A supply drop needs somewhere to put its present.
        k == PowerUp.SUPPLY && run.pockets.none { it == null } -> 0f
        // An echo is no use where you cannot wrap.
        k == PowerUp.ECHO && !openToPlayer -> 0f
        // One that is already running is only a top-up: offer it less.
        k.timed && a.active(k) -> k.weight * 0.35f
        else -> k.weight
    }

    private val openToPlayer: Boolean get() = if (sealing) openWrapX || openWrapY else playerWrapX || playerWrapY

    private fun collect(c: Capsule) {
        val a = arcade ?: return
        val hadShield = a.active(PowerUp.SHIELD)
        a.grant(c.kind)
        var gift: Item? = null
        when (c.kind) {
            // A second shield on a clock only winds the first one back up.
            PowerUp.SHIELD -> when {
                !hadShield -> player.shields++
                // A second shield on top of a held one: a few seconds when nothing can touch you.
                a.twoLevels(c.kind) -> player.invuln = max(player.invuln, c.kind.burst)
            }
            PowerUp.SUPPLY -> {
                val free = run.pockets.indexOfFirst { it == null }
                if (free >= 0) {
                    gift = Item.values()[rng.nextInt(Item.values().size)]
                    run.pockets[free] = gift
                }
            }
            else -> {}
        }
        fx += Fx.Powered(c.x, c.y, c.kind, gift)
    }

    companion object {
        const val UNREACHABLE = Int.MAX_VALUE
        const val PICKUP = 0.72f
        const val TOUCH = 0.6f
        const val PLAYER_RADIUS = 0.3f
        const val MAX_COMBO = 9
        const val DAILY_COMBO_BASE = 4
        const val COMBO_WINDOW = 3.2f

        /** In the daily, each combo step above x1 cuts the window by this much more: x5 holds 2.3 s, x10 1.7 s, x20 1.1 s. */
        const val DAILY_COMBO_SHRINK = 0.1f
        const val NOVA_COST = 10
        const val OVERDRIVE_BOOST = 1.3f
        const val OVERDRIVE_TIME = 6f

        /** Seconds between an Overdrive from the button running out and the button working again. */
        const val OVERDRIVE_REST = 10f
        const val FLARE_TIME = 12f
        const val DAZZLE_TIME = 3.5f
        const val PULL_SPEED = 22f

        /** How far (in tiles) a star left inside a wall looks for a way out, and how fast it takes it. */
        const val WALL_ESCAPE = 3
        const val WALL_ESCAPE_SPEED = 2.5f
        const val ECHO_TIME = 2.4f
        const val ECHO_COOLDOWN = 6f
        const val SHIELD_REGEN_TIME = 25f
        const val METEOR_WARN = 1.3f
        const val METEOR_SPEED = 15f

        /** The share of a star magnet's reach inside which it beats a shy star's retreat. */
        const val SHY_GRIP = 0.5f
        const val FIRST_CAPSULE = 5f
        const val CAPSULE_EVERY = 11f
        const val CAPSULE_LIFE = 12f
        const val MAX_CAPSULES = 2

        /** In the daily, how many drops a wave may send. */
        const val DAILY_DROPS_PER_WAVE = 3
        private val DIRS = Dir.values()
    }
}
