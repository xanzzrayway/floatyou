package com.floatyou.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.util.DisplayMetrics
import android.view.WindowManager

/**
 * Blur asli untuk semua versi Android: layar ditangkap satu kali (lewat izin rekam layar),
 * dikecilkan, dikaburkan, lalu ditampilkan di belakang pil.
 */
object ScreenBlur {
    @Volatile var resultCode = 0
    @Volatile var data: Intent? = null

    fun granted() = data != null

    /** Ambil satu gambar layar yang sudah dikaburkan. cb dipanggil di thread handler; null jika gagal. */
    fun capture(ctx: Context, p: MediaProjection, handler: Handler, strengthPct: Int, cb: (Bitmap?) -> Unit) {
        val dm = DisplayMetrics()
        (ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(dm)
        val scale = 5
        val w = (dm.widthPixels / scale).coerceAtLeast(1)
        val h = (dm.heightPixels / scale).coerceAtLeast(1)
        val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        var done = false
        var vd: VirtualDisplay? = null

        fun finish(bmp: Bitmap?) {
            if (done) return
            done = true
            try { vd?.release() } catch (_: Exception) {}
            try { reader.close() } catch (_: Exception) {}
            cb(bmp)
        }

        reader.setOnImageAvailableListener({ r ->
            if (!done) {
                val img = try { r.acquireLatestImage() } catch (_: Exception) { null }
                if (img != null) {
                    val raw = try { toBitmap(img, w, h) } catch (_: Exception) { null }
                    img.close()
                    finish(raw?.let { blur(it, strengthPct) })
                }
            }
        }, handler)

        try {
            vd = p.createVirtualDisplay(
                "floatyou-blur", w, h, dm.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, handler
            )
        } catch (e: Exception) {
            AppLog.add(ctx, "tangkap layar gagal: ${e.message}")
            finish(null)
            return
        }
        handler.postDelayed({ finish(null) }, 700)
    }

    private fun toBitmap(img: Image, w: Int, h: Int): Bitmap {
        val plane = img.planes[0]
        val rowPadding = plane.rowStride - plane.pixelStride * w
        val full = Bitmap.createBitmap(w + rowPadding / plane.pixelStride, h, Bitmap.Config.ARGB_8888)
        full.copyPixelsFromBuffer(plane.buffer)
        return if (full.width != w) Bitmap.createBitmap(full, 0, 0, w, h) else full
    }

    /** Kabur kotak (3 putaran) pada gambar kecil, cukup cepat dan hasilnya halus. */
    fun blur(src: Bitmap, strengthPct: Int): Bitmap {
        val r = (1 + strengthPct / 100f * 6f).toInt()
        val w = src.width
        val h = src.height
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        repeat(3) {
            pass(px, w, h, r, true)
            pass(px, w, h, r, false)
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun pass(px: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val len = if (horizontal) w else h
        val lines = if (horizontal) h else w
        val tmp = IntArray(len)
        val div = 2 * r + 1
        for (line in 0 until lines) {
            var a = 0
            var rr = 0
            var g = 0
            var b = 0
            for (i in -r..r) {
                val p = px[at(horizontal, line, i.coerceIn(0, len - 1), w)]
                a += p ushr 24
                rr += (p shr 16) and 255
                g += (p shr 8) and 255
                b += p and 255
            }
            for (i in 0 until len) {
                tmp[i] = ((a / div) shl 24) or ((rr / div) shl 16) or ((g / div) shl 8) or (b / div)
                val add = px[at(horizontal, line, (i + r + 1).coerceAtMost(len - 1), w)]
                val rem = px[at(horizontal, line, (i - r).coerceAtLeast(0), w)]
                a += (add ushr 24) - (rem ushr 24)
                rr += ((add shr 16) and 255) - ((rem shr 16) and 255)
                g += ((add shr 8) and 255) - ((rem shr 8) and 255)
                b += (add and 255) - (rem and 255)
            }
            for (i in 0 until len) px[at(horizontal, line, i, w)] = tmp[i]
        }
    }

    private fun at(horizontal: Boolean, line: Int, i: Int, w: Int) = if (horizontal) line * w + i else i * w + line
}
