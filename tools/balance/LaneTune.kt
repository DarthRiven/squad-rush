import com.darthriven.squadrush.game.*

fun rate(n: Int, theta: Float, skill: Float, seeds: Int, style: LaneBot.Style = LaneBot.Style.SMART): Pair<Float, Float> {
    LaneDesign.thetaOverride = theta
    var w = 0; var st = 0
    for (s in 1..seeds) {
        val sim = runLane(n, designLoadout(n), LaneBot(skill, style, s.toLong() * 977))
        if (sim.won) w++
        st += sim.stars
    }
    return w.toFloat() / seeds to st.toFloat() / seeds
}

fun main(args: Array<String>) {
    val levels = if (args.isNotEmpty()) args[0].split(",").map { it.toInt() } else (1..50).toList()
    val out = ArrayList<String>()
    for (n in levels) {
        // target human win rate: easy early, tougher later
        val k = (n - 1) % 10
        val target = when {
            n <= 3 -> 0.95f
            n <= 10 -> 0.85f
            else -> 0.80f - 0.02f * k - 0.005f * (n / 10)
        }
        var lo = 0.15f; var hi = 2.0f
        repeat(12) {
            val mid = (lo + hi) / 2
            val (wr, _) = rate(n, mid, 0.5f, 16)
            if (wr >= target) lo = mid else hi = mid
        }
        val th = lo
        val (hw, hs) = rate(n, th, 0.5f, 16)
        val (sw, ss) = rate(n, th, 1f, 4)
        val (nw, _) = rate(n, th, 1f, 4, LaneBot.Style.NAIVE)
        val (gw, _) = rate(n, th, 1f, 4, LaneBot.Style.GREEDY)
        println("L%2d θ=%.3f human %.2f ★%.1f smart %.2f ★%.1f naive %.2f greedy %.2f".format(n, th, hw, hs, sw, ss, nw, gw))
        out.add("%.3f".format(th))
    }
    println(out.joinToString(", "))
}
