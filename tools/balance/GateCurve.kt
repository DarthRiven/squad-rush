import com.darthriven.squadrush.game.*
fun main(args: Array<String>) {
    val levels = args[0].split(",").map { it.toInt() }
    for (n in levels) {
        val sb = StringBuilder("G%2d".format(n))
        for (th in floatArrayOf(0.2f, 0.4f, 0.6f, 0.8f, 1.0f, 1.3f)) {
            val (h, _) = grate(n, th, 0.5f, 12)
            val (s, _) = grate(n, th, 1f, 4)
            val (nv, _) = grate(n, th, 1f, 3, GateBot.Style.NAIVE)
            val (r, _) = grate(n, th, 1f, 4, GateBot.Style.RANDOM)
            sb.append(" | θ%.1f h%.2f s%.2f n%.2f r%.2f".format(th, h, s, nv, r))
        }
        println(sb)
    }
}
