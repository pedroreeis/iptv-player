package br.com.pedroflix.tv.data.repository

import android.content.Context
import android.net.Uri
import br.com.pedroflix.tv.core.security.CredentialCipher
import br.com.pedroflix.tv.data.local.ContentDao
import br.com.pedroflix.tv.data.local.ContentEntity
import br.com.pedroflix.tv.data.local.EpgDao
import br.com.pedroflix.tv.data.local.EpgProgramEntity
import br.com.pedroflix.tv.data.local.HistoryDao
import br.com.pedroflix.tv.data.local.SourceDao
import br.com.pedroflix.tv.data.local.SourceEntity
import br.com.pedroflix.tv.data.local.WatchHistoryEntity
import br.com.pedroflix.tv.data.parser.M3uParser
import br.com.pedroflix.tv.data.parser.XmltvParser
import br.com.pedroflix.tv.data.remote.XtreamClient
import br.com.pedroflix.tv.domain.model.ContentType
import br.com.pedroflix.tv.domain.model.EpgProgram
import br.com.pedroflix.tv.domain.model.MediaContent
import br.com.pedroflix.tv.domain.model.PlaylistSource
import br.com.pedroflix.tv.domain.model.SourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI
import java.util.Locale
import java.util.concurrent.TimeUnit

class IptvRepository(
    private val context: Context,
    private val sourceDao: SourceDao,
    private val contentDao: ContentDao,
    private val historyDao: HistoryDao,
    private val epgDao: EpgDao,
    private val cipher: CredentialCipher,
    private val parser: M3uParser = M3uParser(),
    private val xmltvParser: XmltvParser = XmltvParser(),
    private val http: OkHttpClient = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build(),
    private val xtream: XtreamClient = XtreamClient()
) {
    private val refreshMutex = Mutex()

    fun sources(): Flow<List<PlaylistSource>> = sourceDao.observeAll().map { it.map(::toSource) }
    fun liveChannels(): Flow<List<MediaContent>> = observeContent("LIVE")
    fun movies(): Flow<List<MediaContent>> = observeContent("MOVIE")
    fun series(): Flow<List<MediaContent>> = observeContent("SERIES")
    fun favorites(): Flow<List<MediaContent>> = contentDao.favorites().distinctUntilChanged()
        .map { it.map(::toMedia) }.flowOn(Dispatchers.Default)
    fun continueWatching(): Flow<List<ResumeItem>> = historyDao.continueWatching().distinctUntilChanged()
        .map { rows -> rows.map { ResumeItem(toMedia(it.content), it.watchedPositionMs, it.watchedDurationMs) } }
        .flowOn(Dispatchers.Default)

    suspend fun saveM3uUrl(name: String, url: String, epgUrl: String? = null, onProgress: (String) -> Unit = {}): RefreshSummary = withContext(Dispatchers.IO) {
        onProgress("Validando a URL da playlist…")
        validateSourceUrl(url)
        epgUrl?.takeIf { it.isNotBlank() }?.let(::validateSourceUrl)
        val id = sourceDao.insert(SourceEntity(name = name.trim().ifBlank { "Lista M3U" }, type = "M3U", url = url.trim(), epgUrl = epgUrl?.trim()?.ifBlank { null }))
        refresh(id, onProgress)
    }

    suspend fun saveM3uFile(name: String, uri: Uri, epgUrl: String? = null, onProgress: (String) -> Unit = {}): RefreshSummary = withContext(Dispatchers.IO) {
        onProgress("Abrindo e validando o arquivo M3U…")
        epgUrl?.takeIf { it.isNotBlank() }?.let(::validateSourceUrl)
        context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val id = sourceDao.insert(SourceEntity(name = name.trim().ifBlank { "Arquivo M3U" }, type = "M3U", url = uri.toString(), epgUrl = epgUrl?.trim()?.ifBlank { null }))
        refresh(id, onProgress)
    }

    suspend fun saveXtream(name: String, baseUrl: String, username: String, password: String, epgUrl: String? = null, onProgress: (String) -> Unit = {}): RefreshSummary = withContext(Dispatchers.IO) {
        val normalizedBaseUrl = normalizeXtreamBase(baseUrl)
        validateSourceUrl(normalizedBaseUrl)
        epgUrl?.takeIf { it.isNotBlank() }?.let(::validateSourceUrl)
        require(username.isNotBlank() && password.isNotBlank()) { "Usuário e senha são obrigatórios" }
        onProgress("Conectando ao servidor e validando as credenciais…")
        xtream.verify(normalizedBaseUrl, username, password)
        onProgress("Credenciais válidas. Preparando a sincronização…")
        val id = sourceDao.insert(
            SourceEntity(
                name = name.trim().ifBlank { "Xtream" }, type = "XTREAM", url = normalizedBaseUrl,
                epgUrl = epgUrl?.trim()?.ifBlank { null }, usernameEncrypted = cipher.encrypt(username), passwordEncrypted = cipher.encrypt(password)
            )
        )
        refresh(id, onProgress, xtreamAlreadyVerified = true)
    }

    suspend fun refresh(sourceId: Long, onProgress: (String) -> Unit = {}, xtreamAlreadyVerified: Boolean = false): RefreshSummary = refreshMutex.withLock {
        withContext(Dispatchers.IO) {
            val source = requireNotNull(sourceDao.byId(sourceId)) { "Fonte não encontrada" }
            val result = when (source.type) {
                "M3U" -> {
                    onProgress("Baixando e interpretando a playlist M3U…")
                    loadM3u(source)
                }
                "XTREAM" -> {
                    val username = requireNotNull(cipher.decrypt(source.usernameEncrypted))
                    val password = requireNotNull(cipher.decrypt(source.passwordEncrypted))
                    onProgress("Baixando canais, filmes e séries do servidor…")
                    val catalog = xtream.catalog(source.id, source.url, username, password, verifyCredentials = !xtreamAlreadyVerified)
                    SyncResult(
                        catalog.live + catalog.movies + catalog.series,
                        source.epgUrl ?: xtream.xmltvUrl(source.url, username, password),
                        catalog.warnings
                    )
                }
                else -> error("Tipo de fonte não suportado")
            }
            onProgress("Salvando o catálogo no dispositivo…")
            val favoriteIds = contentDao.favoriteIdsForSource(sourceId).toSet()
            val content = result.content.map { item -> if (item.contentId in favoriteIds) item.copy(isFavorite = true) else item }
            contentDao.replaceForSource(sourceId, content)
            val updated = source.copy(epgUrl = source.epgUrl ?: result.discoveredEpgUrl, updatedAt = System.currentTimeMillis())
            sourceDao.update(updated)
            val warnings = result.warnings.toMutableList()
            var epgProgrammes = 0
            updated.epgUrl?.let { epgUrl ->
                onProgress("Catálogo salvo. Baixando e indexando o guia EPG…")
                try {
                    epgProgrammes = refreshEpg(updated, epgUrl)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Throwable) {
                    warnings += "O catálogo foi salvo, mas o EPG não pôde ser atualizado: ${error.message ?: "erro desconhecido"}"
                }
            }
            RefreshSummary(
                sourceId = sourceId,
                liveChannels = content.count { it.type == "LIVE" },
                movies = content.count { it.type == "MOVIE" },
                series = content.count { it.type == "SERIES" },
                epgProgrammes = epgProgrammes,
                warnings = warnings
            )
        }
    }

    suspend fun refreshEpgForSource(sourceId: Long, onProgress: (String) -> Unit = {}): Int = withContext(Dispatchers.IO) {
        val source = requireNotNull(sourceDao.byId(sourceId)) { "Fonte não encontrada" }
        onProgress("Baixando e indexando o guia EPG…")
        refreshEpg(source, requireNotNull(source.epgUrl) { "Esta fonte não possui XMLTV configurado" })
    }

    suspend fun setSourceEnabled(sourceId: Long, enabled: Boolean) = withContext(Dispatchers.IO) {
        val source = requireNotNull(sourceDao.byId(sourceId)) { "Fonte não encontrada" }
        sourceDao.update(source.copy(enabled = enabled, updatedAt = System.currentTimeMillis()))
    }

    /** Blank Xtream credentials deliberately keep the encrypted values already stored. */
    suspend fun updateSource(
        existing: PlaylistSource,
        name: String,
        url: String,
        epgUrl: String?,
        username: String = "",
        password: String = "",
        onProgress: (String) -> Unit = {}
    ): RefreshSummary = withContext(Dispatchers.IO) {
        val stored = requireNotNull(sourceDao.byId(existing.id)) { "Fonte não encontrada" }
        val enteredUrl = if (stored.url.startsWith("content:")) stored.url else url.trim()
        val finalUrl = if (stored.type == "XTREAM") normalizeXtreamBase(enteredUrl) else enteredUrl
        if (!finalUrl.startsWith("content:")) validateSourceUrl(finalUrl)
        epgUrl?.takeIf { it.isNotBlank() }?.let(::validateSourceUrl)
        if ((username.isBlank()) != (password.isBlank())) error("Informe usuário e senha juntos, ou deixe os dois campos em branco para manter as credenciais atuais")
        val updated = stored.copy(
            name = name.trim().ifBlank { stored.name },
            url = finalUrl,
            epgUrl = epgUrl?.trim()?.ifBlank { null },
            usernameEncrypted = if (username.isBlank()) stored.usernameEncrypted else cipher.encrypt(username),
            passwordEncrypted = if (password.isBlank()) stored.passwordEncrypted else cipher.encrypt(password),
            updatedAt = System.currentTimeMillis()
        )
        sourceDao.update(updated)
        refresh(updated.id, onProgress)
    }

    suspend fun removeSource(sourceId: Long) = withContext(Dispatchers.IO) {
        contentDao.deleteBySource(sourceId)
        historyDao.deleteBySource(sourceId)
        epgDao.deleteBySource(sourceId)
        sourceDao.delete(sourceId)
    }

    /** Only application cache directories are removed; sources, credentials, history and EPG stay intact. */
    suspend fun clearImageAndTemporaryCache() = withContext(Dispatchers.IO) {
        listOf("image_cache", "coil", "http_cache").forEach { directory ->
            context.cacheDir.resolve(directory).takeIf { it.exists() }?.deleteRecursively()
        }
    }

    suspend fun toggleFavorite(item: MediaContent) = withContext(Dispatchers.IO) {
        contentDao.setFavorite(item.sourceId, item.id, !item.isFavorite)
    }

    suspend fun search(query: String, type: ContentType? = null) = withContext(Dispatchers.IO) {
        val normalized = XmltvParser.normalizeName(query)
        val rows = if (type == null) contentDao.search(normalized) else contentDao.searchByType(normalized, type.name)
        rows.map(::toMedia)
    }

    suspend fun episodesFor(series: MediaContent): List<MediaContent> = withContext(Dispatchers.IO) {
        val rawSeriesId = series.id.removePrefix("series:")
        val cached = contentDao.episodesForSeries(series.sourceId, rawSeriesId)
        val cacheUsesSeasonAwareIds = cached.all { it.contentId.split(':').size >= 4 }
        if (cached.isNotEmpty() && cacheUsesSeasonAwareIds) return@withContext cached.map(::toMedia)
        if (cached.isNotEmpty()) contentDao.deleteEpisodesForSeries(series.sourceId, rawSeriesId)
        val source = requireNotNull(sourceDao.byId(series.sourceId))
        if (source.type != "XTREAM") return@withContext emptyList()
        val episodes = xtream.seriesEpisodes(
            series.sourceId, source.url, requireNotNull(cipher.decrypt(source.usernameEncrypted)),
            requireNotNull(cipher.decrypt(source.passwordEncrypted)), rawSeriesId
        )
        for (chunk in episodes.chunked(400)) contentDao.insertAll(chunk)
        episodes.map(::toMedia)
    }

    suspend fun detailsFor(content: MediaContent): MediaContent = withContext(Dispatchers.IO) {
        if (content.type != ContentType.MOVIE) return@withContext content
        val source = sourceDao.byId(content.sourceId) ?: return@withContext content
        if (source.type != "XTREAM") return@withContext content
        val streamId = content.id.removePrefix("movie:")
        val detailed = xtream.vodDetails(
            contentDao.byId(content.sourceId, content.id) ?: return@withContext content,
            source.url,
            requireNotNull(cipher.decrypt(source.usernameEncrypted)),
            requireNotNull(cipher.decrypt(source.passwordEncrypted)),
            streamId
        )
        contentDao.insertAll(listOf(detailed))
        toMedia(detailed)
    }

    suspend fun nextEpisode(current: MediaContent): MediaContent? = withContext(Dispatchers.IO) {
        if (current.type != ContentType.EPISODE) return@withContext null
        val seriesId = current.id.split(':').getOrNull(1) ?: return@withContext null
        val episodes = contentDao.episodesForSeries(current.sourceId, seriesId)
        val index = episodes.indexOfFirst { it.contentId == current.id }
        episodes.getOrNull(index + 1)?.let(::toMedia)
    }

    suspend fun epgFor(channel: MediaContent): List<EpgProgram> = withContext(Dispatchers.IO) {
        val channelId = channel.epgId ?: channel.id
        val fromMs = System.currentTimeMillis() - 4 * 60 * 60 * 1_000
        val direct = epgDao.forChannel(channel.sourceId, channelId, fromMs)
        val matching = if (direct.isNotEmpty()) direct else {
            epgDao.channelIdForNormalizedName(channel.sourceId, XmltvParser.normalizeName(channel.title))
                ?.let { epgDao.forChannel(channel.sourceId, it, fromMs) }
                .orEmpty()
        }
        matching.map(::toEpg)
    }

    suspend fun resumePosition(item: MediaContent): Long = withContext(Dispatchers.IO) {
        historyDao.get(item.sourceId, item.id)?.let { entry ->
            if (entry.durationMs > 0 && entry.positionMs in 10_001 until (entry.durationMs - 10_000)) entry.positionMs else 0L
        } ?: 0L
    }

    suspend fun saveProgress(item: MediaContent, positionMs: Long, durationMs: Long) = withContext(Dispatchers.IO) {
        if (item.type == ContentType.LIVE || durationMs <= 0 || positionMs <= 0) return@withContext
        historyDao.save(WatchHistoryEntity(item.sourceId, item.id, positionMs, durationMs))
    }

    private fun observeContent(type: String): Flow<List<MediaContent>> = contentDao.observeByType(type)
        .distinctUntilChanged()
        .map { rows -> rows.map(::toMedia) }
        .flowOn(Dispatchers.Default)

    private fun loadM3u(source: SourceEntity): SyncResult {
        if (source.url.startsWith("content:")) {
            val parsed = requireNotNull(context.contentResolver.openInputStream(Uri.parse(source.url))) { "Não foi possível ler o arquivo selecionado" }
                .bufferedReader().use { parser.parseWithMetadata(it, source.id) }
            return SyncResult(parsed.channels, parsed.epgUrl)
        }
        val request = Request.Builder().url(source.url).header("User-Agent", "PEDROFLIX/1.0 AndroidTV").build()
        return http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("Playlist retornou HTTP ${response.code}")
            requireNotNull(response.body).charStream().use { parser.parseWithMetadata(it, source.id) }.let { SyncResult(it.channels, it.epgUrl) }
        }
    }

    private suspend fun refreshEpg(source: SourceEntity, url: String): Int {
        val request = Request.Builder().url(url).header("User-Agent", "PEDROFLIX/1.0 AndroidTV").build()
        val parsed = http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("XMLTV retornou HTTP ${response.code}")
            requireNotNull(response.body).byteStream().use { xmltvParser.parseWithChannels(it, source.id) }
        }
        epgDao.deleteBySource(source.id)
        epgDao.deleteChannelsBySource(source.id)
        for (chunk in parsed.programmes.chunked(500)) epgDao.insertAll(chunk)
        for (chunk in parsed.channels.chunked(500)) epgDao.insertChannels(chunk)
        return parsed.programmes.size
    }

    private fun validateSourceUrl(value: String) {
        val uri = try { URI(value.trim()) } catch (_: Exception) { throw IllegalArgumentException("URL inválida") }
        require((uri.scheme.equals("https", true) || uri.scheme.equals("http", true)) && !uri.host.isNullOrBlank()) { "Use uma URL HTTP ou HTTPS válida" }
    }

    private fun normalizeXtreamBase(value: String): String = value.trim()
        .substringBefore('?')
        .removeSuffix("/player_api.php")
        .removeSuffix("/get.php")
        .trimEnd('/')

    private fun toSource(item: SourceEntity) = PlaylistSource(item.id, item.name, SourceType.valueOf(item.type), item.url, item.epgUrl, cipher.decrypt(item.usernameEncrypted), cipher.decrypt(item.passwordEncrypted), item.enabled, item.updatedAt)
    private fun toMedia(item: ContentEntity) = MediaContent(
        id = item.contentId,
        sourceId = item.sourceId,
        type = ContentType.valueOf(item.type),
        title = item.title,
        streamUrl = item.streamUrl,
        category = item.category,
        logoUrl = item.logoUrl,
        epgId = item.epgId,
        description = item.description,
        posterUrl = item.posterUrl,
        year = item.year,
        durationMinutes = item.durationMinutes,
        isFavorite = item.isFavorite,
        catchupMode = item.catchupMode,
        catchupSource = item.catchupSource,
        catchupDays = item.catchupDays,
        streamExtension = item.streamExtension,
        genre = item.genre,
        rating = item.rating,
        backdropUrl = item.backdropUrl,
        cast = item.cast,
        director = item.director,
        addedAtMs = item.addedAtMs
    )
    private fun toEpg(item: EpgProgramEntity) = EpgProgram(item.sourceId, item.channelId, item.title, item.description, item.startMs, item.endMs)
    private data class SyncResult(val content: List<ContentEntity>, val discoveredEpgUrl: String?, val warnings: List<String> = emptyList())
}

data class ResumeItem(val content: MediaContent, val positionMs: Long, val durationMs: Long)
data class RefreshSummary(
    val sourceId: Long,
    val liveChannels: Int,
    val movies: Int,
    val series: Int,
    val epgProgrammes: Int,
    val warnings: List<String> = emptyList()
) {
    fun userMessage(): String = buildString {
        append("Sincronização concluída: $liveChannels canais, $movies filmes e $series séries")
        if (epgProgrammes > 0) append(", $epgProgrammes programas no EPG")
        append('.')
        if (warnings.isNotEmpty()) append(" ").append(warnings.joinToString(" "))
    }
}
