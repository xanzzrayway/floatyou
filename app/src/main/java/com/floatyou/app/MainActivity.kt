package com.floatyou.app

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Button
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
import com.google.android.material.textfield.TextInputEditText

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: AppAdapter
    private lateinit var sw: MaterialSwitch
    private lateinit var status: TextView
    private lateinit var empty: TextView
    private var syncing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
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
        val all = installedApps()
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

    private fun addManual(pkg: String) {
        if (pkg.isEmpty()) {
            toast("Ketik nama paket dulu")
            return
        }
        if (packageManager.getLaunchIntentForPackage(pkg) == null) {
            toast("Paket tidak ditemukan atau tidak bisa dibuka")
            return
        }
        addApp(pkg)
    }

    private fun addApp(pkg: String) {
        if (AppStore.add(this, pkg)) toast("Ditambahkan") else toast("Sudah ada di panel")
        refresh()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
