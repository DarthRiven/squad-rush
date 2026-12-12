package com.darthriven.squadrush.game

import kotlin.math.max
import kotlin.math.min

/**
 * A computer player for Hold the Line. Used to tune the levels and to drive the demo battles.
 * skill 1 = sharp, 0.5 = a casual human (slow reactions, misjudges timings, misses some supplies).
 */
class LaneBot(private val skill: Float, private val style: Style = Style.SMART, seed: Long = 1) {
    enum class Style { SMART, NAIVE, GREEDY }

    private val rng = Rng(seed)
    private var think = 0f
    private var focus: LaneItem? = null
    private var queued = 1.5f
    private var queueDelay = 0f

    fun update(sim: LaneSim, dt: Float) {
        if (queueDelay > 0f) {
            queueDelay -= dt
            if (queueDelay <= 0f) sim.setTarget(queued)
        }
        think -= dt
        if (think > 0f) return
        think = 0.12f + (1f - skill) * 0.35f
        if (skill < 0.95f && rng.chance((1f - skill) * 0.07f)) {
            // Distracted for a moment: keeps doing whatever it was doing.
            think = rng.range(0.6f, 1.8f)
            return
        }
        val t = decide(sim)
        if (t != queued) {
            queued = t
            queueDelay = 0.05f + (1f - skill) * 0.3f
        }
    }

    private fun slack(sim: LaneSim, lane: Int): Float {
        val list = sim.enemies.filter { it.alive && it.lane == lane && it.y < LaneSim.L + 1f }.sortedBy { it.y }
        if (list.isEmpty()) return 99f
        var cum = 0f
        var worst = 99f
        val misjudge = 1f + (1f - skill) * 0.35f * (rng.float() - 0.4f)
        for (e in list) {
            val d = max(0.01f, sim.dpsVs(e.kind.armor))
            cum += e.hp / d * 1.12f
            val arrive = (e.y - 0.35f) / e.speed * misjudge
            worst = min(worst, arrive - cum)
        }
        return worst
    }

    private fun value(sim: LaneSim, it: LaneItem): Float {
        return when (it.kind) {
            ItemKind.WEAPON -> {
                val w = Weapons.all[it.payload]
                val mid = sim.enemies.filter { e -> e.alive && e.lane == 1 }
                val armored = mid.count { e -> e.kind.armor > 0f } > mid.size / 3
                val r0 = sim.rawHit() / sim.weapon.dmg
                fun eff(x: WeaponDef): Float {
                    val raw = x.dmg * r0
                    val a = if (armored) EnemyKind.SHIELD.armor else 0f
                    val adj = if (a > 0f) raw * raw / (raw + a) else raw
                    var v = x.rate * adj * x.pellets
                    if (x.pierce > 0) v *= 1.25f
                    if (x.splash > 0f) v *= 1.5f
                    if (x.pellets > 1) v *= 0.75f
                    return v
                }
                val ratio = eff(w) / eff(sim.weapon)
                if (ratio < 1.08f) -1f else (ratio - 1f) * 8f
            }
            ItemKind.DAMAGE -> 2.5f
            ItemKind.RATE -> 2.2f
            ItemKind.PIERCE -> 1.4f
            ItemKind.PROMOTE -> 3.5f
            ItemKind.MULTIPLY -> 5f
            ItemKind.MEDIC -> 2f
            ItemKind.GATE -> it.cap / max(1f, sim.count.toFloat()) * 10f
        }
    }

    private fun need(sim: LaneSim, it: LaneItem): Float {
        val d = max(0.01f, sim.dps())
        return if (it.kind == ItemKind.GATE) max(0f, (it.cap - it.value) * it.cost / d) else it.hp / d * 1.1f
    }

    private fun decide(sim: LaneSim): Float {
        val mid = 1.5f
        if (style == Style.NAIVE) {
            // Never leaves the middle except to grab a gate that is already positive.
            return mid
        }
        val slackMid = slack(sim, 1)
        val margin = 0.6f + (1f - skill) * 1.2f
        val cur = sim.lane

        // Gate collection: arriving gates decide where to stand right now.
        for (it in sim.items) {
            if (it.done || it.kind != ItemKind.GATE) continue
            val eta = (it.y - 0.35f) / LaneSim.ITEM_SPEED
            val travel = kotlin.math.abs(sim.x - (it.lane + 0.5f)) / LaneSim.MOVE_SPEED
            if (eta < travel + 0.25f + (1f - skill) * 0.5f) {
                if (it.value >= 1f && (slackMid > -0.5f || it.value >= sim.count * 0.15f)) return it.lane + 0.5f
                if (it.value < 1f && cur == it.lane) return mid
            }
        }
        // Side-lane flankers that will break through soon.
        for (lane in intArrayOf(0, 2)) {
            val s = slack(sim, lane)
            if (s < 1.0f && s < slackMid) return lane + 0.5f
        }
        if (slackMid < margin && style != Style.GREEDY) {
            focus = null
            return mid
        }
        // Keep working on the current item if it is still worth it.
        val f = focus
        if (f != null && !f.done && !(f.kind == ItemKind.GATE && f.value >= f.cap - 0.01f)) {
            val eta = (f.y - 0.35f) / LaneSim.ITEM_SPEED
            val n = need(sim, f)
            if ((n < eta + 0.3f && n < slackMid + 0.5f) || style == Style.GREEDY) return f.lane + 0.5f
        }
        focus = null
        var best: LaneItem? = null
        var bestScore = 0f
        for (it in sim.items) {
            if (it.done) continue
            if (skill < 0.9f && rng.chance((1f - skill) * 0.12f)) continue // didn't notice it this time
            val eta = (it.y - 0.35f) / LaneSim.ITEM_SPEED
            if (it.y > LaneSim.L - 2f) continue
            val n = need(sim, it)
            if (n > eta - 0.2f && it.kind != ItemKind.GATE) continue
            if (it.kind == ItemKind.GATE && it.value + (eta / max(0.01f, it.cost) * sim.dps()) < 1f) continue
            if (it.kind == ItemKind.GATE && it.value >= it.cap - 0.01f) continue
            if (style != Style.GREEDY && n > (slackMid - margin) * 0.75f) continue
            val v = value(sim, it)
            if (v <= 0f) continue
            val score = v / (n + 0.6f)
            if (score > bestScore) { bestScore = score; best = it }
        }
        if (best != null) {
            focus = best
            return best.lane + 0.5f
        }
        return mid
    }
}
