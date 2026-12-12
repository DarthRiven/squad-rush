import com.darthriven.squadrush.game.*

fun designLoadout(n: Int): LaneLoadout {
    val m = LaneDesign.meta(n)
    val d = Math.sqrt(m.toDouble()).toFloat()
    return LaneLoadout(LaneDesign.squad(n).toInt(), d, d, 0, 0f, 0f, 1f, 1f)
}

fun runLane(n: Int, load: LaneLoadout, bot: LaneBot, maxT: Float = 400f): LaneSim {
    val sim = LaneSim(n, load)
    while (!sim.over && sim.time < maxT) {
        bot.update(sim, LaneSim.DT)
        sim.step()
        sim.events.clear()
    }
    return sim
}

fun main(args: Array<String>) {
    val levels = if (args.isNotEmpty()) args[0].split(",").map { it.toInt() } else (1..50).toList()
    for (n in levels) {
        val load = designLoadout(n)
        val sb = StringBuilder("L%2d θ=%.2f ".format(n, LaneDesign.thetaFor(n)))
        for ((name, mk) in listOf<Pair<String, (Long) -> LaneBot>>(
            "naive" to { s -> LaneBot(1f, LaneBot.Style.NAIVE, s) },
            "greedy" to { s -> LaneBot(1f, LaneBot.Style.GREEDY, s) },
            "smart" to { s -> LaneBot(1f, LaneBot.Style.SMART, s) },
            "human" to { s -> LaneBot(0.55f, LaneBot.Style.SMART, s) },
        )) {
            var wins = 0; var stars = 0; var peak = 0; var kr = 0f; var t = 0f
            val seeds = if (name == "human") 6 else 2
            for (s in 1..seeds) {
                val sim = runLane(n, load, mk(s.toLong()))
                if (sim.won) wins++
                stars += sim.stars; peak += sim.peak; kr += sim.killRate; t += sim.time
            }
            sb.append("| %s %d/%d ★%.1f pk%d kr%.2f t%.0f ".format(name, wins, seeds, stars.toFloat()/seeds, peak/seeds, kr/seeds, t/seeds))
        }
        println(sb)
    }
}
