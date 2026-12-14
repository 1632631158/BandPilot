package io.bandpilot.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Quectel 回读解析的纯 JVM 测试（不依赖 Android 运行时）。 */
class AtParseTest {

    @Test
    fun parsesLteBandList() {
        val r = "+QNWPREFCFG: \"lte_band\",3:41\r\n\r\nOK\r\n"
        assertEquals(setOf(3, 41), AtBackend.parseBandSet(r, "lte_band"))
    }

    @Test
    fun parsesZeroAsEmptySet() {
        val r = "+QNWPREFCFG: \"nr5g_band\",0\r\n\r\nOK\r\n"
        assertEquals(emptySet<Int>(), AtBackend.parseBandSet(r, "nr5g_band"))
    }

    @Test
    fun nsaLineDoesNotShadowNrQuery() {
        // 回显里同时包含 nsa_nr5g_band 与 nr5g_band 时，必须精确命中 "nr5g_band"
        val r = "+QNWPREFCFG: \"nsa_nr5g_band\",78\r\n+QNWPREFCFG: \"nr5g_band\",41:79\r\n\r\nOK\r\n"
        assertEquals(setOf(41, 79), AtBackend.parseBandSet(r, "nr5g_band"))
    }

    @Test
    fun quotedOrSpacedFormatsStillParse() {
        assertEquals(setOf(1, 3, 8), AtBackend.parseBandSet("+QNWPREFCFG: \"lte_band\", 1:3:8", "lte_band"))
    }

    @Test
    fun garbageReturnsNull() {
        assertNull(AtBackend.parseBandSet("", "lte_band"))
        assertNull(AtBackend.parseBandSet("ERROR\r\n", "lte_band"))
        assertNull(AtBackend.parseBandSet("+QNWPREFCFG: \"lte_band\",\r\n", "lte_band"))
    }
}
