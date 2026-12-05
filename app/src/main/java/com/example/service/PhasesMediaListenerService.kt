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
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.data.ThemePreferencesRepository
import com.example.data.TrackingPreferences
import com.example.data.local.ArtworkCacheManager
import com.example.data.local.ListeningVaultRepository
import com.example.data.local.MusicMetadataEnricher
import com.example.data.local.PhasesDatabase
import com.example.data.local.SpotifyHistoryParser
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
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

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            Log.w(TAG, "Recovered from background listener error", throwable)
        }
    }
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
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
    private val notificationHintsByPackage = LinkedHashMap<String, NotificationMediaHint>()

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
        safeRun("onActiveSessionsChanged") {
            syncControllers(controllers.orEmpty())
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        safeRun("onListenerConnected") {
            startObservingTrackingPreferences()
            scanActiveNotifications()
            val manager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager ?: return@safeRun
            sessionManager = manager
            val component = LivePlaybackMonitor.listenerComponentName(this)
            try {
                manager.addOnActiveSessionsChangedListener(sessionsListener, component, mainHandler)
                syncControllers(manager.getActiveSessions(component))
            } catch (_: SecurityException) {
                LivePlaybackMonitor.updateNowPlaying(null)
            }
            startHeartbeatLoop()
        }
    }

    override fun onListenerDisconnected() {
        safeRun("onListenerDisconnected") {
            heartbeatJob?.cancel()
            prefsJob?.cancel()
            clearControllers()
            try {
                sessionManager?.removeOnActiveSessionsChangedListener(sessionsListener)
            } catch (_: Throwable) {
            }
            flushSessionOnClear()
            LivePlaybackMonitor.updateNowPlaying(null)
        }
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        safeRun("onDestroy") {
            heartbeatJob?.cancel()
            prefsJob?.cancel()
            clearControllers()
            clearNotificationHints()
            flushSessionOnClear()
            serviceScope.cancel()
        }
        super.onDestroy()
    }

    private fun startObservingTrackingPreferences() {
        prefsJob?.cancel()
        prefsJob = serviceScope.launch {
            trackingPrefs = runCatching { themePrefs.getTrackingPreferencesSnapshot() }
                .getOrDefault(TrackingPreferences())
            mainHandler.post { safeRun("reEvaluateInit") { reEvaluateActiveControllers() } }
            themePrefs.trackingPreferences.collect { updated ->
                trackingPrefs = updated
                mainHandler.post { safeRun("reEvaluateUpdate") { reEvaluateActiveControllers() } }
            }
        }
    }

    private fun reEvaluateActiveControllers() {
        val activeSessionPkg = synchronized(sessionLock) { tracker.activeSessionSnapshot()?.sourcePackage }
        if (activeSessionPkg != null && !isPackageTracked(activeSessionPkg)) {
            flushSessionOnClear()
            LivePlaybackMonitor.updateNowPlaying(null)
        }
        val controllersSnapshot = synchronized(sessionLock) {
            activeControllers.values.map { it.first }
        }
        val allowed = controllersSnapshot.filter { ctrl ->
            val pkg = runCatching { ctrl.packageName }.getOrNull() ?: return@filter false
            isPackageTracked(pkg)
        }
        val preferred = allowed.firstOrNull { ctrl ->
            safePlaybackState(ctrl)?.state == PlaybackState.STATE_PLAYING
        } ?: allowed.firstOrNull()

        if (preferred != null && safePlaybackState(preferred)?.state == PlaybackState.STATE_PLAYING) {
            publishControllerState(preferred)
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        safeRun("onNotificationPosted") {
            if (sbn == null) return@safeRun
            val pkg = sbn.packageName ?: return@safeRun
            if (pkg == packageName) return@safeRun

            val meta = extractNotificationTextOnly(sbn) ?: return@safeRun
            recordSeenPackageAsync(pkg)

            // Skip bitmap decoding completely for blocked/non-music apps (Chrome, social, video, etc.)
            if (!isPackageTracked(pkg)) {
                synchronized(sessionLock) {
                    notificationHintsByPackage.remove(pkg)
                }
                return@safeRun
            }

            val notification = sbn.notification
            serviceScope.launch {
                val coverBitmap = notification?.let { extractBitmapFromNotification(it) }
                val hint = NotificationMediaHint(
                    packageName = pkg,
                    title = meta.title,
                    artist = meta.artist,
                    album = meta.album,
                    coverBitmap = coverBitmap,
                    isTransportMedia = meta.isTransportMedia,
                )
                putNotificationHint(pkg, hint)

                val matchingController = synchronized(sessionLock) { activeControllers[pkg]?.first }
                if (matchingController != null) {
                    publishControllerState(matchingController)
                } else if (hint.isTransportMedia) {
                    val otherControllers = synchronized(sessionLock) {
                        activeControllers.values.map { it.first }.filter {
                            runCatching { it.packageName }.getOrNull() != pkg
                        }
                    }
                    val anotherPlaying = otherControllers.any { ctrl ->
                        val otherPkg = runCatching { ctrl.packageName }.getOrNull() ?: return@any false
                        isPackageTracked(otherPkg) &&
                            safePlaybackState(ctrl)?.state == PlaybackState.STATE_PLAYING
                    }
                    if (!anotherPlaying) {
                        publishNotificationFallback(hint)
                    }
                }
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        safeRun("onNotificationRemoved") {
            val pkg = sbn?.packageName ?: return@safeRun
            synchronized(sessionLock) {
                notificationHintsByPackage.remove(pkg)
            }
            val activeSession = synchronized(sessionLock) { tracker.activeSessionSnapshot() }
            val controller = synchronized(sessionLock) { activeControllers[pkg]?.first }
            val stillPlaying = controller != null &&
                safePlaybackState(controller)?.state == PlaybackState.STATE_PLAYING
            if (activeSession?.sourcePackage == pkg && !stillPlaying) {
                flushSessionOnClear()
                LivePlaybackMonitor.updateNowPlaying(null)
            }
        }
    }

    private fun scanActiveNotifications() {
        val current = runCatching { activeNotifications }.getOrNull() ?: return
        current.forEach { sbn ->
            safeRun("scanActiveNotification") {
                val pkg = sbn?.packageName ?: return@safeRun
                if (pkg == packageName) return@safeRun
                val meta = extractNotificationTextOnly(sbn) ?: return@safeRun
                recordSeenPackageAsync(pkg)
                if (isPackageTracked(pkg)) {
                    val notification = sbn.notification
                    serviceScope.launch {
                        val bmp = notification?.let { extractBitmapFromNotification(it) }
                        putNotificationHint(
                            pkg,
                            NotificationMediaHint(
                                packageName = pkg,
                                title = meta.title,
                                artist = meta.artist,
                                album = meta.album,
                                coverBitmap = bmp,
                                isTransportMedia = meta.isTransportMedia,
                            ),
                        )
                    }
                }
            }
        }
    }

    private fun startHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = serviceScope.launch {
            while (isActive) {
                delay(5_000L)
                try {
                    val now = System.currentTimeMillis()
                    val activeBefore = synchronized(sessionLock) { tracker.activeSessionSnapshot() } ?: continue

                    if (!isPackageTracked(activeBefore.sourcePackage)) {
                        val flushCommits = synchronized(sessionLock) { tracker.onSessionCleared(now) }
                        persistCommits(flushCommits)
                        LivePlaybackMonitor.updateNowPlaying(null)
                        continue
                    }

                    val controller = synchronized(sessionLock) {
                        activeControllers[activeBefore.sourcePackage]?.first
                    }
                    val state = controller?.let { safePlaybackState(it) }
                    val livePositionMs = if (state != null && state.state == PlaybackState.STATE_PLAYING) {
                        extractLivePositionMs(state, activeBefore.trackLengthMs)
                    } else {
                        null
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
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(TAG, "Heartbeat tick error recovered", t)
                }
            }
        }
    }

    private fun syncControllers(controllers: List<MediaController>) {
        clearControllers()
        val registered = mutableMapOf<String, Pair<MediaController, MediaController.Callback>>()
        val allowedControllers = mutableListOf<MediaController>()

        controllers.forEach { controller ->
            val pkg = runCatching { controller.packageName }.getOrNull() ?: return@forEach
            if (pkg.isBlank() || pkg == packageName) return@forEach
            recordSeenPackageAsync(pkg)
            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    safeRun("onMetadataChanged") { publishControllerState(controller) }
                }

                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    safeRun("onPlaybackStateChanged") { publishControllerState(controller) }
                }
            }
            val didRegister = runCatching {
                controller.registerCallback(callback, mainHandler)
                true
            }.getOrDefault(false)
            if (didRegister) {
                registered[pkg] = controller to callback
                if (isPackageTracked(pkg)) {
                    allowedControllers.add(controller)
                }
            }
        }

        synchronized(sessionLock) {
            activeControllers.putAll(registered)
        }

        val preferred = allowedControllers.firstOrNull {
            safePlaybackState(it)?.state == PlaybackState.STATE_PLAYING
        } ?: allowedControllers.firstOrNull()

        if (preferred != null) {
            publishControllerState(preferred)
        } else {
            flushSessionOnClear()
            LivePlaybackMonitor.updateNowPlaying(null)
        }
    }

    private fun clearControllers() {
        val toUnregister = synchronized(sessionLock) {
            val copy = activeControllers.values.toList()
            activeControllers.clear()
            copy
        }
        toUnregister.forEach { (controller, callback) ->
            runCatching { controller.unregisterCallback(callback) }
        }
    }

    private fun publishControllerState(controller: MediaController) {
        val pkg = runCatching { controller.packageName }.getOrNull() ?: return
        if (pkg.isBlank() || pkg == packageName) return
        recordSeenPackageAsync(pkg)

        if (!isPackageTracked(pkg)) {
            val activePkg = synchronized(sessionLock) { tracker.activeSessionSnapshot()?.sourcePackage }
            if (activePkg == pkg) {
                flushSessionOnClear()
                LivePlaybackMonitor.updateNowPlaying(null)
            }
            return
        }

        val playbackState = safePlaybackState(controller)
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
        val metadata = safeMetadata(controller)

        val rawTitle = runCatching {
            metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        }.getOrNull() ?: hint?.title ?: return
        val matchingHint = hint?.takeIf { MediaMetadataSanitizer.titlesMatch(it.title, rawTitle) }

        val rawArtist = runCatching {
            metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_AUTHOR)
        }.getOrNull() ?: matchingHint?.artist ?: "Unknown Artist"

        val rawAlbum = runCatching {
            metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)
        }.getOrNull() ?: matchingHint?.album ?: "Single"

        val cleaned = MediaMetadataSanitizer.clean(rawTitle, rawArtist, rawAlbum)
        if (MusicAppFilter.isLikelyNonSong(cleaned.trackTitle, cleaned.artistName)) {
            return
        }

        val genre = runCatching { metadata?.getString(MediaMetadata.METADATA_KEY_GENRE) }
            .getOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        val durationMs = runCatching { metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) }
            .getOrNull()
            ?.takeIf { it > 0L }
            ?: 0L
        val livePos = extractLivePositionMs(playbackState, durationMs)
        val appLabel = resolveAppLabel(pkg)

        val artUriString = runCatching {
            metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_ART_URI)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI)
        }.getOrNull()
        val hintBitmap = matchingHint?.coverBitmap

        serviceScope.launch {
            val candidateBitmaps = collectCandidateBitmaps(metadata, hintBitmap)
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
                val savedId = runCatching {
                    vaultRepo.upsertTrackedSession(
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
                }.onFailure { t ->
                    Log.w(TAG, "Failed persisting session commit", t)
                }.getOrNull()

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

    private fun putNotificationHint(pkg: String, hint: NotificationMediaHint) {
        synchronized(sessionLock) {
            notificationHintsByPackage.remove(pkg)
            notificationHintsByPackage[pkg] = hint
            while (notificationHintsByPackage.size > MAX_CACHED_HINTS) {
                val oldestKey = notificationHintsByPackage.entries.firstOrNull()?.key ?: break
                notificationHintsByPackage.remove(oldestKey)
            }
        }
    }

    private fun clearNotificationHints() {
        synchronized(sessionLock) {
            notificationHintsByPackage.clear()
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

    private fun safePlaybackState(controller: MediaController): PlaybackState? {
        return runCatching { controller.playbackState }.getOrNull()
    }

    private fun safeMetadata(controller: MediaController): MediaMetadata? {
        return runCatching { controller.metadata }.getOrNull()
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

    private fun extractNotificationTextOnly(sbn: StatusBarNotification): NotificationTextMeta? {
        return runCatching {
            val notification = sbn.notification ?: return@runCatching null
            val extras = notification.extras ?: return@runCatching null
            val template = extras.getString(Notification.EXTRA_TEMPLATE) ?: ""
            val hasMediaSession = extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
            val isTransport = notification.category == Notification.CATEGORY_TRANSPORT ||
                template.contains("MediaStyle", ignoreCase = true) ||
                hasMediaSession

            if (!isTransport) return@runCatching null

            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
                ?.takeIf { it.isNotBlank() }
            val rawText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
                ?.takeIf { it.isNotBlank() }
            val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim()
                ?.takeIf { it.isNotBlank() }

            NotificationTextMeta(
                title = title,
                artist = rawText,
                album = subText,
                isTransportMedia = hasMediaSession || notification.category == Notification.CATEGORY_TRANSPORT,
            )
        }.getOrNull()
    }

    private fun extractBitmapFromNotification(notification: Notification): Bitmap? {
        return runCatching {
            val extras = notification.extras
            val candidates = mutableListOf<Bitmap>()

            val extraPicture = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    extras?.getParcelable(Notification.EXTRA_PICTURE, Bitmap::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    extras?.getParcelable(Notification.EXTRA_PICTURE)
                }
            }.getOrNull()
            if (extraPicture != null && !extraPicture.isRecycled) candidates.add(extraPicture)

            val largeIcon = runCatching { notification.getLargeIcon() }.getOrNull()
            if (largeIcon != null) {
                val drawable = runCatching { largeIcon.loadDrawable(applicationContext) }.getOrNull()
                drawableToBoundedBitmap(drawable)?.let { candidates.add(it) }
            }

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                val legacyLarge = runCatching {
                    extras?.getParcelable<Bitmap>(Notification.EXTRA_LARGE_ICON)
                }.getOrNull()
                if (legacyLarge != null && !legacyLarge.isRecycled) candidates.add(legacyLarge)
            }

            val best = pickLargestValidBitmap(candidates) ?: return@runCatching null
            artworkCache.toBoundedSoftwareCopy(best, maxSizePx = MAX_HINT_BITMAP_PX)
        }.getOrNull()
    }

    private fun collectCandidateBitmaps(
        metadata: MediaMetadata?,
        matchingNotificationBitmap: Bitmap?,
    ): List<Bitmap> {
        val list = mutableListOf<Bitmap>()
        if (metadata != null) {
            runCatching { metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) }.getOrNull()?.let { list.add(it) }
            runCatching { metadata.getBitmap(MediaMetadata.METADATA_KEY_ART) }.getOrNull()?.let { list.add(it) }
            runCatching { metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON) }.getOrNull()?.let { list.add(it) }
        }
        if (matchingNotificationBitmap != null && !matchingNotificationBitmap.isRecycled) {
            list.add(matchingNotificationBitmap)
        }
        return list
    }

    private fun pickLargestValidBitmap(candidates: List<Bitmap>): Bitmap? {
        return candidates
            .filter { runCatching { artworkCache.isValidArtworkBitmap(it) }.getOrDefault(false) }
            .maxByOrNull { runCatching { it.width.toLong() * it.height.toLong() }.getOrDefault(0L) }
    }

    private fun drawableToBoundedBitmap(drawable: Drawable?): Bitmap? {
        if (drawable == null) return null
        return runCatching {
            if (drawable is BitmapDrawable) {
                val existing = drawable.bitmap
                if (existing != null && !existing.isRecycled) {
                    return@runCatching artworkCache.toBoundedSoftwareCopy(existing, MAX_HINT_BITMAP_PX)
                }
            }
            val rawW = drawable.intrinsicWidth.takeIf { it > 0 } ?: 256
            val rawH = drawable.intrinsicHeight.takeIf { it > 0 } ?: 256
            val maxDim = maxOf(rawW, rawH)
            val scale = if (maxDim > MAX_HINT_BITMAP_PX) MAX_HINT_BITMAP_PX.toFloat() / maxDim.toFloat() else 1f
            val width = (rawW * scale).toInt().coerceIn(1, MAX_HINT_BITMAP_PX)
            val height = (rawH * scale).toInt().coerceIn(1, MAX_HINT_BITMAP_PX)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            bitmap
        }.getOrNull()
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

    private inline fun safeRun(tag: String, block: () -> Unit) {
        try {
            block()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Recovered in $tag", t)
        }
    }

    private data class NotificationTextMeta(
        val title: String?,
        val artist: String?,
        val album: String?,
        val isTransportMedia: Boolean,
    )

    private data class NotificationMediaHint(
        val packageName: String,
        val title: String?,
        val artist: String?,
        val album: String?,
        val coverBitmap: Bitmap?,
        val isTransportMedia: Boolean,
    )

    companion object {
        private const val TAG = "PhasesMediaListener"
        private const val MAX_CACHED_HINTS = 8
        private const val MAX_HINT_BITMAP_PX = 512
    }
}
