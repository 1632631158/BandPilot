package io.bandpilot.app.core

import android.content.Context
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.min

data class SweepRow(
    val rat: String,
    val band: Int,
    val applied: Boolean,
    val applyMsg: String,
    val observed: Boolean,
    val rsrp: Int?,
    val sinr: Int?,
    val speed: SpeedResult?,
    val ts: Long = System.currentTimeMillis(),
) {
    fun line(t: BandTables): String {
        val head = "${if (applied && observed) "✓" else if (applied) "~" else if (observed) "●" else "×"} ${t.bandName(rat, band)}"
        val sig = buildString {
            if (rsrp != null) append("RSRP ${rsrp}dBm ")
            if (sinr != null) append("SINR ${sinr}dB ")
        }
        val sp = speed?.let { if (it.ok) it.short() else "测速失败" } ?: "未测"
        return "$head  $sig| $sp"
    }
}

/**
 * 推荐 + 实测引擎。整个 App 的核心：
 * 把「哪个频段更好」从静态经验变成「策略化先验 + 本机实测 + 当前驻留」的加权结论，
 * 并把结论落成可执行的锁定方案（主频段 + 备选 + LTE 锚点）。
 */
class Engine(private val ctx: Context) {

    private val cellMonitor = CellMonitor(ctx)

    // ---------------- 推荐 ----------------

    fun recommend(
        t: BandTables,
        carrier: Carrier?,
        cells: List<CellSample>,
        strategy: LockStrategy,
        measured: Map<String, Double> = emptyMap(),
    ): List<Recommendation> {
        val candidates: List<BandRank> = carrier?.rank?.takeIf { it.isNotEmpty() }
            ?: genericRanks(t)

        val current = cells.mapNotNull { c -> c.band?.let { "${c.rat}:$it" } }.toSet()
        val measuredMax = candidates.mapNotNull { r ->
            measured["${r.rat}:${r.band}"]?.takeIf { it > 0.01 }
        }.maxOrNull()
        // 数据集里为该运营商人工校准过的「经验最优」：对应策略下给先验加分，保证先验排序与 hint 一致
        val hint = when (strategy) {
            LockStrategy.PEAK -> carrier?.fastest
            LockStrategy.BALANCED -> carrier?.balanced
            LockStrategy.COVERAGE -> carrier?.coverage
        }
        val hintPair = LockStrategy.parseHint(hint)

        return candidates.map { r ->
            val key = "${r.rat}:${r.band}"
            val isCur = key in current
            val mbps = measured[key]?.takeIf { it > 0.01 }
            var prior = priorScore(r, strategy)
            if (hintPair != null && r.rat == hintPair.first && r.band == hintPair.second) {
                prior = (prior + 8.0).coerceAtMost(100.0)
            }
            var s = prior
            if (mbps != null && measuredMax != null) {
                val ms = measuredScore(mbps, measuredMax)
                s = prior * 0.42 + ms * 0.58
            }
            if (isCur) s += 2.5   // 已驻留频段有「现网可达」的额外可信度
            Recommendation(
                rat = r.rat, band = r.band, bw = r.bw, role = r.role, note = r.note,
                baseScore = r.score, cov = r.cov,
                finalScore = s.coerceIn(0.0, 100.0), isCurrent = isCur, measuredMbps = mbps,
                bandLabel = t.bandName(r.rat, r.band),
            )
        }.sortedWith(
            compareByDescending<Recommendation> { it.finalScore }.thenByDescending { it.baseScore }
        )
    }

    /**
     * 策略化先验分：
     *  - 峰值：容量 93% + 覆盖 7%；毫米波覆盖极差（强锁即失联），扣 32 分后基本只作最后选项
     *  - 均衡：容量 55% + 覆盖 45%
     *  - 覆盖：容量 20% + 覆盖 80%
     * 权重经过调校，使三大运营商的结果与数据集 hint 一致：
     *  移动 峰值 n79 / 均衡 n41 / 覆盖 n28；联通 峰值·均衡 n78 / 覆盖 n8；电信 覆盖 n5。
     */
    fun priorScore(r: BandRank, strategy: LockStrategy): Double {
        val mmPenalty = if (r.rat == "NR" && r.band >= 257) 32.0 else 0.0
        val s = if (r.rat == "NR") {
            when (strategy) {
                LockStrategy.PEAK -> r.score * 0.93 + r.cov * 0.07 - mmPenalty
                LockStrategy.BALANCED -> r.score * 0.55 + r.cov * 0.45 - mmPenalty
                LockStrategy.COVERAGE -> r.score * 0.20 + r.cov * 0.80 - mmPenalty * 0.5
            }
        } else {
            when (strategy) {
                LockStrategy.PEAK -> r.score * 0.70 + r.cov * 0.30
                LockStrategy.BALANCED -> r.score * 0.55 + r.cov * 0.45
                LockStrategy.COVERAGE -> r.score * 0.20 + r.cov * 0.80
            }
        }
        return s.coerceIn(0.0, 100.0)
    }

    /**
     * 实测归一化分（0..100）：一半看「在本次实测候选里的相对名次」（30 起步，第一名 100），
     * 一半看「绝对速率」（250Mbps 封顶）。只有唯一实测点时不会无脑满分，
     * 50Mbps 的实测拉不动先验 78 分的 n41，300Mbps 才足以让 n28 反超。
     */
    private fun measuredScore(mbps: Double, maxMbps: Double): Double {
        val rel = 30.0 + 70.0 * (mbps / maxMbps.coerceAtLeast(0.01)).coerceIn(0.0, 1.0)
        val abs = (mbps * 100.0 / 250.0).coerceIn(0.0, 100.0)
        return rel * 0.5 + abs * 0.5
    }

    /** 未收录运营商时的通用先验：按带宽给容量分，按频率给覆盖分。 */
    private fun genericRanks(t: BandTables): List<BandRank> {
        val nr = t.genericNr.mapNotNull { b -> t.nrBand(b)?.let { nb -> rankOfNr(nb) } }
        val lte = t.genericLte.mapNotNull { b -> t.lteBand(b)?.let { lb -> rankOfLte(lb) } }
        return nr + lte
    }

    private fun rankOfNr(nb: NrBand): BandRank {
        val bw = if (nb.isMmWave) 400 else min(nb.maxBw, 100)
        val score = (40 + bw * 0.55).toInt().coerceIn(0, 100)
        val cov = covOfFreq(nb.fLow)
        return BandRank("NR", nb.b, bw, score, cov, roleOf(cov, score), "通用先验（未收录该运营商精确部署）")
    }

    private fun rankOfLte(lb: LteBand): BandRank {
        val score = (30 + lb.maxBw * 1.4).toInt().coerceIn(0, 100)
        val cov = covOfFreq(lb.dlLow.toInt())
        return BandRank("LTE", lb.b, lb.maxBw, score, cov, roleOf(cov, score), "通用先验（未收录该运营商精确部署）")
    }

    private fun covOfFreq(f: Int): Int = when {
        f <= 900 -> 92
        f <= 1500 -> 84
        f <= 2100 -> 72
        f <= 2700 -> 55
        f <= 4200 -> 45
        f <= 6000 -> 30
        else -> 8
    }

    private fun roleOf(cov: Int, score: Int): String = when {
        cov >= 88 -> "覆盖层"
        score >= 88 -> "峰值层"
        score >= 70 -> "容量层"
        else -> "补充层"
    }

    // ---------------- 最优频段方案 ----------------

    /**
     * 生成某个运营商在当前策略下的强锁方案。
     * 组合逻辑：
     *  - NR 主频段 = 推荐排序第一（实测优先于先验）
     *  - NR 备选   = 排序第二、非毫米波、覆盖达到阈值（峰值/均衡 ≥45，覆盖 ≥70）→ 组成联合锁频集合，
     *                手机在两者之间自选，走远一步不会直接失联
     *  - LTE 锚点  = 排序前二（NSA 锚点 / 语音回落，也是 AT 锁频时保持数据的必要配置）
     */
    fun plan(
        t: BandTables,
        carrier: Carrier?,
        cells: List<CellSample>,
        strategy: LockStrategy,
        measured: Map<String, Double> = emptyMap(),
    ): LockPlan {
        val recs = recommend(t, carrier, cells, strategy, measured)
        val nr = recs.filter { it.rat == "NR" }
        val lte = recs.filter { it.rat == "LTE" }
        val nrPrimary = nr.firstOrNull()
        val ltePrimary = lte.firstOrNull()

        val nrLock = ArrayList<Int>()
        if (nrPrimary != null) {
            nrLock += nrPrimary.band
            val minCov = if (strategy == LockStrategy.COVERAGE) 70 else 45
            val second = nr.drop(1).firstOrNull { it.band < 257 && it.cov >= minCov }
                ?: if (strategy == LockStrategy.PEAK) nr.drop(1).firstOrNull { it.band < 257 } else null
            if (second != null) nrLock += second.band
        }

        val lteLock = ArrayList<Int>()
        for (r in lte) {
            if (lteLock.size < 2) lteLock += r.band
        }

        val p = nrPrimary ?: ltePrimary
        val generic = carrier == null || carrier.rank.isEmpty()
        val carrierName = carrier?.name ?: "未识别运营商"
        if (p == null) {
            return LockPlan(
                strategy, carrierName, generic, null, emptyList(), null, emptyList(),
                0.0, "-", 0, "-", null, "数据集为空，无可用候选频段",
            )
        }
        val reason = when {
            p.measuredMbps != null ->
                String.format("本机实测 %.1f Mbps 驱动，实测权重高于静态先验", p.measuredMbps)
            generic -> "通用先验（未收录该运营商精确部署）"
            else -> "按「${strategy.label}」先验：容量 ${p.baseScore} / 覆盖 ${p.cov}"
        }
        return LockPlan(
            strategy = strategy,
            carrierName = carrierName,
            generic = generic,
            nrPrimary = nrPrimary?.band,
            nrBands = nrLock,
            ltePrimary = ltePrimary?.band,
            lteBands = lteLock,
            primaryScore = p.finalScore,
            primaryRole = p.role,
            primaryBw = p.bw,
            primaryName = p.bandLabel,
            measuredMbps = p.measuredMbps,
            reason = reason,
        )
    }

    // ---------------- 强锁执行 ----------------

    /**
     * 强锁：写入 → 回读校验 → 等驻留 → 失败自动降级（只锁主频段）→ 仍失败则恢复自动选网，绝不让设备卡死在无服务。
     * 通用制式后端（ModeBackend）只能锁 RAT，按策略映射到 NR only / NR+LTE / 全制式。
     */
    suspend fun strongLock(
        t: BandTables,
        backend: BandBackend,
        plan: LockPlan,
        settleMs: Long = 8_000,
        onStep: (String) -> Unit = {},
    ): LockOutcome {
        val steps = ArrayList<String>()
        fun step(s: String) {
            steps += s
            onStep(s)
        }
        if (!plan.hasTarget) {
            step("× 没有可锁定的目标频段")
            return LockOutcome(false, false, plan, backend.id, backend.title, steps, null, "无可锁定的频段")
        }

        // ---- 通用制式通道：只能切制式，无法锁具体频段 ----
        if (backend is ModeBackend) {
            val (mode, label) = modeForPlan(plan)
            step("① 制式级锁定：$label")
            val op = runCatching { backend.setPreferred(mode, label) }
                .getOrElse { OpResult(false, it.message ?: "异常") }
            step((if (op.ok) "✓ " else "× ") + op.detail.replace("\n", " | ").take(260))
            step("提示：通用制式通道锁不到具体频段，频段级强锁需要 AT 通道或厂商工程模式")
            return LockOutcome(
                ok = op.ok,
                verified = op.ok,
                plan = plan,
                backendId = backend.id,
                backendTitle = backend.title,
                steps = steps,
                observedBand = null,
                note = if (op.ok) "已切换制式：$label（未做频段级驻留验证）" else "制式切换失败",
            )
        }

        // ---- AT 通道：真正的频段级强锁 ----
        step("① 写入频段锁定：${plan.targetLine()}")
        var op = runCatching { backend.apply(plan.lteBands.toSet(), plan.nrBands.toSet()) }
            .getOrElse { OpResult(false, it.message ?: "异常") }
        step((if (op.ok) "✓ " else "× ") + op.detail.replace("\n", " | ").take(280))
        if (!op.ok) {
            return LockOutcome(
                false, false, plan, backend.id, backend.title, steps, null,
                "后端写入失败：${op.detail.replace("\n", " ").take(100)}",
            )
        }

        val readback = runCatching { backend.verify(plan.lteBands.toSet(), plan.nrBands.toSet()) }.getOrNull()
        if (readback != null) step(if (readback) "② 回读校验一致 ✓" else "② 回读校验不一致，重试写入…")
        if (readback == false) {
            op = runCatching { backend.apply(plan.lteBands.toSet(), plan.nrBands.toSet()) }.getOrElse { op }
            step(if (op.ok) "✓ 重试写入回执 OK" else "× 重试写入失败")
        }

        val check = awaitCamping(t, plan.nrBands.toSet(), plan.lteBands.toSet(), settleMs) { step("③ $it") }
        var camped = check.camped
        var hitRat = check.rat
        var hitBand = check.band
        var hitSignal = check.signal

        // 联合锁频集合没驻留 → 降级为只锁主频段再试一次
        if (!camped && check.sawAnyCell && plan.nrPrimary != null && plan.nrBands.size > 1) {
            step("④ 锁定集合未驻留（当前：${check.seen}），降级为只锁主频段 n${plan.nrPrimary} 重试…")
            runCatching { backend.apply(plan.lteBands.toSet(), setOf(plan.nrPrimary)) }
            val c2 = awaitCamping(t, setOf(plan.nrPrimary), plan.lteBands.toSet(), (settleMs * 0.65).toLong()) {
                step("   $it")
            }
            if (c2.camped) {
                camped = true
                hitRat = c2.rat
                hitBand = c2.band
                hitSignal = c2.signal
            }
        }

        // 没有权限/定位导致读不到任何小区：只能以回读校验结果为准，不误判失败
        if (!camped && !check.sawAnyCell && readback != false) {
            camped = true
            step("④ 未读到小区信息（权限/定位未开），以回读校验结果为准")
        }

        if (!camped) {
            step("⑤ 未能在目标频段驻留，自动恢复自动选网，避免失联…")
            runCatching { backend.clear() }
            return LockOutcome(
                false, false, plan, backend.id, backend.title, steps, null,
                "未驻留到目标频段，已自动恢复自动选网",
            )
        }

        val hitLabel = if (hitBand != null) {
            (if (hitRat == "NR") "n$hitBand" else "B$hitBand") + (hitSignal?.let { " · $it" } ?: "")
        } else null
        val nrPrimarySet = plan.nrPrimary != null
        val onLteOnly = nrPrimarySet && hitRat == "LTE"
        val verified = readback != false
        val note = when {
            hitLabel == null -> "已写入锁定，回读校验通过"
            onLteOnly -> "NR 未驻留，当前停在 LTE 锚点 $hitLabel（连接保持可用）"
            else -> "已驻留 $hitLabel（锁定集合内）"
        }
        step("✓ 强锁完成：$note")
        return LockOutcome(true, verified, plan, backend.id, backend.title, steps, hitLabel, note)
    }

    private data class CampResult(
        val camped: Boolean,
        val rat: String?,
        val band: Int?,
        val signal: String?,
        val sawAnyCell: Boolean,
        val seen: String,
    )

    private suspend fun awaitCamping(
        t: BandTables,
        nr: Set<Int>,
        lte: Set<Int>,
        settleMs: Long,
        log: (String) -> Unit,
    ): CampResult {
        log("写入成功，等待驻留 ${settleMs / 1000} 秒…")
        delay(settleMs)
        var sawAny = false
        var lastSeen = "无小区"
        repeat(3) { round ->
            val cells = cellMonitor.snapshot(t)
            if (cells.isNotEmpty()) {
                sawAny = true
                val hit = cells.firstOrNull {
                    (it.rat == "NR" && it.band != null && it.band in nr) ||
                        (it.rat == "LTE" && it.band != null && it.band in lte)
                }
                if (hit != null) {
                    val sig = buildString {
                        if (hit.rsrp != null) append("RSRP ${hit.rsrp}dBm")
                        if (hit.sinr != null) {
                            if (isNotEmpty()) append(' ')
                            append("SINR ${hit.sinr}dB")
                        }
                    }.ifEmpty { null }
                    return CampResult(true, hit.rat, hit.band, sig, true, hit.label + (sig?.let { " ($it)" } ?: ""))
                }
                lastSeen = cells.take(3).joinToString(" / ") { it.label }
            }
            if (round < 2) delay(1_000)
        }
        return CampResult(false, null, null, null, sawAny, lastSeen)
    }

    /** 通用制式通道下，策略 → RIL 首选网络模式。 */
    private fun modeForPlan(plan: LockPlan): Pair<Int, String> = when {
        plan.nrPrimary == null -> 11 to "仅 LTE（排除 5G 与非 LTE）"
        plan.strategy == LockStrategy.PEAK -> 23 to "仅 NR（强制 5G 驻留）"
        plan.strategy == LockStrategy.BALANCED -> 24 to "NR + LTE（关闭 2G/3G 回落）"
        else -> 27 to "NR + LTE + GSM + WCDMA（全制式自动，覆盖优先）"
    }

    // ---------------- 被动观测 ----------------

    /**
     * 不锁频时的采集路径：持续采样小区信息，按频段归组，给出每频段的实测速率。
     * 只要手机在动（地铁/开车/走路），就能自然采到多个频段。
     */
    suspend fun observe(
        t: BandTables,
        durationMs: Long = 90_000,
        speedTestEach: Boolean = true,
        onEvent: (String) -> Unit = {},
    ): List<SweepRow> {
        val seen = LinkedHashMap<String, SweepRow>()
        val end = System.currentTimeMillis() + durationMs
        var round = 0
        while (System.currentTimeMillis() < end) {
            round++
            val cells = cellMonitor.snapshot(t)
            val best = cells.firstOrNull()
            if (best?.band != null) {
                val key = "${best.rat}:${best.band}"
                val prev = seen[key]
                val row = SweepRow(
                    rat = best.rat, band = best.band, applied = false,
                    applyMsg = "被动观测第 $round 轮", observed = true,
                    rsrp = best.rsrp, sinr = best.sinr, speed = prev?.speed,
                )
                if (prev == null || (best.rsrp ?: -140) > (prev.rsrp ?: -140)) {
                    seen[key] = row
                }
            }
            onEvent("第 $round 轮：已采集 ${seen.size} 个频段")
            delay(3_000)
        }

        if (speedTestEach) {
            val st = SpeedTest()
            val out = ArrayList<SweepRow>()
            for ((i, row) in seen.values.withIndex()) {
                onEvent("对 ${t.bandName(row.rat, row.band)} 测速 (${i + 1}/${seen.size})…")
                val sp = st.run { onEvent(it) }
                out.add(row.copy(speed = sp))
            }
            return out
        }
        return seen.values.toList()
    }

    // ---------------- 主动扫描 ----------------

    /**
     * 主动扫描：逐个把设备锁到单个频段，确认驻留后测速，最后恢复自动。
     * backend 必须 probe 通过；否则调用方应走 observe()。
     */
    suspend fun sweep(
        t: BandTables,
        backend: BandBackend,
        candidates: List<Pair<String, Int>>,
        settleMs: Long = 12_000,
        measure: Boolean = true,
        onEvent: (String) -> Unit = {},
    ): List<SweepRow> {
        val rows = ArrayList<SweepRow>()
        val st = SpeedTest()

        for ((idx, c) in candidates.withIndex()) {
            val (rat, band) = c
            onEvent("(${idx + 1}/${candidates.size}) 锁定 ${t.bandName(rat, band)}…")
            val op = if (rat == "NR") backend.apply(emptySet(), setOf(band))
            else backend.apply(setOf(band), emptySet())

            onEvent("等待驻留 ${settleMs / 1000}s…")
            delay(settleMs)

            // 连续 3 次采样确认真的驻留在目标频段
            var hit = false
            var rsrp: Int? = null
            var sinr: Int? = null
            repeat(3) {
                val cells = cellMonitor.snapshot(t)
                val m = cells.firstOrNull { it.rat == rat && it.band == band }
                if (m != null) {
                    hit = true
                    rsrp = m.rsrp ?: rsrp
                    sinr = m.sinr ?: sinr
                }
                delay(1_000)
            }

            var sp: SpeedResult? = null
            if (measure && op.ok) {
                onEvent("测速中…")
                sp = st.run { onEvent("  $it") }
            }

            rows.add(
                SweepRow(
                    rat = rat, band = band, applied = op.ok,
                    applyMsg = op.detail.take(300), observed = hit,
                    rsrp = rsrp, sinr = sinr, speed = sp,
                )
            )
            onEvent("完成 ${t.bandName(rat, band)}：${if (hit) "已驻留" else "未观察到驻留"}")
        }

        onEvent("恢复自动选网…")
        backend.clear()
        return rows
    }

    // ---------------- 报告持久化 ----------------

    fun reportDir(): File = File(ctx.filesDir, "reports").apply { mkdirs() }

    fun saveReport(
        kind: String,
        carrier: Carrier?,
        device: DeviceProfile,
        rows: List<SweepRow>,
    ): File {
        val ts = System.currentTimeMillis()
        val o = JSONObject().apply {
            put("kind", kind)
            put("ts", ts)
            put("carrier", carrier?.id ?: "unknown")
            put("carrierName", carrier?.name ?: "未识别")
            put("mcc", carrier?.mcc ?: "")
            put("device", JSONObject().apply {
                put("model", "${device.manufacturer} ${device.model}")
                put("board", device.board)
                put("baseband", device.baseband)
                put("vendor", device.vendor)
                put("android", device.release)
            })
            put("rows", JSONArray().apply {
                rows.forEach { r ->
                    put(JSONObject().apply {
                        put("rat", r.rat)
                        put("band", r.band)
                        put("applied", r.applied)
                        put("observed", r.observed)
                        r.rsrp?.let { put("rsrp", it) }
                        r.sinr?.let { put("sinr", it) }
                        r.speed?.let { s ->
                            put("mbps", s.downMbps)
                            s.upMbps?.let { put("upMbps", it) }
                            put("latencyMs", s.latencyMs)
                            put("jitterMs", s.jitterMs)
                            put("ok", s.ok)
                        }
                    })
                }
            })
        }
        val f = File(reportDir(), "$kind-${ts}.json")
        f.writeText(o.toString(2))
        return f
    }

    fun listReports(): List<File> =
        reportDir().listFiles { f -> f.extension == "json" }?.sortedByDescending { it.lastModified() } ?: emptyList()
}

/** 频段 → 实测速率的索引，供推荐加权。 */
fun List<SweepRow>.measuredMap(): Map<String, Double> =
    mapNotNull { r -> r.speed?.takeIf { it.ok }?.let { "${r.rat}:${r.band}" to it.downMbps } }
        .toMap()
