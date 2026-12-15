package com.darthriven.squadrush.game

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

enum class GateOp { ADD, SUB, MUL, DIV, PCT }

enum class GateSide { BLUE, RED, BOTH }

class GateSpec(
    val row: Int,
    val y: Float,
    val x0: Float,
    val x1: Float,
    val op: GateOp,
    val value: Int,
    val side: GateSide = GateSide.BLUE,
    val moveAmp: Float = 0f,
    val moveSpeed: Float = 0f,
    val flipOp: GateOp? = null,
    val flipValue: Int = 0,
    val flipPeriod: Float = 0f,
)

/** The loadout a Gate Wars battle starts with, from permanent upgrades. */
class GateLoadout(
    /** Soldiers the cannon fires per second. */
    val regen: Float,
    /** Seconds a + or − gate takes to refill. */
    val refill: Float,
    /** Multiplier on how much − gates swallow. */
    val sapper: Float,
    val tough: Float,
    val baseHp: Float,
    val siege: Float,
    val champ: Float,
    val champCharge: Float,
    val speed: Float,
) {
    companion object {
        fun from(up: IntArray) = GateLoadout(
            regen = GateStats.regen(up[Upgrades.G_REGEN]).toFloat(),
            refill = GateStats.refill(up[Upgrades.G_CAP]).toFloat(),
            sapper = GateStats.sapper(up[Upgrades.G_LOAD]).toFloat(),
            tough = GateStats.tough(up[Upgrades.G_TOUGH]).toFloat(),
            baseHp = GateStats.baseHp(up[Upgrades.G_BASE]).toFloat(),
            siege = GateStats.siege(up[Upgrades.G_SIEGE]).toFloat(),
            champ = GateStats.champ(up[Upgrades.G_CHAMP]).toFloat(),
            champCharge = GateStats.champCharge(up[Upgrades.G_CHAMP]).toFloat(),
            speed = GateStats.speed(up[Upgrades.G_SPEED]).toFloat(),
        )
    }
}

object GateCampaign {
    const val LEVELS = 50
    val chapterNames = listOf("Boot Camp", "Minefield", "Moving Front", "Red Tide", "Final Siege")
    val chapterBlurbs = listOf(
        "Plus and times gates. Do the maths, steer the stream.",
        "Minus and divide gates join the field. Keep your stream out of them.",
        "Gates slide and flip. Follow the good ones.",
        "Red gates power up enemy squads that walk through them.",
        "Purple gates help whoever passes. Everything at once.",
    )

    fun chapter(n: Int) = (n - 1) / 10
    fun name(n: Int): String = if (n <= 0) "Endless" else "${chapterNames[chapter(n)]} ${(n - 1) % 10 + 1}"
    fun isBoss(n: Int) = n > 0 && n % 10 == 0

    fun intro(n: Int): String? = when (n) {
        1 -> "Your cannon fires a steady stream of soldiers. Drag left and right to steer it through the gates. x gates multiply every soldier that passes. Destroy the red fortress!"
        2 -> "Red squads attack your base. Steer your stream into their column to stop them: troops fight one for one."
        3 -> "+ gates hold a pile of troops that your next soldiers grab, then slowly refill. Sweep across them when they're full, and keep the stream on x gates in between."
        5 -> "Fill the Champion meter by beating red troops, then send in your giant."
        11 -> "Minus gates swallow your troops until they're empty, then refill. Divide gates cut every soldier through them."
        12 -> "Percent gates: +50% is the same as x1.5, on every soldier."
        21 -> "Moving gates slide across the field. Follow the good one with your stream."
        22 -> "Flip gates switch value every few seconds. Watch the timer ring."
        31 -> "Red gates only power up red squads. Stop enemies before they reach one."
        41 -> "Purple gates work for both sides."
        else -> null
    }
}

object GateDesign {
    /** Pressure: share of an expected player's troop flow the red side sends back. Tuned by simulation. */
    val theta = floatArrayOf(
        0.761f, 0.993f, 0.606f, 0.726f, 0.608f, 0.993f, 0.993f, 0.894f, 0.993f, 0.673f,
        0.868f, 0.799f, 0.868f, 0.605f, 0.549f, 0.627f, 0.651f, 0.612f, 0.391f, 0.708f,
        1.132f, 0.721f, 1.170f, 0.327f, 1.331f, 1.313f, 0.875f, 1.048f, 0.806f, 1.331f,
        1.014f, 0.878f, 0.862f, 0.812f, 1.014f, 0.862f, 0.641f, 0.806f, 0.612f, 0.228f,
        0.518f, 0.699f, 0.699f, 0.699f, 0.542f, 0.699f, 0.527f, 0.290f, 0.290f, 0.427f,
    )

    var thetaOverride = -1f
    var timeOverride = -1f

    fun thetaFor(n: Int): Float = if (thetaOverride > 0f) thetaOverride else if (n in 1..theta.size) theta[n - 1] else 0.7f

    fun regen(n: Int): Float = 3.0f * (1f + 0.036f * (n - 1))
    fun tough(n: Int): Float = 1f + 0.018f * (n - 1)
    fun siege(n: Int): Float = 1f + 0.028f * (n - 1)
    fun baseHp(n: Int): Float = 100f * (1f + 0.03f * (n - 1))

    /** Seconds a + or − gate takes to refill, without upgrades. */
    const val REFILL = 5f

    /** Seconds a good player needs to bring down the fortress. */
    fun targetTime(n: Int): Float = if (timeOverride > 0f) timeOverride else 55f + 2f * ((n - 1) % 10) + 4f * GateCampaign.chapter(n)
}

/** The layout and enemy script of a Gate Wars battle. */
class GateLevel(val number: Int, val endless: Boolean = false, stage: Int = 0, designLevel: Int = number) {
    val chapter = if (endless) (2 + stage).coerceAtMost(4) else GateCampaign.chapter(number)
    val design = designLevel
    private val rng = Rng(number * 104729L + stage * 7L + (if (endless) 5_000_011L else 3L))
    val gates = ArrayList<GateSpec>()
    val rowYs = ArrayList<Float>()
    val gain: Float
    val redFlow: Float
    val redHp: Float
    val redInterval: Float
    val bruteChance: Float
    val isBoss = !endless && GateCampaign.isBoss(number)

    init {
        val k = if (endless) 9 else (number - 1) % 10
        val rows = when {
            !endless && number <= 2 -> 1
            chapter == 0 -> 2
            chapter == 1 -> if (k < 4) 2 else 3
            chapter == 2 -> 3
            chapter == 3 -> if (k < 5) 3 else 4
            else -> 4
        }
        val top = 20f
        val bottom = 7f
        for (r in 0 until rows) rowYs.add(if (rows == 1) 12f else bottom + (top - bottom) * r / (rows - 1))
        val s0 = GateDesign.regen(design)
        var s = s0
        for ((r, y) in rowYs.withIndex()) {
            val gainRow = makeRow(r, y, s)
            s *= gainRow
        }
        gain = bestPathGain(s0)
        val n = design
        val theta = GateDesign.thetaFor(n) * (1f + 0.25f * stage)
        val blueFlow = GateDesign.regen(n) * gain * GateDesign.tough(n)
        redFlow = theta * blueFlow
        val bossMul = if (isBoss) 1.35f else 1f
        redHp = blueFlow * GateDesign.targetTime(n) * GateDesign.siege(n) * 0.35f * bossMul * (1f + 0.6f * stage)
        redInterval = when (chapter) {
            0 -> 3.6f
            1 -> 3.4f
            else -> 3.2f
        }
        bruteChance = if (chapter >= 1) 0.12f + 0.04f * chapter else 0f
    }

    /** Gain of the best straight line through the gates for a stream of s soldiers a second (moving gates at rest, flip gates on their good side). */
    fun bestPathGain(s: Float): Float {
        var best = 1f
        var x = 0.05f
        val hard = gates.any { it.moveAmp > 0f || it.flipOp != null }
        while (x < 2.96f) {
            var c = s
            for (g in gates) {
                if (g.side == GateSide.RED || x < g.x0 || x > g.x1) continue
                c = max(0f, apply(g.op, g.value, c))
            }
            best = max(best, c / s)
            x += 0.05f
        }
        return if (hard) 1f + (best - 1f) * 0.8f else best
    }

    private fun goodGate(s: Float, big: Boolean): Pair<GateOp, Int> {
        val roll = rng.float()
        return when {
            chapter >= 1 && roll < 0.15f -> GateOp.PCT to listOf(50, 50, 75, 100)[rng.int(4)]
            roll < 0.55f -> GateOp.MUL to (if (big && rng.chance(0.35f)) 3 else 2)
            else -> GateOp.ADD to max(3, (s * GateDesign.REFILL * rng.range(0.7f, 1.5f)).roundToInt())
        }
    }

    private fun badGate(s: Float): Pair<GateOp, Int> {
        val roll = rng.float()
        return when {
            chapter >= 1 && roll < 0.35f -> GateOp.DIV to (if (rng.chance(0.75f)) 2 else 3)
            chapter >= 1 || roll < 0.8f -> GateOp.SUB to max(3, (s * GateDesign.REFILL * rng.range(0.6f, 1.1f)).roundToInt())
            else -> GateOp.ADD to max(1, (s * GateDesign.REFILL * 0.15f).roundToInt())
        }
    }

    /** Flow model: c soldiers per second in, soldiers per second out. Pools give or take value per refill. */
    private fun apply(op: GateOp, v: Int, c: Float): Float = when (op) {
        GateOp.ADD -> if (c > 0.05f) c + v / GateDesign.REFILL else c
        GateOp.SUB -> max(0f, c - v / GateDesign.REFILL)
        GateOp.MUL -> c * v
        GateOp.DIV -> c / v
        GateOp.PCT -> c * (1f + v / 100f)
    }

    /** Builds one row of gates and returns the gain of its best gate for a squad of size s. */
    private fun makeRow(r: Int, y: Float, s: Float): Float {
        val k = if (endless) 9 else (number - 1) % 10
        val opts = ArrayList<Pair<GateOp, Int>>()
        val moving = chapter >= 2 && r == 1 && (endless || k % 3 != 2)
        val flips = chapter >= 2 && r == 0 && (endless || k % 2 == 1)
        if (moving) {
            val (op, v) = if (rng.chance(0.5f)) GateOp.MUL to 3 else GateOp.MUL to 2
            gates.add(GateSpec(r, y, 1.05f, 1.95f, op, v, moveAmp = 1.0f, moveSpeed = rng.range(0.7f, 1.1f)))
            // a weak consolation gate fills the rest of the row
            return apply(op, v, s) / s * 0.8f
        }
        val three = (chapter >= 1 && rng.chance(0.5f)) || (chapter == 0 && k >= 5 && rng.chance(0.35f))
        val n = if (three) 3 else 2
        val goodCount = if (chapter == 0) n else if (n == 2) (if (rng.chance(0.25f)) 2 else 1) else (if (rng.chance(0.4f)) 2 else 1)
        for (i in 0 until n) opts.add(if (i < goodCount) goodGate(s, s > 8f) else badGate(s))
        // Make one close call: a + gate whose refill roughly matches what a x2 adds to this stream.
        if (goodCount >= 2 && opts.any { it.first == GateOp.MUL && it.second == 2 }) {
            val idx = opts.indexOfFirst { it.first == GateOp.ADD }
            if (idx >= 0) opts[idx] = GateOp.ADD to max(3, (s * GateDesign.REFILL * rng.range(0.8f, 1.25f)).roundToInt())
        }
        // shuffle
        for (i in opts.indices.reversed()) {
            val j = rng.int(i + 1)
            val t = opts[i]; opts[i] = opts[j]; opts[j] = t
        }
        val bounds = if (n == 3) floatArrayOf(0f, 1f, 2f, 3f) else floatArrayOf(0f, 1.5f, 3f)
        var best = 0f
        for (i in 0 until n) {
            var (op, v) = opts[i]
            var side = GateSide.BLUE
            if (chapter >= 3 && !(op == GateOp.SUB || op == GateOp.DIV) && i == n - 1 && rng.chance(if (chapter == 3) 0.45f else 0.3f)) {
                side = GateSide.RED
            } else if (chapter >= 4 && rng.chance(0.25f) && (op == GateOp.MUL || op == GateOp.PCT)) {
                // purple gates multiply whoever walks through
                side = GateSide.BOTH
            }
            if (side == GateSide.RED) {
                // red gates: grow red squads
                op = if (rng.chance(0.5f)) GateOp.MUL else GateOp.ADD
                v = if (op == GateOp.MUL) 2 else max(4, (s * GateDesign.REFILL * 0.5f).roundToInt())
            }
            val flip = flips && i == 0 && side == GateSide.BLUE
            val fo = if (flip) badGate(s) else null
            gates.add(
                GateSpec(
                    r, y, bounds[i] + 0.04f, bounds[i + 1] - 0.04f, op, v, side,
                    flipOp = fo?.first, flipValue = fo?.second ?: 0, flipPeriod = if (flip) rng.range(2.2f, 3.2f) else 0f,
                )
            )
            if (side != GateSide.RED) best = max(best, apply(op, v, s) / s)
        }
        return max(1f, best)
    }
}
