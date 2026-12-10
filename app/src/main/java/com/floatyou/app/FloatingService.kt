package com.floatyou.app

import android.animation.ValueAnimator
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import com.google.android.material.R as MR

class FloatingService : Service() {

    companion object {
        @Volatile
        var running = false
        private const val CH = "floatyou"
        const val ACTION_REPAIR = "com.floatyou.app.REPAIR"
        const val ACTION_APPLY = "com.floatyou.app.APPLY"
        const val ACTION_RETHEME = "com.floatyou.app.RETHEME"

        /** Beri tahu service yang sedang jalan bahwa pengaturan berubah. */
        fun poke(c: Context, action: String) {
            if (running) ContextCompat.startForegroundService(c, Intent(c, FloatingService::class.java).setAction(action))
        }

        fun start(c: Context) {
            ContextCompat.startForegroundService(c, Intent(c, FloatingService::class.java))
        }

        fun stop(c: Context) {
            c.stopService(Intent(c, FloatingService::class.java))
        }
    }

    private lateinit var wm: WindowManager
    private lateinit var ui: Context
    private lateinit var lp: WindowManager.LayoutParams
    private var bubble: ImageView? = null
    private var panel: View? = null
    private var panelOpen = false
    private var closedAt = 0L
    private val windows = mutableListOf<FloatWindow>()
    private var lastRepair = 0L

    /** Bola yang melaporkan kalau jendelanya disembunyikan/dilepas oleh sistem. */
    private inner class BubbleView(c: Context) : ImageView(c) {
        override fun onWindowVisibilityChanged(visibility: Int) {
            super.onWindowVisibilityChanged(visibility)
            AppLog.add(this@FloatingService, "visibilitas jendela bola = $visibility (0 = terlihat)")
            if (visibility != View.VISIBLE) handler.postDelayed({ checkBubble("jendela bola disembunyikan") }, 300)
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            AppLog.add(this@FloatingService, "bola terlepas dari window")
        }
    }

    private fun checkBubble(reason: String) {
        if (!running) return
        val b = bubble
        if (b == null || !b.isAttachedToWindow || b.windowVisibility != View.VISIBLE) repairBubble(reason)
    }

    private fun repairBubble(reason: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastRepair < 1500) return
        lastRepair = now
        AppLog.add(this, "perbaiki bola: $reason")
        try { bubble?.let { wm.removeView(it) } } catch (_: Exception) {}
        bubble = null
        try {
            addBubble()
        } catch (e: Exception) {
            AppLog.add(this, "gagal perbaiki bola: ${e.message}")
        }
    }
    private val handler = Handler(Looper.getMainLooper())

    // Penjaga: kalau bola hilang dari layar tapi service masih hidup, pasang lagi
    private val watchdog = object : Runnable {
        override fun run() {
            if (!running) return
            checkBubble("pemeriksaan berkala")
            handler.postDelayed(this, 2000)
        }
    }

    private val dm get() = resources.displayMetrics
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private var bubbleSize = 0
    private fun color(attr: Int, def: Int) = MaterialColors.getColor(ui, attr, def)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startAsForeground()
        if (running) {
            when (intent?.action) {
                ACTION_REPAIR -> {
                    lastRepair = 0L
                    AppLog.add(this, "pasang ulang manual dari notifikasi")
                    repairBubble("manual dari notifikasi")
                }
                ACTION_APPLY -> {
                    bubble?.alpha = AppStore.getInt(this, "bubble_alpha", 95) / 100f
                    if (AppStore.getInt(this, "blur_real", 0) != 1) {
                        try { projection?.stop() } catch (_: Exception) {}
                        projection = null
                    }
                }
                ACTION_RETHEME -> {
                    closePanel()
                    ui = ThemeKit.serviceContext(this)
                    lastRepair = 0L
                    repairBubble("tema diganti")
                }
            }
        }
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        ui = ThemeKit.serviceContext(this)
        startAsForeground()
        if (!Settings.canDrawOverlays(this)) {
            AppLog.add(this, "izin overlay tidak ada, service berhenti")
            stopSelf()
            return
        }
        running = true
        bubbleSize = dp(AppStore.getInt(this, "bubble", 56))
        AppLog.add(this, "service dibuat")
        // DPI: mode otomatis (ikut bola) atau pengaman kalau perubahan belum dikonfirmasi
        val unconfirmed = AppStore.getInt(this, "dpi_unconfirmed", 0) == 1
        val autoDpi = AppStore.getInt(this, "dpi_auto", 0) == 1
        if (unconfirmed) AppStore.setInt(this, "dpi_unconfirmed", 0)
        if (unconfirmed || autoDpi) {
            val pct = AppStore.getInt(this, "dpi_auto_pct", 80)
            val app = applicationContext
            Thread {
                if (autoDpi) {
                    val r = Dpi.applyPercent(pct)
                    AppLog.add(app, "DPI otomatis $pct% -> kode ${r.first} ${r.second.take(60)}")
                } else {
                    Dpi.reset()
                    AppLog.add(app, "DPI direset otomatis (belum dikonfirmasi)")
                }
            }.start()
        }
        try {
            addBubble()
        } catch (e: Exception) {
            AppLog.add(this, "gagal pasang bola: ${e.message}")
        }
        handler.postDelayed(watchdog, 2000)
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "FloatYou", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val piRepair = PendingIntent.getForegroundService(
            this, 1,
            Intent(this, FloatingService::class.java).setAction(ACTION_REPAIR),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n: Notification = NotificationCompat.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_apps)
            .setContentTitle("FloatYou aktif")
            .setContentText("Bola mengambang sedang berjalan")
            .setContentIntent(pi)
            .setOngoing(true)
            .addAction(R.drawable.ic_apps, "Pasang ulang bola", piRepair)
            .build()
        val baseType = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        var type = baseType
        if (Build.VERSION.SDK_INT >= 29 && ScreenBlur.granted()) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }
        try {
            ServiceCompat.startForeground(this, 1, n, type)
        } catch (e: Exception) {
            AppLog.add(this, "tipe rekam layar ditolak: ${e.message}")
            ServiceCompat.startForeground(this, 1, n, baseType)
        }
    }

    private fun addBubble() {
        val b = BubbleView(ui).apply {
            setImageResource(R.drawable.ic_apps)
            setColorFilter(color(com.google.android.material.R.attr.colorOnPrimaryContainer, Color.BLACK))
            val p = (bubbleSize * 0.27f).toInt()
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color(com.google.android.material.R.attr.colorPrimaryContainer, Color.LTGRAY))
            }
            alpha = AppStore.getInt(this@FloatingService, "bubble_alpha", 95) / 100f
        }
        val hadLp = ::lp.isInitialized
        val oldX = if (hadLp) lp.x else 0
        val oldY = if (hadLp) lp.y else 0
        lp = WindowManager.LayoutParams(
            bubbleSize, bubbleSize,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (hadLp) oldX else dm.widthPixels - bubbleSize - dp(10)
            y = if (hadLp) oldY else dm.heightPixels / 3
        }

        b.setOnTouchListener(object : View.OnTouchListener {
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
                        if (!moved && Math.hypot(dx.toDouble(), dy.toDouble()) > dp(8)) {
                            moved = true
                            if (panelOpen) closePanel()
                        }
                        if (moved) {
                            lp.x = (sx + dx).toInt()
                            lp.y = (sy + dy).toInt()
                            wm.updateViewLayout(v, lp)
                        }
                    }
                    MotionEvent.ACTION_UP -> {
                        if (moved) snapToEdge() else togglePanel()
                    }
                }
                return true
            }
        })

        bubble = b
        b.scaleX = 0f
        b.scaleY = 0f
        wm.addView(b, lp)
        b.animate().scaleX(1f).scaleY(1f).setDuration(350)
            .setInterpolator(OvershootInterpolator(1.4f)).start()
    }

    private fun snapToEdge() {
        val edge = dp(10) // jangan menempel ke dinding
        val target = if (lp.x + bubbleSize / 2 < dm.widthPixels / 2) edge else dm.widthPixels - bubbleSize - edge
        lp.y = lp.y.coerceIn(0, dm.heightPixels - bubbleSize)
        ValueAnimator.ofInt(lp.x, target).apply {
            duration = 220
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                lp.x = it.animatedValue as Int
                bubble?.let { b -> if (b.isAttachedToWindow) wm.updateViewLayout(b, lp) }
            }
        }.start()
    }

    private fun togglePanel() {
        if (panelOpen) closePanel()
        else if (System.currentTimeMillis() - closedAt > 250) openPanel()
    }

    // ---------- Blur asli: layar ditangkap (izin rekam layar), dikaburkan, ditaruh di belakang pil ----------
    private var projection: MediaProjection? = null
    private var scrim: ImageView? = null
    private var opening = false

    private fun projectionOrNull(): MediaProjection? {
        projection?.let { return it }
        val d = ScreenBlur.data ?: return null
        return try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val p = mgr.getMediaProjection(ScreenBlur.resultCode, d)
            p.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    projection = null
                }
            }, handler)
            projection = p
            p
        } catch (e: Exception) {
            AppLog.add(this, "izin rekam layar tidak bisa dipakai: ${e.message}")
            ScreenBlur.data = null
            null
        }
    }

    private fun openPanel() {
        if (opening) return
        val strength = AppStore.getInt(this, "bg_blur", 35)
        val real = strength > 0 && AppStore.getInt(this, "blur_real", 0) == 1
        val p = if (real) projectionOrNull() else null
        if (p == null) {
            openPanelCore()
            return
        }
        opening = true
        val b = bubble
        val oldAlpha = b?.alpha ?: 1f
        b?.alpha = 0f // jangan ikut tertangkap
        ScreenBlur.capture(this, p, handler, strength) { bmp ->
            b?.alpha = oldAlpha
            opening = false
            if (bmp != null) showScrim(bmp, strength)
            else AppLog.add(this, "blur asli: gambar layar tidak didapat, memakai redup")
            openPanelCore()
        }
    }

    private fun showScrim(bmp: Bitmap, strength: Int) {
        hideScrim(true)
        val iv = ImageView(ui).apply {
            setImageBitmap(bmp)
            scaleType = ImageView.ScaleType.FIT_XY
            setColorFilter(Color.argb((strength / 100f * 90).toInt(), 0, 0, 0), PorterDuff.Mode.SRC_ATOP)
            alpha = 0f
        }
        val slp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        try {
            wm.addView(iv, slp)
        } catch (e: Exception) {
            AppLog.add(this, "gagal pasang blur: ${e.message}")
            return
        }
        scrim = iv
        iv.animate().alpha(1f).setDuration(220).start()
        // bola tetap di atas blur
        val b = bubble ?: return
        try {
            wm.removeView(b)
            wm.addView(b, lp)
        } catch (e: Exception) {
            AppLog.add(this, "gagal mengangkat bola: ${e.message}")
        }
    }

    private fun hideScrim(immediate: Boolean = false) {
        val sv = scrim ?: return
        scrim = null
        if (immediate) {
            try { wm.removeView(sv) } catch (_: Exception) {}
            return
        }
        sv.animate().alpha(0f).setDuration(180).withEndAction {
            try { wm.removeView(sv) } catch (_: Exception) {}
        }.start()
    }

    // ---------- Pil (kolom baru tiap 5 item) ----------
    private class PillGeo(val x: Int, val y: Int, val w: Int, val h: Int, val above: Boolean)

    private val itemSize: Int get() = dp(48)
    private val gapV: Int get() = dp(6)
    private val gapH: Int get() = dp(4)
    private val pad: Int get() = dp(8)
    private val colW: Int get() = itemSize + gapH * 2
    private val rowH: Int get() = itemSize + gapV * 2

    private var pillIds = mutableListOf<String>()
    private var pillRow: LinearLayout? = null
    private var pillLp: WindowManager.LayoutParams? = null
    private var pillGeoCur: PillGeo? = null

    private fun pillGeo(n: Int): PillGeo {
        val cols = (n + 4) / 5
        val rows = minOf(n, 5)
        val w = minOf(cols * colW + pad * 2, dm.widthPixels - dp(16))
        val h = rows * rowH + pad * 2
        val cx = lp.x + bubbleSize / 2
        val x = (cx - w / 2).coerceIn(dp(8), maxOf(dp(8), dm.widthPixels - w - dp(8)))
        val below = lp.y + bubbleSize + dp(8)
        val above = below + h > dm.heightPixels - dp(24)
        val y = if (above) (lp.y - dp(8) - h).coerceAtLeast(dp(8)) else below
        return PillGeo(x, y, w, h, above)
    }

    private fun circleIcon(res: Int, bgAttr: Int, fgAttr: Int): ImageView = ImageView(ui).apply {
        setImageResource(res)
        setColorFilter(color(fgAttr, Color.BLACK))
        val p = dp(12)
        setPadding(p, p, p, p)
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color(bgAttr, Color.LTGRAY))
        }
    }

    private fun pillItemView(id: String): View =
        if (AppStore.isVirtual(id)) {
            val iv = circleIcon(AppStore.iconRes(id), MR.attr.colorTertiaryContainer, MR.attr.colorOnTertiaryContainer)
            val host = if (id.startsWith("web:")) Favicons.host(id) else null
            if (host != null) {
                Favicons.get(this, host) { bmp ->
                    iv.clearColorFilter()
                    val p = dp(9)
                    iv.setPadding(p, p, p, p)
                    iv.setImageBitmap(bmp)
                    iv.background = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = dp(14).toFloat()
                        setColor(Color.WHITE)
                    }
                }
            }
            iv
        } else {
            ImageView(ui).apply {
                try {
                    setImageDrawable(packageManager.getApplicationIcon(id))
                } catch (e: Exception) {
                    setImageResource(R.drawable.ic_apps)
                }
            }
        }

    private fun buildPillItems(ids: List<String>): List<View> {
        val list = ids.map { id ->
            pillItemView(id).also { v ->
                v.setOnClickListener {
                    closePanel()
                    openEntry(id)
                }
            }
        }.toMutableList()
        list.add(circleIcon(R.drawable.ic_settings, MR.attr.colorSurfaceVariant, MR.attr.colorOnSurfaceVariant).also {
            it.setOnClickListener {
                closePanel()
                openSettings()
            }
        })
        list.add(circleIcon(R.drawable.ic_add, MR.attr.colorSecondaryContainer, MR.attr.colorOnSecondaryContainer).also {
            it.setOnClickListener { openAdd() }
        })
        return list
    }

    private fun fillPill(row: LinearLayout, items: List<View>) {
        row.removeAllViews()
        val cols = (items.size + 4) / 5
        for (c in 0 until cols) {
            val col = LinearLayout(ui).apply { orientation = LinearLayout.VERTICAL }
            for (i in c * 5 until minOf(items.size, c * 5 + 5)) {
                col.addView(items[i], LinearLayout.LayoutParams(itemSize, itemSize).apply {
                    setMargins(gapH, gapV, gapH, gapV)
                })
            }
            row.addView(col, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun openPanelCore() {
        val pm = packageManager
        pillIds = AppStore.get(this)
            .filter { AppStore.isVirtual(it) || pm.getLaunchIntentForPackage(it) != null }
            .toMutableList()
        val views = buildPillItems(pillIds)
        val g = pillGeo(views.size)

        val row = LinearLayout(ui).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(pad, pad, pad, pad)
        }
        fillPill(row, views)

        val hs = HorizontalScrollView(ui).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(row)
            background = Ui.cardBg(ui, 32)
            clipToOutline = true
            setOnTouchListener { _, e ->
                if (e.action == MotionEvent.ACTION_OUTSIDE && addWin == null) closePanel()
                false
            }
        }

        val plp = WindowManager.LayoutParams(
            g.w, g.h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = g.x
            y = g.y
        }
        val blurPct = AppStore.getInt(this, "bg_blur", 35)
        if (blurPct > 0 && scrim == null) {
            plp.flags = plp.flags or WindowManager.LayoutParams.FLAG_DIM_BEHIND
            plp.dimAmount = 0f
            if (Build.VERSION.SDK_INT >= 31) {
                plp.flags = plp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                plp.blurBehindRadius = 0
            }
        }
        pillLp = plp
        pillRow = row
        pillGeoCur = g

        hs.pivotX = g.w / 2f
        hs.pivotY = if (g.above) g.h.toFloat() else 0f
        hs.scaleX = 0.5f
        hs.scaleY = 0f
        hs.alpha = 0f
        views.forEach { it.scaleX = 0f; it.scaleY = 0f }

        wm.addView(hs, plp)
        panel = hs
        panelOpen = true
        if (blurPct > 0 && scrim == null) {
            // Redup (semua versi Android) dan blur asli (Android 12+), dimunculkan perlahan
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 300
                addUpdateListener {
                    if (panel !== hs) return@addUpdateListener
                    val t = it.animatedValue as Float
                    plp.dimAmount = blurPct / 100f * 0.55f * t
                    if (Build.VERSION.SDK_INT >= 31) plp.blurBehindRadius = (blurPct / 100f * dp(28) * t).toInt()
                    try { wm.updateViewLayout(hs, plp) } catch (_: Exception) {}
                }
            }.start()
        }

        bubble?.animate()?.rotation(90f)?.setDuration(250)?.start()
        hs.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(320)
            .setInterpolator(OvershootInterpolator(0.8f)).start()
        views.forEachIndexed { i, v ->
            v.animate().scaleX(1f).scaleY(1f).setStartDelay(90L + i * 40L).setDuration(240)
                .setInterpolator(OvershootInterpolator(1.6f)).start()
        }
    }

    // ---------- Tambah dari jendela tambah: ikon terbang ke pil, pil memanjang ----------
    private fun addToPill(id: String, anchor: View?): Boolean {
        if (!AppStore.add(this, id)) return false
        if (panel == null || pillRow == null) return true
        val loc = IntArray(2)
        var sx = (lp.x + bubbleSize / 2).toFloat()
        var sy = (lp.y + bubbleSize / 2).toFloat()
        if (anchor != null) {
            anchor.getLocationOnScreen(loc)
            sx = loc[0] + anchor.width / 2f
            sy = loc[1] + anchor.height / 2f
        }
        animateAdd(id, sx, sy)
        return true
    }

    private fun animateAdd(id: String, sx: Float, sy: Float) {
        val row = pillRow ?: return
        val old = pillGeoCur ?: return
        if (!(AppStore.isVirtual(id) || packageManager.getLaunchIntentForPackage(id) != null)) return
        pillIds.add(id)
        val views = buildPillItems(pillIds)
        val idx = pillIds.size - 1
        val newView = views[idx]
        newView.scaleX = 0f
        newView.scaleY = 0f
        fillPill(row, views)

        val ng = pillGeo(views.size).let { if (addWin != null) fitForAdd(it) else it }
        animatePillTo(old, ng)
        pillGeoCur = ng

        val reveal = {
            newView.animate().scaleX(1f).scaleY(1f).setDuration(260)
                .setInterpolator(OvershootInterpolator(2f)).start()
        }
        val cols = (views.size + 4) / 5
        if (ng.w < cols * colW + pad * 2) { // pil sampai perlu digulir, lewati penerbangan
            reveal()
            return
        }
        val tx = ng.x + pad + (idx / 5) * colW + colW / 2f
        val ty = ng.y + pad + (idx % 5) * rowH + rowH / 2f
        fly(id, sx, sy, tx, ty, reveal)
    }

    private fun animatePillTo(a: PillGeo, b: PillGeo) {
        val hs = panel ?: return
        val plp = pillLp ?: return
        ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 340
            interpolator = DecelerateInterpolator(1.4f)
            addUpdateListener {
                val t = it.animatedValue as Float
                plp.x = (a.x + (b.x - a.x) * t).toInt()
                plp.y = (a.y + (b.y - a.y) * t).toInt()
                plp.width = (a.w + (b.w - a.w) * t).toInt()
                plp.height = (a.h + (b.h - a.h) * t).toInt()
                if (panel === hs) {
                    try { wm.updateViewLayout(hs, plp) } catch (_: Exception) {}
                    val pg = PillGeo(plp.x, plp.y, plp.width, plp.height, b.above)
                    addWin?.dockTo(addGeo(pg), pg.h)
                }
            }
        }.start()
    }

    private fun fly(id: String, sx: Float, sy: Float, tx: Float, ty: Float, onLanded: () -> Unit) {
        val size = itemSize
        val v = pillItemView(id)
        val host = FrameLayout(ui)
        host.addView(v, FrameLayout.LayoutParams(size, size))
        val flp = WindowManager.LayoutParams(
            dm.widthPixels, dm.heightPixels,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }
        try {
            wm.addView(host, flp)
        } catch (e: Exception) {
            onLanded()
            return
        }
        v.translationX = sx - size / 2f
        v.translationY = sy - size / 2f
        v.scaleX = 1.2f
        v.scaleY = 1.2f
        v.animate().translationX(tx - size / 2f).translationY(ty - size / 2f)
            .scaleX(1f).scaleY(1f).setDuration(480)
            .setInterpolator(AccelerateDecelerateInterpolator())
            .withEndAction {
                try { wm.removeView(host) } catch (_: Exception) {}
                onLanded()
            }.start()
    }

    /** Jendela tambah menempel rapat di samping pil (tanpa celah). */
    private var addLeft = false

    /** Kalau pil terlalu lebar, dipersempit (isinya bisa digulir) supaya jendela tambah muat di sampingnya tanpa menimpa. */
    private fun fitForAdd(g: PillGeo): PillGeo {
        val sw = dm.widthPixels
        val need = dp(152) + dp(6)
        return if (addLeft) {
            val right = g.x + g.w
            val x = maxOf(g.x, need)
            if (x == g.x) g else PillGeo(x, g.y, maxOf(right - x, dp(72)), g.h, g.above)
        } else {
            val maxW = sw - g.x - need
            if (g.w <= maxW) g else PillGeo(g.x, g.y, maxOf(maxW, dp(72)), g.h, g.above)
        }
    }

    /** Setelah jendela tambah ditutup, pil kembali ke lebar aslinya. */
    private fun restorePill() {
        if (panelClosing) return
        val cur = pillGeoCur ?: return
        if (panel == null) return
        val natural = pillGeo(pillIds.size + 2)
        if (natural.x != cur.x || natural.w != cur.w) {
            animatePillTo(cur, natural)
            pillGeoCur = natural
        }
    }

    private fun addGeo(g: PillGeo): Geo {
        val sw = dm.widthPixels
        val sh = dm.heightPixels
        val m = dp(6)
        val room = if (addLeft) g.x - m else sw - (g.x + g.w) - m
        val w = room.coerceAtLeast(dp(152)).coerceAtMost(dp(260))
        val x = if (addLeft) (g.x - w).coerceAtLeast(0) else g.x + g.w
        val h = maxOf(g.h, dp(440)).coerceAtMost(sh - m * 2)
        val y = minOf(g.y, sh - h - m).coerceAtLeast(m)
        return Geo(x, y, w, h)
    }

    private var settingsWin: FloatSettings? = null

    private var addWin: FloatAddWindow? = null

    private fun openAdd() {
        if (addWin != null) {
            addWin?.close()
            return
        }
        val g0 = pillGeoCur ?: return
        addLeft = g0.x + g0.w / 2 > dm.widthPixels / 2
        val g = fitForAdd(g0)
        if (g !== g0) {
            animatePillTo(g0, g)
            pillGeoCur = g
        }
        val w = FloatAddWindow(
            ui, wm, addGeo(g), lp.x + bubbleSize / 2, lp.y + bubbleSize / 2,
            { item, anchor -> addToPill(item.pkg, anchor) }
        ) {
            addWin = null
            setPillDock(null)
            restorePill()
        }
        addWin = w
        w.show()
        w.setDock(addLeft, g.h)
        setPillDock(addLeft)
    }

    /** Sisi pil yang menempel ke jendela tambah dibuat persegi supaya keduanya menyatu. */
    private fun setPillDock(addIsLeft: Boolean?) {
        val hs = panel ?: return
        val r = dp(32).toFloat()
        hs.background = when (addIsLeft) {
            null -> Ui.cardBg(ui, 32)
            true -> Ui.cardBgRadii(ui, 0f, r, r, 0f)
            false -> Ui.cardBgRadii(ui, r, 0f, 0f, r)
        }
        hs.invalidateOutline()
    }

    private fun openSettings() {
        if (settingsWin != null) return
        val w = FloatSettings(
            ui, wm, lp.x + bubbleSize / 2, lp.y + bubbleSize / 2,
            { applyBubbleSize(it) }, { applyBubbleAlpha(it) }
        ) { settingsWin = null }
        settingsWin = w
        w.show()
    }

    private fun applyBubbleSize(dpSize: Int) {
        AppStore.setInt(this, "bubble", dpSize)
        bubbleSize = dp(dpSize)
        val b = bubble ?: return
        lp.width = bubbleSize
        lp.height = bubbleSize
        val p = (bubbleSize * 0.27f).toInt()
        b.setPadding(p, p, p, p)
        if (b.isAttachedToWindow) wm.updateViewLayout(b, lp)
    }

    private fun applyBubbleAlpha(opacityPct: Int) {
        AppStore.setInt(this, "bubble_alpha", opacityPct)
        bubble?.alpha = opacityPct / 100f
    }

    private fun openEntry(id: String) {
        when {
            id.startsWith("web:") -> {
                val rest = id.removePrefix("web:")
                openWindow(rest.substringBefore("|"), rest.substringAfter("|"), null)
            }
            id == "builtin:notes" -> openWindow("Catatan", null, BuiltIns.NOTES)
            id == "builtin:calc" -> openWindow("Kalkulator", null, BuiltIns.CALC)
            else -> {
                FloatLauncher.launch(this, id)
                for (d in longArrayOf(1500L, 4000L)) {
                    handler.postDelayed({
                        lastRepair = 0L
                        repairBubble("setelah buka aplikasi")
                    }, d)
                }
            }
        }
    }

    private fun openWindow(title: String, url: String?, html: String?) {
        val w = FloatWindow(ui, wm, title, url, html) { windows.remove(it) }
        windows.add(w)
        w.show((windows.size - 1) % 5)
    }

    private var panelClosing = false

    private fun closePanel() {
        hideScrim()
        val p = panel ?: return
        panelClosing = true
        addWin?.close()
        panelClosing = false
        pillRow = null
        pillGeoCur = null
        panel = null
        panelOpen = false
        closedAt = System.currentTimeMillis()
        bubble?.animate()?.rotation(0f)?.setDuration(200)?.start()
        p.animate().scaleY(0f).scaleX(0.5f).alpha(0f).setDuration(180).withEndAction {
            try {
                wm.removeView(p)
            } catch (_: Exception) {
            }
        }.start()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        AppLog.add(this, "aplikasi dihapus dari recents, restart dijadwalkan")
        try {
            val pi = PendingIntent.getForegroundService(
                this, 2, Intent(this, FloatingService::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
            )
            (getSystemService(Context.ALARM_SERVICE) as AlarmManager)
                .set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 1500, pi)
        } catch (_: Exception) {
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        handler.removeCallbacks(watchdog)
        AppLog.add(this, "service dihancurkan")
        hideScrim(true)
        try { projection?.stop() } catch (_: Exception) {}
        val keepOnce = AppStore.getInt(this, "dpi_keep_once", 0) == 1
        if (keepOnce) AppStore.setInt(this, "dpi_keep_once", 0)
        if (AppStore.getInt(this, "dpi_auto", 0) == 1 && !keepOnce) {
            val app = applicationContext
            Thread {
                Dpi.reset()
                AppLog.add(app, "DPI dikembalikan (bola dimatikan)")
            }.start()
        }
        running = false
        windows.toList().forEach { it.close() }
        settingsWin?.close()
        addWin?.close()
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel = null
        bubble = null
        super.onDestroy()
    }
}
