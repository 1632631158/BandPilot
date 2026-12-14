import Foundation

struct SpeedResult {
    var downMbps: Double = 0
    var upMbps: Double?
    var latencyMs: Double = 0
    var jitterMs: Double = 0
    var bytes: Int64 = 0
    var ok: Bool = false
    var err: String?

    func short() -> String {
        guard ok else { return "测速失败：\(err ?? "unknown")" }
        return String(format: "%.1f↓  %.1f↑  %dms", downMbps, upMbps ?? 0, Int(latencyMs))
    }
}

/// 实测吞吐。用 URLSession 的 delegate 逐块累计字节，按时间窗计算稳态速率。
/// 端点按可用性回退，任一端点失败自动换下一个。
enum SpeedRunner {

    static let downCandidates: [URL] = [
        "https://speed.cloudflare.com/__down?bytes=40000000",
        "https://cachefly.cachefly.net/100mb.test",
        "https://proof.ovh.net/files/100Mb.dat",
    ].compactMap { URL(string: $0) }

    static let pingCandidates: [URL] = [
        "https://speed.cloudflare.com/__down?bytes=0",
        "https://www.cloudflare.com/cdn-cgi/trace",
    ].compactMap { URL(string: $0) }

    static let upURL = URL(string: "https://speed.cloudflare.com/__up")!

    private static let downWindowMs: Double = 12_000
    private static let upBytes = 8 * 1024 * 1024

    static func run(progress: @escaping (String) -> Void) async -> SpeedResult {
        progress("测量延迟…")
        let (lat, jit) = await latency()

        progress("测量下行…")
        var best: (Int64, Double)?
        var lastErr: String?
        for url in downCandidates {
            if let r = await downloadOnce(url), r.1 > 0.01 {
                best = r
                break
            } else {
                lastErr = "端点无吞吐：\(url.host ?? "?")"
            }
        }

        progress("测量上行…")
        let up = await upload()

        guard let b = best else {
            return SpeedResult(latencyMs: lat, jitterMs: jit, ok: false, err: lastErr ?? "全部端点不可用")
        }
        return SpeedResult(
            downMbps: b.1, upMbps: up, latencyMs: lat, jitterMs: jit,
            bytes: b.0, ok: true, err: nil
        )
    }

    // MARK: latency

    private static func latency() async -> (Double, Double) {
        var samples: [Double] = []
        for url in pingCandidates {
            for _ in 0..<3 {
                var req = URLRequest(url: url)
                req.timeoutInterval = 6
                req.cachePolicy = .reloadIgnoringLocalCacheData
                let t0 = Date()
                if let (_, resp) = try? await URLSession.shared.data(for: req) {
                    _ = (resp as? HTTPURLResponse)?.statusCode
                    samples.append(Date().timeIntervalSince(t0) * 1000)
                }
            }
            if samples.count >= 3 { break }
        }
        guard !samples.isEmpty else { return (0, 0) }
        let avg = samples.reduce(0, +) / Double(samples.count)
        var jit = 0.0
        if samples.count >= 2 {
            var diffs: [Double] = []
            for i in 1..<samples.count { diffs.append(abs(samples[i] - samples[i - 1])) }
            jit = diffs.reduce(0, +) / Double(diffs.count)
        }
        return (avg, jit)
    }

    // MARK: download

    private final class DownloadProbe: NSObject, URLSessionDataDelegate, @unchecked Sendable {
        private let cont: CheckedContinuation<(Int64, Double)?, Never>
        private let maxMs: Double
        private let start = Date()
        private var total: Int64 = 0
        private var finished = false
        private var session: URLSession?

        init(maxMs: Double, cont: CheckedContinuation<(Int64, Double)?, Never>) {
            self.maxMs = maxMs
            self.cont = cont
        }

        func attach(_ s: URLSession) { session = s }

        func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
            total += Int64(data.count)
            if Date().timeIntervalSince(start) * 1000 > maxMs {
                dataTask.cancel()
                finish()
            }
        }

        func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError error: Error?) {
            finish()
        }

        func finish() {
            guard !finished else { return }
            finished = true
            let elapsed = max(Date().timeIntervalSince(start) * 1000, 1)
            let mbps = Double(total) * 8.0 / 1000.0 / elapsed
            session?.invalidateAndCancel()
            cont.resume(returning: total > 0 ? (total, mbps) : nil)
        }
    }

    private static func downloadOnce(_ url: URL) async -> (Int64, Double)? {
        await withCheckedContinuation { cont in
            let cfg = URLSessionConfiguration.ephemeral
            cfg.requestCachePolicy = .reloadIgnoringLocalCacheData
            cfg.timeoutIntervalForRequest = downWindowMs / 1000 + 10
            let probe = DownloadProbe(maxMs: downWindowMs, cont: cont)
            let session = URLSession(configuration: cfg, delegate: probe, delegateQueue: nil)
            probe.attach(session)
            var req = URLRequest(url: url)
            req.setValue("no-cache", forHTTPHeaderField: "Cache-Control")
            req.setValue("BandPilot/1.0", forHTTPHeaderField: "User-Agent")
            session.dataTask(with: req).resume()
        }
    }

    // MARK: upload

    private static func upload() async -> Double? {
        var req = URLRequest(url: upURL)
        req.httpMethod = "POST"
        req.timeoutInterval = 15
        req.setValue("application/octet-stream", forHTTPHeaderField: "Content-Type")
        let payload = Data(count: upBytes)
        let t0 = Date()
        guard let (_, resp) = try? await URLSession.shared.upload(for: req, from: payload) else { return nil }
        _ = (resp as? HTTPURLResponse)?.statusCode
        let dt = Date().timeIntervalSince(t0)
        guard dt > 0.05 else { return nil }
        return Double(payload.count) * 8.0 / 1000.0 / (dt * 1000)
    }
}
