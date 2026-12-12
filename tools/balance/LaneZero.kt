import com.darthriven.squadrush.game.*

fun main(args: Array<String>) {
    val lv = if (args.isNotEmpty()) args[0].toInt() else 0
    for (n in listOf(1, 2, 3, 4, 5, 6, 8, 10, 12, 15)) {
        val ups = IntArray(Upgrades.COUNT)
        // spend roughly what a player would have earned by now on squad/damage/rate
        val load = LaneLoadout.from(ups.also { it[Upgrades.L_SQUAD] = lv * (n - 1) / 4; it[Upgrades.L_DMG] = lv * (n - 1) / 4; it[Upgrades.L_RATE] = lv * (n - 1) / 6 })
        val sb = StringBuilder("L%2d squad=%d meta=%.2f ".format(n, load.squad, load.dmg * load.rate))
        for (skill in listOf(1f, 0.5f)) {
            var w = 0; var pk = 0; var cr = 0
            for (s in 1..6) {
                val sim = runLane(n, load, LaneBot(skill, LaneBot.Style.SMART, s.toLong()))
                if (sim.won) w++
                pk += sim.peak; cr += sim.cratesOpened
            }
            sb.append("| skill %.1f %d/6 pk%d crates%.1f ".format(skill, w, pk / 6, cr / 6f))
        }
        println(sb)
    }
}
