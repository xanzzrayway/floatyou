package com.floatyou.app

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.widget.Toast

object FloatLauncher {
    private var step = 0

    fun launch(ctx: Context, pkg: String) {
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) {
            Toast.makeText(ctx, "Aplikasi tidak bisa dibuka", Toast.LENGTH_SHORT).show()
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        val dm = ctx.resources.displayMetrics
        val w = (dm.widthPixels * 0.9f).toInt()
        val h = (dm.heightPixels * 0.55f).toInt()
        val off = (step % 4) * (28 * dm.density).toInt()
        step++
        val left = (dm.widthPixels - w) / 2 + off / 2
        val top = (dm.heightPixels * 0.1f).toInt() + off
        val bounds = Rect(left, top, left + w, top + h)

        val opts = ActivityOptions.makeBasic()
        opts.setLaunchBounds(bounds)
        try {
            ActivityOptions::class.java
                .getMethod("setLaunchWindowingMode", Int::class.javaPrimitiveType)
                .invoke(opts, 5) // WINDOWING_MODE_FREEFORM
        } catch (_: Throwable) {
        }
        try {
            ctx.startActivity(intent, opts.toBundle())
        } catch (e: Exception) {
            ctx.startActivity(intent)
        }
    }
}
