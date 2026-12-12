package com.darthriven.squadrush.game

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class LaneEnemy(
    val id: Int,
    val kind: EnemyKind,
    var x: Float,
    var y: Float,
    val maxHp: Float,
    val lane: Int,
) {
    var hp = maxHp
    var flash = 0f
    var alive = true
    val speed = kind.speed
    val w: Float = if (kind == EnemyKind.BOSS) 0.72f else kind.width
    val phase = (id * 0.37f) % 6.28f
}

class LaneItem(
    val id: Int,
    val kind: ItemKind,
    val lane: Int,
    var y: Float,
    val maxHp: Float,
    val payload: Int,
    var value: Float,
    val cap: Float,
    val cost: Float,
) {
    var hp = maxHp
    var flash = 0f
    var done = false
    var opened = false
    var taken = false
    var fade = 0f
}

class LaneBullet {
    var x = 0f
    var y = 0f
    var vx = 0f
    var raw = 0f
    var mul = 0f
    var pierce = 0
    var splash = 0f
    var color = 0L
    var hit1 = -1
    var hit2 = -1
    var hit3 = -1
    var dead = false
}

sealed class LaneEvent {
    class Kill(val x: Float, val y: Float, val kind: EnemyKind) : LaneEvent()
    class Spark(val x: Float, val y: Float, val crate: Boolean) : LaneEvent()
    class Boom(val x: Float, val y: Float, val r: Float) : LaneEvent()
    class CrateOpen(val x: Float, val y: Float, val kind: ItemKind, val label: String, val good: Boolean) : LaneEvent()
    class GateTaken(val x: Float, val value: Int) : LaneEvent()
    class Breach(val x: Float, val lost: Int, val boss: Boolean) : LaneEvent()
    class Medic(val n: Int) : LaneEvent()
    object BossIncoming : LaneEvent()
    class End(val won: Boolean) : LaneEvent()
}

object Formation {
    const val MAX_SHOWN = 36

    fun width(count: Int): Float = min(1.25f, 0.30f + 0.075f * sqrt(count.toFloat()))

    /** x offset (lanes) and y offset (world units) for soldier i of n shown. */
    fun dx(i: Int, n: Int, w: Float): Float {
        val r = sqrt((i + 0.5f) / n)
        return r * cos(i * 2.39996f) * w * 0.5f
    }

    fun dy(i: Int, n: Int, w: Float): Float {
        val r = sqrt((i + 0.5f) / n)
        return r * sin(i * 2.39996f) * (0.25f + w * 0.35f)
    }
}

/**
 * Hold the Line. Three lanes: enemies march down the middle, the armory lane (left) carries crates
 * that upgrade your guns and the barracks lane (right) carries troop gates and crates. Your squad
 * fires straight up whichever lane it stands in.
 */
class LaneSim(val number: Int, val load: LaneLoadout, val endless: Boolean = false, designLevel: Int = number) {
    companion object {
        const val L = 30f
        const val BULLET_V = 40f
        const val ITEM_SPEED = 1.9f
        const val MOVE_SPEED = 6.5f
        const val DT = 1f / 60f
    }

    val director = LaneDirector(number, endless, designLevel)
    val enemies = ArrayList<LaneEnemy>()
    val items = ArrayList<LaneItem>()
    val bullets = ArrayList<LaneBullet>()
    val events = ArrayList<LaneEvent>()
    private val pool = ArrayList<LaneBullet>()
    private val rng = Rng(number * 31L + 5)

    var time = 0f
        private set
    var count = load.squad
        private set
    var peak = count
        private set
    var x = 1.5f
        private set
    var targetX = 1.5f
    var weapon: WeaponDef = Weapons.all[load.weapon.coerceIn(0, Weapons.all.size - 1)]
        private set
    var dmgMul = 1f
        private set
    var rateMul = 1f
        private set
    var pierceBonus = 0
        private set
    var tier = 0
        private set
    var medicTent = 0f
        private set
    var over = false
        private set
    var won = false
        private set
    var killed = 0
        private set
    var leaked = 0
        private set
    var gatesTaken = 0
        private set
    var cratesOpened = 0
        private set
    var soldiersRecruited = 0
        private set
    var hurt = 0f
        private set
    var bossLive: LaneEnemy? = null
        private set

    private var nextId = 1
    private var acc = 0f
    private var shotIndex = 0
    private var medicClock = 0f
    private var tentClock = 0f
    private var sparkBudget = 0f
    private var stepAcc = 0f

    init {
        director.fill(40f)
    }

    val progress: Float get() = if (endless) 0f else min(1f, time / director.duration)
    val killRate: Float get() = if (killed + leaked == 0) 1f else killed.toFloat() / (killed + leaked)
    val stars: Int
        get() = if (!won) 0 else when {
            killRate >= 0.96f -> 3
            killRate >= 0.85f -> 2
            else -> 1
        }

    val width: Float get() = Formation.width(count)
    val shown: Int get() = min(count, Formation.MAX_SHOWN)
    val lane: Int get() = floor(x).toInt().coerceIn(0, 2)

    fun effectiveRate(): Float = weapon.rate * rateMul * load.rate
    fun rawHit(): Float = weapon.dmg * Troops.tierMult[tier] * dmgMul
    fun pierce(): Int = weapon.pierce + pierceBonus

    /** Damage per second of the whole squad against unarmoured targets. */
    fun dps(): Float = count * effectiveRate() * rawHit() * weapon.pellets * load.dmg

    fun dpsVs(armor: Float): Float {
        val r = rawHit()
        val adj = if (armor <= 0f) r else r * r / (r + armor)
        return count * effectiveRate() * adj * weapon.pellets * load.dmg
    }

    fun setTarget(tx: Float) {
        targetX = tx.coerceIn(0.2f, 2.8f)
    }

    /** Advances the battle by real time, in fixed steps. */
    fun advance(dt: Float) {
        stepAcc += min(dt, 0.25f)
        while (stepAcc >= DT) {
            stepAcc -= DT
            step()
        }
    }

    fun step() {
        if (over) return
        val dt = DT
        time += dt
        hurt = max(0f, hurt - dt * 2f)
        sparkBudget = min(6f, sparkBudget + dt * 40f)
        if ((time * 60).toInt() % 30 == 0) director.fill(time + 40f)
        spawn()
        // move
        val dx = targetX - x
        val stepX = MOVE_SPEED * dt
        x += dx.coerceIn(-stepX, stepX)

        fire(dt)
        moveBullets(dt)
        moveEnemies(dt)
        moveItems(dt)
        medic(dt)

        if (count <= 0) {
            count = 0
            end(false)
            return
        }
        if (director.finished(time) && enemies.none { it.alive }) end(true)
    }

    private fun end(win: Boolean) {
        if (over) return
        over = true
        won = win
        events.add(LaneEvent.End(win))
    }

    private fun spawn() {
        while (director.enemies.isNotEmpty() && director.enemies.first().t <= time) {
            val s = director.enemies.removeFirst()
            val e = LaneEnemy(nextId++, s.kind, s.x, L + s.yOff, s.hp, s.lane)
            enemies.add(e)
            if (s.kind == EnemyKind.BOSS) {
                bossLive = e
                events.add(LaneEvent.BossIncoming)
            }
        }
        while (director.items.isNotEmpty() && director.items.first().t <= time) {
            val s = director.items.removeFirst()
            val hp = if (s.kind == ItemKind.GATE) 0f else s.hp * load.crateHp
            val cap = if (s.kind == ItemKind.GATE) (s.cap * (0.5f + 0.5f * load.recruit)).roundToInt().toFloat() else 0f
            val v0 = if (s.kind == ItemKind.GATE) s.v0 + floor((load.recruit - 1f) * 8f) else 0f
            items.add(LaneItem(nextId++, s.kind, s.lane, L + 0.5f, hp, s.payload, v0, cap, s.cost / load.recruit))
        }
    }

    // ------------------------------------------------------------------ firing

    private fun fire(dt: Float) {
        val n = shown
        if (n <= 0) return
        val rate = effectiveRate()
        val pellets = weapon.pellets
        val shooters = min(n, max(2, (130f / (rate * pellets)).toInt()))
        acc += shooters * rate * dt
        val w = width
        val mul = count.toFloat() / shooters
        val raw = rawHit()
        val pierce = pierce()
        while (acc >= 1f) {
            acc -= 1f
            val k = shotIndex++ % shooters
            val slot = (k * n) / shooters
            val bx = x + Formation.dx(slot, n, w)
            val by = 0.35f + Formation.dy(slot, n, w) * 0.5f
            val laneOf = floor(bx).toInt().coerceIn(0, 2)
            var aimVx = 0f
            if (pellets == 1) {
                val target = aimTarget(laneOf, bx, shotIndex)
                if (target != null) {
                    val tt = max(0.05f, (target.y - by) / (BULLET_V + target.speed))
                    aimVx = ((target.x - bx) / tt).coerceIn(-5f, 5f)
                }
            }
            for (p in 0 until pellets) {
                val b = if (pool.isEmpty()) LaneBullet() else pool.removeAt(pool.size - 1)
                b.x = bx
                b.y = by
                b.vx = if (pellets > 1) (p / (pellets - 1f) - 0.5f) * weapon.spread * BULLET_V / 12f + rng.range(-0.15f, 0.15f) else aimVx
                b.raw = raw
                b.mul = mul * load.dmg
                b.pierce = pierce
                b.splash = weapon.splash
                b.color = weapon.color
                b.hit1 = -1; b.hit2 = -1; b.hit3 = -1
                b.dead = false
                bullets.add(b)
            }
        }
    }

    private val laneTargets = arrayOfNulls<LaneEnemy>(3)

    private fun aimTarget(lane: Int, bx: Float, k: Int): LaneEnemy? {
        // Nearest few enemies in the lane, round robin, unless a supply item is closer.
        var best: LaneEnemy? = null
        var second: LaneEnemy? = null
        var third: LaneEnemy? = null
        for (e in enemies) {
            if (!e.alive || e.lane != lane || e.y > L) continue
            if (best == null || e.y < best.y) { third = second; second = best; best = e }
            else if (second == null || e.y < second.y) { third = second; second = e }
            else if (third == null || e.y < third.y) third = e
        }
        if (best == null) return null
        for (it in items) if (!it.done && it.lane == lane && it.y < best.y) return null
        laneTargets[0] = best; laneTargets[1] = second; laneTargets[2] = third
        val c = if (third != null) 3 else if (second != null) 2 else 1
        // Prefer the closest one: weights 3:2:1
        val r = k % 6
        val pick = if (c == 1 || r < 3) 0 else if (c == 2 || r < 5) 1 else 2
        return laneTargets[pick]
    }

    private fun moveBullets(dt: Float) {
        var i = 0
        while (i < bullets.size) {
            val b = bullets[i]
            val py = b.y
            b.y += BULLET_V * dt
            b.x += b.vx * dt
            if (b.y > L + 1f || b.x < 0f || b.x > 3f) b.dead = true
            else collide(b, py)
            if (b.dead) {
                bullets[i] = bullets[bullets.size - 1]
                bullets.removeAt(bullets.size - 1)
                if (pool.size < 500) pool.add(b)
            } else i++
        }
    }

    private fun collide(b: LaneBullet, py: Float) {
        while (!b.dead) {
            val lane = floor(b.x).toInt().coerceIn(0, 2)
            var hitY = Float.MAX_VALUE
            var hitE: LaneEnemy? = null
            var hitI: LaneItem? = null
            for (it in items) {
                if (it.done || it.lane != lane) continue
                if (it.id == b.hit1 || it.id == b.hit2 || it.id == b.hit3) continue
                if (it.y >= py - 0.45f && it.y <= b.y + 0.45f && it.y < hitY) {
                    hitY = it.y; hitI = it
                }
            }
            for (e in enemies) {
                if (!e.alive) continue
                if (e.id == b.hit1 || e.id == b.hit2 || e.id == b.hit3) continue
                if (abs(e.x - b.x) > e.w * 0.5f + 0.05f) continue
                val depth = if (e.kind == EnemyKind.BOSS) 0.8f else 0.4f
                if (e.y >= py - depth && e.y <= b.y + depth && e.y < hitY) {
                    hitY = e.y; hitE = e; hitI = null
                }
            }
            if (hitE == null && hitI == null) return
            val id: Int
            if (hitE != null) {
                damageEnemy(hitE, b.raw, b.mul)
                id = hitE.id
                if (b.splash > 0f) {
                    events.add(LaneEvent.Boom(hitE.x, hitE.y, b.splash))
                    for (o in enemies) {
                        if (!o.alive || o === hitE) continue
                        val ddx = o.x - hitE.x
                        val ddy = (o.y - hitE.y) * 0.5f
                        if (ddx * ddx + ddy * ddy < b.splash * b.splash) damageEnemy(o, b.raw * 0.6f, b.mul)
                    }
                }
                spark(hitE.x, hitE.y, false)
            } else {
                val it = hitI!!
                damageItem(it, b.raw * b.mul)
                id = it.id
                spark(b.x, it.y, true)
            }
            if (b.pierce > 0) {
                b.pierce--
                when {
                    b.hit1 < 0 -> b.hit1 = id
                    b.hit2 < 0 -> b.hit2 = id
                    else -> { b.hit3 = id }
                }
            } else b.dead = true
        }
    }

    private fun spark(x: Float, y: Float, crate: Boolean) {
        if (sparkBudget >= 1f) {
            sparkBudget -= 1f
            events.add(LaneEvent.Spark(x, y, crate))
        }
    }

    private fun damageEnemy(e: LaneEnemy, raw: Float, mul: Float) {
        val armor = e.kind.armor
        val adj = if (armor <= 0f) raw else raw * raw / (raw + armor)
        e.hp -= adj * mul
        e.flash = 0.12f
        if (e.hp <= 0f && e.alive) {
            e.alive = false
            killed++
            events.add(LaneEvent.Kill(e.x, e.y, e.kind))
            if (e === bossLive) bossLive = enemies.firstOrNull { it.alive && it.kind == EnemyKind.BOSS }
        }
    }

    private fun damageItem(it: LaneItem, dmg: Float) {
        it.flash = 0.1f
        if (it.kind == ItemKind.GATE) {
            it.value = min(it.cap, it.value + dmg / it.cost)
            return
        }
        it.hp -= dmg
        if (it.hp <= 0f) {
            it.done = true
            it.opened = true
            cratesOpened++
            applyCrate(it)
        }
    }

    private fun applyCrate(it: LaneItem) {
        val cx = it.lane + 0.5f
        when (it.kind) {
            ItemKind.WEAPON -> {
                val w = Weapons.all[it.payload]
                val better = w.dps >= weapon.dps
                weapon = w
                events.add(LaneEvent.CrateOpen(cx, it.y, it.kind, w.name.uppercase(), better))
            }
            ItemKind.DAMAGE -> { dmgMul += 0.25f; events.add(LaneEvent.CrateOpen(cx, it.y, it.kind, "+25% DAMAGE", true)) }
            ItemKind.RATE -> { rateMul += 0.2f; events.add(LaneEvent.CrateOpen(cx, it.y, it.kind, "+20% FIRE RATE", true)) }
            ItemKind.PIERCE -> { pierceBonus += 1; events.add(LaneEvent.CrateOpen(cx, it.y, it.kind, "PIERCING +1", true)) }
            ItemKind.PROMOTE -> {
                if (tier < Troops.tierMult.size - 1) tier++
                events.add(LaneEvent.CrateOpen(cx, it.y, it.kind, Troops.tierNames[tier].uppercase() + "!", true))
            }
            ItemKind.MULTIPLY -> {
                val add = (count * 0.5f).roundToInt()
                count += add
                soldiersRecruited += add
                peak = max(peak, count)
                events.add(LaneEvent.CrateOpen(cx, it.y, it.kind, "x1.5 SQUAD", true))
            }
            ItemKind.MEDIC -> {
                medicTent += 1f
                events.add(LaneEvent.CrateOpen(cx, it.y, it.kind, "MEDIC TENT", true))
            }
            ItemKind.GATE -> {}
        }
    }

    // ------------------------------------------------------------------ movement

    private fun moveEnemies(dt: Float) {
        var i = 0
        while (i < enemies.size) {
            val e = enemies[i]
            if (!e.alive) {
                enemies[i] = enemies[enemies.size - 1]
                enemies.removeAt(enemies.size - 1)
                continue
            }
            e.flash = max(0f, e.flash - dt)
            e.y -= e.speed * dt
            if (e.y <= 0.35f) {
                e.alive = false
                leaked++
                val power = if (e.kind == EnemyKind.BOSS) EnemyKind.BOSS.power + number else e.kind.power
                var lost = power * (1f - load.armor)
                lost = floor(lost) + if (rng.float() < lost - floor(lost)) 1f else 0f
                val n = max(if (e.kind == EnemyKind.BOSS) power else 1, lost.toInt())
                count -= n
                hurt = 1f
                events.add(LaneEvent.Breach(e.x, n, e.kind == EnemyKind.BOSS))
                if (e === bossLive) bossLive = enemies.firstOrNull { it.alive && it.kind == EnemyKind.BOSS }
            }
            i++
        }
    }

    private fun moveItems(dt: Float) {
        var i = 0
        while (i < items.size) {
            val it = items[i]
            it.flash = max(0f, it.flash - dt)
            if (it.done) {
                it.fade += dt
                if (it.fade > 0.6f) {
                    items[i] = items[items.size - 1]
                    items.removeAt(items.size - 1)
                    continue
                }
                if (!it.opened) it.y -= ITEM_SPEED * dt
                i++
                continue
            }
            it.y -= ITEM_SPEED * dt
            if (it.y <= 0.35f) {
                it.done = true
                if (it.kind == ItemKind.GATE && lane == it.lane) {
                    val v = it.value.roundToInt()
                    it.taken = true
                    gatesTaken++
                    count += v
                    if (v > 0) soldiersRecruited += v
                    peak = max(peak, count)
                    if (v < 0) hurt = 1f
                    events.add(LaneEvent.GateTaken(it.lane + 0.5f, v))
                }
            }
            i++
        }
    }

    private fun medic(dt: Float) {
        if (load.medicEvery > 0f) {
            medicClock += dt
            if (medicClock >= load.medicEvery) {
                medicClock -= load.medicEvery
                count++
                events.add(LaneEvent.Medic(1))
            }
        }
        if (medicTent > 0f) {
            tentClock += dt * medicTent
            if (tentClock >= 4f) {
                tentClock -= 4f
                count++
                events.add(LaneEvent.Medic(1))
            }
        }
        peak = max(peak, count)
    }

    // ------------------------------------------------------------------ helpers for bots & UI

    /** Seconds until the lowest living enemy in a lane reaches the squad. */
    fun nearestThreat(lane: Int): Float {
        var t = Float.MAX_VALUE
        for (e in enemies) if (e.alive && e.lane == lane && e.y <= L) t = min(t, e.y / e.speed)
        return t
    }

    fun laneHp(lane: Int, belowY: Float = L + 2f): Float {
        var h = 0f
        for (e in enemies) if (e.alive && e.lane == lane && e.y <= belowY) h += e.hp
        return h
    }
}
