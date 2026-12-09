package com.floatyou.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class FloatApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppCompatDelegate.setDefaultNightMode(ThemeKit.delegateMode(this))
    }
}
