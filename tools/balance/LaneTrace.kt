import com.darthriven.squadrush.game.*

fun main(args: Array<String>) {
    val n = args[0].toInt()
    val load = designLoadout(n)
    val sim = LaneSim(n, load)
    val bot = LaneBot(if (args.size > 1) args[1].toFloat() else 1f, LaneBot.Style.SMART, if (args.size > 2) args[2].toLong() else 1L)
    var nextPrint = 0f
    while (!sim.over && sim.time < 300f) {
        bot.update(sim, LaneSim.DT)
        sim.step()
        for (e in sim.events) when (e) {
            is LaneEvent.CrateOpen -> println("  t=%.1f crate %s".format(sim.time, e.label))
            is LaneEvent.GateTaken -> println("  t=%.1f gate %d".format(sim.time, e.value))
            is LaneEvent.Breach -> println("  t=%.1f breach -%d".format(sim.time, e.lost))
            else -> {}
        }
        sim.events.clear()
        if (sim.time >= nextPrint) {
            nextPrint += 2f
            val its = sim.items.filter { !it.done }.joinToString(" ") { "${it.kind.name.take(3)}@%.0f(hp%.0f v%.0f/%.0f)".format(it.y, it.hp, it.value, it.cap) }
            println("t=%.0f x=%.2f n=%d dps=%.0f wpn=%s en=%d midHp=%.0f thr=%.1f | %s".format(sim.time, sim.x, sim.count, sim.dps(), sim.weapon.short, sim.enemies.count{it.alive}, sim.laneHp(1), sim.nearestThreat(1), its))
        }
    }
    println("won=${sim.won} t=${sim.time} kr=${sim.killRate} peak=${sim.peak}")
}
