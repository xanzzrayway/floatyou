package com.floatyou.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputEditText

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: AppAdapter
    private lateinit var sw: MaterialSwitch
    private lateinit var status: TextView
    private lateinit var empty: TextView
    private var syncing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeKit.applyOverlay(this, theme)
        setContentView(R.layout.activity_main)
        val hero = findViewById<View>(R.id.hero)
        hero.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                com.google.android.material.color.MaterialColors.getColor(hero, com.google.android.material.R.attr.colorPrimary),
                com.google.android.material.color.MaterialColors.getColor(hero, com.google.android.material.R.attr.colorTertiary)
            )
        ).apply { cornerRadius = 32 * resources.displayMetrics.density }
        sw = findViewById(R.id.switchFloat)
        status = findViewById(R.id.status)
        empty = findViewById(R.id.empty)

        val rv = findViewById<RecyclerView>(R.id.rvApps)
        adapter = AppAdapter(emptyList(), onClick = {}, onRemove = {
            AppStore.remove(this, it.pkg)
            refresh()
        })
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        sw.setOnCheckedChangeListener { _, on -> if (!syncing) onToggle(on) }
        findViewById<Button>(R.id.btnFreeform).setOnClickListener { enableFreeform() }
        findViewById<Button>(R.id.btnAdb).setOnClickListener { showAdb() }
        findViewById<View>(R.id.fabAdd).setOnClickListener { showAddDialog() }
        findViewById<Button>(R.id.btnDev).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            } catch (e: Exception) {
                toast("Aktifkan Opsi Pengembang dulu: Pengaturan > Tentang ponsel > ketuk Nomor build 7x")
            }
        }
        findViewById<Button>(R.id.btnBattery).setOnClickListener { requestBattery() }
        findViewById<Button>(R.id.btnAppInfo).setOnClickListener {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        findViewById<Button>(R.id.btnLog).setOnClickListener { showLog() }
        findViewById<View>(R.id.btnMenu).setOnClickListener { v ->
            PopupMenu(this, v).apply {
                menuInflater.inflate(R.menu.main_menu, menu)
                setOnMenuItemClickListener { item ->
                    when (item.itemId) {
                        R.id.menu_theme -> openSettings("theme")
                        R.id.menu_transp -> openSettings("transp")
                        R.id.menu_apps -> openSettings("apps")
                        R.id.menu_log -> showLog()
                    }
                    true
                }
            }.show()
        }
        findViewById<Button>(R.id.btnResetDpi).setOnClickListener {
            AppStore.setInt(this, "dpi_auto", 0)
            Thread {
                val (c, o) = Dpi.reset()
                runOnUiThread { toast(if (c == 0) "DPI dikembalikan ke bawaan" else "Gagal: ${o.take(80)}") }
            }.start()
        }
        setupSlider(R.id.sliderW, R.id.lblW, "win_w", 90, "Lebar jendela", "%", false)
        setupSlider(R.id.sliderH, R.id.lblH, "win_h", 55, "Tinggi jendela", "%", false)
        setupSlider(R.id.sliderZ, R.id.lblZ, "web_zoom", 100, "Skala isi web", "%", false)
        setupSlider(R.id.sliderB, R.id.lblB, "bubble", 56, "Ukuran bola", " dp", true)

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
        setSwitch(FloatingService.running)
        val f = FloatLauncher.freeformOn(this)
        val r = FloatLauncher.resizableOn(this)
        findViewById<TextView>(R.id.freeStatus).text =
            "Freeform: ${if (f) "aktif" else "MATI"}  \u2022  Paksa resize: ${if (r) "aktif" else "MATI"}"
    }

    private fun setupSlider(sliderId: Int, labelId: Int, key: String, def: Int, name: String, unit: String, restart: Boolean) {
        val s = findViewById<Slider>(sliderId)
        val l = findViewById<TextView>(labelId)
        val v = AppStore.getInt(this, key, def).toFloat().coerceIn(s.valueFrom, s.valueTo)
        s.value = v
        l.text = "$name: ${v.toInt()}$unit"
        s.addOnChangeListener { _, value, _ ->
            l.text = "$name: ${value.toInt()}$unit"
            AppStore.setInt(this, key, value.toInt())
        }
        if (restart) {
            s.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
                override fun onStartTrackingTouch(slider: Slider) {}
                override fun onStopTrackingTouch(slider: Slider) {
                    if (FloatingService.running) {
                        AppStore.setInt(this@MainActivity, "dpi_keep_once", 1)
                        FloatingService.stop(this@MainActivity)
                        FloatingService.start(this@MainActivity)
                    }
                }
            })
        }
    }

    private fun setSwitch(v: Boolean) {
        syncing = true
        sw.isChecked = v
        syncing = false
        status.text = if (v) "Aktif" else "Mati"
    }

    private fun onToggle(on: Boolean) {
        if (on) {
            if (!Settings.canDrawOverlays(this)) {
                setSwitch(false)
                toast("Izinkan 'tampil di atas aplikasi lain', lalu aktifkan lagi")
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                return
            }
            FloatingService.start(this)
        } else {
            FloatingService.stop(this)
        }
        status.text = if (on) "Aktif" else "Mati"
    }

    private fun refresh() {
        val list = AppStore.get(this).map { AppItem(it, AppStore.labelOf(this, it)) }
        adapter.submit(list)
        empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun enableFreeform() {
        try {
            Settings.Global.putInt(contentResolver, "enable_freeform_support", 1)
            Settings.Global.putInt(contentResolver, "force_resizable_activities", 1)
            toast("Berhasil. Restart HP agar aktif penuh.")
        } catch (e: SecurityException) {
            showAdb()
        }
    }

    private fun showAdb() {
        val cmd = "pm grant $packageName android.permission.WRITE_SECURE_SETTINGS\n" +
                "settings put global enable_freeform_support 1\n" +
                "settings put global force_resizable_activities 1"
        MaterialAlertDialogBuilder(this)
            .setTitle("Perintah ADB")
            .setMessage("Jalankan di adb shell (bisa lewat Termux + Wireless debugging), lalu restart HP:\n\n$cmd")
            .setPositiveButton("Salin") { _, _ ->
                getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("adb", cmd))
                toast("Disalin")
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun installedApps(): List<AppItem> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return packageManager.queryIntentActivities(i, 0)
            .map { AppItem(it.activityInfo.packageName, it.loadLabel(packageManager).toString()) }
            .distinctBy { it.pkg }
            .filter { it.pkg != packageName }
            .sortedBy { it.label.lowercase() }
    }

    private fun showAddDialog() {
        val v = layoutInflater.inflate(R.layout.dialog_add, null)
        val input = v.findViewById<TextInputEditText>(R.id.input)
        val list = v.findViewById<RecyclerView>(R.id.list)
        val all = AppStore.PRESETS + installedApps()
        lateinit var dlg: AlertDialog
        val ad = AppAdapter(all, onClick = {
            addApp(it.pkg)
            dlg.dismiss()
        })
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = ad
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s.toString().trim().lowercase()
                ad.submit(all.filter { it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) })
            }
        })
        dlg = MaterialAlertDialogBuilder(this)
            .setTitle("Tambah aplikasi")
            .setView(v)
            .setNegativeButton("Batal", null)
            .setNeutralButton("Tambah manual") { _, _ -> addManual(input.text.toString().trim()) }
            .create()
        dlg.show()
    }

    private fun addManual(text: String) {
        if (text.isEmpty()) {
            toast("Ketik nama paket atau URL dulu")
            return
        }
        if (packageManager.getLaunchIntentForPackage(text) != null) {
            addApp(text)
            return
        }
        val looksUrl = text.startsWith("http://") || text.startsWith("https://") ||
                (text.contains(".") && !text.contains(" "))
        if (looksUrl) {
            val url = if (text.startsWith("http")) text else "https://$text"
            val host = Uri.parse(url).host?.removePrefix("www.") ?: text
            addApp("web:$host|$url")
            return
        }
        toast("Tidak ditemukan. Ketik nama paket yang benar atau URL web/game")
    }

    private fun addApp(pkg: String) {
        if (AppStore.add(this, pkg)) toast("Ditambahkan") else toast("Sudah ada di panel")
        refresh()
    }

    private fun openSettings(section: String) {
        startActivity(Intent(this, SettingsActivity::class.java).putExtra("section", section))
    }

    private fun requestBattery() {
        val pm = getSystemService(PowerManager::class.java)
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            toast("Sudah diizinkan")
            return
        }
        try {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    private fun showLog() {
        val text = AppLog.get(this).ifBlank { "Log kosong" }
        MaterialAlertDialogBuilder(this)
            .setTitle("Log")
            .setMessage(text)
            .setPositiveButton("Salin") { _, _ ->
                getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("log", text))
                toast("Disalin")
            }
            .setNegativeButton("Hapus") { _, _ -> AppLog.clear(this) }
            .setNeutralButton("Tutup", null)
            .show()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
