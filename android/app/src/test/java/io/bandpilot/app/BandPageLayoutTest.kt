package io.bandpilot.app

import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import io.bandpilot.app.core.BandTables
import org.junit.Assert.assertEquals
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

/**
 * 频段排行页回归测试：页面在首帧布局前就完成 render（快速切页/异步刷新）时，
 * 仍须按内容高度测量三张卡片并渲染出频段行，不能出现第一张卡片吃满整屏、
 * 后续卡片高度为 0 的整页空白（ScrollView.isFillViewport 曾引发的线上问题）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class BandPageLayoutTest {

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

    private fun collectTexts(v: View, out: MutableList<String>) {
        if (v is TextView && !v.text.isNullOrBlank()) out += v.text.toString()
        if (v is ViewGroup) for (i in 0 until v.childCount) collectTexts(v.getChildAt(i), out)
    }

    private fun setField(target: Any, name: String, value: Any?) {
        val f = target.javaClass.getDeclaredField(name)
        f.isAccessible = true
        f.set(target, value)
    }

    @Test
    fun bandsPage_firstLayoutBeforeMeasure_stillRendersRows() {
        grant()
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        val tables = BandTables.get(activity)
        val cucc = tables.carriers.first { it.id == "cucc" }

        // 模拟快速切页/首帧前刷新：在 decor 首次 measure 之前完成频段页 render。
        setField(activity, "carrier", cucc)
        setField(activity, "detectedCarrier", cucc)
        setField(activity, "loadedOnce", true)
        setField(activity, "bandFilter", "NR")
        setField(activity, "tab", 1)
        val render = MainActivity::class.java.getDeclaredMethod("render", Boolean::class.javaPrimitiveType)
        render.isAccessible = true
        render.invoke(activity, false)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val decor = activity.window.decorView
        val w = activity.resources.displayMetrics.widthPixels
        val h = activity.resources.displayMetrics.heightPixels
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, w, h)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        val page = findTagged(decor, "page_host")
        assertNotNull("应有 page_host", page)
        val pageGroup = page as ViewGroup
        assertEquals("频段页应有控制卡、排行卡、评分说明卡三张卡片", 3, pageGroup.childCount)
        for (i in 0 until pageGroup.childCount) {
            assertTrue("第 $i 张卡片应有实际高度，实际 ${pageGroup.getChildAt(i).height}", pageGroup.getChildAt(i).height > 0)
        }
        val texts = ArrayList<String>()
        collectTexts(page, texts)
        val joined = texts.joinToString("\n")
        assertTrue("中国联通 NR 排行应包含 n78，实际文本：$joined", joined.contains("n78"))
        assertTrue("中国联通 NR 排行应包含 n8", joined.contains("n8"))
        assertTrue("中国联通 NR 排行应包含 n1", joined.contains("n1"))
        assertTrue("应显示综合分列", joined.contains("综合分"))
        controller.pause().stop().destroy()
    }
}
