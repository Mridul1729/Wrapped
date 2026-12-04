package com.example.service

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.local.ArtworkCacheManager
import com.example.data.local.ListeningVaultRepository
import com.example.data.local.PhasesDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class PhasesMediaListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tracker = PlaybackSessionTracker()
    private val sessionLock = Any()

    private var sessionManager: MediaSessionManager? = null
    private var heartbeatJob: Job? = null
    private val activeControllers = mutableMapOf<String, Pair<MediaController, MediaController.Callback>>()
    private val notificationHintsByPackage = mutableMapOf<String, NotificationMediaHint>()

    private val artworkCache by lazy { ArtworkCacheManager(applicationContext) }
    private val vaultRepo by lazy {
        ListeningVaultRepository(
            PhasesDatabase.getInstance(applicationContext).listeningDao(),
            artworkCache,
        )
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        syncControllers(controllers.orEmpty())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        scanActiveNotifications()
        val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return
        sessionManager = manager
        val component = LivePlaybackMonitor.listenerComponentName(this)
        try {
            manager.addOnActiveSessionsChangedListener(sessionsListener, component)
            syncControllers(manager.getActiveSessions(component))
        } catch (_: SecurityException) {
            LivePlaybackMonitor.updateNowPlaying(null)
        }
        startHeartbeatLoop()
    }

    override fun onListenerDisconnected() {
        heartbeatJob?.cancel()
        clearControllers()
        try {
            sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
        flushSessionOnClear()
        LivePlaybackMonitor.updateNowPlaying(null)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        heartbeatJob?.cancel()
        clearControllers()
        flushSessionOnClear()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val hint = extractNotificationMediaHint(sbn) ?: return
        synchronized(sessionLock) {
            notificationHintsByPackage[sbn.packageName] = hint
        }

        // If a matching MediaController is active, merge and publish immediately;
        // otherwise use notification data directly if it carries a MediaSession or transport category.
        val matchingController = activeControllers[sbn.packageName]?.first
        if (matchingController != null) {
            publishControllerState(matchingController)
        } else if (hint.isTransportMedia) {
            publishNotificationFallback(hint)
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        synchronized(sessionLock) {
            notificationHintsByPackage.remove(sbn.packageName)
        }
        val activeSession = tracker.activeSessionSnapshot()
        if (activeSession?.sourcePackage == sbn.packageName && activeControllers.isEmpty()) {
            flushSessionOnClear()
            LivePlaybackMonitor.updateNowPlaying(null)
        }
    }

    private fun scanActiveNotifications() {
        try {
            activeNotifications?.forEach { sbn ->
                if (sbn.packageName != packageName) {
                    extractNotificationMediaHint(sbn)?.let { hint ->
                        synchronized(sessionLock) {
                            notificationHintsByPackage[sbn.packageName] = hint
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun startHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = serviceScope.launch {
            while (isActive) {
                delay(5_000L)
                val now = System.currentTimeMillis()
                val commit = synchronized(sessionLock) {
                    tracker.onHeartbeat(now)
                }
                if (commit != null) {
                    persistCommit(commit)
                }
                val active = synchronized(sessionLock) { tracker.activeSessionSnapshot() }
                if (active != null) {
                    val currentLive = LivePlaybackMonitor.nowPlaying.value
                    if (currentLive != null) {
                        val listened = synchronized(sessionLock) { tracker.currentListenedMs(now) }
                        LivePlaybackMonitor.updateNowPlaying(currentLive.copy(listenedMs = listened))
                    }
                }
            }
        }
    }

    private fun syncControllers(controllers: List<MediaController>) {
        clearControllers()
        controllers.forEach { controller ->
            val pkg = controller.packageName
            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    publishControllerState(controller)
                }

                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    publishControllerState(controller)
                }
            }
            controller.registerCallback(callback)
            activeControllers[pkg] = controller to callback
        }
        val preferred = controllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: controllers.firstOrNull()

        if (preferred != null) {
            publishControllerState(preferred)
        } else {
            flushSessionOnClear()
            LivePlaybackMonitor.updateNowPlaying(null)
        }
    }

    private fun clearControllers() {
        activeControllers.values.forEach { (controller, callback) ->
            try {
                controller.unregisterCallback(callback)
            } catch (_: Exception) {
            }
        }
        activeControllers.clear()
    }

    private fun publishControllerState(controller: MediaController) {
        val pkg = controller.packageName
        val hint = synchronized(sessionLock) { notificationHintsByPackage[pkg] }
        val metadata = controller.metadata

        val rawTitle = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: hint?.title
            ?: return
        val rawArtist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_AUTHOR)
            ?: hint?.artist
            ?: "Unknown Artist"
        val rawAlbum = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?: hint?.album
            ?: "Single"
        val genre = metadata?.getString(MediaMetadata.METADATA_KEY_GENRE)
        val durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0L } ?: 0L
        val playbackState = controller.playbackState
        val isPlaying = playbackState?.state == PlaybackState.STATE_PLAYING
        val positionMs = playbackState?.position?.takeIf { it >= 0L } ?: 0L
        val appLabel = resolveAppLabel(pkg)

        serviceScope.launch {
            val coverBitmap = extractBitmapFromMetadata(metadata) ?: hint?.coverBitmap
            val coverPath = artworkCache.saveCoverArtwork(coverBitmap, rawArtist, rawAlbum.ifBlank { rawTitle })
                ?: extractUriArtPath(metadata, rawArtist, rawAlbum.ifBlank { rawTitle })
            val artistPhotoBitmap = extractArtistBitmapFromMetadata(metadata) ?: coverBitmap
            val artistPath = artworkCache.saveArtistArtwork(artistPhotoBitmap, rawArtist)

            processTrackedEvent(
                TrackedMediaEvent(
                    trackTitle = rawTitle.trim(),
                    artistName = rawArtist.trim(),
                    albumName = rawAlbum.trim().ifBlank { "Single" },
                    trackLengthMs = durationMs,
                    playbackPositionMs = positionMs,
                    isPlaying = isPlaying,
                    sourceApp = appLabel,
                    sourcePackage = pkg,
                    genreTag = genre,
                    coverArtPath = coverPath,
                    artistImagePath = artistPath,
                ),
            )
        }
    }

    private fun publishNotificationFallback(hint: NotificationMediaHint) {
        val title = hint.title ?: return
        val artist = hint.artist ?: return
        val album = hint.album ?: "Single"
        val appLabel = resolveAppLabel(hint.packageName)

        serviceScope.launch {
            val coverPath = artworkCache.saveCoverArtwork(hint.coverBitmap, artist, album.ifBlank { title })
            val artistPath = artworkCache.saveArtistArtwork(hint.coverBitmap, artist)
            processTrackedEvent(
                TrackedMediaEvent(
                    trackTitle = title,
                    artistName = artist,
                    albumName = album,
                    trackLengthMs = 0L,
                    playbackPositionMs = 0L,
                    isPlaying = true,
                    sourceApp = appLabel,
                    sourcePackage = hint.packageName,
                    genreTag = null,
                    coverArtPath = coverPath,
                    artistImagePath = artistPath,
                ),
            )
        }
    }

    private suspend fun processTrackedEvent(event: TrackedMediaEvent) {
        val now = System.currentTimeMillis()
        val commits: List<SessionCommitRequest>
        val listenedMs: Long
        synchronized(sessionLock) {
            commits = tracker.onMediaUpdate(event, now)
            listenedMs = tracker.currentListenedMs(now)
        }
        commits.forEach { persistCommit(it) }

        val active = synchronized(sessionLock) { tracker.activeSessionSnapshot() }
        LivePlaybackMonitor.updateNowPlaying(
            LiveNowPlaying(
                trackTitle = event.trackTitle,
                artistName = event.artistName,
                albumName = event.albumName,
                durationMs = event.trackLengthMs,
                listenedMs = listenedMs,
                sourceApp = event.sourceApp,
                sourcePackage = event.sourcePackage,
                isPlaying = event.isPlaying,
                coverArtPath = active?.coverArtPath ?: event.coverArtPath,
                artistImagePath = active?.artistImagePath ?: event.artistImagePath,
                startedAtMs = active?.startedAtMs ?: now,
            ),
        )
    }

    private fun flushSessionOnClear() {
        val commit = synchronized(sessionLock) {
            tracker.onSessionCleared(System.currentTimeMillis())
        } ?: return
        serviceScope.launch {
            persistCommit(commit)
        }
    }

    private suspend fun persistCommit(commit: SessionCommitRequest) {
        val savedId = vaultRepo.upsertTrackedSession(
            existingRowId = commit.existingRowId,
            trackTitle = commit.trackTitle,
            artistName = commit.artistName,
            albumName = commit.albumName,
            listenedDurationMs = commit.listenedDurationMs,
            trackLengthMs = commit.trackLengthMs,
            startedAtMs = commit.startedAtMs,
            sourceApp = commit.sourceApp,
            sourcePackage = commit.sourcePackage,
            genreTag = commit.genreTag,
            artworkUrl = commit.coverArtPath,
            artistImageUrl = commit.artistImagePath,
        )
        if (savedId != null) {
            val key = PlaybackSessionTracker.buildKey(
                commit.artistName,
                commit.trackTitle,
                commit.sourcePackage,
            )
            synchronized(sessionLock) {
                tracker.attachPersistedRowId(key, savedId, commit.listenedDurationMs)
            }
            if (commit.isNewScrobble) {
                LivePlaybackMonitor.incrementSessionScrobble()
            }
        }
    }

    private fun extractNotificationMediaHint(sbn: StatusBarNotification): NotificationMediaHint? {
        val notification = sbn.notification ?: return null
        val extras = notification.extras ?: return null
        val template = extras.getString(Notification.EXTRA_TEMPLATE) ?: ""
        val hasMediaSession = extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
        val isTransport = notification.category == Notification.CATEGORY_TRANSPORT ||
            template.contains("MediaStyle", ignoreCase = true) ||
            hasMediaSession

        if (!isTransport) return null

        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
        val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotBlank() }

        var artist = rawText
        var album = subText
        if (rawText != null && rawText.contains(" • ") && album == null) {
            artist = rawText.substringBefore(" • ").trim()
            album = rawText.substringAfter(" • ").trim()
        } else if (rawText != null && rawText.contains(" — ") && album == null) {
            artist = rawText.substringBefore(" — ").trim()
            album = rawText.substringAfter(" — ").trim()
        }

        val coverBitmap = extractBitmapFromNotification(notification)
        return NotificationMediaHint(
            packageName = sbn.packageName,
            title = title,
            artist = artist,
            album = album,
            coverBitmap = coverBitmap,
            isTransportMedia = hasMediaSession || notification.category == Notification.CATEGORY_TRANSPORT,
        )
    }

    private fun extractBitmapFromNotification(notification: Notification): Bitmap? {
        val extras = notification.extras
        val extraPicture = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras?.getParcelable(Notification.EXTRA_PICTURE, Bitmap::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras?.getParcelable(Notification.EXTRA_PICTURE)
        }
        if (extraPicture != null && !extraPicture.isRecycled) return extraPicture

        val largeIcon = notification.getLargeIcon()
        if (largeIcon != null) {
            val drawable = runCatching { largeIcon.loadDrawable(applicationContext) }.getOrNull()
            drawableToBitmap(drawable)?.let { return it }
        }

        @Suppress("DEPRECATION")
        val legacyLarge = extras?.getParcelable<Bitmap>(Notification.EXTRA_LARGE_ICON)
        if (legacyLarge != null && !legacyLarge.isRecycled) return legacyLarge

        return null
    }

    private fun extractBitmapFromMetadata(metadata: MediaMetadata?): Bitmap? {
        if (metadata == null) return null
        return metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
    }

    private fun extractArtistBitmapFromMetadata(metadata: MediaMetadata?): Bitmap? {
        if (metadata == null) return null
        return metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
    }

    private fun extractUriArtPath(
        metadata: MediaMetadata?,
        artistName: String,
        albumOrTrack: String,
    ): String? {
        if (metadata == null) return null
        val uriStr = metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
        return artworkCache.saveArtworkFromUriString(uriStr, artistName, albumOrTrack)
    }

    private fun drawableToBitmap(drawable: Drawable?): Bitmap? {
        if (drawable == null) return null
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 256
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 256
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    private fun resolveAppLabel(packageName: String): String {
        return when {
            packageName.contains("spotify", ignoreCase = true) -> "Spotify"
            packageName.contains("youtube.music", ignoreCase = true) -> "YouTube Music"
            packageName.contains("youtube", ignoreCase = true) -> "YouTube"
            packageName.contains("apple", ignoreCase = true) -> "Apple Music"
            packageName.contains("tidal", ignoreCase = true) -> "TIDAL"
            packageName.contains("soundcloud", ignoreCase = true) -> "SoundCloud"
            packageName.contains("jiosaavn", ignoreCase = true) -> "JioSaavn"
            packageName.contains("gaana", ignoreCase = true) -> "Gaana"
            packageName.contains("wynk", ignoreCase = true) -> "Wynk"
            packageName.contains("amazon.mp3", ignoreCase = true) -> "Amazon Music"
            packageName.contains("plex", ignoreCase = true) -> "Plexamp"
            packageName.contains("poweramp", ignoreCase = true) -> "Poweramp"
            packageName.contains("musicolet", ignoreCase = true) -> "Musicolet"
            else -> runCatching {
                val appInfo = packageManager.getApplicationInfo(packageName, 0)
                packageManager.getApplicationLabel(appInfo).toString()
            }.getOrElse {
                packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
            }
        }
    }

    private data class NotificationMediaHint(
        val packageName: String,
        val title: String?,
        val artist: String?,
        val album: String?,
        val coverBitmap: Bitmap?,
        val isTransportMedia: Boolean,
    )
}
