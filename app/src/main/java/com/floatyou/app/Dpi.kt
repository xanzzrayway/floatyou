package com.floatyou.app

/** Mengubah DPI sistem lewat perintah `wm density` (butuh izin WRITE_SECURE_SETTINGS dari ADB). Jalankan di thread latar. */
object Dpi {
    private fun run(vararg args: String): Pair<Int, String> = try {
        val p = ProcessBuilder(*args).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        p.waitFor() to out
    } catch (e: Exception) {
        -1 to (e.message ?: "error")
    }

    fun physical(): Int? {
        val (_, out) = run("/system/bin/wm", "density")
        return Regex("Physical density:\\s*(\\d+)").find(out)?.groupValues?.get(1)?.toIntOrNull()
    }

    fun set(dpi: Int) = run("/system/bin/wm", "density", dpi.toString())

    fun reset() = run("/system/bin/wm", "density", "reset")
}
