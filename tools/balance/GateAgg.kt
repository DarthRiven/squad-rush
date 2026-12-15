import com.darthriven.squadrush.game.*
fun main(args: Array<String>) {
    val mul = args[0].toFloat()
    val agg = HashMap<String, IntArray>()
    for (n in 1..50) {
        GateDesign.thetaOverride = GateDesign.theta[n - 1] * mul
        for ((name, mk, seeds) in listOf(
            Triple("naive", { s: Long -> GateBot(1f, GateBot.Style.NAIVE, s) }, 2),
            Triple("random", { s: Long -> GateBot(1f, GateBot.Style.RANDOM, s) }, 3),
            Triple("smart", { s: Long -> GateBot(1f, GateBot.Style.SMART, s) }, 2),
            Triple("human", { s: Long -> GateBot(0.5f, GateBot.Style.SMART, s) }, 8),
        )) {
            val a = agg.getOrPut(name) { IntArray(3) }
            for (s in 1..seeds) { val sim = runGate(n, designGate(n), mk(s * 7L + 1)); if (sim.won) a[0]++; a[1]++; a[2] += sim.stars }
        }
    }
    println("x$mul " + agg.entries.joinToString(" ") { it.key + " " + (100 * it.value[0] / it.value[1]) + "pct stars=" + "%.1f".format(it.value[2].toFloat() / it.value[1]) })
}
