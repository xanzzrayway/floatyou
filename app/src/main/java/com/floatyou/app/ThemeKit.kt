package com.floatyou.app

import android.content.Context
import android.view.ContextThemeWrapper

/**
 * Hanya satu tema: Material You.
 * - Android 12 ke atas: warna dinamis mengikuti wallpaper.
 * - Android di bawahnya: palet dasar Material You (bawaan Material 3).
 * Terang/gelap selalu mengikuti sistem. Tidak ada tema lain.
 */
object ThemeKit {
    /** Konteks bertema untuk bola, pil, dan semua jendela mengambang. */
    fun serviceContext(base: Context): Context = ContextThemeWrapper(base, R.style.Theme_FloatYou)
}
