package id.agusman.hamster

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Port dari solver.js: deteksi grid dari screenshot + solver hamster. Murni Kotlin (tanpa API Android). */
object Solver {

    class Result(
        val n: Int,
        val xs: List<IntArray>,
        val ys: List<IntArray>,
        val bbox: IntArray,
        val regions: Array<IntArray>,
        val solutions: List<IntArray>
    )

    class Outcome(val result: Result?, val error: String?)

    private val BG = arrayOf(intArrayOf(253, 236, 214), intArrayOf(254, 247, 238), intArrayOf(250, 230, 205))

    private fun dist(a: DoubleArray, b: DoubleArray): Double {
        val d0 = a[0] - b[0]; val d1 = a[1] - b[1]; val d2 = a[2] - b[2]
        return sqrt(d0 * d0 + d1 * d1 + d2 * d2)
    }

    private fun distBg(r: Int, g: Int, b: Int, bg: IntArray): Double {
        val d0 = (r - bg[0]).toDouble(); val d1 = (g - bg[1]).toDouble(); val d2 = (b - bg[2]).toDouble()
        return sqrt(d0 * d0 + d1 * d1 + d2 * d2)
    }

    private fun runs(active: BooleanArray, mergeGap: Int, minLen: Int): List<IntArray> {
        val out = ArrayList<IntArray>()
        var s = -1
        var last = -1
        for (i in active.indices) {
            if (active[i]) {
                if (s < 0) s = i
                else if (i - last > mergeGap + 1) { out.add(intArrayOf(s, last)); s = i }
                last = i
            }
        }
        if (s >= 0) out.add(intArrayOf(s, last))
        return out.filter { it[1] - it[0] + 1 >= minLen }
    }

    private fun longest(rs: List<IntArray>): IntArray? {
        var best: IntArray? = null
        for (r in rs) if (best == null || r[1] - r[0] > best[1] - best[0]) best = r
        return best
    }

    private fun median(a: List<Double>): Double = a.sorted()[a.size shr 1]

    /** pixels = ARGB (Bitmap.getPixels). forceN = 0 untuk otomatis. */
    fun analyze(pixels: IntArray, width: Int, height: Int, forceN: Int = 0): Outcome {
        val w = width
        val h = height
        val mask = ByteArray(w * h)
        for (i in 0 until w * h) {
            val p = pixels[i]
            val r = (p shr 16) and 255
            val g = (p shr 8) and 255
            val b = p and 255
            val m = min(distBg(r, g, b, BG[0]), min(distBg(r, g, b, BG[1]), distBg(r, g, b, BG[2])))
            mask[i] = if (m > 45) 1 else 0
        }
        val rowAct = BooleanArray(h)
        for (y in 0 until h) {
            var c = 0
            val o = y * w
            for (x in 0 until w) c += mask[o + x]
            rowAct[y] = c > 0.5 * w
        }
        val band = longest(runs(rowAct, max(6, (h * 0.02).roundToInt()), 20))
            ?: return Outcome(null, "Papan tidak ditemukan. Pastikan seluruh papan terlihat di layar.")
        val y0 = band[0]; val y1 = band[1]; val bh = y1 - y0 + 1

        val colAct = BooleanArray(w)
        for (x in 0 until w) {
            var cc = 0
            for (y in y0..y1) cc += mask[y * w + x]
            colAct[x] = cc > 0.5 * bh
        }
        val mc = longest(runs(colAct, max(6, (w * 0.02).roundToInt()), 20))
            ?: return Outcome(null, "Kolom papan tidak ditemukan.")
        val x0 = mc[0]; val x1 = mc[1]

        val rowGap = BooleanArray(h)
        val colGap = BooleanArray(w)
        for (y in 0 until h) {
            var rc = 0
            val ro = y * w
            for (x in x0..x1) rc += mask[ro + x]
            rowGap[y] = y in y0..y1 && rc > 0.15 * (x1 - x0 + 1)
        }
        for (x in 0 until w) {
            var qc = 0
            for (y in y0..y1) qc += mask[y * w + x]
            colGap[x] = x in x0..x1 && qc > 0.15 * bh
        }
        val rowRuns = runs(rowGap, 0, 8)
        val colRuns = runs(colGap, 0, 8)

        val n: Int
        val xs: List<IntArray>
        val ys: List<IntArray>
        if (forceN > 0) {
            n = forceN
            val pw = (x1 - x0 + 1).toDouble() / n
            val ph = (y1 - y0 + 1).toDouble() / n
            xs = (0 until n).map { intArrayOf((x0 + it * pw).roundToInt(), (x0 + (it + 1) * pw - 1).roundToInt()) }
            ys = (0 until n).map { intArrayOf((y0 + it * ph).roundToInt(), (y0 + (it + 1) * ph - 1).roundToInt()) }
        } else {
            if (colRuns.size != rowRuns.size || colRuns.size < 4) {
                return Outcome(null, "Ukuran grid tidak jelas (${colRuns.size} kolom, ${rowRuns.size} baris).")
            }
            n = colRuns.size; xs = colRuns; ys = rowRuns
        }

        // Warna tiap kotak dari sampel di pinggir atas/kiri/kanan (tengah tertutup hamster/X)
        val ts = doubleArrayOf(0.25, 0.4, 0.5, 0.6, 0.75)
        val colors = ArrayList<DoubleArray>()
        for (r in 0 until n) for (q in 0 until n) {
            val xa = xs[q][0]; val xb = xs[q][1]; val ya = ys[r][0]; val yb = ys[r][1]
            val cw = xb - xa; val ch = yb - ya
            val samples = ArrayList<DoubleArray>()
            fun add(fx: Double, fy: Double) {
                val cx = (xa + fx * cw).roundToInt().coerceIn(0, w - 1)
                val cy = (ya + fy * ch).roundToInt().coerceIn(0, h - 1)
                val p = pixels[cy * w + cx]
                samples.add(doubleArrayOf(((p shr 16) and 255).toDouble(), ((p shr 8) and 255).toDouble(), (p and 255).toDouble()))
            }
            for (t in ts) { add(t, 0.08); add(0.06, t); add(0.94, t) }
            var bestS: List<DoubleArray> = emptyList()
            for (s1 in samples) {
                val nb = samples.filter { dist(s1, it) < 14 }
                if (nb.size > bestS.size) bestS = nb
            }
            colors.add(doubleArrayOf(median(bestS.map { it[0] }), median(bestS.map { it[1] }), median(bestS.map { it[2] })))
        }

        val regions = clusterRegions(colors, n)
            ?: return Outcome(null, "Jumlah warna yang terbaca tidak sama dengan $n. Coba lagi dengan papan terlihat jelas.")
        val sols = solve(regions, n, 2)
        return Outcome(Result(n, xs, ys, intArrayOf(x0, y0, x1, y1), regions, sols), null)
    }

    private fun leaderCluster(cells: List<DoubleArray>, t: Double): Pair<List<DoubleArray>, IntArray> {
        val cent = ArrayList<DoubleArray>()
        val cnt = ArrayList<Int>()
        val labels = IntArray(cells.size)
        for ((idx, c) in cells.withIndex()) {
            var best = -1
            var bd = 1e9
            for (k in cent.indices) {
                val dd = dist(c, cent[k])
                if (dd < bd) { bd = dd; best = k }
            }
            if (best >= 0 && bd <= t) {
                val m = cnt[best]
                for (z in 0..2) cent[best][z] = (cent[best][z] * m + c[z]) / (m + 1)
                cnt[best] = m + 1
                labels[idx] = best
            } else {
                cent.add(c.copyOf()); cnt.add(1); labels[idx] = cent.size - 1
            }
        }
        return Pair(cent, labels)
    }

    private fun clusterRegions(colors: List<DoubleArray>, n: Int): Array<IntArray>? {
        val valid = ArrayList<List<DoubleArray>>()
        var t = 6
        while (t <= 70) {
            val res = leaderCluster(colors, t.toDouble())
            if (res.first.size == n) valid.add(res.first)
            if (res.first.size < n) break
            t++
        }
        if (valid.isEmpty()) return null
        val cent = valid[valid.size shr 1]
        val grid = Array(n) { IntArray(n) }
        for (i in colors.indices) {
            var best = 0
            var bd = 1e9
            for (k in cent.indices) {
                val dd = dist(colors[i], cent[k])
                if (dd < bd) { bd = dd; best = k }
            }
            grid[i / n][i % n] = best
        }
        return grid
    }

    fun solve(grid: Array<IntArray>, n: Int, limit: Int): List<IntArray> {
        val sols = ArrayList<IntArray>()
        val cols = IntArray(n)
        val usedC = BooleanArray(n)
        val usedR = BooleanArray(n)
        fun go(r: Int) {
            if (sols.size >= limit) return
            if (r == n) { sols.add(cols.copyOf()); return }
            for (c in 0 until n) {
                if (usedC[c]) continue
                val reg = grid[r][c]
                if (usedR[reg]) continue
                if (r > 0 && abs(c - cols[r - 1]) <= 1) continue
                usedC[c] = true; usedR[reg] = true; cols[r] = c
                go(r + 1)
                usedC[c] = false; usedR[reg] = false
            }
        }
        go(0)
        return sols
    }
}
