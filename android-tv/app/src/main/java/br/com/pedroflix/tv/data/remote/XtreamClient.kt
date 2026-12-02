package br.com.pedroflix.tv.data.remote

import br.com.pedroflix.tv.data.local.ContentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

class XtreamClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", CHROME_USER_AGENT)
                    .header("Accept", "application/json,text/plain,*/*")
                    .build()
            )
        }
        .callTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    data class AccountInfo(val allowedOutputFormats: Set<String>) {
        val preferredLiveExtension: String
            get() = when {
                "m3u8" in allowedOutputFormats -> "m3u8"
                "ts" in allowedOutputFormats -> "ts"
                else -> "m3u8"
            }
    }

    data class Catalog(
        val live: List<ContentEntity>,
        val movies: List<ContentEntity>,
        val series: List<ContentEntity>,
        val warnings: List<String> = emptyList()
    )

    fun verify(baseUrl: String, username: String, password: String): AccountInfo {
        val json = get(baseUrl, username, password, null)
        val userInfo = (json as? JSONObject)?.optJSONObject("user_info") ?: throw IOException("Resposta Xtream sem informações de usuário")
        if (userInfo.optString("auth") != "1" || userInfo.optString("status").equals("Disabled", true)) {
            throw IOException("Credenciais inválidas ou conta desativada")
        }
        val formats = userInfo.optJSONArray("allowed_output_formats")
            ?.let { values -> (0 until values.length()).mapNotNull { values.optString(it).lowercase().ifBlank { null } }.toSet() }
            .orEmpty()
        return AccountInfo(formats)
    }

    fun liveChannels(sourceId: Long, baseUrl: String, username: String, password: String): List<ContentEntity> {
        val account = verify(baseUrl, username, password)
        return liveItems(sourceId, baseUrl, username, password, account.preferredLiveExtension)
    }

    private fun liveItems(sourceId: Long, baseUrl: String, username: String, password: String, preferredExtension: String): List<ContentEntity> {
        val response = get(baseUrl, username, password, "get_live_streams")
        val categories = runCatchingCancellable { get(baseUrl, username, password, "get_live_categories").toCategoryMap() }.getOrDefault(emptyMap())
        return response.toJsonArray().objects().mapNotNull { item ->
            val id = item.optString("stream_id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val extension = item.optString("container_extension").lowercase()
                .takeIf { it == "m3u8" || it == "ts" }
                ?: preferredExtension
            val title = item.optString("name").ifBlank { "Canal sem nome" }
            val categoryId = item.optString("category_id")
            ContentEntity(
                sourceId = sourceId,
                contentId = "live:$id",
                type = "LIVE",
                title = title,
                normalizedTitle = title.normalizeForSearch(),
                streamUrl = buildStreamUrl(baseUrl, username, password, "live", id, extension),
                category = categories[categoryId] ?: "Sem categoria",
                logoUrl = item.optString("stream_icon").ifBlank { null },
                epgId = item.optString("epg_channel_id").ifBlank { null },
                catchupMode = item.optString("tv_archive").takeIf { it == "1" }?.let { "xtream" },
                catchupDays = item.optInt("tv_archive_duration", 0).coerceIn(0, 31),
                streamExtension = extension,
                addedAtMs = item.epochMillis("added")
            )
        }
    }

    suspend fun catalog(sourceId: Long, baseUrl: String, username: String, password: String, verifyCredentials: Boolean = true): Catalog = coroutineScope {
        val preferredLiveExtension = if (verifyCredentials) {
            verify(baseUrl, username, password).preferredLiveExtension
        } else {
            // saveXtream has just verified the account. HLS is the safest first choice for
            // Media3 and is also Nodecast's default; the player automatically falls back to TS.
            "m3u8"
        }
        // Live, VOD and series are independent Xtream endpoints. Running them concurrently avoids
        // making a slow optional VOD endpoint hold the entire source sync hostage.
        val liveRequest = async(Dispatchers.IO) { liveItems(sourceId, baseUrl, username, password, preferredLiveExtension) }
        val movieRequest = async(Dispatchers.IO) { runCatchingCancellable { vodItems(sourceId, baseUrl, username, password) } }
        val seriesRequest = async(Dispatchers.IO) { runCatchingCancellable { seriesItems(sourceId, baseUrl, username, password) } }
        val live = liveRequest.await()
        val movies = movieRequest.await()
        val series = seriesRequest.await()
        Catalog(
            live = live,
            movies = movies.getOrDefault(emptyList()),
            series = series.getOrDefault(emptyList()),
            warnings = buildList {
                if (movies.isFailure) add("O servidor não disponibilizou o catálogo de filmes.")
                if (series.isFailure) add("O servidor não disponibilizou o catálogo de séries.")
            }
        )
    }

    fun seriesEpisodes(sourceId: Long, baseUrl: String, username: String, password: String, seriesId: String): List<ContentEntity> {
        val response = get(baseUrl, username, password, "get_series_info", mapOf("series_id" to seriesId)) as? JSONObject
            ?: throw IOException("Detalhes da série inválidos")
        val title = response.optJSONObject("info")?.optString("name").orEmpty()
        val cover = response.optJSONObject("info")?.optString("cover")?.ifBlank { null }
        val episodes = response.optJSONObject("episodes") ?: return emptyList()
        val result = ArrayList<ContentEntity>()
        episodes.keys().forEach { season ->
            val list = episodes.optJSONArray(season) ?: return@forEach
            for (index in 0 until list.length()) {
                val episode = list.optJSONObject(index) ?: continue
                val id = episode.optString("id").takeIf { it.isNotBlank() } ?: continue
                val extension = episode.optString("container_extension").ifBlank { "mp4" }
                val episodeTitle = episode.optString("title").ifBlank { "Episódio ${episode.optInt("episode_num", index + 1)}" }
                result += ContentEntity(
                    sourceId = sourceId,
                    // Some providers restart episode IDs on every season. Including the season
                    // prevents Room from replacing S01E01 with S02E01 when both use id "1".
                    contentId = "episode:$seriesId:$season:$id",
                    type = "EPISODE",
                    title = "$title — S${season.padStart(2, '0')}E${episode.optInt("episode_num", index + 1).toString().padStart(2, '0')} • $episodeTitle",
                    normalizedTitle = "$title $episodeTitle".normalizeForSearch(),
                    streamUrl = buildStreamUrl(baseUrl, username, password, "series", id, extension),
                    category = season,
                    description = episode.optJSONObject("info")?.optString("plot")?.ifBlank { null },
                    posterUrl = episode.optJSONObject("info")?.optString("movie_image")?.ifBlank { cover } ?: cover,
                    year = episode.optJSONObject("info")?.optString("releasedate")?.take(4)?.takeIf { it.all(Char::isDigit) },
                    durationMinutes = episode.optJSONObject("info")?.durationMinutes(),
                    streamExtension = extension,
                    rating = episode.optJSONObject("info")?.optString("rating")?.ifBlank { null },
                    backdropUrl = response.optJSONObject("info")?.firstImage("backdrop_path")
                )
            }
        }
        return result
    }

    fun xmltvUrl(baseUrl: String, username: String, password: String): String =
        "${baseUrl.trimEnd('/')}/xmltv.php?username=${encodePath(username)}&password=${encodePath(password)}"

    private fun vodItems(sourceId: Long, baseUrl: String, username: String, password: String): List<ContentEntity> {
        val categories = runCatchingCancellable { get(baseUrl, username, password, "get_vod_categories").toCategoryMap() }.getOrDefault(emptyMap())
        return get(baseUrl, username, password, "get_vod_streams").toJsonArray().objects().mapNotNull { item ->
            val id = item.optString("stream_id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val extension = item.optString("container_extension").ifBlank { "mp4" }
            val title = item.optString("name").ifBlank { "Filme sem título" }
            ContentEntity(
                sourceId = sourceId, contentId = "movie:$id", type = "MOVIE", title = title,
                normalizedTitle = title.normalizeForSearch(), streamUrl = buildStreamUrl(baseUrl, username, password, "movie", id, extension),
                category = categories[item.optString("category_id")] ?: "Sem categoria",
                logoUrl = item.optString("stream_icon").ifBlank { null }, posterUrl = item.optString("stream_icon").ifBlank { null },
                year = item.optString("year").ifBlank { null }, streamExtension = extension,
                rating = item.optString("rating_5based").ifBlank { item.optString("rating").ifBlank { null } },
                addedAtMs = item.epochMillis("added")
            )
        }
    }

    private fun seriesItems(sourceId: Long, baseUrl: String, username: String, password: String): List<ContentEntity> {
        val categories = runCatchingCancellable { get(baseUrl, username, password, "get_series_categories").toCategoryMap() }.getOrDefault(emptyMap())
        return get(baseUrl, username, password, "get_series").toJsonArray().objects().mapNotNull { item ->
            val id = item.optString("series_id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = item.optString("name").ifBlank { "Série sem título" }
            ContentEntity(
                sourceId = sourceId, contentId = "series:$id", type = "SERIES", title = title,
                normalizedTitle = title.normalizeForSearch(), streamUrl = "", category = categories[item.optString("category_id")] ?: "Sem categoria",
                logoUrl = item.optString("cover").ifBlank { null }, posterUrl = item.optString("cover").ifBlank { null },
                description = item.optString("plot").ifBlank { null },
                year = item.optString("year").ifBlank { item.optString("releaseDate").take(4).ifBlank { null } },
                durationMinutes = item.optInt("episode_run_time").takeIf { it > 0 },
                genre = item.optString("genre").ifBlank { null },
                rating = item.optString("rating").ifBlank { null },
                backdropUrl = item.firstImage("backdrop_path"),
                cast = item.optString("cast").ifBlank { null },
                director = item.optString("director").ifBlank { null },
                addedAtMs = item.epochMillis("last_modified") ?: item.epochMillis("added")
            )
        }
    }

    fun vodDetails(
        existing: ContentEntity,
        baseUrl: String,
        username: String,
        password: String,
        vodId: String
    ): ContentEntity {
        val response = get(baseUrl, username, password, "get_vod_info", mapOf("vod_id" to vodId)) as? JSONObject
            ?: return existing
        val info = response.optJSONObject("info") ?: JSONObject()
        val movie = response.optJSONObject("movie_data") ?: JSONObject()
        return existing.copy(
            description = info.optString("plot").ifBlank { info.optString("description").ifBlank { existing.description } },
            posterUrl = info.optString("movie_image").ifBlank { movie.optString("stream_icon").ifBlank { existing.posterUrl } },
            year = info.optString("releasedate").take(4).takeIf { it.length == 4 && it.all(Char::isDigit) }
                ?: movie.optString("year").ifBlank { existing.year },
            durationMinutes = info.durationMinutes() ?: existing.durationMinutes,
            genre = info.optString("genre").ifBlank { existing.genre },
            rating = info.optString("rating").ifBlank { movie.optString("rating").ifBlank { existing.rating } },
            backdropUrl = info.firstImage("backdrop_path") ?: existing.backdropUrl,
            cast = info.optString("cast").ifBlank { existing.cast },
            director = info.optString("director").ifBlank { existing.director },
            addedAtMs = movie.epochMillis("added") ?: existing.addedAtMs
        )
    }

    fun buildStreamUrl(baseUrl: String, username: String, password: String, type: String, streamId: String, extension: String): String =
        "${baseUrl.trimEnd('/')}/$type/${encodePath(username)}/${encodePath(password)}/${encodePath(streamId)}.$extension"

    private fun get(baseUrl: String, username: String, password: String, action: String?, parameters: Map<String, String> = emptyMap()): Any {
        val urlBuilder = "${baseUrl.trimEnd('/')}/player_api.php".toHttpUrl().newBuilder()
            .addQueryParameter("username", username).addQueryParameter("password", password)
        action?.let { urlBuilder.addQueryParameter("action", it) }
        parameters.forEach { (key, value) -> urlBuilder.addQueryParameter(key, value) }
        client.newCall(Request.Builder().url(urlBuilder.build()).get().build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Servidor Xtream retornou HTTP ${response.code}")
            val text = requireNotNull(response.body).string()
            return try { if (text.trimStart().startsWith("[")) JSONArray(text) else JSONObject(text) }
            catch (_: Exception) { throw IOException("Resposta Xtream inválida") }
        }
    }

    private fun Any.toJsonArray(): JSONArray = this as? JSONArray ?: throw IOException("Resposta de canais inválida")
    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull(::optJSONObject)
    private fun Any.toCategoryMap(): Map<String, String> = (this as? JSONArray)?.objects()?.associate { item ->
        item.optString("category_id") to item.optString("category_name", "Sem categoria")
    }.orEmpty()
    private fun JSONObject.firstImage(key: String): String? = when (val value = opt(key)) {
        is JSONArray -> (0 until value.length()).firstNotNullOfOrNull { value.optString(it).ifBlank { null } }
        is String -> value.trim().removePrefix("[").removeSuffix("]").trim(' ', '"').ifBlank { null }
        else -> null
    }
    private fun JSONObject.epochMillis(key: String): Long? = optString(key).toLongOrNull()?.takeIf { it > 0 }?.let { seconds -> seconds * 1_000L }
    private fun JSONObject.durationMinutes(): Int? {
        optInt("duration_secs").takeIf { it > 0 }?.let { return (it / 60).coerceAtLeast(1) }
        val raw = optString("duration")
        val parts = raw.split(':').mapNotNull(String::toIntOrNull)
        return when (parts.size) {
            3 -> parts[0] * 60 + parts[1] + if (parts[2] >= 30) 1 else 0
            2 -> parts[0] * 60 + parts[1]
            else -> null
        }
    }
    private fun encodePath(value: String) = java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    private fun String.normalizeForSearch(): String = java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

    private inline fun <T> runCatchingCancellable(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Throwable) {
        Result.failure(error)
    }

    private companion object {
        const val CHROME_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
            "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/123.0.0.0 Safari/537.36"
    }
}
