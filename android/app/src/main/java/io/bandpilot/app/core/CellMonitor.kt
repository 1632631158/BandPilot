package io.bandpilot.app.core

import android.content.Context
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager

/**
 * 小区测量。读的是系统已缓存的小区列表（allCellInfo），不做主动搜网，
 * 因此不需要 MODIFY_PHONE_STATE，root 与非 root 都能用。
 */
class CellMonitor(private val ctx: Context) {

    private val tm: TelephonyManager? =
        runCatching { ctx.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager }.getOrNull()

    fun snapshot(tables: BandTables): List<CellSample> {
        val tm = tm ?: return emptyList()
        val list: List<CellInfo> = runCatching { tm.allCellInfo }.getOrNull() ?: return emptyList()
        return list.mapNotNull { parse(it, tables) }.sortedWith(
            compareByDescending<CellSample> { it.rsrp ?: -999 }.thenBy { it.rat }
        )
    }

    private fun parse(ci: CellInfo, t: BandTables): CellSample? = runCatching {
        when (ci) {
            is CellInfoLte -> {
                val id = ci.cellIdentity
                val earfcn = id.earfcn
                val band = Arfcn.lteBandOf(earfcn, t.lte)
                val ss = ci.cellSignalStrength
                CellSample(
                    rat = "LTE",
                    band = band?.b,
                    bandInferred = band != null,
                    arfcn = earfcn,
                    mhz = band?.let { Arfcn.lteToMhz(earfcn, it) },
                    rsrp = ss.rsrp.takeIf { it != Int.MAX_VALUE && it < 0 },
                    rsrq = ss.rsrq.takeIf { it != Int.MAX_VALUE && it < 0 },
                    sinr = ss.rssnr.takeIf { it != Int.MAX_VALUE },
                    level = ss.level,
                    pci = id.pci.takeIf { it >= 0 },
                )
            }

            is CellInfoNr -> {
                val id = ci.cellIdentity as? android.telephony.CellIdentityNr
                val arfcn = id?.nrarfcn ?: 0
                // CellIdentityNr.getBands() 是权威值；为空时才用 ARFCN 反推
                val declared = runCatching { id?.bands?.toList() ?: emptyList<Int>() }.getOrDefault(emptyList())
                val band = declared.firstOrNull()
                    ?: Arfcn.nrBandOf(arfcn, t.nr)?.b
                val ss = ci.cellSignalStrength
                val ssrp = (ss as? CellSignalStrengthNr)?.ssRsrp
                val ssrq = (ss as? CellSignalStrengthNr)?.ssRsrq
                val ssinr = runCatching { (ss as? CellSignalStrengthNr)?.ssSinr }.getOrNull()
                CellSample(
                    rat = "NR",
                    band = band,
                    bandInferred = declared.isEmpty(),
                    arfcn = arfcn.takeIf { it > 0 },
                    mhz = arfcn.takeIf { it > 0 }?.let { Arfcn.nrToMhz(it) },
                    rsrp = ssrp?.takeIf { it < 0 },
                    rsrq = ssrq?.takeIf { it < 0 },
                    sinr = ssinr?.takeIf { it > -100 },
                    level = ss.level,
                    pci = id?.pci?.takeIf { it >= 0 },
                )
            }

            is CellInfoWcdma -> {
                val id = ci.cellIdentity
                val ss = ci.cellSignalStrength
                CellSample(
                    rat = "WCDMA", band = null, arfcn = id.uarfcn,
                    mhz = null,
                    rsrp = ss.dbm.takeIf { it != Int.MAX_VALUE && it < 0 },
                    rsrq = null, sinr = null, level = ss.level, pci = id.psc.takeIf { it >= 0 },
                )
            }

            is CellInfoGsm -> {
                val id = ci.cellIdentity
                val ss = ci.cellSignalStrength
                CellSample(
                    rat = "GSM", band = null, arfcn = id.arfcn, mhz = null,
                    rsrp = ss.dbm.takeIf { it != Int.MAX_VALUE && it < 0 },
                    rsrq = null, sinr = null, level = ss.level, pci = null,
                )
            }

            else -> null
        }
    }.getOrNull()

    /** 判断是否具备读小区信息的运行时权限与定位开关。 */
    fun permissionState(): Pair<Boolean, String> {
        val fine = ctx.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val phone = ctx.checkSelfPermission(android.Manifest.permission.READ_PHONE_STATE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        val locOn = runCatching {
            val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as android.location.LocationManager
            lm.isLocationEnabled
        }.getOrDefault(false)
        return when {
            !phone -> false to "缺少电话状态权限"
            !fine -> false to "缺少精确定位权限（读小区信息必需）"
            !locOn -> false to "系统定位开关未开启（读小区信息必需）"
            else -> true to "正常"
        }
    }

    /** 当前注册网络类型字符串。 */
    fun networkType(): String {
        val t = tm ?: return "?"
        return runCatching {
            when (t.dataNetworkType) {
                TelephonyManager.NETWORK_TYPE_NR -> "NR"
                TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
                TelephonyManager.NETWORK_TYPE_HSPAP, TelephonyManager.NETWORK_TYPE_HSPA,
                TelephonyManager.NETWORK_TYPE_HSDPA, TelephonyManager.NETWORK_TYPE_HSUPA,
                TelephonyManager.NETWORK_TYPE_UMTS -> "WCDMA"
                TelephonyManager.NETWORK_TYPE_EDGE, TelephonyManager.NETWORK_TYPE_GPRS -> "GSM"
                TelephonyManager.NETWORK_TYPE_UNKNOWN -> "UNKNOWN"
                else -> "OTHER"
            }
        }.getOrDefault("?")
    }

    /** 当前 PLMN（MCC+MNC），用于运营商识别。 */
    fun plmn(): Pair<String, String>? {
        val t = tm ?: return null
        val op = runCatching { t.networkOperator }.getOrNull()
        if (op.isNullOrBlank() || op.length < 5) return null
        return op.substring(0, 3) to op.substring(3)
    }

    fun operatorName(): String? = runCatching { tm?.networkOperatorName }.getOrNull()
    fun simOperatorName(): String? = runCatching { tm?.simOperatorName }.getOrNull()
    fun simPlmn(): Pair<String, String>? {
        val op = runCatching { tm?.simOperator }.getOrNull() ?: return null
        if (op.length < 5) return null
        return op.substring(0, 3) to op.substring(3)
    }
    fun isRoaming(): Boolean = runCatching { tm?.isNetworkRoaming ?: false }.getOrDefault(false)
}
