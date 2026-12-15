package io.bandpilot.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 芯片/基带识别目录的纯 JVM 测试（骁龙 / 联发科 / 猎户座 / 麒麟 / 展锐 / Tensor / Apple A）。 */
class DeviceCatalogTest {

    @Test
    fun snapdragonCodenameMapping() {
        val s = SocCatalog.match("sm8650")!!
        assertEquals("qualcomm", s.vendor)
        assertEquals("骁龙 8 Gen 3", s.name)
        assertEquals("qualcomm", s.basebandVendor)
        assertEquals(true, s.fiveG)

        assertEquals("骁龙 8 Gen 1", SocCatalog.match("SM8450-AB")?.name)
        assertEquals("骁龙 888", SocCatalog.match("lahaina")?.name)
        assertEquals("骁龙 865", SocCatalog.match("kona")?.name)
        assertEquals("骁龙 695", SocCatalog.match("holi")?.name)
        assertEquals("骁龙 680 / 685", SocCatalog.match("sm6225")?.name)
        assertEquals(false, SocCatalog.match("sm6225")?.fiveG)
    }

    @Test
    fun mediatekDimensityAndHelio() {
        val d = SocCatalog.match("MT6989")!!
        assertEquals("mediatek", d.vendor)
        assertEquals("天玑 9300 / 9300+", d.name)
        assertEquals(true, d.fiveG)
        assertEquals("天玑 9200 / 9200+", SocCatalog.match("mt6985")?.name)
        assertEquals("天玑 9000 / 9000+", SocCatalog.match("MT6983")?.name)
        assertEquals("Helio G99", SocCatalog.match("mt6789")?.name)
        assertEquals(false, SocCatalog.match("MT6762")?.fiveG)
        // Android 10 老机常见：ro.board.platform=mt6765，ro.hardware=mt6765
        assertEquals("Helio P35 / G35", SocCatalog.match("mt6765")?.name)
    }

    @Test
    fun exynosMapping() {
        assertEquals("Exynos 2400", SocCatalog.match("exynos2400")?.name)
        assertEquals("exynos", SocCatalog.match("s5e9945")?.vendor)
        assertEquals("Exynos 2200", SocCatalog.match("exynos2200")?.name)
        assertEquals("Exynos 1380", SocCatalog.match("s5e8845")?.name)
        assertEquals(false, SocCatalog.match("exynos7904")?.fiveG)
    }

    @Test
    fun kirinAndHuaweiModem() {
        val k = SocCatalog.match("kirin9000s")!!
        assertEquals("kirin", k.vendor)
        assertEquals("麒麟 9000S", k.name)
        assertEquals("balong", k.basebandVendor)
        assertEquals("麒麟 990", SocCatalog.match("Kirin 990")?.name)
        assertEquals("麒麟 980", SocCatalog.match("kirin 980")?.name)
        assertEquals("麒麟 650", SocCatalog.match("hi6250")?.name)
    }

    @Test
    fun unisocAndGoogleTensor() {
        assertEquals("展锐唐古拉 T820", SocCatalog.match("T820")?.name)
        assertEquals("unisoc", SocCatalog.match("t606")?.vendor)
        assertEquals("展锐 SC9863A", SocCatalog.match("sc9863a")?.name)
        assertEquals("展锐 UDX710 5G", SocCatalog.match("udx710")?.name)
        assertEquals(true, SocCatalog.match("t820")?.fiveG)

        assertEquals("Google Tensor G3", SocCatalog.match("zuma")?.name)
        assertEquals("google", SocCatalog.match("gs201")?.vendor)
        assertEquals(true, SocCatalog.match("gs301")?.fiveG)
    }

    @Test
    fun appleASeriesCatalog() {
        assertEquals("Apple A18 Pro", SocCatalog.match("A18 Pro")?.name)
        assertEquals("Apple A17 Pro", SocCatalog.match("a17pro")?.name)
        assertEquals("Apple A16 Bionic", SocCatalog.match("a16")?.name)
        assertEquals("apple", SocCatalog.match("a15")?.vendor)
        assertEquals("Apple A12 Bionic", SocCatalog.match("A12")?.name)
        assertEquals(false, SocCatalog.match("a12")?.fiveG)
        assertEquals(true, SocCatalog.match("a15")?.fiveG)
    }

    @Test
    fun basebandStringInference() {
        assertEquals("qualcomm", SocCatalog.vendorFromBaseband("MPSS.HI.4.0.1-00001"))
        assertEquals("mediatek", SocCatalog.vendorFromBaseband("MOLY.LR12A.R3.MP.V1.0"))
        assertEquals("samsung", SocCatalog.vendorFromBaseband("SHANNON330_190904"))
        assertEquals("balong", SocCatalog.vendorFromBaseband("21C20B396S000C000"))
        assertNull(SocCatalog.vendorFromBaseband(""))
    }

    @Test
    fun unknownAndGenericFallbacks() {
        assertNull(SocCatalog.match(""))
        assertNull(SocCatalog.match("totally-unknown-platform"))
        val g = SocCatalog.match("Qualcomm Technologies")!!
        assertEquals("qualcomm", g.vendor)
        assertTrue(SocCatalog.match("samsung exynos something")?.vendor == "exynos")
        // 短 token 不应误伤：sunny 里没有独立的 sun
        assertNull(SocCatalog.match("sunny"))
    }
}
