package com.darthriven.squadrush.game

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A computer player for Gate Wars, used to tune levels and to drive demo battles.
 * skill 1 = does the maths perfectly; 0.5 = a casual human (eyeballs the gates, reacts late).
 */
class GateBot(private val skill: Float, private val style: Style = Style.SMART, seed: Long = 1) {
    enum class Style { SMART, NAIVE, RANDOM }

    private val rng = Rng(seed)
    private var think = 0f
    private var loadingTo = 0f
    private var targetX = 1.5f
    private var busy = false

    fun update(sim: GateSim, dt: Float) {
        if (sim.over) return
        if (busy) {
            sim.aim(targetX)
            if (sim.chamber >= loadingTo - 0.01f || (sim.reserve < 0.05f && sim.chamber >= 1f)) {
                sim.release()
                busy = false
                think = 0.15f + (1f - skill) * 0.5f
            }
            return
        }
        think -= dt
        if (think > 0f) return
        think = 0.1f + (1f - skill) * 0.35f
        if (sim.champReady && (skill > 0.7f || rng.chance(0.3f))) {
            sim.aim(bestChampX(sim))
            sim.launchChampion()
            return
        }
        if (style == Style.NAIVE) {
            // Holds until the reserve is half full and fires up the middle.
            if (sim.reserve >= sim.load.cap * 0.5f) start(sim, 1.5f, sim.reserve)
            return
        }
        if (style == Style.RANDOM) {
            if (sim.reserve >= 10f) start(sim, rng.range(0.3f, 2.7f), 10f)
            return
        }
        // 1. Intercept threats that nothing is covering.
        val threat = uncoveredThreat(sim)
        if (threat != null) {
            val need = threat.count * threat.power / sim.load.tough * 1.15f + 1f
            val plan = bestPath(sim, threat.x, threat.width(), need)
            if (plan != null) {
                start(sim, plan.first, plan.second)
                return
            }
            // Not enough troops yet: wait, unless it's about to hit.
            if (threat.y < 6f && sim.reserve >= 3f) {
                start(sim, threat.x, sim.reserve)
                return
            }
            if (sim.reserve < sim.load.cap * 0.9f) return
        }
        // 2. Attack: find the launch that turns each troop into the most troops.
        val minLaunch = max(3f, sim.load.regen * (1.5f + (1f - skill) * 2f))
        if (sim.reserve >= minLaunch) {
            var bestX = 1.5f
            var bestN = sim.reserve
            var bestScore = -1f
            var bestEff = 0f
            val step = if (skill > 0.8f) 0.05f else 0.5f
            val fracs = if (skill > 0.8f) floatArrayOf(1f, 0.6f, 0.35f, 0.2f) else floatArrayOf(1f, 0.5f)
            for (f in fracs) {
                val n = kotlin.math.floor(sim.reserve * f)
                if (n < minLaunch * 0.6f) continue
                val loadTime = n / sim.load.load
                var x = if (skill > 0.8f) 0.1f else 0.5f
                while (x <= 2.9f) {
                    var out = sim.predict(x, n, loadTime)
                    if (skill < 0.9f) out *= 1f + (rng.float() - 0.5f) * (1f - skill) * 0.6f
                    val eff = out / n
                    val score = eff + out * 0.001f
                    if (score > bestScore) { bestScore = score; bestX = x; bestN = n; bestEff = eff }
                    x += step
                }
            }
            // Nothing worth it right now? Wait for gates to refill unless the reserve is nearly full.
            if (bestEff < 1.6f && sim.reserve < sim.load.cap * 0.85f) return
            start(sim, bestX, bestN)
        }
    }

    private fun start(sim: GateSim, x: Float, n: Float) {
        targetX = x.coerceIn(0.15f, 2.85f)
        loadingTo = min(n, sim.reserve)
        busy = true
        sim.startLoading(targetX)
    }

    private fun uncoveredThreat(sim: GateSim): GSquad? {
        var worst: GSquad? = null
        for (r in sim.squads) {
            if (!r.red || r.count <= 0f) continue
            if (r.y > 24f && skill < 0.9f) continue
            var cover = 0f
            for (b in sim.squads) {
                if (b.red || b.y > r.y) continue
                if (abs(b.x - r.x) < (b.width() + r.width()) * 0.42f) cover += sim.projected(b) * sim.load.tough
            }
            if (cover < r.count * r.power * 1.05f) {
                if (worst == null || r.y < worst.y) worst = r
            }
        }
        return worst
    }

    /** Cheapest launch that reaches the threat with enough troops: returns x and squad size. */
    private fun bestPath(sim: GateSim, tx: Float, tw: Float, need: Float): Pair<Float, Float>? {
        val avail = sim.reserve
        val half = tw * 0.3f
        var bestX = tx
        var bestN = Float.MAX_VALUE
        val xs = floatArrayOf(tx - half, tx, tx + half)
        for (x in xs) {
            val cx = x.coerceIn(0.15f, 2.85f)
            // find the smallest n that delivers `need` (gates are monotonic in n)
            var lo = 1f
            var hi = avail
            if (hi < 1f || sim.predict(cx, hi, hi / sim.load.load) < need) continue
            repeat(8) {
                val mid = (lo + hi) / 2
                if (sim.predict(cx, mid, mid / sim.load.load) >= need) hi = mid else lo = mid
            }
            if (hi < bestN) { bestN = hi; bestX = cx }
        }
        return if (bestN == Float.MAX_VALUE) null else bestX to max(1f, kotlin.math.ceil(bestN))
    }

    private fun bestChampX(sim: GateSim): Float {
        var best = 1.5f
        var most = -1f
        for (lane in 0..2) {
            val cx = lane + 0.5f
            var s = 0f
            for (r in sim.squads) if (r.red && abs(r.x - cx) < 0.6f) s += r.count * r.power
            if (s > most) { most = s; best = cx }
        }
        return best
    }
}
