package br.com.pedroflix.tv.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import br.com.pedroflix.tv.data.repository.IptvRepository
import br.com.pedroflix.tv.data.repository.ResumeItem
import br.com.pedroflix.tv.data.settings.PlaybackPreferences
import br.com.pedroflix.tv.data.settings.SettingsRepository
import br.com.pedroflix.tv.domain.model.EpgProgram
import br.com.pedroflix.tv.domain.model.LoadState
import br.com.pedroflix.tv.domain.model.MediaContent
import br.com.pedroflix.tv.domain.model.ContentType
import br.com.pedroflix.tv.domain.model.PlaybackTarget
import br.com.pedroflix.tv.domain.model.PlaylistSource
import br.com.pedroflix.tv.domain.replay.CatchupUrlBuilder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

data class UiMessage(val text: String, val isError: Boolean = false)
data class OperationProgress(val title: String, val detail: String)

class MainViewModel(private val repository: IptvRepository, private val settingsRepository: SettingsRepository) : ViewModel() {
    val sources = repository.sources().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val channels = repository.liveChannels().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val movies = repository.movies().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val series = repository.series().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val favorites = repository.favorites().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val continueWatching = repository.continueWatching().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList<ResumeItem>())
    val settings = settingsRepository.preferences.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PlaybackPreferences())

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _message = MutableStateFlow<UiMessage?>(null)
    val message: StateFlow<UiMessage?> = _message.asStateFlow()
    private val _operation = MutableStateFlow<OperationProgress?>(null)
    val operation: StateFlow<OperationProgress?> = _operation.asStateFlow()
    private val _search = MutableStateFlow<List<MediaContent>>(emptyList())
    val search: StateFlow<List<MediaContent>> = _search.asStateFlow()
    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()
    private var searchJob: Job? = null
    private var searchRevision = 0L
    private val _episodes = MutableStateFlow<LoadState<List<MediaContent>>>(LoadState.Idle)
    val episodes: StateFlow<LoadState<List<MediaContent>>> = _episodes.asStateFlow()
    private val _details = MutableStateFlow<LoadState<MediaContent>>(LoadState.Idle)
    val details: StateFlow<LoadState<MediaContent>> = _details.asStateFlow()
    private val _epg = MutableStateFlow<LoadState<List<EpgProgram>>>(LoadState.Idle)
    val epg: StateFlow<LoadState<List<EpgProgram>>> = _epg.asStateFlow()
    private val _playback = MutableStateFlow<PlaybackTarget?>(null)
    val playback: StateFlow<PlaybackTarget?> = _playback.asStateFlow()
    private val _nextEpisode = MutableStateFlow<MediaContent?>(null)
    val nextEpisode: StateFlow<MediaContent?> = _nextEpisode.asStateFlow()

    fun addM3uUrl(name: String, url: String, epgUrl: String) = runTask("Adicionando lista M3U") { progress -> repository.saveM3uUrl(name, url, epgUrl, progress).userMessage() }
    fun addM3uFile(name: String, uri: Uri, epgUrl: String = "") = runTask("Importando arquivo M3U") { progress -> repository.saveM3uFile(name, uri, epgUrl, progress).userMessage() }
    fun addXtream(name: String, url: String, user: String, password: String, epgUrl: String) = runTask("Conectando fonte Xtream") { progress -> repository.saveXtream(name, url, user, password, epgUrl, progress).userMessage() }
    fun refresh(source: PlaylistSource) = runTask("Atualizando ${source.name}") { progress -> repository.refresh(source.id, progress).userMessage() }
    fun refreshEpg(source: PlaylistSource) = runTask("Atualizando guia EPG") { progress -> "Guia atualizado: ${repository.refreshEpgForSource(source.id, progress)} programas indexados." }
    fun setSourceEnabled(source: PlaylistSource, enabled: Boolean) = runTask("Alterando fonte") { _ -> repository.setSourceEnabled(source.id, enabled); if (enabled) "${source.name} ativada" else "${source.name} desativada" }
    fun updateSource(source: PlaylistSource, name: String, url: String, epgUrl: String, username: String, password: String) = runTask("Atualizando fonte") { progress ->
        repository.updateSource(source, name, url, epgUrl, username, password, progress).userMessage()
    }
    fun remove(source: PlaylistSource) = runTask("Removendo fonte") { _ -> repository.removeSource(source.id); "Fonte removida" }
    fun toggleFavorite(item: MediaContent) = viewModelScope.launch {
        try {
            repository.toggleFavorite(item)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            _message.value = UiMessage(error.message ?: "Não foi possível alterar Minha lista", true)
        }
    }
    fun search(query: String, type: ContentType? = null) {
        val revision = ++searchRevision
        searchJob?.cancel()
        if (query.isBlank()) {
            _search.value = emptyList()
            _searching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            _searching.value = true
            try {
                delay(250)
                _search.value = repository.search(query, type)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                _message.value = UiMessage(error.message ?: "Não foi possível pesquisar", true)
            } finally {
                if (revision == searchRevision) _searching.value = false
            }
        }
    }
    fun consumeMessage() { _message.value = null }

    fun loadEpisodes(series: MediaContent) = viewModelScope.launch {
        _episodes.value = LoadState.Loading
        _episodes.value = try {
            LoadState.Data(repository.episodesFor(series))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            LoadState.Error(error.message ?: "Não foi possível carregar episódios")
        }
    }

    fun loadDetails(content: MediaContent) = viewModelScope.launch {
        _details.value = LoadState.Loading
        _details.value = try {
            LoadState.Data(repository.detailsFor(content))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            // The compact catalog entry is still usable when an optional Xtream details
            // endpoint is missing or slow, so details never become a dead end.
            LoadState.Data(content)
        }
    }

    fun loadEpg(channel: MediaContent) = viewModelScope.launch {
        _epg.value = LoadState.Loading
        _epg.value = try {
            LoadState.Data(repository.epgFor(channel))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            LoadState.Error(error.message ?: "Não foi possível carregar o guia")
        }
    }

    fun play(item: MediaContent) = viewModelScope.launch {
        _nextEpisode.value = null
        val resume = if (settings.value.resumeProgress) repository.resumePosition(item) else 0L
        if (item.type == br.com.pedroflix.tv.domain.model.ContentType.LIVE) settingsRepository.saveLastLive(item.sourceId, item.id)
        _playback.value = PlaybackTarget(item, resumePositionMs = resume)
    }

    fun playCatchup(channel: MediaContent, programme: EpgProgram) = viewModelScope.launch {
        val url = CatchupUrlBuilder.build(channel, programme)
        if (url == null) _message.value = UiMessage("Este programa não possui catch-up compatível nesta fonte.", true)
        else _playback.value = PlaybackTarget(channel, url = url, isCatchup = true, programme = programme)
    }

    fun closePlayer() { _playback.value = null }
    fun resumeLastLive(channels: List<MediaContent>) {
        val preferences = settings.value
        if (!preferences.resumeLastLive) return
        channels.firstOrNull { it.sourceId == preferences.lastLiveSourceId && it.id == preferences.lastLiveContentId }?.let(::play)
    }
    fun loadNextEpisode(current: MediaContent) = viewModelScope.launch { _nextEpisode.value = repository.nextEpisode(current) }
    fun playNextEpisode(current: MediaContent) = viewModelScope.launch {
        repository.nextEpisode(current)?.let { next ->
            _nextEpisode.value = null
            _playback.value = PlaybackTarget(next)
        }
    }
    fun onPlaybackEnded(target: PlaybackTarget) {
        if (target.content.type == br.com.pedroflix.tv.domain.model.ContentType.EPISODE && settings.value.autoPlayNext) playNextEpisode(target.content)
    }
    fun saveProgress(target: PlaybackTarget, positionMs: Long, durationMs: Long) = viewModelScope.launch { repository.saveProgress(target.content, positionMs, durationMs) }
    fun setResumeProgress(enabled: Boolean) = viewModelScope.launch { settingsRepository.setResumeProgress(enabled) }
    fun setAutoPlayNext(enabled: Boolean) = viewModelScope.launch { settingsRepository.setAutoPlayNext(enabled) }
    fun setResumeLastLive(enabled: Boolean) = viewModelScope.launch { settingsRepository.setResumeLastLive(enabled) }
    fun setDiagnostics(enabled: Boolean) = viewModelScope.launch { settingsRepository.setDiagnostics(enabled) }
    fun clearTemporaryCache() = runTask("Limpando cache") { _ -> repository.clearImageAndTemporaryCache(); "Cache de imagens e arquivos temporários limpo" }

    private fun runTask(title: String, action: suspend ((String) -> Unit) -> String?) = viewModelScope.launch {
        _busy.value = true
        _operation.value = OperationProgress(title, "Iniciando…")
        val updateProgress: (String) -> Unit = { detail -> _operation.value = OperationProgress(title, detail) }
        try {
            val result = withTimeout(240_000L) { action(updateProgress) }
            if (result != null) _message.value = UiMessage(result)
        } catch (_: TimeoutCancellationException) {
            _message.value = UiMessage("A operação excedeu quatro minutos. Verifique a rede e os endpoints do provedor.", true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            _message.value = UiMessage(t.message ?: "Não foi possível concluir a operação", true)
        } finally {
            _operation.value = null
            _busy.value = false
        }
    }
}

class MainViewModelFactory(private val repository: IptvRepository, private val settings: SettingsRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(repository, settings) as T
}
