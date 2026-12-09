package com.floatyou.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import com.google.android.material.color.MaterialColors

/** Gaya bersama untuk semua jendela mengambang, supaya serasi dengan pil. */
object Ui {
    fun dp(ctx: Context, v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    fun color(ctx: Context, attr: Int, def: Int) = MaterialColors.getColor(ctx, attr, def)

    /** Latar kartu: sama dengan pil (surface container high + garis tipis). */
    fun cardBg(ctx: Context, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(ctx, radiusDp).toFloat()
        setColor(color(ctx, com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.WHITE))
        setStroke(dp(ctx, 1), color(ctx, com.google.android.material.R.attr.colorOutlineVariant, Color.LTGRAY))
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
