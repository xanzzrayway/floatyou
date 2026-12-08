package com.floatyou.app

import android.content.Context

data class AppItem(val pkg: String, val label: String)

object AppStore {
    private val DEFAULTS = listOf(
        "com.android.chrome", "com.whatsapp", "com.google.android.youtube",
        "com.instagram.android", "org.telegram.messenger", "com.google.android.apps.maps",
        "com.google.android.calculator", "com.android.calculator2",
        "com.google.android.apps.messaging", "com.spotify.music", "com.termux"
    )

    private fun sp(c: Context) = c.getSharedPreferences("floatyou", Context.MODE_PRIVATE)

    fun get(c: Context): MutableList<String> {
        val raw = sp(c).getString("apps", null)
        if (raw == null) {
            val d = DEFAULTS.filter { c.packageManager.getLaunchIntentForPackage(it) != null }.toMutableList()
            save(c, d)
            return d
        }
        return raw.split(",").filter { it.isNotBlank() }.toMutableList()
    }

    private fun save(c: Context, l: List<String>) {
        sp(c).edit().putString("apps", l.joinToString(",")).apply()
    }

    fun add(c: Context, pkg: String): Boolean {
        val l = get(c)
        if (pkg in l) return false
        l.add(pkg)
        save(c, l)
        return true
    }

    fun remove(c: Context, pkg: String) {
        val l = get(c)
        l.remove(pkg)
        save(c, l)
    }

    fun labelOf(c: Context, pkg: String): String = try {
        val pm = c.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }
}
