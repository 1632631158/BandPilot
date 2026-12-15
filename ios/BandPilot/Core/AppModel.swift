import Foundation
import Combine
import CoreTelephony
import UIKit

/// iOS 侧能做到的"网络画像"：运营商、PLMN、当前无线制式。
///
/// 技术边界（这是平台事实，不是策略）：iOS 不向第三方 App 暴露
/// 基带的小区级数据（频段 / ARFCN / RSRP / SINR），也没有任何公开或
/// 可用私有接口能向基带下发"锁频段"指令 —— 频段选择发生在基带固件的
/// 协议栈里，AP 侧（哪怕越狱）没有下发通道。
/// 因此 iOS 端的频段结论由"静态部署先验 + Field Test 读数解码 +
/// 本机实测速率绑定"三者合成，这三条路径全部真实可用。
@MainActor
final class AppModel: ObservableObject {

    // 运营商
    @Published var carrierName: String = "—"
    @Published var mcc: String = "—"
    @Published var mnc: String = "—"
    @Published var radioTech: String = "—"
    @Published var matched: Carrier?

    // 设备
    let tables = BandTables.shared

    // 实测库
    @Published var measures: [Measure] = []
    @Published var lastSpeed: SpeedResult?
    @Published var running = false
    @Published var logLines: [String] = []

    private let netInfo = CTTelephonyNetworkInfo()

    init() {
        measures = MeasureStore.load()
        refreshCarrier()
    }

    func log(_ s: String) {
        let f = DateFormatter()
        f.dateFormat = "HH:mm:ss"
        logLines.append("[\(f.string(from: Date()))] \(s)")
        if logLines.count > 200 { logLines.removeFirst(60) }
    }

    // MARK: 运营商识别

    func refreshCarrier() {
        let providers = netInfo.serviceSubscriberCellularProviders ?? [:]
        // 优先取有 MCC/MNC 的那张卡
        let carrier = providers.values.first {
            ($0.mobileCountryCode?.isEmpty == false) && ($0.mobileNetworkCode?.isEmpty == false)
        } ?? providers.values.first

        if let c = carrier {
            carrierName = c.carrierName ?? "—"
            mcc = c.mobileCountryCode ?? "—"
            mnc = c.mobileNetworkCode ?? "—"
        } else {
            carrierName = "—"
            mcc = "—"
            mnc = "—"
        }

        if mcc != "—", mnc != "—" {
            matched = tables.find(mcc: mcc, mnc: mnc)
        }
        if matched == nil {
            matched = tables.findByName(carrierName)
        }

        let techDict = netInfo.serviceCurrentRadioAccessTechnology ?? [:]
        radioTech = Self.techLabel(techDict.values.first)

        log("识别：\(carrierName) (\(mcc)/\(mnc)) · \(radioTech) · 匹配=\(matched?.name ?? "未收录")")
    }

    static func techLabel(_ t: String?) -> String {
        guard let t else { return "无服务" }
        switch t {
        case CTRadioAccessTechnologyNR, CTRadioAccessTechnologyNRNSA: return "5G NR"
        case CTRadioAccessTechnologyLTE: return "LTE"
        case CTRadioAccessTechnologyWCDMA: return "WCDMA"
        case CTRadioAccessTechnologyHSDPA, CTRadioAccessTechnologyHSUPA: return "HSPA"
        case CTRadioAccessTechnologyEdge, CTRadioAccessTechnologyGPRS: return "GSM"
        case CTRadioAccessTechnologyCDMAEVDORev0, CTRadioAccessTechnologyCDMAEVDORevA,
             CTRadioAccessTechnologyCDMAEVDORevB, CTRadioAccessTechnologyeHRPD: return "CDMA"
        default: return t
        }
    }

    // MARK: 推荐

    func recommendations(preferSpeed: Bool) -> [Recommendation] {
        let ranks: [BandRank]
        if let c = matched, !c.rank.isEmpty {
            ranks = c.rank
        } else {
            ranks = genericRanks()
        }
        return ranks.map { r in
            var s = preferSpeed
                ? Double(r.score) * 0.75 + Double(r.cov) * 0.25
                : Double(r.score) * 0.30 + Double(r.cov) * 0.70
            if let m = bestMeasure(rat: r.rat, band: r.band) {
                let norm = min(100.0, m.downMbps * 100.0 / 500.0)
                s = s * 0.5 + norm * 0.5
            }
            return Recommendation(
                rank: r,
                finalScore: s,
                measuredMbps: bestMeasure(rat: r.rat, band: r.band)?.downMbps,
                label: tables.bandLabel(rat: r.rat, band: r.band)
            )
        }.sorted { $0.finalScore > $1.finalScore }
    }

    private func genericRanks() -> [BandRank] {
        let nr = tables.genericNr.compactMap { b -> BandRank? in
            guard let nb = tables.nrBand(b) else { return nil }
            let bw = nb.isMmWave ? 400 : min(nb.maxBw, 100)
            let score = min(100, max(0, Int(40.0 + Double(bw) * 0.55)))
            return BandRank(rat: "NR", band: b, bw: bw, score: score,
                            cov: covOf(nb.fLow), role: roleOf(cov: covOf(nb.fLow), score: score),
                            note: "通用先验（该运营商未收录精确部署）")
        }
        let lte = tables.genericLte.compactMap { b -> BandRank? in
            guard let lb = tables.lteBand(b) else { return nil }
            let score = min(100, max(0, Int(30.0 + Double(lb.maxBw) * 1.4)))
            return BandRank(rat: "LTE", band: b, bw: lb.maxBw, score: score,
                            cov: covOf(Int(lb.dlLow)), role: roleOf(cov: covOf(Int(lb.dlLow)), score: score),
                            note: "通用先验（该运营商未收录精确部署）")
        }
        return nr + lte
    }

    private func covOf(_ f: Int) -> Int {
        switch f {
        case ...900: return 92
        case ...1500: return 84
        case ...2100: return 72
        case ...2700: return 55
        case ...4200: return 45
        case ...6000: return 30
        default: return 8
        }
    }

    private func roleOf(cov: Int, score: Int) -> String {
        if cov >= 88 { return "覆盖层" }
        if score >= 88 { return "峰值层" }
        if score >= 70 { return "容量层" }
        return "补充层"
    }

    func bestMeasure(rat: String, band: Int) -> Measure? {
        measures.filter { $0.rat == rat && $0.band == band }.max { $0.downMbps < $1.downMbps }
    }

    // MARK: 测速

    func runSpeedTest(boundRat: String, boundBand: Int) async {
        running = true
        log("开始测速，绑定 \(tables.bandLabel(rat: boundRat, band: boundBand))")
        let r = await SpeedRunner.run { msg in
            Task { @MainActor in self.log(msg) }
        }
        lastSpeed = r
        running = false
        if r.ok {
            let m = Measure(id: UUID(), ts: Date(),
                            carrierId: matched?.id ?? "unknown",
                            carrierName: matched?.name ?? carrierName,
                            rat: boundRat, band: boundBand,
                            downMbps: r.downMbps, upMbps: r.upMbps,
                            latencyMs: r.latencyMs, jitterMs: r.jitterMs)
            measures.append(m)
            MeasureStore.save(measures)
            log(String(format: "完成：%.1f↓ / %.1f↑ Mbps，%dms", r.downMbps, r.upMbps ?? 0, Int(r.latencyMs)))
        } else {
            log("测速失败：\(r.err ?? "unknown")")
        }
    }

    func deleteMeasure(_ id: UUID) {
        measures.removeAll { $0.id == id }
        MeasureStore.save(measures)
    }

    func reportText() -> String {
        var s = "BandPilot 频段实测报告\n"
        s += "运营商：\(matched?.name ?? carrierName)  PLMN \(mcc)/\(mnc)  制式 \(radioTech)\n"
        s += "设备：\(UIDevice.current.model) iOS \(UIDevice.current.systemVersion)\n"
        s += "数据版本：\(tables.version)\n"
        s += String(repeating: "—", count: 28) + "\n"
        if measures.isEmpty {
            s += "（暂无实测记录）\n"
        }
        for m in measures.sorted(by: { $0.ts > $1.ts }) {
            let band = tables.bandLabel(rat: m.rat, band: m.band)
            s += String(format: "%@  %@  %.1f Mbps  %dms  %@\n",
                        Self.df.string(from: m.ts), band, m.downMbps, Int(m.latencyMs), m.carrierName)
        }
        return s
    }

    static let df: DateFormatter = {
        let d = DateFormatter()
        d.dateFormat = "MM-dd HH:mm"
        return d
    }()
}

struct Recommendation: Identifiable {
    let rank: BandRank
    let finalScore: Double
    let measuredMbps: Double?
    let label: String
    var id: String { rank.id }
}

// MARK: - 实测记录

struct Measure: Codable, Identifiable {
    let id: UUID
    let ts: Date
    let carrierId: String
    let carrierName: String
    let rat: String
    let band: Int
    let downMbps: Double
    let upMbps: Double?
    let latencyMs: Double
    let jitterMs: Double
}

enum MeasureStore {
    private static let key = "bandpilot.measures.v1"

    static func load() -> [Measure] {
        guard let data = UserDefaults.standard.data(forKey: key) else { return [] }
        let dec = JSONDecoder()
        dec.dateDecodingStrategy = .iso8601
        return (try? dec.decode([Measure].self, from: data)) ?? []
    }

    static func save(_ list: [Measure]) {
        let enc = JSONEncoder()
        enc.dateEncodingStrategy = .iso8601
        if let data = try? enc.encode(list) {
            UserDefaults.standard.set(data, forKey: key)
        }
    }
}
