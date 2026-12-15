package io.bandpilot.app

import android.app.Activity
import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ProgressBar
import androidx.test.core.app.ApplicationProvider
import io.bandpilot.app.ui.LaunchPoster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowApplication
import org.robolectric.shadows.ShadowDialog
import java.time.Duration

/** 启动海报弹窗：5 秒精准倒计时 + 进度条 + 跳过 + X + 点击外部关闭。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class LaunchPosterTest {

    private fun grant() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadow.extract<ShadowApplication>(app).grantPermissions(
            android.Manifest.permission.READ_PHONE_STATE,
            android.Manifest.permission.ACCESS_FINE_LOCATION,
        )
    }

    private fun findTagged(root: View, tag: String): View? {
        if (root.tag == tag) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) findTagged(root.getChildAt(i), tag)?.let { return it }
        return null
    }

    private fun launch(): MainActivity {
        grant()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        return controller.get()
    }

    @Test
    fun posterShowsCountdown_autoDismissesAt5Seconds() {
        launch()
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("启动后应出现海报弹窗", dialog)
        assertTrue("海报弹窗应在显示中", dialog.isShowing)
        val root = dialog.window!!.decorView
        assertNotNull("海报图片视图应存在", findTagged(root, "poster_image"))
        val close = findTagged(root, "poster_close")
        assertNotNull("应有可点击的 X 关闭按钮", close)
        assertTrue(close!!.isClickable)
        val cd = findTagged(root, "poster_countdown") as? android.widget.TextView
        assertNotNull("应显示倒计时文字", cd)
        assertEquals("初始倒计时应为 5 秒", "5 秒后自动关闭", cd!!.text.toString())
        val skip = findTagged(root, "poster_skip")
        assertNotNull("倒计时旁应有「跳过」按钮", skip)
        assertTrue("跳过按钮应可点击", skip!!.isClickable)
        val progress = findTagged(root, "poster_progress") as? ProgressBar
        assertNotNull("应有倒计时进度条", progress)
        assertTrue("初始进度条应接近满格", progress!!.progress >= 800)

        // 进度条每 5ms 对应 1/1000；先记录首次断言时剩余的毫秒数，之后按此校验，避免把测试框架启动耗时算进倒计时。
        val startRemainingMs = progress.progress * 5L
        assertTrue("首次断言时剩余时间应在 3.5~5 秒之间", startRemainingMs in 3500L..5000L)
        fun expectText(remainingMs: Long): String = "${((remainingMs + 999L) / 1000L).coerceAtLeast(1L)} 秒后自动关闭"

        // 1 秒后倒计时按真实剩余时间刷新，弹窗仍在
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))
        assertTrue("1 秒时不应提前消失", dialog.isShowing)
        assertEquals(expectText(startRemainingMs - 1000L), cd.text.toString())
        assertTrue("进度条应随时间缩短", progress.progress < 1000)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))
        assertTrue("2 秒时不应提前消失", dialog.isShowing)
        assertEquals(expectText(startRemainingMs - 2000L), cd.text.toString())
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))
        assertTrue("3 秒时不应提前消失", dialog.isShowing)
        assertEquals(expectText(startRemainingMs - 3000L), cd.text.toString())
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(1000))
        assertTrue("4 秒时不应提前消失", dialog.isShowing)
        assertEquals("4 秒后或最后 1 秒内应显示 1 秒", "1 秒后自动关闭", cd.text.toString())

        // 接近 deadline 时仍保持显示；再跨过 deadline 才关闭。
        val remainingNowMs = progress.progress * 5L
        assertTrue("最后阶段剩余时间应大于 0", remainingNowMs > 0L)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis((remainingNowMs - 100L).coerceAtLeast(1L)))
        assertTrue("到达 deadline 前不得提前关闭", dialog.isShowing)
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500L))
        assertFalse("越过 deadline 后应自动关闭", dialog.isShowing)
    }

    @Test
    fun posterSkipButtonDismissesImmediately() {
        launch()
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull(dialog)
        assertTrue(dialog.isShowing)
        val skip = findTagged(dialog.window!!.decorView, "poster_skip")!!
        skip.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse("点击「跳过」应立即关闭弹窗并继续", dialog.isShowing)
    }

    @Test
    fun posterCloseButtonDismissesImmediately() {
        launch()
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull(dialog)
        assertTrue(dialog.isShowing)
        val close = findTagged(dialog.window!!.decorView, "poster_close")!!
        close.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse("点击 X 应立即关闭弹窗", dialog.isShowing)
    }

    @Test
    fun posterOutsideTapDismissesImmediately() {
        launch()
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull(dialog)
        assertTrue(dialog.isShowing)
        val root = findTagged(dialog.window!!.decorView, "poster_root")!!
        root.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse("点击海报外部应立即关闭弹窗", dialog.isShowing)
    }

    @Test
    fun posterDismissCallbackRunsExactlyOnce() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        var calls = 0
        val dialog = LaunchPoster.show(activity) { calls++ }
        assertNotNull(dialog)
        assertTrue(dialog!!.isShowing)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val skip = findTagged(dialog.window!!.decorView, "poster_skip")!!
        skip.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse(dialog.isShowing)
        // 超时定时器已被移除，之后推进 6 秒不应再次触发回调
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(6000))
        assertEquals("关闭后的自动继续回调只应触发一次", 1, calls)
    }
}
