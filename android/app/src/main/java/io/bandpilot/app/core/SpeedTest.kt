package io.bandpilot.app.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs
import kotlin.math.max

/**
 * 实测吞吐。用标准 HTTP 分块读取计算稳态速率，不依赖任何私有协议。
 *
 * 端点按可用性依次回退，任一端点失败自动换下一个，全部失败才返回 err。
 */
class SpeedTest(
    private val downUrl: String = "https://speed.cloudflare.com/__down?bytes=40000000",
    private val upUrl: String = "https://speed.cloudflare.com/__up",
    private val pingUrl: String = "https://speed.cloudflare.com/__down?bytes=0",
    private val maxDownMs: Long = 12_000,
    private val maxUpMs: Long = 10_000,
) {

    companion object {
        const val DOWN_BYTES = 40_000_000
        const val UP_BYTES = 8_000_000

        /** 端点回退链：Cloudflare 主用，Cachefly / OVH 备用。 */
        val DOWN_FALLBACKS = listOf(
            "https://speed.cloudflare.com/__down?bytes=$DOWN_BYTES",
            "https://cachefly.cachefly.net/100mb.test",
            "https://proof.ovh.net/files/100Mb.dat",
        )
        val PING_FALLBACKS = listOf(
            "https://speed.cloudflare.com/__down?bytes=0",
            "https://www.cloudflare.com/cdn-cgi/trace",
        )
    }

    suspend fun run(progress: (String) -> Unit = {}): SpeedResult = withContext(Dispatchers.IO) {
        val t0 = System.currentTimeMillis()
        progress("测量延迟…")
        val (lat, jit) = measureLatency()

        progress("测量下行…")
        val down = measureDownload(progress)

        progress("测量上行…")
        val up = measureUpload()

        val total = System.currentTimeMillis() - t0
        val ok = down.mbps > 0.01
        SpeedResult(
            downMbps = down.mbps,
            upMbps = up,
            latencyMs = lat,
            jitterMs = jit,
            bytes = down.bytes,
            durMs = total,
            ok = ok,
            err = if (ok) null else down.err,
        )
    }

    // ---------------- latency ----------------
    private fun measureLatency(): Pair<Double, Double> {
        val samples = ArrayList<Double>(8)
        for (url in PING_FALLBACKS) {
            for (i in 0 until 5) {
                val ms = runCatching { timeToFirstByte(url) }.getOrNull() ?: continue
                if (ms > 0) samples.add(ms.toDouble())
            }
            if (samples.size >= 3) break
        }
        if (samples.isEmpty()) return 0.0 to 0.0
        val avg = samples.average()
        val jitter = if (samples.size >= 2)
            samples.zipWithNext { a, b -> abs(b - a) }.average() else 0.0
        return avg to jitter
    }

    private fun timeToFirstByte(url: String): Long {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 6_000
            requestMethod = "GET"
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("Connection", "close")
        }
        return try {
            val s = System.nanoTime()
            c.connect()
            c.inputStream.use { it.read() }
            (System.nanoTime() - s) / 1_000_000
        } finally {
            runCatching { c.disconnect() }
        }
    }

    // ---------------- download ----------------
    private data class Throughput(val mbps: Double, val bytes: Long, val err: String?)

    private fun measureDownload(progress: (String) -> Unit): Throughput {
        var lastErr: String? = null
        for (url in (listOf(downUrl) + DOWN_FALLBACKS).distinct()) {
            val r = runCatching { streamDownload(url, progress) }.getOrElse {
                lastErr = "${it.javaClass.simpleName}: ${it.message}"; null
            }
            if (r != null && r.mbps > 0.01) return r
            if (r != null) lastErr = r.err
        }
        return Throughput(0.0, 0, lastErr ?: "全部下载端点不可用")
    }

    private fun streamDownload(url: String, progress: (String) -> Unit): Throughput {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 20_000
            requestMethod = "GET"
            setRequestProperty("Cache-Control", "no-cache")
            setRequestProperty("User-Agent", "BandPilot/1.0")
        }
        val start = System.nanoTime()
        var total = 0L
        var stableStart = 0L
        var stableBytes = 0L
        var tick = 0L
        try {
            val input: InputStream = c.inputStream
            val buf = ByteArray(64 * 1024)
            var n: Int
            while (true) {
                n = input.read(buf)
                if (n <= 0) break
                total += n
                val elapsed = (System.nanoTime() - start) / 1_000_000

                // 前 800ms 是 TCP 慢启动，不计入稳态
                if (elapsed > 800) {
                    if (stableStart == 0L) {
                        stableStart = elapsed
                        stableBytes = total
                    } else {
                        stableBytes += n
                    }
                }
                if (elapsed - tick > 400) {
                    tick = elapsed
                    val inst = total * 8.0 / 1000.0 / max(elapsed, 1).toDouble()
                    progress("下行 " + "%.0f".format(inst) + " Mbps，已收 " + (total / 1024 / 1024) + " MB")
                }
                if (elapsed > maxDownMs) break
            }
        } finally {
            runCatching { c.disconnect() }
        }
        val end = (System.nanoTime() - start) / 1_000_000
        val span = if (stableStart > 0 && end > stableStart) (end - stableStart) else end
        val bytesForRate = if (stableStart > 0) stableBytes else total
        val mbps = bytesForRate * 8.0 / 1000.0 / max(span.toDouble(), 1.0)
        return Throughput(mbps, total, if (mbps <= 0.01) "吞吐为 0（${total}B/${span}ms）" else null)
    }

    // ---------------- upload ----------------
    private fun measureUpload(): Double? {
        val payload = ByteArray(UP_BYTES) { i -> (i * 31 and 0xFF).toByte() }
        val c = runCatching {
            (URL(upUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = maxUpMs.toInt() + 4_000
                requestMethod = "POST"
                doOutput = true
                setFixedLengthStreamingMode(payload.size)
                setRequestProperty("Content-Type", "application/octet-stream")
                setRequestProperty("User-Agent", "BandPilot/1.0")
            }
        }.getOrNull() ?: return null

        val start = System.nanoTime()
        val sent = runCatching {
            c.outputStream.use { it.write(payload); it.flush() }
            c.responseCode
            payload.size
        }.getOrElse { 0 }
        val end = (System.nanoTime() - start) / 1_000_000
        runCatching { c.disconnect() }
        if (sent == 0 || end <= 0) return null
        return sent * 8.0 / 1000.0 / end.toDouble()
    }
}
