package com.floatyou.app

import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.provider.Settings
import android.widget.Toast

object FloatLauncher {
    private var step = 0

    fun freeformOn(ctx: Context): Boolean =
        Settings.Global.getInt(ctx.contentResolver, "enable_freeform_support", 0) == 1 ||
                ctx.packageManager.hasSystemFeature("android.software.freeform_window_management")

    fun resizableOn(ctx: Context): Boolean =
        Settings.Global.getInt(ctx.contentResolver, "force_resizable_activities", 0) == 1

    fun launch(ctx: Context, pkg: String) {
        val intent = ctx.packageManager.getLaunchIntentForPackage(pkg)
        if (intent == null) {
            Toast.makeText(ctx, "Aplikasi tidak bisa dibuka", Toast.LENGTH_SHORT).show()
            return
        }
        // MULTIPLE_TASK: paksa bikin jendela/task baru, jadi tidak sekadar pindah ke aplikasi yang sudah terbuka
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_NEW_DOCUMENT)

        val dm = ctx.resources.displayMetrics
        val wPct = AppStore.getInt(ctx, "win_w", 90)
        val hPct = AppStore.getInt(ctx, "win_h", 55)
        // Batas aman: di bawah ~300dp lebar aplikasi asli umumnya berantakan (UI tidak ikut mengecil)
        val minW = minOf(dm.widthPixels, (300 * dm.density).toInt())
        val minH = minOf(dm.heightPixels, (360 * dm.density).toInt())
        val w = maxOf((dm.widthPixels * wPct / 100f).toInt(), minW)
        val h = maxOf((dm.heightPixels * hPct / 100f).toInt(), minH)
        val off = (step % 4) * (28 * dm.density).toInt()
        step++
        val left = ((dm.widthPixels - w) / 2 + off / 2).coerceIn(0, dm.widthPixels - w)
        val top = ((dm.heightPixels * 0.1f).toInt() + off).coerceIn(0, dm.heightPixels - h)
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
        AppLog.add(ctx, "buka $pkg freeform=${freeformOn(ctx)} resize=${resizableOn(ctx)}")
        if (!freeformOn(ctx)) {
            Toast.makeText(ctx, "Freeform HP mati: aplikasi asli dibuka fullscreen. Web & aplikasi bawaan tetap bisa mengambang.", Toast.LENGTH_LONG).show()
        }
    }
}
