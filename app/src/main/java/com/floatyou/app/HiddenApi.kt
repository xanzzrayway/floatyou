package com.floatyou.app

import java.lang.reflect.Method

/**
 * Android 9 menyembunyikan sebagian API sistem dari aplikasi biasa (NoSuchMethodException).
 * Refleksi ganda ini meminta sistem membuka batasan itu untuk proses FloatYou saja.
 * Hanya dipakai untuk fitur DPI.
 */
object HiddenApi {
    @Volatile
    private var done = false

    fun unlock() {
        if (done) return
        try {
            val forName = Class::class.java.getDeclaredMethod("forName", String::class.java)
            val getDeclaredMethod = Class::class.java.getDeclaredMethod(
                "getDeclaredMethod", String::class.java, arrayOf<Class<*>>()::class.java
            )
            val vmRuntimeClass = forName.invoke(null, "dalvik.system.VMRuntime") as Class<*>
            val getRuntime = getDeclaredMethod.invoke(vmRuntimeClass, "getRuntime", null) as Method
            val setExemptions = getDeclaredMethod.invoke(
                vmRuntimeClass, "setHiddenApiExemptions", arrayOf<Class<*>>(Array<String>::class.java)
            ) as Method
            val vmRuntime = getRuntime.invoke(null)
            setExemptions.invoke(vmRuntime, arrayOf("L") as Any)
            done = true
            AppLog.add(appCtx ?: return, "batasan API tersembunyi dibuka")
        } catch (_: Throwable) {
        }
    }

    @Volatile
    var appCtx: android.content.Context? = null
}
