package br.com.pedroflix.tv.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy

data class TrackOption(val groupIndex: Int, val trackIndex: Int, val label: String, val selected: Boolean)

data class PlayerStatus(
    val isBuffering: Boolean = false,
    val isPlaying: Boolean = false,
    val isLive: Boolean = false,
    val timeshiftAvailable: Boolean = false,
    val liveOffsetMs: Long = C.TIME_UNSET
)

class PedroflixPlayer(context: Context) {
    private data class HttpProfile(
        val name: String,
        val userAgent: String,
        val sendWebOrigin: Boolean = false
    )

    private data class PlaybackAttempt(val url: String, val profile: HttpProfile)

    private val httpProfiles = listOf(
        // The audited Nodecast fork uses this profile by default. Some IPTV gateways reject
        // unknown application user agents even when the account itself is valid.
        HttpProfile(
            "compatibilidade Chrome",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/123.0.0.0 Safari/537.36"
        ),
        HttpProfile("compatibilidade VLC", "VLC/3.0.20 LibVLC/3.0.20"),
        HttpProfile(
            "compatibilidade web",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/123.0.0.0 Safari/537.36",
            sendWebOrigin = true
        )
    )

    private var sendWebOrigin = false
    private var attempts: List<PlaybackAttempt> = emptyList()
    private var attemptIndex = 0
    private var currentTitle = ""
    private var requestedResumeMs = 0L
    private var retriedWithoutResume = false
    private var playAsLive = false

    private val loadControl = DefaultLoadControl.Builder()
        .setBufferDurationsMs(2_500, 15_000, 1_000, 2_000)
        .build()
    private val httpDataSourceFactory = DefaultHttpDataSource.Factory()
        .setUserAgent(httpProfiles.first().userAgent)
        .setDefaultRequestProperties(commonHeaders())
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(30_000)
    private val resolvingHttpFactory = ResolvingDataSource.Factory(httpDataSourceFactory) { dataSpec ->
        if (!sendWebOrigin || !dataSpec.uri.scheme.orEmpty().startsWith("http", ignoreCase = true)) {
            dataSpec
        } else {
            val origin = dataSpec.uri.let { uri ->
                val port = if (uri.port == -1) "" else ":${uri.port}"
                "${uri.scheme}://${uri.host}$port"
            }
            dataSpec.withAdditionalHeaders(mapOf("Origin" to origin, "Referer" to "$origin/"))
        }
    }
    private val mediaSourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(context, resolvingHttpFactory))
        .setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(3))
    val exoPlayer = ExoPlayer.Builder(context)
        .setLoadControl(loadControl)
        .setMediaSourceFactory(mediaSourceFactory)
        .build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
            videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_NETWORK)
        }

    fun play(url: String, title: String, resumeMs: Long = 0, isLive: Boolean = false) {
        currentTitle = title
        requestedResumeMs = resumeMs.coerceAtLeast(0L)
        retriedWithoutResume = false
        playAsLive = isLive
        attempts = PlaybackRequestPlanner.urls(url).flatMap { candidate ->
            httpProfiles.map { profile -> PlaybackAttempt(candidate, profile) }
        }
        attemptIndex = 0
        startAttempt(attempts.first(), requestedResumeMs)
    }

    fun status(): PlayerStatus = PlayerStatus(
        isBuffering = exoPlayer.playbackState == Player.STATE_BUFFERING,
        isPlaying = exoPlayer.isPlaying,
        isLive = exoPlayer.isCurrentMediaItemLive,
        timeshiftAvailable = exoPlayer.isCurrentMediaItemLive && exoPlayer.isCurrentMediaItemSeekable,
        liveOffsetMs = exoPlayer.currentLiveOffset
    )

    fun seekBackInLiveWindow() {
        if (exoPlayer.isCurrentMediaItemSeekable) {
            exoPlayer.seekTo((exoPlayer.currentPosition - 30_000L).coerceAtLeast(0L))
        }
    }

    fun seekToLive() = exoPlayer.seekToDefaultPosition()
    fun togglePlayPause() { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() }
    fun seekBy(deltaMs: Long) {
        if (!exoPlayer.isCurrentMediaItemSeekable) return
        val duration = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L }
        val destination = (exoPlayer.currentPosition + deltaMs).coerceAtLeast(0L)
        exoPlayer.seekTo(duration?.let(destination::coerceAtMost) ?: destination)
    }
    fun play() = exoPlayer.play()
    fun pause() = exoPlayer.pause()

    fun retry() {
        attemptIndex = 0
        retriedWithoutResume = false
        attempts.firstOrNull()?.let { startAttempt(it, requestedResumeMs) }
    }

    /**
     * Tries safe client-side compatibility alternatives while retaining one ExoPlayer instance.
     * No proxy or external retransmission is involved.
     */
    fun recoverFrom(error: PlaybackException): String? {
        val failure = error.httpFailure()
        if (failure?.responseCode == 416 && !retriedWithoutResume) {
            retriedWithoutResume = true
            attempts.getOrNull(attemptIndex)?.let { startAttempt(it, 0L) } ?: return null
            return "A posição salva foi recusada; reiniciando o conteúdo do início..."
        }
        // Retrying these responses would consume more account slots or hide an upstream outage.
        if (failure?.responseCode in listOf(401, 423, 429) ||
            failure?.responseCode?.let { it in 500..599 } == true
        ) return null

        val currentUrl = attempts.getOrNull(attemptIndex)?.url
        val nextIndex = when (failure?.responseCode) {
            // A different User-Agent cannot repair a missing endpoint; go straight to the
            // alternate Xtream live format (HLS <-> MPEG-TS), when one exists.
            400, 404, 405, 410, 415 -> attempts.indexOfFirstFrom(attemptIndex + 1) { it.url != currentUrl }
            else -> (attemptIndex + 1).takeIf { it < attempts.size } ?: -1
        }
        if (nextIndex !in attempts.indices) return null

        attemptIndex = nextIndex
        val resume = exoPlayer.currentPosition.takeIf { it > 0L } ?: requestedResumeMs
        val attempt = attempts[attemptIndex]
        startAttempt(attempt, resume)
        val format = Uri.parse(attempt.url).lastPathSegment
            ?.substringAfterLast('.', "")?.uppercase().orEmpty()
        return "O servidor recusou a tentativa anterior. Tentando ${attempt.profile.name}" +
            if (format.isBlank()) "..." else " em $format..."
    }

    fun describeError(error: PlaybackException): String {
        val httpFailure = error.httpFailure()
        return if (httpFailure != null) {
            val explanation = when (httpFailure.responseCode) {
                401, 403 -> "o servidor recusou as credenciais ou bloqueou este dispositivo"
                404, 410 -> "o conteúdo não existe mais ou a URL fornecida pelo servidor está incorreta"
                416 -> "o servidor recusou a posição de retomada solicitada"
                423, 429 -> "o limite de conexões da conta foi atingido"
                in 500..599 -> "o servidor IPTV está indisponível ou falhou ao abrir o stream"
                else -> "o servidor recusou a reprodução"
            }
            "Falha HTTP ${httpFailure.responseCode}: $explanation. " +
                "Foram testados formatos e cabeçalhos alternativos compatíveis."
        } else {
            "Não foi possível reproduzir (${error.errorCodeName}). " +
                "Verifique formato, rede e disponibilidade do stream."
        }
    }

    fun audioTracks(): List<TrackOption> = trackOptions(C.TRACK_TYPE_AUDIO)
    fun subtitleTracks(): List<TrackOption> = trackOptions(C.TRACK_TYPE_TEXT)

    fun selectAudio(option: TrackOption) = select(C.TRACK_TYPE_AUDIO, option)
    fun selectSubtitle(option: TrackOption?) {
        if (option == null) {
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        } else {
            select(C.TRACK_TYPE_TEXT, option)
        }
    }

    private fun trackOptions(type: Int): List<TrackOption> = exoPlayer.currentTracks.groups.mapIndexedNotNull { _, group ->
        if (group.type != type) null else group
    }.flatMap { group ->
        val groupIndex = exoPlayer.currentTracks.groups.indexOf(group)
        (0 until group.length).filter { group.isTrackSupported(it) }.map { index ->
            val format = group.getTrackFormat(index)
            TrackOption(
                groupIndex,
                index,
                format.label ?: format.language ?: if (type == C.TRACK_TYPE_AUDIO) "Faixa de áudio" else "Legenda",
                group.isTrackSelected(index)
            )
        }
    }

    private fun select(type: Int, option: TrackOption) {
        val group = exoPlayer.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(type, false)
            .setOverrideForType(androidx.media3.common.TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
    }

    private fun startAttempt(attempt: PlaybackAttempt, resumeMs: Long) {
        sendWebOrigin = attempt.profile.sendWebOrigin
        httpDataSourceFactory
            .setUserAgent(attempt.profile.userAgent)
            .setDefaultRequestProperties(commonHeaders())
        val builder = MediaItem.Builder()
            .setUri(attempt.url)
            .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder().setTitle(currentTitle).build())
        PlaybackRequestPlanner.mimeType(attempt.url)?.let(builder::setMimeType)
        if (playAsLive && resumeMs <= 0L) {
            exoPlayer.setMediaItem(builder.build())
        } else {
            exoPlayer.setMediaItem(builder.build(), resumeMs.coerceAtLeast(0L))
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    private fun commonHeaders() = mapOf(
        "Accept" to "*/*",
        "Accept-Language" to "pt-BR,pt;q=0.9,en;q=0.7"
    )

    private fun PlaybackException.httpFailure(): HttpDataSource.InvalidResponseCodeException? =
        generateSequence(cause) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()

    private inline fun <T> List<T>.indexOfFirstFrom(startIndex: Int, predicate: (T) -> Boolean): Int {
        for (index in startIndex until size) if (predicate(this[index])) return index
        return -1
    }

    fun release() = exoPlayer.release()
}

internal object PlaybackRequestPlanner {
    fun urls(original: String): List<String> {
        val result = linkedSetOf(original)
        val uri = runCatching { Uri.parse(original) }.getOrNull() ?: return result.toList()
        val segments = uri.pathSegments
        val liveIndex = segments.indexOf("live")
        if (liveIndex < 0 || segments.size < liveIndex + 4) return result.toList()

        val extension = segments.last().substringAfterLast('.', "").lowercase()
        val alternate = when (extension) {
            "ts" -> "m3u8"
            "m3u8" -> "ts"
            else -> null
        } ?: return result.toList()
        val encodedPath = uri.encodedPath ?: return result.toList()
        val alternatePath = encodedPath.substringBeforeLast('.') + ".$alternate"
        result += uri.buildUpon().encodedPath(alternatePath).build().toString()
        return result.toList()
    }

    fun mimeType(url: String): String? {
        val path = runCatching { Uri.parse(url).path.orEmpty().lowercase() }.getOrDefault("")
        return when {
            path.endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
            path.endsWith(".mpd") -> MimeTypes.APPLICATION_MPD
            path.endsWith(".ism") || path.endsWith(".isml") -> MimeTypes.APPLICATION_SS
            else -> null
        }
    }
}
