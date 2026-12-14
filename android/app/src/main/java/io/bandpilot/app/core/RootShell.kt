package io.bandpilot.app.core

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 统一的 root / shell 执行器。所有需要特权的动作（AT 通道、settings、cmd phone）
 * 都过这里，避免各处重复写 ProcessBuilder 与超时处理。
 */
object RootShell {

    @Volatile private var rootCached: Boolean? = null

    fun isRoot(): Boolean {
        rootCached?.let { return it }
        val r = run("id", 5_000)
        val ok = (r.out + r.err).contains("uid=0")
        rootCached = ok
        return ok
    }

    fun invalidate() {
        rootCached = null
    }

    /** 通过 su 执行；没有 root 时返回失败但不会抛异常。 */
    fun run(cmd: String, timeoutMs: Long = 10_000): ShellResult = exec(listOf("su", "-c", cmd), timeoutMs)

    /** 以当前应用 uid 执行，用于只读查询（getprop / settings get / dumpsys）。 */
    fun sh(cmd: String, timeoutMs: Long = 10_000): ShellResult = exec(listOf("sh", "-c", cmd), timeoutMs)

    private fun exec(argv: List<String>, timeoutMs: Long): ShellResult {
        var p: Process? = null
        return try {
            p = ProcessBuilder(argv).redirectErrorStream(false).start()
            val out = StringBuilder()
            val err = StringBuilder()
            val tOut = Thread { runCatching { p!!.inputStream.bufferedReader().use { out.append(it.readText()) } } }
            val tErr = Thread { runCatching { p!!.errorStream.bufferedReader().use { err.append(it.readText()) } } }
            tOut.isDaemon = true
            tErr.isDaemon = true
            tOut.start()
            tErr.start()
            val finished = p.waitFor(timeup(timeoutMs), TimeUnit.MILLISECONDS)
            if (!finished) {
                runCatching { p.destroyForcibly() }
                tOut.join(500)
                tErr.join(500)
                ShellResult(124, out.toString(), err.toString() + "\n[timeout ${timeoutMs}ms]")
            } else {
                tOut.join(800)
                tErr.join(800)
                ShellResult(p.exitValue(), out.toString(), err.toString())
            }
        } catch (e: Throwable) {
            ShellResult(-1, "", "${e.javaClass.simpleName}: ${e.message}")
        } finally {
            runCatching { p?.destroy() }
        }
    }

    private fun timeup(ms: Long) = ms.coerceIn(500L, 120_000L)

    /** 该路径是否存在（走 root，因为 /dev 下多数节点应用无权 stat）。 */
    fun exists(path: String): Boolean {
        val r = run("test -e $path && echo YES", 4_000)
        return r.out.contains("YES")
    }

    fun firstExisting(vararg paths: String): String? = paths.firstOrNull { exists(it) }

    fun which(bin: String): String? {
        val r = run("command -v $bin", 4_000)
        val line = r.out.lineSequence().firstOrNull { it.isNotBlank() }
        return line?.takeIf { r.ok && !it.contains("not found") }
    }
}

/**
 * 设备画像：判断基带厂商与平台，决定后续走哪条锁频通道。
 * 只用只读手段（getprop / /proc），不改任何状态。
 */
class DeviceProfile(private val ctx: android.content.Context) {

    private val cache = HashMap<String, String>()

    fun prop(key: String): String = cache.getOrPut(key) {
        runCatching {
            val p = ProcessBuilder("getprop", key).redirectErrorStream(true).start()
            val s = p.inputStream.bufferedReader().use { it.readText() }.trim()
            p.waitFor(2, TimeUnit.SECONDS)
            s
        }.getOrDefault("")
    }

    val manufacturer: String get() = prop("ro.product.manufacturer")
    val brand: String get() = prop("ro.product.brand")
    val model: String get() = prop("ro.product.model")
    val board: String get() = prop("ro.board.platform").ifBlank { prop("ro.hardware") }
    val socModel: String get() = prop("ro.soc.model").ifBlank { prop("ro.chipname") }
    val baseband: String get() = prop("gsm.version.baseband").ifBlank { prop("ro.boot.baseband") }
    val buildId: String get() = prop("ro.build.display.id")
    val sdk: Int get() = android.os.Build.VERSION.SDK_INT
    val release: String get() = android.os.Build.VERSION.RELEASE

    /** qualcomm / mediatek / exynos / kirin / unisoc / unknown */
    val vendor: String
        get() {
            val blob = (board + " " + socModel + " " + prop("ro.hardware") + " " + baseband + " " + manufacturer).lowercase()
            return when {
                blob.contains("sm8") || blob.contains("sm7") || blob.contains("sm6") ||
                    blob.contains("msm") || blob.contains("qcom") || blob.contains("qualcomm") ||
                    blob.contains("kona") || blob.contains("lahaina") || blob.contains("taro") ||
                    blob.contains("kalama") || blob.contains("pineapple") || blob.contains("sun") -> "qualcomm"
                blob.contains("mt") || blob.contains("mediatek") || blob.contains("dimensity") -> "mediatek"
                blob.contains("exynos") || blob.contains("samsung") && blob.contains("exynos") -> "exynos"
                blob.contains("kirin") || blob.contains("hi3") || blob.contains("hisilicon") -> "kirin"
                blob.contains("unisoc") || blob.contains("ums") || blob.contains("sc98") -> "unisoc"
                else -> "unknown"
            }
        }

    fun vendorLabel(): String = when (vendor) {
        "qualcomm" -> "高通 Qualcomm"
        "mediatek" -> "联发科 MediaTek"
        "exynos" -> "三星 Exynos"
        "kirin" -> "海思 Kirin"
        "unisoc" -> "紫光展锐 UNISOC"
        else -> "未识别"
    }

    /** 常见 AT 通道候选，按命中概率排序。 */
    fun atCandidates(): List<String> = listOf(
        "/dev/at_mdm0",      // 多数高通机型暴露的 AT 口
        "/dev/smd11",        // 高通老平台
        "/dev/smd7",
        "/dev/smd8",
        "/dev/ttyHS0",       // 部分 MTK / 外挂模块
        "/dev/ttyHS1",
        "/dev/ttyGS0",
        "/dev/ccci_uart1",   // MTK
        "/dev/umts_at",
        "/dev/radio_at",
    )

    fun summary(): String = buildString {
        append("$manufacturer $model\n")
        append("平台 ").append(board.ifBlank { "?" })
        if (socModel.isNotBlank()) append(" / ").append(socModel)
        append("\n基带 ").append(vendorLabel())
        if (baseband.isNotBlank()) append(" · ").append(baseband)
        append("\nAndroid ").append(release).append(" (API ").append(sdk).append(")")
    }
}
