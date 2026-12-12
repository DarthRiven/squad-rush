package com.darthriven.squadrush.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darthriven.squadrush.AppHost
import com.darthriven.squadrush.Battle
import com.darthriven.squadrush.game.Format
import com.darthriven.squadrush.game.GateCampaign
import com.darthriven.squadrush.game.GateSim
import com.darthriven.squadrush.game.LaneCampaign
import com.darthriven.squadrush.game.LaneSim
import com.darthriven.squadrush.game.Mode
import com.darthriven.squadrush.game.Troops
import com.darthriven.squadrush.game.fmt1
import kotlin.math.sin

@Composable
fun BattleScreen(host: AppHost, battle: Battle) {
    val ctx = LocalContext.current
    val art = remember { SceneArt(ctx) }
    var w by remember { mutableStateOf(1f) }
    var h by remember { mutableStateOf(1f) }
    Box(Modifier.fillMaxSize().background(Pal.navy).onSizeChanged { w = it.width.toFloat(); h = it.height.toFloat() }) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(battle) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val p = Proj(size.width.toFloat(), size.height.toFloat())
                        val lane = battle.lane
                        val gate = battle.gate
                        val canPlay = !battle.paused && host.result == null && host.intro == null && battle.laneBot == null && battle.gateBot == null
                        val startTarget = lane?.targetX ?: 1.5f
                        val startX = down.position.x
                        if (canPlay && gate != null) gate.startLoading(p.worldX(down.position.x))
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: ev.changes.first()
                            if (canPlay) {
                                if (lane != null) lane.setTarget(startTarget + (ch.position.x - startX) / p.laneW * 1.25f)
                                if (gate != null) gate.aim(p.worldX(ch.position.x))
                            }
                            ch.consume()
                            if (ev.changes.none { it.pressed }) break
                        }
                        if (canPlay && gate != null) gate.release()
                    }
                },
        ) {
            @Suppress("UNUSED_VARIABLE") val f = host.frame
            val p = Proj(size.width, size.height)
            val t = host.clock
            val sh = host.fx.shake
            val ox = if (sh > 0f) sin(t * 70f) * sh * 10f else 0f
            val oy = if (sh > 0f) sin(t * 53f + 1f) * sh * 8f else 0f
            translate(ox, oy) {
                with(art) {
                    if (battle.lane != null) laneScene(p, battle.lane, host.fx, t, battle.lane.time * 2.2f)
                    if (battle.gate != null) gateScene(p, battle.gate, host.fx, t)
                }
            }
            with(art) { flashes(host.fx) }
        }
        if (battle.lane != null) LaneHud(host, battle, battle.lane) else if (battle.gate != null) GateHud(host, battle, battle.gate)
        Banner(host)
        HintBubble(host)
        if (battle.laneBot != null || battle.gateBot != null) {
            Pill(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 58.dp), color = Color(0x88000000)) {
                Text("AUTOPLAY DEMO", style = body(11.sp))
            }
        }
        if (host.intro != null) IntroCard(host, battle)
        if (battle.paused && host.result == null && host.intro == null) PauseCard(host, battle)
        host.result?.let { ResultCard(host, it) }
    }
}

@Composable
private fun TopBar(host: AppHost, battle: Battle, title: String, content: @Composable () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val tk = host.tick
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(Color(0x99000000)).clickable { host.click(); battle.paused = true },
            contentAlignment = Alignment.Center,
        ) { Text("❚❚", style = title(15.sp)) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = title(15.sp), maxLines = 1)
            content()
        }
    }
}

@Composable
private fun LaneHud(host: AppHost, battle: Battle, sim: LaneSim) {
    @Suppress("UNUSED_VARIABLE") val tk = host.tick
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth()) {
            TopBar(host, battle, if (battle.endless) "Endless Defence" else LaneCampaign.name(battle.level)) {
                if (battle.endless) {
                    Text("${sim.time.toInt()}s survived · ${Format.num(sim.killed)} down", style = body(12.sp, Pal.blueLight))
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) { Bar(sim.progress, color = Pal.gold, height = 8.dp) }
                        Spacer(Modifier.width(8.dp))
                        Text(if (sim.bossLive != null) "BOSS" else "${(sim.progress * 100).toInt()}%", style = body(11.sp, Pal.gold))
                    }
                }
            }
            val boss = sim.bossLive
            if (boss != null && boss.alive) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Text("WARLORD", style = title(12.sp, Pal.redLight))
                    Bar(boss.hp / boss.maxHp, color = Pal.red, height = 10.dp)
                }
            }
        }
        // bottom stats
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Chip(Modifier.weight(1.3f), "GUN", sim.weapon.name, Color(0xFF3D4F2C))
            Chip(Modifier.weight(1f), "DAMAGE", "x" + fmt1((sim.rawHit() / sim.weapon.dmg * sim.load.dmg).toDouble()), Color(0xFF7A3A10))
            Chip(Modifier.weight(1f), "RATE", "x" + fmt1((sim.rateMul * sim.load.rate).toDouble()), Color(0xFF6B5A0A))
            Chip(Modifier.weight(1.1f), "TROOPS", Troops.tierNames[sim.tier], Color(0xFF1E3A8A))
        }
    }
}

@Composable
private fun Chip(modifier: Modifier, label: String, value: String, color: Color) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.85f)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(12.dp)).padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, style = body(9.sp, Color(0xCCFFFFFF)), maxLines = 1)
        Text(value, style = title(13.sp), maxLines = 1)
    }
}

@Composable
private fun GateHud(host: AppHost, battle: Battle, sim: GateSim) {
    @Suppress("UNUSED_VARIABLE") val tk = host.tick
    Box(Modifier.fillMaxSize()) {
        TopBar(host, battle, if (battle.endless) "Endless Siege · Fortress ${sim.stage + 1}" else GateCampaign.name(battle.level)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🏰", style = body(12.sp))
                Spacer(Modifier.width(4.dp))
                Box(Modifier.weight(1f)) { Bar(sim.redHp / sim.redMax, color = Pal.red, height = 9.dp) }
                Spacer(Modifier.width(6.dp))
                Text(Format.num(sim.redHp), style = body(11.sp, Pal.redLight))
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("BASE", style = body(10.sp, Pal.blueLight))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.weight(1f)) { Bar(sim.blueHpFrac, color = if (sim.blueHpFrac > 0.4f) Pal.green else Pal.orange, height = 8.dp) }
                }
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("TROOPS", style = body(10.sp, Pal.blueLight))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.weight(1f)) { Bar(sim.reserve / sim.load.cap, color = Pal.blue, height = 12.dp) }
                    Spacer(Modifier.width(6.dp))
                    Text("${sim.reserve.toInt()}/${sim.load.cap.toInt()}", style = title(13.sp))
                }
            }
            Spacer(Modifier.width(10.dp))
            ChampionButton(host, battle, sim)
        }
    }
}

@Composable
private fun ChampionButton(host: AppHost, battle: Battle, sim: GateSim) {
    val ready = sim.champReady
    val t = host.clock
    Box(
        Modifier
            .size(64.dp)
            .pulse(ready, t)
            .clip(CircleShape)
            .background(if (ready) Pal.gold else Color(0xAA0B1026))
            .clickable(enabled = ready && battle.gateBot == null, interactionSource = remember { MutableInteractionSource() }, indication = null) {
                sim.launchChampion()
            }
            .drawBehind {
                drawArc(
                    if (ready) Color.White else Pal.gold, -90f, 360f * sim.champMeter, false,
                    style = Stroke(width = 5.dp.toPx()),
                    topLeft = Offset(4.dp.toPx(), 4.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(size.width - 8.dp.toPx(), size.height - 8.dp.toPx()),
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🛡", style = body(20.sp))
            Text(if (ready) "GO!" else "${(sim.champMeter * 100).toInt()}%", style = title(10.sp, if (ready) Pal.ink else Color.White))
        }
    }
}

@Composable
private fun Banner(host: AppHost) {
    val b = host.banner
    AnimatedVisibility(visible = b != null, enter = fadeIn() + scaleIn(initialScale = 0.7f), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().padding(top = 150.dp), contentAlignment = Alignment.TopCenter) {
            if (b != null) {
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xCC0B1026)).border(2.dp, Color(b.color), RoundedCornerShape(18.dp)).padding(horizontal = 22.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(b.text, style = title(24.sp, Color(b.color)))
                    Text(b.sub, style = body(13.sp))
                }
            }
        }
    }
}

@Composable
private fun HintBubble(host: AppHost) {
    val hnt = host.hint
    AnimatedVisibility(visible = hnt != null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 96.dp, start = 24.dp, end = 24.dp), contentAlignment = Alignment.BottomCenter) {
            if (hnt != null) {
                Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xE6FFFFFF)).padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text("💡 $hnt", style = body(14.sp, Pal.ink), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun Dim(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xB3060A1A)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun IntroCard(host: AppHost, battle: Battle) {
    val text = host.intro ?: return
    Dim {
        Card(Modifier.padding(28.dp).widthIn(max = 420.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val name = if (battle.mode == Mode.LANE) LaneCampaign.name(battle.level) else GateCampaign.name(battle.level)
                Text(if (battle.mode == Mode.LANE) "HOLD THE LINE" else "GATE WARS", style = body(12.sp, Pal.gold))
                Text(name, style = title(24.sp))
                Spacer(Modifier.height(10.dp))
                Text(text, style = body(15.sp), textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                GameButton({ host.click(); host.intro = null }, Modifier.fillMaxWidth(), color = Pal.green, lip = Pal.greenDark, height = 52.dp) {
                    ButtonLabel("FIGHT!")
                }
            }
        }
    }
}

@Composable
private fun PauseCard(host: AppHost, battle: Battle) {
    Dim {
        Card(Modifier.padding(28.dp).widthIn(max = 380.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("PAUSED", style = title(28.sp))
                GameButton({ host.click(); battle.paused = false }, Modifier.fillMaxWidth(), height = 52.dp) { ButtonLabel("RESUME") }
                GameButton({ host.retry() }, Modifier.fillMaxWidth(), color = Pal.blue, lip = Pal.blueDark, height = 48.dp) { ButtonLabel("RESTART") }
                GameButton({ host.quitBattle() }, Modifier.fillMaxWidth(), color = Pal.red, lip = Pal.redDark, height = 48.dp) { ButtonLabel("QUIT") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallToggle("🔊", host.profile.sound) { host.toggleSound() }
                    SmallToggle("🎵", host.profile.music) { host.toggleMusic() }
                    SmallToggle("📳", host.profile.haptics) { host.toggleHaptics() }
                }
            }
        }
    }
}

@Composable
fun SmallToggle(icon: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(if (on) Pal.blue else Color(0x55FFFFFF)).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) { Text(icon, style = body(20.sp, if (on) Color.White else Color(0x99FFFFFF))) }
}

@Composable
private fun ResultCard(host: AppHost, r: com.darthriven.squadrush.ResultInfo) {
    @Suppress("UNUSED_VARIABLE") val v = host.profileVersion
    Dim {
        Card(Modifier.padding(24.dp).widthIn(max = 420.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val head = when {
                    r.endless && r.newBest -> "NEW RECORD!"
                    r.endless -> "BATTLE OVER"
                    r.won -> "VICTORY!"
                    else -> "DEFEAT"
                }
                Text(head, style = title(34.sp, if (r.won || r.newBest) Pal.gold else Pal.redLight))
                if (!r.endless) {
                    Text(if (r.mode == Mode.LANE) LaneCampaign.name(r.level) else GateCampaign.name(r.level), style = body(13.sp, Pal.blueLight))
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (i in 1..3) {
                            val lit = i <= r.stars
                            Text("★", style = title(if (i == 2) 46.sp else 38.sp, if (lit) Pal.gold else Color(0x44FFFFFF)))
                        }
                    }
                    if (r.won) {
                        val tip = if (r.mode == Mode.LANE) "★★★ = stop 96% of enemies · ★★ = 85%" else "★★★ = base above 75% · ★★ = above 40%"
                        Text(tip, style = body(10.sp, Color(0x99FFFFFF)))
                    }
                }
                Spacer(Modifier.height(10.dp))
                for ((k, value) in r.lines) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Text(k, style = body(14.sp, Color(0xCCFFFFFF)), modifier = Modifier.weight(1f))
                        Text(value, style = title(15.sp))
                    }
                }
                Spacer(Modifier.height(10.dp))
                Pill(color = Color(0x33FFC83D)) { Text("🪙 +" + Format.num(r.coins), style = title(20.sp, Pal.gold)) }
                if (!r.won && !r.endless) {
                    Spacer(Modifier.height(8.dp))
                    Text(defeatTip(r.mode), style = body(12.sp, Pal.blueLight), textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GameButton({ host.retry() }, Modifier.weight(1f), color = Pal.blue, lip = Pal.blueDark, height = 50.dp) { ButtonLabel("RETRY") }
                    if (r.won && !r.endless) {
                        GameButton({ host.next() }, Modifier.weight(1f), height = 50.dp) { ButtonLabel("NEXT") }
                    } else {
                        GameButton({ host.click(); host.exitBattle(); host.openUpgrades(r.mode) }, Modifier.weight(1f), color = Pal.orange, lip = Pal.orangeDark, height = 50.dp) {
                            ButtonLabel("UPGRADE")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Back to map", style = body(14.sp, Pal.blueLight), modifier = Modifier.clickable { host.click(); host.exitBattle() }.padding(6.dp))
            }
        }
    }
}

private fun defeatTip(mode: Mode): String = if (mode == Mode.LANE) {
    listOf(
        "Grab troop gates early: a bigger squad snowballs.",
        "Stand on a lane line to shoot two lanes at once.",
        "Only open a gun crate if it's an upgrade for this fight.",
        "Upgrades in the Armory make every battle easier.",
    ).random()
} else {
    listOf(
        "x gates love big squads; + gates favour small ones.",
        "+ gates refill after each use. Spread your launches.",
        "Intercept red squads early, before they reach red gates.",
        "Save your Champion for a big red wave.",
    ).random()
}
