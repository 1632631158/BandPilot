import Foundation

/// ARFCN / EARFCN ↔ 绝对频率换算。
/// 公式出自 3GPP TS 38.104 §5.4.2.1（NR）与 TS 36.104 §5.7.3（LTE）。
enum Arfcn {

    // MARK: NR
    //   0 .. 3000 MHz     F = N × 5 kHz
    //   3000 .. 24250 MHz F = 3000 + (N − 600000) × 15 kHz
    //   24250 .. 100000   F = 24250 + (N − 2016667) × 60 kHz
    static func nrToMhz(_ n: Int) -> Double {
        if n < 600_000 { return Double(n) * 0.005 }
        if n < 2_016_667 { return 3000.0 + Double(n - 600_000) * 0.015 }
        return 24250.0 + Double(n - 2_016_667) * 0.06
    }

    static func mhzToNr(_ f: Double) -> Int {
        if f < 3000.0 { return Int((f / 0.005).rounded()) }
        if f < 24250.0 { return Int((600_000 + (f - 3000.0) / 0.015).rounded()) }
        return Int((2_016_667 + (f - 24250.0) / 0.06).rounded())
    }

    static func nrStepKhz(_ n: Int) -> Int {
        if n < 600_000 { return 5 }
        if n < 2_016_667 { return 15 }
        return 60
    }

    // MARK: LTE
    static func lteToMhz(_ n: Int, band: LteBand) -> Double {
        band.dlLow + 0.1 * Double(n - band.earfcnLo)
    }

    static func mhzToLte(_ f: Double, band: LteBand) -> Int {
        band.earfcnLo + Int(((f - band.dlLow) / 0.1).rounded())
    }

    static func lteBandOf(_ n: Int, table: [LteBand]) -> LteBand? {
        table.first { n >= $0.earfcnLo && n <= $0.earfcnHi }
    }

    /// NR 频段区间存在真实重叠（n38 ⊂ n41，n78 ⊂ n77），按"最窄区间优先"返回。
    static func nrBandsOf(_ n: Int, table: [NrBand]) -> [NrBand] {
        table.filter { n >= $0.arfcnLo && n <= $0.arfcnHi }
            .sorted { ($0.arfcnHi - $0.arfcnLo) < ($1.arfcnHi - $1.arfcnLo) }
    }

    static func nrBandOf(_ n: Int, table: [NrBand]) -> NrBand? {
        nrBandsOf(n, table: table).first
    }

    // MARK: 输入解析

    struct Decoded {
        let rat: String
        let band: Int
        let mhz: Double
        let bwHint: Int
        let note: String
    }

    /// 解析用户从 Field Test 抄下来的 ARFCN / EARFCN。
    /// 同一个数字在 LTE 与 NR 下含义不同，所以两种解释都给出。
    static func decode(_ input: String, tables: BandTables) -> [Decoded] {
        let cleaned = input
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: ",", with: "")
            .replacingOccurrences(of: " ", with: "")
        let lower = cleaned.lowercased()

        // 直接输入频段号：n78 / nr78 / b3 / lte3
        if lower.hasPrefix("n"), let b = Int(lower.dropFirst()) {
            if let nb = tables.nrBand(b) {
                return [Decoded(rat: "NR", band: b, mhz: Double(nb.fLow), bwHint: nb.maxBw,
                                note: "NR 频段 n\(b)，\(nb.fLow)–\(nb.fHigh) MHz，最大 \(nb.maxBw)MHz")]
            }
        }
        if lower.hasPrefix("b"), let b = Int(lower.dropFirst()) {
            if let lb = tables.lteBand(b) {
                return [Decoded(rat: "LTE", band: b, mhz: lb.dlLow, bwHint: lb.maxBw,
                                note: "LTE 频段 B\(b)，下行起点 \(lb.dlLow) MHz，最大 \(lb.maxBw)MHz")]
            }
        }

        guard let n = Int(cleaned), n > 0 else { return [] }
        var out: [Decoded] = []

        if let lb = lteBandOf(n, table: tables.lte) {
            let f = lteToMhz(n, band: lb)
            out.append(Decoded(rat: "LTE", band: lb.b, mhz: f, bwHint: lb.maxBw,
                               note: "LTE EARFCN \(n) → \(lb.name)MHz 段，下行中心 \(String(format: "%.1f", f)) MHz"))
        }
        let nrCands = nrBandsOf(n, table: tables.nr)
        if let nb = nrCands.first {
            let f = nrToMhz(n)
            let extra = nrCands.count > 1
                ? "（区间重叠，候选：\(nrCands.map { "n\($0.b)" }.joined(separator: "/"))）"
                : ""
            out.append(Decoded(rat: "NR", band: nb.b, mhz: f, bwHint: nb.maxBw,
                               note: "NR-ARFCN \(n) → \(String(format: "%.2f", f)) MHz\(extra)"))
        }
        if out.isEmpty {
            let f = nrToMhz(n)
            out.append(Decoded(rat: "NR", band: 0, mhz: f, bwHint: 0,
                               note: "未命中任何已知频段区间；按 NR 公式该值对应 \(String(format: "%.2f", f)) MHz"))
        }
        return out
    }
}
