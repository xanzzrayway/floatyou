package com.floatyou.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Logo situs (favicon): diunduh sekali, lalu disimpan di cache. */
object Favicons {
    private val mem = HashMap<String, Bitmap>()

    fun host(id: String): String? = try {
        Uri.parse(id.substringAfter("|")).host
    } catch (_: Exception) {
        null
    }

    fun get(ctx: Context, host: String, cb: (Bitmap) -> Unit) {
        mem[host]?.let { cb(it); return }
        val app = ctx.applicationContext
        val file = File(app.cacheDir, "fav_" + host.replace(Regex("[^a-zA-Z0-9.]"), "_") + ".png")
        Thread {
            var bmp: Bitmap? = try {
                if (file.exists()) BitmapFactory.decodeFile(file.path) else null
            } catch (_: Exception) {
                null
            }
            if (bmp == null) {
                bmp = try {
                    val conn = URL("https://www.google.com/s2/favicons?sz=128&domain=$host").openConnection() as HttpURLConnection
                    conn.connectTimeout = 4000
                    conn.readTimeout = 4000
                    val b = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                    if (b != null) {
                        try { file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } catch (_: Exception) {}
                    }
                    b
                } catch (_: Exception) {
                    null
                }
            }
            val result = bmp
            if (result != null) {
                synchronized(mem) { mem[host] = result }
                Handler(Looper.getMainLooper()).post { cb(result) }
            }
        }.start()
    }
}
