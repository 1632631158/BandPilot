package io.bandpilot.app.core

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 强锁闭环的健壮性回归：
 *  - 写入前读回、写入、回读校验、重试后重新校验；
 *  - 写入失败 / 重试失败 / 未驻留时恢复自动选网并回读确认；
 *  - 读不到小区且不支持回读时如实失败，不误判成功；
 *  - 通用制式通道明确标注“仅制式级、锁不到具体频段”。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StrongLockTest {

    private lateinit var tables: BandTables
    private lateinit var engine: Engine

    private class FakeBackend(
        private val applyResults: ArrayDeque<OpResult> = ArrayDeque(),
        private val verifyResults: ArrayDeque<Boolean?> = ArrayDeque(),
        private val restored: Boolean? = true,
        private val clearOk: Boolean = true,
    ) : BandBackend {
        override val id = "fake"
        override val title = "Fake AT"
        var applyCalls = 0
        var clearCalls = 0

        override fun probe() = ProbeResult(true, "fake probe ok")
        override fun apply(lte: Set<Int>, nr: Set<Int>): OpResult {
            applyCalls++
            return applyResults.removeFirstOrNull() ?: OpResult(true, "OK")
        }
        override fun clear(): OpResult {
            clearCalls++
            return if (clearOk) OpResult(true, "cleared") else OpResult(false, "clear failed")
        }
        override fun verify(lte: Set<Int>, nr: Set<Int>): Boolean? =
            verifyResults.removeFirstOrNull()
        override fun readCurrent(): String = "LTE 自动(全频段) · NR 自动(全频段)"
        override fun verifyRestored(): Boolean? = restored
    }

    private fun plan() = LockPlan(
        strategy = LockStrategy.BALANCED,
        carrierName = "中国移动",
        generic = false,
        nrPrimary = 41,
        nrBands = listOf(41, 28),
        ltePrimary = 41,
        lteBands = listOf(41, 3),
        primaryScore = 80.0,
        primaryRole = "容量层",
        primaryBw = 100,
        primaryName = "n41",
        measuredMbps = null,
        reason = "test",
    )

    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        tables = BandTables.get(app)
        engine = Engine(app)
    }

    @Test
    fun writeFailure_restoresAutoAndReportsFailure() = runBlocking {
        val b = FakeBackend(applyResults = ArrayDeque(listOf(OpResult(false, "AT 返回 ERROR"))))
        val out = engine.strongLock(tables, b, plan(), settleMs = 0, pollMs = 0)
        assertFalse("写入失败必须如实失败", out.ok)
        assertEquals("写入失败后必须恢复自动选网", 1, b.clearCalls)
        assertTrue(out.note.contains("后端写入失败"))
        assertTrue("应说明恢复结果", out.note.contains("已恢复自动选网"))
        assertTrue("应有写入前读回步骤", out.steps.any { it.contains("写入前读回") })
        assertTrue("应标注频段级强锁", out.steps.any { it.contains("频段级强锁") })
    }

    @Test
    fun readbackMismatch_retryThenConsistent_isVerifiedSuccess() = runBlocking {
        val b = FakeBackend(
            applyResults = ArrayDeque(listOf(OpResult(true, "OK"), OpResult(true, "OK"))),
            verifyResults = ArrayDeque(listOf(false, true)),
        )
        // 无小区时以回读校验为准：重试后回读一致 → 成功且 verified=true
        val out = engine.strongLock(tables, b, plan(), settleMs = 0, pollMs = 0)
        assertTrue("重试后回读一致应成功", out.ok)
        assertTrue("verified 应反映重试后的回读结果", out.verified)
        assertEquals("应写入两次（首次 + 重试）", 2, b.applyCalls)
        assertEquals("成功时不应执行清空恢复", 0, b.clearCalls)
        assertTrue(out.steps.any { it.contains("回读校验一致") })
    }

    @Test
    fun readbackStillMismatch_andNoCells_restoresAuto() = runBlocking {
        val b = FakeBackend(
            applyResults = ArrayDeque(listOf(OpResult(true, "OK"), OpResult(true, "OK"))),
            verifyResults = ArrayDeque(listOf(false, false)),
        )
        val out = engine.strongLock(tables, b, plan(), settleMs = 0, pollMs = 0)
        assertFalse("回读仍不一致且无小区佐证时不应报成功", out.ok)
        assertEquals("应尝试一次重试写入", 2, b.applyCalls)
        assertEquals("无法确认驻留时必须恢复自动选网", 1, b.clearCalls)
        assertTrue(out.note.contains("未驻留到目标频段"))
        assertTrue(out.note.contains("已恢复自动选网"))
    }

    @Test
    fun noCellsAndNoReadback_doesNotClaimSuccess() = runBlocking {
        val b = FakeBackend(
            applyResults = ArrayDeque(listOf(OpResult(true, "OK"))),
            verifyResults = ArrayDeque(listOf(null)),
        )
        val out = engine.strongLock(tables, b, plan(), settleMs = 0, pollMs = 0)
        assertFalse("读不到小区且通道无法回读时不应误判成功", out.ok)
        assertEquals("必须恢复自动选网", 1, b.clearCalls)
        assertTrue("应如实说明无法确认驻留", out.steps.any { it.contains("无法确认驻留状态") })
    }

    @Test
    fun restoreVerificationFailure_isReportedHonestly() = runBlocking {
        val b = FakeBackend(
            applyResults = ArrayDeque(listOf(OpResult(false, "AT 返回 ERROR"))),
            restored = false,
        )
        val out = engine.strongLock(tables, b, plan(), settleMs = 0, pollMs = 0)
        assertFalse(out.ok)
        assertTrue("恢复后回读仍有限制要如实报告", out.note.contains("回读仍显示存在频段限制"))
    }

    @Test
    fun modeBackend_isLabeledRatOnlyAndDoesNotPretendBandLock() = runBlocking {
        val mb = ModeBackend()
        val out = engine.strongLock(tables, mb, plan(), settleMs = 0, pollMs = 0)
        assertFalse("无特权时制式写入应如实失败", out.ok)
        assertTrue(out.steps.any { it.contains("仅制式级") })
        assertTrue(out.steps.any { it.contains("锁不到具体频段") })
        assertTrue("失败后应尝试恢复自动制式", out.steps.any { it.contains("恢复自动") })
    }
}
