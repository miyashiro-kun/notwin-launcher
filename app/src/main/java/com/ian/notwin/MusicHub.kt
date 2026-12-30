package com.ian.notwin

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*

/**
 * Satu pembaca musik untuk semua widget. Jalan selama ada yang menonton, berhenti 1 detik setelah
 * penonton terakhir pergi. Pemutar bisa membangunkannya lewat [poke]; volume tetap dicek berkala.
 */
internal object MusicHub {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var shared: Flow<Track>? = null

    fun poke() { wake.trySend(Unit) }

    fun tracks(c: Context): Flow<Track> = shared ?: flow {
        val reader = TrackReader(c.applicationContext)
        try {
            while (true) {
                runCatching { reader.read() }.getOrNull()?.let { lastTrack = it; emit(it) }
                withTimeoutOrNull(500) { wake.receive() }
            }
        } finally {
            reader.close()
        }
    }.flowOn(Dispatchers.IO).shareIn(scope, SharingStarted.WhileSubscribed(1000), 1).also { shared = it }
}
