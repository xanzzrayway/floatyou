package com.floatyou.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/** Jendela "Tambah ke panel" yang muncul langsung dari bola. */
@SuppressLint("ClickableViewAccessibility")
class FloatAddWindow(
    private val ctx: Context,
    private val wm: WindowManager,
    private val originX: Int,
    private val originY: Int,
    private val onClosed: () -> Unit
) {
    private var root: FrameLayout? = null
    private lateinit var lp: WindowManager.LayoutParams
    private lateinit var input: TextInputEditText
    private var attached = false

    private fun dp(v: Int) = Ui.dp(ctx, v)
    private fun imm() = ctx.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    private fun toast(s: String) = Toast.makeText(ctx, s, Toast.LENGTH_SHORT).show()

    fun show() {
        val dm = ctx.resources.displayMetrics
        val all = AppStore.PRESETS + AppStore.installedApps(ctx)
        val cText = Ui.color(ctx, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        val MATCH = LinearLayout.LayoutParams.MATCH_PARENT
        val WRAP = LinearLayout.LayoutParams.WRAP_CONTENT

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }

        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(TextView(ctx).apply {
            text = "Tambah ke panel"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(cText)
        }, LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(Ui.iconBtn(ctx, R.drawable.ic_close) { close() }, LinearLayout.LayoutParams(dp(40), dp(40)))
        box.addView(head)

        val til = TextInputLayout(ctx, null, com.google.android.material.R.attr.textInputOutlinedStyle).apply {
            hint = "Cari, nama paket, atau URL web/game"
        }
        input = TextInputEditText(til.context).apply {
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_DONE
        }
        til.addView(input)
        box.addView(til, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(10) })

        val listAdapter = AppAdapter(all, onClick = { item ->
            val added = AppStore.add(ctx, item.pkg)
            toast(if (added) "Ditambahkan: ${item.label}" else "Sudah ada di panel")
        })
        val rv = RecyclerView(ctx).apply {
            layoutManager = LinearLayoutManager(ctx)
            adapter = listAdapter
            overScrollMode = RecyclerView.OVER_SCROLL_NEVER
        }
        box.addView(rv, LinearLayout.LayoutParams(MATCH, 0, 1f).apply { topMargin = dp(8) })

        val manual = MaterialButton(ctx).apply {
            text = "Tambah manual (paket atau URL)"
            setOnClickListener {
                toast(AppStore.addManual(ctx, input.text?.toString() ?: ""))
            }
        }
        box.addView(manual, LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(8) })

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s.toString().trim().lowercase()
                listAdapter.submit(all.filter { it.label.lowercase().contains(q) || it.pkg.lowercase().contains(q) })
            }
        })
        // Fokus hanya saat mengetik, supaya Back/Home tetap normal untuk aplikasi di belakang
        input.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_DOWN) {
                setFocusableWin(true)
                input.postDelayed({
                    input.requestFocus()
                    imm().showSoftInput(input, 0)
                }, 150)
            }
            false
        }

        val r = object : FrameLayout(ctx) {
            override fun dispatchKeyEvent(e: KeyEvent): Boolean {
                if (e.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (e.action == KeyEvent.ACTION_UP) setFocusableWin(false)
                    return true
                }
                return super.dispatchKeyEvent(e)
            }
        }.apply {
            background = Ui.cardBg(ctx, 28)
            clipToOutline = true
            addView(box, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            setOnTouchListener { _, e ->
                if (e.action == MotionEvent.ACTION_OUTSIDE) setFocusableWin(false)
                false
            }
        }
        root = r

        val w = (dm.widthPixels * 0.92f).toInt()
        val h = (dm.heightPixels * 0.62f).toInt()
        lp = WindowManager.LayoutParams(
            w, h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (dm.widthPixels - w) / 2
            y = dp(56)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }
        wm.addView(r, lp)
        attached = true
        Ui.popIn(r, (originX - lp.x).toFloat(), (originY - lp.y).toFloat())
    }

    private fun setFocusableWin(f: Boolean) {
        if (!attached) return
        val has = (lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0
        if (has == f) return
        lp.flags = if (f) lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        else lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        if (!f) {
            try { imm().hideSoftInputFromWindow(input.windowToken, 0) } catch (_: Exception) {}
        }
        wm.updateViewLayout(root, lp)
    }

    fun close() {
        if (!attached) return
        attached = false
        try { imm().hideSoftInputFromWindow(input.windowToken, 0) } catch (_: Exception) {}
        root?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        root = null
        onClosed()
    }
}
