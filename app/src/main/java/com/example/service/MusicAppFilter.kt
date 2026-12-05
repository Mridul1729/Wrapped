package com.example.service

import java.util.Locale

object MusicAppFilter {

    /**
     * Explicit music streaming and local audio player packages allowed by default.
     */
    val KNOWN_MUSIC_PACKAGES: Set<String> = setOf(
        // Major streaming services
        "com.spotify.music",
        "com.spotify.lite",
        "com.google.android.apps.youtube.music",
        "app.revanced.android.apps.youtube.music",
        "com.vanced.android.apps.youtube.music",
        "com.apple.android.music",
        "com.amazon.mp3",
        "com.soundcloud.android",
        "com.aspiro.tidal",
        "deezer.android.app",
        "com.pandora.android",
        "com.qobuz.music",
        "com.napster.android",
        "com.bandcamp.android",
        "com.audiomack",
        "com.anghami",
        "com.boomplay.music",
        "com.clearchannel.iheartradio.controller",
        "com.shazam.android",
        "com.jio.media.jiobeats",
        "com.bsbportal.music",
        "com.gaana",
        "com.hungama.myplay.activity",
        "com.moonvideo.android.resso",
        "ru.yandex.music",
        "com.tencent.qqmusic",
        "com.netease.cloudmusic",
        "com.skysoft.kkbox.android",
        // Open-source YouTube Music / streaming clients
        "com.zionhuang.music",
        "it.fast4x.rimusic",
        "com.vfsfitvnm.vimusic",
        "com.dd3boh.outertune",
        "com.metrolist.music",
        "com.malopieds.innertune",
        "app.kreate.android",
        "com.shadow.blackhole",
        "oss.krtirtho.spotube",
        "com.anandnet.harmonymusic",
        "com.rafi.gyawun",
        "com.weberdo.apps.serviceinfo",
        // OEM & popular local music players
        "tv.plex.labs.plexamp",
        "com.sec.android.app.music",
        "com.miui.player",
        "com.heytap.music",
        "com.oppo.music",
        "com.oneplus.music",
        "com.android.bbkmusic",
        "com.huawei.music",
        "com.sonyericsson.music",
        "com.motorola.motoaudio",
        "com.maxmpz.audioplayer",
        "in.krosbits.musicolet",
        "code.name.monkey.retromusic",
        "io.github.muntashirakon.music",
        "com.piyush.music",
        "org.oxycblt.auxio",
        "org.akanework.gramophone",
        "com.moriafly.saltplayer",
        "com.msob7y.namida",
        "app.symfonik.music.player",
        "com.kodarkooperativet.blackplayerfree",
        "com.kodarkooperativet.blackplayerex",
        "com.rhmsoft.pulsar",
        "com.rhmsoft.pulsar.pro",
        "com.kabouzeid.gramophone",
        "com.aimp.player",
        "com.foobar2000.foobar2000",
        "com.ventismedia.android.mediamonkey",
        "com.neutroncode.mp",
        "com.neutroncode.mpeval",
        "com.extreamsd.usbaudioplayerpro",
        "com.simplecity.amp_pro",
        "com.simplecityapps.shuttle",
        "com.dywx.larkplayer",
        "com.jetappfactory.jetaudio",
        "com.jetappfactory.jetaudioplus",
        "gonemad.gmmp",
        "ch.blinkenlights.android.vanilla",
        "com.shaiban.audioplayer.mplayer",
        "io.stellio.music",
        "com.hiby.music",
        "com.fiio.music",
        "org.jellyfin.mobile",
        "com.cappielloantonio.tempo",
        "com.subsonic.androidapp",
        "com.frolo.muse",
        "com.musicplayer.player.mp3player.white",
        "media.music.musicplayer",
        "com.google.android.music",
    )

    private val BLOCKED_EXACT_PACKAGES: Set<String> = setOf(
        // Browsers
        "com.android.chrome",
        "com.chrome.beta",
        "com.chrome.dev",
        "com.chrome.canary",
        "org.chromium.webview_shell",
        "org.mozilla.firefox",
        "org.mozilla.firefox_beta",
        "org.mozilla.fenix",
        "org.mozilla.focus",
        "com.brave.browser",
        "com.brave.browser_beta",
        "com.microsoft.emmx",
        "com.sec.android.app.sbrowser",
        "com.opera.browser",
        "com.opera.mini.native",
        "com.opera.gx",
        "com.duckduckgo.mobile.android",
        "com.vivaldi.browser",
        "com.kiwibrowser.browser",
        "com.UCMobile.intl",
        "mark.via.gp",
        "org.torproject.torbrowser",
        "company.thebrowser.arc",
        "com.ecosia.android",
        "com.yandex.browser",
        "com.mi.globalbrowser",
        "com.heytap.browser",
        "com.vivo.browser",
        // Video / OTT / Regular YouTube (user can opt-in regular YouTube manually in Vault)
        "com.google.android.youtube",
        "app.revanced.android.youtube",
        "com.netflix.mediaclient",
        "com.amazon.avod.thirdpartyclient",
        "in.startv.hotstar",
        "com.disney.disneyplus",
        "com.jio.media.ondemand",
        "com.sonyliv",
        "com.graymatrix.did",
        "com.mxtech.videoplayer.ad",
        "com.mxtech.videoplayer.pro",
        "org.videolan.vlc",
        "tv.twitch.android.app",
        "com.crunchyroll.crunchyroid",
        "com.hulu.plus",
        "com.wbd.stream",
        "com.vimeo.android.videoapp",
        // Social / Messaging
        "com.instagram.android",
        "com.instagram.barcelona",
        "com.facebook.katana",
        "com.facebook.lite",
        "com.facebook.orca",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "org.telegram.messenger",
        "org.thunderdog.challegram",
        "com.snapchat.android",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.reddit.frontpage",
        "com.twitter.android",
        "com.discord",
        "com.pinterest",
        "com.linkedin.android",
        // Comms / System / Podcasts / Audiobooks
        "us.zoom.videomeetings",
        "com.microsoft.teams",
        "com.google.android.apps.tachyon",
        "com.google.android.apps.meetings",
        "com.skype.raider",
        "com.google.android.dialer",
        "com.android.dialer",
        "com.android.server.telecom",
        "com.google.android.apps.photos",
        "com.sec.android.gallery3d",
        "com.google.android.deskclock",
        "com.sec.android.app.clockpackage",
        "com.audible.application",
        "au.com.shiftyjelly.pocketcasts",
        "com.google.android.apps.podcasts",
        "fm.castbox.audiobook.radio.podcast",
        "de.danoeh.antennapod",
        "com.google.android.apps.recorder",
    )

    private val BLOCKED_PACKAGE_KEYWORDS: List<String> = listOf(
        "chrome",
        "browser",
        "firefox",
        "fenix",
        "webview",
        "opera",
        "vivaldi",
        "duckduckgo",
        "whatsapp",
        "telegram",
        "instagram",
        "facebook",
        "tiktok",
        "snapchat",
        "discord",
        "dialer",
        "telecom",
        "incallui",
        "camera",
        "gallery",
        "recorder",
        "clock",
        "podcast",
        "audiobook",
        "videoplayer",
        "screenrecord",
        "filemanager",
        "files",
        "docs.editors",
        "meeting",
    )

    private val NON_SONG_TITLES: Set<String> = setOf(
        "advertisement",
        "ad",
        "spotify",
        "spotify advertisement",
        "sponsored",
        "learn more",
        "youtube music",
        "apple music",
        "loading",
        "loading...",
        "buffering",
        "buffering...",
        "unknown",
        "unknown title",
        "audio",
        "voice message",
        "voice note",
        "call in progress",
        "incoming call",
        "outgoing call",
        "recording",
    )

    fun isPackageAllowed(
        packageName: String,
        isAndroidAudioCategory: Boolean = false,
        userAllowedPackages: Set<String> = emptySet(),
        userBlockedPackages: Set<String> = emptySet(),
    ): Boolean {
        val pkg = packageName.trim().lowercase(Locale.US)
        if (pkg.isBlank()) return false

        // Explicit user overrides always win
        if (userBlockedPackages.any { it.equals(pkg, ignoreCase = true) }) return false
        if (userAllowedPackages.any { it.equals(pkg, ignoreCase = true) }) return true

        // Block known non-music apps (Chrome, browsers, social, video, calls, etc.)
        if (isDefaultBlockedPackage(pkg)) return false

        // Allow known music streaming & local music player apps
        if (KNOWN_MUSIC_PACKAGES.any { it.equals(pkg, ignoreCase = true) }) return true

        // Allow unlisted apps declared as CATEGORY_AUDIO by Android (API 26+)
        if (isAndroidAudioCategory) return true

        // Allow clearly named third-party music players not caught by blocklist
        if (pkg.contains("musicplayer") || pkg.contains("audioplayer") || pkg.endsWith(".music")) {
            return true
        }

        return false
    }

    fun isDefaultBlockedPackage(packageName: String): Boolean {
        val pkg = packageName.trim().lowercase(Locale.US)
        if (pkg in BLOCKED_EXACT_PACKAGES) return true
        return BLOCKED_PACKAGE_KEYWORDS.any { pkg.contains(it) }
    }

    fun isBrowserOrNonMusicRecord(sourcePackage: String, sourceApp: String): Boolean {
        if (sourcePackage.isNotBlank() && isDefaultBlockedPackage(sourcePackage)) return true
        val label = sourceApp.trim().lowercase(Locale.US)
        return label in setOf(
            "chrome",
            "firefox",
            "brave",
            "edge",
            "opera",
            "samsung internet",
            "browser",
            "instagram",
            "whatsapp",
            "telegram",
            "tiktok",
            "facebook",
            "discord",
            "reddit",
            "netflix",
        )
    }

    fun isLikelyNonSong(title: String, artist: String): Boolean {
        val normTitle = title.trim().lowercase(Locale.US)
        val normArtist = artist.trim().lowercase(Locale.US)
        if (normTitle.isBlank()) return true
        if (normTitle in NON_SONG_TITLES) return true
        if (normTitle.startsWith("http://") || normTitle.startsWith("https://") || normTitle.startsWith("www.")) {
            return true
        }
        if (normArtist == "advertisement" || normArtist == "sponsored") return true
        if (normTitle.startsWith("whatsapp audio") || normTitle.startsWith("ptt-") || normTitle.startsWith("aud-20")) {
            return true
        }
        // Generic website / tab titles commonly emitted by browsers
        if (normTitle.endsWith(" - google chrome") || normTitle.endsWith(" - youtube")) {
            return true
        }
        return false
    }

    fun friendlyAppName(packageName: String): String {
        val pkg = packageName.lowercase(Locale.US)
        return when {
            pkg == "com.spotify.lite" -> "Spotify Lite"
            pkg.contains("spotify") -> "Spotify"
            pkg.contains("youtube.music") -> "YouTube Music"
            pkg.contains("innertune") || pkg == "com.zionhuang.music" -> "InnerTune"
            pkg.contains("rimusic") -> "RiMusic"
            pkg.contains("outertune") -> "OuterTune"
            pkg.contains("metrolist") -> "Metrolist"
            pkg.contains("vimusic") -> "ViMusic"
            pkg.contains("spotube") -> "Spotube"
            pkg.contains("youtube") -> "YouTube"
            pkg.contains("apple.android.music") -> "Apple Music"
            pkg.contains("aspiro.tidal") || pkg.contains("tidal") -> "TIDAL"
            pkg.contains("soundcloud") -> "SoundCloud"
            pkg.contains("deezer") -> "Deezer"
            pkg.contains("jio.media.jiobeats") || pkg.contains("jiosaavn") -> "JioSaavn"
            pkg.contains("gaana") -> "Gaana"
            pkg.contains("bsbportal.music") || pkg.contains("wynk") -> "Wynk Music"
            pkg.contains("amazon.mp3") -> "Amazon Music"
            pkg.contains("plexamp") -> "Plexamp"
            pkg.contains("maxmpz.audioplayer") -> "Poweramp"
            pkg.contains("musicolet") -> "Musicolet"
            pkg.contains("retromusic") -> "Retro Music"
            pkg.contains("piyush.music") -> "Oto Music"
            pkg.contains("auxio") -> "Auxio"
            pkg.contains("sec.android.app.music") -> "Samsung Music"
            pkg.contains("miui.player") -> "Mi Music"
            pkg.contains("blackplayer") -> "BlackPlayer"
            pkg.contains("pulsar") -> "Pulsar"
            pkg.contains("aimp") -> "AIMP"
            pkg.contains("foobar2000") -> "foobar2000"
            pkg.contains("chrome") -> "Chrome"
            pkg.contains("firefox") || pkg.contains("fenix") -> "Firefox"
            pkg.contains("brave") -> "Brave"
            pkg.contains("emmx") -> "Edge"
            pkg.contains("sbrowser") -> "Samsung Internet"
            pkg.contains("opera") -> "Opera"
            pkg.contains("instagram") -> "Instagram"
            pkg.contains("whatsapp") -> "WhatsApp"
            pkg.contains("telegram") -> "Telegram"
            else -> packageName.substringAfterLast('.').replaceFirstChar { it.uppercase() }
        }
    }
}
