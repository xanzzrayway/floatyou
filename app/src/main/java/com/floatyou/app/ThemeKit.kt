package com.floatyou.app

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.view.ContextThemeWrapper
import androidx.appcompat.app.AppCompatDelegate

/** Pilihan tema: mode (sistem/terang/gelap) dan palet warna. Dipakai aplikasi dan semua jendela mengambang. */
object ThemeKit {
    /** Indeks 0 = bawaan (warna wallpaper di Android 12+, ungu di bawahnya). */
    val PALETTE_KEYS = listOf("bawaan", "biru", "hijau", "oranye", "mawar", "teal")
    val PALETTE_NAMES = listOf("Bawaan", "Biru", "Hijau", "Oranye", "Mawar", "Teal")
    val SWATCHES = listOf(0xFF6750A4L.toInt(), 0xFF004FD9L.toInt(), 0xFF006A3BL.toInt(), 0xFF944500L.toInt(), 0xFFAE1D54L.toInt(), 0xFF00675CL.toInt())

    fun mode(c: Context) = AppStore.getInt(c, "theme_mode", 0)
    fun palette(c: Context) = AppStore.getInt(c, "theme_palette", 0).coerceIn(0, PALETTE_KEYS.size - 1)

    fun delegateMode(c: Context) = when (mode(c)) {
        1 -> AppCompatDelegate.MODE_NIGHT_NO
        2 -> AppCompatDelegate.MODE_NIGHT_YES
        else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
    }

    fun isNight(c: Context): Boolean = when (mode(c)) {
        1 -> false
        2 -> true
        else -> (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    fun applyOverlay(c: Context, theme: Resources.Theme) {
        val p = palette(c)
        if (p == 0) return
        val name = "Pal_${PALETTE_KEYS[p]}_${if (isNight(c)) "Dark" else "Light"}"
        val id = c.resources.getIdentifier(name, "style", c.packageName)
        if (id != 0) theme.applyStyle(id, true)
    }

    /** Konteks bertema untuk jendela mengambang (bola, pil, dll). */
    fun serviceContext(base: Context): Context {
        val w = ContextThemeWrapper(base, R.style.Theme_FloatYou)
        val m = mode(base)
        if (m != 0) {
            val cfg = Configuration(base.resources.configuration)
            val night = if (m == 2) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
            w.applyOverrideConfiguration(cfg)
        }
        applyOverlay(w, w.theme)
        return w
    }
}
