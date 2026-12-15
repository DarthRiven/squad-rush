package com.darthriven.squadrush.ui

import android.content.Context
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.darthriven.squadrush.game.EnemyKind
import com.darthriven.squadrush.game.Format
import com.darthriven.squadrush.game.GSquad
import com.darthriven.squadrush.game.Gate
import com.darthriven.squadrush.game.GateOp
import com.darthriven.squadrush.game.GateSide
import com.darthriven.squadrush.game.GateSim
import com.darthriven.squadrush.game.ItemKind
import com.darthriven.squadrush.game.LaneEnemy
import com.darthriven.squadrush.game.LaneItem
import com.darthriven.squadrush.game.LaneSim
import com.darthriven.squadrush.game.Troops
import com.darthriven.squadrush.game.Weapons
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class SceneArt(ctx: Context) : Art(ctx) {
    private val sortedEnemies = ArrayList<LaneEnemy>()
    private val sortedSquads = ArrayList<GSquad>()

    // ================================================================== Hold the Line

    fun DrawScope.laneScene(p: Proj, sim: LaneSim, fx: Fx, t: Float, scroll: Float) {
        sky(p, t, warm = true)
        ground(p, scroll, laneTint = true)
        roadside(p, scroll, t)
        laneLabels(p)
        // items behind enemies of the same depth (they are in other lanes anyway)
        for (it in sim.items) item(p, it, t, sim.weapon.dps)
        sortedEnemies.clear()
        for (e in sim.enemies) if (e.alive) sortedEnemies.add(e)
        sortedEnemies.sortByDescending { it.y }
        val showHp = sortedEnemies.size <= 32
        for (e in sortedEnemies) enemy(p, e, t, showHp)
        bullets(p, sim)
        squad(p, sim, t)
        effects(p, fx)
    }

    private fun DrawScope.laneLabels(p: Proj) {
        val y = -1.75f
        val s = p.u(y) * 0.11f
        ink.draw(this, "ARMORY", p.sx(0.5f, y), p.sy(y), s, 0x88FFE2B8L, outline = 0L)
        ink.draw(this, "ENEMY", p.sx(1.5f, y), p.sy(y), s, 0x66FFD0D0L, outline = 0L)
        ink.draw(this, "BARRACKS", p.sx(2.5f, y), p.sy(y), s, 0x88D6E6FFL, outline = 0L)
    }

    private fun DrawScope.enemy(p: Proj, e: LaneEnemy, t: Float, showHp: Boolean) {
        if (e.y > p.L + 1.2f) return
        val u = p.u(e.y)
        val px = p.sx(e.x, e.y)
        val py = p.sy(e.y)
        val (scale, kind) = when (e.kind) {
            EnemyKind.GRUNT -> 1f to 0
            EnemyKind.RUNNER -> 0.85f to 0
            EnemyKind.BRUTE -> 1.6f to 2
            EnemyKind.SHIELD -> 1.1f to 1
            EnemyKind.BOSS -> 3.2f to 3
        }
        val hgt = u * 0.36f * scale
        val body = when (e.kind) {
            EnemyKind.RUNNER -> Color(0xFFFF6A3D)
            EnemyKind.BRUTE -> Color(0xFFB71C1C)
            EnemyKind.BOSS -> Color(0xFF7F0F14)
            else -> Col.red
        }
        val dark = if (e.kind == EnemyKind.BOSS) Color(0xFF3B0508) else Col.redDark
        soldier(px, py, hgt, body, dark, Col.redHelm, t * (e.speed / 2f), e.phase, back = false, flash = e.flash, weapon = 1, kind = kind)
        if (e.kind == EnemyKind.BOSS) {
            hpBar(px, py - hgt * 1.25f, u * 0.9f, max(4f, u * 0.06f), e.hp / e.maxHp, Color(0xFFEF4444))
            ink.draw(this, Format.num(e.hp), px, py - hgt * 1.4f, u * 0.17f, 0xFFFFFFFFL)
        } else if (showHp && u > 22f) {
            ink.draw(this, Format.num(e.hp), px, py - hgt * 1.12f, max(9f, u * 0.12f * (if (e.kind == EnemyKind.BRUTE) 1.3f else 1f)), 0xFFFFE0E0L)
        }
    }

    private fun DrawScope.item(p: Proj, it: LaneItem, t: Float, curDps: Float) {
        if (it.y > p.L + 1.5f) return
        val alpha = if (it.done) (1f - it.fade / 0.6f).coerceIn(0f, 1f) else 1f
        if (it.done && it.opened) return
        if (alpha <= 0.02f) return
        val y = it.y
        val u = p.u(y)
        val cx = p.sx(it.lane + 0.5f, y)
        val py = p.sy(y)
        if (it.kind == ItemKind.GATE) {
            troopGate(p, it, u, py, alpha, t)
            return
        }
        // crate: front face + top face
        val bw = u * 0.62f
        val bh = u * 0.4f
        val top = u * 0.12f
        val (base, stripe) = when (it.kind) {
            ItemKind.WEAPON -> Color(0xFF4B5D3A) to Color(0xFFFFC83D)
            ItemKind.DAMAGE -> Color(0xFFD35400) to Color(0xFFFFE0B2)
            ItemKind.RATE -> Color(0xFFC79A00) to Color(0xFFFFF59D)
            ItemKind.PIERCE -> Color(0xFF1F7A8C) to Color(0xFFB2EBF2)
            ItemKind.PROMOTE -> Color(0xFF6A1B9A) to Color(0xFFFFD54F)
            ItemKind.MULTIPLY -> Color(0xFFB8860B) to Color(0xFFFFF8E1)
            ItemKind.MEDIC -> Color(0xFFF5F5F5) to Color(0xFFE53935)
            else -> Color.Gray to Color.White
        }
        val fl = if (it.flash > 0f) 0.35f else 0f
        drawOval(Col.shadow.copy(alpha = 0.3f * alpha), topLeft = Offset(cx - bw * 0.6f, py - u * 0.05f), size = Size(bw * 1.2f, u * 0.12f))
        drawRect(lerpC(base, Color.White, fl).copy(alpha = alpha), topLeft = Offset(cx - bw / 2, py - bh), size = Size(bw, bh))
        // top face
        path.reset()
        path.moveTo(cx - bw / 2, py - bh)
        path.lineTo(cx - bw / 2 + top, py - bh - top)
        path.lineTo(cx + bw / 2 + top * 0.2f, py - bh - top)
        path.lineTo(cx + bw / 2, py - bh)
        path.close()
        drawPath(path, lerpC(base, Color.White, 0.25f + fl).copy(alpha = alpha))
        // stripes and rivets
        drawRect(stripe.copy(alpha = alpha), topLeft = Offset(cx - bw / 2, py - bh * 0.62f), size = Size(bw, bh * 0.12f))
        drawRect(Color(0x33000000), topLeft = Offset(cx - bw / 2, py - bh), size = Size(bw, bh), style = Stroke(width = max(1f, u * 0.015f)))
        val label: String
        val icon: String
        when (it.kind) {
            ItemKind.WEAPON -> { label = Weapons.all[it.payload].short; icon = "" }
            ItemKind.DAMAGE -> { label = "+25%"; icon = "💥" }
            ItemKind.RATE -> { label = "+20%"; icon = "⚡" }
            ItemKind.PIERCE -> { label = "+1"; icon = "🎯" }
            ItemKind.PROMOTE -> { label = "RANK"; icon = "⭐" }
            ItemKind.MULTIPLY -> { label = "x1.5"; icon = "👥" }
            ItemKind.MEDIC -> { label = "+"; icon = "⛑" }
            else -> { label = ""; icon = "" }
        }
        if (it.kind == ItemKind.WEAPON) {
            gunIcon(cx, py - bh * 0.78f, u * 0.32f, it.payload, alpha)
            // is it an upgrade over the gun you're holding?
            val d = Weapons.all[it.payload].dps
            val (arrow, col) = when {
                d > curDps * 1.05f -> "▲" to 0xFF7CFF8AL
                d < curDps * 0.95f -> "▼" to 0xFFFF6B6BL
                else -> "=" to 0xFFFFFFFFL
            }
            ink.draw(this, arrow, cx + bw * 0.62f, py - bh * 0.55f, u * 0.16f, col, alpha = alpha)
        }
        else if (icon.isNotEmpty()) ink.draw(this, icon, cx, py - bh * 0.8f, u * 0.16f, 0xFFFFFFFFL, outline = 0L, alpha = alpha)
        ink.draw(this, label, cx, py - bh * 0.32f, u * 0.13f, 0xFFFFFFFFL, alpha = alpha)
        // HP pill
        if (!it.done) {
            val frac = it.hp / it.maxHp
            hpBar(cx, py - bh - top - u * 0.14f, bw * 0.9f, max(3f, u * 0.045f), frac, Color(0xFFFFC83D))
            ink.draw(this, Format.num(max(0f, it.hp)), cx, py - bh - top - u * 0.26f, max(9f, u * 0.14f), 0xFFFFFFFFL, alpha = alpha)
        }
    }

    private fun DrawScope.troopGate(p: Proj, it: LaneItem, u: Float, py: Float, alpha: Float, t: Float) {
        val y = it.y
        val x0 = p.sx(it.lane + 0.05f, y)
        val x1 = p.sx(it.lane + 0.95f, y)
        val gh = u * 0.62f
        val v = it.value.toInt()
        val good = it.value >= 1f
        val base = if (good) Color(0xFF3B82F6) else Color(0xFFE53935)
        val fl = if (it.flash > 0f) 0.3f else 0f
        drawRect(
            Brush.verticalGradient(listOf(lerpC(base, Color.White, 0.35f + fl).copy(alpha = 0.75f * alpha), base.copy(alpha = 0.45f * alpha)), startY = py - gh, endY = py),
            topLeft = Offset(x0, py - gh), size = Size(x1 - x0, gh),
        )
        // shimmer
        val sh = ((t * 0.7f + it.id * 0.13f) % 1f)
        drawRect(Color.White.copy(alpha = 0.18f * alpha), topLeft = Offset(x0 + (x1 - x0) * sh, py - gh), size = Size((x1 - x0) * 0.08f, gh))
        // posts
        val pw = max(2f, u * 0.05f)
        drawRect(Color(0xFFDDE3EE).copy(alpha = alpha), topLeft = Offset(x0 - pw, py - gh - u * 0.05f), size = Size(pw, gh + u * 0.05f))
        drawRect(Color(0xFFDDE3EE).copy(alpha = alpha), topLeft = Offset(x1, py - gh - u * 0.05f), size = Size(pw, gh + u * 0.05f))
        drawRect(Color(0xFFDDE3EE).copy(alpha = alpha), topLeft = Offset(x0 - pw, py - gh - u * 0.05f), size = Size(x1 - x0 + 2 * pw, pw))
        val text = if (v > 0) "+$v" else "$v"
        ink.draw(this, text, (x0 + x1) / 2, py - gh * 0.5f, u * 0.3f, 0xFFFFFFFFL, alpha = alpha)
        if (it.value >= it.cap - 0.01f && !it.done) ink.draw(this, "MAX", (x0 + x1) / 2, py - gh - u * 0.14f, u * 0.12f, 0xFFFFC83DL, alpha = alpha)
        ink.draw(this, "👥", (x0 + x1) / 2, py - gh * 0.12f, u * 0.12f, 0xFFFFFFFFL, outline = 0L, alpha = alpha * 0.9f)
    }

    private fun DrawScope.gunIcon(cx: Float, cy: Float, w: Float, id: Int, alpha: Float) {
        val c = Color(0xFF1F2430).copy(alpha = alpha)
        val accent = Color(Weapons.all[id].color).copy(alpha = alpha)
        val h = w * 0.22f
        when (id) {
            3 -> { // carbine: compact rifle with a red-dot sight
                drawRect(c, topLeft = Offset(cx - w * 0.45f, cy - h * 0.35f), size = Size(w * 0.95f, h * 0.5f))
                drawRect(c, topLeft = Offset(cx - w * 0.12f, cy), size = Size(w * 0.15f, h * 0.8f))
                drawRect(accent, topLeft = Offset(cx - w * 0.05f, cy - h * 0.75f), size = Size(w * 0.18f, h * 0.35f))
            }
            5 -> { // sniper
                drawRect(c, topLeft = Offset(cx - w * 0.55f, cy - h * 0.25f), size = Size(w * 1.1f, h * 0.45f))
                drawRect(accent, topLeft = Offset(cx - w * 0.15f, cy - h * 0.8f), size = Size(w * 0.3f, h * 0.45f))
            }
            6 -> { // rockets
                drawRoundRect(c, topLeft = Offset(cx - w * 0.5f, cy - h * 0.6f), size = Size(w, h * 1.2f), cornerRadius = CornerRadius(h * 0.5f))
                drawCircle(accent, h * 0.45f, Offset(cx + w * 0.5f, cy))
            }
            7 -> { // minigun
                for (k in 0..2) drawRect(c, topLeft = Offset(cx - w * 0.5f, cy - h * 0.6f + k * h * 0.42f), size = Size(w, h * 0.3f))
                drawRect(accent, topLeft = Offset(cx - w * 0.2f, cy - h * 0.7f), size = Size(w * 0.25f, h * 1.4f))
            }
            8 -> { // laser
                drawRoundRect(c, topLeft = Offset(cx - w * 0.5f, cy - h * 0.45f), size = Size(w * 0.85f, h * 0.9f), cornerRadius = CornerRadius(h * 0.3f))
                drawLine(accent, Offset(cx + w * 0.35f, cy), Offset(cx + w * 0.6f, cy), strokeWidth = h * 0.4f, cap = StrokeCap.Round)
            }
            else -> {
                drawRect(c, topLeft = Offset(cx - w * 0.45f, cy - h * 0.4f), size = Size(w * 0.9f, h * 0.55f))
                drawRect(c, topLeft = Offset(cx - w * 0.25f, cy), size = Size(w * 0.18f, h * 0.7f))
                if (id >= 2) drawRect(c, topLeft = Offset(cx + w * 0.02f, cy), size = Size(w * 0.12f, h * 0.9f))
            }
        }
    }

    private fun DrawScope.bullets(p: Proj, sim: LaneSim) {
        val laser = sim.weapon.id == 8
        for (b in sim.bullets) {
            val y0 = b.y
            val y1 = max(0f, b.y - if (laser) 1.4f else 0.7f)
            val u = p.u(y0)
            val z = 0.3f
            val x0 = p.sx(b.x, y0)
            val yy0 = p.sy(y0) - z * u
            val x1 = p.sx(b.x - b.vx * 0.02f, y1)
            val yy1 = p.sy(y1) - z * p.u(y1)
            val c = Color(b.color)
            if (laser) drawLine(c.copy(alpha = 0.35f), Offset(x0, yy0), Offset(x1, yy1), strokeWidth = max(3f, u * 0.08f), cap = StrokeCap.Round)
            drawLine(c, Offset(x0, yy0), Offset(x1, yy1), strokeWidth = max(1.6f, u * 0.03f), cap = StrokeCap.Round)
        }
    }

    private fun DrawScope.squad(p: Proj, sim: LaneSim, t: Float) {
        val y = 0.12f
        val w = sim.width
        // lane glow under the squad
        val lane = sim.lane
        quad(p, lane.toFloat(), lane + 1f, -0.4f, 0.8f, Color(0x22FFFFFF))
        val helm = when (sim.tier) {
            1 -> Color(0xFF2E7D32)
            2 -> Color(0xFF1C1C1C)
            3 -> Color(0xFFFFC107)
            else -> Col.blueHelm
        }
        crowd(p, sim.x, y, sim.count, sim.shown, w, blue = true, t = t * 0.6f, back = true, weapon = sim.weapon.id, hurt = sim.hurt, scale = 1.15f, depth = 1.6f, helmet = helm)
        // muzzle flashes
        val n = sim.shown
        if (n > 0 && !sim.over) {
            val flick = ((t * 23f).toInt())
            for (i in 0 until min(n, 14)) {
                if ((i + flick) % 3 != 0) continue
                val dx = com.darthriven.squadrush.game.Formation.dx(i, n, w)
                val dy = com.darthriven.squadrush.game.Formation.dy(i, n, w) * 1.6f
                val wy = y + dy
                val u = p.u(wy)
                val hgt = u * 0.36f * 1.15f
                val px = p.sx(sim.x + dx, wy) + hgt * 0.4f * 0.42f
                val py = p.sy(wy) - hgt * 0.68f + hgt * 0.18f - hgt * 0.45f
                drawCircle(Color(0xCCFFF3B0), max(1.5f, hgt * 0.08f), Offset(px, py))
            }
        }
        val top = p.sy(y + 0.9f) - p.u(y) * 0.55f
        val label = Format.num(sim.count)
        badge(p.sx(sim.x, y), top, label, p.u(0f) * 0.2f, Color(0xFF1D4FB8))
        if (sim.tier > 0) ink.draw(this, Troops.tierNames[sim.tier].uppercase(), p.sx(sim.x, y), top - p.u(0f) * 0.22f, p.u(0f) * 0.1f, 0xFFFFD54FL)
    }

    // ================================================================== Gate Wars

    fun DrawScope.gateScene(p: Proj, sim: GateSim, fx: Fx, t: Float) {
        sky(p, t, warm = false)
        ground(p, 0f, laneTint = false)
        // red zone tint near the fortress, blue near home
        quad(p, -0.12f, 3.12f, 22f, p.L + 1f, Color(0x22E53935))
        quad(p, -0.12f, 3.12f, -4f, 4f, Color(0x223B82F6))
        roadside(p, 0f, t)
        fortress(p, sim, t)
        for (g in sim.gates) mathGate(p, g, t)
        sortedSquads.clear()
        sortedSquads.addAll(sim.squads)
        sortedSquads.sortByDescending { it.y }
        for (s in sortedSquads) gsquad(p, s, sim, t)
        homeBase(p, sim, t)
        effects(p, fx)
    }

    private fun DrawScope.fortress(p: Proj, sim: GateSim, t: Float) {
        val y = p.L - 0.2f
        val u = p.u(y)
        val py = p.sy(y)
        val x0 = p.sx(-0.1f, y)
        val x1 = p.sx(3.1f, y)
        val hurt = sim.redHurt
        val wall = lerpC(Color(0xFF7A3B3B), Color.White, hurt * 0.3f)
        val wh = u * 0.9f
        drawRect(Brush.verticalGradient(listOf(lerpC(wall, Color.White, 0.15f), wall), startY = py - wh, endY = py), topLeft = Offset(x0, py - wh), size = Size(x1 - x0, wh))
        // bricks
        var row = 0
        var by = py - wh
        while (by < py) {
            drawLine(Color(0x33000000), Offset(x0, by), Offset(x1, by), strokeWidth = 1.5f)
            by += wh / 5
            row++
        }
        // crenellations
        val n = 14
        val cw = (x1 - x0) / n
        for (i in 0 until n step 2) drawRect(wall, topLeft = Offset(x0 + i * cw, py - wh - u * 0.14f), size = Size(cw, u * 0.14f))
        // towers
        for (tx in floatArrayOf(0.15f, 1.5f, 2.85f)) {
            val cx = p.sx(tx, y)
            val tw = u * (if (tx == 1.5f) 0.55f else 0.42f)
            val th = wh * (if (tx == 1.5f) 1.9f else 1.55f)
            drawRect(lerpC(Color(0xFF8E4545), Color.White, hurt * 0.3f), topLeft = Offset(cx - tw / 2, py - th), size = Size(tw, th))
            path.reset()
            path.moveTo(cx - tw * 0.62f, py - th)
            path.lineTo(cx, py - th - tw * 0.8f)
            path.lineTo(cx + tw * 0.62f, py - th)
            path.close()
            drawPath(path, Color(0xFF5A1414))
            // flag
            val fx0 = cx
            val fy0 = py - th - tw * 0.8f
            drawLine(Color(0xFF3A2A2A), Offset(fx0, fy0), Offset(fx0, fy0 - tw * 0.7f), strokeWidth = max(1.5f, u * 0.02f))
            path.reset()
            val wave = sin(t * 5f + tx) * tw * 0.08f
            path.moveTo(fx0, fy0 - tw * 0.7f)
            path.lineTo(fx0 + tw * 0.55f, fy0 - tw * 0.6f + wave)
            path.lineTo(fx0, fy0 - tw * 0.45f)
            path.close()
            drawPath(path, Color(0xFFE53935))
            // window
            drawRoundRect(Color(0xFF2A0D0D), topLeft = Offset(cx - tw * 0.15f, py - th * 0.7f), size = Size(tw * 0.3f, th * 0.18f), cornerRadius = CornerRadius(tw * 0.15f))
        }
        // gate
        drawRoundRect(Color(0xFF2A0D0D), topLeft = Offset(p.sx(1.3f, y), py - wh * 0.6f), size = Size(p.sx(1.7f, y) - p.sx(1.3f, y), wh * 0.6f), cornerRadius = CornerRadius(u * 0.1f))
        // cracks as the fortress weakens
        val frac = sim.redHp / sim.redMax
        if (frac < 0.66f) drawLine(Color(0xAA1A0505), Offset(p.sx(0.7f, y), py - wh * 0.9f), Offset(p.sx(0.85f, y), py - wh * 0.35f), strokeWidth = max(2f, u * 0.025f))
        if (frac < 0.33f) drawLine(Color(0xAA1A0505), Offset(p.sx(2.2f, y), py - wh * 0.95f), Offset(p.sx(2.05f, y), py - wh * 0.3f), strokeWidth = max(2f, u * 0.025f))
    }

    private fun DrawScope.mathGate(p: Proj, g: Gate, t: Float) {
        val y = g.y
        val u = p.u(y)
        val py = p.sy(y)
        val x0 = p.sx(g.x0, y)
        val x1 = p.sx(g.x1, y)
        val gh = u * 0.62f
        val base = when {
            g.side == GateSide.RED -> Color(0xFF8B1A1A)
            g.side == GateSide.BOTH -> Color(0xFF8E44AD)
            g.good -> Color(0xFF2F80ED)
            else -> Color(0xFFE5532D)
        }
        val fl = g.flash
        drawRect(
            Brush.verticalGradient(listOf(lerpC(base, Color.White, 0.35f + fl).copy(alpha = 0.8f), base.copy(alpha = 0.5f)), startY = py - gh, endY = py),
            topLeft = Offset(x0, py - gh), size = Size(x1 - x0, gh),
        )
        val sh = ((t * 0.6f + g.id * 0.21f) % 1f)
        drawRect(Color.White.copy(alpha = 0.16f), topLeft = Offset(x0 + (x1 - x0) * sh * 0.92f, py - gh), size = Size((x1 - x0) * 0.08f, gh))
        val pw = max(2f, u * 0.05f)
        val post = if (g.side == GateSide.RED) Color(0xFF3A1010) else Color(0xFFE6EBF5)
        drawRect(post, topLeft = Offset(x0 - pw, py - gh - u * 0.05f), size = Size(pw, gh + u * 0.05f))
        drawRect(post, topLeft = Offset(x1, py - gh - u * 0.05f), size = Size(pw, gh + u * 0.05f))
        drawRect(post, topLeft = Offset(x0 - pw, py - gh - u * 0.05f), size = Size(x1 - x0 + 2 * pw, pw))
        val cx = (x0 + x1) / 2
        ink.draw(this, g.label(), cx, py - gh * 0.52f, u * 0.3f, 0xFFFFFFFFL)
        when {
            g.side == GateSide.RED -> ink.draw(this, "RED ONLY", cx, py - gh * 0.12f, u * 0.1f, 0xFFFFB4B4L)
            g.side == GateSide.BOTH -> ink.draw(this, "BOTH SIDES", cx, py - gh * 0.12f, u * 0.1f, 0xFFE9D5FFL)
        }
        if (g.pool && g.side != GateSide.RED) {
            // refill bar: + gates hand out what they hold, − gates swallow it
            val bw = (x1 - x0) * 0.7f
            val col = if (g.op == GateOp.SUB) Color(0xFFFF8A80) else if (g.charge >= 1f) Color(0xFF7CFFB2) else Color(0xFFFFE066)
            hpBar(cx, py - gh * 0.2f, bw, max(3f, u * 0.035f), g.charge, col)
        }
        if (g.flips) {
            val r = u * 0.09f
            val ccx = x1 - r * 1.6f
            val ccy = py - gh + r * 1.6f
            drawCircle(Color(0x66000000), r, Offset(ccx, ccy))
            drawArc(Color(0xFFFFC83D), -90f, 360f * (1f - g.flipPhase), false, topLeft = Offset(ccx - r, ccy - r), size = Size(2 * r, 2 * r), style = Stroke(width = r * 0.35f))
        }
        if (g.moving) {
            ink.draw(this, "◀", x0 + u * 0.08f, py - gh * 0.52f, u * 0.12f, 0xCCFFFFFFL, outline = 0L)
            ink.draw(this, "▶", x1 - u * 0.08f, py - gh * 0.52f, u * 0.12f, 0xCCFFFFFFL, outline = 0L)
        }
    }

    private fun DrawScope.gsquad(p: Proj, s: GSquad, sim: GateSim, t: Float) {
        val u = p.u(s.y)
        val n = s.count.toInt()
        if (s.champion) {
            val px = p.sx(s.x, s.y)
            val py = p.sy(s.y)
            val hgt = u * 1.25f
            drawCircle(Brush.radialGradient(listOf(Color(0x88FFE066), Color.Transparent), center = Offset(px, py - hgt * 0.5f), radius = hgt), hgt, Offset(px, py - hgt * 0.5f))
            val flick = s.hurt > 0.7f && ((t * 18f).toInt() % 3 == 0)
            soldier(px, py, hgt, Color(0xFF2563EB), Color(0xFF1E3A8A), Color(0xFFFFC83D), t * 0.5f, 0f, back = true, flash = if (flick) 1f else 0f, weapon = 6, kind = 2)
            badge(px, py - hgt * 1.15f, Format.num(n), max(10f, u * 0.2f), Color(0xFFC98E06), pop = s.pop)
            return
        }
        val shown = min(n, if (s.red) 24 else 24)
        val w = s.width()
        crowd(p, s.x, s.y, n, shown, w * 0.95f, blue = !s.red, t = t * 0.7f, back = !s.red, weapon = 1, hurt = s.hurt, scale = if (s.brute) 1.35f else 1f, depth = 1f)
        if (s.red || n >= 2) {
            val by = p.sy(s.y + 0.6f) - u * 0.55f
            val col = if (s.red) (if (s.brute) Color(0xFF7F1D1D) else Color(0xFFC62828)) else Color(0xFF1D4FB8)
            val size = if (s.red || n >= 10) max(9f, u * 0.17f) else max(8f, u * 0.12f)
            badge(p.sx(s.x, s.y), by, Format.num(n), size, col, pop = s.pop)
        }
    }

    private fun DrawScope.homeBase(p: Proj, sim: GateSim, t: Float) {
        // wall
        val y = -0.6f
        val u = p.u(y)
        val py = p.sy(y)
        val x0 = p.sx(-0.15f, y)
        val x1 = p.sx(3.15f, y)
        val wall = lerpC(Color(0xFF3E5C9A), Color.White, sim.blueHurt * 0.35f)
        val wh = u * 0.32f
        drawRect(Brush.verticalGradient(listOf(lerpC(wall, Color.White, 0.2f), wall), startY = py - wh, endY = py + u * 0.4f), topLeft = Offset(x0, py - wh), size = Size(x1 - x0, wh + u * 0.6f))
        val n = 16
        val cw = (x1 - x0) / n
        for (i in 0 until n step 2) drawRect(wall, topLeft = Offset(x0 + i * cw, py - wh - u * 0.08f), size = Size(cw, u * 0.08f))
        // flags
        for (fxw in floatArrayOf(-0.05f, 3.05f)) {
            val cx = p.sx(fxw, y)
            drawLine(Color(0xFF26304A), Offset(cx, py - wh), Offset(cx, py - wh - u * 0.6f), strokeWidth = max(2f, u * 0.02f))
            path.reset()
            val wave = sin(t * 5f + fxw) * u * 0.03f
            path.moveTo(cx, py - wh - u * 0.6f)
            path.lineTo(cx + u * 0.3f * (if (fxw < 1f) 1f else -1f), py - wh - u * 0.52f + wave)
            path.lineTo(cx, py - wh - u * 0.42f)
            path.close()
            drawPath(path, Color(0xFF3B82F6))
        }
        // faint guide showing where the stream is heading
        val ax = sim.cannonX
        val pe = PathEffect.dashPathEffect(floatArrayOf(14f, 12f), -(t * 60f) % 26f)
        val ys = floatArrayOf(0.9f, 6f, 12f, 18f, 24f)
        for (i in 0 until ys.size - 1) {
            drawLine(Color(0x55FFFFFF), Offset(p.sx(ax, ys[i]), p.sy(ys[i])), Offset(p.sx(ax, ys[i + 1]), p.sy(ys[i + 1])), strokeWidth = max(2f, p.u(ys[i]) * 0.02f), pathEffect = pe)
        }
        // launcher
        val ly = GateSim.LAUNCH_Y - 0.3f
        val lu = p.u(ly)
        val lx = p.sx(sim.cannonX, ly)
        val lpy = p.sy(ly)
        drawOval(Col.shadow, topLeft = Offset(lx - lu * 0.3f, lpy - lu * 0.06f), size = Size(lu * 0.6f, lu * 0.14f))
        val kick = sim.recoil * lu * 0.05f
        drawCircle(Color(0xFF2B3A67), lu * 0.24f, Offset(lx, lpy - lu * 0.18f))
        drawRoundRect(Color(0xFF1B2440), topLeft = Offset(lx - lu * 0.09f, lpy - lu * 0.62f + kick), size = Size(lu * 0.18f, lu * 0.42f), cornerRadius = CornerRadius(lu * 0.06f))
        drawRoundRect(Color(0xFF8EC5FF), topLeft = Offset(lx - lu * 0.11f, lpy - lu * 0.66f + kick), size = Size(lu * 0.22f, lu * 0.08f), cornerRadius = CornerRadius(lu * 0.04f))
        drawCircle(Color(0xFF3B82F6), lu * 0.14f, Offset(lx, lpy - lu * 0.18f))
        if (sim.recoil > 0.6f) drawCircle(Color(0x99FFF3B0), lu * 0.08f * sim.recoil, Offset(lx, lpy - lu * 0.7f + kick))
    }

    private fun lerpC(a: Color, b: Color, t: Float): Color {
        val k = t.coerceIn(0f, 1f)
        return Color(a.red + (b.red - a.red) * k, a.green + (b.green - a.green) * k, a.blue + (b.blue - a.blue) * k, a.alpha)
    }
}
