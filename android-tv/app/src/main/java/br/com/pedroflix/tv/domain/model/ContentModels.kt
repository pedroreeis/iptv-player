package br.com.pedroflix.tv.domain.model

enum class SourceType { M3U, XTREAM }
enum class ContentType { LIVE, MOVIE, SERIES, EPISODE }

data class PlaylistSource(
    val id: Long = 0,
    val name: String,
    val type: SourceType,
    val url: String,
    val epgUrl: String? = null,
    val username: String? = null,
    val password: String? = null,
    val enabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

data class MediaContent(
    val id: String,
    val sourceId: Long,
    val type: ContentType,
    val title: String,
    val streamUrl: String,
    val category: String = "Sem categoria",
    val logoUrl: String? = null,
    val epgId: String? = null,
    val description: String? = null,
    val posterUrl: String? = null,
    val year: String? = null,
    val durationMinutes: Int? = null,
    val isFavorite: Boolean = false,
    val catchupMode: String? = null,
    val catchupSource: String? = null,
    val catchupDays: Int = 0,
    val streamExtension: String? = null,
    val genre: String? = null,
    val rating: String? = null,
    val backdropUrl: String? = null,
    val cast: String? = null,
    val director: String? = null,
    val addedAtMs: Long? = null
)

data class EpgProgram(
    val sourceId: Long,
    val channelId: String,
    val title: String,
    val description: String? = null,
    val startMs: Long,
    val endMs: Long
) {
    val isPast: Boolean get() = endMs <= System.currentTimeMillis()
}

data class PlaybackTarget(
    val content: MediaContent,
    val url: String = content.streamUrl,
    val resumePositionMs: Long = 0,
    val isCatchup: Boolean = false,
    val programme: EpgProgram? = null
)

sealed interface LoadState<out T> {
    data object Idle : LoadState<Nothing>
    data object Loading : LoadState<Nothing>
    data class Data<T>(val value: T) : LoadState<T>
    data class Error(val message: String) : LoadState<Nothing>
}
