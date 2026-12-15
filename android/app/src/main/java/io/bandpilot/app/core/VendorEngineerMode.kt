package io.bandpilot.app.core

/**
 * 厂商工程模式入口。
 *
 * 许多厂商把频段选择做在自己的工程模式 UI 里（MTK BandSelect/BandMode、三星 RAT Selection、
 * 海思项目菜单、展锐工程模式等）。程序无法直接调它们内部接口，但可以把对应 Activity 拉起来
 * （普通 startActivity；被拒时用 root/Shizuku 的 am start），让用户在原生界面上完成频段勾选。
 * 覆盖芯片厂商（mediatek / exynos / kirin / unisoc / qualcomm / google）与品牌（xiaomi / oppo / vivo …）。
 */
object VendorEngineerMode {

    data class Entry(
        val vendor: String,
        val label: String,
        val pkg: String,
        val cls: String,
        val dialCode: String? = null,
    )

    private val entries = listOf(
        // ---------------- 联发科 MediaTek ----------------
        Entry("mediatek", "MTK BandSelect（频段选择，可锁 LTE/NR）",
            "com.mediatek.engineermode", "com.mediatek.engineermode.bandselect.BandSelect",
            "*#*#3646633#*#*"),
        Entry("mediatek", "MTK 工程模式",
            "com.mediatek.engineermode", "com.mediatek.engineermode.EngineerMode",
            "*#*#3646633#*#*"),
        Entry("mediatek", "MTK BandMode",
            "com.mediatek.engineermode", "com.mediatek.engineermode.bandmode.BandMode"),
        Entry("mediatek", "MTK 网络选择",
            "com.mediatek.engineermode", "com.mediatek.engineermode.networksetting.NetworkSetting"),

        // ---------------- 三星 Exynos / 高通平台 ----------------
        Entry("exynos", "三星 RAT Selection（*#2263# 可逐频段开关）",
            "com.samsung.android.app.telephonyui.hiddennetworksetting",
            "com.samsung.android.app.telephonyui.hiddennetworksetting.MainActivity", "*#2263#"),
        Entry("exynos", "三星 ServiceMode",
            "com.samsung.android.servicemode", "com.samsung.android.servicemode.ServiceMode", "*#0011#"),
        Entry("samsung", "三星 RAT Selection（*#2263# 可逐频段开关）",
            "com.samsung.android.app.telephonyui.hiddennetworksetting",
            "com.samsung.android.app.telephonyui.hiddennetworksetting.MainActivity", "*#2263#"),
        Entry("samsung", "三星 ServiceMode",
            "com.samsung.android.servicemode", "com.samsung.android.servicemode.ServiceMode", "*#0011#"),

        // ---------------- 华为 / 荣耀（海思 Kirin） ----------------
        Entry("kirin", "华为 项目菜单 / 工程模式",
            "com.huawei.android.projectmenu", "com.huawei.android.projectmenu.ProjectMenuActivity",
            "*#*#2846579#*#*"),
        Entry("kirin", "荣耀 项目菜单 / 工程模式",
            "com.hihonor.android.projectmenu", "com.hihonor.android.projectmenu.ProjectMenuActivity",
            "*#*#2846579#*#*"),
        Entry("huawei", "华为 项目菜单 / 工程模式",
            "com.huawei.android.projectmenu", "com.huawei.android.projectmenu.ProjectMenuActivity",
            "*#*#2846579#*#*"),
        Entry("honor", "荣耀 项目菜单 / 工程模式",
            "com.hihonor.android.projectmenu", "com.hihonor.android.projectmenu.ProjectMenuActivity",
            "*#*#2846579#*#*"),

        // ---------------- 紫光展锐 Unisoc ----------------
        Entry("unisoc", "展锐 工程模式",
            "com.sprd.engineermode", "com.sprd.engineermode.EngineerMode", "*#*#83781#*#*"),
        Entry("unisoc", "展锐 网络模式选择",
            "com.sprd.engineermode", "com.sprd.engineermode.NetworkModeSelect"),

        // ---------------- 小米 / 红米 ----------------
        Entry("xiaomi", "小米 测试菜单",
            "com.android.settings", "com.android.settings.TestingSettings", "*#*#6484#*#*"),
        Entry("xiaomi", "小米 网络调试",
            "com.xiaomi.mi_netspeed", "com.xiaomi.mi_netspeed.MainActivity"),

        // ---------------- OPPO / 一加 / realme ----------------
        Entry("oppo", "OPPO 工程模式",
            "com.oppo.engineermode", "com.oppo.engineermode.EngineerMode", "*#800#"),
        Entry("oneplus", "一加 工程模式",
            "com.oneplus.engineermode", "com.oneplus.engineermode.EngineerMode", "*#800#"),
        Entry("realme", "realme 工程模式",
            "com.realme.engineermode", "com.realme.engineermode.EngineerMode", "*#800#"),

        // ---------------- vivo / iQOO ----------------
        Entry("vivo", "vivo 工程模式",
            "com.vivo.engineermode", "com.vivo.engineermode.EngineerMode", "*#*#4838#*#*"),
        Entry("iqoo", "iQOO 工程模式",
            "com.vivo.engineermode", "com.vivo.engineermode.EngineerMode", "*#*#4838#*#*"),

        // ---------------- Google Tensor / AOSP ----------------
        Entry("google", "Android RadioInfo",
            "com.android.settings", "com.android.settings.RadioInfo", "*#*#4636#*#*"),
        Entry("google", "Android 测试菜单",
            "com.android.settings", "com.android.settings.TestingSettings", "*#*#4636#*#*"),
        Entry("qualcomm", "Android RadioInfo（高通平台）",
            "com.android.settings", "com.android.settings.RadioInfo", "*#*#4636#*#*"),

        // ---------------- 通用兜底 ----------------
        Entry("generic", "Android RadioInfo（AOSP）",
            "com.android.settings", "com.android.settings.RadioInfo", "*#*#4636#*#*"),
        Entry("generic", "系统 RadioInfo（phone 进程）",
            "com.android.phone", "com.android.phone.settings.RadioInfo", "*#*#4636#*#*"),
    )

    private fun expandKeys(vendor: String, brand: String, manufacturer: String): Set<String> {
        val keys = LinkedHashSet<String>()
        fun add(s: String) {
            val k = s.trim().lowercase()
            if (k.isNotEmpty()) keys += k
        }
        add(vendor)
        add(brand)
        add(manufacturer)
        val joined = "${vendor} ${brand} ${manufacturer}".lowercase()
        if (joined.contains("samsung") || joined.contains("exynos")) { keys += "samsung"; keys += "exynos" }
        if (joined.contains("huawei")) { keys += "huawei"; keys += "kirin" }
        if (joined.contains("honor")) { keys += "honor"; keys += "kirin" }
        if (joined.contains("xiaomi") || joined.contains("redmi") || joined.contains("poco")) keys += "xiaomi"
        if (joined.contains("mediatek") || joined.contains("mtk") || joined.contains("dimensity")) keys += "mediatek"
        if (joined.contains("unisoc") || joined.contains("spreadtrum") || joined.contains("sprd")) keys += "unisoc"
        if (joined.contains("qualcomm") || joined.contains("snapdragon") || joined.contains("qcom")) keys += "qualcomm"
        if (joined.contains("oneplus")) keys += "oneplus"
        if (joined.contains("realme")) keys += "realme"
        if (joined.contains("oppo")) keys += "oppo"
        if (joined.contains("vivo") || joined.contains("iqoo")) { keys += "vivo"; keys += "iqoo" }
        if (joined.contains("google") || joined.contains("tensor")) keys += "google"
        return keys
    }

    /** 与该机型相关的入口（芯片厂商/品牌命中的排前面，其余仍保留作为兜底）。 */
    fun forDevice(vendor: String, brand: String = "", manufacturer: String = ""): List<Entry> {
        val keys = expandKeys(vendor, brand, manufacturer)
        val mine = entries.filter { it.vendor in keys }
        val rest = entries.filterNot { it.vendor in keys }
        return (mine + rest).distinctBy { it.pkg + "/" + it.cls }
    }

    /** 兼容旧调用：只按芯片厂商排序。 */
    fun forVendor(vendor: String): List<Entry> = forDevice(vendor)

    fun forDevice(profile: DeviceProfile): List<Entry> = forDevice(profile.vendor, profile.brand, profile.manufacturer)

    /** 是否有包名存在于本机（能启动则说明入口被保留）。 */
    fun isInstalled(ctx: android.content.Context, e: Entry): Boolean = runCatching {
        ctx.packageManager.getPackageInfo(e.pkg, 0)
        true
    }.getOrDefault(false)

    /** 尝试启动，返回第一个成功的入口：先普通 startActivity，被拒后用 root/Shizuku am start。 */
    fun launch(ctx: android.content.Context, vendor: String): Entry? = launchFor(ctx, vendor, "", "")

    fun launchFor(ctx: android.content.Context, vendor: String, brand: String, manufacturer: String): Entry? {
        val appCtx = ctx.applicationContext ?: ctx
        for (e in forDevice(vendor, brand, manufacturer)) {
            if (!isInstalled(appCtx, e)) continue
            val i = android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
                setClassName(e.pkg, e.cls)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { appCtx.startActivity(i); true }.getOrDefault(false)) return e
            if (RootShell.canElevated()) {
                val r = RootShell.run("am start -n ${e.pkg}/${e.cls}", 6_000)
                val txt = (r.out + r.err)
                val denied = txt.contains("Error", true) || txt.contains("Exception") ||
                    txt.contains("Permission Denial", true) || txt.contains("does not exist", true) ||
                    txt.contains("unable to resolve", true)
                if (!denied) return e
            }
        }
        return null
    }

    /** 收集本机所有可用的工程模式入口，供 UI 展示。 */
    fun available(ctx: android.content.Context, vendor: String): List<Entry> =
        forVendor(vendor).filter { isInstalled(ctx, it) }

    fun availableFor(ctx: android.content.Context, vendor: String, brand: String, manufacturer: String): List<Entry> =
        forDevice(vendor, brand, manufacturer).filter { isInstalled(ctx, it) }
}
