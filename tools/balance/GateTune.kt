import com.darthriven.squadrush.game.*

fun grate(n: Int, theta: Float, skill: Float, seeds: Int, style: GateBot.Style = GateBot.Style.SMART): Pair<Float, Float> {
    GateDesign.thetaOverride = theta
    var w = 0; var st = 0
    for (s in 1..seeds) {
        val sim = runGate(n, designGate(n), GateBot(skill, style, s.toLong() * 977))
        if (sim.won) w++
        st += sim.stars
    }
    return w.toFloat() / seeds to st.toFloat() / seeds
}

fun main(args: Array<String>) {
    val levels = if (args.isNotEmpty()) args[0].split(",").map { it.toInt() } else (1..50).toList()
    val out = ArrayList<String>()
    for (n in levels) {
        val k = (n - 1) % 10
        val target = when {
            n <= 3 -> 0.95f
            n <= 10 -> 0.85f
            else -> 0.80f - 0.02f * k - 0.005f * (n / 10)
        }
        var lo = 0.05f; var hi = 1.5f
        repeat(11) {
            val mid = (lo + hi) / 2
            val (wr, _) = grate(n, mid, 0.5f, 16)
            if (wr >= target) lo = mid else hi = mid
        }
        val th = lo
        val (hw, hs) = grate(n, th, 0.5f, 16)
        val (sw, ss) = grate(n, th, 1f, 4)
        val (nw, _) = grate(n, th, 1f, 4, GateBot.Style.NAIVE)
        val (rw, _) = grate(n, th, 1f, 4, GateBot.Style.RANDOM)
        println("G%2d θ=%.3f human %.2f ★%.1f smart %.2f ★%.1f naive %.2f random %.2f".format(n, th, hw, hs, sw, ss, nw, rw))
        out.add("%.3f".format(th))
    }
    println(out.joinToString(", "))
}
