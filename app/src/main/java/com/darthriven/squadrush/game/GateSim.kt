package com.darthriven.squadrush.game

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A gate on the Gate Wars field.
 * x, % and ÷ gates work on every soldier that passes (fractions carry over between soldiers).
 * + gates hold a pile of troops that the next soldiers through pick up, then refill.
 * − gates swallow troops until they are empty, then refill.
 */
class Gate(val id: Int, val spec: GateSpec, private val refillTime: Float, sapper: Float) {
    var op = spec.op
    var value = spec.value
    private val baseValue = scaled(spec.op, spec.value, sapper)
    private val altValue = if (spec.flipOp != null) scaled(spec.flipOp, spec.flipValue, sapper) else 0
    var x0 = spec.x0
    var x1 = spec.x1
    var flash = 0f
    var flipPhase = 0f

    /** 1 = full. Used by + and − gates. */
    var charge = 1f
    private var carry = 0f
    private var carryRed = 0f

    init {
        value = baseValue
    }

    private fun scaled(op: GateOp, v: Int, sapper: Float) = if (op == GateOp.SUB && spec.side != GateSide.RED) max(1, (v * sapper).toInt()) else v

    val y get() = spec.y
    val side get() = spec.side
    val moving get() = spec.moveAmp > 0f
    val flips get() = spec.flipOp != null
    val pool: Boolean get() = op == GateOp.ADD || op == GateOp.SUB
    val good: Boolean get() = op == GateOp.ADD || op == GateOp.MUL || op == GateOp.PCT

    fun update(time: Float, dt: Float) {
        charge = min(1f, charge + dt / refillTime)
        if (moving) {
            val off = sin(time * spec.moveSpeed) * spec.moveAmp
            x0 = spec.x0 + off
            x1 = spec.x1 + off
        }
        if (flips) {
            val p = spec.flipPeriod
            val cycle = (time / p).toInt()
            flipPhase = (time % p) / p
            val alt = cycle % 2 == 1
            val newOp = if (alt) spec.flipOp!! else spec.op
            if (newOp != op) charge = 1f
            op = newOp
            value = if (alt) altValue else baseValue
        }
    }

    /** What a + or − gate holds right now. */
    val shown: Int get() = if (pool) floor(value * charge + 0.001f).toInt() else value

    /** Applies the gate to a group of c soldiers and returns how many come out. */
    fun apply(c: Float, red: Boolean): Float {
        return when (op) {
            GateOp.ADD -> {
                val give = floor(value * charge + 0.001f)
                charge = max(0f, charge - give / value)
                c + give
            }
            GateOp.SUB -> {
                val take = min(c, floor(value * charge + 0.001f))
                charge = max(0f, charge - take / value)
                c - take
            }
            GateOp.MUL -> c * value
            GateOp.PCT, GateOp.DIV -> {
                val exact = if (op == GateOp.PCT) c * (1f + value / 100f) else c / value
                val withCarry = exact + if (red) carryRed else carry
                val out = floor(withCarry + 0.001f)
                if (red) carryRed = withCarry - out else carry = withCarry - out
                out
            }
        }
    }

    fun label(): String = when (op) {
        GateOp.ADD -> "+$shown"
        GateOp.SUB -> "-$shown"
        GateOp.MUL -> "x$value"
        GateOp.DIV -> "÷$value"
        GateOp.PCT -> "+$value%"
    }

    fun contains(x: Float) = x >= x0 && x <= x1
}

class GSquad(val id: Int, val red: Boolean, var x: Float, var y: Float, var count: Float, val champion: Boolean = false, val brute: Boolean = false) {
    var fighting = false
    var pop = 0f
    var hurt = 0f
    val power: Float get() = if (brute) 2.5f else 1f
    fun width(): Float = if (champion) 0.55f else min(0.95f, 0.16f + 0.045f * sqrt(max(1f, count)))
}

sealed class GateEvent {
    class Pass(val gate: Gate, val x: Float, val before: Int, val after: Int, val red: Boolean) : GateEvent()
    class Wiped(val x: Float, val y: Float) : GateEvent()
    class Clash(val x: Float, val y: Float) : GateEvent()
    class BaseHit(val red: Boolean, val x: Float, val dmg: Float) : GateEvent()
    class ChampionReady : GateEvent()
    class ChampionOut(val x: Float) : GateEvent()
    class RedWave(val big: Boolean) : GateEvent()
    class FortressDown(val stage: Int) : GateEvent()
    class End(val won: Boolean) : GateEvent()
}

/**
 * Gate Wars. Your cannon fires a constant stream of soldiers; steer it through the gates.
 * Red squads march down; groups that meet fight it out (the bigger side survives with the
 * difference). Reach the red fortress to damage it.
 */
class GateSim(val number: Int, val load: GateLoadout, val endless: Boolean = false, private val designLevel: Int = number) {
    companion object {
        const val L = 30f
        const val LAUNCH_Y = 0.9f
        const val RED_Y = 29.0f
        const val BLUE_SPEED = 3.0f
        const val RED_SPEED = 2.3f
        const val CHAMP_SPEED = 2.2f
        const val CANNON_SPEED = 7f
        const val MAX_SHOTS = 6f
        const val DT = 1f / 60f
    }

    var stage = 0
        private set
    var level = GateLevel(number, endless, 0, designLevel)
        private set
    val gates = ArrayList<Gate>()
    val squads = ArrayList<GSquad>()
    val events = ArrayList<GateEvent>()
    private val rng = Rng(number * 13L + 7)

    var time = 0f
        private set

    /** Where the cannon is, and where the player wants it. */
    var cannonX = 1.5f
        private set
    var aimX = 1.5f
        private set
    var blueHp = load.baseHp
        private set
    var redHp = level.redHp
        private set
    var redMax = level.redHp
        private set
    var champMeter = 0f
        private set
    var over = false
        private set
    var won = false
        private set
    var fired = 0
        private set
    var gatesPassed = 0
        private set
    var bestSquad = 0
        private set
    var redKilled = 0f
        private set
    var basesDown = 0
        private set
    var blueHurt = 0f
        private set
    var redHurt = 0f
        private set
    var recoil = 0f
        private set

    private var nextId = 1
    private var redClock = 1.5f
    private var stepAcc = 0f
    private var shotClock = 0f
    private var shotCarry = 0f
    private val champNeed: Float get() = level.redFlow * 14f * load.champCharge

    /** Red squads hurt the base relative to the size of an average red attack, so base HP means the same on every level. */
    val hitScale: Float get() = 20f / (level.redFlow * level.redInterval)

    init {
        buildGates()
    }

    private fun buildGates() {
        gates.clear()
        for (g in level.gates) gates.add(Gate(nextId++, g, load.refill, load.sapper))
    }

    val blueHpFrac: Float get() = blueHp / load.baseHp
    val stars: Int
        get() = if (!won) 0 else when {
            blueHpFrac >= 0.75f -> 3
            blueHpFrac >= 0.4f -> 2
            else -> 1
        }
    val champReady: Boolean get() = champMeter >= 1f

    fun advance(dt: Float) {
        stepAcc += min(dt, 0.25f)
        while (stepAcc >= DT) {
            stepAcc -= DT
            step()
        }
    }

    // ------------------------------------------------------------------ controls

    fun aim(x: Float) {
        aimX = x.coerceIn(0.12f, 2.88f)
    }

    fun launchChampion() {
        if (!champReady || over) return
        champMeter = 0f
        val strength = GateDesign.regen(designLevel) * level.gain * 7f * load.champ
        squads.add(GSquad(nextId++, false, cannonX, LAUNCH_Y, strength, champion = true))
        events.add(GateEvent.ChampionOut(cannonX))
    }

    // ------------------------------------------------------------------ simulation

    fun step() {
        if (over) return
        val dt = DT
        time += dt
        blueHurt = max(0f, blueHurt - dt * 2f)
        redHurt = max(0f, redHurt - dt * 2f)
        recoil = max(0f, recoil - dt * 6f)
        val d = aimX - cannonX
        val stepX = CANNON_SPEED * dt
        cannonX += d.coerceIn(-stepX, stepX)
        for (g in gates) {
            g.update(time, dt)
            g.flash = max(0f, g.flash - dt)
        }
        fire(dt)
        spawnRed(dt)
        move(dt)
        fight(dt)
        cleanup()
        if (blueHp <= 0f) {
            blueHp = 0f
            finish(false)
        } else if (redHp <= 0f) {
            redHp = 0f
            if (endless) nextStage() else finish(true)
        }
    }

    /** The cannon never stops: soldiers per second = load.regen. */
    private fun fire(dt: Float) {
        val rate = load.regen
        val shots = min(rate, MAX_SHOTS)
        shotClock += dt * shots
        while (shotClock >= 1f) {
            shotClock -= 1f
            shotCarry += rate / shots
            val n = floor(shotCarry + 0.001f)
            if (n >= 1f) {
                shotCarry -= n
                val jitter = rng.range(-0.05f, 0.05f)
                squads.add(GSquad(nextId++, false, (cannonX + jitter).coerceIn(0.05f, 2.95f), LAUNCH_Y, n))
                fired += n.toInt()
                recoil = 1f
            }
        }
    }

    private fun finish(win: Boolean) {
        if (over) return
        over = true
        won = win
        events.add(GateEvent.End(win))
    }

    private fun nextStage() {
        basesDown++
        stage++
        events.add(GateEvent.FortressDown(stage))
        level = GateLevel(number, true, stage, designLevel)
        buildGates()
        redMax = level.redHp
        redHp = redMax
        squads.removeAll { it.red }
        blueHp = min(load.baseHp, blueHp + load.baseHp * 0.25f)
    }

    private fun redFlowAt(t: Float): Float {
        val ramp = 1f + max(0f, t - 20f) / 120f
        return level.redFlow * ramp
    }

    private fun spawnRed(dt: Float) {
        redClock -= dt
        if (redClock > 0f) return
        val interval = level.redInterval * rng.range(0.8f, 1.2f)
        redClock = interval
        val strength = redFlowAt(time) * interval * (if (time < 8f) 0.6f else 1f)
        val big = level.isBoss && rng.chance(0.15f)
        val brute = rng.chance(level.bruteChance)
        val power = if (brute) 2.5f else 1f
        var total = strength / power * rng.range(0.75f, 1.25f)
        if (big) total *= 2.2f
        val split = !big && time > 15f && rng.chance(0.3f)
        val lanes = if (split) 2 else 1
        val first = rng.int(3)
        for (i in 0 until lanes) {
            val lane = (first + i * (1 + rng.int(2))) % 3
            val x = lane + 0.5f + rng.range(-0.3f, 0.3f)
            val n = max(1f, (total / lanes).toInt().toFloat())
            squads.add(GSquad(nextId++, true, x, RED_Y, n, brute = brute))
        }
        events.add(GateEvent.RedWave(big))
    }

    private fun move(dt: Float) {
        for (s in squads) {
            s.pop = max(0f, s.pop - dt * 2.5f)
            s.hurt = max(0f, s.hurt - dt * 3f)
            if (s.fighting) continue
            val py = s.y
            if (s.red) {
                s.y -= RED_SPEED * dt
                crossGates(s, py, s.y)
                if (s.y <= LAUNCH_Y - 0.2f && s.count > 0f) {
                    val dmg = s.count * s.power * hitScale
                    blueHp -= dmg
                    blueHurt = 1f
                    events.add(GateEvent.BaseHit(false, s.x, dmg))
                    s.count = 0f
                }
            } else {
                val v = if (s.champion) CHAMP_SPEED else BLUE_SPEED * load.speed
                s.y += v * dt
                if (!s.champion) crossGates(s, py, s.y)
                if (s.y >= RED_Y && s.count > 0f) {
                    val dmg = s.count * load.tough * load.siege
                    redHp -= dmg
                    redHurt = 1f
                    events.add(GateEvent.BaseHit(true, s.x, dmg))
                    s.count = 0f
                }
            }
        }
    }

    private fun crossGates(s: GSquad, py: Float, ny: Float) {
        for (g in gates) {
            val crossed = if (s.red) (py > g.y && ny <= g.y) else (py < g.y && ny >= g.y)
            if (!crossed) continue
            val affects = when (g.side) {
                GateSide.BLUE -> !s.red
                GateSide.RED -> s.red
                GateSide.BOTH -> true
            }
            if (!affects || !g.contains(s.x)) continue
            val before = s.count
            s.count = max(0f, g.apply(s.count, s.red))
            if (s.count != before) {
                s.pop = 1f
                g.flash = 0.25f
            }
            if (!s.red) {
                gatesPassed++
                bestSquad = max(bestSquad, s.count.toInt())
            }
            events.add(GateEvent.Pass(g, s.x, before.toInt(), s.count.toInt(), s.red))
            if (s.count < 1f) {
                s.count = 0f
                if (before >= 4f) events.add(GateEvent.Wiped(s.x, s.y))
                return
            }
        }
    }

    private fun fight(dt: Float) {
        for (s in squads) s.fighting = false
        for (b in squads) {
            if (b.red || b.count <= 0f) continue
            for (r in squads) {
                if (!r.red || r.count <= 0f) continue
                if (abs(b.y - r.y) > 0.7f) continue
                if (abs(b.x - r.x) > (b.width() + r.width()) * 0.5f * 0.85f) continue
                b.fighting = true
                r.fighting = true
                val tb = load.tough
                val sb = b.count * tb
                val sr = r.count * r.power
                var d = (10f + 1.4f * min(sb, sr)) * dt
                d = min(d, min(sb, sr))
                b.count -= d / tb
                r.count -= d / r.power
                // Settle leftovers under one soldier so every soldier counts exactly once.
                if (b.count < 0.999f) {
                    r.count = max(0f, r.count - b.count * tb / r.power)
                    d += b.count * tb
                    b.count = 0f
                }
                if (r.count < 0.999f) {
                    if (b.count > 0f) b.count = max(0f, b.count - r.count * r.power / tb)
                    d += r.count * r.power
                    r.count = 0f
                }
                if (b.count < 0.999f) b.count = 0f
                b.hurt = 1f
                r.hurt = 1f
                redKilled += d
                if (!champReady) {
                    champMeter = min(1f, champMeter + d / champNeed)
                    if (champReady) events.add(GateEvent.ChampionReady())
                }
                if (rng.chance(dt * 5f)) events.add(GateEvent.Clash((b.x + r.x) / 2, (b.y + r.y) / 2))
                break
            }
        }
    }

    private fun cleanup() {
        var i = 0
        while (i < squads.size) {
            if (squads[i].count <= 0f) {
                squads[i] = squads[squads.size - 1]
                squads.removeAt(squads.size - 1)
            } else i++
        }
    }

    // ------------------------------------------------------------------ helpers for bots & UI

    /**
     * Expected soldiers per second coming out of the gates if the stream were aimed at x for the next
     * `horizon` seconds. + gates count what they hold now plus what they refill; − gates likewise.
     */
    fun flowAt(x: Float, horizon: Float = 2.5f): Float {
        var n = load.regen * horizon
        for (g in gates) {
            if (g.side == GateSide.RED) continue
            val travel = (g.y - LAUNCH_Y) / (BLUE_SPEED * load.speed)
            val t = time + travel + horizon * 0.5f
            val off = if (g.moving) sin(t * g.spec.moveSpeed) * g.spec.moveAmp else 0f
            if (x < g.spec.x0 + off || x > g.spec.x1 + off) continue
            var op = g.spec.op
            var value = g.value
            if (g.flips) {
                val alt = (t / g.spec.flipPeriod).toInt() % 2 == 1
                op = if (alt) g.spec.flipOp!! else g.spec.op
                if (op != g.op) value = if (alt) g.spec.flipValue else g.spec.value
            }
            val refill = value * (horizon / load.refill)
            n = when (op) {
                GateOp.ADD -> if (n >= 0.5f) n + min(value.toFloat(), value * g.charge + refill) else n
                GateOp.SUB -> max(0f, n - min(value.toFloat(), value * g.charge + refill))
                GateOp.MUL -> n * value
                GateOp.PCT -> n * (1f + value / 100f)
                GateOp.DIV -> n / value
            }
        }
        return n / horizon
    }

    /** Size a flying blue group will have after the gates still ahead of it (ignoring refills). */
    fun projected(b: GSquad): Float {
        if (b.champion) return b.count
        var c = b.count
        for (g in gates) {
            if (g.side == GateSide.RED || g.y <= b.y || !g.contains(b.x)) continue
            c = when (g.op) {
                GateOp.ADD -> c + g.shown
                GateOp.SUB -> max(0f, c - g.shown)
                GateOp.MUL -> c * g.value
                GateOp.PCT -> c * (1f + g.value / 100f)
                GateOp.DIV -> c / g.value
            }
        }
        return c
    }
}
