package com.floatyou.app

import java.lang.reflect.InvocationTargetException

/**
 * Mengubah DPI sistem. Percobaan pertama memanggil layanan jendela langsung (tanpa `cmd`/`wm`),
 * cadangannya perintah `wm density`. Keduanya butuh izin WRITE_SECURE_SETTINGS dari ADB.
 * Jalankan di thread latar.
 */
object Dpi {
    private fun userId() = android.os.Process.myUid() / 100000
    private val INT = Int::class.javaPrimitiveType

    private fun iwm(): Any {
        HiddenApi.unlock()
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("getService", String::class.java).invoke(null, "window")
        val stub = Class.forName("android.view.IWindowManager\$Stub")
        return stub.getMethod("asInterface", Class.forName("android.os.IBinder")).invoke(null, binder)!!
    }

    private fun iface() = Class.forName("android.view.IWindowManager")

    private fun err(e: Throwable): String {
        val t = if (e is InvocationTargetException) (e.targetException ?: e) else e
        return "${t.javaClass.simpleName}: ${t.message ?: ""}".take(160)
    }

    private fun shell(vararg args: String): Pair<Int, String> = try {
        val p = ProcessBuilder("/system/bin/wm", *args).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        var code = p.waitFor()
        if (out.contains("Exception") || out.contains("Can't find") || out.contains("denied")) code = 1
        code to out
    } catch (e: Exception) {
        -1 to (e.message ?: "error")
    }

    fun physical(): Int? {
        try {
            val r = iface().getMethod("getInitialDisplayDensity", INT).invoke(iwm(), 0)
            if (r is Int && r > 0) return r
        } catch (_: Throwable) {
        }
        val (_, out) = shell("density")
        return Regex("Physical density:\\s*(\\d+)").find(out)?.groupValues?.get(1)?.toIntOrNull()
    }

    fun set(dpi: Int): Pair<Int, String> {
        return try {
            iface().getMethod("setForcedDisplayDensityForUser", INT, INT, INT).invoke(iwm(), 0, dpi, userId())
            0 to "ok"
        } catch (e: Throwable) {
            val first = err(e)
            val (code, out) = shell("density", dpi.toString())
            if (code == 0) 0 to out else 1 to "$first | wm: ${out.take(60)}"
        }
    }

    /** Terapkan DPI sebagai persen dari DPI bawaan. */
    fun applyPercent(pct: Int): Pair<Int, String> {
        val p = physical() ?: return 1 to "DPI bawaan tidak terbaca"
        return set(p * pct / 100)
    }

    fun reset(): Pair<Int, String> {
        return try {
            iface().getMethod("clearForcedDisplayDensityForUser", INT, INT).invoke(iwm(), 0, userId())
            0 to "ok"
        } catch (e: Throwable) {
            val first = err(e)
            val (code, out) = shell("density", "reset")
            if (code == 0) 0 to out else 1 to "$first | wm: ${out.take(60)}"
        }
    }
}
