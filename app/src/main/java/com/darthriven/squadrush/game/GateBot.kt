package com.darthriven.squadrush.game

import kotlin.math.abs
import kotlin.math.max

/**
 * A computer player for Gate Wars: it only steers the stream (and sends the Champion).
 * skill 1 = reads every gate perfectly; 0.5 = a casual human (eyeballs gates, reacts late,
 * aims at lane centres, sometimes forgets to defend).
 */
class GateBot(private val skill: Float, private val style: Style = Style.SMART, seed: Long = 1) {
    enum class Style { SMART, NAIVE, RANDOM }

    private val rng = Rng(seed)
    private var think = 0f
    private var target = 1.5f
    private var pending = 1.5f
    private var delay = 0f
    private var hold = 0f

    fun update(sim: GateSim, dt: Float) {
        if (sim.over) return
        if (delay > 0f) {
            delay -= dt
            if (delay <= 0f) target = pending
        }
        sim.aim(target)
        think -= dt
        if (think > 0f) return
        think = 0.12f + (1f - skill) * 0.4f
        hold -= think
        if (sim.champReady && (skill > 0.7f || rng.chance(0.25f))) {
            val cx = bestChampX(sim)
            target = cx
            pending = cx
            delay = 0f
            sim.aim(cx)
            if (abs(sim.cannonX - cx) < 0.15f) sim.launchChampion()
            return
        }
        val want = when (style) {
            Style.NAIVE -> 1.5f
            Style.RANDOM -> if (hold <= 0f) { hold = 2f; rng.range(0.3f, 2.7f) } else pending
            Style.SMART -> decide(sim)
        }
        if (want != pending) {
            pending = want
            delay = 0.05f + (1f - skill) * 0.35f
        }
    }

    private fun decide(sim: GateSim): Float {
        // 1. Defend: a red squad that the stream in front of it won't stop.
        val threat = uncoveredThreat(sim)
        if (threat != null && !(skill < 0.9f && rng.chance((1f - skill) * 0.15f))) {
            // Through the best gates that still lead into its column.
            val half = threat.width() * 0.35f
            var bx = threat.x
            var best = -1f
            for (dx in floatArrayOf(-half, 0f, half)) {
                val x = (threat.x + dx).coerceIn(0.12f, 2.88f)
                val f = sim.flowAt(x)
                if (f > best) { best = f; bx = x }
            }
            return bx
        }
        // 2. Farm: steer to the line through the gates that turns the stream into the most troops.
        if (hold > 0f) return pending
        var bestX = pending
        var best = sim.flowAt(pending) * 1.05f // a little stickiness, no jitter
        val step = if (skill > 0.8f) 0.05f else 0.5f
        var x = if (skill > 0.8f) 0.12f else 0.5f
        while (x <= 2.88f) {
            var f = sim.flowAt(x)
            if (skill < 0.9f) f *= 1f + (rng.float() - 0.5f) * (1f - skill) * 0.6f
            if (f > best) { best = f; bestX = x }
            x += step
        }
        if (skill < 0.9f) hold = rng.range(0.5f, 1.5f) * (1f - skill)
        return bestX
    }

    /** The red squad to stop first, or null when the base can afford to keep attacking. */
    private fun uncoveredThreat(sim: GateSim): GSquad? {
        var worst: GSquad? = null
        var damage = 0f
        for (r in sim.squads) {
            if (!r.red || r.count <= 0f) continue
            if (r.y > 24f && skill < 0.9f) continue
            var cover = 0f
            for (b in sim.squads) {
                if (b.red || b.y > r.y) continue
                if (abs(b.x - r.x) < (b.width() + r.width()) * 0.42f) cover += sim.projected(b) * sim.load.tough
            }
            // The stream already aimed at it will keep adding troops until they meet.
            if (abs(sim.cannonX - r.x) < r.width() * 0.4f) {
                val meet = max(0f, (r.y - GateSim.LAUNCH_Y) / (GateSim.BLUE_SPEED + GateSim.RED_SPEED))
                cover += sim.flowAt(sim.cannonX) * meet * 0.5f
            }
            if (cover < r.count * r.power * 1.05f) {
                damage += (r.count * r.power - cover / 1.05f) * sim.hitScale
                if (worst == null || r.y < worst.y) worst = r
            }
        }
        if (worst == null) return null
        // Keep farming while the base can soak what's coming, unless it's about to hit.
        val afterHits = sim.blueHp - damage
        val margin = 0.35f + (1f - skill) * 0.1f
        return if (afterHits < sim.load.baseHp * margin || worst.y < 7f) worst else null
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
