package com.ian.notwin

import android.content.Context

/** Force stop lewat ADB bawaan, atau root. Panggil di Dispatchers.IO. */
fun forceStop(c: Context, pkg: String) = Adb.shell(c, "am force-stop $pkg") || rootForceStop(pkg)
