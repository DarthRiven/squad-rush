package com.darthriven.squadrush.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.core.content.res.ResourcesCompat
import com.darthriven.squadrush.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Perspective projection of the battlefield: x in lanes (0..3), y along the field (0 = your line, 30 = far end). */
class Proj(val w: Float, val h: Float, bottomFrac: Float = 0.80f, topFrac: Float = 0.165f) {
    val L = 30f
    private val d0 = L * 0.9f
    private val sL = d0 / (d0 + L)
    val bottom = h * bottomFrac
    val top = h * topFrac
    private val f = (bottom - top) / (1f - sL)
    val horizon = bottom - f
    val laneW = min(w * 0.29f, h * 0.17f)
    val cx = w / 2f

    fun s(y: Float): Float = d0 / (d0 + y)
    fun sy(y: Float): Float = horizon + f * s(y)
    fun sx(x: Float, y: Float): Float = cx + (x - 1.5f) * laneW * s(y)
    fun u(y: Float): Float = laneW * s(y)
    fun worldX(px: Float): Float = 1.5f + (px - cx) / laneW
}

/** Text drawn on the native canvas: fast, with an outline so it reads over anything. */
class Ink(ctx: Context) {
    private val face: Typeface = runCatching { ResourcesCompat.getFont(ctx, R.font.fredoka_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textAlign = Paint.Align.CENTER }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face; textAlign = Paint.Align.CENTER; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND
    }

    fun draw(scope: DrawScope, text: String, x: Float, y: Float, size: Float, color: Long, outline: Long = 0xE0101428L, alpha: Float = 1f, align: Paint.Align = Paint.Align.CENTER) {
        if (size < 4f) return
        val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
        scope.drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            fill.textSize = size
            fill.textAlign = align
            stroke.textAlign = align
            if (outline != 0L) {
                stroke.textSize = size
                stroke.strokeWidth = size * 0.16f
                stroke.color = outline.toInt()
                stroke.alpha = (((outline ushr 24) and 0xFFL) * a / 255L).toInt()
                nc.drawText(text, x, y + size * 0.35f, stroke)
            }
            fill.color = color.toInt()
            fill.alpha = (((color ushr 24) and 0xFFL) * a / 255L).toInt()
            nc.drawText(text, x, y + size * 0.35f, fill)
        }
    }

    fun width(text: String, size: Float): Float {
        fill.textSize = size
        return fill.measureText(text)
    }
}

object Col {
    val blue = Color(0xFF3B82F6)
    val blueDark = Color(0xFF1E4FB5)
    val blueHelm = Color(0xFF1A3C88)
    val red = Color(0xFFE53935)
    val redDark = Color(0xFF9E1C1C)
    val redHelm = Color(0xFF6E1212)
    val skin = Color(0xFFF2C29B)
    val gun = Color(0xFF2B2F3A)
    val shadow = Color(0x33000000)
    val white = Color.White
    val gold = Color(0xFFFFC83D)
}

/** Shared sprite drawing for both modes. */
open class Art(ctx: Context) {
    val ink = Ink(ctx)
    protected val path = Path()
    protected val path2 = Path()
    private val order = IntArray(64)
    private val orderKey = FloatArray(64)

    // ------------------------------------------------------------------ backdrop

    fun DrawScope.sky(p: Proj, t: Float, warm: Boolean) {
        drawRect(
            Brush.verticalGradient(
                if (warm) listOf(Color(0xFF233A7A), Color(0xFF5B6FB8), Color(0xFFF2A766)) else listOf(Color(0xFF1B2A5E), Color(0xFF3F5BA8), Color(0xFF9AB8E8)),
                startY = 0f, endY = p.top + 4f,
            ),
            size = Size(size.width, p.top + 4f),
        )
        // sun / glow
        drawCircle(Brush.radialGradient(listOf(Color(0x66FFE7A8), Color.Transparent), center = Offset(p.w * 0.78f, p.top - 30f), radius = p.w * 0.35f), radius = p.w * 0.35f, center = Offset(p.w * 0.78f, p.top - 30f))
        // far hills
        path.reset()
        path.moveTo(0f, p.top + 2f)
        var x = 0f
        var i = 0
        while (x <= p.w + 40f) {
            val hgt = 18f + 14f * sin(i * 1.7f) + 10f * sin(i * 0.63f + 1f)
            path.lineTo(x, p.top - hgt * (p.h / 1600f) * 1.6f)
            x += p.w / 9f
            i++
        }
        path.lineTo(p.w, p.top + 2f)
        path.close()
        drawPath(path, Color(0xFF3D5A80))
        // clouds drifting
        for (k in 0 until 4) {
            val cxp = ((k * 0.31f + t * 0.008f * (1 + k % 2)) % 1.2f - 0.1f) * p.w
            val cyp = p.top * (0.25f + 0.17f * k)
            val r = p.w * (0.05f + 0.015f * (k % 3))
            val c = Color(0x40FFFFFF)
            drawCircle(c, r, Offset(cxp, cyp))
            drawCircle(c, r * 0.8f, Offset(cxp + r * 0.9f, cyp + r * 0.15f))
            drawCircle(c, r * 0.7f, Offset(cxp - r * 0.9f, cyp + r * 0.2f))
        }
    }

    fun DrawScope.ground(p: Proj, scroll: Float, laneTint: Boolean) {
        // grass
        drawRect(Brush.verticalGradient(listOf(Color(0xFF4E8B3A), Color(0xFF3B7A2C), Color(0xFF2F6A23)), startY = p.top, endY = p.h), topLeft = Offset(0f, p.top), size = Size(p.w, p.h - p.top))
        // grass stripes for depth
        var k = 0
        var y = ((-scroll) % 3f + 3f) % 3f
        while (y < p.L + 1f) {
            val y0 = p.sy(y)
            val y1 = p.sy(y + 1.5f)
            drawRect(Color(0x14FFFFFF), topLeft = Offset(0f, y1), size = Size(p.w, max(1f, y0 - y1)))
            y += 3f
            k++
        }
        // road
        quad(p, -0.12f, 3.12f, -4f, p.L + 1f, Color(0xFFC9A877))
        quad(p, -0.12f, -0.02f, -4f, p.L + 1f, Color(0xFF8C6B45))
        quad(p, 3.02f, 3.12f, -4f, p.L + 1f, Color(0xFF8C6B45))
        if (laneTint) {
            quad(p, 0f, 1f, -4f, p.L + 1f, Color(0x2EFF9A2A))
            quad(p, 1f, 2f, -4f, p.L + 1f, Color(0x22B71C1C))
            quad(p, 2f, 3f, -4f, p.L + 1f, Color(0x2E3B82F6))
        }
        // dashes between lanes
        for (lx in floatArrayOf(1f, 2f)) {
            var dy = ((-scroll) % 2.2f + 2.2f) % 2.2f - 2.2f
            while (dy < p.L) {
                val a = max(-4f, dy)
                val b = min(p.L, dy + 1.1f)
                if (b > a) quad(p, lx - 0.025f, lx + 0.025f, a, b, Color(0xCCFFF6DA))
                dy += 2.2f
            }
        }
        // tracks / pebbles
        var py = ((-scroll * 1f) % 1.7f + 1.7f) % 1.7f
        var n = 0
        while (py < p.L) {
            val xx = 0.15f + ((n * 0.37f) % 1f) * 2.7f
            val r = p.u(py) * 0.025f
            drawCircle(Color(0x33604020), r, Offset(p.sx(xx, py), p.sy(py)))
            py += 1.7f
            n++
        }
    }

    protected fun DrawScope.quad(p: Proj, x0: Float, x1: Float, y0: Float, y1: Float, c: Color) {
        path.reset()
        path.moveTo(p.sx(x0, y0), p.sy(y0))
        path.lineTo(p.sx(x1, y0), p.sy(y0))
        path.lineTo(p.sx(x1, y1), p.sy(y1))
        path.lineTo(p.sx(x0, y1), p.sy(y1))
        path.close()
        drawPath(path, c)
    }

    /** Trees, rocks and sandbags along both edges. */
    fun DrawScope.roadside(p: Proj, scroll: Float, t: Float) {
        var yy = p.L + 3.5f - ((scroll % 3f) + 3f) % 3f
        var i = (scroll / 3f).toInt()
        while (yy > -3.5f) {
            yy -= 3f
            i++
            for (side in 0..1) {
                val x = if (side == 0) -0.55f - (i % 2) * 0.25f else 3.55f + ((i + 1) % 2) * 0.25f
                val px = p.sx(x, yy)
                val py = p.sy(yy)
                val u = p.u(yy)
                when ((i + side * 3) % 4) {
                    0, 2 -> { // tree
                        drawOval(Col.shadow, topLeft = Offset(px - u * 0.22f, py - u * 0.05f), size = Size(u * 0.44f, u * 0.1f))
                        drawRect(Color(0xFF6B4423), topLeft = Offset(px - u * 0.04f, py - u * 0.32f), size = Size(u * 0.08f, u * 0.32f))
                        val sway = sin(t * 1.3f + i) * u * 0.015f
                        drawCircle(Color(0xFF2E6B2A), u * 0.2f, Offset(px + sway, py - u * 0.42f))
                        drawCircle(Color(0xFF3C8A35), u * 0.16f, Offset(px - u * 0.08f + sway, py - u * 0.5f))
                        drawCircle(Color(0xFF4FA845), u * 0.1f, Offset(px + u * 0.05f + sway, py - u * 0.56f))
                    }
                    1 -> { // sandbags
                        for (b in 0 until 3) {
                            drawRoundRect(Color(0xFFB59A6A), topLeft = Offset(px - u * 0.2f + b * u * 0.13f, py - u * 0.1f), size = Size(u * 0.15f, u * 0.09f), cornerRadius = CornerRadius(u * 0.04f))
                        }
                        drawRoundRect(Color(0xFFC9AE7C), topLeft = Offset(px - u * 0.13f, py - u * 0.18f), size = Size(u * 0.15f, u * 0.09f), cornerRadius = CornerRadius(u * 0.04f))
                    }
                    else -> { // rock
                        drawOval(Color(0xFF6E7380), topLeft = Offset(px - u * 0.14f, py - u * 0.13f), size = Size(u * 0.28f, u * 0.16f))
                        drawOval(Color(0xFF8A90A0), topLeft = Offset(px - u * 0.1f, py - u * 0.14f), size = Size(u * 0.14f, u * 0.08f))
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ soldiers

    /**
     * One little soldier standing at (px, py) (feet), hgt pixels tall.
     * back = seen from behind (your troops marching away); otherwise facing the camera.
     */
    fun DrawScope.soldier(
        px: Float, py: Float, hgt: Float, body: Color, dark: Color, helm: Color, t: Float, phase: Float,
        back: Boolean, flash: Float = 0f, weapon: Int = 0, kind: Int = 0,
    ) {
        if (hgt < 2.5f) {
            drawCircle(body, max(1f, hgt * 0.4f), Offset(px, py - hgt * 0.5f))
            return
        }
        val step = sin(t * 11f + phase)
        val bob = abs(step) * hgt * 0.04f
        val w = hgt * (if (kind == 2) 0.55f else 0.4f)
        // shadow
        drawOval(Col.shadow, topLeft = Offset(px - w * 0.6f, py - hgt * 0.05f), size = Size(w * 1.2f, hgt * 0.12f))
        // legs
        val legW = w * 0.28f
        val legH = hgt * 0.3f
        drawRoundRect(dark, topLeft = Offset(px - w * 0.33f, py - legH + step * hgt * 0.04f), size = Size(legW, legH - step * hgt * 0.04f), cornerRadius = CornerRadius(legW * 0.4f))
        drawRoundRect(dark, topLeft = Offset(px + w * 0.05f, py - legH - step * hgt * 0.04f), size = Size(legW, legH + step * hgt * 0.04f), cornerRadius = CornerRadius(legW * 0.4f))
        // torso
        val ty = py - hgt * 0.68f - bob
        val c = if (flash > 0f) Color.White else body
        drawRoundRect(c, topLeft = Offset(px - w * 0.5f, ty), size = Size(w, hgt * 0.42f), cornerRadius = CornerRadius(w * 0.32f))
        if (kind == 2) {
            // shoulder pads for brutes
            drawCircle(dark, w * 0.22f, Offset(px - w * 0.48f, ty + hgt * 0.06f))
            drawCircle(dark, w * 0.22f, Offset(px + w * 0.48f, ty + hgt * 0.06f))
        }
        // belt
        drawRect(dark, topLeft = Offset(px - w * 0.5f, ty + hgt * 0.3f), size = Size(w, hgt * 0.05f))
        // head
        val hr = hgt * 0.15f
        val hy = ty - hr * 0.7f
        drawCircle(if (back) Col.skin.copy(alpha = 0.9f) else Col.skin, hr, Offset(px, hy))
        if (!back) {
            // eyes
            drawCircle(Color(0xFF1B1B1B), hr * 0.16f, Offset(px - hr * 0.35f, hy + hr * 0.12f))
            drawCircle(Color(0xFF1B1B1B), hr * 0.16f, Offset(px + hr * 0.35f, hy + hr * 0.12f))
        }
        // helmet
        drawArc(helm, 180f, 180f, true, topLeft = Offset(px - hr * 1.12f, hy - hr * 1.05f), size = Size(hr * 2.24f, hr * 2.0f))
        drawRect(helm, topLeft = Offset(px - hr * 1.2f, hy - hr * 0.08f), size = Size(hr * 2.4f, hr * 0.22f))
        if (kind == 3) {
            // horns for the warlord
            drawLine(Color(0xFFF5E6C8), Offset(px - hr * 0.9f, hy - hr * 0.6f), Offset(px - hr * 1.5f, hy - hr * 1.6f), strokeWidth = hr * 0.35f, cap = StrokeCap.Round)
            drawLine(Color(0xFFF5E6C8), Offset(px + hr * 0.9f, hy - hr * 0.6f), Offset(px + hr * 1.5f, hy - hr * 1.6f), strokeWidth = hr * 0.35f, cap = StrokeCap.Round)
            drawCircle(Color(0xFFFFE066), hr * 0.18f, Offset(px - hr * 0.35f, hy + hr * 0.12f))
            drawCircle(Color(0xFFFFE066), hr * 0.18f, Offset(px + hr * 0.35f, hy + hr * 0.12f))
        }
        // gun
        val gx = px + w * 0.42f
        val gunLen = hgt * (when (weapon) { 5 -> 0.62f; 7 -> 0.5f; 6 -> 0.48f; 3 -> 0.42f; 0 -> 0.22f; else -> 0.4f })
        val gunW = hgt * (when (weapon) { 7, 6 -> 0.13f; 3 -> 0.09f; else -> 0.07f })
        if (back) {
            drawLine(Col.gun, Offset(gx, ty + hgt * 0.18f), Offset(gx, ty + hgt * 0.18f - gunLen), strokeWidth = gunW, cap = StrokeCap.Round)
            if (weapon == 8) drawLine(Color(0xFF7DF9FF), Offset(gx, ty + hgt * 0.1f - gunLen * 0.6f), Offset(gx, ty + hgt * 0.18f - gunLen), strokeWidth = gunW * 0.5f)
        } else {
            drawLine(Col.gun, Offset(gx, ty + hgt * 0.12f), Offset(gx - w * 0.15f, ty + hgt * 0.42f), strokeWidth = gunW, cap = StrokeCap.Round)
        }
        if (kind == 1) {
            // shield held in front
            val sw = w * 1.05f
            drawRoundRect(Color(0xFF8D99AE), topLeft = Offset(px - sw * 0.55f, ty - hgt * 0.02f), size = Size(sw, hgt * 0.5f), cornerRadius = CornerRadius(sw * 0.2f))
            drawRoundRect(Color(0xFFBCC6D6), topLeft = Offset(px - sw * 0.45f, ty + hgt * 0.02f), size = Size(sw * 0.8f, hgt * 0.18f), cornerRadius = CornerRadius(sw * 0.15f))
            drawCircle(Color(0xFF5C677D), sw * 0.12f, Offset(px - sw * 0.05f, ty + hgt * 0.24f))
        }
    }

    /** Draws a squad as a crowd of up to `shown` soldiers around world (x, y), back-to-front. */
    fun DrawScope.crowd(
        p: Proj, x: Float, y: Float, count: Int, shown: Int, width: Float, blue: Boolean, t: Float, back: Boolean,
        weapon: Int = 0, hurt: Float = 0f, scale: Float = 1f, depth: Float = 1f, helmet: Color? = null,
    ) {
        val n = min(shown, 60)
        for (i in 0 until n) {
            order[i] = i
            orderKey[i] = com.darthriven.squadrush.game.Formation.dy(i, n, width) * depth
        }
        // sort far (larger y) first
        for (i in 1 until n) {
            val k = order[i]
            var j = i - 1
            while (j >= 0 && orderKey[order[j]] < orderKey[k]) {
                order[j + 1] = order[j]
                j--
            }
            order[j + 1] = k
        }
        val body = if (blue) Col.blue else Col.red
        val dark = if (blue) Col.blueDark else Col.redDark
        val helm = helmet ?: if (blue) Col.blueHelm else Col.redHelm
        for (q in 0 until n) {
            val i = order[q]
            val dx = com.darthriven.squadrush.game.Formation.dx(i, n, width)
            val dy = orderKey[i]
            val wy = y + dy
            val px = p.sx(x + dx, wy)
            val py = p.sy(wy)
            val hgt = p.u(wy) * 0.36f * scale
            soldier(px, py, hgt, body, dark, helm, t, i * 1.7f, back, if (hurt > 0.6f && i % 3 == 0) 1f else 0f, weapon)
        }
    }

    /** Rounded count badge above a squad. */
    fun DrawScope.badge(px: Float, py: Float, text: String, size: Float, color: Color, textColor: Long = 0xFFFFFFFFL, pop: Float = 0f) {
        val s = size * (1f + pop * 0.35f)
        val tw = ink.width(text, s) + s * 0.8f
        val hgt = s * 1.25f
        drawRoundRect(Color(0x55000000), topLeft = Offset(px - tw / 2, py - hgt / 2 + s * 0.12f), size = Size(tw, hgt), cornerRadius = CornerRadius(hgt / 2))
        drawRoundRect(color, topLeft = Offset(px - tw / 2, py - hgt / 2), size = Size(tw, hgt), cornerRadius = CornerRadius(hgt / 2))
        drawRoundRect(Color(0x33FFFFFF), topLeft = Offset(px - tw / 2 + s * 0.15f, py - hgt / 2 + s * 0.1f), size = Size(tw - s * 0.3f, hgt * 0.38f), cornerRadius = CornerRadius(hgt / 2))
        ink.draw(this, text, px, py, s, textColor, outline = 0x66000000L)
    }

    fun DrawScope.hpBar(px: Float, py: Float, w: Float, h: Float, frac: Float, color: Color) {
        drawRoundRect(Color(0xAA000000), topLeft = Offset(px - w / 2 - 2f, py - 2f), size = Size(w + 4f, h + 4f), cornerRadius = CornerRadius(h))
        drawRoundRect(Color(0x55FFFFFF), topLeft = Offset(px - w / 2, py), size = Size(w, h), cornerRadius = CornerRadius(h))
        if (frac > 0f) drawRoundRect(color, topLeft = Offset(px - w / 2, py), size = Size(w * frac.coerceIn(0f, 1f), h), cornerRadius = CornerRadius(h))
    }

    // ------------------------------------------------------------------ effects

    fun DrawScope.effects(p: Proj, fx: Fx) {
        for (q in fx.particles) {
            val a = (q.life / q.maxLife).coerceIn(0f, 1f)
            val u = p.u(q.y)
            val px = p.sx(q.x, q.y)
            val py = p.sy(q.y) - q.z * u
            val c = Color(q.color)
            when (q.kind) {
                1 -> drawCircle(c.copy(alpha = c.alpha * a * 0.8f), q.size * u, Offset(px, py))
                2 -> {
                    val s = q.size * u
                    val rot = q.life * q.spin
                    val wq = s * abs(cos(rot))
                    drawRect(c.copy(alpha = min(1f, a * 2f)), topLeft = Offset(px - wq / 2, py - s * 0.3f), size = Size(max(1f, wq), s * 0.6f))
                }
                3 -> {
                    val r = q.size * u * (1.2f - a)
                    drawCircle(c.copy(alpha = a * 0.8f), r, Offset(px, py), style = Stroke(width = u * 0.04f * a + 1f))
                }
                else -> drawCircle(c.copy(alpha = min(1f, a * 1.6f)), max(1f, q.size * u * (0.5f + a * 0.5f)), Offset(px, py))
            }
        }
        for (tx in fx.texts) {
            val k = 1f - tx.life / tx.maxLife
            val u = p.u(tx.y)
            val px = p.sx(tx.x, tx.y)
            val py = p.sy(tx.y) - (0.5f + tx.rise * k) * u
            val grow = if (k < 0.15f) 0.6f + k / 0.15f * 0.5f else 1.1f - min(0.1f, (k - 0.15f))
            val size = (if (tx.big) 0.36f else 0.28f) * max(u, p.laneW * 0.55f) * grow
            // keep labels on screen
            val half = ink.width(tx.text, size) / 2f + size * 0.2f
            val cx = if (half * 2f >= p.w) p.w / 2f else px.coerceIn(half, p.w - half)
            ink.draw(this, tx.text, cx, py, size, tx.color, alpha = if (k > 0.7f) (1f - k) / 0.3f else 1f)
        }
    }

    fun DrawScope.flashes(fx: Fx) {
        if (fx.redFlash > 0f) {
            drawRect(
                Brush.radialGradient(listOf(Color.Transparent, Color(0xFFE53935).copy(alpha = 0.55f * fx.redFlash)), center = Offset(size.width / 2, size.height / 2), radius = size.maxDimension * 0.75f),
            )
        }
        if (fx.goldFlash > 0f) drawRect(Color(0xFFFFE7A0).copy(alpha = 0.22f * fx.goldFlash))
    }
}
