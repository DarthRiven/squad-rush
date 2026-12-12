package com.darthriven.squadrush.ui

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** A particle living in world space (x in lanes, y along the field, z = height above the ground). */
class Particle {
    var x = 0f
    var y = 0f
    var z = 0f
    var vx = 0f
    var vy = 0f
    var vz = 0f
    var life = 0f
    var maxLife = 1f
    var color = 0L
    var size = 0.05f
    var kind = 0 // 0 = spark/dot, 1 = smoke puff, 2 = confetti, 3 = ring
    var spin = 0f
}

class FloatText(
    val x: Float,
    val y: Float,
    val text: String,
    val color: Long,
    val big: Boolean,
    var life: Float,
    val maxLife: Float,
    val rise: Float,
)

/** Short-lived visual effects. Everything is updated on the main thread from the frame loop. */
class Fx {
    val particles = ArrayList<Particle>()
    private val pool = ArrayList<Particle>()
    val texts = ArrayList<FloatText>()
    var shake = 0f
    var redFlash = 0f
    var goldFlash = 0f
    private var seed = 12345L

    private fun rnd(): Float {
        seed = seed * 6364136223846793005L + 1442695040888963407L
        return ((seed ushr 40).toFloat() / (1 shl 24).toFloat())
    }

    private fun rr(a: Float, b: Float) = a + (b - a) * rnd()

    fun clear() {
        particles.clear()
        texts.clear()
        shake = 0f
        redFlash = 0f
        goldFlash = 0f
    }

    private fun obtain(): Particle = if (pool.isEmpty()) Particle() else pool.removeAt(pool.size - 1)

    fun burst(x: Float, y: Float, color: Long, n: Int, speed: Float = 1.6f, size: Float = 0.05f, life: Float = 0.5f, up: Float = 1.5f, kind: Int = 0) {
        if (particles.size > 650) return
        for (i in 0 until n) {
            val p = obtain()
            val a = rnd() * 6.2832f
            val s = speed * (0.35f + 0.65f * rnd())
            p.x = x; p.y = y; p.z = rr(0.05f, 0.25f)
            p.vx = cos(a) * s * 0.35f
            p.vy = sin(a) * s
            p.vz = up * (0.4f + rnd())
            p.maxLife = life * (0.6f + 0.6f * rnd())
            p.life = p.maxLife
            p.color = color
            p.size = size * (0.6f + 0.8f * rnd())
            p.kind = kind
            p.spin = rr(-8f, 8f)
            particles.add(p)
        }
    }

    fun smoke(x: Float, y: Float, n: Int, size: Float = 0.18f, color: Long = 0xAA5A5F6EL) {
        for (i in 0 until n) {
            if (particles.size > 650) return
            val p = obtain()
            p.x = x + rr(-0.12f, 0.12f); p.y = y + rr(-0.3f, 0.3f); p.z = rr(0.05f, 0.3f)
            p.vx = rr(-0.15f, 0.15f); p.vy = rr(-0.3f, 0.3f); p.vz = rr(0.2f, 0.7f)
            p.maxLife = rr(0.5f, 0.9f); p.life = p.maxLife
            p.color = color; p.size = size * rr(0.7f, 1.3f); p.kind = 1
            particles.add(p)
        }
    }

    fun ring(x: Float, y: Float, color: Long, size: Float = 0.6f, life: Float = 0.45f) {
        val p = obtain()
        p.x = x; p.y = y; p.z = 0f; p.vx = 0f; p.vy = 0f; p.vz = 0f
        p.maxLife = life; p.life = life; p.color = color; p.size = size; p.kind = 3
        particles.add(p)
    }

    fun confetti(x: Float, y: Float, n: Int) {
        val colors = longArrayOf(0xFFFFC83DL, 0xFF3B82F6L, 0xFFEF4444L, 0xFF22C55EL, 0xFFA855F7L, 0xFFFFFFFFL)
        for (i in 0 until n) {
            if (particles.size > 650) return
            val p = obtain()
            val a = rnd() * 6.2832f
            p.x = x; p.y = y; p.z = 0.3f
            p.vx = cos(a) * rr(0.3f, 1.2f); p.vy = sin(a) * rr(1f, 3f); p.vz = rr(1.5f, 3.5f)
            p.maxLife = rr(0.8f, 1.4f); p.life = p.maxLife
            p.color = colors[i % colors.size]; p.size = rr(0.04f, 0.07f); p.kind = 2; p.spin = rr(-10f, 10f)
            particles.add(p)
        }
    }

    fun text(x: Float, y: Float, text: String, color: Long, big: Boolean = false, life: Float = 1.0f, rise: Float = 1.4f) {
        if (texts.size > 40) texts.removeAt(0)
        texts.add(FloatText(x, y, text, color, big, life, life, rise))
    }

    fun update(dt: Float) {
        shake = max(0f, shake - dt * 2.5f)
        redFlash = max(0f, redFlash - dt * 1.8f)
        goldFlash = max(0f, goldFlash - dt * 1.5f)
        var i = 0
        while (i < particles.size) {
            val p = particles[i]
            p.life -= dt
            if (p.life <= 0f) {
                particles[i] = particles[particles.size - 1]
                particles.removeAt(particles.size - 1)
                if (pool.size < 800) pool.add(p)
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            when (p.kind) {
                1 -> { p.vz *= 0.97f; p.size *= 1f + dt * 0.8f }
                2 -> { p.vz -= 6f * dt; p.vx *= 0.98f; p.vy *= 0.98f; if (p.z < 0f) { p.z = 0f; p.vz = 0f; p.vx = 0f; p.vy = 0f } }
                3 -> {}
                else -> { p.vz -= 7f * dt; if (p.z < 0f) { p.z = 0f; p.vz *= -0.3f; p.vx *= 0.6f; p.vy *= 0.6f } }
            }
            i++
        }
        var j = 0
        while (j < texts.size) {
            val t = texts[j]
            t.life -= dt
            if (t.life <= 0f) texts.removeAt(j) else j++
        }
    }
}
