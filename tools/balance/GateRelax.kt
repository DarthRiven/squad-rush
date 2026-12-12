import com.darthriven.squadrush.game.*

fun main() {
    val out = ArrayList<String>()
    for (n in 1..50) {
        var th = GateDesign.theta[n - 1]
        var wr = 0f
        for (iter in 0 until 6) {
            GateDesign.thetaOverride = th
            var w = 0
            for (s in 1..14) if (runGate(n, designGate(n), GateBot(0.5f, GateBot.Style.SMART, s * 7919L + 3)).won) w++
            var sw = 0
            for (s in 1..3) if (runGate(n, designGate(n), GateBot(1f, GateBot.Style.SMART, s * 31L)).won) sw++
            wr = w / 14f
            if (wr >= 0.7f && sw >= 2) break
            th *= 0.85f
        }
        println("G%2d θ=%.3f human=%.2f".format(n, th, wr))
        out.add("%.3ff".format(th))
    }
    println(out.chunked(10).joinToString(",\n") { "        " + it.joinToString(", ") })
}
