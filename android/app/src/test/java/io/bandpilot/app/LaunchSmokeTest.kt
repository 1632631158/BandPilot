package io.bandpilot.app

import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowApplication

/**
 * 启动冒烟测试 —— 在 JVM 上用真实的 Android 框架代码跑一遍新版玻璃 UI 的 MainActivity.onCreate。
 *
 * 覆盖：
 * 1. onCreate 不抛异常（启动不闪退）；
 * 2. 根页面、玻璃顶栏、底部 4 标签导航、Hero 强锁按钮、策略分段控件都在；
 * 3. 逐个点击底部标签，4 个页面都能渲染且内容正确切换；
 * 4. 整页 measure/layout 不抛异常。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LaunchSmokeTest {

    private fun grantRuntimePermissions() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val shadow = Shadow.extract<ShadowApplication>(app)
        shadow.grantPermissions(
            android.Manifest.permission.READ_PHONE_STATE,
            android.Manifest.permission.ACCESS_FINE_LOCATION,
        )
    }

    private fun findTagged(root: View, tag: String): View? {
        if (root.tag == tag) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val r = findTagged(root.getChildAt(i), tag)
                if (r != null) return r
            }
        }
        return null
    }

    private fun containsText(root: View, text: String): Boolean {
        if (root is android.widget.TextView && root.text?.toString()?.contains(text) == true) return true
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                if (containsText(root.getChildAt(i), text)) return true
            }
        }
        return false
    }

    private fun idle() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
    }

    private fun layoutRoot(activity: MainActivity) {
        val decor = activity.window.decorView
        val w = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        val h = View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
        decor.measure(w, h)
        decor.layout(0, 0, 1080, 2400)
    }

    @Test
    fun glassUiLaunches_andAllFourTabsRender() {
        grantRuntimePermissions()

        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        idle()

        val decor = activity.window.decorView as ViewGroup
        val pageHost = findTagged(decor, "page_host")
        assertNotNull("应有页面容器 page_host", pageHost)
        assertNotNull("应有顶栏 header", findTagged(decor, "header"))
        assertNotNull("应有底部导航 bottom_nav", findTagged(decor, "bottom_nav"))
        assertNotNull("应有根权限状态胶囊", findTagged(decor, "root_chip"))

        // 概览页：Hero 强锁按钮 + 策略分段 + 评分环
        val lockBtn = findTagged(decor, "btn_lock_best")
        assertNotNull("概览页应有「强锁最优频段」按钮", lockBtn)
        assertTrue("强锁按钮应可点击", lockBtn!!.isClickable)
        assertTrue("强锁按钮应显示文案", containsText(lockBtn, "强锁最优频段"))
        assertNotNull("应有策略分段控件", findTagged(decor, "strategy_control"))
        assertNotNull("应有评分环", findTagged(decor, "score_ring"))
        assertNotNull("应有恢复默认按钮", findTagged(decor, "btn_restore"))
        assertTrue("页面内容不应为空", (pageHost as ViewGroup).childCount >= 3)

        layoutRoot(activity)
        assertTrue("强锁按钮应有实际高度", lockBtn.height > 0)

        // 切到「频段」页
        findTagged(decor, "tab_1")!!.performClick()
        idle()
        assertTrue("频段页应显示频段排行", containsText(pageHost, "频段排行"))
        assertTrue("频段页应有全部/NR/LTE 过滤", findTagged(pageHost, "filter_ALL") != null)

        // 切到「小区」页
        findTagged(decor, "tab_2")!!.performClick()
        idle()
        assertTrue("小区页应显示设备与诊断", containsText(pageHost, "设备与诊断"))
        assertTrue("小区页应显示通道能力", containsText(pageHost, "锁频通道能力"))

        // 切到「工具」页
        findTagged(decor, "tab_3")!!.performClick()
        idle()
        assertTrue("工具页应显示快捷操作", containsText(pageHost, "快捷操作"))
        assertNotNull("工具页应有主动扫描磁贴", findTagged(pageHost, "act_sweep"))
        assertNotNull("工具页应有导出报告磁贴", findTagged(pageHost, "act_export"))
        assertNotNull("工具页应有运行日志", findTagged(pageHost, "log_view"))

        // 切回「概览」页
        findTagged(decor, "tab_0")!!.performClick()
        idle()
        assertNotNull("切回概览后强锁按钮仍在", findTagged(pageHost, "btn_lock_best"))

        layoutRoot(activity)
        assertEquals("页面容器应保持垂直排列", android.widget.LinearLayout.VERTICAL, (pageHost as android.widget.LinearLayout).orientation)

        controller.pause().stop().destroy()
    }
}
