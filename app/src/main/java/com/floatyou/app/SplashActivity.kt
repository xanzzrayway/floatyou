package com.floatyou.app

import android.animation.Animator
import android.animation.ObjectAnimator
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity
import kotlin.random.Random

/** Layar pembuka BubbleYou: logo muncul membal, gelembung naik pelan, lalu masuk ke halaman utama. */
class SplashActivity : AppCompatActivity() {
    private val anims = mutableListOf<Animator>()
    private var went = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)
        val d = resources.displayMetrics.density

        val layer = findViewById<FrameLayout>(R.id.bubblesLayer)
        val onPrimary = com.google.android.material.color.MaterialColors.getColor(layer, com.google.android.material.R.attr.colorOnPrimary)
        val logo = findViewById<View>(R.id.logo)
        val glow = findViewById<View>(R.id.glow)
        val title = findViewById<View>(R.id.title)
        val tagline = findViewById<View>(R.id.tagline)
        val credit = findViewById<View>(R.id.credit)

        // gelembung latar yang naik pelan
        layer.post {
            val w = layer.width
            val h = layer.height
            val rnd = Random(11)
            repeat(11) {
                val size = ((14 + rnd.nextInt(46)) * d).toInt()
                val v = View(this)
                v.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(onPrimary, 28 + rnd.nextInt(40)))
                }
                layer.addView(v, FrameLayout.LayoutParams(size, size))
                v.x = rnd.nextInt((w - size).coerceAtLeast(1)).toFloat()
                v.y = h.toFloat()
                val rise = ObjectAnimator.ofFloat(v, View.TRANSLATION_Y, h.toFloat(), -size.toFloat()).apply {
                    duration = 3600L + rnd.nextInt(3200)
                    startDelay = rnd.nextInt(1400).toLong()
                    repeatCount = ObjectAnimator.INFINITE
                    interpolator = LinearInterpolator()
                }
                val sway = ObjectAnimator.ofFloat(v, View.TRANSLATION_X, -12 * d, 12 * d).apply {
                    duration = 1800L + rnd.nextInt(1200)
                    repeatCount = ObjectAnimator.INFINITE
                    repeatMode = ObjectAnimator.REVERSE
                }
                anims.add(rise); anims.add(sway)
                rise.start(); sway.start()
            }
        }

        // logo membal masuk
        logo.scaleX = 0.2f
        logo.scaleY = 0.2f
        logo.alpha = 0f
        logo.rotation = -18f
        logo.animate().scaleX(1f).scaleY(1f).alpha(1f).rotation(0f).setDuration(700)
            .setInterpolator(OvershootInterpolator(1.8f)).withEndAction {
                // napas pelan setelah muncul
                val b = ObjectAnimator.ofFloat(logo, View.SCALE_X, 1f, 1.05f).apply {
                    duration = 900; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE
                }
                val b2 = ObjectAnimator.ofFloat(logo, View.SCALE_Y, 1f, 1.05f).apply {
                    duration = 900; repeatCount = ObjectAnimator.INFINITE; repeatMode = ObjectAnimator.REVERSE
                }
                anims.add(b); anims.add(b2); b.start(); b2.start()
            }.start()
        glow.alpha = 0f
        glow.animate().alpha(1f).setDuration(900).start()

        title.alpha = 0f
        title.translationY = 28 * d
        title.animate().alpha(1f).translationY(0f).setStartDelay(350).setDuration(550).start()
        tagline.alpha = 0f
        tagline.translationY = 18 * d
        tagline.animate().alpha(1f).translationY(0f).setStartDelay(550).setDuration(550).start()
        credit.alpha = 0f
        credit.animate().alpha(1f).setStartDelay(850).setDuration(600).start()

        window.decorView.postDelayed({ next() }, 2300)
    }

    private fun next() {
        if (went || isFinishing) return
        went = true
        startActivity(Intent(this, MainActivity::class.java))
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    override fun onDestroy() {
        anims.forEach { it.cancel() }
        anims.clear()
        super.onDestroy()
    }
}
