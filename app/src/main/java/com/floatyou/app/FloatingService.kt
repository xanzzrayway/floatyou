package com.floatyou.app

import android.animation.ValueAnimator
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
import android.os.IBinder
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
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors

class FloatingService : Service() {

    companion object {
        @Volatile
        var running = false
        private const val CH = "floatyou"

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

    private val dm get() = resources.displayMetrics
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private val bubbleSize by lazy { dp(56) }
    private fun color(attr: Int, def: Int) = MaterialColors.getColor(ui, attr, def)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        ui = ContextThemeWrapper(this, R.style.Theme_FloatYou)
        startAsForeground()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        running = true
        addBubble()
    }

    private fun startAsForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "FloatYou", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n: Notification = NotificationCompat.Builder(this, CH)
            .setSmallIcon(R.drawable.ic_apps)
            .setContentTitle("FloatYou aktif")
            .setContentText("Bola mengambang sedang berjalan")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()
        ServiceCompat.startForeground(
            this, 1, n,
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
    }

    private fun addBubble() {
        val b = ImageView(ui).apply {
            setImageResource(R.drawable.ic_apps)
            setColorFilter(color(com.google.android.material.R.attr.colorOnPrimaryContainer, Color.BLACK))
            val p = dp(15)
            setPadding(p, p, p, p)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(color(com.google.android.material.R.attr.colorPrimaryContainer, Color.LTGRAY))
            }
            alpha = 0.95f
        }
        lp = WindowManager.LayoutParams(
            bubbleSize, bubbleSize,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dm.widthPixels - bubbleSize
            y = dm.heightPixels / 3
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
        val pkgs = AppStore.get(this).filter { pm.getLaunchIntentForPackage(it) != null }

        val itemSize = dp(48)
        val gap = dp(6)
        val pad = dp(8)
        val w = dp(64)
        val contentH = (pkgs.size + 1) * (itemSize + gap * 2) + pad * 2
        val h = minOf(contentH, (dm.heightPixels * 0.6f).toInt())

        val col = LinearLayout(ui).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(pad, pad, pad, pad)
        }
        val items = mutableListOf<View>()

        for (pkg in pkgs) {
            val iv = ImageView(ui).apply {
                try {
                    setImageDrawable(pm.getApplicationIcon(pkg))
                } catch (e: Exception) {
                    setImageResource(R.drawable.ic_apps)
                }
                setOnClickListener {
                    closePanel()
                    FloatLauncher.launch(this@FloatingService, pkg)
                }
            }
            col.addView(iv, LinearLayout.LayoutParams(itemSize, itemSize).apply { setMargins(0, gap, 0, gap) })
            items.add(iv)
        }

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
                startActivity(Intent(this@FloatingService, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        col.addView(add, LinearLayout.LayoutParams(itemSize, itemSize).apply { setMargins(0, gap, 0, gap) })
        items.add(add)

        val scroll = ScrollView(ui).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(col)
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(32).toFloat()
                setColor(color(com.google.android.material.R.attr.colorSurfaceContainerHigh, Color.WHITE))
            }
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

    override fun onDestroy() {
        running = false
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        bubble?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel = null
        bubble = null
        super.onDestroy()
    }
}
