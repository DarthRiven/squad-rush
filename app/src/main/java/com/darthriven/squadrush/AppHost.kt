package com.darthriven.squadrush

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.darthriven.squadrush.game.EnemyKind
import com.darthriven.squadrush.game.Format
import com.darthriven.squadrush.game.GateBot
import com.darthriven.squadrush.game.GateCampaign
import com.darthriven.squadrush.game.GateEvent
import com.darthriven.squadrush.game.GateLoadout
import com.darthriven.squadrush.game.GateOp
import com.darthriven.squadrush.game.GateSide
import com.darthriven.squadrush.game.GateSim
import com.darthriven.squadrush.game.ItemKind
import com.darthriven.squadrush.game.LaneBot
import com.darthriven.squadrush.game.LaneCampaign
import com.darthriven.squadrush.game.LaneEvent
import com.darthriven.squadrush.game.LaneLoadout
import com.darthriven.squadrush.game.LaneSim
import com.darthriven.squadrush.game.Mode
import com.darthriven.squadrush.game.Profile
import com.darthriven.squadrush.game.Rewards
import com.darthriven.squadrush.game.Upgrades
import com.darthriven.squadrush.ui.Fx
import kotlin.math.max
import kotlin.math.min

enum class Screen { HOME, MAP, UPGRADES, SETTINGS, BATTLE }

/** A running battle in either mode. */
class Battle(val mode: Mode, val level: Int, val endless: Boolean, val lane: LaneSim?, val gate: GateSim?) {
    var laneBot: LaneBot? = null
    var gateBot: GateBot? = null
    var paused by mutableStateOf(false)
    var clock = 0f
    val over: Boolean get() = lane?.over ?: gate?.over ?: true
    val won: Boolean get() = lane?.won ?: gate?.won ?: false
}

class ResultInfo(
    val mode: Mode,
    val level: Int,
    val endless: Boolean,
    val won: Boolean,
    val stars: Int,
    val prevStars: Int,
    val coins: Long,
    val lines: List<Pair<String, String>>,
    val newBest: Boolean,
)

class Banner(val text: String, val sub: String, val color: Long, val born: Float)

/** Owns the profile, the current screen, the running battle and everything the UI observes. */
class AppHost(private val ctx: Context) {
    private val prefs = ctx.getSharedPreferences("squad_rush", Context.MODE_PRIVATE)
    val profile: Profile = prefs.getString("save", null)?.let { runCatching { Profile.load(it) }.getOrNull() } ?: Profile()
    val sound = Sound(ctx)
    val fx = Fx()
    var pendingDemo: String? = null

    var screen by mutableStateOf(Screen.HOME)
    var mapMode by mutableStateOf(Mode.LANE)
    var upgradeMode by mutableStateOf(Mode.LANE)
    var battle by mutableStateOf<Battle?>(null)
        private set
    var result by mutableStateOf<ResultInfo?>(null)
    var intro by mutableStateOf<String?>(null)
    var banner by mutableStateOf<Banner?>(null)
    var hint by mutableStateOf<String?>(null)

    /** Increments ~10x a second so text-based HUD refreshes. */
    var tick by mutableLongStateOf(0L)
        private set
    /** Increments every frame: canvases read this to redraw. */
    var frame by mutableLongStateOf(0L)
        private set
    /** Bumped when the profile changes (coins, upgrades, stars). */
    var profileVersion by mutableLongStateOf(0L)
        private set

    var clock = 0f
        private set

    private var lastNanos = 0L
    private var hudClock = 0f
    private var shotClock = 0f
    private var vibrator: Vibrator? = null
    private var lastBuzz = 0L
    private var fortressDmg = 0f
    private var fortressX = 1.5f
    private var fortressClock = 0f
    private var hintIndex = 0
    private var hintClock = 0f

    init {
        sound.sfxOn = profile.sound
        sound.musicOn = profile.music
        vibrator = findVibrator()
    }

    @Suppress("DEPRECATION")
    private fun findVibrator(): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        else ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    } catch (_: Exception) {
        null
    }

    // ------------------------------------------------------------------ lifecycle

    fun onResume() {
        lastNanos = 0L
        sound.resumeMusic()
        pendingDemo?.let { runCatching { applyDemo(it) } }
        pendingDemo = null
    }

    fun onPause() {
        battle?.let { if (!it.over && it.laneBot == null && it.gateBot == null) it.paused = true }
        save()
        sound.pauseMusic()
    }

    fun save() {
        prefs.edit().putString("save", profile.save()).apply()
    }

    private fun changed() {
        profileVersion++
        save()
    }

    /** Back button: returns false when the app should close. */
    fun back(): Boolean {
        click()
        if (intro != null) {
            intro = null
            return true
        }
        if (screen == Screen.BATTLE) {
            val b = battle ?: return true
            if (result != null) exitBattle() else b.paused = !b.paused
            return true
        }
        if (screen == Screen.HOME) return false
        screen = Screen.HOME
        return true
    }

    fun click() = sound.play(Sfx.CLICK, 0.6f)

    fun buzz(ms: Long, strength: Int = 120) {
        if (!profile.haptics) return
        val now = System.currentTimeMillis()
        if (now - lastBuzz < 60) return
        lastBuzz = now
        try {
            vibrator?.vibrate(VibrationEffect.createOneShot(ms, strength.coerceIn(1, 255)))
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ navigation

    fun openMap(mode: Mode) {
        click()
        mapMode = mode
        screen = Screen.MAP
    }

    fun openUpgrades(mode: Mode) {
        click()
        upgradeMode = mode
        screen = Screen.UPGRADES
    }

    fun openSettings() {
        click()
        screen = Screen.SETTINGS
    }

    fun home() {
        click()
        screen = Screen.HOME
    }

    fun startLevel(mode: Mode, level: Int, endless: Boolean = false, auto: Boolean = false) {
        fx.clear()
        result = null
        banner = null
        hint = null
        hintIndex = 0
        hintClock = 0f
        val b = if (mode == Mode.LANE) {
            val design = if (endless) max(10, profile.cleared(Mode.LANE)) else level
            Battle(mode, level, endless, LaneSim(if (endless) design else level, LaneLoadout.from(profile.up), endless, design), null)
        } else {
            val design = if (endless) max(10, profile.cleared(Mode.GATE)) else level
            Battle(mode, level, endless, null, GateSim(if (endless) design else level, GateLoadout.from(profile.up), endless, design))
        }
        if (auto) {
            b.laneBot = if (mode == Mode.LANE) LaneBot(1f, LaneBot.Style.SMART, 3) else null
            b.gateBot = if (mode == Mode.GATE) GateBot(0.8f, GateBot.Style.SMART, 3) else null
        }
        battle = b
        screen = Screen.BATTLE
        val introText = if (endless) null else if (mode == Mode.LANE) LaneCampaign.intro(level) else GateCampaign.intro(level)
        val key = "${mode.name}-$level"
        if (introText != null && !auto && key !in profile.seen) {
            intro = introText
            profile.seen.add(key)
            save()
        }
        sound.play(Sfx.LAUNCH, 0.6f)
    }

    fun retry() {
        val b = battle ?: return
        click()
        startLevel(b.mode, b.level, b.endless)
    }

    fun next() {
        val b = battle ?: return
        click()
        val max = if (b.mode == Mode.LANE) LaneCampaign.LEVELS else GateCampaign.LEVELS
        if (!b.endless && b.level < max) startLevel(b.mode, b.level + 1) else exitBattle()
    }

    fun exitBattle() {
        val b = battle
        battle = null
        result = null
        intro = null
        banner = null
        hint = null
        fx.clear()
        mapMode = b?.mode ?: mapMode
        screen = if (b != null && !b.endless) Screen.MAP else Screen.HOME
    }

    fun quitBattle() {
        val b = battle ?: return
        click()
        if (!b.over) {
            profile.battles++
            changed()
        }
        exitBattle()
    }

    // ------------------------------------------------------------------ upgrades & settings

    fun canBuy(id: Int): Boolean {
        val u = Upgrades.all[id]
        val l = profile.up[id]
        return l < u.max && profile.coins >= u.cost(l)
    }

    fun buy(id: Int) {
        val u = Upgrades.all[id]
        val l = profile.up[id]
        if (l >= u.max) return
        val c = u.cost(l)
        if (profile.coins < c) return
        profile.coins -= c
        profile.up[id] = l + 1
        sound.play(Sfx.UPGRADE, 0.8f)
        buzz(25, 80)
        changed()
    }

    fun toggleSound() { profile.sound = !profile.sound; sound.sfxOn = profile.sound; click(); changed() }
    fun toggleMusic() { profile.music = !profile.music; sound.musicOn = profile.music; click(); changed() }
    fun toggleHaptics() { profile.haptics = !profile.haptics; click(); changed() }

    fun resetProgress() {
        val fresh = Profile()
        fresh.sound = profile.sound
        fresh.music = profile.music
        fresh.haptics = profile.haptics
        profile.coins = 0
        profile.laneStars.fill(0)
        profile.gateStars.fill(0)
        profile.up.fill(0)
        profile.laneBest = 0; profile.laneBestTime = 0; profile.gateBest = 0
        profile.seen.clear()
        profile.battles = 0; profile.wins = 0; profile.kills = 0; profile.gatesPassed = 0
        profile.troopsLaunched = 0; profile.cratesOpened = 0; profile.biggestSquad = 0
        profile.coinsEarned = 0; profile.playSeconds = 0
        changed()
    }

    // ------------------------------------------------------------------ frame loop

    fun frame(nanos: Long) {
        if (lastNanos == 0L) { lastNanos = nanos; return }
        val dt = ((nanos - lastNanos) / 1e9).toFloat().coerceIn(0f, 0.1f)
        lastNanos = nanos
        clock += dt
        if (clock > 3600f) clock -= 3600f
        fx.update(dt)
        val b = battle
        if (b != null && screen == Screen.BATTLE && !b.paused && intro == null && result == null) {
            b.clock += dt
            if (b.lane != null) runLane(b, b.lane, dt)
            if (b.gate != null) runGate(b, b.gate, dt)
            if (b.over && result == null) finishBattle(b)
        }
        banner?.let { if (clock - it.born > 2.4f) banner = null }
        hudClock += dt
        if (hudClock >= 0.1f) {
            hudClock = 0f
            tick++
        }
        frame++
    }

    private fun runLane(b: Battle, sim: LaneSim, dt: Float) {
        b.laneBot?.let { bot ->
            var left = dt
            while (left > 0f) {
                val step = min(left, LaneSim.DT)
                bot.update(sim, step)
                left -= step
            }
        }
        sim.advance(dt)
        if (!sim.over && sim.shown > 0) {
            shotClock += dt
            if (shotClock > 0.11f) {
                shotClock = 0f
                sound.play(Sfx.SHOT, 0.12f, 0.9f + (sim.weapon.id % 4) * 0.08f, 60)
            }
        }
        for (e in sim.events) laneEvent(sim, e)
        sim.events.clear()
        laneHints(b, sim, dt)
    }

    private fun laneEvent(sim: LaneSim, e: LaneEvent) {
        when (e) {
            is LaneEvent.Kill -> {
                val big = e.kind == EnemyKind.BOSS || e.kind == EnemyKind.BRUTE
                fx.burst(e.x, e.y, 0xFFEF4444L, if (big) 26 else 9, if (big) 2.4f else 1.6f, if (big) 0.07f else 0.045f)
                fx.smoke(e.x, e.y, if (big) 6 else 2, if (big) 0.3f else 0.15f)
                if (e.kind == EnemyKind.BOSS) {
                    sound.play(Sfx.BOOM, 1f)
                    fx.shake = 1f
                    fx.goldFlash = 0.6f
                    fx.text(e.x, e.y, "WARLORD DOWN!", 0xFFFFC83DL, big = true, life = 1.6f)
                    fx.confetti(e.x, e.y, 40)
                    buzz(60, 200)
                } else sound.play(Sfx.POP, if (big) 0.9f else 0.45f, if (big) 0.7f else 0.95f + (e.x % 0.3f), 45)
            }
            is LaneEvent.Spark -> fx.burst(e.x, e.y, if (e.crate) 0xFFFFE08AL else 0xFFFFF3B0L, 2, 1.2f, 0.03f, 0.25f, 1f)
            is LaneEvent.Boom -> {
                fx.burst(e.x, e.y, 0xFFFF8A2AL, 10, 2.2f, 0.06f, 0.45f)
                fx.ring(e.x, e.y, 0xFFFFB36BL, e.r * 2f, 0.3f)
                sound.play(Sfx.BOOM, 0.35f, 1.3f, 140)
            }
            is LaneEvent.CrateOpen -> {
                sound.play(Sfx.CRATE, 0.9f)
                fx.text(e.x, e.y, e.label, if (e.good) 0xFFFFC83DL else 0xFFFF9A9AL, big = true, life = 1.4f)
                fx.confetti(e.x, e.y, 22)
                fx.burst(e.x, e.y, 0xFFC98E06L, 12, 2f, 0.06f, 0.6f)
                fx.goldFlash = 0.25f
                buzz(20, 90)
            }
            is LaneEvent.GateTaken -> {
                if (e.value > 0) {
                    sound.play(Sfx.GATE_GOOD, 0.9f, 1f + min(0.4f, e.value / 60f))
                    fx.text(e.x, 1.2f, "+${e.value}", 0xFF8EC5FFL, big = true, life = 1.2f)
                    fx.burst(e.x, 0.6f, 0xFF8EC5FFL, 18, 2f, 0.05f, 0.6f)
                    buzz(20, 80)
                } else if (e.value < 0) {
                    sound.play(Sfx.GATE_BAD, 0.9f)
                    fx.text(e.x, 1.2f, "${e.value}", 0xFFFF6B6BL, big = true, life = 1.2f)
                    fx.redFlash = 0.5f
                    fx.shake = 0.5f
                    buzz(50, 160)
                }
            }
            is LaneEvent.Breach -> {
                sound.play(Sfx.BASE_HIT, if (e.boss) 1f else 0.6f, if (e.boss) 0.8f else 1.1f, 90)
                fx.text(sim.x, 0.9f, "-${e.lost}", 0xFFFF6B6BL, big = e.boss, life = 0.9f)
                fx.burst(sim.x, 0.4f, 0xFFEF4444L, 8, 1.6f, 0.05f, 0.4f)
                fx.redFlash = min(1f, fx.redFlash + if (e.boss) 1f else 0.35f)
                fx.shake = min(1f, fx.shake + if (e.boss) 1f else 0.25f)
                buzz(if (e.boss) 120 else 35, if (e.boss) 255 else 140)
            }
            is LaneEvent.Medic -> fx.text(sim.x, 0.8f, "+1", 0xFF22C55EL, life = 0.8f, rise = 1f)
            is LaneEvent.BossIncoming -> {
                banner = Banner("WARLORD INCOMING", "Focus fire on the middle lane!", 0xFFEF4444L, clock)
                sound.play(Sfx.CHAMPION, 0.8f, 0.7f)
                buzz(80, 160)
            }
            is LaneEvent.End -> {}
        }
    }

    private fun runGate(b: Battle, sim: GateSim, dt: Float) {
        b.gateBot?.let { bot ->
            var left = dt
            while (left > 0f) {
                val step = min(left, GateSim.DT)
                bot.update(sim, step)
                left -= step
            }
        }
        sim.advance(dt)
        for (e in sim.events) gateEvent(sim, e)
        sim.events.clear()
        fortressClock += dt
        if (fortressClock >= 0.45f) {
            fortressClock = 0f
            if (fortressDmg >= 1f) {
                fx.text(fortressX, GateSim.RED_Y - 1.6f, "-" + Format.num(fortressDmg), 0xFFFFC83DL, big = fortressDmg >= 20f, life = 0.9f, rise = 1f)
                fortressDmg = 0f
            }
        }
        gateHints(b, sim, dt)
    }

    private fun gateEvent(sim: GateSim, e: GateEvent) {
        when (e) {
            is GateEvent.Pass -> {
                val gy = e.gate.y
                if (e.red) {
                    if (e.after > e.before) fx.text(e.x, gy, "RED ${e.gate.label()}", 0xFFFF6B6BL, life = 0.9f)
                    return
                }
                val diff = e.after - e.before
                if (diff == 0) return
                val big = kotlin.math.abs(diff) >= 4 || e.before >= 4
                if (diff > 0) {
                    sound.play(Sfx.GATE_GOOD, if (big) 0.7f else 0.25f, 0.9f + min(0.5f, diff / 60f), if (big) 70 else 110)
                    if (big) fx.text(e.x, gy + 0.4f, "+$diff", 0xFF8EC5FFL, big = diff >= 20, life = 0.9f)
                    fx.burst(e.x, gy, 0xFF8EC5FFL, if (big) 10 else 2, 1.6f, 0.045f, 0.45f)
                } else {
                    sound.play(Sfx.GATE_BAD, if (big) 0.7f else 0.25f, 1f, if (big) 90 else 140)
                    if (big) fx.text(e.x, gy + 0.4f, "$diff", 0xFFFF6B6BL, big = false, life = 0.9f)
                    fx.burst(e.x, gy, 0xFFEF4444L, if (big) 8 else 2, 1.4f, 0.045f, 0.4f)
                }
            }
            is GateEvent.Wiped -> {
                fx.text(e.x, e.y, "WIPED OUT", 0xFFFF6B6BL, life = 1f)
                fx.smoke(e.x, e.y, 4)
            }
            is GateEvent.Clash -> {
                sound.play(Sfx.CLASH, 0.5f, 0.9f + (e.x % 0.4f), 80)
                fx.burst(e.x, e.y, 0xFFFFF3B0L, 4, 1.4f, 0.035f, 0.3f)
            }
            is GateEvent.BaseHit -> {
                if (e.red) {
                    // The stream hits the fortress many times a second: total it up and show it in bursts.
                    fortressDmg += e.dmg
                    fortressX = e.x
                    fx.burst(e.x, GateSim.RED_Y, 0xFFFF8A2AL, if (e.dmg >= 10f) 14 else 3, 2.2f, 0.06f, 0.5f)
                    if (e.dmg >= 10f) {
                        sound.play(Sfx.BOOM, 0.8f, 0.9f, 120)
                        fx.smoke(e.x, GateSim.RED_Y, 4, 0.35f)
                    } else sound.play(Sfx.HIT, 0.35f, 0.8f, 90)
                } else {
                    sound.play(Sfx.BASE_HIT, 0.9f)
                    fx.redFlash = min(1f, fx.redFlash + 0.6f)
                    fx.shake = min(1f, fx.shake + 0.6f)
                    fx.burst(e.x, 0.4f, 0xFFEF4444L, 14, 2f, 0.06f, 0.5f)
                    buzz(70, 200)
                }
            }
            is GateEvent.ChampionReady -> {
                banner = Banner("CHAMPION READY", "Tap the shield to send in your giant", 0xFFFFC83DL, clock)
                sound.play(Sfx.COIN, 0.8f, 0.8f)
            }
            is GateEvent.ChampionOut -> {
                sound.play(Sfx.CHAMPION, 1f)
                fx.goldFlash = 0.4f
                fx.text(e.x, 2f, "CHAMPION!", 0xFFFFC83DL, big = true, life = 1.4f)
                buzz(90, 200)
            }
            is GateEvent.RedWave -> if (e.big) {
                banner = Banner("RED ASSAULT", "A huge squad is marching!", 0xFFEF4444L, clock)
            }
            is GateEvent.FortressDown -> {
                banner = Banner("FORTRESS DOWN!", "Stage ${e.stage + 1}: a stronger one rises", 0xFFFFC83DL, clock)
                sound.play(Sfx.WIN, 0.7f)
                fx.confetti(1.5f, GateSim.RED_Y - 1f, 60)
            }
            is GateEvent.End -> {}
        }
    }

    // ------------------------------------------------------------------ tutorial hints

    private fun laneHints(b: Battle, sim: LaneSim, dt: Float) {
        if (b.endless || b.level > 3 || b.laneBot != null) return
        hintClock += dt
        val want: String? = when (hintIndex) {
            0 -> if (sim.time > 0.5f) "Drag left or right to move your squad" else null
            1 -> if (sim.items.any { !it.done && it.kind == ItemKind.GATE && it.y < 24f }) "Troop gate! Shoot it to raise the number, then stand in its lane when it arrives" else null
            2 -> if (sim.items.any { !it.done && it.kind.armory && it.y < 24f }) "Supply crate! Shoot it open for an upgrade" else null
            3 -> if (sim.enemies.count { it.alive && it.lane == 1 && it.y < 12f } >= 4) "Enemies are getting close. Back to the middle!" else null
            else -> null
        }
        if (want != null && hint == null) {
            hint = want
            hintClock = 0f
            hintIndex++
        }
        if (hint != null && hintClock > 4.5f) hint = null
    }

    private fun gateHints(b: Battle, sim: GateSim, dt: Float) {
        if (b.endless || b.level > 3 || b.gateBot != null) return
        hintClock += dt
        val want: String? = when (hintIndex) {
            0 -> if (sim.time > 0.5f) "Your cannon never stops firing. Drag left and right to steer the stream" else null
            1 -> if (sim.gatesPassed >= 3) "x gates multiply every soldier that runs through them" else null
            2 -> if (sim.squads.any { it.red && it.y < 18f }) "Red squad coming! Steer your stream into its column to stop it" else null
            3 -> if (sim.gates.any { it.op == GateOp.ADD && it.side == GateSide.BLUE && it.charge < 0.5f }) "+ gates refill after your troops grab them. Sweep across when they're full" else null
            else -> null
        }
        if (want != null && hint == null) {
            hint = want
            hintClock = 0f
            hintIndex++
        }
        if (hint != null && hintClock > 4.5f) hint = null
    }

    // ------------------------------------------------------------------ results

    private fun finishBattle(b: Battle) {
        val won = b.won
        profile.battles++
        profile.playSeconds += b.clock.toLong()
        val lines = ArrayList<Pair<String, String>>()
        var coins: Long
        var stars = 0
        var prev = 0
        var newBest = false
        if (b.mode == Mode.LANE) {
            val s = b.lane!!
            profile.kills += s.killed
            profile.cratesOpened += s.cratesOpened
            profile.biggestSquad = max(profile.biggestSquad, s.peak)
            if (b.endless) {
                coins = Rewards.laneEndless(s.killed, s.time)
                if (s.killed > profile.laneBest) { profile.laneBest = s.killed; newBest = true }
                profile.laneBestTime = max(profile.laneBestTime, s.time.toInt())
                lines.add("Survived" to "${s.time.toInt()}s")
                lines.add("Enemies down" to Format.num(s.killed))
                lines.add("Best" to Format.num(profile.laneBest))
            } else {
                prev = profile.laneStars[b.level - 1]
                if (won) {
                    stars = s.stars
                    coins = Rewards.win(b.level, stars, prev)
                    profile.laneStars[b.level - 1] = max(prev, stars)
                } else coins = Rewards.loss(b.level, s.progress)
                lines.add("Enemies stopped" to "${(s.killRate * 100).toInt()}%")
                lines.add("Biggest squad" to Format.num(s.peak))
                lines.add("Supplies opened" to "${s.cratesOpened}")
                lines.add("Gates collected" to "${s.gatesTaken}")
            }
        } else {
            val s = b.gate!!
            profile.gatesPassed += s.gatesPassed
            profile.troopsLaunched += s.fired
            profile.biggestSquad = max(profile.biggestSquad, s.bestSquad)
            profile.kills += s.redKilled.toLong()
            if (b.endless) {
                coins = Rewards.gateEndless(s.basesDown, s.bestSquad)
                if (s.basesDown > profile.gateBest) { profile.gateBest = s.basesDown; newBest = true }
                lines.add("Fortresses down" to "${s.basesDown}")
                lines.add("Biggest squad" to Format.num(s.bestSquad))
                lines.add("Best" to "${profile.gateBest}")
            } else {
                prev = profile.gateStars[b.level - 1]
                if (won) {
                    stars = s.stars
                    coins = Rewards.win(b.level, stars, prev)
                    profile.gateStars[b.level - 1] = max(prev, stars)
                } else coins = Rewards.loss(b.level, 1f - s.redHp / s.redMax)
                lines.add("Base health" to "${(s.blueHpFrac * 100).toInt()}%")
                lines.add("Biggest squad" to Format.num(s.bestSquad))
                lines.add("Gates passed" to "${s.gatesPassed}")
                lines.add("Soldiers fired" to Format.num(s.fired))
            }
        }
        if (won) profile.wins++
        if (b.laneBot != null || b.gateBot != null) coins = 0
        profile.coins += coins
        profile.coinsEarned += coins
        result = ResultInfo(b.mode, b.level, b.endless, won, stars, prev, coins, lines, newBest)
        hint = null
        banner = null
        if (won || (b.endless && newBest)) {
            sound.play(Sfx.WIN, 1f)
            fx.confetti(1.5f, 10f, 80)
        } else sound.play(Sfx.LOSE, 0.9f)
        if (coins > 0) sound.play(Sfx.COIN, 0.7f)
        changed()
    }

    // ------------------------------------------------------------------ demo states for the screenshot workflow

    fun applyDemo(spec: String) {
        val m = spec.split(';').mapNotNull { val i = it.indexOf('='); if (i > 0) it.substring(0, i) to it.substring(i + 1) else null }.toMap()
        m["coins"]?.toLongOrNull()?.let { profile.coins = it }
        m["cleared"]?.toIntOrNull()?.let { c ->
            for (i in 0 until c.coerceAtMost(50)) { profile.laneStars[i] = 3 - i % 3; profile.gateStars[i] = 3 - (i + 1) % 3 }
        }
        m["ups"]?.toIntOrNull()?.let { l -> for (u in Upgrades.all) profile.up[u.id] = min(u.max, l) }
        if (m["seen"] == "1") {
            for (i in 1..50) { profile.seen.add("LANE-$i"); profile.seen.add("GATE-$i") }
        }
        profileVersion++
        when (m["screen"]) {
            "map" -> { mapMode = if (m["mode"] == "gate") Mode.GATE else Mode.LANE; screen = Screen.MAP }
            "upgrades" -> { upgradeMode = if (m["mode"] == "gate") Mode.GATE else Mode.LANE; screen = Screen.UPGRADES }
            "settings" -> screen = Screen.SETTINGS
            "lane", "gate" -> {
                val mode = if (m["screen"] == "lane") Mode.LANE else Mode.GATE
                val level = m["level"]?.toIntOrNull() ?: 1
                startLevel(mode, level, endless = m["endless"] == "1", auto = m["auto"] == "1")
                val ff = m["ff"]?.toFloatOrNull() ?: 0f
                val b = battle
                if (b != null && ff > 0f) {
                    var t = 0f
                    while (t < ff && !b.over) {
                        b.laneBot?.update(b.lane!!, LaneSim.DT)
                        b.gateBot?.update(b.gate!!, GateSim.DT)
                        b.lane?.step()
                        b.gate?.step()
                        b.lane?.events?.clear()
                        b.gate?.events?.clear()
                        t += LaneSim.DT
                    }
                }
                if (m["intro"] == "0") intro = null
                if (m["pause"] == "1") battle?.paused = true
            }
            else -> screen = Screen.HOME
        }
    }
}
