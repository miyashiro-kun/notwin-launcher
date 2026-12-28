package com.ian.notwin

import android.app.Application

class NotwinApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Adb.init(this)
        Updater.init(this)
    }
}
