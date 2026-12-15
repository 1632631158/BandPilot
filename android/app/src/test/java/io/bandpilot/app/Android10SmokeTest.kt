package io.bandpilot.app

import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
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

/** Android 10（API 29）兼容冒烟测试：minSdk 29 下启动、弹窗、四页切换、下发基站卡片均正常。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [29], qualifiers = "w393dp-h851dp-xxhdpi")
class Android10SmokeTest {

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

    private fun containsText(root: View, text: String): Boolean {
        if (root is android.widget.TextView && root.text?.toString()?.contains(text) == true) return true
        if (root is ViewGroup) for (i in 0 until root.childCount) if (containsText(root.getChildAt(i), text)) return true
        return false
    }

    @Test
    fun android10_launches_showsPoster_andAllPagesWork() {
        grant()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        // 海报弹窗在 Android 10 上也能展示并能点 X 立即关闭
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("Android 10 启动后应弹出海报", dialog)
        assertTrue(dialog.isShowing)
        val close = findTagged(dialog.window!!.decorView, "poster_close")
        assertNotNull("海报应有 X 关闭按钮", close)
        close!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertFalse("点 X 应立即关闭海报", dialog.isShowing)

        val decor = activity.window.decorView
        val pageHost = findTagged(decor, "page_host")
        assertNotNull(pageHost)
        assertNotNull("概览页强锁按钮应存在", findTagged(decor, "btn_lock_best"))
        assertNotNull("策略分段控件应存在", findTagged(decor, "strategy_control"))

        findTagged(decor, "tab_2")!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("小区页应包含新增的下发基站信息卡片", containsText(pageHost as View, "下发基站信息"))
        assertTrue("小区页应包含设备与诊断", containsText(pageHost, "设备与诊断"))
        assertTrue("小区页应包含锁频通道能力", containsText(pageHost, "锁频通道能力"))

        findTagged(decor, "tab_1")!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("频段页正常", containsText(pageHost, "频段排行"))

        findTagged(decor, "tab_3")!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("工具页正常", containsText(pageHost, "快捷操作"))

        findTagged(decor, "tab_0")!!.performClick()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(findTagged(pageHost, "btn_lock_best"))

        // 整页 measure/layout 不抛异常（Android 10 上无 RenderEffect，走半透明玻璃降级）
        val w = activity.resources.displayMetrics.widthPixels
        val h = activity.resources.displayMetrics.heightPixels
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        controller.pause().stop().destroy()
    }
}
