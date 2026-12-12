import com.darthriven.squadrush.game.*
fun main(args: Array<String>) {
    val lv = args[0].toFloat()
    for (n in listOf(2, 4, 6, 8, 10, 12, 15, 20, 25, 30)) {
        val ups = IntArray(Upgrades.COUNT)
        val k = ((n - 1) * lv).toInt()
        ups[Upgrades.G_REGEN] = (k * 0.45f).toInt(); ups[Upgrades.G_TOUGH] = (k * 0.45f).toInt(); ups[Upgrades.G_CAP] = (k * 0.3f).toInt(); ups[Upgrades.G_SIEGE] = (k * 0.3f).toInt(); ups[Upgrades.G_BASE] = (k * 0.3f).toInt()
        val load = GateLoadout.from(ups)
        val sb = StringBuilder("G%2d regen=%.1f ".format(n, load.regen))
        for (skill in listOf(1f, 0.5f)) {
            var w = 0; var st = 0
            for (s in 1..6) { val sim = runGate(n, load, GateBot(skill, GateBot.Style.SMART, s * 101L)); if (sim.won) w++; st += sim.stars }
            sb.append("| skill %.1f %d/6 ★%.1f ".format(skill, w, st / 6f))
        }
        println(sb)
    }
}
