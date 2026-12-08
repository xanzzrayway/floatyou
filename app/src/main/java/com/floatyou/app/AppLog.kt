package com.floatyou.app

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Log kecil untuk melacak kenapa bola hilang. Dilihat lewat tombol "Lihat log" di aplikasi. */
object AppLog {
    private const val KEY = "log"
    private fun sp(c: Context) = c.getSharedPreferences("floatyou_log", Context.MODE_PRIVATE)

    fun add(c: Context, msg: String) {
        try {
            val t = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            val old = (sp(c).getString(KEY, "") ?: "").split("\n").filter { it.isNotBlank() }.takeLast(39)
            sp(c).edit().putString(KEY, (old + "$t $msg").joinToString("\n")).commit()
        } catch (_: Exception) {
        }
    }

    fun get(c: Context): String = sp(c).getString(KEY, "") ?: ""

    fun clear(c: Context) {
        sp(c).edit().remove(KEY).commit()
    }
}
