package com.ian.notwin

/** Force stop lewat ADB bawaan, atau root. Panggil di Dispatchers.IO. */
fun forceStop(pkg: String): Boolean = runCatching {
    val process = Adb.shell("am force-stop $pkg")
    if (process != null) {
        runCatching { process.inputStream.readBytes() }
        process.destroy()
    }
    process != null || rootForceStop(pkg)
}.getOrDefault(false)
