import Foundation

// MARK: - 3GPP 频段元数据

struct LteBand: Decodable, Identifiable {
    let b: Int
    let name: String
    let duplex: String
    let dlLow: Double
    let earfcnLo: Int
    let earfcnHi: Int
    let maxBw: Int

    var id: Int { b }
    var label: String { "B\(b) · \(name)MHz" }
}

struct NrBand: Decodable, Identifiable {
    let b: Int
    let name: String
    let duplex: String
    let fLow: Int
    let fHigh: Int
    let arfcnLo: Int
    let arfcnHi: Int
    let maxBw: Int

    var id: Int { b }
    var label: String { "n\(b) · \(name)MHz" }
    var isMmWave: Bool { b >= 257 }
    var spanMhz: Int { max(0, fHigh - fLow) }
}

struct BandRank: Decodable, Identifiable {
    let rat: String
    let band: Int
    let bw: Int
    let score: Int
    let cov: Int
    let role: String
    let note: String

    var id: String { "\(rat)-\(band)" }
}

struct CarrierHint: Decodable {
    let fastest: String?
    let balanced: String?
    let coverage: String?
}

struct Carrier: Decodable, Identifiable {
    let id: String
    let name: String
    let short: String
    let country: String
    let mcc: String
    let mnc: [String]
    let spn: [String]?
    let rank: [BandRank]
    let hint: CarrierHint?

    var nrRanks: [BandRank] { rank.filter { $0.rat == "NR" }.sorted { $0.score > $1.score } }
    var lteRanks: [BandRank] { rank.filter { $0.rat == "LTE" }.sorted { $0.score > $1.score } }
}

private struct GenericTable: Decodable {
    let nr: [Int]
    let lte: [Int]
}

private struct Root: Decodable {
    let version: String
    let lte: [LteBand]
    let nr: [NrBand]
    let carriers: [Carrier]
    let generic: GenericTable
}

// MARK: - 数据仓库

final class BandTables {
    let lte: [LteBand]
    let nr: [NrBand]
    let carriers: [Carrier]
    let genericNr: [Int]
    let genericLte: [Int]
    let version: String

    private let lteByBand: [Int: LteBand]
    private let nrByBand: [Int: NrBand]

    static let shared = BandTables.load()

    private init(lte: [LteBand], nr: [NrBand], carriers: [Carrier],
                 genericNr: [Int], genericLte: [Int], version: String) {
        self.lte = lte
        self.nr = nr
        self.carriers = carriers
        self.genericNr = genericNr
        self.genericLte = genericLte
        self.version = version
        self.lteByBand = Dictionary(uniqueKeysWithValues: lte.map { ($0.b, $0) })
        self.nrByBand = Dictionary(uniqueKeysWithValues: nr.map { ($0.b, $0) })
    }

    func lteBand(_ b: Int) -> LteBand? { lteByBand[b] }
    func nrBand(_ b: Int) -> NrBand? { nrByBand[b] }

    func bandLabel(rat: String, band: Int) -> String {
        if rat.uppercased() == "NR" {
            if let n = nrByBand[band] { return "n\(band) · \(n.name)MHz" }
            return "n\(band)"
        }
        if let l = lteByBand[band] { return "B\(band) · \(l.name)MHz" }
        return "B\(band)"
    }

    func find(mcc: String, mnc: String) -> Carrier? {
        let padded = mnc.count <= 2 ? mnc.padding(toLength: 2, withPad: "0", startingAt: 0) : mnc
        return carriers.first { c in
            c.mcc == mcc && c.mnc.contains { $0 == padded || $0 == mnc }
        }
    }

    func findByName(_ spn: String?) -> Carrier? {
        guard let s = spn?.uppercased(), !s.isEmpty else { return nil }
        return carriers.first { c in
            (c.spn ?? []).contains { t in
                let u = t.uppercased()
                return s.contains(u) || u.contains(s)
            }
        }
    }

    private static func load() -> BandTables {
        guard let url = Bundle.main.url(forResource: "carrier_bands", withExtension: "json"),
              let data = try? Data(contentsOf: url) else {
            return BandTables(lte: [], nr: [], carriers: [], genericNr: [], genericLte: [], version: "missing")
        }
        let dec = JSONDecoder()
        dec.keyDecodingStrategy = .convertFromSnakeCase
        guard let root = try? dec.decode(Root.self, from: data) else {
            return BandTables(lte: [], nr: [], carriers: [], genericNr: [], genericLte: [], version: "decode-failed")
        }
        return BandTables(
            lte: root.lte, nr: root.nr, carriers: root.carriers,
            genericNr: root.generic.nr, genericLte: root.generic.lte, version: root.version
        )
    }
}
