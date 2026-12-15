package com.darthriven.squadrush.game

import kotlin.math.pow
import kotlin.math.roundToLong

/** A gun your squad can carry in Hold the Line. Damage and rate are per soldier. */
class WeaponDef(
    val id: Int,
    val name: String,
    val short: String,
    val rate: Float,
    val dmg: Float,
    val pellets: Int = 1,
    val spread: Float = 0f,
    val pierce: Int = 0,
    val splash: Float = 0f,
    val color: Long,
    val blurb: String,
) {
    /** Damage per second per soldier against a single unarmoured target (all pellets hitting). */
    val dps: Float get() = rate * dmg * pellets
}

object Weapons {
    val PISTOL = WeaponDef(0, "Pistol", "PST", 1.6f, 1.0f, color = 0xFFFFE08AL, blurb = "Standard issue.")
    val RIFLE = WeaponDef(1, "Rifle", "RFL", 2.2f, 1.4f, color = 0xFFFFD45AL, blurb = "Steady and reliable.")
    val SMG = WeaponDef(2, "SMG", "SMG", 5.4f, 0.78f, color = 0xFFFFF3B0L, blurb = "Fast, but armour shrugs it off.")
    val CARBINE = WeaponDef(3, "Carbine", "CRB", 3.4f, 1.3f, color = 0xFFFFD27AL, blurb = "Quick and accurate. Hits harder than an SMG.")
    val ASSAULT = WeaponDef(4, "Assault Rifle", "AR", 3.6f, 1.45f, color = 0xFFFFE066L, blurb = "The all-rounder.")
    val SNIPER = WeaponDef(5, "Sniper", "SNP", 0.9f, 7.5f, pierce = 3, color = 0xFFB8F2FFL, blurb = "Huge hits that punch through armour and rows.")
    val ROCKET = WeaponDef(6, "Rockets", "RKT", 0.85f, 6.5f, splash = 0.55f, color = 0xFFFF8A4AL, blurb = "Explodes. Great against packs.")
    val MINIGUN = WeaponDef(7, "Minigun", "MIN", 10f, 0.95f, color = 0xFFFFF09AL, blurb = "A wall of lead.")
    val LASER = WeaponDef(8, "Laser", "LSR", 6f, 2.1f, pierce = 99, color = 0xFF7DF9FFL, blurb = "Pierces everything in the lane.")

    val all = listOf(PISTOL, RIFLE, SMG, CARBINE, ASSAULT, SNIPER, ROCKET, MINIGUN, LASER)

    /** Weapons that can drop, by chapter (0-based). */
    fun pool(chapter: Int): List<Int> = when (chapter) {
        0 -> listOf(1, 2, 3, 4)
        1 -> listOf(1, 2, 3, 4, 5, 6)
        2 -> listOf(2, 3, 4, 5, 6, 7)
        else -> listOf(3, 4, 5, 6, 7, 8)
    }
}

enum class EnemyKind(
    val title: String,
    val hpMul: Float,
    val speed: Float,
    val power: Int,
    val width: Float,
    val armor: Float,
) {
    GRUNT("Grunt", 1f, 2.0f, 1, 0.20f, 0f),
    RUNNER("Runner", 0.5f, 3.4f, 1, 0.16f, 0f),
    BRUTE("Brute", 6f, 1.35f, 4, 0.34f, 0f),
    SHIELD("Shield", 2.5f, 1.7f, 2, 0.25f, 1.6f),
    BOSS("Warlord", 1f, 0.8f, 60, 0.70f, 0.6f),
}

enum class ItemKind(val armory: Boolean) {
    WEAPON(true), DAMAGE(true), RATE(true), PIERCE(true),
    GATE(false), PROMOTE(false), MULTIPLY(false), MEDIC(false),
}

object Troops {
    val tierNames = listOf("Recruits", "Veterans", "Elites", "Commandos")
    val tierMult = floatArrayOf(1f, 1.35f, 1.8f, 2.4f)
}

enum class Mode { LANE, GATE }

/** A permanent upgrade bought with coins between battles. */
class UpgradeDef(
    val id: Int,
    val mode: Mode,
    val icon: String,
    val name: String,
    val desc: String,
    val max: Int,
    val baseCost: Long,
    val growth: Double,
    val effect: (Int) -> String,
) {
    fun cost(level: Int): Long {
        val raw = baseCost * growth.pow(level.toDouble())
        // Round to friendly numbers.
        val mag = when {
            raw < 100 -> 5.0
            raw < 1_000 -> 10.0
            raw < 10_000 -> 50.0
            raw < 100_000 -> 250.0
            else -> 1000.0
        }
        return ((raw / mag).roundToLong() * mag).toLong().coerceAtLeast(5)
    }
}

object Upgrades {
    // Hold the Line
    const val L_SQUAD = 0
    const val L_DMG = 1
    const val L_RATE = 2
    const val L_KIT = 3
    const val L_ARMOR = 4
    const val L_MEDIC = 5
    const val L_SALVAGE = 6
    const val L_RECRUIT = 7
    const val L_GATECAP = 16

    // Gate Wars
    const val G_REGEN = 8
    const val G_CAP = 9
    const val G_LOAD = 10
    const val G_TOUGH = 11
    const val G_BASE = 12
    const val G_SIEGE = 13
    const val G_CHAMP = 14
    const val G_SPEED = 15

    const val COUNT = 17

    private fun pct(v: Double) = "${(v * 100).toInt()}%"

    val all: List<UpgradeDef> = listOf(
        UpgradeDef(L_SQUAD, Mode.LANE, "👥", "Bigger Squad", "Soldiers you start every battle with.", 25, 60, 1.21) { "${LaneStats.startSquad(it)} soldiers" },
        UpgradeDef(L_DMG, Mode.LANE, "🎯", "Marksmanship", "Damage of every bullet.", 30, 50, 1.2) { "+" + pct(LaneStats.dmgMeta(it) - 1.0) + " damage" },
        UpgradeDef(L_RATE, Mode.LANE, "⚡", "Drill Sergeant", "How fast your squad fires.", 20, 70, 1.24) { "+" + pct(LaneStats.rateMeta(it) - 1.0) + " fire rate" },
        UpgradeDef(L_KIT, Mode.LANE, "🔫", "Starting Kit", "The gun you deploy with.", 4, 400, 3.6) { Weapons.all[it].name },
        UpgradeDef(L_ARMOR, Mode.LANE, "🦺", "Body Armour", "Fewer soldiers lost when enemies break through.", 10, 120, 1.42) { "-" + pct(LaneStats.armor(it)) + " losses" },
        UpgradeDef(L_MEDIC, Mode.LANE, "⛑", "Field Medic", "A fresh soldier joins every few seconds.", 10, 150, 1.45) { if (it == 0) "None" else "+1 every ${LaneStats.medicEvery(it).toInt()}s" },
        UpgradeDef(L_SALVAGE, Mode.LANE, "📦", "Quartermaster", "Supply crates break open faster.", 10, 100, 1.4) { "-" + pct(1.0 - LaneStats.crateHp(it)) + " crate armour" },
        UpgradeDef(L_RECRUIT, Mode.LANE, "📣", "Recruiter", "Troop gates start higher and climb faster when you shoot them.", 10, 110, 1.4) { "+" + pct(LaneStats.recruit(it) - 1.0) + " climb speed" },
        UpgradeDef(L_GATECAP, Mode.LANE, "🚩", "Rally Point", "Troop gates can climb much higher before they max out.", 10, 150, 1.42) { "x" + fmt1(LaneStats.gateCap(it)) + " gate max" },

        UpgradeDef(G_REGEN, Mode.GATE, "🚚", "Supply Lines", "Soldiers your cannon fires every second.", 30, 50, 1.16) { "${fmt1(GateStats.regen(it))}/s" },
        UpgradeDef(G_CAP, Mode.GATE, "🔧", "Gate Engineers", "+ gates refill faster after your troops empty them.", 10, 80, 1.35) { "${fmt1(GateStats.refill(it))}s refill" },
        UpgradeDef(G_LOAD, Mode.GATE, "🧯", "Sappers", "− gates swallow fewer of your troops.", 10, 90, 1.35) { "-" + pct(1.0 - GateStats.sapper(it)) + " drain" },
        UpgradeDef(G_TOUGH, Mode.GATE, "💪", "Combat Training", "Each blue soldier fights like more than one.", 30, 60, 1.16) { "x${fmt2(GateStats.tough(it))} strength" },
        UpgradeDef(G_BASE, Mode.GATE, "🏰", "Fortifications", "Your base's hit points.", 20, 70, 1.2) { "${GateStats.baseHp(it).toInt()} HP" },
        UpgradeDef(G_SIEGE, Mode.GATE, "🔨", "Siege Gear", "Damage your troops do to the red fortress.", 20, 70, 1.2) { "x${fmt2(GateStats.siege(it))} damage" },
        UpgradeDef(G_CHAMP, Mode.GATE, "🛡", "Champion", "A giant you can send in when the meter fills.", 20, 90, 1.25) { "${GateStats.champStrengthPct(it)}% strength" },
        UpgradeDef(G_SPEED, Mode.GATE, "👟", "Forced March", "How fast your squads run.", 10, 90, 1.35) { "+" + pct(GateStats.speed(it) - 1.0) + " speed" },
    ).sortedBy { it.id } // index == id

    fun forMode(m: Mode) = all.filter { it.mode == m }
}

fun fmt1(v: Double): String {
    val r = (v * 10).roundToLong()
    return "${r / 10}.${r % 10}"
}

fun fmt2(v: Double): String {
    val r = (v * 100).roundToLong()
    val frac = r % 100
    return "${r / 100}." + (if (frac < 10) "0$frac" else "$frac")
}

/** What the Hold the Line upgrades do. */
object LaneStats {
    fun startSquad(l: Int) = 5 + l
    fun dmgMeta(l: Int) = 1.0 + 0.08 * l
    fun rateMeta(l: Int) = 1.0 + 0.05 * l
    fun armor(l: Int) = 0.05 * l
    fun medicEvery(l: Int) = if (l <= 0) 0.0 else 30.0 / l
    fun crateHp(l: Int) = 1.0 - 0.05 * l
    fun recruit(l: Int) = 1.0 + 0.06 * l
    fun gateCap(l: Int) = 1.0 + 0.1 * l
}

/** What the Gate Wars upgrades do. */
object GateStats {
    fun regen(l: Int) = 3.0 * (1.0 + 0.08 * l)
    fun refill(l: Int) = 5.0 / (1.0 + 0.06 * l)
    fun sapper(l: Int) = 1.0 - 0.05 * l
    fun tough(l: Int) = 1.0 + 0.04 * l
    fun baseHp(l: Int) = 100.0 * (1.0 + 0.1 * l)
    fun siege(l: Int) = 1.0 + 0.08 * l
    fun champ(l: Int) = 1.0 + 0.12 * l
    fun champStrengthPct(l: Int) = (champ(l) * 100).toInt()
    fun champCharge(l: Int) = 1.0 / (1.0 + 0.05 * l)
    fun speed(l: Int) = 1.0 + 0.04 * l
}

object Format {
    fun num(v: Long): String = when {
        v < 0 -> "-" + num(-v)
        v < 10_000 -> v.toString()
        v < 1_000_000 -> trim(v / 1000.0) + "K"
        v < 1_000_000_000 -> trim(v / 1_000_000.0) + "M"
        else -> trim(v / 1_000_000_000.0) + "B"
    }

    fun num(v: Int): String = num(v.toLong())

    fun num(v: Float): String = num(kotlin.math.round(v).toLong())

    private fun trim(x: Double): String = when {
        x >= 100 -> x.toLong().toString()
        x >= 10 -> fmt1(x).removeSuffix(".0")
        else -> fmt2(x).removeSuffix("0").removeSuffix(".0")
    }
}
