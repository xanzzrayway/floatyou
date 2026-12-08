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

    // Item mengambang yang selalu jalan tanpa pengaturan apa pun
    val PRESETS = listOf(
        AppItem("builtin:notes", "Catatan (mengambang)"),
        AppItem("builtin:calc", "Kalkulator (mengambang)"),
        AppItem("web:Google|https://www.google.com", "Google (browser mengambang)"),
        AppItem("web:YouTube|https://m.youtube.com", "YouTube (web mengambang)")
    )

    fun isVirtual(id: String) = id.startsWith("web:") || id.startsWith("builtin:")

    private fun sp(c: Context) = c.getSharedPreferences("floatyou", Context.MODE_PRIVATE)

    private fun parse(raw: String): MutableList<String> {
        val parts = if (raw.contains("\n") || raw.contains("web:")) raw.split("\n") else raw.split(",")
        return parts.filter { it.isNotBlank() }.toMutableList()
    }

    fun get(c: Context): MutableList<String> {
        val s = sp(c)
        val raw = s.getString("apps", null)
        val list: MutableList<String> = if (raw == null) {
            DEFAULTS.filter { c.packageManager.getLaunchIntentForPackage(it) != null }.toMutableList()
        } else parse(raw)
        if (!s.getBoolean("presets_v1", false)) {
            list.addAll(0, PRESETS.map { it.pkg }.filter { it !in list })
            save(c, list)
            s.edit().putBoolean("presets_v1", true).apply()
        } else if (raw == null) {
            save(c, list)
        }
        return list
    }

    private fun save(c: Context, l: List<String>) {
        sp(c).edit().putString("apps", l.joinToString("\n")).apply()
    }

    fun add(c: Context, id: String): Boolean {
        val l = get(c)
        if (id in l) return false
        l.add(id)
        save(c, l)
        return true
    }

    fun remove(c: Context, id: String) {
        val l = get(c)
        l.remove(id)
        save(c, l)
    }

    fun getInt(c: Context, key: String, def: Int): Int = sp(c).getInt(key, def)

    fun setInt(c: Context, key: String, v: Int) {
        sp(c).edit().putInt(key, v).apply()
    }

    fun labelOf(c: Context, id: String): String = when {
        id == "builtin:notes" -> "Catatan"
        id == "builtin:calc" -> "Kalkulator"
        id.startsWith("web:") -> id.removePrefix("web:").substringBefore("|")
        else -> try {
            val pm = c.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(id, 0)).toString()
        } catch (e: Exception) {
            id
        }
    }
}
