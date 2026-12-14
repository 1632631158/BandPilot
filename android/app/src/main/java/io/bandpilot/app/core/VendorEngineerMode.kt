package io.bandpilot.app.core

/**
 * 厂商工程模式入口。
 *
 * 这是 AT 与制式控制都不可用时**真实有效**的降级路径：多数厂商把频段选择做在
 * 自己的工程模式 UI 里（MTK 的 BandMode、三星的 RAT Selection、海思的项目菜单等），
 * 程序无法直接调用其内部接口，但可以把对应 Activity 拉起来，让用户在原生界面上
 * 完成频段勾选。这一步不需要猜接口、不需要 root，成功率取决于机型是否保留了该入口。
 */
object VendorEngineerMode {

    data class Entry(
        val vendor: String,
        val label: String,
        val pkg: String,
        val cls: String,
        val dialCode: String? = null,
    )

    // 已知入口。顺序即尝试顺序，命中即返回。
    private val entries = listOf(
        // 三星：RAT Selection（可限制 band）
        Entry("samsung", "三星 RAT Selection（*#2263#）",
            "com.samsung.android.app.telephonyui.hiddennetworksetting",
            "com.samsung.android.app.telephonyui.hiddennetworksetting.MainActivity", "*#2263#"),
        Entry("samsung", "三星 ServiceMode",
            "com.samsung.android.servicemode",
            "com.samsung.android.servicemode.ServiceMode", "*#0011#"),

        // 联发科：工程模式 / BandMode
        Entry("mediatek", "MTK 工程模式",
            "com.mediatek.engineermode", "com.mediatek.engineermode.EngineerMode",
            "*#*#3646633#*#*"),
        Entry("mediatek", "MTK BandMode",
            "com.mediatek.engineermode", "com.mediatek.engineermode.bandmode.BandMode"),
        Entry("mediatek", "MTK 网络选择",
            "com.mediatek.engineermode", "com.mediatek.engineermode.networksetting.NetworkSetting"),

        // 小米 / 红米（MTK 平台同走 MTK 工程模式）
        Entry("xiaomi", "小米 测试菜单",
            "com.android.settings", "com.android.settings.TestingSettings", "*#*#6484#*#*"),
        Entry("xiaomi", "小米 网络调试",
            "com.xiaomi.mi_netspeed", "com.xiaomi.mi_netspeed.MainActivity"),

        // OPPO / 一加 / realme
        Entry("oppo", "OPPO 工程模式",
            "com.oppo.engineermode", "com.oppo.engineermode.EngineerMode", "*#800#"),
        Entry("oneplus", "一加 工程模式",
            "com.oneplus.engineermode", "com.oneplus.engineermode.EngineerMode", "*#800#"),
        Entry("realme", "realme 工程模式",
            "com.realme.engineermode", "com.realme.engineermode.EngineerMode", "*#800#"),

        // vivo / iQOO
        Entry("vivo", "vivo 工程模式",
            "com.vivo.engineermode", "com.vivo.engineermode.EngineerMode", "*#*#4838#*#*"),

        // 华为 / 荣耀（海思平台）
        Entry("huawei", "华为 项目菜单",
            "com.huawei.android.projectmenu", "com.huawei.android.projectmenu.ProjectMenuActivity",
            "*#*#2846579#*#*"),
        Entry("honor", "荣耀 项目菜单",
            "com.hihonor.android.projectmenu", "com.hihonor.android.projectmenu.ProjectMenuActivity",
            "*#*#2846579#*#*"),

        // 紫光展锐
        Entry("unisoc", "展锐 工程模式",
            "com.sprd.engineermode", "com.sprd.engineermode.EngineerMode", "*#*#83781#*#*"),

        // AOSP / Pixel 系
        Entry("google", "AOSP RadioInfo",
            "com.android.settings", "com.android.settings.RadioInfo", "*#*#4636#*#*"),
        Entry("google", "AOSP 测试菜单",
            "com.android.settings", "com.android.settings.TestingSettings", "*#*#4636#*#*"),

        // 通用兜底
        Entry("generic", "系统 RadioInfo（phone 进程）",
            "com.android.phone", "com.android.phone.settings.RadioInfo", "*#*#4636#*#*"),
    )

    /** 与该机型相关的入口（同厂商的排前面，其余仍保留作为兜底）。 */
    fun forVendor(vendor: String): List<Entry> {
        val mine = entries.filter { it.vendor == vendor }
        val rest = entries.filter { it.vendor != vendor }
        return mine + rest
    }

    /** 是否有包名存在于本机（能启动则说明入口被保留）。 */
    fun isInstalled(ctx: android.content.Context, e: Entry): Boolean = runCatching {
        ctx.packageManager.getPackageInfo(e.pkg, 0)
        true
    }.getOrDefault(false)

    /** 尝试启动，返回第一个成功的入口。 */
    fun launch(ctx: android.content.Context, vendor: String): Entry? {
        for (e in forVendor(vendor)) {
            if (!isInstalled(ctx, e)) continue
            val i = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
                setClassName(e.pkg, e.cls)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val ok = runCatching { ctx.startActivity(i); true }.getOrDefault(false)
            if (ok) return e
        }
        return null
    }

    /** 收集本机所有可用的工程模式入口，供 UI 展示。 */
    fun available(ctx: android.content.Context, vendor: String): List<Entry> =
        forVendor(vendor).filter { isInstalled(ctx, it) }
}
