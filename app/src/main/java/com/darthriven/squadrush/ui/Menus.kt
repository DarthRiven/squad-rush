package com.darthriven.squadrush.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darthriven.squadrush.AppHost
import com.darthriven.squadrush.Screen
import com.darthriven.squadrush.game.Format
import com.darthriven.squadrush.game.GateCampaign
import com.darthriven.squadrush.game.LaneCampaign
import com.darthriven.squadrush.game.Mode
import com.darthriven.squadrush.game.Upgrades
import kotlinx.coroutines.isActive
import kotlin.math.sin

@Composable
fun AppRoot(host: AppHost) {
    LaunchedEffect(Unit) {
        while (isActive) withFrameNanos { host.frame(it) }
    }
    Box(Modifier.fillMaxSize().background(Pal.navy)) {
        val b = host.battle
        when {
            host.screen == Screen.BATTLE && b != null -> BattleScreen(host, b)
            host.screen == Screen.MAP -> MapScreen(host)
            host.screen == Screen.UPGRADES -> UpgradesScreen(host)
            host.screen == Screen.SETTINGS -> SettingsScreen(host)
            else -> HomeScreen(host)
        }
    }
}

@Composable
private fun MenuBackdrop() {
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF0B1030), Color(0xFF162457), Color(0xFF0F1630))),
        ),
    )
}

@Composable
private fun CoinPill(host: AppHost) {
    @Suppress("UNUSED_VARIABLE") val v = host.profileVersion
    Pill(color = Color(0x55000000)) { Text("🪙 " + Format.num(host.profile.coins), style = title(16.sp, Pal.gold)) }
}

@Composable
private fun Header(host: AppHost, title: String, sub: String? = null, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable { onBack() }, contentAlignment = Alignment.Center) {
            Text("‹", style = title(26.sp))
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = title(20.sp))
            if (sub != null) Text(sub, style = body(12.sp, Pal.blueLight))
        }
        CoinPill(host)
    }
}

// ====================================================================== home

@Composable
fun HomeScreen(host: AppHost) {
    @Suppress("UNUSED_VARIABLE") val v = host.profileVersion
    val ctx = LocalContext.current
    val art = remember { SceneArt(ctx) }
    Box(Modifier.fillMaxSize()) {
        MenuBackdrop()
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable { host.openSettings() }, contentAlignment = Alignment.Center) {
                    Text("⚙", style = title(20.sp))
                }
                Spacer(Modifier.weight(1f))
                CoinPill(host)
            }
            Spacer(Modifier.height(36.dp))
            Text("SQUAD RUSH", style = title(46.sp, Color.White))
            Row {
                Text("BLUE ", style = title(18.sp, Pal.blueLight))
                Text("vs", style = title(18.sp, Color(0xAAFFFFFF)))
                Text(" RED", style = title(18.sp, Pal.redLight))
            }
            Text("No ads. No purchases. Just the game.", style = body(12.sp, Color(0x99FFFFFF)))
            // two armies squaring up
            Canvas(Modifier.fillMaxWidth().weight(1f)) {
                @Suppress("UNUSED_VARIABLE") val f = host.frame
                val t = host.clock
                val p = Proj(size.width, size.height * 2.6f, bottomFrac = 0.34f, topFrac = 0.02f)
                with(art) {
                    for (i in 0 until 6) {
                        val blue = i < 3
                        val x = if (blue) 0.2f + i * 0.42f else 1.75f + (i - 3) * 0.42f
                        val lunge = sin(t * 3f + i * 0.7f) * 0.08f
                        crowd(p, x + if (blue) lunge else -lunge, 2.2f + (i % 2) * 0.5f, 7, 7, 0.38f, blue = blue, t = t, back = false, scale = 2.1f)
                    }
                }
            }
            ModeCard(
                host, Mode.LANE, "HOLD THE LINE", "Shoot your way up three lanes: hold off the horde in the middle while grabbing guns and troops on the sides.",
                Brush.linearGradient(listOf(Color(0xFF8A4B12), Color(0xFF3A2410))), "🔫",
            )
            Spacer(Modifier.height(12.dp))
            ModeCard(
                host, Mode.GATE, "GATE WARS", "Steer a nonstop stream of soldiers through + and x gates, out-multiply the red army and flatten their fortress.",
                Brush.linearGradient(listOf(Color(0xFF1D4FB8), Color(0xFF7F1D1D))), "⚔",
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GameButton({ host.openUpgrades(Mode.LANE) }, Modifier.weight(1f), color = Pal.orange, lip = Pal.orangeDark, height = 54.dp) {
                    ButtonLabel("ARMORY", "upgrades")
                }
                GameButton({ host.openSettings() }, Modifier.weight(1f), color = Pal.purple, lip = Pal.purpleDark, height = 54.dp) {
                    ButtonLabel("RECORDS", "stats & settings")
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun ModeCard(host: AppHost, mode: Mode, name: String, blurb: String, bg: Brush, icon: String) {
    val cleared = host.profile.cleared(mode)
    val stars = host.profile.totalStars(mode)
    val next = host.profile.unlocked(mode)
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(bg).border(2.dp, Color(0x44FFFFFF), RoundedCornerShape(22.dp))
            .clickable { host.openMap(mode) }.padding(16.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(icon, style = title(28.sp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = title(22.sp))
                    Text("$cleared/50 cleared · ★ $stars/150", style = body(12.sp, Pal.gold))
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(blurb, style = body(13.sp, Color(0xDDFFFFFF)))
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GameButton({ host.click(); host.startLevel(mode, next) }, Modifier.weight(1.4f), height = 46.dp) {
                    ButtonLabel(if (cleared >= 50) "REPLAY 50" else "PLAY LEVEL $next")
                }
                GameButton({ host.openMap(mode) }, Modifier.weight(1f), color = Pal.blue, lip = Pal.blueDark, height = 46.dp) { ButtonLabel("MAP") }
            }
        }
    }
}

// ====================================================================== level map

@Composable
fun MapScreen(host: AppHost) {
    @Suppress("UNUSED_VARIABLE") val v = host.profileVersion
    val mode = host.mapMode
    val prof = host.profile
    val stars = prof.stars(mode)
    val unlocked = prof.unlocked(mode)
    val names = if (mode == Mode.LANE) LaneCampaign.chapterNames else GateCampaign.chapterNames
    val blurbs = if (mode == Mode.LANE) LaneCampaign.chapterBlurbs else GateCampaign.chapterBlurbs
    val state = rememberLazyListState(initialFirstVisibleItemIndex = ((unlocked - 1) / 10).coerceIn(0, 4))
    Box(Modifier.fillMaxSize()) {
        MenuBackdrop()
        Column(Modifier.fillMaxSize()) {
            Header(host, if (mode == Mode.LANE) "Hold the Line" else "Gate Wars", "★ ${prof.totalStars(mode)}/150") { host.home() }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeTab("Hold the Line", mode == Mode.LANE, Modifier.weight(1f)) { host.openMap(Mode.LANE) }
                ModeTab("Gate Wars", mode == Mode.GATE, Modifier.weight(1f)) { host.openMap(Mode.GATE) }
            }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                state = state,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    val open = prof.endlessUnlocked(mode)
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                            .background(Brush.horizontalGradient(listOf(Color(0xFF5B21B6), Color(0xFF9D174D))))
                            .clickable(enabled = open) { host.click(); host.startLevel(mode, 0, endless = true) }
                            .padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("♾", style = title(26.sp))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (mode == Mode.LANE) "ENDLESS DEFENCE" else "ENDLESS SIEGE", style = title(17.sp))
                                val best = if (mode == Mode.LANE) "Best: ${Format.num(prof.laneBest)} enemies, ${prof.laneBestTime}s" else "Best: ${prof.gateBest} fortresses"
                                Text(if (open) best else "Clear 10 levels to unlock", style = body(12.sp, Color(0xCCFFFFFF)))
                            }
                            Text(if (open) "▶" else "🔒", style = title(20.sp))
                        }
                    }
                }
                items((0 until 5).toList()) { c ->
                    ChapterCard(host, mode, c, names[c], blurbs[c], stars, unlocked)
                }
                item { Spacer(Modifier.navigationBarsPadding().height(12.dp)) }
            }
        }
    }
}

@Composable
private fun ModeTab(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Pal.blue else Color(0x22FFFFFF)).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { Text(label, style = title(14.sp, if (on) Color.White else Color(0xAAFFFFFF))) }
}

@Composable
private fun ChapterCard(host: AppHost, mode: Mode, c: Int, name: String, blurb: String, stars: IntArray, unlocked: Int) {
    val first = c * 10 + 1
    val open = unlocked >= first
    val got = (0 until 10).sumOf { stars[c * 10 + it] }
    Card(Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${c + 1}. $name", style = title(18.sp, if (open) Color.White else Color(0x88FFFFFF)), modifier = Modifier.weight(1f))
                Text("★ $got/30", style = body(13.sp, Pal.gold))
            }
            Text(blurb, style = body(12.sp, Color(0xAAFFFFFF)))
            Spacer(Modifier.height(10.dp))
            for (row in 0 until 2) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (col in 0 until 5) {
                        val n = first + row * 5 + col
                        LevelTile(host, mode, n, stars[n - 1], n <= unlocked, Modifier.weight(1f))
                    }
                }
                if (row == 0) Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun LevelTile(host: AppHost, mode: Mode, n: Int, stars: Int, open: Boolean, modifier: Modifier) {
    val boss = n % 10 == 0
    val bg = when {
        !open -> Color(0x22FFFFFF)
        boss -> Color(0xFF9F1239)
        stars > 0 -> Color(0xFF1D4FB8)
        else -> Color(0xFF16A34A)
    }
    Column(
        modifier.aspectRatio(0.9f).clip(RoundedCornerShape(14.dp)).background(bg)
            .border(if (open && stars == 0) 2.dp else 0.dp, Color(0x88FFFFFF), RoundedCornerShape(14.dp))
            .clickable(enabled = open) { host.click(); host.startLevel(mode, n) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (!open) Text("🔒", style = body(16.sp))
        else {
            Text(if (boss) "☠" else "$n", style = title(if (boss) 18.sp else 20.sp))
            Text("★".repeat(stars) + "☆".repeat(3 - stars), style = body(10.sp, Pal.gold))
        }
    }
}

// ====================================================================== upgrades

@Composable
fun UpgradesScreen(host: AppHost) {
    @Suppress("UNUSED_VARIABLE") val v = host.profileVersion
    val mode = host.upgradeMode
    Box(Modifier.fillMaxSize()) {
        MenuBackdrop()
        Column(Modifier.fillMaxSize()) {
            Header(host, "Armory", "Permanent upgrades, paid for with battle coins") { host.home() }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeTab("Hold the Line", mode == Mode.LANE, Modifier.weight(1f)) { host.click(); host.upgradeMode = Mode.LANE }
                ModeTab("Gate Wars", mode == Mode.GATE, Modifier.weight(1f)) { host.click(); host.upgradeMode = Mode.GATE }
            }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(Upgrades.forMode(mode)) { u -> UpgradeRow(host, u.id) }
                item {
                    Text(
                        "Coins come from every battle: full rewards for first clears, more for extra stars, and a little even when you lose.",
                        style = body(12.sp, Color(0x99FFFFFF)), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun UpgradeRow(host: AppHost, id: Int) {
    @Suppress("UNUSED_VARIABLE") val v = host.profileVersion
    val u = Upgrades.all[id]
    val l = host.profile.up[id]
    val maxed = l >= u.max
    val cost = u.cost(l)
    Card(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) {
                Text(u.icon, style = title(24.sp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(u.name, style = title(16.sp))
                    Spacer(Modifier.width(6.dp))
                    Text("Lv $l/${u.max}", style = body(11.sp, Pal.blueLight))
                }
                Text(u.desc, style = body(11.sp, Color(0xAAFFFFFF)))
                Text(if (maxed) u.effect(l) else "${u.effect(l)} → ${u.effect(l + 1)}", style = body(12.sp, Pal.gold))
                Spacer(Modifier.height(4.dp))
                Bar(l.toFloat() / u.max, color = Pal.gold, height = 5.dp)
            }
            Spacer(Modifier.width(10.dp))
            GameButton({ host.buy(id) }, Modifier.width(92.dp), enabled = !maxed && host.profile.coins >= cost, height = 48.dp, repeat = true) {
                ButtonLabel(if (maxed) "MAX" else "🪙 " + Format.num(cost))
            }
        }
    }
}

// ====================================================================== settings & records

@Composable
fun SettingsScreen(host: AppHost) {
    @Suppress("UNUSED_VARIABLE") val v = host.profileVersion
    val p = host.profile
    var confirm by remember { mutableIntStateOf(0) }
    Box(Modifier.fillMaxSize()) {
        MenuBackdrop()
        Column(Modifier.fillMaxSize()) {
            Header(host, "Records & Settings") { host.home() }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Sound", style = title(17.sp))
                            ToggleRow("Sound effects", p.sound) { host.toggleSound() }
                            ToggleRow("Music", p.music) { host.toggleMusic() }
                            ToggleRow("Vibration", p.haptics) { host.toggleHaptics() }
                        }
                    }
                }
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Service record", style = title(17.sp))
                            Stat("Battles fought", Format.num(p.battles))
                            Stat("Victories", Format.num(p.wins))
                            Stat("Hold the Line", "${p.cleared(Mode.LANE)}/50 · ★ ${p.totalStars(Mode.LANE)}")
                            Stat("Gate Wars", "${p.cleared(Mode.GATE)}/50 · ★ ${p.totalStars(Mode.GATE)}")
                            Stat("Red troops defeated", Format.num(p.kills))
                            Stat("Biggest squad", Format.num(p.biggestSquad))
                            Stat("Gates passed", Format.num(p.gatesPassed))
                            Stat("Soldiers fired", Format.num(p.troopsLaunched))
                            Stat("Supply crates opened", Format.num(p.cratesOpened))
                            Stat("Coins earned", Format.num(p.coinsEarned))
                            Stat("Time in battle", "${p.playSeconds / 3600}h ${(p.playSeconds / 60) % 60}m")
                        }
                    }
                }
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("How it works", style = title(17.sp))
                            Text("Hold the Line: drag to switch lanes. Enemies come down the middle. Shoot crates on the left for guns and boosts; shoot troop gates on the right and stand in that lane when they arrive.", style = body(12.sp, Color(0xCCFFFFFF)))
                            Text("Gate Wars: your cannon fires nonstop; drag to steer the stream. x, % and ÷ gates work on every soldier. + gates hand out a pile of troops then refill; − gates swallow troops until empty. Groups that meet fight one for one.", style = body(12.sp, Color(0xCCFFFFFF)))
                        }
                    }
                }
                item {
                    GameButton(
                        {
                            host.click()
                            confirm++
                            if (confirm >= 3) { host.resetProgress(); confirm = 0 }
                        },
                        Modifier.fillMaxWidth(), color = Pal.red, lip = Pal.redDark, height = 48.dp,
                    ) {
                        ButtonLabel(
                            when (confirm) {
                                0 -> "RESET PROGRESS"
                                1 -> "TAP AGAIN TO CONFIRM"
                                else -> "LAST CHANCE: TAP TO ERASE"
                            },
                        )
                    }
                }
                item { Spacer(Modifier.navigationBarsPadding().height(8.dp)) }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, on: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = body(15.sp), modifier = Modifier.weight(1f))
        Box(Modifier.width(52.dp).height(30.dp).clip(RoundedCornerShape(50)).background(if (on) Pal.green else Color(0x44FFFFFF)), contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
            Box(Modifier.padding(3.dp).size(24.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
private fun Stat(k: String, v: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(k, style = body(13.sp, Color(0xAAFFFFFF)), modifier = Modifier.weight(1f))
        Text(v, style = title(14.sp))
    }
}

@Suppress("unused")
private fun offset(x: Float, y: Float) = Offset(x, y)
