package com.ian.notwin

/** Force stop lewat ADB bawaan, atau root. Panggil di Dispatchers.IO. */
fun forceStop(pkg: String): Boolean {
    val process = Adb.shell("am force-stop $pkg") ?: return rootForceStop(pkg)
    runCatching { process.inputStream.readBytes() }
    process.destroy()
    return true
}
