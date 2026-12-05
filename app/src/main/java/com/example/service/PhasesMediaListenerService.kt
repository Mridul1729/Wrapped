package com.example.service

import android.app.Notification
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.ThemePreferencesRepository
import com.example.data.TrackingPreferences
import com.example.data.local.ArtworkCacheManager
import com.example.data.local.ListeningVaultRepository
import com.example.data.local.MusicMetadataEnricher
import com.example.data.local.PhasesDatabase
import com.example.data.local.SpotifyHistoryParser
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class PhasesMediaListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tracker = PlaybackSessionTracker()
    private val sessionLock = Any()
    private val commitMutex = Mutex()
    private val recordedPackages = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var trackingPrefs: TrackingPreferences = TrackingPreferences()

    private var sessionManager: MediaSessionManager? = null
    private var heartbeatJob: Job? = null
    private var prefsJob: Job? = null
    private val activeControllers = mutableMapOf<String, Pair<MediaController, MediaController.Callback>>()
    private val notificationHintsByPackage = mutableMapOf<String, NotificationMediaHint>()

    private val themePrefs by lazy { ThemePreferencesRepository(applicationContext) }
    private val artworkCache by lazy { ArtworkCacheManager(applicationContext) }
    private val metadataEnricher by lazy { MusicMetadataEnricher(artworkCache) }
    private val vaultRepo by lazy {
        ListeningVaultRepository(
            dao = PhasesDatabase.getInstance(applicationContext).listeningDao(),
            artworkCacheManager = artworkCache,
            metadataEnricher = metadataEnricher,
        )
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        syncControllers(controllers.orEmpty())
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        startObservingTrackingPreferences()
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
        prefsJob?.cancel()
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
        prefsJob?.cancel()
        clearControllers()
        flushSessionOnClear()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startObservingTrackingPreferences() {
        prefsJob?.cancel()
        prefsJob = serviceScope.launch {
            trackingPrefs = runCatching { themePrefs.getTrackingPreferencesSnapshot() }
                .getOrDefault(TrackingPreferences())
            reEvaluateActiveControllers()
            themePrefs.trackingPreferences.collect { updated ->
                trackingPrefs = updated
                reEvaluateActiveControllers()
            }
        }
    }

    private fun reEvaluateActiveControllers() {
        val activeSessionPkg = synchronized(sessionLock) { tracker.activeSessionSnapshot()?.sourcePackage }
        if (activeSessionPkg != null && !isPackageTracked(activeSessionPkg)) {
            flushSessionOnClear()
            LivePlaybackMonitor.updateNowPlaying(null)
        }
        val preferred = synchronized(sessionLock) {
            val allowed = activeControllers.values.map { it.first }.filter { isPackageTracked(it.packageName) }
            allowed.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: allowed.firstOrNull()
        }
        if (preferred != null && preferred.playbackState?.state == PlaybackState.STATE_PLAYING) {
            publishControllerState(preferred)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val hint = extractNotificationMediaHint(sbn) ?: return
        val pkg = sbn.packageName
        recordSeenPackageAsync(pkg)

        if (!isPackageTracked(pkg)) {
            synchronized(sessionLock) {
                notificationHintsByPackage.remove(pkg)
            }
            return
        }

        synchronized(sessionLock) {
            notificationHintsByPackage[pkg] = hint
        }

        val matchingController = synchronized(sessionLock) { activeControllers[pkg]?.first }
        if (matchingController != null) {
            publishControllerState(matchingController)
        } else if (hint.isTransportMedia) {
            val anotherPlaying = synchronized(sessionLock) {
                activeControllers.values.any { (ctrl, _) ->
                    ctrl.packageName != pkg &&
                        isPackageTracked(ctrl.packageName) &&
                        ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
                }
            }
            if (!anotherPlaying) {
                publishNotificationFallback(hint)
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName
        synchronized(sessionLock) {
            notificationHintsByPackage.remove(pkg)
        }
        val activeSession = synchronized(sessionLock) { tracker.activeSessionSnapshot() }
        val hasAllowedController = synchronized(sessionLock) {
            activeControllers.values.any { (ctrl, _) ->
                ctrl.packageName == pkg && ctrl.playbackState?.state == PlaybackState.STATE_PLAYING
            }
        }
        if (activeSession?.sourcePackage == pkg && !hasAllowedController) {
            flushSessionOnClear()
            LivePlaybackMonitor.updateNowPlaying(null)
        }
    }

    private fun scanActiveNotifications() {
        try {
            activeNotifications?.forEach { sbn ->
                if (sbn.packageName != packageName) {
                    extractNotificationMediaHint(sbn)?.let { hint ->
                        recordSeenPackageAsync(sbn.packageName)
                        if (isPackageTracked(sbn.packageName)) {
                            synchronized(sessionLock) {
                                notificationHintsByPackage[sbn.packageName] = hint
                            }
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
                val activeBefore = synchronized(sessionLock) { tracker.activeSessionSnapshot() } ?: continue

                if (!isPackageTracked(activeBefore.sourcePackage)) {
                    val flushCommits = synchronized(sessionLock) { tracker.onSessionCleared(now) }
                    persistCommits(flushCommits)
                    LivePlaybackMonitor.updateNowPlaying(null)
                    continue
                }

                // Read & extrapolate live playback position so mid-song restarts and Repeat-One
                // loops are caught immediately even if the music app omits a callback.
                val livePositionMs = synchronized(sessionLock) {
                    val controller = activeControllers[activeBefore.sourcePackage]?.first
                    val state = controller?.playbackState
                    if (state != null && state.state == PlaybackState.STATE_PLAYING) {
                        extractLivePositionMs(state, activeBefore.trackLengthMs)
                    } else {
                        null
                    }
                }

                val commits = synchronized(sessionLock) {
                    tracker.onHeartbeat(now, livePositionMs)
                }
                if (commits.isNotEmpty()) {
                    persistCommits(commits)
                }

                val activeAfter = synchronized(sessionLock) { tracker.activeSessionSnapshot() }
                if (activeAfter != null) {
                    val listened = synchronized(sessionLock) { tracker.currentListenedMs(now) }
                    val currentLive = LivePlaybackMonitor.nowPlaying.value
                    if (currentLive != null && currentLive.sourcePackage == activeAfter.sourcePackage) {
                        LivePlaybackMonitor.updateNowPlaying(
                            currentLive.copy(
                                listenedMs = listened,
                                durationMs = activeAfter.trackLengthMs,
                                coverArtPath = activeAfter.coverArtPath ?: currentLive.coverArtPath,
                                artistImagePath = activeAfter.artistImagePath ?: currentLive.artistImagePath,
                                startedAtMs = activeAfter.startedAtMs,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun syncControllers(controllers: List<MediaController>) {
        clearControllers()
        val allowedControllers = mutableListOf<MediaController>()
        synchronized(sessionLock) {
            controllers.forEach { controller ->
                val pkg = controller.packageName
                if (pkg == packageName) return@forEach
                recordSeenPackageAsync(pkg)
                val callback = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadata?) {
                        publishControllerState(controller)
                    }

                    override fun onPlaybackStateChanged(state: PlaybackState?) {
                        publishControllerState(controller)
                    }
                }
                try {
                    controller.registerCallback(callback)
                    activeControllers[pkg] = controller to callback
                } catch (_: Exception) {
                }
                if (isPackageTracked(pkg)) {
                    allowedControllers.add(controller)
                }
            }
        }

        val preferred = allowedControllers.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: allowedControllers.firstOrNull()

        if (preferred != null) {
            publishControllerState(preferred)
        } else {
            flushSessionOnClear()
            LivePlaybackMonitor.updateNowPlaying(null)
        }
    }

    private fun clearControllers() {
        synchronized(sessionLock) {
            activeControllers.values.forEach { (controller, callback) ->
                try {
                    controller.unregisterCallback(callback)
                } catch (_: Exception) {
                }
            }
            activeControllers.clear()
        }
    }

    private fun publishControllerState(controller: MediaController) {
        val pkg = controller.packageName
        if (pkg == packageName) return
        recordSeenPackageAsync(pkg)

        if (!isPackageTracked(pkg)) {
            val activePkg = synchronized(sessionLock) { tracker.activeSessionSnapshot()?.sourcePackage }
            if (activePkg == pkg) {
                flushSessionOnClear()
                LivePlaybackMonitor.updateNowPlaying(null)
            }
            return
        }

        val playbackState = controller.playbackState
        val isPlaying = playbackState?.state == PlaybackState.STATE_PLAYING

        // Do not let a paused secondary music app steal focus from an actively playing music app
        if (!isPlaying) {
            val activeSession = synchronized(sessionLock) { tracker.activeSessionSnapshot() }
            if (activeSession != null &&
                activeSession.sourcePackage != pkg &&
                activeSession.activePlayStartedAtMs != null
            ) {
                return
            }
        }

        val hint = synchronized(sessionLock) { notificationHintsByPackage[pkg] }
        val metadata = controller.metadata

        val rawTitle = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: hint?.title
            ?: return
        val matchingHint = hint?.takeIf { MediaMetadataSanitizer.titlesMatch(it.title, rawTitle) }

        val rawArtist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_AUTHOR)
            ?: matchingHint?.artist
            ?: "Unknown Artist"
        val rawAlbum = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?: matchingHint?.album
            ?: "Single"

        val cleaned = MediaMetadataSanitizer.clean(rawTitle, rawArtist, rawAlbum)
        if (MusicAppFilter.isLikelyNonSong(cleaned.trackTitle, cleaned.artistName)) {
            return
        }

        val genre = metadata?.getString(MediaMetadata.METADATA_KEY_GENRE)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        val durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)
            ?.takeIf { it > 0L }
            ?: 0L
        val livePos = extractLivePositionMs(playbackState, durationMs)
        val appLabel = resolveAppLabel(pkg)

        // Snapshot bitmaps on callback thread so metadata changes don't race before IO decode
        val candidateBitmaps = collectCandidateBitmaps(metadata, matchingHint?.coverBitmap)
        val artUriString = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)

        serviceScope.launch {
            val bestCoverBitmap = pickLargestValidBitmap(candidateBitmaps)
            val coverPath = artworkCache.saveCoverArtwork(bestCoverBitmap, cleaned.artistName, cleaned.trackTitle)
                ?: artworkCache.saveArtworkFromUriString(artUriString, cleaned.artistName, cleaned.trackTitle)
            // Keep any verified portrait_*.jpg; only fall back to album cover if no portrait exists yet
            val artistPath = artworkCache.getExistingArtistPortrait(cleaned.artistName)
                ?: artworkCache.saveFallbackArtistArtwork(bestCoverBitmap, cleaned.artistName)

            processTrackedEvent(
                TrackedMediaEvent(
                    trackTitle = cleaned.trackTitle,
                    artistName = cleaned.artistName,
                    albumName = cleaned.albumName,
                    trackLengthMs = durationMs,
                    playbackPositionMs = livePos ?: -1L,
                    isPlaying = isPlaying,
                    sourceApp = appLabel,
                    sourcePackage = pkg,
                    genreTag = genre,
                    coverArtPath = coverPath,
                    artistImagePath = artistPath,
                    hasExplicitPosition = livePos != null,
                ),
            )
        }
    }

    private fun publishNotificationFallback(hint: NotificationMediaHint) {
        if (!isPackageTracked(hint.packageName)) return
        val rawTitle = hint.title ?: return
        val rawArtist = hint.artist ?: return
        val cleaned = MediaMetadataSanitizer.clean(rawTitle, rawArtist, hint.album)
        if (MusicAppFilter.isLikelyNonSong(cleaned.trackTitle, cleaned.artistName)) return

        val appLabel = resolveAppLabel(hint.packageName)
        val hintBitmap = hint.coverBitmap

        serviceScope.launch {
            val coverPath = artworkCache.saveCoverArtwork(hintBitmap, cleaned.artistName, cleaned.trackTitle)
            val artistPath = artworkCache.getExistingArtistPortrait(cleaned.artistName)
                ?: artworkCache.saveFallbackArtistArtwork(hintBitmap, cleaned.artistName)
            processTrackedEvent(
                TrackedMediaEvent(
                    trackTitle = cleaned.trackTitle,
                    artistName = cleaned.artistName,
                    albumName = cleaned.albumName,
                    trackLengthMs = 0L,
                    playbackPositionMs = -1L,
                    isPlaying = true,
                    sourceApp = appLabel,
                    sourcePackage = hint.packageName,
                    genreTag = null,
                    coverArtPath = coverPath,
                    artistImagePath = artistPath,
                    hasExplicitPosition = false,
                ),
            )
        }
    }

    private suspend fun processTrackedEvent(event: TrackedMediaEvent) {
        val now = System.currentTimeMillis()
        val previousKey: String?
        val commits: List<SessionCommitRequest>
        val listenedMs: Long
        val active: PlaybackSessionTracker.ActiveSession?
        synchronized(sessionLock) {
            previousKey = tracker.activeSessionSnapshot()?.key
            commits = tracker.onMediaUpdate(event, now)
            listenedMs = tracker.currentListenedMs(now)
            active = tracker.activeSessionSnapshot()
        }
        persistCommits(commits)

        val resolvedCover = active?.coverArtPath ?: event.coverArtPath
        val resolvedArtist = active?.artistImagePath ?: event.artistImagePath

        LivePlaybackMonitor.updateNowPlaying(
            LiveNowPlaying(
                trackTitle = event.trackTitle,
                artistName = event.artistName,
                albumName = active?.albumName ?: event.albumName,
                durationMs = active?.trackLengthMs ?: event.trackLengthMs,
                listenedMs = listenedMs,
                sourceApp = event.sourceApp,
                sourcePackage = event.sourcePackage,
                isPlaying = event.isPlaying,
                coverArtPath = resolvedCover,
                artistImagePath = resolvedArtist,
                startedAtMs = active?.startedAtMs ?: now,
            ),
        )

        val isTrackSwitch = active != null && active.key != previousKey
        if (isTrackSwitch && event.isPlaying && trackingPrefs.autoFetchArtwork) {
            triggerMetadataEnrichmentAsync(
                artistName = event.artistName,
                trackTitle = event.trackTitle,
                currentCoverPath = resolvedCover,
                currentArtistImagePath = resolvedArtist,
                currentAlbumName = active?.albumName ?: event.albumName,
                currentGenreTag = event.genreTag
                    ?: SpotifyHistoryParser.inferGenre(event.artistName, event.trackTitle),
            )
        }
    }

    private fun flushSessionOnClear() {
        val commits = synchronized(sessionLock) {
            tracker.onSessionCleared(System.currentTimeMillis())
        }
        if (commits.isEmpty()) return
        serviceScope.launch {
            persistCommits(commits)
        }
    }

    private suspend fun persistCommits(commits: List<SessionCommitRequest>) {
        if (commits.isEmpty()) return
        commitMutex.withLock {
            commits.forEach { commit ->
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
                    synchronized(sessionLock) {
                        tracker.attachPersistedRowId(
                            sessionId = commit.sessionId,
                            rowId = savedId,
                            savedDurationMs = commit.listenedDurationMs,
                        )
                    }
                    if (commit.isNewScrobble) {
                        LivePlaybackMonitor.incrementSessionScrobble()
                        if (trackingPrefs.autoFetchArtwork) {
                            triggerMetadataEnrichmentAsync(
                                artistName = commit.artistName,
                                trackTitle = commit.trackTitle,
                                currentCoverPath = commit.coverArtPath,
                                currentArtistImagePath = commit.artistImagePath,
                                currentAlbumName = commit.albumName,
                                currentGenreTag = commit.genreTag
                                    ?: SpotifyHistoryParser.inferGenre(commit.artistName, commit.trackTitle),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun triggerMetadataEnrichmentAsync(
        artistName: String,
        trackTitle: String,
        currentCoverPath: String?,
        currentArtistImagePath: String?,
        currentAlbumName: String,
        currentGenreTag: String,
    ) {
        serviceScope.launch {
            val enriched = runCatching {
                vaultRepo.enrichTrackAndArtist(
                    artistName = artistName,
                    trackTitle = trackTitle,
                    currentCoverPath = currentCoverPath,
                    currentArtistImagePath = currentArtistImagePath,
                    currentAlbumName = currentAlbumName,
                    currentGenreTag = currentGenreTag,
                    forceRefresh = false,
                )
            }.getOrNull() ?: return@launch

            if (enriched.coverArtPath == null && enriched.artistPortraitPath == null && enriched.albumName == null) {
                return@launch
            }

            synchronized(sessionLock) {
                tracker.updateActiveArtwork(
                    artistName = artistName,
                    trackTitle = trackTitle,
                    coverArtPath = enriched.coverArtPath,
                    artistImagePath = enriched.artistPortraitPath,
                )
            }

            val currentLive = LivePlaybackMonitor.nowPlaying.value
            if (currentLive != null && currentLive.artistName.equals(artistName, ignoreCase = true)) {
                val sameTrack = currentLive.trackTitle.equals(trackTitle, ignoreCase = true)
                LivePlaybackMonitor.updateNowPlaying(
                    currentLive.copy(
                        artistImagePath = enriched.artistPortraitPath ?: currentLive.artistImagePath,
                        coverArtPath = if (sameTrack) enriched.coverArtPath ?: currentLive.coverArtPath else currentLive.coverArtPath,
                        albumName = if (sameTrack && !enriched.albumName.isNullOrBlank()) enriched.albumName else currentLive.albumName,
                    ),
                )
            }
        }
    }

    private fun isPackageTracked(pkg: String): Boolean {
        if (pkg.isBlank() || pkg == packageName) return false
        val prefs = trackingPrefs
        return MusicAppFilter.isPackageAllowed(
            packageName = pkg,
            isAndroidAudioCategory = isAndroidAudioCategory(pkg),
            userAllowedPackages = prefs.userAllowedPackages,
            userBlockedPackages = prefs.userBlockedPackages,
        )
    }

    private fun isAndroidAudioCategory(pkg: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching {
            val appInfo = packageManager.getApplicationInfo(pkg, 0)
            appInfo.category == ApplicationInfo.CATEGORY_AUDIO
        }.getOrDefault(false)
    }

    private fun recordSeenPackageAsync(pkg: String) {
        if (pkg.isBlank() || pkg == packageName) return
        if (recordedPackages.add(pkg)) {
            serviceScope.launch {
                runCatching { themePrefs.recordSeenMediaPackage(pkg) }
            }
        }
    }

    private fun extractLivePositionMs(state: PlaybackState?, durationMs: Long): Long? {
        if (state == null) return null
        val base = state.position
        if (base < 0L || base == PlaybackState.PLAYBACK_POSITION_UNKNOWN) return null
        val projected = if (state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0L) {
            val elapsed = (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime).coerceAtLeast(0L)
            val speed = if (state.playbackSpeed > 0f) state.playbackSpeed else 1f
            base + (elapsed * speed).toLong()
        } else {
            base
        }
        return if (durationMs > 0L) {
            projected.coerceIn(0L, durationMs)
        } else {
            projected.coerceAtLeast(0L)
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

        val coverBitmap = extractBitmapFromNotification(notification)
        return NotificationMediaHint(
            packageName = sbn.packageName,
            title = title,
            artist = rawText,
            album = subText,
            coverBitmap = coverBitmap,
            isTransportMedia = hasMediaSession || notification.category == Notification.CATEGORY_TRANSPORT,
        )
    }

    private fun extractBitmapFromNotification(notification: Notification): Bitmap? {
        val extras = notification.extras
        val candidates = mutableListOf<Bitmap>()

        val extraPicture = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras?.getParcelable(Notification.EXTRA_PICTURE, Bitmap::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras?.getParcelable(Notification.EXTRA_PICTURE)
        }
        if (extraPicture != null && !extraPicture.isRecycled) candidates.add(extraPicture)

        val largeIcon = notification.getLargeIcon()
        if (largeIcon != null) {
            val drawable = runCatching { largeIcon.loadDrawable(applicationContext) }.getOrNull()
            drawableToBitmap(drawable)?.let { candidates.add(it) }
        }

        @Suppress("DEPRECATION")
        val legacyLarge = extras?.getParcelable<Bitmap>(Notification.EXTRA_LARGE_ICON)
        if (legacyLarge != null && !legacyLarge.isRecycled) candidates.add(legacyLarge)

        return pickLargestValidBitmap(candidates)
    }

    private fun collectCandidateBitmaps(
        metadata: MediaMetadata?,
        matchingNotificationBitmap: Bitmap?,
    ): List<Bitmap> {
        val list = mutableListOf<Bitmap>()
        if (metadata != null) {
            metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)?.let { list.add(it) }
            metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)?.let { list.add(it) }
            metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)?.let { list.add(it) }
        }
        if (matchingNotificationBitmap != null) {
            list.add(matchingNotificationBitmap)
        }
        return list
    }

    private fun pickLargestValidBitmap(candidates: List<Bitmap>): Bitmap? {
        return candidates
            .filter { artworkCache.isValidArtworkBitmap(it) }
            .maxByOrNull { it.width.toLong() * it.height.toLong() }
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
        val mapped = MusicAppFilter.friendlyAppName(packageName)
        val fallbackSuffix = packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        if (mapped != fallbackSuffix) return mapped
        return runCatching {
            val appInfo = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        }.getOrDefault(mapped)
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
