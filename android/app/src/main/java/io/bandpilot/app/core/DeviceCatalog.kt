package io.bandpilot.app.core

/**
 * 芯片型号 / 基带厂商目录。
 * 数据来源：公开的 SoC 型号与基带方案；用于把 ro.board.platform / ro.soc.model / ro.hardware
 * 里的代号（sm8650、mt6989、exynos2400、kirin9000s…）映射成可读的厂商与营销型号。
 */
data class SocInfo(
    val vendor: String,          // qualcomm / mediatek / exynos / kirin / unisoc / google / apple
    val name: String,            // 营销名，如 "骁龙 8 Gen 3" / "天玑 9300" / "Apple A17 Pro"
    val basebandVendor: String,  // qualcomm / mediatek / samsung / balong / unisoc / apple
    val fiveG: Boolean?,         // 是否 5G SoC（null = 不确定）
    val platformTag: String,     // 命中的原始代号
)

object SocCatalog {

    private data class Rule(
        val token: String,
        val vendor: String,
        val name: String,
        val baseband: String,
        val fiveG: Boolean?,
    )

    private val basebandByVendor = mapOf(
        "qualcomm" to "qualcomm",
        "mediatek" to "mediatek",
        "exynos" to "samsung",
        "kirin" to "balong",
        "unisoc" to "unisoc",
        "google" to "samsung",
        "apple" to "apple",
    )

    // 精确代号优先（长 token 在前，避免 sm85 吞掉 sm8550）
    private val rules: List<Rule> = listOf(
        // ---------------- Qualcomm Snapdragon ----------------
        Rule("sm8750", "qualcomm", "骁龙 8 Elite", "qualcomm", true),
        Rule("sm8750p", "qualcomm", "骁龙 8 Elite", "qualcomm", true),
        Rule("sun", "qualcomm", "骁龙 8 Elite", "qualcomm", true),
        Rule("sm8650", "qualcomm", "骁龙 8 Gen 3", "qualcomm", true),
        Rule("pineapple", "qualcomm", "骁龙 8 Gen 3", "qualcomm", true),
        Rule("sm8635", "qualcomm", "骁龙 8s Gen 3", "qualcomm", true),
        Rule("sm8550", "qualcomm", "骁龙 8 Gen 2", "qualcomm", true),
        Rule("kalama", "qualcomm", "骁龙 8 Gen 2", "qualcomm", true),
        Rule("sm8475", "qualcomm", "骁龙 8+ Gen 1", "qualcomm", true),
        Rule("sm8450", "qualcomm", "骁龙 8 Gen 1", "qualcomm", true),
        Rule("taro", "qualcomm", "骁龙 8 Gen 1", "qualcomm", true),
        Rule("sm8350", "qualcomm", "骁龙 888", "qualcomm", true),
        Rule("lahaina", "qualcomm", "骁龙 888", "qualcomm", true),
        Rule("sm8325", "qualcomm", "骁龙 888", "qualcomm", true),
        Rule("sm8250", "qualcomm", "骁龙 870 / 865", "qualcomm", true),
        Rule("kona", "qualcomm", "骁龙 865", "qualcomm", true),
        Rule("sm8150", "qualcomm", "骁龙 855", "qualcomm", true),
        Rule("msmnile", "qualcomm", "骁龙 855", "qualcomm", true),
        Rule("sm7750", "qualcomm", "骁龙 7+ Gen 3", "qualcomm", true),
        Rule("sm7675", "qualcomm", "骁龙 7+ Gen 3", "qualcomm", true),
        Rule("sm7550", "qualcomm", "骁龙 7 Gen 3", "qualcomm", true),
        Rule("crow", "qualcomm", "骁龙 7 Gen 3", "qualcomm", true),
        Rule("sm7475", "qualcomm", "骁龙 7+ Gen 2", "qualcomm", true),
        Rule("sm7450", "qualcomm", "骁龙 7 Gen 1", "qualcomm", true),
        Rule("sm7325", "qualcomm", "骁龙 778G", "qualcomm", true),
        Rule("sm7350", "qualcomm", "骁龙 778G", "qualcomm", true),
        Rule("sm7250", "qualcomm", "骁龙 765G", "qualcomm", true),
        Rule("sm7150", "qualcomm", "骁龙 730G", "qualcomm", true),
        Rule("sm7125", "qualcomm", "骁龙 720G", "qualcomm", false),
        Rule("sm6375", "qualcomm", "骁龙 695", "qualcomm", true),
        Rule("holi", "qualcomm", "骁龙 695", "qualcomm", true),
        Rule("sm6350", "qualcomm", "骁龙 690", "qualcomm", true),
        Rule("sm6370", "qualcomm", "骁龙 480", "qualcomm", true),
        Rule("sm6225", "qualcomm", "骁龙 680 / 685", "qualcomm", false),
        Rule("sm6115", "qualcomm", "骁龙 662", "qualcomm", false),
        Rule("bengal", "qualcomm", "骁龙 662", "qualcomm", false),
        Rule("sdm845", "qualcomm", "骁龙 845", "qualcomm", false),
        Rule("sdm855", "qualcomm", "骁龙 855", "qualcomm", true),
        Rule("sdm710", "qualcomm", "骁龙 710", "qualcomm", false),
        Rule("msm8998", "qualcomm", "骁龙 835", "qualcomm", false),
        Rule("sdm660", "qualcomm", "骁龙 660", "qualcomm", false),
        Rule("msm8996", "qualcomm", "骁龙 820", "qualcomm", false),

        // ---------------- MediaTek Dimensity / Helio ----------------
        Rule("mt6991", "mediatek", "天玑 9400", "mediatek", true),
        Rule("mt6989", "mediatek", "天玑 9300 / 9300+", "mediatek", true),
        Rule("mt6985", "mediatek", "天玑 9200 / 9200+", "mediatek", true),
        Rule("mt6983", "mediatek", "天玑 9000 / 9000+", "mediatek", true),
        Rule("mt6899", "mediatek", "天玑 8400", "mediatek", true),
        Rule("mt6897", "mediatek", "天玑 8300 / 8350", "mediatek", true),
        Rule("mt6896", "mediatek", "天玑 8200", "mediatek", true),
        Rule("mt6895", "mediatek", "天玑 8100 / 8000", "mediatek", true),
        Rule("mt6886", "mediatek", "天玑 7200", "mediatek", true),
        Rule("mt6885", "mediatek", "天玑 1000+/1000L", "mediatek", true),
        Rule("mt6889", "mediatek", "天玑 1000+", "mediatek", true),
        Rule("mt6893", "mediatek", "天玑 1200", "mediatek", true),
        Rule("mt6891", "mediatek", "天玑 1100", "mediatek", true),
        Rule("mt6879", "mediatek", "天玑 8020", "mediatek", true),
        Rule("mt6877", "mediatek", "天玑 900 / 1080", "mediatek", true),
        Rule("mt6873", "mediatek", "天玑 800 / 800U", "mediatek", true),
        Rule("mt6853", "mediatek", "天玑 720", "mediatek", true),
        Rule("mt6833", "mediatek", "天玑 700 / 6100+", "mediatek", true),
        Rule("mt6789", "mediatek", "Helio G99", "mediatek", false),
        Rule("mt6785", "mediatek", "Helio G90T", "mediatek", false),
        Rule("mt6769", "mediatek", "Helio G88 / G80", "mediatek", false),
        Rule("mt6768", "mediatek", "Helio G85 / P65", "mediatek", false),
        Rule("mt6765", "mediatek", "Helio P35 / G35", "mediatek", false),
        Rule("mt6762", "mediatek", "Helio P22", "mediatek", false),
        Rule("mt6739", "mediatek", "MT6739 入门 4G", "mediatek", false),
        Rule("mt8791", "mediatek", "天玑 1050", "mediatek", true),
        Rule("mt8183", "mediatek", "Helio G88/P60T", "mediatek", false),

        // ---------------- Samsung Exynos ----------------
        Rule("s5e9945", "exynos", "Exynos 2400", "samsung", true),
        Rule("exynos2400", "exynos", "Exynos 2400", "samsung", true),
        Rule("s5e9925", "exynos", "Exynos 2200", "samsung", true),
        Rule("exynos2200", "exynos", "Exynos 2200", "samsung", true),
        Rule("s5e9845", "exynos", "Exynos 1480", "samsung", true),
        Rule("s5e8845", "exynos", "Exynos 1380", "samsung", true),
        Rule("exynos1380", "exynos", "Exynos 1380", "samsung", true),
        Rule("s5e8835", "exynos", "Exynos 1280", "samsung", true),
        Rule("exynos1280", "exynos", "Exynos 1280", "samsung", true),
        Rule("s5e9630", "exynos", "Exynos 7904", "samsung", false),
        Rule("exynos7904", "exynos", "Exynos 7904", "samsung", false),
        Rule("exynos990", "exynos", "Exynos 990", "samsung", true),
        Rule("exynos9825", "exynos", "Exynos 9825", "samsung", false),
        Rule("exynos9820", "exynos", "Exynos 9820", "samsung", false),
        Rule("exynos9810", "exynos", "Exynos 9810", "samsung", false),
        Rule("exynos980", "exynos", "Exynos 980", "samsung", true),
        Rule("exynos8895", "exynos", "Exynos 8895", "samsung", false),
        Rule("exynos7872", "exynos", "Exynos 7872", "samsung", false),

        // ---------------- Huawei HiSilicon Kirin ----------------
        Rule("kirin9020", "kirin", "麒麟 9020", "balong", true),
        Rule("kirin9010", "kirin", "麒麟 9010", "balong", true),
        Rule("kirin9000s", "kirin", "麒麟 9000S", "balong", true),
        Rule("kirin9000", "kirin", "麒麟 9000 / 9000E", "balong", true),
        Rule("kirin990", "kirin", "麒麟 990", "balong", true),
        Rule("kirin985", "kirin", "麒麟 985", "balong", true),
        Rule("kirin980", "kirin", "麒麟 980", "balong", false),
        Rule("kirin970", "kirin", "麒麟 970", "balong", false),
        Rule("kirin810", "kirin", "麒麟 810", "balong", false),
        Rule("kirin710", "kirin", "麒麟 710", "balong", false),
        Rule("kirin659", "kirin", "麒麟 659", "balong", false),
        Rule("hi3660", "kirin", "麒麟 960", "balong", false),
        Rule("hi6250", "kirin", "麒麟 650", "balong", false),
        Rule("hi3798", "kirin", "海思 3798", "balong", false),

        // ---------------- Unisoc Spreadtrum ----------------
        Rule("t820", "unisoc", "展锐唐古拉 T820", "unisoc", true),
        Rule("t770", "unisoc", "展锐唐古拉 T770", "unisoc", true),
        Rule("t760", "unisoc", "展锐唐古拉 T760", "unisoc", true),
        Rule("t740", "unisoc", "展锐唐古拉 T740", "unisoc", false),
        Rule("t618", "unisoc", "展锐 T618", "unisoc", false),
        Rule("t616", "unisoc", "展锐 T616", "unisoc", false),
        Rule("t612", "unisoc", "展锐 T612", "unisoc", false),
        Rule("t606", "unisoc", "展锐 T606", "unisoc", false),
        Rule("t310", "unisoc", "展锐 T310", "unisoc", false),
        Rule("sc9863", "unisoc", "展锐 SC9863A", "unisoc", false),
        Rule("sc9832", "unisoc", "展锐 SC9832E", "unisoc", false),
        Rule("ud710", "unisoc", "展锐 UDX710 5G", "unisoc", true),
        Rule("udx710", "unisoc", "展锐 UDX710 5G", "unisoc", true),
        Rule("ums512", "unisoc", "展锐 SC9863A 系", "unisoc", false),
        Rule("ums9620", "unisoc", "展锐 T820", "unisoc", true),

        // ---------------- Google Tensor ----------------
        Rule("gs501", "google", "Google Tensor G5", "samsung", true),
        Rule("gs401", "google", "Google Tensor G4", "samsung", true),
        Rule("gs301", "google", "Google Tensor G3", "samsung", true),
        Rule("zuma", "google", "Google Tensor G3", "samsung", true),
        Rule("gs201", "google", "Google Tensor G2", "samsung", true),
        Rule("cloudripper", "google", "Google Tensor G2", "samsung", true),
        Rule("gs101", "google", "Google Tensor G1", "samsung", true),
        Rule("whitefin", "google", "Google Tensor G1", "samsung", true),

        // ---------------- Apple A 系列（iOS 设备；仅目录与能力对照，无 Android 侧执行环境） ----------------
        Rule("a18pro", "apple", "Apple A18 Pro", "apple", true),
        Rule("a18", "apple", "Apple A18", "apple", true),
        Rule("a17pro", "apple", "Apple A17 Pro", "apple", true),
        Rule("a16", "apple", "Apple A16 Bionic", "apple", true),
        Rule("a15", "apple", "Apple A15 Bionic", "apple", true),
        Rule("a14", "apple", "Apple A14 Bionic", "apple", true),
        Rule("a13", "apple", "Apple A13 Bionic", "apple", true),
        Rule("a12", "apple", "Apple A12 Bionic", "apple", false),
        Rule("a11", "apple", "Apple A11 Bionic", "apple", false),
        Rule("a10", "apple", "Apple A10 Fusion", "apple", false),
    )

    // 规则按长度优先匹配，避免 "kirin9000" 吞掉 "kirin9000s"
    private val sortedRules = rules.sortedByDescending { it.token.length }

    fun match(rawBlob: String): SocInfo? {
        val blob = rawBlob.lowercase()
        if (blob.isBlank()) return null
        val tokens = blob.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }.distinct()
        if (tokens.isEmpty()) return null
        val compact = tokens.joinToString("")
        for (r in sortedRules) {
            val hit = tokens.any { tok ->
                tok == r.token || (r.token.length >= 5 && tok.startsWith(r.token))
            } || (r.token.length >= 6 && compact.contains(r.token))
            if (hit) return SocInfo(r.vendor, r.name, r.baseband, r.fiveG, r.token)
        }
        // 泛化厂商识别
        val vendor = vendorFromBlob(blob) ?: return null
        return SocInfo(vendor, vendorGenericName(vendor), basebandByVendor[vendor] ?: "unknown", null, "pattern:$vendor")
    }

    fun vendorFromBlob(blob: String): String? {
        val b = blob.lowercase()
        return when {
            b.contains("apple") || Regex("\\ba1[0-9]\\b").containsMatchIn(b) -> "apple"
            b.contains("kirin") || b.contains("hisilicon") || b.contains("hi36") || b.contains("balong") -> "kirin"
            b.contains("exynos") || b.contains("samsung") && b.contains("s5e") || b.contains("s5e9") || b.contains("s5e8") -> "exynos"
            b.contains("mediatek") || b.contains("mt6") || b.contains("mt8") || b.contains("dimensity") || b.contains("mali") -> "mediatek"
            b.contains("unisoc") || b.contains("spreadtrum") || b.contains("ums") || b.contains("sc98") || b.contains("udx") -> "unisoc"
            b.contains("tensor") || b.contains("gs101") || b.contains("gs201") || b.contains("gs301") || b.contains("gs401") || b.contains("zuma") -> "google"
            b.contains("qualcomm") || b.contains("qcom") || b.contains("qti") || b.contains("sm8") || b.contains("sm7") ||
                b.contains("sm6") || b.contains("sdm") || b.contains("msm") || b.contains("kona") || b.contains("lahaina") ||
                b.contains("taro") || b.contains("kalama") || b.contains("pineapple") -> "qualcomm"
            else -> null
        }
    }

    fun vendorFromBaseband(baseband: String): String? {
        val b = baseband.uppercase()
        return when {
            b.startsWith("MPSS") || b.contains("QC") -> "qualcomm"
            b.startsWith("MOLY") || b.contains("MTK") -> "mediatek"
            b.contains("SHANNON") || b.contains("EXYNOS") -> "samsung"
            b.contains("BALONG") || b.startsWith("21C") || b.contains("KIRIN") -> "balong"
            b.contains("UNISOC") || b.startsWith("SC") && b.length <= 12 -> "unisoc"
            else -> null
        }
    }

    fun vendorLabel(vendor: String): String = when (vendor) {
        "qualcomm" -> "高通 Qualcomm"
        "mediatek" -> "联发科 MediaTek"
        "exynos" -> "三星 Exynos"
        "kirin" -> "海思 Kirin"
        "unisoc" -> "紫光展锐 UNISOC"
        "google" -> "Google Tensor"
        "apple" -> "Apple A 系列"
        else -> "未识别"
    }

    fun basebandLabel(basebandVendor: String): String = when (basebandVendor) {
        "qualcomm" -> "Qualcomm 基带"
        "mediatek" -> "MediaTek 基带"
        "samsung" -> "Samsung Exynos 基带"
        "balong" -> "Balong 基带"
        "unisoc" -> "Unisoc 基带"
        "apple" -> "Apple / Qualcomm / Intel 基带"
        "unknown" -> "未知基带"
        else -> basebandVendor
    }

    private fun vendorGenericName(vendor: String): String = when (vendor) {
        "qualcomm" -> "高通骁龙（代号未收录）"
        "mediatek" -> "联发科天玑/Helio（代号未收录）"
        "exynos" -> "三星 Exynos（型号未收录）"
        "kirin" -> "海思麒麟（型号未收录）"
        "unisoc" -> "紫光展锐（型号未收录）"
        "google" -> "Google Tensor（型号未收录）"
        "apple" -> "Apple A 系列（型号未收录）"
        else -> "未知芯片"
    }
}
