package com.floatyou.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.widget.NestedScrollView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.google.android.material.textfield.TextInputEditText

/** Pengaturan lengkap: tema, transparansi/blur, dan pilihan aplikasi di bola. */
class SettingsActivity : AppCompatActivity() {
    private var ready = false
    private var realSync = false
    private lateinit var realSwitch: MaterialSwitch

    private val capLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val data = r.data
        if (r.resultCode == RESULT_OK && data != null) {
            ScreenBlur.resultCode = r.resultCode
            ScreenBlur.data = data
            AppStore.setInt(this, "blur_real", 1)
            toast("Blur asli aktif")
        } else {
            AppStore.setInt(this, "blur_real", 0)
            setRealSwitch(false)
            toast("Izin rekam layar ditolak, latar hanya diredupkan")
        }
        FloatingService.poke(this, FloatingService.ACTION_APPLY)
    }

    private fun setRealSwitch(v: Boolean) {
        realSync = true
        realSwitch.isChecked = v
        realSync = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeKit.applyOverlay(this, theme)
        setContentView(R.layout.activity_settings)
        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }
        setupTheme()
        setupTransparency()
        setupApps()
        ready = true

        val sec = intent.getStringExtra("section")
        if (sec != null) {
            val scroll = findViewById<NestedScrollView>(R.id.scroll)
            val target = findViewById<View>(
                when (sec) {
                    "theme" -> R.id.secTheme
                    "transp" -> R.id.secTransp
                    else -> R.id.secApps
                }
            )
            scroll.post { scroll.smoothScrollTo(0, target.top) }
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    // ---------------- Tema ----------------
    private fun setupTheme() {
        val toggle = findViewById<MaterialButtonToggleGroup>(R.id.toggleMode)
        toggle.check(
            when (ThemeKit.mode(this)) {
                1 -> R.id.btnModeLight
                2 -> R.id.btnModeDark
                else -> R.id.btnModeSys
            }
        )
        toggle.addOnButtonCheckedListener { _, id, checked ->
            if (!checked || !ready) return@addOnButtonCheckedListener
            val m = when (id) {
                R.id.btnModeLight -> 1
                R.id.btnModeDark -> 2
                else -> 0
            }
            if (m == ThemeKit.mode(this)) return@addOnButtonCheckedListener
            AppStore.setInt(this, "theme_mode", m)
            FloatingService.poke(this, FloatingService.ACTION_RETHEME)
            // Mengubah mode malam otomatis memulai ulang halaman ini bila tampilannya berubah
            AppCompatDelegate.setDefaultNightMode(ThemeKit.delegateMode(this))
        }

        val d = resources.displayMetrics.density
        val box = findViewById<LinearLayout>(R.id.swatches)
        val sel = ThemeKit.palette(this)
        val onSurface = MaterialColors.getColor(box, com.google.android.material.R.attr.colorOnSurface)
        ThemeKit.SWATCHES.forEachIndexed { i, color ->
            val v = ImageView(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    if (i == sel) setStroke((3 * d).toInt(), onSurface)
                }
                if (i == sel) {
                    setImageResource(R.drawable.ic_check)
                    setColorFilter(Color.WHITE)
                    val p = (10 * d).toInt()
                    setPadding(p, p, p, p)
                }
                contentDescription = ThemeKit.PALETTE_NAMES[i]
                setOnClickListener {
                    if (i != ThemeKit.palette(this@SettingsActivity)) {
                        AppStore.setInt(this@SettingsActivity, "theme_palette", i)
                        FloatingService.poke(this@SettingsActivity, FloatingService.ACTION_RETHEME)
                        recreate()
                    }
                }
            }
            box.addView(v, LinearLayout.LayoutParams((44 * d).toInt(), (44 * d).toInt()).apply { marginEnd = (12 * d).toInt() })
        }
    }

    // ---------------- Transparansi dan blur ----------------
    private fun setupTransparency() {
        bindSlider(R.id.sliderTBubble, R.id.lblTBubble, 100 - AppStore.getInt(this, "bubble_alpha", 95), "Transparansi bola") {
            AppStore.setInt(this, "bubble_alpha", 100 - it)
        }
        bindSlider(R.id.sliderTPill, R.id.lblTPill, 100 - AppStore.getInt(this, "pill_alpha", 100), "Transparansi pil dan jendela") {
            AppStore.setInt(this, "pill_alpha", 100 - it)
        }
        bindSlider(R.id.sliderBlur, R.id.lblBlur, AppStore.getInt(this, "bg_blur", 35), "Blur latar saat bola ditekan") {
            AppStore.setInt(this, "bg_blur", it)
        }
        realSwitch = findViewById(R.id.switchRealBlur)
        setRealSwitch(AppStore.getInt(this, "blur_real", 0) == 1 && ScreenBlur.granted())
        realSwitch.setOnCheckedChangeListener { _, on ->
            if (realSync) return@setOnCheckedChangeListener
            if (on) {
                val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                capLauncher.launch(mgr.createScreenCaptureIntent())
            } else {
                AppStore.setInt(this, "blur_real", 0)
                ScreenBlur.data = null
                FloatingService.poke(this, FloatingService.ACTION_APPLY)
            }
        }
        findViewById<TextView>(R.id.noteBlur).text =
            "Blur asli menangkap layar sebentar saat pil dibuka (perlu izin sekali, hilang bila aplikasi dimatikan sistem). " +
                if (Build.VERSION.SDK_INT >= 31) "Di Android 12 ke atas tanpa izin pun latar diburamkan oleh sistem."
                else "Tanpa izin, latar hanya diredupkan."
    }

    private fun bindSlider(sid: Int, lid: Int, cur: Int, title: String, onSet: (Int) -> Unit) {
        val s = findViewById<Slider>(sid)
        val l = findViewById<TextView>(lid)
        val v = cur.toFloat().coerceIn(s.valueFrom, s.valueTo)
        s.value = v
        l.text = "$title: ${v.toInt()}%"
        s.addOnChangeListener { _, value, fromUser ->
            l.text = "$title: ${value.toInt()}%"
            if (fromUser) onSet(value.toInt())
        }
        s.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) {}
            override fun onStopTrackingTouch(slider: Slider) {
                FloatingService.poke(this@SettingsActivity, FloatingService.ACTION_APPLY)
            }
        })
    }

    // ---------------- Pilihan aplikasi di bola ----------------
    private fun setupApps() {
        val rv = findViewById<RecyclerView>(R.id.rvSelect)
        val search = findViewById<TextInputEditText>(R.id.searchApps)
        val selected = AppStore.get(this).toMutableSet()
        val extra = AppStore.get(this)
            .filter { AppStore.isVirtual(it) && AppStore.PRESETS.none { p -> p.pkg == it } }
            .map { AppItem(it, AppStore.labelOf(this, it)) }
        var all = (AppStore.PRESETS + extra + AppStore.installedApps(this))
            .distinctBy { it.pkg }
            .sortedByDescending { it.pkg in selected }

        val adapter = SelectAdapter(all, selected) { item, on ->
            if (on) AppStore.add(this, item.pkg) else AppStore.remove(this, item.pkg)
        }
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s.toString().trim().lowercase()
                adapter.submit(all.filter { it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) })
            }
        })

        findViewById<Button>(R.id.btnAddManual).setOnClickListener {
            val (item, msg) = AppStore.resolveManual(this, search.text?.toString() ?: "")
            if (item == null) {
                toast(msg)
            } else {
                if (AppStore.add(this, item.pkg)) toast("Ditambahkan: ${item.label}") else toast("Sudah ada di bola")
                selected.add(item.pkg)
                if (all.none { it.pkg == item.pkg }) all = listOf(item) + all
                adapter.submit(all)
            }
        }
    }
}

class SelectAdapter(
    private var items: List<AppItem>,
    private val selected: MutableSet<String>,
    private val onToggle: (AppItem, Boolean) -> Unit
) : RecyclerView.Adapter<SelectAdapter.VH>() {

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val icon: ImageView = v.findViewById(R.id.icon)
        val name: TextView = v.findViewById(R.id.name)
        val check: MaterialSwitch = v.findViewById(R.id.check)
    }

    fun submit(list: List<AppItem>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_select, parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val item = items[position]
        val ctx = h.itemView.context
        val d = ctx.resources.displayMetrics.density
        h.icon.clearColorFilter()
        h.icon.setPadding(0, 0, 0, 0)
        h.icon.tag = item.pkg
        if (AppStore.isVirtual(item.pkg)) {
            val pad = (6 * d).toInt()
            h.icon.setImageResource(AppStore.iconRes(item.pkg))
            h.icon.setColorFilter(MaterialColors.getColor(h.icon, com.google.android.material.R.attr.colorPrimary))
            h.icon.setPadding(pad, pad, pad, pad)
            val host = if (item.pkg.startsWith("web:")) Favicons.host(item.pkg) else null
            if (host != null) {
                Favicons.get(ctx, host) { bmp ->
                    if (h.icon.tag == item.pkg) {
                        h.icon.clearColorFilter()
                        h.icon.setImageBitmap(bmp)
                    }
                }
            }
        } else {
            try {
                h.icon.setImageDrawable(ctx.packageManager.getApplicationIcon(item.pkg))
            } catch (e: Exception) {
                h.icon.setImageResource(R.drawable.ic_apps)
            }
        }
        h.name.text = item.label
        h.check.setOnCheckedChangeListener(null)
        h.check.isChecked = item.pkg in selected
        h.check.setOnCheckedChangeListener { _, on ->
            if (on) selected.add(item.pkg) else selected.remove(item.pkg)
            onToggle(item, on)
        }
        h.itemView.setOnClickListener { h.check.toggle() }
    }
}
