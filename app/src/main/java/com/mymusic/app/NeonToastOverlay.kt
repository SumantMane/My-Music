package com.mymusic.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import kotlin.math.min

/** Draws the neon marble toast on top of every app (needs "Display over other apps"). */
class NeonToastOverlay(private val ctx: Context) {

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private var view: ToastView? = null
    private val hideRunnable = Runnable { animateOut() }

    fun show(title: String, artist: String) {
        if (!Settings.canDrawOverlays(ctx)) return
        removeNow()

        val v = ToastView(ctx, title, artist)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        val id = ctx.resources.getIdentifier("status_bar_height", "dimen", "android")
        lp.y = if (id > 0) ctx.resources.getDimensionPixelSize(id) else 0

        v.translationY = -v.hPx * 2f
        v.alpha = 0f
        try {
            wm.addView(v, lp)
        } catch (e: Exception) {
            return
        }
        view = v
        v.animate().translationY(0f).alpha(1f).setDuration(350).start()
        handler.postDelayed(hideRunnable, 3500)
    }

    private fun animateOut() {
        val v = view ?: return
        v.animate().translationY(-v.hPx * 2f).alpha(0f).setDuration(350)
            .withEndAction { if (view === v) removeNow() }
            .start()
    }

    fun removeNow() {
        handler.removeCallbacks(hideRunnable)
        val v = view
        view = null
        if (v != null) {
            v.animate().cancel()
            try { wm.removeView(v) } catch (_: Exception) {}
        }
    }
}

private class ToastView(ctx: Context, title: String, artist: String) : View(ctx) {

    private val d = resources.displayMetrics.density
    private val pad = 10 * d
    private val cardW = min(340 * d, resources.displayMetrics.widthPixels - 32 * d)
    private val cardH = 66 * d
    val hPx = (cardH + 2 * pad).toInt()
    private val wPx = (cardW + 2 * pad).toInt()
    private val radius = 6 * d
    private val card = RectF(pad, pad, pad + cardW, pad + cardH)
    private val borderRect = RectF(card).apply { inset(d, d) }

    private val cyan = Color.parseColor("#00E5FF")
    private val magenta = Color.parseColor("#FF2BD6")

    private val marblePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val veinPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2 * d }
    private val iconBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(102, 0, 0, 0) }
    private val iconBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d; color = cyan }

    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = cyan; textSize = 10 * d; typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.2f
    }
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 15 * d; typeface = Typeface.DEFAULT_BOLD
    }
    private val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(191, 255, 255, 255); textSize = 12 * d
    }

    private val iconRect = RectF(
        card.left + 12 * d, card.centerY() - 21 * d,
        card.left + 54 * d, card.centerY() + 21 * d
    )
    private val textX = iconRect.right + 12 * d
    private val avail = card.right - 12 * d - textX
    private val titleText = TextUtils.ellipsize(title, titlePaint, avail, TextUtils.TruncateAt.END).toString()
    private val artistText = TextUtils.ellipsize(artist, artistPaint, avail, TextUtils.TruncateAt.END).toString()

    private val note = ContextCompat.getDrawable(ctx, R.drawable.ic_stat_note)!!.mutate().apply {
        setTint(cyan)
        setBounds(
            (iconRect.left + 9 * d).toInt(), (iconRect.top + 9 * d).toInt(),
            (iconRect.right - 9 * d).toInt(), (iconRect.bottom - 9 * d).toInt()
        )
    }

    private val marbleShader = LinearGradient(
        0f, 0f, 500 * d, 260 * d,
        intArrayOf(
            0xFF1B0B3A.toInt(), 0xFF5B21B6.toInt(), 0xFF0E7490.toInt(),
            0xFFBE185D.toInt(), 0xFF1B0B3A.toInt()
        ),
        null, Shader.TileMode.MIRROR
    )
    private val veinShader = LinearGradient(
        0f, 0f, 180 * d, 120 * d,
        intArrayOf(Color.TRANSPARENT, 0x38FFFFFF, Color.TRANSPARENT, 0x1FFFFFFF, Color.TRANSPARENT),
        null, Shader.TileMode.MIRROR
    )
    private val m1 = Matrix()
    private val m2 = Matrix()
    private var shift = 0f

    private val anim = ValueAnimator.ofFloat(0f, 900f).apply {
        duration = 7000
        repeatMode = ValueAnimator.REVERSE
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            shift = it.animatedValue as Float
            updateShaders()
            invalidate()
        }
    }

    init {
        val edge = LinearGradient(card.left, 0f, card.right, 0f, cyan, magenta, Shader.TileMode.CLAMP)
        glowPaint.shader = edge
        borderPaint.shader = edge
        updateShaders()
    }

    private fun updateShaders() {
        m1.setTranslate(shift * d, 0f)
        marbleShader.setLocalMatrix(m1)
        marblePaint.shader = marbleShader
        m2.setTranslate(0f, shift * d / 3f)
        veinShader.setLocalMatrix(m2)
        veinPaint.shader = veinShader
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim.start()
    }

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(wPx, hPx)
    }

    override fun onDraw(canvas: Canvas) {
        // neon glow
        for (i in 3 downTo 1) {
            glowPaint.strokeWidth = (2 + i * 4) * d
            glowPaint.alpha = 30 * (4 - i)
            canvas.drawRoundRect(card, radius, radius, glowPaint)
        }
        canvas.drawRoundRect(card, radius, radius, marblePaint)
        canvas.drawRoundRect(card, radius, radius, veinPaint)
        canvas.drawRoundRect(borderRect, radius, radius, borderPaint)

        canvas.drawRoundRect(iconRect, 4 * d, 4 * d, iconBg)
        canvas.drawRoundRect(iconRect, 4 * d, 4 * d, iconBorder)
        note.draw(canvas)

        val hasArtist = artistText.isNotBlank()
        val block = (12 + 18 + if (hasArtist) 15 else 0) * d
        val top = card.centerY() - block / 2
        canvas.drawText("NOW PLAYING", textX, top + 10 * d, labelPaint)
        canvas.drawText(titleText, textX, top + 27 * d, titlePaint)
        if (hasArtist) canvas.drawText(artistText, textX, top + 42 * d, artistPaint)
    }
}
