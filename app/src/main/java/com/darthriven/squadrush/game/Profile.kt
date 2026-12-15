package com.darthriven.squadrush.game

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToLong

/** Everything that persists between battles. Saved as simple key=value lines. */
class Profile {
    var coins = 0L
    val laneStars = IntArray(LaneCampaign.LEVELS)
    val gateStars = IntArray(GateCampaign.LEVELS)
    val up = IntArray(Upgrades.COUNT)
    var laneBest = 0      // endless: kills
    var laneBestTime = 0  // endless: seconds survived
    var gateBest = 0      // endless: fortresses destroyed
    var sound = true
    var music = true
    var haptics = true
    val seen = HashSet<String>()

    // stats
    var battles = 0
    var wins = 0
    var kills = 0L
    var gatesPassed = 0L
    var troopsLaunched = 0L
    var cratesOpened = 0L
    var biggestSquad = 0
    var coinsEarned = 0L
    var playSeconds = 0L

    fun stars(mode: Mode) = if (mode == Mode.LANE) laneStars else gateStars

    /** Highest level number unlocked (1-based). */
    fun unlocked(mode: Mode): Int {
        val st = stars(mode)
        var n = 1
        while (n <= st.size && st[n - 1] > 0) n++
        return n.coerceAtMost(st.size)
    }

    fun cleared(mode: Mode): Int = stars(mode).count { it > 0 }
    fun totalStars(mode: Mode): Int = stars(mode).sum()
    fun endlessUnlocked(mode: Mode) = cleared(mode) >= 10

    fun save(): String {
        val sb = StringBuilder()
        fun put(k: String, v: Any) { sb.append(k).append('=').append(v).append('\n') }
        put("v", 2)
        put("coins", coins)
        put("laneStars", laneStars.joinToString(","))
        put("gateStars", gateStars.joinToString(","))
        put("up", up.joinToString(","))
        put("laneBest", laneBest)
        put("laneBestTime", laneBestTime)
        put("gateBest", gateBest)
        put("sound", sound)
        put("music", music)
        put("haptics", haptics)
        put("seen", seen.joinToString(","))
        put("battles", battles)
        put("wins", wins)
        put("kills", kills)
        put("gatesPassed", gatesPassed)
        put("troopsLaunched", troopsLaunched)
        put("cratesOpened", cratesOpened)
        put("biggestSquad", biggestSquad)
        put("coinsEarned", coinsEarned)
        put("playSeconds", playSeconds)
        return sb.toString()
    }

    companion object {
        fun load(text: String): Profile {
            val p = Profile()
            val m = HashMap<String, String>()
            for (line in text.lines()) {
                val i = line.indexOf('=')
                if (i > 0) m[line.substring(0, i)] = line.substring(i + 1)
            }
            fun ints(k: String, into: IntArray) {
                val parts = m[k]?.split(',') ?: return
                for ((i, s) in parts.withIndex()) if (i < into.size) into[i] = s.trim().toIntOrNull() ?: 0
            }
            p.coins = m["coins"]?.toLongOrNull() ?: 0L
            ints("laneStars", p.laneStars)
            ints("gateStars", p.gateStars)
            ints("up", p.up)
            val version = m["v"]?.toIntOrNull() ?: 1
            if (version < 2) {
                // Gate Wars v2 replaced the reserve upgrades (Barracks Size, Quick Deploy) with
                // Gate Engineers and Sappers: refund what was spent on the old ones.
                val oldCap = UpgradeDef(-1, Mode.GATE, "", "", "", 20, 60, 1.22) { "" }
                val oldLoad = UpgradeDef(-1, Mode.GATE, "", "", "", 10, 80, 1.35) { "" }
                for (l in 0 until p.up[Upgrades.G_CAP].coerceAtMost(20)) p.coins += oldCap.cost(l)
                for (l in 0 until p.up[Upgrades.G_LOAD].coerceAtMost(10)) p.coins += oldLoad.cost(l)
                p.up[Upgrades.G_CAP] = 0
                p.up[Upgrades.G_LOAD] = 0
            }
            for (u in Upgrades.all) p.up[u.id] = p.up[u.id].coerceIn(0, u.max)
            p.laneBest = m["laneBest"]?.toIntOrNull() ?: 0
            p.laneBestTime = m["laneBestTime"]?.toIntOrNull() ?: 0
            p.gateBest = m["gateBest"]?.toIntOrNull() ?: 0
            p.sound = m["sound"]?.toBooleanStrictOrNull() ?: true
            p.music = m["music"]?.toBooleanStrictOrNull() ?: true
            p.haptics = m["haptics"]?.toBooleanStrictOrNull() ?: true
            m["seen"]?.split(',')?.filter { it.isNotBlank() }?.let { p.seen.addAll(it) }
            p.battles = m["battles"]?.toIntOrNull() ?: 0
            p.wins = m["wins"]?.toIntOrNull() ?: 0
            p.kills = m["kills"]?.toLongOrNull() ?: 0L
            p.gatesPassed = m["gatesPassed"]?.toLongOrNull() ?: 0L
            p.troopsLaunched = m["troopsLaunched"]?.toLongOrNull() ?: 0L
            p.cratesOpened = m["cratesOpened"]?.toLongOrNull() ?: 0L
            p.biggestSquad = m["biggestSquad"]?.toIntOrNull() ?: 0
            p.coinsEarned = m["coinsEarned"]?.toLongOrNull() ?: 0L
            p.playSeconds = m["playSeconds"]?.toLongOrNull() ?: 0L
            return p
        }
    }
}

object Rewards {
    /** Coins for a first clear of level n with one star. */
    fun base(n: Int): Long {
        val raw = 80.0 * 1.07.pow(n - 1) * (if (n % 10 == 0) 2.0 else 1.0)
        return ((raw / 5).roundToLong() * 5).coerceAtLeast(5)
    }

    /** Coins for a win: full reward on the first clear, a smaller one on replays, plus a bonus for new stars. */
    fun win(n: Int, stars: Int, prevStars: Int): Long {
        val b = base(n)
        val starBonus = (b * 0.3).roundToLong()
        return if (prevStars == 0) b + starBonus * (stars - 1)
        else (b * 0.35).roundToLong() + starBonus * max(0, stars - prevStars)
    }

    /** A little something for trying. */
    fun loss(n: Int, progress: Float): Long = ((base(n) * 0.2 * progress.coerceIn(0f, 1f)) / 5).roundToLong() * 5

    fun laneEndless(kills: Int, seconds: Float): Long = ((kills * 2 + seconds * 3) / 5).toLong() * 5
    fun gateEndless(fortresses: Int, best: Int): Long = (fortresses * 120L + best / 4) / 5 * 5
}
