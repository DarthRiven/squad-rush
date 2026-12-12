package com.darthriven.squadrush.game

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class Gate(val id: Int, val spec: GateSpec) {
    var op = spec.op
    var value = spec.value
    var x0 = spec.x0
    var x1 = spec.x1
    var flash = 0f
    var flipT = 0f

    /** + gates empty when a squad uses them and refill over RECHARGE seconds. */
    var charge = 1f
    val recharges: Boolean get() = op == GateOp.ADD
    val y get() = spec.y
    val side get() = spec.side
    val moving get() = spec.moveAmp > 0f
    val flips get() = spec.flipOp != null

    /** 0..1: how far through its current phase a flip gate is. */
    var flipPhase = 0f

    fun update(time: Float, dt: Float) {
        charge = kotlin.math.min(1f, charge + dt / GateSim.RECHARGE)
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
            op = if (alt) spec.flipOp!! else spec.op
            value = if (alt) spec.flipValue else spec.value
        }
    }

    val good: Boolean get() = op == GateOp.ADD || op == GateOp.MUL || op == GateOp.PCT

    /** Current value, after recharge for + gates. */
    val shown: Int get() = if (op == GateOp.ADD) (value * charge).toInt() else value

    fun apply(c: Float): Float = when (op) {
        GateOp.ADD -> c + shown
        GateOp.SUB -> c - value
        GateOp.MUL -> c * value
        GateOp.DIV -> floor(c / value)
        GateOp.PCT -> (c * (1f + value / 100f)).roundToInt().toFloat()
    }

    fun label(): String = when (op) {
        GateOp.ADD -> "+$shown"
        GateOp.SUB -> "-$value"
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
    var born = 0f
    val power: Float get() = if (brute) 2.5f else 1f
    fun width(): Float = if (champion) 0.55f else min(0.95f, 0.2f + 0.045f * sqrt(max(1f, count)))
}

sealed class GateEvent {
    class Launch(val x: Float, val n: Int) : GateEvent()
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
 * Gate Wars. Blue launches squads up the field through maths gates; red squads march down.
 * Squads that meet fight it out (the bigger side survives with the difference). Reach the red
 * fortress to damage it.
 */
class GateSim(val number: Int, val load: GateLoadout, val endless: Boolean = false, private val designLevel: Int = number) {
    companion object {
        const val L = 30f
        const val LAUNCH_Y = 0.9f
        const val RED_Y = 29.0f
        const val BLUE_SPEED = 3.0f
        const val RED_SPEED = 2.3f
        const val CHAMP_SPEED = 2.2f
        const val DT = 1f / 60f
        const val RECHARGE = 5f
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
    var reserve = min(load.cap, 12f)
        private set
    var chamber = 0f
        private set
    var loading = false
        private set
    var aimX = 1.5f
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
    var launched = 0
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

    private var nextId = 1
    private var redClock = 1.5f
    private var stepAcc = 0f
    private var cooldown = 0f
    private val champNeed: Float get() = level.redFlow * 14f * load.champCharge

    /** Red squads hurt the base relative to the size of an average red attack, so base HP means the same on every level. */
    private val hitScale: Float get() = 20f / (level.redFlow * level.redInterval)

    init {
        buildGates()
    }

    private fun buildGates() {
        gates.clear()
        for (g in level.gates) gates.add(Gate(nextId++, g))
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

    fun startLoading(x: Float) {
        if (over) return
        loading = true
        aimX = x.coerceIn(0.15f, 2.85f)
    }

    fun aim(x: Float) {
        aimX = x.coerceIn(0.15f, 2.85f)
    }

    /** Releases the loaded squad. */
    fun release() {
        loading = false
        if (chamber < 1f && reserve >= 1f) {
            // A quick tap sends a small squad straight away.
            val take = min(reserve, 5f)
            reserve -= take
            chamber += take
        }
        val n = floor(chamber)
        val rest = chamber - n
        if (n >= 1f) {
            val sq = GSquad(nextId++, false, aimX, LAUNCH_Y, n)
            sq.born = time
            squads.add(sq)
            launched++
            events.add(GateEvent.Launch(aimX, n.toInt()))
            bestSquad = max(bestSquad, n.toInt())
        }
        reserve = min(load.cap, reserve + rest)
        chamber = 0f
    }

    fun cancelLoad() {
        loading = false
        reserve = min(load.cap, reserve + chamber)
        chamber = 0f
    }

    fun launchChampion() {
        if (!champReady || over) return
        champMeter = 0f
        val strength = GateDesign.regen(designLevel) * level.gain * 7f * load.champ
        val sq = GSquad(nextId++, false, aimX, LAUNCH_Y, strength, champion = true)
        squads.add(sq)
        events.add(GateEvent.ChampionOut(aimX))
    }

    // ------------------------------------------------------------------ simulation

    fun step() {
        if (over) return
        val dt = DT
        time += dt
        blueHurt = max(0f, blueHurt - dt * 2f)
        redHurt = max(0f, redHurt - dt * 2f)
        reserve = min(load.cap, reserve + load.regen * dt)
        if (loading) {
            val take = min(reserve, load.load * dt)
            reserve -= take
            chamber += take
        }
        for (g in gates) {
            g.update(time, dt)
            g.flash = max(0f, g.flash - dt)
        }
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

    private fun finish(win: Boolean) {
        if (over) return
        over = true
        won = win
        loading = false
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
        // Sometimes the attack splits into two columns.
        val split = !big && time > 15f && rng.chance(0.3f)
        val lanes = if (split) 2 else 1
        val first = rng.int(3)
        for (i in 0 until lanes) {
            val lane = (first + i * (1 + rng.int(2))) % 3
            val x = lane + 0.5f + rng.range(-0.3f, 0.3f)
            val n = max(1f, (total / lanes).roundToInt().toFloat())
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
            s.count = max(0f, g.apply(s.count))
            if (g.recharges) g.charge = 0f
            s.pop = 1f
            g.flash = 0.35f
            if (!s.red) {
                gatesPassed++
                bestSquad = max(bestSquad, s.count.toInt())
            }
            events.add(GateEvent.Pass(g, s.x, before.toInt(), s.count.toInt(), s.red))
            if (s.count < 1f) {
                s.count = 0f
                events.add(GateEvent.Wiped(s.x, s.y))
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
                if (abs(b.y - r.y) > 0.75f) continue
                if (abs(b.x - r.x) > (b.width() + r.width()) * 0.5f * 0.85f) continue
                b.fighting = true
                r.fighting = true
                val tb = load.tough * (if (b.champion) 1f else 1f)
                val sb = b.count * tb
                val sr = r.count * r.power
                var d = (10f + 1.4f * min(sb, sr)) * dt
                d = min(d, min(sb, sr))
                b.count -= d / tb
                r.count -= d / r.power
                if (b.count < 0.5f) b.count = 0f
                if (r.count < 0.5f) r.count = 0f
                b.hurt = 1f
                r.hurt = 1f
                redKilled += d
                if (!champReady) {
                    champMeter = min(1f, champMeter + d / champNeed)
                    if (champReady) events.add(GateEvent.ChampionReady())
                }
                if (rng.chance(dt * 6f)) events.add(GateEvent.Clash((b.x + r.x) / 2, (b.y + r.y) / 2))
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

    /** Charge a + gate will have at time t, counting blue squads already on their way through it. */
    private fun chargeAt(g: Gate, t: Float, x0: Float, x1: Float): Float {
        var last = -1f
        for (b in squads) {
            if (b.red || b.champion || b.y >= g.y || b.x < x0 || b.x > x1) continue
            val tb = time + (g.y - b.y) / (BLUE_SPEED * load.speed)
            if (tb < t && tb > last) last = tb
        }
        return if (last > 0f) min(1f, (t - last) / RECHARGE) else min(1f, g.charge + (t - time) / RECHARGE)
    }

    /** Size a flying blue squad will have after the gates still ahead of it. */
    fun projected(b: GSquad): Float {
        if (b.champion) return b.count
        var c = b.count
        for (g in gates) {
            if (g.side == GateSide.RED || g.y <= b.y || !g.contains(b.x)) continue
            c = max(0f, g.apply(c))
        }
        return c
    }

    /** Gate the squad will pass in a row if launched now at x (static approximation for moving gates). */
    fun predict(x: Float, n: Float, launchDelay: Float = 0f): Float {
        var c = n
        val v = BLUE_SPEED * load.speed
        val rows = gates.filter { it.side != GateSide.RED }.sortedBy { it.y }
        for (g in rows) {
            val t = time + launchDelay + (g.y - LAUNCH_Y) / v
            // where will a moving gate be when we arrive?
            val off = if (g.moving) sin(t * g.spec.moveSpeed) * g.spec.moveAmp else 0f
            val x0 = g.spec.x0 + off
            val x1 = g.spec.x1 + off
            if (x < x0 || x > x1) continue
            var op = g.spec.op
            var value = g.spec.value
            if (g.flips) {
                val alt = (t / g.spec.flipPeriod).toInt() % 2 == 1
                if (alt) { op = g.spec.flipOp!!; value = g.spec.flipValue }
            }
            c = when (op) {
                GateOp.ADD -> c + (value * chargeAt(g, t, x0, x1)).toInt()
                GateOp.SUB -> c - value
                GateOp.MUL -> c * value
                GateOp.DIV -> floor(c / value)
                GateOp.PCT -> c * (1f + value / 100f)
            }
            if (c < 1f) return 0f
        }
        return c
    }
}

@Suppress("unused")
private val TWO_PI = (2 * PI).toFloat()
