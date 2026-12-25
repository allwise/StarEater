package io.github.allwise.stareater.sim

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How bodies actually move in a level. Enemy brains only say *where* they want to go; the movement
 * decides what that means - a tile step, or a steering force.
 */
abstract class Movement(val kind: MoveKind) {
    open val enemySpeedFactor = 1f

    abstract fun updatePlayer(w: World, input: InputState, dt: Float)
    abstract fun moveEnemy(w: World, e: Enemy, dt: Float)
    open fun updateWorld(w: World, dt: Float) {}

    /** Called once when the level is built, before the rules set themselves up. */
    open fun setup(w: World) {}

    companion object {
        fun create(kind: MoveKind): Movement = when (kind) {
            MoveKind.GRID -> GridMovement()
            MoveKind.GLIDE -> GlideMovement()
            MoveKind.SCROLL -> ScrollMovement()
            MoveKind.ORBIT -> OrbitMovement()
        }
    }
}

/** The original: everything lives on tiles and moves one step at a time. */
class GridMovement : Movement(MoveKind.GRID) {

    override fun updatePlayer(w: World, input: InputState, dt: Float) {
        val p = w.player
        val interval = 1f / (PLAYER_RATE * w.playerSpeed * (if (w.restless) 0.7f else 1f))
        p.stepCd -= dt
        p.holdGate -= dt
        for (t in input.taps) if (p.queue.size < 2) p.queue += t

        // Velocity estimate (for enemies that predict): fades when you stand still.
        val fade = exp(-4f * dt)
        p.vx *= fade; p.vy *= fade

        if (p.stepCd > 0f) return
        var dir: Dir? = null
        var tapped = false
        val held = input.held
        if (p.queue.isNotEmpty()) {
            dir = p.queue.removeAt(0)
            tapped = true
        } else if (held != null && p.holdGate <= 0f) {
            dir = held
        } else if (w.restless && p.started) {
            dir = p.lastDir
        }
        if (dir == null) return
        step(w, dir, interval)
        p.stepCd = interval
        // A fresh tap waits a beat before auto-repeat kicks in, so one tap is reliably one step.
        p.holdGate = if (tapped) interval * 1.7f else interval * 0.9f
    }

    private fun step(w: World, dir: Dir, interval: Float) {
        val p = w.player
        p.lastDir = dir
        p.faceX = dir.dx.toFloat()
        p.faceY = dir.dy.toFloat()
        p.started = true
        var cx = floor(p.x).toInt() + dir.dx
        var cy = floor(p.y).toInt() + dir.dy
        var wrapped = false
        if (cx < 0 || cx >= w.cols) {
            if (!w.playerWrapX) return
            cx = Math.floorMod(cx, w.cols); wrapped = true
        }
        if (cy < 0 || cy >= w.rows) {
            if (!w.playerWrapY) return
            cy = Math.floorMod(cy, w.rows); wrapped = true
        }
        if (w.isWall(cx, cy)) return
        val ox = p.x
        val oy = p.y
        p.stepTo(cx + 0.5f, cy + 0.5f, min(0.09f, interval * 0.9f))
        p.vx = p.vx * 0.4f + dir.dx / interval * 0.6f
        p.vy = p.vy * 0.4f + dir.dy / interval * 0.6f
        if (wrapped) w.onPlayerWrap(ox, oy)
    }

    override fun moveEnemy(w: World, e: Enemy, dt: Float) {
        val speed = w.speedOf(e)
        if (speed <= 0f) return
        e.stepAcc += dt * speed
        var guard = 0
        while (e.stepAcc >= 1f && guard++ < 3) {
            e.stepAcc -= 1f
            val dur = min(0.12f, 0.8f / speed)
            if (e.ballistic) ballisticStep(w, e, dur) else chaseStep(w, e, dur)
        }
        if (e.stepAcc > 1f) e.stepAcc = 1f
    }

    private fun chaseStep(w: World, e: Enemy, dur: Float) {
        val dx = e.desireX
        val dy = e.desireY
        val ax = abs(dx)
        val ay = abs(dy)
        if (ax < 0.01f && ay < 0.01f) return
        // Dim enemies dither: sometimes they hesitate, sometimes they wander off.
        val blunder = 0.32f * (1f - w.iq) * (1f - w.iq)
        if (w.rng.nextFloat() < blunder) {
            if (w.rng.nextBoolean()) return
            val d = Dir.values()[w.rng.nextInt(4)]
            tryStep(w, e, d.dx, d.dy, dur)
            return
        }
        val sx = sign(dx).toInt()
        val sy = sign(dy).toInt()
        val xFirst = when {
            ax < 0.5f -> false
            ay < 0.5f -> true
            else -> w.rng.nextFloat() < ax / (ax + ay)
        }
        if (xFirst) {
            if (!tryStep(w, e, sx, 0, dur) && ay >= 0.5f) tryStep(w, e, 0, sy, dur)
        } else {
            if (!tryStep(w, e, 0, sy, dur) && ax >= 0.5f) tryStep(w, e, sx, 0, dur)
        }
    }

    private fun tryStep(w: World, e: Enemy, sx: Int, sy: Int, dur: Float): Boolean {
        if (sx == 0 && sy == 0) return false
        val cx = floor(e.x).toInt() + sx
        val cy = floor(e.y).toInt() + sy
        if (blocked(w, e, cx, cy)) return false
        val nx = Math.floorMod(cx, w.cols) + 0.5f
        val ny = Math.floorMod(cy, w.rows) + 0.5f
        for (o in w.enemies) if (o !== e && abs(o.x - nx) < 0.5f && abs(o.y - ny) < 0.5f) return false
        e.stepTo(nx, ny, dur)
        return true
    }

    private fun blocked(w: World, e: Enemy, cx: Int, cy: Int): Boolean {
        if ((cx < 0 || cx >= w.cols) && !e.wraps) return true
        if ((cy < 0 || cy >= w.rows) && !(e.wraps && w.wrapY)) return true
        return w.isWall(cx, cy)
    }

    private fun ballisticStep(w: World, e: Enemy, dur: Float) {
        val cx = floor(e.x).toInt()
        val cy = floor(e.y).toInt()
        var sx = axis(e.dirX)
        var sy = axis(e.dirY)
        val hitX = sx != 0 && blocked(w, e, cx + sx, cy)
        val hitY = sy != 0 && blocked(w, e, cx, cy + sy)
        if (hitX || hitY) {
            e.type.onBlocked(w, e, hitX, hitY)
            if (!e.ballistic) return
            sx = axis(e.dirX)
            sy = axis(e.dirY)
        }
        if (blocked(w, e, cx + sx, cy + sy)) {
            e.type.onBlocked(w, e, true, true)
            return
        }
        e.stepTo(Math.floorMod(cx + sx, w.cols) + 0.5f, Math.floorMod(cy + sy, w.rows) + 0.5f, dur)
        e.travel += 1f
    }

    private fun axis(v: Float): Int = if (v > 0.3f) 1 else if (v < -0.3f) -1 else 0

    companion object {
        /** Steps per second while a direction is held. */
        const val PLAYER_RATE = 8f
    }
}

/** Shared behaviour of the two free-movement modes. */
abstract class ContinuousMovement(
    kind: MoveKind,
    private val accel: Float,
    private val drag: Float,
    private val maxSpeed: Float,
) : Movement(kind) {

    private companion object {
        /** A well's fling can add at most this share of top speed. */
        const val MAX_FLING = 0.6f

        /** Better handling has its whole effect from this speed (tiles per second) up. */
        const val HANDLING_FULL = 2f

        /** How fast the extra speed from a fling ebbs away, per second. */
        const val FLING_FADE = 0.9f
    }

    override fun updatePlayer(w: World, input: InputState, dt: Float) {
        val p = w.player
        var ix = input.moveX
        var iy = input.moveY
        val il = hypot(ix, iy)
        if (il > 1f) { ix /= il; iy /= il }
        if (il > 0.2f) p.started = true

        val top = maxSpeed * w.playerSpeed
        // Better handling works on the part of the push that is not already where the ship is going:
        // sideways and against. At a crawl there is no such part, so it fades in with speed.
        val going = hypot(p.vx, p.vy)
        if (w.loadout.handling > 1f && going > 0.01f) {
            val ux = p.vx / going
            val uy = p.vy / going
            val along = max(0f, ix * ux + iy * uy)
            val extra = (w.loadout.handling - 1f) * min(1f, going / HANDLING_FULL)
            ix += (ix - along * ux) * extra
            iy += (iy - along * uy) * extra
        }
        p.vx += ix * accel * dt
        p.vy += iy * accel * dt
        val keep = exp(-(if (w.restless) 0.1f else drag) * dt)
        p.vx *= keep; p.vy *= keep

        var speed = hypot(p.vx, p.vy)
        // A gravity well's fling lets you past top speed for a moment.
        val cap = top + min(p.fling, top * MAX_FLING)
        if (speed > cap) {
            p.vx *= cap / speed; p.vy *= cap / speed
            speed = cap
        }
        p.fling = max(0f, min(p.fling, speed - top)) * exp(-FLING_FADE * dt)
        if (w.restless && p.started) {
            val floorSpeed = top * 0.6f
            if (speed < floorSpeed) {
                if (speed < 0.05f) { p.vx = p.faceX * floorSpeed; p.vy = p.faceY * floorSpeed }
                else { p.vx *= floorSpeed / speed; p.vy *= floorSpeed / speed }
                speed = floorSpeed
            }
        }
        if (speed > 0.3f) { p.faceX = p.vx / speed; p.faceY = p.vy / speed }

        val ox = p.x
        val oy = p.y
        val hit = w.moveBody(p, p.vx * dt, p.vy * dt, 0.3f, w.playerWrapX, w.playerWrapY)
        // Restless ships bounce rather than stall against something solid.
        if (hit and 1 != 0) p.vx = if (w.restless) -p.vx else 0f
        if (hit and 2 != 0) p.vy = if (w.restless) -p.vy else 0f
        if (abs(p.x - ox) > w.w / 2f || abs(p.y - oy) > w.h / 2f) w.onPlayerWrap(ox, oy)
    }

    override fun moveEnemy(w: World, e: Enemy, dt: Float) {
        val speed = w.speedOf(e)
        if (e.ballistic) {
            e.vx = e.dirX * speed
            e.vy = e.dirY * speed
            val hit = w.moveBody(e, e.vx * dt, e.vy * dt, 0.3f, e.wraps, e.wraps)
            e.travel += speed * dt
            if (hit != 0) e.type.onBlocked(w, e, hit and 1 != 0, hit and 2 != 0)
            return
        }
        var tvx = 0f
        var tvy = 0f
        val len = hypot(e.desireX, e.desireY)
        if (len > 0.001f && speed > 0f) {
            // Dim enemies weave about instead of flying a clean line.
            val wobble = sin(w.time * 2.3f + e.seed) * (1f - w.iq) * 0.7f
            val c = cos(wobble)
            val s = sin(wobble)
            val ux = e.desireX / len
            val uy = e.desireY / len
            tvx = (ux * c - uy * s) * speed
            tvy = (ux * s + uy * c) * speed
        }
        // Keep the pack from collapsing into one blob.
        for (o in w.enemies) {
            if (o === e || o.spawnT > 0f) continue
            val ddx = e.x - o.x
            val ddy = e.y - o.y
            val d2 = ddx * ddx + ddy * ddy
            if (d2 < 0.81f && d2 > 0.0001f) {
                val d = sqrt(d2)
                val push = (0.9f - d) * 5f
                tvx += ddx / d * push
                tvy += ddy / d * push
            }
        }
        val agility = (3f + 5f * w.iq) * max(speed, 1.5f)
        var ax = tvx - e.vx
        var ay = tvy - e.vy
        val al = hypot(ax, ay)
        val maxDv = agility * dt
        if (al > maxDv) { ax *= maxDv / al; ay *= maxDv / al }
        e.vx += ax; e.vy += ay
        val hit = w.moveBody(e, e.vx * dt, e.vy * dt, 0.3f, e.wraps, e.wraps)
        if (hit and 1 != 0) e.vx = 0f
        if (hit and 2 != 0) e.vy = 0f
    }
}

/** Mode 2: thrust and drift, like a space shooter. */
class GlideMovement : ContinuousMovement(MoveKind.GLIDE, accel = 34f, drag = 1.8f, maxSpeed = 8.5f) {
    override val enemySpeedFactor = 1.1f
}

/** Mode 3: a top-down scroller. Stars stream down from the top; you only wrap sideways. */
/*
 * The scroller used to have drag 7, against glide's 1.8. Both have about the same top speed, but
 * with that much drag the ship only reached it with the stick pushed all the way out: half a push
 * gave half the speed, where in glide half a push still ends up at full speed. A thumb on a phone
 * rarely goes all the way, so sideways felt slow. Drag 3.6 keeps it snappy - it still stops in
 * about a third of a second - but half a push now gets most of the way to top speed.
 */
class ScrollMovement : ContinuousMovement(MoveKind.SCROLL, accel = 70f, drag = 3.6f, maxSpeed = 9f) {
    override val enemySpeedFactor = 1.15f
    private var starTimer = 0f

    override fun updateWorld(w: World, dt: Float) {
        val speed = w.spec.scrollSpeed
        w.scroll += speed * dt
        var i = w.stars.size - 1
        while (i >= 0) {
            val s = w.stars[i]
            s.y -= speed * dt
            if (s.y < -0.8f) w.stars.removeAt(i)
            i--
        }
        starTimer -= dt
        if (starTimer <= 0f) {
            // Space the stream so about `starsOnField` stars are on screen at once.
            starTimer = (w.h / speed) / w.spec.starsOnField * (0.6f + 0.8f * w.rng.nextFloat())
            w.spawnStar()
        }
    }
}

/**
 * Mode 4: a solar system. A sun (or a black hole) sits in the middle and pulls on everything; stars
 * ride their orbits; you coast unless you burn. A sun you can dive through; a black hole you cannot.
 */
class OrbitMovement : ContinuousMovement(MoveKind.ORBIT, accel = 22f, drag = 0f, maxSpeed = 11f) {
    override val enemySpeedFactor = 1.1f

    override fun setup(w: World) {
        val black = w.rng.nextFloat() < 0.3f
        // A dwarf or a middling sun to begin with; the giants turn up from level 6.
        val stage = if (black) Gravity.HOLE else 1 + w.rng.nextInt(min(3, 1 + w.spec.number / 3))
        val sun = sunOf(w, stage)
        w.sun = sun
        // Start the player in a tidy circular orbit, so doing nothing is survivable.
        val p = w.player
        p.place(sun.x + START_RADIUS, sun.y)
        p.vx = 0f
        p.vy = sqrt(sun.gm / START_RADIUS)
        p.faceX = 0f; p.faceY = 1f
    }

    override fun updatePlayer(w: World, input: InputState, dt: Float) {
        val sun = w.sun
        val p = w.player
        if (sun != null) {
            val dx = sun.x - p.x
            val dy = sun.y - p.y
            val d = hypot(dx, dy)
            if (d > 0.01f) {
                val a = sun.gm / max(d * d, 1f)
                p.vx += dx / d * a * dt
                p.vy += dy / d * a * dt
            }
        }
        super.updatePlayer(w, input, dt)
        if (sun != null) {
            val dx = p.x - sun.x
            val dy = p.y - sun.y
            val d = hypot(dx, dy)
            // Only a black hole has anything to hit. Past its horizon that is that - unless a Second
            // Wind throws you clear.
            val limit = sun.radius
            if (sun.blackHole && d < limit) {
                val ux = if (d > 0.01f) dx / d else 1f
                val uy = if (d > 0.01f) dy / d else 0f
                w.hitPlayer(fatal = true)
                p.x = sun.x + ux * (limit + 0.6f)
                p.y = sun.y + uy * (limit + 0.6f)
                p.vx = ux * 9f; p.vy = uy * 9f
            }
        }
    }

    override fun updateWorld(w: World, dt: Float) {
        val sun = w.sun ?: return
        for (s in w.stars) {
            if (s.orbitR <= 0f) continue
            s.orbitA += s.orbitW * dt
            s.x = Geo.wrap(sun.x + cos(s.orbitA) * s.orbitR, w.w)
            s.y = Geo.wrap(sun.y + sin(s.orbitA) * s.orbitR, w.h)
        }
        for (e in w.enemies) {
            if (!e.active) continue
            val dx = sun.x - e.x
            val dy = sun.y - e.y
            val d = hypot(dx, dy)
            if (d < 0.01f) continue
            val a = sun.gm * 0.3f / max(d * d, 1f)
            e.vx += dx / d * a * dt
            e.vy += dy / d * a * dt
            if (sun.blackHole && d < sun.radius + e.radius) {
                // Lure them in: a black hole does not take sides.
                w.stun(e, 2.5f)
                e.x = sun.x - dx / d * (sun.radius + e.radius + 0.3f)
                e.y = sun.y - dy / d * (sun.radius + e.radius + 0.3f)
            }
        }
    }

    companion object {
        /** The pull the game used to have for every sun: between a stage 2 and a stage 3. */
        const val GM = 110f
        const val START_RADIUS = 6.5f

        /** The centre of an orbit level, for a given stage (0 for a black hole). */
        fun sunOf(w: World, stage: Int): Sun {
            val radius = if (stage == Gravity.HOLE) 1f else 0.7f + 0.3f * stage
            return Sun(w.w / 2f, w.h / 2f, radius, GM * Gravity.factor(stage), stage)
        }
    }
}
