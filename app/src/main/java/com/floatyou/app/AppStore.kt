package com.floatyou.app

import android.content.Context
import android.content.Intent
import android.net.Uri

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

    fun installedApps(c: Context): List<AppItem> {
        val pm = c.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .map { AppItem(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .distinctBy { it.pkg }
            .filter { it.pkg != c.packageName }
            .sortedBy { it.label.lowercase() }
    }

    /** Tambah dari teks bebas: nama paket aplikasi terpasang, atau URL web/game. Mengembalikan pesan untuk pengguna. */
    fun addManual(c: Context, text: String): String {
        val t = text.trim()
        if (t.isEmpty()) return "Ketik nama paket atau URL dulu"
        if (c.packageManager.getLaunchIntentForPackage(t) != null) {
            return if (add(c, t)) "Ditambahkan" else "Sudah ada di panel"
        }
        val looksUrl = t.startsWith("http://") || t.startsWith("https://") || (t.contains(".") && !t.contains(" "))
        if (looksUrl) {
            val url = if (t.startsWith("http")) t else "https://$t"
            val host = Uri.parse(url).host?.removePrefix("www.") ?: t
            return if (add(c, "web:$host|$url")) "Ditambahkan: $host" else "Sudah ada di panel"
        }
        return "Tidak ditemukan. Ketik nama paket yang benar atau URL web/game"
    }

    /** Ikon (logo) untuk item bawaan/web, tanpa huruf. */
    fun iconRes(id: String): Int = when {
        id == "builtin:notes" -> R.drawable.ic_note
        id == "builtin:calc" -> R.drawable.ic_calc
        id.startsWith("web:") -> {
            val u = id.substringAfter("|").lowercase()
            when {
                "youtube" in u -> R.drawable.ic_play
                "google" in u -> R.drawable.ic_search
                else -> R.drawable.ic_web
            }
        }
        else -> R.drawable.ic_apps
    }

    /** Ubah teks bebas jadi item (nama paket terpasang atau URL). Item null = gagal, pesan menjelaskan. */
    fun resolveManual(c: Context, text: String): Pair<AppItem?, String> {
        val t = text.trim()
        if (t.isEmpty()) return null to "Ketik nama paket atau URL dulu"
        if (c.packageManager.getLaunchIntentForPackage(t) != null) return AppItem(t, labelOf(c, t)) to ""
        val looksUrl = t.startsWith("http://") || t.startsWith("https://") || (t.contains(".") && !t.contains(" "))
        if (looksUrl) {
            val url = if (t.startsWith("http")) t else "https://$t"
            val host = Uri.parse(url).host?.removePrefix("www.") ?: t
            return AppItem("web:$host|$url", host) to ""
        }
        return null to "Tidak ditemukan. Ketik nama paket yang benar atau URL web/game"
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
