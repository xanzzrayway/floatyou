package com.floatyou.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import com.google.android.material.color.MaterialColors

/** Gaya bersama untuk semua jendela mengambang, supaya serasi dengan pil. */
class Geo(val x: Int, val y: Int, val w: Int, val h: Int)

object Ui {
    fun dp(ctx: Context, v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    fun color(ctx: Context, attr: Int, def: Int) = MaterialColors.getColor(ctx, attr, def)

    /** Warna latar pil/jendela, mengikuti pengaturan transparansi. */
    fun surfaceColor(ctx: Context): Int {
        val c = color(ctx, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.WHITE)
        val a = AppStore.getInt(ctx, "pill_alpha", 100).coerceIn(30, 100)
        return androidx.core.graphics.ColorUtils.setAlphaComponent(c, (255 * a / 100f).toInt())
    }

    /** Latar kartu: sama dengan pil (surface container high), tanpa garis tepi. */
    fun cardBg(ctx: Context, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(ctx, radiusDp).toFloat()
        setColor(surfaceColor(ctx))
    }

    /** Sudut berbeda per sisi (px): kiri-atas, kanan-atas, kanan-bawah, kiri-bawah. Dipakai agar pil dan jendela tambah menyatu. */
    fun cardBgRadii(ctx: Context, tl: Float, tr: Float, br: Float, bl: Float): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadii = floatArrayOf(tl, tl, tr, tr, br, br, bl, bl)
        setColor(surfaceColor(ctx))
    }

    /** Bola: gradasi warna primer ke tersier dengan kilap kecil di kiri atas. */
    fun bubbleBg(ctx: Context, sizePx: Int): android.graphics.drawable.Drawable {
        val p = color(ctx, com.google.android.material.R.attr.colorPrimary, Color.rgb(103, 80, 164))
        val t = color(ctx, com.google.android.material.R.attr.colorTertiary, Color.rgb(125, 82, 96))
        val base = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(p, t)).apply {
            shape = GradientDrawable.OVAL
        }
        val shine = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(70, 255, 255, 255))
        }
        return android.graphics.drawable.LayerDrawable(arrayOf<android.graphics.drawable.Drawable>(base, shine)).apply {
            setLayerInset(1, (sizePx * 0.16f).toInt(), (sizePx * 0.10f).toInt(), (sizePx * 0.46f).toInt(), (sizePx * 0.62f).toInt())
        }
    }

    /** Tombol ikon bulat tonal, sama seperti tombol roda gigi di pil. */
    fun iconBtn(ctx: Context, res: Int, onClick: () -> Unit): ImageView = ImageView(ctx).apply {
        setImageResource(res)
        setColorFilter(color(ctx, com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY))
        val p = dp(ctx, 10)
        setPadding(p, p, p, p)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color(ctx, com.google.android.material.R.attr.colorSurfaceVariant, Color.LTGRAY))
        }
        setOnClickListener { onClick() }
    }

    /** Muncul dari posisi bola. */
    fun popIn(v: View, px: Float, py: Float) {
        v.pivotX = px
        v.pivotY = py
        v.scaleX = 0.4f
        v.scaleY = 0.4f
        v.alpha = 0f
        v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(280)
            .setInterpolator(DecelerateInterpolator(1.6f)).start()
    }
}
