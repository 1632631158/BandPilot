package io.bandpilot.app.core

import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * ARFCN / EARFCN 与绝对频率的换算，公式来自 3GPP TS 38.104 §5.4.2.1（NR）与
 * TS 36.104 §5.7.3（LTE）。三段落映射是 NR 特有的，容易写错，这里集中一处。
 */
object Arfcn {

    // ---- NR ----
    // 0 .. 3000 MHz      : F = N * 5 kHz
    // 3000 .. 24250 MHz  : F = 3000 + (N - 600000) * 15 kHz
    // 24250 .. 100000    : F = 24250 + (N - 2016667) * 60 kHz
    fun nrToMhz(n: Int): Double = when {
        n < 600000 -> n * 0.005
        n < 2016667 -> 3000.0 + (n - 600000) * 0.015
        else -> 24250.0 + (n - 2016667) * 0.06
    }

    fun mhzToNr(f: Double): Int = when {
        f < 3000.0 -> (f / 0.005).roundToInt()
        f < 24250.0 -> (600000 + (f - 3000.0) / 0.015).roundToInt()
        else -> (2016667 + (f - 24250.0) / 0.06).roundToInt()
    }

    /** NR 信道栅格步长（kHz），用于判断 ARFCN 是否落在合法栅格上。 */
    fun nrStepKhz(n: Int): Int = when {
        n < 600000 -> 5
        n < 2016667 -> 15
        else -> 60
    }

    // ---- LTE ----
    // DL: F = F_dl_low + 0.1 * (N - N_Offs-DL)
    fun lteToMhz(n: Int, band: LteBand): Double = band.dlLow + 0.1 * (n - band.earfcnLo)

    fun mhzToLte(f: Double, band: LteBand): Int = (band.earfcnLo + (f - band.dlLow) / 0.1).roundToInt()

    /**
     * 从 EARFCN 反推 LTE 频段。LTE 各频段的 EARFCN 区间互不重叠（B41 与 B38 分属
     * 39650+ 与 37750-38249），所以可直接命中，无需歧义消解。
     */
    fun lteBandOf(n: Int, table: List<LteBand>): LteBand? =
        table.firstOrNull { n in it.earfcnLo..it.earfcnHi }

    /**
     * 从 NR-ARFCN 反推 NR 频段。这里存在真实的重叠：n38 的 ARFCN 区间完全落在 n41
     * 之内，n78 落在 n77 之内。因此优先返回"最窄"的频段（部署更具体），并在无法区分
     * 时返回候选全集由上层结合 CellIdentityNr.getBands() 定夺。
     */
    fun nrBandsOf(n: Int, table: List<NrBand>): List<NrBand> =
        table.filter { n in it.arfcnLo..it.arfcnHi }.sortedBy { it.arfcnHi - it.arfcnLo }

    fun nrBandOf(n: Int, table: List<NrBand>): NrBand? = nrBandsOf(n, table).firstOrNull()

    /** 把一组 band 号编码成位图，bit(b-1)。用于 AT/QMI 的 band mask。 */
    fun bitmask(bands: Collection<Int>): ULong {
        var v = 0UL
        for (b in bands) if (b in 1..64) v = v or (1UL shl (b - 1))
        return v
    }

    fun maskHex(bands: Collection<Int>): String =
        java.lang.Long.toHexString(bitmask(bands).toLong())

    fun decodeMask(hex: String): List<Int> {
        val v = hex.removePrefix("0x").toULongOrNull(16) ?: return emptyList()
        return (1..64).filter { (v shr (it - 1)) and 1UL == 1UL }
    }

    /** 位图以 "1:3:8" 冒号分隔形式输出，Quectel QNWPREFCFG 用这个格式。 */
    fun colonList(bands: Collection<Int>): String =
        if (bands.isEmpty()) "0" else bands.sorted().joinToString(":")
}

/** 从 assets/carrier_bands.json 读出的完整射频表与运营商库。 */
class BandTables private constructor(
    val lte: List<LteBand>,
    val nr: List<NrBand>,
    val carriers: List<Carrier>,
    val genericNr: List<Int>,
    val genericLte: List<Int>,
    val version: String,
) {
    private val lteByBand = lte.associateBy { it.b }
    private val nrByBand = nr.associateBy { it.b }

    fun lteBand(b: Int): LteBand? = lteByBand[b]
    fun nrBand(b: Int): NrBand? = nrByBand[b]

    fun bandName(rat: String, b: Int): String = when (rat.uppercase()) {
        "NR" -> nrByBand[b]?.let { "n$b (${it.name}MHz)" } ?: "n$b"
        else -> lteByBand[b]?.let { "B$b (${it.name}MHz)" } ?: "B$b"
    }

    fun findByPlmn(mcc: String, mnc: String): Carrier? {
        val m = mnc.padStart(if (mnc.length <= 2) 2 else 3, '0')
        return carriers.firstOrNull { it.mcc == mcc && it.mnc.any { x -> x == m || x == mnc } }
    }

    /** 运营商名匹配失败（虚商、境外小运营商）时的兜底：用 SPN 做模糊匹配。 */
    fun findByName(spn: String?): Carrier? {
        if (spn.isNullOrBlank()) return null
        val s = spn.uppercase()
        return carriers.firstOrNull { c ->
            c.spn.any { it.uppercase().let { t -> s.contains(t) || t.contains(s) } }
        }
    }

    companion object {
        @Volatile private var inst: BandTables? = null

        fun get(ctx: android.content.Context): BandTables = inst ?: synchronized(this) {
            inst ?: load(ctx).also { inst = it }
        }

        private fun load(ctx: android.content.Context): BandTables {
            val raw = ctx.assets.open("carrier_bands.json").bufferedReader().use { it.readText() }
            val root = JSONObject(raw)

            val lte = buildList {
                val a = root.getJSONArray("lte")
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    add(
                        LteBand(
                            b = o.getInt("b"),
                            name = o.getString("name"),
                            duplex = o.getString("duplex"),
                            dlLow = o.getDouble("dl_low"),
                            earfcnLo = o.getInt("earfcn_lo"),
                            earfcnHi = o.getInt("earfcn_hi"),
                            maxBw = o.getInt("max_bw"),
                        )
                    )
                }
            }

            val nr = buildList {
                val a = root.getJSONArray("nr")
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    add(
                        NrBand(
                            b = o.getInt("b"),
                            name = o.getString("name"),
                            duplex = o.getString("duplex"),
                            fLow = o.getInt("f_low"),
                            fHigh = o.getInt("f_high"),
                            arfcnLo = o.getInt("nrarfcn_lo"),
                            arfcnHi = o.getInt("nrarfcn_hi"),
                            maxBw = o.getInt("max_bw"),
                        )
                    )
                }
            }

            val carriers = buildList {
                val a = root.getJSONArray("carriers")
                for (i in 0 until a.length()) {
                    val o = a.getJSONObject(i)
                    val mnc = buildList {
                        val m = o.getJSONArray("mnc")
                        for (j in 0 until m.length()) add(m.getString(j))
                    }
                    val spn = buildList {
                        val s = o.optJSONArray("spn") ?: return@buildList
                        for (j in 0 until s.length()) add(s.getString(j))
                    }
                    val rank = buildList {
                        val r = o.getJSONArray("rank")
                        for (j in 0 until r.length()) {
                            val x = r.getJSONObject(j)
                            add(
                                BandRank(
                                    rat = x.getString("rat"),
                                    band = x.getInt("band"),
                                    bw = x.getInt("bw"),
                                    score = x.getInt("score"),
                                    cov = x.getInt("cov"),
                                    role = x.getString("role"),
                                    note = x.getString("note"),
                                )
                            )
                        }
                    }
                    val hint = o.optJSONObject("hint") ?: JSONObject()
                    add(
                        Carrier(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            short = o.optString("short", o.getString("name")),
                            country = o.optString("country", ""),
                            mcc = o.getString("mcc"),
                            mnc = mnc,
                            spn = spn,
                            rank = rank,
                            fastest = hint.optString("fastest", ""),
                            balanced = hint.optString("balanced", ""),
                            coverage = hint.optString("coverage", ""),
                        )
                    )
                }
            }

            val g = root.optJSONObject("generic") ?: JSONObject()
            val genericNr = buildList {
                val a = g.optJSONArray("nr") ?: return@buildList
                for (i in 0 until a.length()) add(a.getInt(i))
            }
            val genericLte = buildList {
                val a = g.optJSONArray("lte") ?: return@buildList
                for (i in 0 until a.length()) add(a.getInt(i))
            }

            return BandTables(lte, nr, carriers, genericNr, genericLte, root.optString("version", "?"))
        }
    }
}
