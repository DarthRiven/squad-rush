package com.darthriven.squadrush.game

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

class LaneEnemySpawn(val t: Float, val kind: EnemyKind, val lane: Int, val x: Float, val yOff: Float, val hp: Float)

class LaneItemSpawn(
    val t: Float,
    val kind: ItemKind,
    val lane: Int,
    val hp: Float,
    val payload: Int = 0,
    val v0: Float = 0f,
    val cap: Float = 0f,
    val cost: Float = 1f,
)

/** The loadout a battle starts with, from permanent upgrades. */
class LaneLoadout(
    val squad: Int,
    val dmg: Float,
    val rate: Float,
    val weapon: Int,
    val armor: Float,
    val medicEvery: Float,
    val crateHp: Float,
    val recruit: Float,
    val gateCap: Float = 1f,
) {
    companion object {
        fun from(up: IntArray) = LaneLoadout(
            squad = LaneStats.startSquad(up[Upgrades.L_SQUAD]),
            dmg = LaneStats.dmgMeta(up[Upgrades.L_DMG]).toFloat(),
            rate = LaneStats.rateMeta(up[Upgrades.L_RATE]).toFloat(),
            weapon = up[Upgrades.L_KIT],
            armor = LaneStats.armor(up[Upgrades.L_ARMOR]).toFloat(),
            medicEvery = LaneStats.medicEvery(up[Upgrades.L_MEDIC]).toFloat(),
            crateHp = LaneStats.crateHp(up[Upgrades.L_SALVAGE]).toFloat(),
            recruit = LaneStats.recruit(up[Upgrades.L_RECRUIT]).toFloat(),
            gateCap = LaneStats.gateCap(up[Upgrades.L_GATECAP]).toFloat(),
        )
    }
}

object LaneCampaign {
    const val LEVELS = 50
    val chapterNames = listOf("Outpost", "Iron Wall", "The Swarm", "Flanked", "Last Stand")
    val chapterBlurbs = listOf(
        "Grunts march down the middle. Learn to slip out and grab supplies.",
        "Shield troopers shrug off small bullets. Big guns and sniper rounds cut through.",
        "Runners sprint in swarms. Rockets and spread fire shine here.",
        "Enemies now creep down the supply lanes too, and they block your shots.",
        "Everything at once, with Warlords in the middle of the fight.",
    )

    fun chapter(n: Int) = (n - 1) / 10
    fun name(n: Int): String = if (n <= 0) "Endless" else "${chapterNames[chapter(n)]} ${(n - 1) % 10 + 1}"
    fun isBoss(n: Int) = n > 0 && n % 10 == 0

    /** New idea introduced on this level, shown before the battle starts. */
    fun intro(n: Int): String? = when (n) {
        1 -> "Your squad fires up its lane. Drag left or right to switch lanes. Enemies march down the middle; supplies roll down the sides."
        2 -> "Troop gates (right lane) climb as you shoot them. Stand in the lane when one arrives to collect it, but step away from negative ones."
        3 -> "Armory crates (left lane) break open when you shoot them: new guns, damage and fire rate. Only take a gun if it's an upgrade."
        5 -> "Stand on a lane line and your squad splits its fire between both lanes."
        10 -> "A Warlord leads this assault. Bring firepower."
        11 -> "Shield troopers: armour soaks up small hits. Sniper rounds, rockets and promoted troops cut through."
        21 -> "Runners: fast and fragile, in big swarms. Rockets and fast-firing guns are your friends."
        31 -> "Flankers: enemies now walk down the supply lanes too. They block your shots and still hurt if they reach you."
        41 -> "Last Stand: Warlords can appear mid-battle. Keep your squad growing."
        else -> null
    }
}

/**
 * Designed difficulty curves. Everything in a level is sized against what a player who grabs most
 * supplies would have at that moment, using the upgrades a typical player owns by that level.
 */
object LaneDesign {
    /** Pressure: the share of an expected squad's firepower that the middle lane needs. Tuned by simulation. */
    val theta = floatArrayOf(
        0.700f, 0.750f, 0.618f, 1.063f, 0.859f, 1.063f, 0.944f, 0.869f, 1.063f, 0.904f,
        1.134f, 0.701f, 1.134f, 0.882f, 1.005f, 0.906f, 0.973f, 1.134f, 0.905f, 1.000f,
        0.900f, 0.735f, 0.848f, 0.922f, 1.047f, 0.865f, 1.047f, 0.864f, 1.047f, 0.925f,
        0.846f, 0.991f, 1.600f, 1.600f, 1.562f, 1.308f, 1.396f, 1.266f, 1.600f, 1.600f,
        1.308f, 1.044f, 1.440f, 1.600f, 1.600f, 1.410f, 1.600f, 1.534f, 1.082f, 1.370f,
    )

    /** Starting soldiers a typical player has by level n. */
    fun squad(n: Int): Float = 5f + 0.32f * (n - 1)

    /** Damage x fire-rate multiplier a typical player has by level n. */
    fun meta(n: Int): Float = 1.035f.pow(n - 1)

    /** Used by the balancing tools only. */
    var thetaOverride = -1f

    fun thetaFor(n: Int): Float = if (thetaOverride > 0f) thetaOverride else if (n in 1..theta.size) theta[n - 1] else 0.9f

    fun duration(n: Int): Float {
        val c = LaneCampaign.chapter(n)
        val k = (n - 1) % 10
        return 58f + 3f * k + 6f * c
    }
}

/** Writes the spawn script for a level (or keeps writing it, in endless). */
class LaneDirector(val number: Int, val endless: Boolean, private val designLevel: Int = number) {
    val chapter = if (endless) 4 else LaneCampaign.chapter(number)
    val duration = if (endless) Float.MAX_VALUE else LaneDesign.duration(number)
    val isBoss = !endless && LaneCampaign.isBoss(number)
    private val theta0 = LaneDesign.thetaFor(designLevel)
    private val s0 = LaneDesign.squad(designLevel)
    private val m0 = LaneDesign.meta(designLevel)
    private val rng = Rng(number * 7919L + (if (endless) 99991L else 17L))

    val enemies = ArrayDeque<LaneEnemySpawn>()
    val items = ArrayDeque<LaneItemSpawn>()

    private var enemyCursor = 3.5f
    private var armoryCursor = 4.5f
    private var barracksCursor = 1.5f
    private var armoryIndex = 0
    private var barracksIndex = 0
    private var bossDone = false
    private var midBossDone = false
    private var bestWeaponOffered = 0
    var totalEnemies = 0
        private set

    fun expCount(t: Float): Float = s0 * (1f + max(0f, t - 8f) / 13f)
    fun perSoldier(t: Float): Float = 1.6f * (1f + max(0f, t - 6f) / 32f)
    fun expDps(t: Float): Float = expCount(t) * perSoldier(t) * m0
    private fun theta(t: Float): Float = if (endless) theta0 + 0.0012f * t else theta0

    /** Enemy hit points arriving per second at time t. The opening is gentle so there is time to grab the first supplies. */
    fun budget(t: Float): Float = theta(t) * expDps(t) * (0.4f + 0.6f * min(1f, t / 28f))

    private val itemsEnd get() = duration - 12f

    fun fill(until: Float) {
        val stopAt = min(until, duration - 7f)
        while (enemyCursor < stopAt) {
            spawnPack(enemyCursor)
            val gap = when (chapter) {
                0 -> rng.range(2.3f, 3.3f)
                1 -> rng.range(2.4f, 3.4f)
                else -> rng.range(2.2f, 3.2f)
            }
            enemyCursor += gap
        }
        while (armoryCursor < min(until, itemsEnd)) {
            spawnArmory(armoryCursor)
            armoryCursor += rng.range(7.5f, 9.5f)
        }
        while (barracksCursor < min(until, itemsEnd)) {
            spawnBarracks(barracksCursor)
            barracksCursor += rng.range(6.5f, 8.5f)
        }
        if (!endless && isBoss && !midBossDone && until >= duration * 0.5f) {
            midBossDone = true
            addEnemy(LaneEnemySpawn(duration * 0.5f, EnemyKind.BOSS, 1, 1.5f, 0f, budget(duration * 0.5f) * 7f))
        }
        if (!endless && chapter >= 4 && !midBossDone && until >= duration * 0.55f) {
            midBossDone = true
            addEnemy(LaneEnemySpawn(duration * 0.55f, EnemyKind.BOSS, 1, 1.5f, 0f, budget(duration * 0.55f) * 5f))
        }
        if (!endless && !bossDone && until >= duration - 7f) {
            bossDone = true
            val k = if (isBoss) 17f else 11f
            addEnemy(LaneEnemySpawn(duration - 7f, EnemyKind.BOSS, 1, 1.5f, 0f, budget(duration) * k))
        }
        if (endless) {
            // A Warlord every 75 seconds.
            while (endlessBossAt < until) {
                addEnemy(LaneEnemySpawn(endlessBossAt, EnemyKind.BOSS, 1, 1.5f, 0f, budget(endlessBossAt) * 9f))
                endlessBossAt += 75f
            }
        }
    }

    private var endlessBossAt = 70f

    private fun addItem(s: LaneItemSpawn) {
        if (items.isEmpty() || items.last().t <= s.t) items.addLast(s)
        else {
            val idx = items.indexOfFirst { it.t > s.t }
            items.add(if (idx < 0) items.size else idx, s)
        }
    }

    private fun addEnemy(s: LaneEnemySpawn) {
        // keep sorted by time
        if (enemies.isEmpty() || enemies.last().t <= s.t) enemies.addLast(s)
        else {
            val idx = enemies.indexOfFirst { it.t > s.t }
            enemies.add(if (idx < 0) enemies.size else idx, s)
        }
        totalEnemies++
    }

    private fun spawnPack(t: Float) {
        val f = if (endless) 0.6f else t / duration
        val gap = 2.8f
        var hp = budget(t) * gap
        val kinds = ArrayList<EnemyKind>()
        var lane = 1
        val roll = rng.float()
        when {
            chapter >= 3 && roll < 0.22f -> {
                // Flankers walk down a supply lane.
                lane = if (rng.chance(0.5f)) 0 else 2
                repeat(rng.intRange(2, 4)) { kinds.add(EnemyKind.GRUNT) }
                hp *= 0.55f
            }
            chapter >= 2 && roll < 0.42f -> {
                repeat(rng.intRange(6, 10)) { kinds.add(EnemyKind.RUNNER) }
            }
            chapter >= 1 && roll < 0.62f -> {
                repeat(rng.intRange(2, 3)) { kinds.add(EnemyKind.SHIELD) }
                repeat(rng.intRange(1, 3)) { kinds.add(EnemyKind.GRUNT) }
            }
            else -> {
                repeat(rng.intRange(3, 5) + chapter / 2) { kinds.add(EnemyKind.GRUNT) }
                if (f > 0.35f && rng.chance(0.45f)) kinds.add(EnemyKind.BRUTE)
                if (chapter >= 2 && rng.chance(0.3f)) kinds.add(EnemyKind.RUNNER)
            }
        }
        val weight = kinds.sumOf { it.hpMul.toDouble() }.toFloat()
        for ((i, k) in kinds.withIndex()) {
            // Armoured troops count for less raw HP: armour already makes them tougher.
            val each = hp * k.hpMul / weight * (if (k.armor > 0f) 0.5f else 1f)
            val half = 0.33f - k.width * 0.4f
            val x = lane + 0.5f + rng.range(-half, half)
            val yOff = (i / 3) * 0.7f + rng.range(0f, 0.5f)
            addEnemy(LaneEnemySpawn(t + rng.range(0f, 0.6f), k, lane, x, yOff, max(1f, each)))
        }
    }

    private fun weaponFor(f: Float): Int {
        val pool = Weapons.pool(chapter).sortedBy { Weapons.all[it].dps }
        val idx = (f * pool.size + rng.range(-0.6f, 0.6f)).roundToInt().coerceIn(0, pool.size - 1)
        var w = pool[idx]
        // Avoid offering the same gun twice in a row.
        if (w == bestWeaponOffered && pool.size > 1) w = pool[(idx + 1).coerceAtMost(pool.size - 1)]
        bestWeaponOffered = w
        return w
    }

    private fun spawnArmory(t: Float) {
        val f = if (endless) 0.5f + 0.5f * rng.float() else t / duration
        val arrive = t + 3f
        val i = armoryIndex++
        val kind = when {
            i % 3 == 0 -> ItemKind.WEAPON
            chapter >= 1 && i % 5 == 4 -> ItemKind.PIERCE
            i % 2 == 1 -> ItemKind.DAMAGE
            else -> ItemKind.RATE
        }
        val hold = when (kind) {
            ItemKind.WEAPON -> 3.0f
            ItemKind.PIERCE -> 2.8f
            else -> 2.4f
        }
        val payload = if (kind == ItemKind.WEAPON) weaponFor(f) else 0
        addItem(LaneItemSpawn(t, kind, 0, expDps(arrive) * hold, payload))
    }

    private fun spawnBarracks(t: Float) {
        val f = if (endless) 0.5f else t / duration
        val i = barracksIndex++
        val arrive = t + 14f
        val kind = when {
            !endless && i == 3 -> ItemKind.PROMOTE
            !endless && chapter >= 1 && i == 1 -> ItemKind.MEDIC
            !endless && chapter >= 2 && i == 5 -> ItemKind.MULTIPLY
            !endless && f > 0.62f && i == 6 -> ItemKind.PROMOTE
            endless && i % 5 == 3 -> ItemKind.PROMOTE
            endless && i % 7 == 5 -> ItemKind.MULTIPLY
            else -> ItemKind.GATE
        }
        when (kind) {
            ItemKind.GATE -> {
                val c = expCount(arrive)
                val v0 = -(1f + 0.12f * c).roundToInt().toFloat()
                val cap = (2f + 0.28f * c).roundToInt().toFloat()
                val cost = expDps(t + 5f) * 2.8f / (cap - v0)
                addItem(LaneItemSpawn(t, kind, 2, 0f, 0, v0, cap, cost))
            }
            ItemKind.PROMOTE -> addItem(LaneItemSpawn(t, kind, 2, expDps(t + 3f) * 3.4f))
            ItemKind.MULTIPLY -> addItem(LaneItemSpawn(t, kind, 2, expDps(t + 3f) * 4.2f))
            else -> addItem(LaneItemSpawn(t, kind, 2, expDps(t + 3f) * 2.6f))
        }
    }

    fun finished(time: Float) = !endless && time >= duration - 7f && enemies.isEmpty()
}
