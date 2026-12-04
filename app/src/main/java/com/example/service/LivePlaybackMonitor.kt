package com.example.service

import android.content.ComponentName
import android.content.Context
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveNowPlaying(
    val trackTitle: String,
    val artistName: String,
    val albumName: String,
    val durationMs: Long,
    val listenedMs: Long,
    val sourceApp: String,
    val sourcePackage: String,
    val isPlaying: Boolean,
    val coverArtPath: String? = null,
    val artistImagePath: String? = null,
    val startedAtMs: Long = System.currentTimeMillis(),
)

object LivePlaybackMonitor {
    private val _nowPlaying = MutableStateFlow<LiveNowPlaying?>(null)
    val nowPlaying: StateFlow<LiveNowPlaying?> = _nowPlaying.asStateFlow()

    private val _scrobbledCountThisSession = MutableStateFlow(0)
    val scrobbledCountThisSession: StateFlow<Int> = _scrobbledCountThisSession.asStateFlow()

    fun updateNowPlaying(track: LiveNowPlaying?) {
        _nowPlaying.value = track
    }

    fun incrementSessionScrobble() {
        _scrobbledCountThisSession.value += 1
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
        return enabledPackages.contains(context.packageName)
    }

    fun listenerComponentName(context: Context): ComponentName {
        return ComponentName(context, PhasesMediaListenerService::class.java)
    }
}
