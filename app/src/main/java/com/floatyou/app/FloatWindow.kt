package com.floatyou.app

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.color.MaterialColors

/** Jendela mengambang buatan sendiri: bisa digeser, diubah ukurannya, di-minimize, ditutup. */
@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
class FloatWindow(
    private val ctx: Context,
    private val wm: WindowManager,
    private val title: String,
    private val url: String?,
    private val html: String?,
    private val onClosed: (FloatWindow) -> Unit
) {
    private val dm = ctx.resources.displayMetrics
    private fun dp(v: Int) = (v * dm.density).toInt()
    private fun col(attr: Int, def: Int) = MaterialColors.getColor(ctx, attr, def)

    private lateinit var root: FrameLayout
    private lateinit var web: WebView
    private lateinit var handle: ImageView
    private lateinit var lp: WindowManager.LayoutParams
    private var attached = false
    private var closed = false
    private var minimized = false
    private var fullH = 0
    private var zoom = 1f
    private lateinit var titleTv: TextView

    private fun iconBtn(res: Int, tint: Int, onClick: () -> Unit) = ImageView(ctx).apply {
        setImageResource(res)
        setColorFilter(tint)
        val p = dp(9)
        setPadding(p, p, p, p)
        setOnClickListener { onClick() }
    }

    fun show(index: Int) {
        val w = (dm.widthPixels * AppStore.getInt(ctx, "win_w", 90) / 100f).toInt()
        val h = (dm.heightPixels * AppStore.getInt(ctx, "win_h", 55) / 100f).toInt()
        fullH = h
        zoom = AppStore.getInt(ctx, "web_zoom", 100) / 100f

        val cPrimary = col(com.google.android.material.R.attr.colorPrimaryContainer, Color.LTGRAY)
        val cOnPrimary = col(com.google.android.material.R.attr.colorOnPrimaryContainer, Color.BLACK)
        val cSurface = col(com.google.android.material.R.attr.colorSurface, Color.WHITE)
        val cVariant = col(com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY)

        // Bar judul
        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(cPrimary)
            setPadding(dp(14), 0, dp(4), 0)
        }
        titleTv = TextView(ctx).apply {
            text = title
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            textSize = 14f
            setTextColor(cOnPrimary)
            setTypeface(null, Typeface.BOLD)
        }
        bar.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        bar.addView(iconBtn(R.drawable.ic_zoom_out, cOnPrimary) { zoomBy(-0.1f) }, LinearLayout.LayoutParams(dp(36), dp(36)))
        bar.addView(iconBtn(R.drawable.ic_zoom_in, cOnPrimary) { zoomBy(0.1f) }, LinearLayout.LayoutParams(dp(36), dp(36)))
        bar.addView(iconBtn(R.drawable.ic_minimize, cOnPrimary) { toggleMin() }, LinearLayout.LayoutParams(dp(36), dp(36)))
        bar.addView(iconBtn(R.drawable.ic_close, cOnPrimary) { close() }, LinearLayout.LayoutParams(dp(36), dp(36)))

        // Isi
        web = WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    if (zoom != 1f) applyZoom()
                }
            }
            webChromeClient = WebChromeClient()
            setBackgroundColor(Color.WHITE)
            setOnTouchListener { _, e ->
                if (e.action == MotionEvent.ACTION_DOWN) setFocusableWin(true)
                false
            }
        }
        if (url != null) web.loadUrl(url)
        else web.loadDataWithBaseURL("https://floatyou.local/", html ?: "", "text/html", "utf-8", null)

        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(36)))
            addView(web, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }

        handle = ImageView(ctx).apply {
            setImageResource(R.drawable.ic_resize)
            setColorFilter(cVariant)
            alpha = 0.8f
            val p = dp(6)
            setPadding(p, p, p, p)
        }

        root = object : FrameLayout(ctx) {
            override fun dispatchKeyEvent(e: KeyEvent): Boolean {
                if (e.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (e.action == KeyEvent.ACTION_UP) {
                        if (web.canGoBack()) web.goBack() else setFocusableWin(false)
                    }
                    return true
                }
                return super.dispatchKeyEvent(e)
            }
        }.apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20).toFloat()
                setColor(cSurface)
                setStroke(dp(2), cPrimary)
            }
            clipToOutline = true
            addView(content, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            addView(handle, FrameLayout.LayoutParams(dp(32), dp(32), Gravity.BOTTOM or Gravity.END))
            setOnTouchListener { _, e ->
                if (e.action == MotionEvent.ACTION_OUTSIDE) setFocusableWin(false)
                false
            }
        }

        // Geser lewat bar judul
        bar.setOnTouchListener(object : View.OnTouchListener {
            var sx = 0
            var sy = 0
            var tx = 0f
            var ty = 0f
            var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = e.rawX - tx
                        val dy = e.rawY - ty
                        if (Math.abs(dx) > dp(4) || Math.abs(dy) > dp(4)) moved = true
                        if (moved) {
                            lp.x = (sx + dx).toInt().coerceIn(-lp.width + dp(80), dm.widthPixels - dp(80))
                            lp.y = (sy + dy).toInt().coerceIn(0, dm.heightPixels - dp(40))
                            update()
                        }
                    }
                    MotionEvent.ACTION_UP -> if (!moved) setFocusableWin(false)
                }
                return true
            }
        })

        // Ubah ukuran lewat pegangan pojok kanan bawah
        handle.setOnTouchListener(object : View.OnTouchListener {
            var sw = 0
            var sh = 0
            var tx = 0f
            var ty = 0f
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        sw = lp.width; sh = lp.height; tx = e.rawX; ty = e.rawY
                    }
                    MotionEvent.ACTION_MOVE -> {
                        lp.width = (sw + (e.rawX - tx)).toInt().coerceIn(dp(200), dm.widthPixels)
                        lp.height = (sh + (e.rawY - ty)).toInt().coerceIn(dp(160), dm.heightPixels)
                        fullH = lp.height
                        update()
                    }
                }
                return true
            }
        })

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
            x = ((dm.widthPixels - w) / 2 + index * dp(20)).coerceIn(0, (dm.widthPixels - w).coerceAtLeast(0))
            y = dp(80) + index * dp(24)
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        root.alpha = 0f
        root.scaleX = 0.85f
        root.scaleY = 0.85f
        wm.addView(root, lp)
        attached = true
        root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start()
    }

    private fun zoomBy(d: Float) {
        zoom = (Math.round((zoom + d) * 10) / 10f).coerceIn(0.4f, 2.0f)
        applyZoom()
    }

    /** Perkecil/perbesar isi halaman (CSS zoom), tetap bekerja walau situs mengunci skala. */
    private fun applyZoom() {
        web.evaluateJavascript("document.documentElement.style.zoom='$zoom'", null)
        titleTv.text = if (zoom == 1f) title else "$title \u00b7 ${(zoom * 100).toInt()}%"
    }

    private fun update() {
        if (attached) wm.updateViewLayout(root, lp)
    }

    /** Fokus hanya diaktifkan saat mengetik, supaya tombol Back/Home tetap normal untuk aplikasi di belakang. */
    private fun setFocusableWin(f: Boolean) {
        if (!attached) return
        val has = (lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0
        if (has == f) return
        lp.flags = if (f) lp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        else lp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        update()
    }

    private fun toggleMin() {
        minimized = !minimized
        if (minimized) {
            fullH = lp.height
            web.visibility = View.GONE
            handle.visibility = View.GONE
            lp.height = dp(40)
        } else {
            web.visibility = View.VISIBLE
            handle.visibility = View.VISIBLE
            lp.height = fullH
        }
        update()
    }

    fun close() {
        if (closed) return
        closed = true
        if (attached) {
            try { wm.removeView(root) } catch (_: Exception) {}
            attached = false
        }
        try { web.destroy() } catch (_: Exception) {}
        onClosed(this)
    }
}
