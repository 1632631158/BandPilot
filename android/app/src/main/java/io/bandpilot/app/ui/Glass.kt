package io.bandpilot.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// 基础工具
// ---------------------------------------------------------------------------

fun Context.dp(v: Number): Int = (v.toFloat() * resources.displayMetrics.density).roundToInt()

fun Context.isNightMode(): Boolean =
    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

fun withAlpha(color: Int, alpha: Float): Int {
    val a = (((color ushr 24) and 0xFF) * alpha.coerceIn(0f, 1f)).roundToInt()
    return (a shl 24) or (color and 0x00FFFFFF)
}

fun shade(color: Int, f: Float): Int {
    val r = (((color shr 16) and 0xFF) * f).roundToInt().coerceIn(0, 255)
    val g = (((color shr 8) and 0xFF) * f).roundToInt().coerceIn(0, 255)
    val b = ((color and 0xFF) * f).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

fun typefaceMedium(): Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
fun typefaceBold(): Typeface = Typeface.create("sans-serif", Typeface.BOLD)
fun typefaceRegular(): Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
fun typefaceMono(): Typeface = Typeface.create("monospace", Typeface.NORMAL)

// ---------------------------------------------------------------------------
// 调色盘：酷安风 · 浅色/深色双主题
// ---------------------------------------------------------------------------

data class Palette(
    val dark: Boolean,
    val bgBase: Int,
    val bgBase2: Int,
    val blob1: Int,
    val blob2: Int,
    val blob3: Int,
    val blob4: Int,
    val blob5: Int,
    val text: Int,
    val text2: Int,
    val text3: Int,
    val glassTop: Int,
    val glassBottom: Int,
    val borderTop: Int,
    val borderBottom: Int,
    val accent: Int,
    val accent2: Int,
    val accent3: Int,
    val good: Int,
    val warn: Int,
    val bad: Int,
    val track: Int,
    val hairline: Int,
    val tile: Int,
    val tileStroke: Int,
    val chipBg: Int,
    val chipStroke: Int,
    val ripple: Int,
    val logBg: Int,
    val navBg: Int,
)

object Theme {
    fun of(ctx: Context): Palette = if (ctx.isNightMode()) dark() else light()

    fun light(): Palette = Palette(
        dark = false,
        bgBase = 0xFFF2F6FC.toInt(),
        bgBase2 = 0xFFE6EEFA.toInt(),
        blob1 = 0xFF3FD98A.toInt(),
        blob2 = 0xFF57B6FF.toInt(),
        blob3 = 0xFFA98BFF.toInt(),
        blob4 = 0xFF4FE0D2.toInt(),
        blob5 = 0xFFFFC36B.toInt(),
        text = 0xFF0B1A2B.toInt(),
        text2 = 0xFF51637A.toInt(),
        text3 = 0xFF8797AC.toInt(),
        glassTop = 0xC2FFFFFF.toInt(),
        glassBottom = 0x8CFFFFFF.toInt(),
        borderTop = 0xF5FFFFFF.toInt(),
        borderBottom = 0x55FFFFFF.toInt(),
        accent = 0xFF16B364.toInt(),
        accent2 = 0xFF1D8CFF.toInt(),
        accent3 = 0xFF7A63FF.toInt(),
        good = 0xFF11A35A.toInt(),
        warn = 0xFFE68A12.toInt(),
        bad = 0xFFE5484D.toInt(),
        track = 0x120B1A2B,
        hairline = 0x140B1A2B,
        tile = 0x80FFFFFF.toInt(),
        tileStroke = 0x99FFFFFF.toInt(),
        chipBg = 0x160B1A2B,
        chipStroke = 0x120B1A2B,
        ripple = 0x3316B364,
        logBg = 0x0F0B1A2B,
        navBg = 0xD9FFFFFF.toInt(),
    )

    fun dark(): Palette = Palette(
        dark = true,
        bgBase = 0xFF04070E.toInt(),
        bgBase2 = 0xFF0A111E.toInt(),
        blob1 = 0xFF0E7E52.toInt(),
        blob2 = 0xFF1050A8.toInt(),
        blob3 = 0xFF3D2B8C.toInt(),
        blob4 = 0xFF0A666C.toInt(),
        blob5 = 0xFF6E4817.toInt(),
        text = 0xFFF2F7FF.toInt(),
        text2 = 0xFFB6C5DB.toInt(),
        text3 = 0xFF8A9DB8.toInt(),
        glassTop = 0x29FFFFFF,
        glassBottom = 0x0FFFFFFF,
        borderTop = 0x52FFFFFF,
        borderBottom = 0x1AFFFFFF,
        accent = 0xFF3DDC84.toInt(),
        accent2 = 0xFF58B8FF.toInt(),
        accent3 = 0xFFA594FF.toInt(),
        good = 0xFF4ADE80.toInt(),
        warn = 0xFFFBBF24.toInt(),
        bad = 0xFFFF6B6B.toInt(),
        track = 0x26FFFFFF,
        hairline = 0x24FFFFFF,
        tile = 0x1AFFFFFF,
        tileStroke = 0x2EFFFFFF,
        chipBg = 0x22FFFFFF,
        chipStroke = 0x2EFFFFFF,
        ripple = 0x44FFFFFF,
        logBg = 0x4D000000,
        navBg = 0x2EFFFFFF,
    )
}

// ---------------------------------------------------------------------------
// 极光背景（静态绘制，零帧开销）
// ---------------------------------------------------------------------------

object Aurora {
    fun paint(canvas: Canvas, w: Int, h: Int, p: Palette, phase: Float = 0f) {
        if (w <= 0 || h <= 0) return
        val base = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(p.bgBase, p.bgBase2, p.bgBase),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), base)
        val dx = phase * 0.22f
        val dy = phase * 0.14f
        val strong = if (p.dark) 150 else 228
        blob(canvas, w * (0.10f + dx), h * (0.06f + dy), w * 0.64f, p.blob1, strong)
        blob(canvas, w * (0.95f - dx * 0.6f), h * (0.14f - dy * 0.5f), w * 0.58f, p.blob2, strong - 8)
        blob(canvas, w * (0.03f + dx * 0.5f), h * (0.56f + dy * 0.4f), w * 0.68f, p.blob3, strong - 28)
        blob(canvas, w * (0.97f - dx * 0.4f), h * (0.74f - dy * 0.4f), w * 0.64f, p.blob4, strong - 20)
        blob(canvas, w * (0.52f + dx * 0.3f), h * (0.42f + dy * 0.3f), w * 0.44f, p.blob5, strong - 85)
        if (!p.dark) {
            // 顶部一层柔白纱，保证浅色主题文字对比度
            val veil = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h.toFloat(),
                    intArrayOf(0x66FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), veil)
        }
    }

    private fun blob(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, alpha: Int) {
        val a = alpha.coerceIn(0, 255)
        val rgb = color and 0x00FFFFFF
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, r.coerceAtLeast(1f),
                intArrayOf((a shl 24) or rgb, ((a * 0.42f).roundToInt() shl 24) or rgb, rgb),
                floatArrayOf(0f, 0.48f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, r, paint)
    }
}

class AuroraBackgroundView(ctx: Context, private val palette: Palette) : View(ctx) {
    init {
        setWillNotDraw(false)
    }

    override fun onDraw(canvas: Canvas) {
        Aurora.paint(canvas, width, height, palette, 0f)
    }
}

// ---------------------------------------------------------------------------
// 玻璃卡片：真实 RenderEffect 毛玻璃（Android 12+，minSdk 34 恒可用）+ 高光描边 + 细噪点
// ---------------------------------------------------------------------------

object Noise {
    val shader: BitmapShader? by lazy {
        runCatching {
            val n = 96
            val bmp = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            val rnd = java.util.Random(20261214L)
            val px = IntArray(n * n)
            for (i in px.indices) {
                val a = rnd.nextInt(70)
                px[i] = (a shl 24) or 0x00FFFFFF
            }
            bmp.setPixels(px, 0, n, 0, 0, n, n)
            BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        }.getOrNull()
    }
}

private class BackdropView(ctx: Context, private val palette: Palette, blurPx: Float) : View(ctx) {
    init {
        setWillNotDraw(false)
        if (Build.VERSION.SDK_INT >= 31) {
            runCatching {
                setRenderEffect(RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP))
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return
        val loc = IntArray(2)
        runCatching { getLocationInWindow(loc) }
        // 每张卡片取极光背景的不同相位切片：玻璃背后始终有柔和色彩流动
        val phase = (((loc[1] + loc[0] * 0.37f) / 1100f) % 1f + 1f) % 1f
        Aurora.paint(canvas, w, h, palette, phase)
    }
}

private class ScrimView(
    ctx: Context,
    private val palette: Palette,
    private val radiusPx: Float,
    private val tintAlpha: Float,
) : View(ctx) {

    private val density = resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = radiusPx.coerceAtMost(minOf(w, h) / 2f)

        // 1) 半透明渐变底色（毛玻璃上的那层"奶白/烟灰"）
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w * 0.35f, h,
                intArrayOf(withAlpha(palette.glassTop, tintAlpha), withAlpha(palette.glassBottom, tintAlpha)),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(0f, 0f, w, h, r, r, fill)

        // 2) 顶部斜向高光
        val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, h * 0.5f,
                intArrayOf(withAlpha(0xFFFFFFFF.toInt(), if (palette.dark) 0.10f else 0.24f), 0x00FFFFFF),
                floatArrayOf(0f, 1f), Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRoundRect(0f, 0f, w, h, r, r, sheen)

        // 3) 细噪点：磨砂颗粒感
        Noise.shader?.let { s ->
            val np = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = s
                alpha = if (palette.dark) 12 else 8
            }
            canvas.drawRoundRect(0f, 0f, w, h, r, r, np)
        }

        // 4) 渐变描边：上亮下暗的玻璃边缘
        val sw = 1.15f * density
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = sw
            shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(palette.borderTop, palette.borderBottom, palette.borderTop),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        val inset = sw / 2f
        canvas.drawRoundRect(inset, inset, w - inset, h - inset, (r - inset).coerceAtLeast(0f), (r - inset).coerceAtLeast(0f), stroke)
    }
}

/**
 * 玻璃卡片。内容统一加进 [body]（垂直 LinearLayout），卡片高度随内容自适应；
 * 毛玻璃底层 / 渐变底色 / 噪点 / 描边自动铺满整张卡片。
 */
class GlassCard(
    ctx: Context,
    val palette: Palette,
    radiusDp: Number = 26,
    blurDp: Number = 24,
    tintAlpha: Float = 1f,
) : FrameLayout(ctx) {

    val body = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }

    private val radiusPx = ctx.dp(radiusDp).toFloat()

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
            }
        }
        val o = ctx.dp(blurDp)
        val backdrop = BackdropView(ctx, palette, ctx.dp(blurDp.toFloat() * 0.9f).toFloat())
        addView(backdrop, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT).apply {
            setMargins(-o, -o, -o, -o)
        })
        addView(ScrimView(ctx, palette, radiusPx, tintAlpha), LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    fun add(v: View) = body.addView(v)

    fun pad(l: Number, t: Number, r: Number, b: Number) {
        body.setPadding(context.dp(l), context.dp(t), context.dp(r), context.dp(b))
    }

    fun lp(matchWidth: Boolean = true, bottomMarginDp: Number = 0): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            if (matchWidth) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = context.dp(bottomMarginDp) }
}

// ---------------------------------------------------------------------------
// 矢量图标（Canvas 手绘，不依赖字体/emoji）
// ---------------------------------------------------------------------------

class IconView(
    ctx: Context,
    val kind: Kind,
    sizeDp: Number,
    var tint: Int,
) : View(ctx) {

    enum class Kind {
        SIGNAL, LOCK, RESET, BOLT, RADAR, SLIDERS, EXPORT, REFRESH, CHEVRON_R,
        CHECK, CLOSE, CHIP, INFO, ANTENNA, GAUGE, CIRCLE_X, CIRCLE_CHECK,
    }

    private val px: Int = ctx.dp(sizeDp)

    init {
        layoutParams = ViewGroup.LayoutParams(px, px)
        setWillNotDraw(false)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(px, px)
    }

    fun setTintColor(color: Int) {
        if (tint != color) {
            tint = color
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val s = minOf(width, height).toFloat()
        if (s <= 0f) return
        val stroke = s * 0.105f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val f = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tint
            style = Paint.Style.FILL
        }
        fun x(v: Float) = v * s
        fun y(v: Float) = v * s

        when (kind) {
            Kind.SIGNAL -> {
                val heights = floatArrayOf(0.34f, 0.52f, 0.72f, 0.94f)
                val bw = 0.125f
                val gap = (0.78f - bw * 4) / 3f
                for (i in 0 until 4) {
                    val left = 0.11f + i * (bw + gap)
                    val r = x(bw / 2f)
                    val rect = RectF(x(left), y(0.94f - heights[i]), x(left + bw), y(0.94f))
                    canvas.drawRoundRect(rect, r, r, f)
                }
            }

            Kind.LOCK -> {
                val body = RectF(x(0.2f), y(0.44f), x(0.8f), y(0.9f))
                canvas.drawRoundRect(body, x(0.1f), x(0.1f), f)
                val arc = RectF(x(0.31f), y(0.16f), x(0.69f), y(0.62f))
                canvas.drawArc(arc, 180f, 180f, false, p)
                val kp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
                canvas.drawCircle(x(0.5f), y(0.63f), x(0.05f), kp)
                canvas.drawRoundRect(RectF(x(0.478f), y(0.63f), x(0.522f), y(0.76f)), x(0.02f), x(0.02f), kp)
            }

            Kind.RESET -> {
                val arc = RectF(x(0.16f), y(0.16f), x(0.84f), y(0.84f))
                canvas.drawArc(arc, 50f, 280f, false, p)
                val path = Path().apply {
                    moveTo(x(0.64f), y(0.10f))
                    lineTo(x(0.82f), y(0.27f))
                    lineTo(x(0.60f), y(0.34f))
                    close()
                }
                canvas.drawPath(path, f)
            }

            Kind.BOLT -> {
                val path = Path().apply {
                    moveTo(x(0.58f), y(0.05f))
                    lineTo(x(0.2f), y(0.56f))
                    lineTo(x(0.46f), y(0.56f))
                    lineTo(x(0.4f), y(0.95f))
                    lineTo(x(0.8f), y(0.42f))
                    lineTo(x(0.53f), y(0.42f))
                    close()
                }
                canvas.drawPath(path, f)
            }

            Kind.RADAR -> {
                canvas.drawCircle(x(0.5f), y(0.5f), x(0.4f), p)
                canvas.drawCircle(x(0.5f), y(0.5f), x(0.25f), p)
                canvas.drawCircle(x(0.5f), y(0.5f), x(0.06f), f)
                canvas.drawLine(x(0.5f), y(0.5f), x(0.83f), y(0.19f), p)
            }

            Kind.SLIDERS -> {
                val ys = floatArrayOf(0.24f, 0.5f, 0.76f)
                val xs = floatArrayOf(0.36f, 0.66f, 0.28f)
                for (i in 0..2) {
                    canvas.drawLine(x(0.1f), y(ys[i]), x(0.9f), y(ys[i]), p)
                    canvas.drawCircle(x(xs[i]), y(ys[i]), x(0.085f), f)
                }
            }

            Kind.EXPORT -> {
                val path = Path().apply {
                    moveTo(x(0.14f), y(0.6f))
                    lineTo(x(0.14f), y(0.86f))
                    lineTo(x(0.86f), y(0.86f))
                    lineTo(x(0.86f), y(0.6f))
                }
                canvas.drawPath(path, p)
                canvas.drawLine(x(0.5f), y(0.64f), x(0.5f), y(0.18f), p)
                val head = Path().apply {
                    moveTo(x(0.32f), y(0.36f))
                    lineTo(x(0.5f), y(0.17f))
                    lineTo(x(0.68f), y(0.36f))
                }
                canvas.drawPath(head, p)
            }

            Kind.REFRESH -> {
                val arc = RectF(x(0.17f), y(0.17f), x(0.83f), y(0.83f))
                canvas.drawArc(arc, -55f, 285f, false, p)
                val path = Path().apply {
                    moveTo(x(0.86f), y(0.12f))
                    lineTo(x(0.88f), y(0.36f))
                    lineTo(x(0.65f), y(0.31f))
                }
                canvas.drawPath(path, p)
            }

            Kind.CHEVRON_R -> {
                val path = Path().apply {
                    moveTo(x(0.36f), y(0.2f))
                    lineTo(x(0.64f), y(0.5f))
                    lineTo(x(0.36f), y(0.8f))
                }
                canvas.drawPath(path, p)
            }

            Kind.CHECK -> {
                val path = Path().apply {
                    moveTo(x(0.2f), y(0.53f))
                    lineTo(x(0.43f), y(0.75f))
                    lineTo(x(0.82f), y(0.27f))
                }
                canvas.drawPath(path, p)
            }

            Kind.CLOSE -> {
                canvas.drawLine(x(0.24f), y(0.24f), x(0.76f), y(0.76f), p)
                canvas.drawLine(x(0.76f), y(0.24f), x(0.24f), y(0.76f), p)
            }

            Kind.CHIP -> {
                canvas.drawRoundRect(RectF(x(0.25f), y(0.25f), x(0.75f), y(0.75f)), x(0.08f), x(0.08f), p)
                canvas.drawRoundRect(RectF(x(0.38f), y(0.38f), x(0.62f), y(0.62f)), x(0.04f), x(0.04f), f)
                val pinP = Paint(p).apply { strokeWidth = stroke * 0.75f }
                for (t in floatArrayOf(0.37f, 0.5f, 0.63f)) {
                    canvas.drawLine(x(t), y(0.1f), x(t), y(0.24f), pinP)
                    canvas.drawLine(x(t), y(0.76f), x(t), y(0.9f), pinP)
                    canvas.drawLine(x(0.1f), y(t), x(0.24f), y(t), pinP)
                    canvas.drawLine(x(0.76f), y(t), x(0.9f), y(t), pinP)
                }
            }

            Kind.INFO -> {
                canvas.drawCircle(x(0.5f), y(0.5f), x(0.39f), p)
                canvas.drawCircle(x(0.5f), y(0.31f), x(0.058f), f)
                canvas.drawLine(x(0.5f), y(0.46f), x(0.5f), y(0.7f), p)
            }

            Kind.ANTENNA -> {
                canvas.drawCircle(x(0.5f), y(0.33f), x(0.07f), f)
                val tower = Path().apply {
                    moveTo(x(0.5f), y(0.38f))
                    lineTo(x(0.3f), y(0.92f))
                    moveTo(x(0.5f), y(0.38f))
                    lineTo(x(0.7f), y(0.92f))
                    moveTo(x(0.39f), y(0.68f))
                    lineTo(x(0.61f), y(0.68f))
                }
                canvas.drawPath(tower, p)
                val wave = Paint(p).apply { strokeWidth = stroke * 0.85f }
                canvas.drawArc(RectF(x(0.2f), y(0.03f), x(0.8f), y(0.63f)), -48f, 96f, false, wave)
                canvas.drawArc(RectF(x(0.04f), y(-0.12f), x(0.96f), y(0.79f)), -44f, 88f, false, wave)
            }

            Kind.GAUGE -> {
                val arc = RectF(x(0.14f), y(0.16f), x(0.86f), y(0.88f))
                canvas.drawArc(arc, 150f, 240f, false, p)
                canvas.drawLine(x(0.5f), y(0.62f), x(0.7f), y(0.36f), p)
                canvas.drawCircle(x(0.5f), y(0.62f), x(0.065f), f)
            }

            Kind.CIRCLE_X, Kind.CIRCLE_CHECK -> {
                canvas.drawCircle(x(0.5f), y(0.5f), x(0.44f), f)
                val wp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = stroke * 0.9f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                if (kind == Kind.CIRCLE_CHECK) {
                    val path = Path().apply {
                        moveTo(x(0.28f), y(0.52f))
                        lineTo(x(0.44f), y(0.68f))
                        lineTo(x(0.73f), y(0.35f))
                    }
                    canvas.drawPath(path, wp)
                } else {
                    canvas.drawLine(x(0.34f), y(0.34f), x(0.66f), y(0.66f), wp)
                    canvas.drawLine(x(0.66f), y(0.34f), x(0.34f), y(0.66f), wp)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 分段控件（策略切换 / 过滤切换）：胶囊滑块 + 平滑动画
// ---------------------------------------------------------------------------

class SegmentedControl(
    ctx: Context,
    private val palette: Palette,
    private val items: List<String>,
    initial: Int = 0,
    private val onSelect: (Int) -> Unit = {},
    private val onLongPress: (() -> Unit)? = null,
) : View(ctx) {

    var selected: Int = initial.coerceIn(0, (items.size - 1).coerceAtLeast(0))
        set(v) {
            val nv = v.coerceIn(0, (items.size - 1).coerceAtLeast(0))
            if (field == nv) return
            field = nv
            animateTo(nv)
            invalidate()
        }

    private var animPos: Float = selected.toFloat()
    private var animator: ValueAnimator? = null
    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var longPressed = false
    private val longRunnable = Runnable {
        if (onLongPress != null) {
            longPressed = true
            runCatching { performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) }
            onLongPress.invoke()
        }
    }

    init {
        isClickable = true
        setWillNotDraw(false)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ctx.dp(42))
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(longRunnable)
        super.onDetachedFromWindow()
    }

    private fun animateTo(target: Int) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(animPos, target.toFloat()).apply {
            duration = 220
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                animPos = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f || items.isEmpty()) return
        val r = h / 2f
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.track }
        canvas.drawRoundRect(0f, 0f, w, h, r, r, trackPaint)

        val pad = 3.5f * density
        val segW = (w - pad * 2) / items.size
        val left = pad + segW * animPos + 1.5f * density
        val right = pad + segW * (animPos + 1f) - 1.5f * density
        val ind = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (palette.dark) 0x30FFFFFF else Color.WHITE
        }
        canvas.drawRoundRect(RectF(left, pad, right, h - pad), (h - pad * 2) / 2f, (h - pad * 2) / 2f, ind)
        if (!palette.dark) {
            val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1f
                color = 0x140B1A2B
            }
            canvas.drawRoundRect(RectF(left, pad, right, h - pad), (h - pad * 2) / 2f, (h - pad * 2) / 2f, edge)
        }

        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 13.2f * scaled
        }
        for (i in items.indices) {
            tp.typeface = if (i == selected) typefaceMedium() else typefaceRegular()
            tp.color = if (i == selected) palette.text else palette.text2
            val cx = pad + segW * (i + 0.5f)
            val baseline = h / 2f - (tp.descent() + tp.ascent()) / 2f
            canvas.drawText(items[i], cx, baseline, tp)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (items.isEmpty()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                longPressed = false
                if (onLongPress != null) {
                    handler.removeCallbacks(longRunnable)
                    handler.postDelayed(longRunnable, 480L)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                handler.removeCallbacks(longRunnable)
                if (longPressed) return true
                val pad = 3.5f * density
                val segW = (width - pad * 2) / items.size
                val idx = ((event.x - pad) / segW).toInt().coerceIn(0, items.size - 1)
                if (idx != selected) {
                    selected = idx
                    onSelect(idx)
                    performClick()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longRunnable)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

// ---------------------------------------------------------------------------
// 综合评分环（渐变圆弧 + 数字动画）
// ---------------------------------------------------------------------------

class ScoreRingView(ctx: Context, private val palette: Palette, sizeDp: Number = 86) : View(ctx) {

    private var shown = 0f
    private var animator: ValueAnimator? = null
    private var caption = "综合分"
    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity

    init {
        layoutParams = LinearLayout.LayoutParams(ctx.dp(sizeDp), ctx.dp(sizeDp))
        setWillNotDraw(false)
    }

    fun setScore(value: Double, cap: String = "综合分", animate: Boolean = true) {
        caption = cap
        val t = value.coerceIn(0.0, 100.0).toFloat()
        animator?.cancel()
        if (!animate) {
            shown = t
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(shown, t).apply {
            duration = 680
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                shown = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val size = minOf(w, h)
        val cx = w / 2f
        val cy = h / 2f
        val stroke = 6.5f * density
        val half = size / 2f - stroke / 2f - 1.5f * density
        val rect = RectF(cx - half, cy - half, cx + half, cy + half)
        val cap = stroke / 2f

        val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = Paint.Cap.ROUND
            color = palette.track
        }
        canvas.drawArc(rect, 130f, 280f, false, track)

        if (shown > 0.5f) {
            val sweep = SweepGradient(cx, cy, intArrayOf(palette.accent, palette.accent2, palette.accent3, palette.accent), floatArrayOf(0f, 0.33f, 0.66f, 1f))
            val m = Matrix()
            m.setRotate(130f, cx, cy)
            sweep.setLocalMatrix(m)
            val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = stroke
                strokeCap = Paint.Cap.ROUND
                shader = sweep
            }
            canvas.drawArc(rect, 130f, 280f * (shown / 100f), false, fg)
        }

        val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.text
            textAlign = Paint.Align.CENTER
            typeface = typefaceMedium()
            textSize = 25f * scaled
        }
        val numY = cy + tp.textSize * 0.12f
        canvas.drawText(shown.roundToInt().toString(), cx, numY, tp)

        val cp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.text3
            textAlign = Paint.Align.CENTER
            textSize = 9.5f * scaled
        }
        canvas.drawText(caption, cx, numY + 15f * scaled, cp)
    }
}

// ---------------------------------------------------------------------------
// 自动换行流式布局（胶囊标签）
// ---------------------------------------------------------------------------

class FlowRow(ctx: Context, private val hGap: Int = ctx.dp(6), private val vGap: Int = ctx.dp(6)) : ViewGroup(ctx) {

    init {
        // 子 View 在 padding 内排版；同时关闭 clipToPadding，避免任何情况下被裁切
        clipToPadding = false
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val avail = (w - paddingLeft - paddingRight).coerceAtLeast(0)
        var x = 0
        var y = 0
        var rowH = 0
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == GONE) continue
            c.measure(
                MeasureSpec.makeMeasureSpec(avail, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            )
            val cw = c.measuredWidth
            val ch = c.measuredHeight
            if (x > 0 && x + cw > avail) {
                x = 0
                y += rowH + vGap
                rowH = 0
            }
            x += cw + hGap
            rowH = maxOf(rowH, ch)
        }
        setMeasuredDimension(w, (paddingTop + y + rowH + paddingBottom).coerceAtLeast(paddingTop + paddingBottom))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val avail = (r - l - paddingLeft - paddingRight).coerceAtLeast(0)
        var x = paddingLeft
        var y = paddingTop
        var rowH = 0
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c.visibility == GONE) continue
            val cw = c.measuredWidth
            val ch = c.measuredHeight
            if (x > paddingLeft && x + cw > paddingLeft + avail) {
                x = paddingLeft
                y += rowH + vGap
                rowH = 0
            }
            c.layout(x, y, x + cw, y + ch)
            x += cw + hGap
            rowH = maxOf(rowH, ch)
        }
    }
}

// ---------------------------------------------------------------------------
// 底部玻璃导航（4 个标签 + 滑动胶囊指示器）
// ---------------------------------------------------------------------------

class BottomNav(
    ctx: Context,
    private val palette: Palette,
    private val onSelect: (Int) -> Unit,
) : FrameLayout(ctx) {

    data class Item(val title: String, val icon: IconView.Kind)

    val items = listOf(
        Item("概览", IconView.Kind.ANTENNA),
        Item("频段", IconView.Kind.SIGNAL),
        Item("小区", IconView.Kind.RADAR),
        Item("工具", IconView.Kind.SLIDERS),
    )

    private val density = resources.displayMetrics.density
    private val scaled = resources.displayMetrics.scaledDensity
    private var selected = 0
    private val indicator = View(ctx).apply {
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 19f * density
            setColor(if (palette.dark) 0x2E3DDC84 else 0x1F16B364)
        }
    }
    private val icons = ArrayList<IconView>()
    private val labels = ArrayList<TextView>()
    private val overlays = ArrayList<View>()
    private val barHeight = ctx.dp(62)

    init {
        val card = GlassCard(ctx, palette, radiusDp = 31, blurDp = 20)
        card.body.layoutParams = FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        addView(card, LayoutParams(LayoutParams.MATCH_PARENT, barHeight))
        addView(indicator, LayoutParams(0, 0))

        val layer = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        addView(layer, LayoutParams(LayoutParams.MATCH_PARENT, barHeight))
        val itemViews = ArrayList<View>()
        for ((i, it) in items.withIndex()) {
            val col = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                tag = "tab_$i"
                setOnClickListener {
                    select(i)
                    onSelect(i)
                }
            }
            val icon = IconView(ctx, it.icon, 20, palette.text3)
            val label = TextView(ctx).apply {
                text = it.title
                textSize = 10.5f
                setTextColor(palette.text2)
                typeface = typefaceRegular()
                includeFontPadding = false
            }
            col.addView(icon)
            col.addView(label, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = ctx.dp(2) })
            layer.addView(col, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            icons.add(icon)
            labels.add(label)
            itemViews.add(col)
        }
        overlays.addAll(itemViews)
        applySelected(animate = false)
    }

    fun select(index: Int) {
        val nv = index.coerceIn(0, items.size - 1)
        if (nv == selected) return
        selected = nv
        applySelected(animate = true)
    }

    private fun applySelected(animate: Boolean) {
        for (i in items.indices) {
            val on = i == selected
            icons[i].tint = if (on) palette.accent else palette.text3
            icons[i].invalidate()
            labels[i].setTextColor(if (on) palette.accent else palette.text2)
            labels[i].typeface = if (on) typefaceMedium() else typefaceRegular()
        }
        post {
            val pad = 6f * density
            val itemW = (width - pad * 2) / items.size
            val left = pad + selected * itemW + 4f * density
            val right = pad + (selected + 1) * itemW - 4f * density
            indicator.animate().cancel()
            indicator.translationX = 0f
            indicator.layout(left.roundToInt(), (7f * density).roundToInt(), right.roundToInt(), (height - 7f * density).roundToInt())
            indicator.visibility = if (width > 0) View.VISIBLE else View.INVISIBLE
            invalidate()
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        val pad = 6f * density
        val itemW = (width - pad * 2) / items.size
        val l = pad + selected * itemW + 4f * density
        val r = pad + (selected + 1) * itemW - 4f * density
        indicator.layout(l.roundToInt(), (7f * density).roundToInt(), r.roundToInt(), (height - 7f * density).roundToInt())
    }
}

// ---------------------------------------------------------------------------
// 控件工厂
// ---------------------------------------------------------------------------

fun Context.gd(
    colors: IntArray,
    radiusDp: Number,
    strokeDp: Number = 0,
    strokeColor: Int = 0,
    orientation: GradientDrawable.Orientation = GradientDrawable.Orientation.TL_BR,
): GradientDrawable = GradientDrawable(orientation, colors).apply {
    cornerRadius = dp(radiusDp).toFloat()
    if (strokeDp.toFloat() > 0f) setStroke(dp(strokeDp), strokeColor)
}

fun Context.ripple(content: Drawable, rippleColor: Int): RippleDrawable =
    RippleDrawable(ColorStateList.valueOf(rippleColor), content, null)

fun Context.chipView(
    text: String,
    fg: Int,
    bg: Int,
    stroke: Int? = null,
    sizeSp: Float = 11f,
    bold: Boolean = false,
    hPadDp: Int = 8,
    vPadDp: Int = 3,
): TextView = TextView(this).apply {
    this.text = text
    textSize = sizeSp
    setTextColor(fg)
    typeface = if (bold) typefaceMedium() else typefaceRegular()
    includeFontPadding = false
    setPadding(dp(hPadDp), dp(vPadDp), dp(hPadDp), dp(vPadDp))
    background = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(100).toFloat()
        setColor(bg)
        if (stroke != null) setStroke(dp(1), stroke)
    }
    gravity = Gravity.CENTER
}

fun Context.tv(
    text: String,
    sizeSp: Float,
    color: Int,
    bold: Boolean = false,
    medium: Boolean = false,
    lineSpacingExtraDp: Int = 0,
): TextView = TextView(this).apply {
    this.text = text
    textSize = sizeSp
    setTextColor(color)
    typeface = when {
        bold -> typefaceBold()
        medium -> typefaceMedium()
        else -> typefaceRegular()
    }
    includeFontPadding = false
    if (lineSpacingExtraDp > 0) setLineSpacing(dp(lineSpacingExtraDp).toFloat(), 1f)
}
