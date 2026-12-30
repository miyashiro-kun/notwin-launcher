package com.ian.notwin

import android.app.Application

class NotwinApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PowerSaver.init(this)
        Lang.init(this)
        Adb.init(this)
        Updater.init(this)
    }
}
