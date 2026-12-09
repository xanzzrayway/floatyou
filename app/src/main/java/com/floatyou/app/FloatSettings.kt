package com.floatyou.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors

/** Menu pengaturan yang muncul langsung dari bola. */
@SuppressLint("ClickableViewAccessibility")
class FloatSettings(
    private val ctx: Context,
    private val wm: WindowManager,
    private val onBubbleSize: (Int) -> Unit,
    private val onBubbleAlpha: (Int) -> Unit,
    private val onClosed: () -> Unit
) {
    private val ui = Handler(Looper.getMainLooper())
    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()
    private fun col(attr: Int, def: Int) = MaterialColors.getColor(ctx, attr, def)

    private var root: View? = null
    private var physical = 0
    private var dpiPct = 100
    private var left = 0
    private var counting = false
    private lateinit var dpiLabel: TextView
    private lateinit var status: TextView
    private lateinit var keepBtn: MaterialButton
    private var tick: Runnable? = null

    private val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
    private val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

    private fun seekRow(
        parent: LinearLayout, title: String, lo: Int, hi: Int, cur: Int,
        fmt: (Int) -> String, onChange: (Int) -> Unit
    ) {
        val cText = col(com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val tv = TextView(ctx).apply {
            text = "$title: ${fmt(cur)}"
            setTextColor(cText)
            textSize = 14f
        }
        val sb = SeekBar(ctx).apply {
            min = lo
            max = hi
            progress = cur
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    tv.text = "$title: ${fmt(p)}"
                    if (fromUser) onChange(p)
                }

                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        parent.addView(tv, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(12) })
        parent.addView(sb, LinearLayout.LayoutParams(MATCH, WRAP))
    }

    fun show() {
        val dm = ctx.resources.displayMetrics
        val cBg = col(com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.WHITE)
        val cText = col(com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val cVar = col(com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(20))
        }

        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(TextView(ctx).apply {
            text = "Pengaturan bola"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(cText)
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(ImageView(ctx).apply {
            setImageResource(R.drawable.ic_close)
            setColorFilter(cText)
            val p = dp(8)
            setPadding(p, p, p, p)
            setOnClickListener { close() }
        }, LinearLayout.LayoutParams(dp(40), dp(40)))
        box.addView(head)

        seekRow(box, "Ukuran bola", 40, 80, AppStore.getInt(ctx, "bubble", 56), { "$it dp" }) { onBubbleSize(it) }
        // Transparansi = 100 - opasitas
        val opacity = AppStore.getInt(ctx, "bubble_alpha", 95)
        seekRow(box, "Transparansi bola", 0, 80, 100 - opacity, { "$it%" }) { onBubbleAlpha(100 - it) }
        seekRow(box, "Lebar jendela aplikasi", 80, 100, AppStore.getInt(ctx, "win_w", 90), { "$it%" }) {
            AppStore.setInt(ctx, "win_w", it)
        }
        seekRow(box, "Tinggi jendela aplikasi", 45, 100, AppStore.getInt(ctx, "win_h", 55), { "$it%" }) {
            AppStore.setInt(ctx, "win_h", it)
        }
        seekRow(box, "Skala isi jendela web", 40, 150, AppStore.getInt(ctx, "web_zoom", 100), { "$it%" }) {
            AppStore.setInt(ctx, "web_zoom", it)
        }

        // ---- DPI sistem ----
        box.addView(TextView(ctx).apply {
            text = "DPI sistem (mengubah seluruh HP)"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(cText)
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(20) })
        box.addView(TextView(ctx).apply {
            text = "DPI lebih kecil = semua tampilan mengecil, aplikasi di jendela jadi muat. Setelah Terapkan, tekan Pertahankan dalam 15 detik, kalau tidak otomatis kembali."
            textSize = 12f
            setTextColor(cVar)
        }, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(4) })

        dpiLabel = TextView(ctx).apply {
            text = "DPI: membaca..."
            textSize = 14f
            setTextColor(cText)
        }
        box.addView(dpiLabel, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })
        val dpiBar = SeekBar(ctx).apply {
            min = 70
            max = 130
            progress = 100
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) {
                        dpiPct = (p / 5 * 5).coerceIn(70, 130)
                        updateDpiLabel()
                    }
                }

                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        box.addView(dpiBar, LinearLayout.LayoutParams(MATCH, WRAP))

        val btnRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val apply = MaterialButton(ctx).apply { text = "Terapkan" }
        val reset = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply { text = "Reset" }
        btnRow.addView(apply, LinearLayout.LayoutParams(0, WRAP, 1f))
        btnRow.addView(reset, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(8) })
        box.addView(btnRow, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        status = TextView(ctx).apply {
            textSize = 13f
            setTextColor(cText)
        }
        box.addView(status, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(6) })
        keepBtn = MaterialButton(ctx).apply {
            text = "Pertahankan DPI ini"
            visibility = View.GONE
            setOnClickListener { keepDpi() }
        }
        box.addView(keepBtn, LinearLayout.LayoutParams(MATCH, WRAP))

        apply.setOnClickListener {
            if (physical <= 0) {
                status.text = "Tunggu, DPI masih dibaca..."
                return@setOnClickListener
            }
            val target = physical * dpiPct / 100
            status.text = "Menerapkan $target dpi..."
            AppStore.setInt(ctx, "dpi_unconfirmed", 1)
            Thread {
                val (code, out) = Dpi.set(target)
                ui.post {
                    if (code == 0) {
                        AppLog.add(ctx, "DPI diubah ke $target")
                        startCountdown()
                    } else {
                        AppStore.setInt(ctx, "dpi_unconfirmed", 0)
                        status.text = "Gagal: ${out.take(140)}"
                        AppLog.add(ctx, "wm density gagal: $out")
                    }
                }
            }.start()
        }
        reset.setOnClickListener { doReset("DPI dikembalikan ke bawaan") }

        val scroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            addView(box)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(28).toFloat()
                setColor(cBg)
            }
            clipToOutline = true
        }
        root = scroll

        val lp = WindowManager.LayoutParams(
            (dm.widthPixels * 0.9f).toInt(), (dm.heightPixels * 0.8f).toInt(),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.CENTER }
        scroll.alpha = 0f
        wm.addView(scroll, lp)
        scroll.animate().alpha(1f).setDuration(200).start()

        // baca DPI fisik di thread latar
        Thread {
            val p = Dpi.physical() ?: ctx.resources.displayMetrics.densityDpi
            ui.post {
                physical = p
                val cur = ctx.resources.displayMetrics.densityDpi
                dpiPct = ((Math.round(cur * 100f / p / 5f)) * 5).coerceIn(70, 130)
                dpiBar.progress = dpiPct
                updateDpiLabel()
            }
        }.start()
    }

    private fun updateDpiLabel() {
        if (physical > 0) dpiLabel.text = "DPI: ${physical * dpiPct / 100} ($dpiPct% dari bawaan $physical)"
    }

    private fun startCountdown() {
        left = 15
        counting = true
        keepBtn.visibility = View.VISIBLE
        tick = object : Runnable {
            override fun run() {
                if (!counting) return
                if (left <= 0) {
                    doReset("Tidak dikonfirmasi, DPI dikembalikan")
                    return
                }
                status.text = "Pertahankan DPI ini? Kembali otomatis dalam ${left}d"
                left--
                ui.postDelayed(this, 1000)
            }
        }
        ui.post(tick!!)
    }

    private fun stopCountdown() {
        counting = false
        tick?.let { ui.removeCallbacks(it) }
        keepBtn.visibility = View.GONE
    }

    private fun keepDpi() {
        stopCountdown()
        AppStore.setInt(ctx, "dpi_unconfirmed", 0)
        status.text = "DPI dipertahankan. Tekan Reset untuk mengembalikan."
        AppLog.add(ctx, "DPI dipertahankan")
    }

    private fun doReset(msg: String) {
        stopCountdown()
        Thread {
            val (code, out) = Dpi.reset()
            ui.post {
                AppStore.setInt(ctx, "dpi_unconfirmed", 0)
                status.text = if (code == 0) msg else "Gagal reset: ${out.take(140)}"
                AppLog.add(ctx, "reset DPI kode=$code")
            }
        }.start()
    }

    fun close() {
        // Kalau ditutup saat belum dikonfirmasi, kembalikan DPI demi keamanan
        if (counting) {
            stopCountdown()
            Thread {
                Dpi.reset()
                AppStore.setInt(ctx, "dpi_unconfirmed", 0)
            }.start()
        }
        root?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        root = null
        onClosed()
    }
}
