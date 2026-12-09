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
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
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
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors

class FloatingService : Service() {

    companion object {
        @Volatile
        var running = false
        private const val CH = "floatyou"
        const val ACTION_REPAIR = "com.floatyou.app.REPAIR"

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
            // Paksa sistem menggambar ulang jendela bola (alpha berganti 1.0 <-> 0.99, tidak terlihat)
            bubble?.let { b ->
                if (b.isAttachedToWindow) {
                    lp.alpha = if (lp.alpha < 1f) 1f else 0.99f
                    try { wm.updateViewLayout(b, lp) } catch (_: Exception) {}
                }
            }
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
        if (running && intent?.action == ACTION_REPAIR) {
            lastRepair = 0L
            AppLog.add(this, "pasang ulang manual dari notifikasi")
            repairBubble("manual dari notifikasi")
        }
        return START_STICKY
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        ui = ContextThemeWrapper(this, R.style.Theme_FloatYou)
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
        ServiceCompat.startForeground(
            this, 1, n,
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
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
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (hadLp) oldX else dm.widthPixels - bubbleSize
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
        val target = if (lp.x + bubbleSize / 2 < dm.widthPixels / 2) 0 else dm.widthPixels - bubbleSize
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

    private fun openPanel() {
        val pm = packageManager
        val pkgs = AppStore.get(this).filter { AppStore.isVirtual(it) || pm.getLaunchIntentForPackage(it) != null }

        val itemSize = dp(48)
        val gap = dp(6)
        val pad = dp(8)
        val w = dp(64)
        val contentH = (pkgs.size + 2) * (itemSize + gap * 2) + pad * 2
        val h = minOf(contentH, (dm.heightPixels * 0.6f).toInt())

        val col = LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, pad, pad, pad)
        }
        val items = mutableListOf<View>()

        for (id in pkgs) {
            val iv: View = if (AppStore.isVirtual(id)) {
                letterIcon(AppStore.labelOf(this, id))
            } else {
                ImageView(ui).apply {
                    try {
                        setImageDrawable(pm.getApplicationIcon(id))
                    } catch (e: Exception) {
                        setImageResource(R.drawable.ic_apps)
                    }
                }
            }
            iv.setOnClickListener {
                closePanel()
                openEntry(id)
            }
            col.addView(iv, LinearLayout.LayoutParams(itemSize, itemSize).apply { setMargins(0, gap, 0, gap) })
            items.add(iv)
        }

        val gear = ImageView(ui).apply {
            setImageResource(R.drawable.ic_settings)
            setColorFilter(color(com.google.android.material.R.attr.colorOnSurfaceVariant, Color.GRAY))
            val p = dp(12)
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color(com.google.android.material.R.attr.colorSurfaceVariant, Color.LTGRAY))
            }
            setOnClickListener {
                closePanel()
                openSettings()
            }
        }
        col.addView(gear, LinearLayout.LayoutParams(itemSize, itemSize).apply { setMargins(0, gap, 0, gap) })
        items.add(gear)

        val add = ImageView(ui).apply {
            setImageResource(R.drawable.ic_add)
            setColorFilter(color(com.google.android.material.R.attr.colorOnSecondaryContainer, Color.BLACK))
            val p = dp(12)
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color(com.google.android.material.R.attr.colorSecondaryContainer, Color.LTGRAY))
            }
            setOnClickListener {
                closePanel()
                openAdd()
            }
        }
        col.addView(add, LinearLayout.LayoutParams(itemSize, itemSize).apply { setMargins(0, gap, 0, gap) })
        items.add(add)

        val scroll = ScrollView(ui).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(col)
            background = Ui.cardBg(ui, 32)
            setOnTouchListener { _, e ->
                if (e.action == MotionEvent.ACTION_OUTSIDE) closePanel()
                false
            }
        }

        val px = (lp.x + bubbleSize / 2 - w / 2).coerceIn(0, dm.widthPixels - w)
        val below = lp.y + bubbleSize + dp(8)
        val showAbove = below + h > dm.heightPixels - dp(24)
        val py = if (showAbove) (lp.y - dp(8) - h).coerceAtLeast(0) else below

        val plp = WindowManager.LayoutParams(
            w, h,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = px
            y = py
        }

        scroll.pivotX = w / 2f
        scroll.pivotY = if (showAbove) h.toFloat() else 0f
        scroll.scaleX = 0.5f
        scroll.scaleY = 0f
        scroll.alpha = 0f
        items.forEach { it.scaleX = 0f; it.scaleY = 0f }

        wm.addView(scroll, plp)
        panel = scroll
        panelOpen = true

        bubble?.animate()?.rotation(90f)?.setDuration(250)?.start()
        scroll.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(320)
            .setInterpolator(OvershootInterpolator(0.8f)).start()
        items.forEachIndexed { i, v ->
            v.animate().scaleX(1f).scaleY(1f).setStartDelay(90L + i * 40L).setDuration(240)
                .setInterpolator(OvershootInterpolator(1.6f)).start()
        }
    }

    private var settingsWin: FloatSettings? = null

    private var addWin: FloatAddWindow? = null

    private fun openAdd() {
        if (addWin != null) return
        val w = FloatAddWindow(ui, wm, lp.x + bubbleSize / 2, lp.y + bubbleSize / 2) { addWin = null }
        addWin = w
        w.show()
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

    private fun letterIcon(label: String): View = TextView(ui).apply {
        text = label.take(1).uppercase()
        gravity = Gravity.CENTER
        textSize = 20f
        setTypeface(null, android.graphics.Typeface.BOLD)
        setTextColor(color(com.google.android.material.R.attr.colorOnTertiaryContainer, Color.BLACK))
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color(com.google.android.material.R.attr.colorTertiaryContainer, Color.LTGRAY))
        }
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

    private fun closePanel() {
        val p = panel ?: return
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
