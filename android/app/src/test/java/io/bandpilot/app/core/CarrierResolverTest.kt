package io.bandpilot.app.core

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 多源运营商识别：大陆四大运营商 / 3 位 MNC / 优先级 / 漫游标注 / 虚商 / 通用兜底。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CarrierResolverTest {

    private lateinit var tables: BandTables

    @Before
    fun setUp() {
        tables = BandTables.get(ApplicationProvider.getApplicationContext<Application>())
    }

    private fun resolve(
        sim: Pair<String, String>? = null,
        net: Pair<String, String>? = null,
        cell: Pair<String, String>? = null,
        simName: String? = null,
        netName: String? = null,
        spn: String? = null,
        cid: String? = null,
    ) = CarrierResolver.resolve(tables, sim, net, cell, simName, netName, spn, cid)

    @Test
    fun chinaBigFour_byPlmn() {
        assertEquals("cmcc", resolve(sim = "460" to "00").carrier?.id)
        assertEquals("cucc", resolve(sim = "460" to "01").carrier?.id)
        assertEquals("cucc", resolve(sim = "460" to "06").carrier?.id)
        assertEquals("ctcc", resolve(sim = "460" to "11").carrier?.id)
        assertEquals("cbng", resolve(sim = "460" to "15").carrier?.id)
        // MNC 缺前导零时也能正确识别
        assertEquals("cmcc", resolve(sim = "460" to "0").carrier?.id)
    }

    @Test
    fun threeDigitMnc_keepsRawPlmn() {
        val m = resolve(sim = "310" to "160")
        assertEquals("tmobile_us", m.carrier?.id)
        assertEquals("310160", m.plmn)
        assertTrue(m.basis.contains("SIM PLMN"))
        assertEquals(96, m.confidence)
    }

    @Test
    fun priority_simOverNetOverCell_andRoamingNote() {
        val simWins = resolve(sim = "460" to "00", net = "460" to "01", cell = "460" to "11")
        assertEquals("cmcc", simWins.carrier?.id)
        assertEquals("SIM", simWins.basis.take(3).uppercase())
        assertTrue("SIM 与服务网络不同应提示漫游", simWins.notes.contains("漫游"))

        val netWins = resolve(sim = null, net = "460" to "01", cell = "460" to "11")
        assertEquals("cucc", netWins.carrier?.id)
        assertTrue(netWins.basis.contains("网络 PLMN"))

        val cellWins = resolve(cell = "460" to "11")
        assertEquals("ctcc", cellWins.carrier?.id)
        assertTrue(cellWins.basis.contains("服务小区"))
        assertEquals(84, cellWins.confidence)
    }

    @Test
    fun virtualOperatorAnnotated() {
        val m = resolve(sim = "460" to "01", spn = "小米移动", simName = "小米移动")
        assertEquals("cucc", m.carrier?.id)
        assertEquals("小米移动", m.mvnoName)
        assertTrue(m.fullBasis().contains("虚拟运营商"))
        assertEquals("阿里通信", CarrierResolver.matchMvno("阿里通信"))
        assertEquals("京东通信", CarrierResolver.matchMvno("JINGDONG COMMUNICATION"))
        assertNull(CarrierResolver.matchMvno("China Mobile", "CHINA UNICOM"))
    }

    @Test
    fun nameFallbackAndUnknownPlmn() {
        val bySpn = resolve(spn = "CHINA TELECOM")
        assertEquals("ctcc", bySpn.carrier?.id)
        assertTrue(bySpn.basis.contains("SPN"))

        val unknown = resolve(sim = "999" to "99")
        assertNull(unknown.carrier)
        assertEquals(20, unknown.confidence)
        assertTrue(unknown.basis.contains("未收录"))
        assertEquals("99999", unknown.plmn)
    }
}
