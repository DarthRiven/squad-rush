import com.darthriven.squadrush.game.*
fun main(args: Array<String>) {
    val n = args[0].toInt()
    val sim = LaneSim(n, LaneLoadout.from(IntArray(Upgrades.COUNT)))
    val bot = LaneBot(1f, LaneBot.Style.SMART, 1)
    var next = 0f
    while (!sim.over && sim.time < 40f) {
        bot.update(sim, LaneSim.DT); sim.step()
        for (e in sim.events) when (e) { is LaneEvent.CrateOpen -> println("  t=%.1f crate %s".format(sim.time, e.label)); is LaneEvent.GateTaken -> println("  t=%.1f gate %d".format(sim.time, e.value)); is LaneEvent.Breach -> println("  t=%.1f breach".format(sim.time)); else -> {} }
        sim.events.clear()
        if (sim.time >= next) { next += 2f
            println("t=%.0f x=%.2f n=%d dps=%.0f midHp=%.0f thr=%.1f | %s".format(sim.time, sim.x, sim.count, sim.dps(), sim.laneHp(1), sim.nearestThreat(1), sim.items.filter{!it.done}.joinToString(" "){ "${it.kind.name.take(3)}@%.0f(hp%.0f v%.0f/%.0f)".format(it.y,it.hp,it.value,it.cap)})) }
    }
}
