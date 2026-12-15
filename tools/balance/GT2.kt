import com.darthriven.squadrush.game.*
fun main(args: Array<String>) {
    GateDesign.thetaOverride = args[1].toFloat()
    val n = args[0].toInt()
    val sim = GateSim(n, designGate(n))
    println("gates: " + sim.gates.joinToString(" ") { "[r%d %.1f-%.1f %s%s]".format(it.spec.row, it.x0, it.x1, it.label(), if (it.side != GateSide.BLUE) it.side.name else "") } + " gain=%.2f redFlow=%.1f redHp=%.0f".format(sim.level.gain, sim.level.redFlow, sim.level.redHp))
    val bot = GateBot(args[2].toFloat(), GateBot.Style.SMART, 977)
    var next = 0f
    var blueDmg = 0f; var redDmg = 0f
    while (!sim.over && sim.time < 300f) {
        bot.update(sim, GateSim.DT); sim.step()
        for (e in sim.events) if (e is GateEvent.BaseHit) { if (e.red) redDmg += e.dmg else blueDmg += e.dmg }
        sim.events.clear()
        if (sim.time >= next) { next += 1f
            println("t=%3.0f cannon=%.2f out=%.1f/s blueHp=%.0f redHp=%.0f dmgToRed=%.0f champ=%.2f reds=%s".format(sim.time, sim.cannonX, sim.flowAt(sim.cannonX), sim.blueHp, sim.redHp, redDmg, sim.champMeter,
              sim.squads.filter { it.red }.joinToString(" ") { "%.0f@(%.1f,%.0f)".format(it.count, it.x, it.y) }))
            redDmg = 0f }
    }
    println("won=${sim.won} t=${sim.time}")
}
