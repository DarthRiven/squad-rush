import com.darthriven.squadrush.game.*

fun designGate(n: Int): GateLoadout = GateLoadout(
    regen = GateDesign.regen(n), cap = GateDesign.cap(n), load = 14f * (1f + 0.016f * (n - 1)).coerceAtMost(1.8f),
    tough = GateDesign.tough(n), baseHp = GateDesign.baseHp(n), siege = GateDesign.siege(n),
    champ = 1f + 0.036f * (n - 1), champCharge = 1f, speed = 1f,
)

fun runGate(n: Int, load: GateLoadout, bot: GateBot, maxT: Float = 300f, trace: Boolean = false): GateSim {
    val sim = GateSim(n, load)
    var next = 0f
    while (!sim.over && sim.time < maxT) {
        bot.update(sim, GateSim.DT)
        sim.step()
        if (trace) {
            for (e in sim.events) when (e) {
                is GateEvent.Launch -> println("  t=%.1f launch %d @%.2f".format(sim.time, e.n, e.x))
                is GateEvent.Pass -> if (!e.red) println("  t=%.1f pass %s %d->%d".format(sim.time, e.gate.label(), e.before, e.after))
                is GateEvent.BaseHit -> println("  t=%.1f %s base hit %.0f".format(sim.time, if (e.red) "RED" else "BLUE", e.dmg))
                is GateEvent.ChampionOut -> println("  t=%.1f CHAMPION".format(sim.time))
                else -> {}
            }
            if (sim.time >= next) {
                next += 5f
                println("t=%.0f res=%.0f blue=%.0f red=%.0f/%.0f champ=%.2f squads=%s".format(sim.time, sim.reserve, sim.blueHp, sim.redHp, sim.redMax, sim.champMeter,
                    sim.squads.joinToString(" ") { (if (it.red) "R" else "B") + "%.0f@(%.1f,%.0f)".format(it.count, it.x, it.y) }))
            }
        }
        sim.events.clear()
    }
    return sim
}

fun main(args: Array<String>) {
    if (args.size > 1 && args[1] == "trace") {
        val n = args[0].toInt()
        val sim = GateSim(n, designGate(n))
        println("gates: " + sim.gates.joinToString(" ") { "[r%d %.1f-%.1f %s%s]".format(it.spec.row, it.x0, it.x1, it.label(), if (it.side != GateSide.BLUE) it.side.name else "") } + " gain=%.2f redFlow=%.1f redHp=%.0f".format(sim.level.gain, sim.level.redFlow, sim.level.redHp))
        val r = runGate(n, designGate(n), GateBot(if (args.size > 2) args[2].toFloat() else 1f, GateBot.Style.SMART, 1), trace = true)
        println("won=${r.won} t=${r.time} stars=${r.stars} blue=${r.blueHp}")
        return
    }
    val levels = if (args.isNotEmpty()) args[0].split(",").map { it.toInt() } else (1..50).toList()
    for (n in levels) {
        val sb = StringBuilder("G%2d θ=%.2f ".format(n, GateDesign.thetaFor(n)))
        for ((name, mk) in listOf<Pair<String, (Long) -> GateBot>>(
            "naive" to { s -> GateBot(1f, GateBot.Style.NAIVE, s) },
            "random" to { s -> GateBot(1f, GateBot.Style.RANDOM, s) },
            "smart" to { s -> GateBot(1f, GateBot.Style.SMART, s) },
            "human" to { s -> GateBot(0.5f, GateBot.Style.SMART, s) },
        )) {
            var wins = 0; var stars = 0; var t = 0f; var hp = 0f
            val seeds = if (name == "human") 6 else 2
            for (s in 1..seeds) {
                val sim = runGate(n, designGate(n), mk(s.toLong()))
                if (sim.won) wins++
                stars += sim.stars; t += sim.time; hp += sim.blueHpFrac
            }
            sb.append("| %s %d/%d ★%.1f hp%.2f t%.0f ".format(name, wins, seeds, stars.toFloat() / seeds, hp / seeds, t / seeds))
        }
        println(sb)
    }
}
