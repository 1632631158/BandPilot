package io.bandpilot.app.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

/**
 * 启动首页海报弹窗：展示 assets/launch_poster.png。
 *
 * 交互与计时：
 *  - 初始显示 5 秒倒计时，按系统单调时钟 deadline 精确扣减，倒计时结束自动关闭并继续后续流程；
 *  - 控制条放在海报卡片**下方**的独立底栏里（含进度条），不再覆盖海报底部的感谢语；
 *  - 倒计时旁提供「跳过」按钮，右上角提供「X」，点海报外或按返回键也可立即关闭；
 *  - 出现时带轻微淡入 + 缩放动效，关闭时清理全部定时任务，回调只触发一次。
 * 只新增这一个浮层，不改动任何现有页面 UI。
 */
object LaunchPoster {

    const val ASSET = "launch_poster.png"
    const val MAX_DURATION_MS = 5000L

    fun show(ctx: Context, maxDurationMs: Long = MAX_DURATION_MS, onDismiss: (() -> Unit)? = null): Dialog? {
        val activity = ctx as? Activity ?: return null
        if (activity.isFinishing) return null
        val dm = activity.resources.displayMetrics
        val bytes = runCatching { activity.applicationContext.assets.open(ASSET).use { it.readBytes() } }.getOrNull()
            ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val ratio = bounds.outWidth.toFloat() / bounds.outHeight.toFloat()
        val density = dm.density

        // 底栏（倒计时 + 跳过）固定在海报下方的独立区域；整体最高 86% 屏高，平板封顶 520dp 宽。
        val maxW = minOf(dm.widthPixels * 0.92f, 520f * density).toInt().coerceAtLeast(1)
        val footerH = (60f * density).toInt().coerceAtLeast(12)
        val maxTotalH = (dm.heightPixels * 0.86f).toInt().coerceAtLeast(1)
        val maxImageH = (maxTotalH - footerH).coerceAtLeast(1)
        var w = maxW
        var h = (w / ratio).toInt()
        if (h > maxImageH) {
            h = maxImageH
            w = (h * ratio).toInt()
        }
        val radiusPx = 22f * density
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

        val totalMs = maxDurationMs.coerceIn(300L, MAX_DURATION_MS)
        val initialSec = ((totalMs + 999L) / 1000L).toInt()
        val gold = Color.parseColor("#FFD36A")
        val navy = Color.parseColor("#06122B")

        val root = FrameLayout(activity).apply { tag = "poster_root" }
        val card = FrameLayout(activity).apply {
            tag = "poster_card"
            isClickable = true
            elevation = 18f * density
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = radiusPx
                setColor(navy)
            }
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                }
            }
        }
        val content = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val iv = ImageView(activity).apply {
            tag = "poster_image"
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageBitmap(bitmap)
            contentDescription = "BandPilot 启动海报：爷爷确诊肺癌晚期治疗求助与赞赏码"
        }
        content.addView(iv, LinearLayout.LayoutParams(w, h))

        // --- 底栏：倒计时进度 + 倒计时文字 + 「跳过」 ---
        val footer = LinearLayout(activity).apply {
            tag = "poster_footer"
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (2f * density).toInt(), 0, 0)
            setBackgroundColor(Color.parseColor("#FF06122B"))
        }
        val progress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal).apply {
            tag = "poster_progress"
            max = 1000
            progress = 1000
            isIndeterminate = false
            progressTintList = ColorStateList.valueOf(gold)
            progressBackgroundTintList = ColorStateList.valueOf(0x33FFFFFF)
            minimumHeight = (4f * density).toInt().coerceAtLeast(1)
        }
        footer.addView(progress, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, (4f * density).toInt().coerceAtLeast(1)
        ).apply {
            leftMargin = (14f * density).toInt()
            rightMargin = (14f * density).toInt()
            bottomMargin = (4f * density).toInt()
        })

        val bar = LinearLayout(activity).apply {
            tag = "poster_controls"
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((16f * density).toInt(), 0, (8f * density).toInt(), 0)
        }
        val countdown = TextView(activity).apply {
            tag = "poster_countdown"
            textSize = 13f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
            text = "$initialSec 秒后自动关闭"
        }
        bar.addView(countdown, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val skip = TextView(activity).apply {
            tag = "poster_skip"
            contentDescription = "跳过并继续"
            text = "跳过"
            textSize = 13f
            setTextColor(gold)
            typeface = Typeface.DEFAULT_BOLD
            includeFontPadding = false
            gravity = Gravity.CENTER
            isClickable = true
            setPadding((18f * density).toInt(), (8f * density).toInt(), (18f * density).toInt(), (8f * density).toInt())
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 17f * density
                setColor(0x1FFFD36A)
                setStroke((1f * density).toInt().coerceAtLeast(1), 0x80FFD36A.toInt())
            }
        }
        bar.addView(skip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        footer.addView(bar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            (footerH - (12f * density).toInt()).coerceAtLeast(1)
        ))
        content.addView(footer, LinearLayout.LayoutParams(w, footerH))
        card.addView(content, FrameLayout.LayoutParams(w, h + footerH))

        // --- 右上角关闭按钮（只覆盖海报角落的轨道装饰，不挡正文） ---
        val closeSize = (36f * density).toInt().coerceAtLeast(2)
        val close = FrameLayout(activity).apply {
            tag = "poster_close"
            contentDescription = "关闭弹窗"
            isClickable = true
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xC206122B.toInt())
                setStroke((1.2f * density).toInt().coerceAtLeast(1), 0x66FFD36A)
            }
        }
        val iconSize = (15f * density).toInt().coerceAtLeast(1)
        close.addView(IconView(activity, IconView.Kind.CLOSE, 15, Color.WHITE), FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER))
        card.addView(close, FrameLayout.LayoutParams(closeSize, closeSize, Gravity.TOP or Gravity.END).apply {
            topMargin = (10f * density).toInt()
            rightMargin = (10f * density).toInt()
        })
        root.addView(card, FrameLayout.LayoutParams(w, h + footerH, Gravity.CENTER))

        val dialog = Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        dialog.window?.let { win ->
            win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            win.attributes = win.attributes.apply {
                dimAmount = 0.62f
                gravity = Gravity.CENTER
            }
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        }
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)

        val handler = Handler(Looper.getMainLooper())
        var deadline = 0L
        var lastShownSec = initialSec
        var dismissed = false
        var notified = false

        val dismissNow = {
            if (!dismissed) {
                dismissed = true
                handler.removeCallbacksAndMessages(null)
                runCatching { if (dialog.isShowing) dialog.dismiss() }
            }
        }
        val tick = object : Runnable {
            override fun run() {
                if (!dialog.isShowing || dismissed) return
                val now = SystemClock.uptimeMillis()
                val remaining = (deadline - now).coerceAtLeast(0L)
                val sec = ((remaining + 999L) / 1000L).toInt()
                if (sec != lastShownSec) {
                    lastShownSec = sec
                    countdown.text = if (sec > 0) "$sec 秒后自动关闭" else "即将关闭"
                }
                progress.progress = ((remaining.toFloat() / totalMs.toFloat()) * 1000f).toInt().coerceIn(0, 1000)
                if (remaining <= 0L) {
                    dismissNow()
                } else {
                    handler.postAtTime(this, minOf(now + 100L, deadline))
                }
            }
        }
        close.setOnClickListener { dismissNow() }
        skip.setOnClickListener { dismissNow() }
        card.setOnClickListener { }
        root.setOnClickListener { dismissNow() }

        dialog.setOnShowListener {
            handler.removeCallbacksAndMessages(null)
            deadline = SystemClock.uptimeMillis() + totalMs
            lastShownSec = initialSec
            countdown.text = "$initialSec 秒后自动关闭"
            progress.progress = 1000
            handler.postAtTime(tick, SystemClock.uptimeMillis())
            // 淡入 + 轻微放大，减少「硬弹出」的突兀感。
            card.alpha = 0f
            card.scaleX = 0.96f
            card.scaleY = 0.96f
            card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180L).start()
        }
        dialog.setOnDismissListener {
            handler.removeCallbacksAndMessages(null)
            if (!notified) {
                notified = true
                runCatching { onDismiss?.invoke() }
            }
        }
        dialog.show()
        return dialog
    }
}
