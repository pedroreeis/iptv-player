package br.com.pedroflix.tv.ui

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.view.KeyEvent
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.zIndex
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import br.com.pedroflix.tv.data.repository.ResumeItem
import br.com.pedroflix.tv.data.settings.PlaybackPreferences
import br.com.pedroflix.tv.MainActivity
import br.com.pedroflix.tv.domain.model.ContentType
import br.com.pedroflix.tv.domain.model.EpgProgram
import br.com.pedroflix.tv.domain.model.LoadState
import br.com.pedroflix.tv.domain.model.MediaContent
import br.com.pedroflix.tv.domain.model.PlaybackTarget
import br.com.pedroflix.tv.domain.model.PlaylistSource
import br.com.pedroflix.tv.player.PedroflixPlayer
import br.com.pedroflix.tv.player.PlayerRemoteCommand
import br.com.pedroflix.tv.player.TrackOption
import br.com.pedroflix.tv.player.planPlayerRemoteCommand
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.atomic.AtomicReference

private enum class Destination(val title: String) {
    SEARCH("Buscar"), HOME("Início"), MOVIES("Filmes"), SERIES("Séries"), IPTV("Meu IPTV"), SETTINGS("Configurações")
}

private enum class SearchScope(val label: String, val type: ContentType?) {
    ALL("Todos", null), LIVE("TV", ContentType.LIVE), MOVIES("Filmes", ContentType.MOVIE), SERIES("Séries", ContentType.SERIES), EPISODES("Episódios", ContentType.EPISODE)
}

@Composable
fun PedroflixApp(viewModel: MainViewModel) {
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val movies by viewModel.movies.collectAsStateWithLifecycle()
    val series by viewModel.series.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val history by viewModel.continueWatching.collectAsStateWithLifecycle()
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val operation by viewModel.operation.collectAsStateWithLifecycle()
    val target by viewModel.playback.collectAsStateWithLifecycle()
    val preferences by viewModel.settings.collectAsStateWithLifecycle()
    var destination by remember { mutableStateOf(Destination.HOME) }
    var details by remember { mutableStateOf<MediaContent?>(null) }
    var restoreAttempted by rememberSaveable { mutableStateOf(false) }
    var showWelcome by rememberSaveable { mutableStateOf(true) }
    val currentNavFocusRequester = remember { FocusRequester() }
    val pageFocusRequester = remember { FocusRequester() }
    val movieHistory = remember(history) { history.filter { it.content.type == ContentType.MOVIE } }
    val episodeHistory = remember(history) { history.filter { it.content.type == ContentType.EPISODE } }
    val favoriteMovies = remember(favorites) { favorites.filter { it.type == ContentType.MOVIE } }
    val favoriteSeries = remember(favorites) { favorites.filter { it.type == ContentType.SERIES } }
    val preparedFeeds by produceState(PreparedFeeds(), movies, series, channels) {
        value = withContext(Dispatchers.Default) { prepareFeeds(movies, series, channels) }
    }
    val homeListState = rememberLazyListState()
    val movieListState = rememberLazyListState()
    val seriesListState = rememberLazyListState()
    val navigationScope = rememberCoroutineScope()
    val activeBrowseListState = when (destination) {
        Destination.HOME -> homeListState
        Destination.MOVIES -> movieListState
        Destination.SERIES -> seriesListState
        else -> null
    }
    val moveFromNavToPage: (() -> Unit)? = activeBrowseListState?.let { state ->
        {
            navigationScope.launch {
                state.scrollToItem(0)
                delay(24)
                runCatching { pageFocusRequester.requestFocus() }
            }
        }
    }

    BackHandler(enabled = target == null && details == null && destination != Destination.HOME) { destination = Destination.HOME }

    LaunchedEffect(channels, preferences.resumeLastLive) {
        if (!restoreAttempted && channels.isNotEmpty()) {
            restoreAttempted = true
            viewModel.resumeLastLive(channels)
        }
    }

    // The welcome overlay is composed above the navigation. Request focus
    // again after it leaves (and after returning from details/player), so a TV
    // session never starts without a D-pad focus owner.
    LaunchedEffect(showWelcome, target, details, destination) {
        if (!showWelcome && target == null && details == null) {
            delay(80)
            runCatching { currentNavFocusRequester.requestFocus() }
        }
    }

    val visualPerformance = rememberVisualPerformanceProfile()
    CompositionLocalProvider(LocalVisualPerformanceProfile provides visualPerformance) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
            Box(Modifier.fillMaxSize()) {
                when {
                    target != null -> PlayerScreen(target = target!!, viewModel = viewModel, onExit = viewModel::closePlayer)
                    details != null -> ContentDetailsScreen(details!!, viewModel, onBack = { details = null })
                    else -> Box(Modifier.fillMaxSize().background(Color(0xFF050505))) {
                        Box(Modifier.fillMaxSize().then(if (destination in listOf(Destination.HOME, Destination.MOVIES, Destination.SERIES)) Modifier else Modifier.padding(top = 76.dp))) {
                            when (destination) {
                                Destination.HOME -> HomeScreen(channels, movies, series, favorites, history, preparedFeeds.home, sources.isEmpty(), homeListState, pageFocusRequester, currentNavFocusRequester, onPlay = viewModel::play, onOpen = { details = it }, onManage = { destination = Destination.SETTINGS })
                                Destination.MOVIES -> BrowseScreen("Filmes", movies, movieHistory, favoriteMovies, preparedFeeds.movies, movieListState, pageFocusRequester, currentNavFocusRequester, viewModel::play, { details = it })
                                Destination.SERIES -> BrowseScreen("Séries", series, episodeHistory, favoriteSeries, preparedFeeds.series, seriesListState, pageFocusRequester, currentNavFocusRequester, viewModel::play, { details = it })
                                Destination.IPTV -> MyIptvScreen(channels, movies, series, favorites, viewModel, onOpen = { details = it })
                                Destination.SEARCH -> SearchScreen(viewModel, onOpen = { if (it.type == ContentType.LIVE || it.type == ContentType.EPISODE) viewModel.play(it) else details = it })
                                Destination.SETTINGS -> SettingsHubScreen(sources, busy, viewModel)
                            }
                        }
                        TopNavigation(
                            current = destination,
                            currentFocusRequester = currentNavFocusRequester,
                            onMoveDown = moveFromNavToPage,
                            modifier = Modifier.align(Alignment.TopStart).zIndex(4f)
                        ) { destination = it }
                    }
                }
                operation?.let { OperationOverlay(it, Modifier.align(Alignment.Center).zIndex(10f)) }
                message?.let { Notice(it, Modifier.align(Alignment.BottomCenter).zIndex(11f)) { viewModel.consumeMessage() } }
                if (showWelcome) WelcomeOverlay(Modifier.zIndex(30f)) { showWelcome = false }
            }
        }
    }
}

@Composable private fun TopNavigation(
    current: Destination,
    currentFocusRequester: FocusRequester,
    onMoveDown: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onNavigate: (Destination) -> Unit
) {
    LaunchedEffect(current) { currentFocusRequester.requestFocus() }
    Box(modifier.fillMaxWidth().height(92.dp).background(Brush.verticalGradient(listOf(Color(0xF7000000), Color(0xD9000000), Color.Transparent)))) {
        Row(Modifier.fillMaxWidth().height(70.dp).padding(horizontal = 42.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("PEDROFLIX", color = MaterialTheme.colorScheme.primary, fontSize = 29.sp, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp)
            Spacer(Modifier.width(42.dp))
            Destination.entries.forEach { item ->
                TopNavItem(
                    item = item,
                    selected = item == current,
                    modifier = Modifier
                        .then(if (item == current) Modifier.focusRequester(currentFocusRequester) else Modifier)
                        .then(if (onMoveDown != null) Modifier.onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                                onMoveDown()
                                true
                            } else false
                        } else Modifier)
                ) { onNavigate(item) }
                Spacer(Modifier.width(if (item == Destination.SEARCH) 17.dp else 8.dp))
            }
        }
    }
}

@Composable private fun TopNavItem(item: Destination, selected: Boolean, modifier: Modifier = Modifier, click: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val visualPerformance = LocalVisualPerformanceProfile.current
    val focusScale = animatedFocusScale(focused, visualPerformance.navigationScale)
    val background by animateColorAsState(
        if (focused) Color.White else if (selected) Color(0xCC2A080B) else Color.Transparent,
        animationSpec = tween(visualPerformance.focusAnimationMs),
        label = "nav-background"
    )
    Surface(
        modifier = modifier
            .height(46.dp)
            .scale(focusScale)
            .then(if (focused && visualPerformance.useSoftGlow) Modifier.shadow(10.dp, RoundedCornerShape(9.dp)) else Modifier)
            .background(if (focused) Color(0xB3FFFFFF) else Color.Transparent, RoundedCornerShape(9.dp))
            .padding(3.dp)
            .semantics { contentDescription = "Navegar para ${item.title}" }
            .onFocusChanged { focused = it.isFocused }
            .clickable(onClick = click),
        color = background,
        contentColor = if (focused) Color.Black else Color.White,
        shape = RoundedCornerShape(6.dp),
        border = when { focused -> BorderStroke(3.dp, Color.White); selected -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary); else -> null }
    ) {
        Row(Modifier.padding(horizontal = if (item == Destination.SEARCH) 13.dp else 15.dp), verticalAlignment = Alignment.CenterVertically) {
            if (item == Destination.SEARCH) SearchGlyph(Modifier.size(21.dp), if (focused) Color.Black else Color.White)
            else Text(item.title, color = if (focused) Color.Black else Color.White, fontSize = 15.sp, fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Medium)
        }
    }
}

@Composable private fun SearchGlyph(modifier: Modifier, color: Color) = Canvas(modifier) {
    val stroke = size.minDimension * 0.105f
    drawCircle(color, radius = size.minDimension * 0.30f, center = center.copy(x = center.x * .86f, y = center.y * .86f), style = Stroke(stroke, cap = StrokeCap.Round))
    drawLine(color, start = center.copy(x = size.width * .63f, y = size.height * .63f), end = center.copy(x = size.width * .87f, y = size.height * .87f), strokeWidth = stroke, cap = StrokeCap.Round)
}

@Composable private fun animatedFocusScale(focused: Boolean, focusedScale: Float): Float {
    val visualPerformance = LocalVisualPerformanceProfile.current
    return animateFloatAsState(
        targetValue = if (focused) focusedScale else 1f,
        animationSpec = tween(visualPerformance.focusAnimationMs),
        label = "tv-focus-scale"
    ).value
}

@Composable private fun TvActionButton(label: String, modifier: Modifier = Modifier, primary: Boolean = false, compact: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val visualPerformance = LocalVisualPerformanceProfile.current
    val focusScale = animatedFocusScale(focused, visualPerformance.actionScale)
    val background by animateColorAsState(
        when {
            !enabled -> Color(0xFF27272B)
            focused -> Color.White
            primary -> MaterialTheme.colorScheme.primary
            else -> Color(0xFF29292F)
        }, animationSpec = tween(visualPerformance.focusAnimationMs), label = "button-background"
    )
    Surface(
        modifier = modifier
            .height(if (compact) 40.dp else 50.dp)
            .scale(focusScale)
            .then(if (focused && visualPerformance.useSoftGlow) Modifier.shadow(9.dp, RoundedCornerShape(7.dp)) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .clickable(enabled = enabled, onClick = onClick),
        color = background,
        contentColor = if (focused) Color.Black else if (enabled) Color.White else Color(0xFF77777E),
        shape = RoundedCornerShape(7.dp),
        border = when { focused -> BorderStroke(4.dp, MaterialTheme.colorScheme.primary); !primary -> BorderStroke(1.dp, Color(0xFF4A4A52)); else -> null }
    ) {
        Box(Modifier.padding(horizontal = if (compact) 13.dp else 20.dp), contentAlignment = Alignment.Center) {
            Text(label, fontSize = if (compact) 12.sp else 15.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable private fun TvFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val visualPerformance = LocalVisualPerformanceProfile.current
    val focusScale = animatedFocusScale(focused, visualPerformance.navigationScale)
    Surface(
        modifier = Modifier.height(44.dp).scale(focusScale).onFocusChanged { focused = it.isFocused }.clickable(onClick = onClick),
        color = when { focused -> Color.White; selected -> MaterialTheme.colorScheme.primary; else -> Color(0xFF242429) },
        contentColor = if (focused) Color.Black else Color.White,
        shape = RoundedCornerShape(22.dp),
        border = if (focused) BorderStroke(4.dp, MaterialTheme.colorScheme.primary) else if (!selected) BorderStroke(1.dp, Color(0xFF494950)) else null
    ) { Box(Modifier.padding(horizontal = 20.dp), contentAlignment = Alignment.Center) { Text(label, fontWeight = FontWeight.Bold, fontSize = 14.sp) } }
}

@Composable private fun OperationOverlay(progress: OperationProgress, modifier: Modifier = Modifier) {
    Surface(modifier.width(580.dp), color = Color(0xF517171B), contentColor = Color.White, shape = RoundedCornerShape(12.dp), border = BorderStroke(3.dp, MaterialTheme.colorScheme.primary), shadowElevation = 18.dp) {
        Column(Modifier.padding(26.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            Text(progress.title, color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(progress.detail, color = Color(0xFFE0E0E4), fontSize = 16.sp)
            LinearProgressIndicator(Modifier.fillMaxWidth().height(7.dp), color = MaterialTheme.colorScheme.primary, trackColor = Color(0xFF3B3B42))
            Text("O tempo depende do tamanho do catálogo e da resposta do provedor.", color = Color(0xFF9F9FA7), fontSize = 12.sp)
        }
    }
}

@Composable private fun WelcomeOverlay(modifier: Modifier = Modifier, onFinished: () -> Unit) {
    val markScale = remember { Animatable(.62f) }
    val markAlpha = remember { Animatable(0f) }
    val wordAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        markAlpha.animateTo(1f, tween(260))
        markScale.animateTo(1.13f, tween(520))
        markScale.animateTo(1f, tween(220))
        wordAlpha.animateTo(1f, tween(500))
        delay(1_050)
        markAlpha.animateTo(0f, tween(340))
        onFinished()
    }
    Box(modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.alpha(markAlpha.value)) {
            Text("P", color = MaterialTheme.colorScheme.primary, fontSize = 112.sp, lineHeight = 116.sp, fontWeight = FontWeight.Black, modifier = Modifier.scale(markScale.value))
            Text("PEDROFLIX", color = MaterialTheme.colorScheme.primary, fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp, modifier = Modifier.alpha(wordAlpha.value))
        }
    }
}

@Composable private fun HomeScreen(
    channels: List<MediaContent>, movies: List<MediaContent>, series: List<MediaContent>, favorites: List<MediaContent>, history: List<ResumeItem>, rails: List<FeedRail>, noSources: Boolean,
    listState: LazyListState,
    heroFocusRequester: FocusRequester, navFocusRequester: FocusRequester,
    onPlay: (MediaContent) -> Unit, onOpen: (MediaContent) -> Unit, onManage: () -> Unit
) {
    val featured = remember(movies, series, channels) {
        movies.firstOrNull { !it.backdropUrl.isNullOrBlank() || !it.description.isNullOrBlank() }
            ?: series.firstOrNull { !it.backdropUrl.isNullOrBlank() || !it.description.isNullOrBlank() }
            ?: channels.firstOrNull { !it.backdropUrl.isNullOrBlank() || !it.description.isNullOrBlank() }
            ?: movies.firstOrNull() ?: series.firstOrNull() ?: channels.firstOrNull()
    }
    val firstCardRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val railRevealOffsetPx = with(LocalDensity.current) { 100.dp.toPx() }
    val hasRows = history.isNotEmpty() || favorites.isNotEmpty() || rails.isNotEmpty()
    val firstRowIndex = 1 + if (noSources) 1 else 0
    val moveToFirstRail: (() -> Unit)? = if (hasRows) ({
        scope.launch {
            listState.scrollToItem(firstRowIndex)
            listState.scrollBy(-railRevealOffsetPx)
            delay(24)
            runCatching { firstCardRequester.requestFocus() }
        }
    }) else null
    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 70.dp)) {
        item { StreamingHero(featured, "Sua TV, do seu jeito", heroFocusRequester, navFocusRequester, moveToFirstRail, onAction = { if (featured == null) onManage() else if (featured.type == ContentType.LIVE) onPlay(featured) else onOpen(featured) }) }
        if (noSources) item { EmptyState("Nenhuma fonte configurada", "Use Listas para importar uma playlist M3U/M3U8 ou conectar uma conta Xtream.", onManage) }
        if (history.isNotEmpty()) item { ResumeRail(history, onPlay, firstCardRequester, heroFocusRequester) }
        if (favorites.isNotEmpty()) item { ContentRail("Minha lista", favorites, onPlay, onOpen, if (history.isEmpty()) firstCardRequester else null, heroFocusRequester) }
        rails.forEachIndexed { index, rail -> item(rail.id) {
            ContentRail(rail.title, rail.items, onPlay, onOpen, if (history.isEmpty() && favorites.isEmpty() && index == 0) firstCardRequester else null, heroFocusRequester)
        } }
    }
}

private data class FeedRail(val id: String, val title: String, val items: List<MediaContent>)
private data class PreparedFeeds(
    val home: List<FeedRail> = emptyList(),
    val movies: List<FeedRail> = emptyList(),
    val series: List<FeedRail> = emptyList()
)

private fun prepareFeeds(movies: List<MediaContent>, series: List<MediaContent>, channels: List<MediaContent>): PreparedFeeds {
    val movieRails = dynamicRails("Filmes", movies, includeYears = true)
    val seriesRails = dynamicRails("Séries", series, includeYears = true)
    val channelRails = dynamicRails("TV", channels, includeYears = false, maxRails = 10)
    val home = buildList {
        if (movies.isNotEmpty()) add(FeedRail("home:movies", "Filmes em destaque", movies.take(40)))
        if (series.isNotEmpty()) add(FeedRail("home:series", "Séries para maratonar", series.take(40)))
        if (channels.isNotEmpty()) add(FeedRail("home:live", "Agora na TV", channels.take(40)))
        addAll(movieRails.take(14))
        addAll(seriesRails.take(14))
        addAll(channelRails)
    }
    return PreparedFeeds(home, movieRails, seriesRails)
}

private fun dynamicRails(prefix: String, content: List<MediaContent>, includeYears: Boolean, maxRails: Int = Int.MAX_VALUE): List<FeedRail> {
    val result = ArrayList<FeedRail>()
    val categories = java.util.TreeMap<String, MutableList<MediaContent>>(String.CASE_INSENSITIVE_ORDER)
    val genres = java.util.TreeMap<String, MutableList<MediaContent>>(String.CASE_INSENSITIVE_ORDER)
    val years = java.util.TreeMap<String, MutableList<MediaContent>>(compareByDescending { it })
    content.forEach { item ->
        categories.getOrPut(item.category.trim().ifBlank { "Sem categoria" }) { ArrayList() }
            .takeIf { it.size < 80 }?.add(item)
        item.genre.orEmpty().split(',', '/', '|').asSequence().map(String::trim).filter(String::isNotBlank).distinct().forEach { genre ->
            genres.getOrPut(genre) { ArrayList() }.takeIf { it.size < 80 }?.add(item)
        }
        if (includeYears) item.year?.takeIf(String::isNotBlank)?.let { year ->
            years.getOrPut(year) { ArrayList() }.takeIf { it.size < 80 }?.add(item)
        }
    }
    val recent = content.asSequence().filter { it.addedAtMs != null }.sortedByDescending { it.addedAtMs }.take(40).toList()
    if (recent.isNotEmpty()) result += FeedRail("$prefix:recent", "Novidades em $prefix", recent)
    categories.forEach { (category, items) ->
        if (result.size >= maxRails) return result
        result += FeedRail("$prefix:category:$category", category, items)
    }
    genres.forEach { (genre, items) ->
        if (result.size >= maxRails) return result
        if (items.size >= 2) result += FeedRail("$prefix:genre:$genre", "$prefix para quem gosta de $genre", items)
    }
    years.forEach { (year, items) ->
        if (result.size >= maxRails) return result
        if (items.size >= 2) result += FeedRail("$prefix:year:$year", "$prefix de $year", items)
    }
    return result
}

@Composable private fun BrowseScreen(
    title: String,
    contents: List<MediaContent>,
    history: List<ResumeItem>,
    favorites: List<MediaContent>,
    rails: List<FeedRail>,
    listState: LazyListState,
    heroFocusRequester: FocusRequester,
    navFocusRequester: FocusRequester,
    onPlay: (MediaContent) -> Unit,
    onOpen: (MediaContent) -> Unit
) {
    if (contents.isEmpty()) { EmptyState("Sem $title disponíveis", "As fontes ativas não forneceram itens para este catálogo.", {}) ; return }
    val featured = remember(contents) { contents.firstOrNull { !it.backdropUrl.isNullOrBlank() || !it.description.isNullOrBlank() } ?: contents.first() }
    val firstCardRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val railRevealOffsetPx = with(LocalDensity.current) { 100.dp.toPx() }
    val moveToFirstRail: () -> Unit = {
        scope.launch {
            listState.scrollToItem(1)
            listState.scrollBy(-railRevealOffsetPx)
            delay(24)
            runCatching { firstCardRequester.requestFocus() }
        }
    }
    LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 70.dp)) {
        item { StreamingHero(featured, title, heroFocusRequester, navFocusRequester, moveToFirstRail, onAction = { onOpen(featured) }) }
        if (history.isNotEmpty()) item { ResumeRail(history, onPlay, firstCardRequester, heroFocusRequester) }
        if (favorites.isNotEmpty()) item { ContentRail("Minha lista", favorites, onPlay, onOpen, if (history.isEmpty()) firstCardRequester else null, heroFocusRequester) }
        item { ContentRail(if (title == "Séries") "Séries para maratonar" else "Filmes para você explorar", contents.take(50), onPlay, onOpen, if (history.isEmpty() && favorites.isEmpty()) firstCardRequester else null, heroFocusRequester) }
        rails.forEach { rail -> item(rail.id) { ContentRail(rail.title, rail.items, onPlay, onOpen) } }
    }
}

@Composable private fun StreamingHero(
    featured: MediaContent?,
    fallbackTitle: String,
    focusRequester: FocusRequester,
    navFocusRequester: FocusRequester,
    onMoveDown: (() -> Unit)?,
    onAction: () -> Unit
) {
    val visualPerformance = LocalVisualPerformanceProfile.current
    Box(Modifier.fillMaxWidth().height(430.dp)) {
        featured?.let { item ->
            val image = item.backdropUrl ?: item.posterUrl ?: item.logoUrl
            if (image != null) AsyncImage(
                image,
                item.title,
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                filterQuality = if (visualPerformance.useHighQualityImageSampling) FilterQuality.Medium else FilterQuality.Low
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF050505), Color(0xF5050505), Color(0x85050505), Color.Transparent))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Color(0xB8050505), Color(0xFF050505)))))
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.52f).padding(start = 44.dp, top = 54.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(featured?.title ?: fallbackTitle, color = Color.White, fontSize = 42.sp, lineHeight = 45.sp, fontWeight = FontWeight.Black, maxLines = 2)
            featured?.metadataLine()?.takeIf(String::isNotBlank)?.let { Text(it, color = Color(0xFFE2E2E2), fontSize = 15.sp, fontWeight = FontWeight.SemiBold) }
            Text(featured?.description ?: "Adicione uma lista M3U ou uma conta Xtream para construir sua experiência PEDROFLIX.", color = Color(0xFFD5D5D5), fontSize = 16.sp, lineHeight = 21.sp, maxLines = 4)
            Spacer(Modifier.height(5.dp))
            TvActionButton(
                if (featured == null) "Configurar agora" else if (featured.type == ContentType.LIVE) "▶ Assistir ao vivo" else "▶ Ver detalhes",
                modifier = Modifier
                    .semantics { contentDescription = "Ação do destaque" }
                    .focusProperties { up = navFocusRequester }
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown && onMoveDown != null) {
                            onMoveDown()
                            true
                        } else false
                    },
                primary = true,
                onClick = onAction
            )
        }
    }
}

private fun MediaContent.metadataLine(): String = listOfNotNull(
    year,
    rating?.let { "★ $it" },
    durationMinutes?.let { "${it} min" },
    genre?.takeIf(String::isNotBlank) ?: category.takeIf { it != "Sem categoria" }
).joinToString("  •  ")

@Composable private fun MyIptvScreen(
    channels: List<MediaContent>,
    movies: List<MediaContent>,
    series: List<MediaContent>,
    favorites: List<MediaContent>,
    viewModel: MainViewModel,
    onOpen: (MediaContent) -> Unit
) {
    var section by rememberSaveable { mutableStateOf(ContentType.LIVE) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 36.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Meu IPTV", color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.Black)
            Text("A organização clássica do seu provedor, com categorias reais da lista.", color = Color(0xFFC8C8CD), fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(ContentType.LIVE to "TV ao vivo", ContentType.MOVIE to "Filmes", ContentType.SERIES to "Séries").forEach { (type, label) ->
                    TvFilterChip(label, section == type) { section = type }
                }
                TvFilterChip("Minha lista", section == ContentType.EPISODE) { section = ContentType.EPISODE }
            }
        }
        Box(Modifier.weight(1f)) {
            when (section) {
                ContentType.LIVE -> LiveScreen(channels, viewModel)
                ContentType.MOVIE -> ConventionalCatalog("Filmes", movies, viewModel::play, onOpen)
                ContentType.SERIES -> ConventionalCatalog("Séries", series, viewModel::play, onOpen)
                ContentType.EPISODE -> ConventionalCatalog("Minha lista", favorites, viewModel::play, onOpen)
            }
        }
    }
}

@Composable private fun ConventionalCatalog(title: String, contents: List<MediaContent>, onPlay: (MediaContent) -> Unit, onOpen: (MediaContent) -> Unit) {
    if (contents.isEmpty()) { EmptyState("Nenhum conteúdo em $title", "Atualize uma fonte ou adicione itens à sua lista.", {}) ; return }
    val rails by produceState<List<ConventionalRail>>(emptyList(), title, contents) {
        value = withContext(Dispatchers.Default) { conventionalRails(title, contents) }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 60.dp)) {
        rails.forEach { rail -> item(rail.title) { ContentRail(rail.title, rail.items, onPlay, onOpen) } }
    }
}

@Composable private fun ResumeRail(
    items: List<ResumeItem>,
    onPlay: (MediaContent) -> Unit,
    initialFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null
) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp)) {
        Text("Continuar assistindo", Modifier.padding(horizontal = 36.dp, vertical = 8.dp), fontSize = 21.sp)
        LazyRow(contentPadding = PaddingValues(horizontal = 36.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            itemsIndexed(items, key = { _, entry -> "${entry.content.sourceId}-${entry.content.id}" }) { index, entry ->
                val focusModifier = if (index == 0 && initialFocusRequester != null) {
                    Modifier
                        .then(if (upFocusRequester != null) Modifier.focusProperties { up = upFocusRequester } else Modifier)
                        .focusRequester(initialFocusRequester)
                } else Modifier
                ContentCard(entry.content, { onPlay(entry.content) }, modifier = focusModifier, progress = entry.positionMs.toFloat() / entry.durationMs.coerceAtLeast(1))
            }
        }
    }
}

@Composable private fun LiveScreen(channels: List<MediaContent>, viewModel: MainViewModel) {
    val epg by viewModel.epg.collectAsStateWithLifecycle()
    var guideChannel by remember { mutableStateOf<MediaContent?>(null) }
    if (channels.isEmpty()) { EmptyState("Sem canais carregados", "Adicione ou atualize uma lista para ver canais ao vivo.", {}) ; return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 36.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("TV ao vivo", fontSize = 28.sp); Text("DVR/timeshift é ativado automaticamente quando o stream disponibiliza janela ao vivo.", color = Color(0xFFBBBBBB), fontSize = 14.sp); Spacer(Modifier.height(8.dp)) }
        items(channels, key = { "${it.sourceId}-${it.id}" }) { channel ->
            ChannelRow(channel, onClick = { viewModel.play(channel) }, onFavorite = { viewModel.toggleFavorite(channel) }, onGuide = { guideChannel = channel; viewModel.loadEpg(channel) })
        }
        guideChannel?.let { channel -> item { EpgPanel(channel, epg, onCatchup = { viewModel.playCatchup(channel, it) }, onClose = { guideChannel = null }) } }
    }
}

@Composable private fun EpgPanel(channel: MediaContent, state: LoadState<List<EpgProgram>>, onCatchup: (EpgProgram) -> Unit, onClose: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Guia: ${channel.title}", Modifier.weight(1f), fontSize = 20.sp); TextButton(onClick = onClose) { Text("Fechar") } }
            when (state) {
                LoadState.Idle, LoadState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)); Text("Carregando guia...") }
                is LoadState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                is LoadState.Data -> if (state.value.isEmpty()) Text("Sem programação XMLTV para este canal.", color = Color(0xFFBBBBBB)) else state.value.forEach { programme ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text("${programme.timeRange()}  ${programme.title}"); programme.description?.let { Text(it, color = Color(0xFFBBBBBB), fontSize = 13.sp, maxLines = 1) } }
                        if (programme.isPast && !channel.catchupMode.isNullOrBlank()) TvActionButton("Rever", compact = true) { onCatchup(programme) }
                    }
                }
            }
        }
    }
}

@Composable private fun CatalogScreen(title: String, contents: List<MediaContent>, onPlay: (MediaContent) -> Unit, onOpen: (MediaContent) -> Unit) {
    if (contents.isEmpty()) { EmptyState("Sem $title disponíveis", "Esta fonte não forneceu itens para esse catálogo.", {}) ; return }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 12.dp)) {
        item { Text(title, Modifier.padding(horizontal = 36.dp), fontSize = 28.sp) }
        item { ContentRail("Todos", contents, onPlay, onOpen) }
    }
}

@Composable private fun ContentDetailsScreen(content: MediaContent, viewModel: MainViewModel, onBack: () -> Unit) {
    val episodes by viewModel.episodes.collectAsStateWithLifecycle()
    val detailState by viewModel.details.collectAsStateWithLifecycle()
    val displayContent = (detailState as? LoadState.Data)?.value
        ?.takeIf { it.sourceId == content.sourceId && it.id == content.id } ?: content
    val loadedEpisodes = when (val state = episodes) {
        is LoadState.Data -> state.value
        else -> emptyList()
    }
    val seasons = remember(loadedEpisodes) {
        loadedEpisodes.map { it.category }.distinct().sortedWith(
            compareBy<String> { it.toIntOrNull() ?: Int.MAX_VALUE }.thenBy { it }
        )
    }
    var selectedSeason by rememberSaveable(content.sourceId, content.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(seasons) {
        if (selectedSeason !in seasons) selectedSeason = seasons.firstOrNull()
    }
    val selectedEpisodes = remember(loadedEpisodes, selectedSeason) {
        loadedEpisodes.filter { it.category == selectedSeason }
            .sortedWith(compareBy<MediaContent> { it.episodeNumber() ?: Int.MAX_VALUE }.thenBy { it.title })
    }
    BackHandler(onBack = onBack)
    LaunchedEffect(content.sourceId, content.id) {
        viewModel.loadDetails(content)
        if (content.type == ContentType.SERIES) viewModel.loadEpisodes(content)
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.fillMaxWidth()) {
                AsyncImage(displayContent.backdropUrl ?: displayContent.posterUrl ?: displayContent.logoUrl, displayContent.title, Modifier.width(300.dp).height(300.dp), contentScale = ContentScale.Crop)
                Column(Modifier.padding(start = 28.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(displayContent.title, color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black)
                    Text(displayContent.metadataLine(), color = Color(0xFFE0E0E0), fontWeight = FontWeight.SemiBold)
                    displayContent.description?.let { Text(it, color = Color(0xFFE4E4E4), fontSize = 16.sp, lineHeight = 21.sp, maxLines = 6) }
                    displayContent.cast?.let { Text("Elenco: $it", color = Color(0xFFBDBDC4), fontSize = 13.sp, maxLines = 2) }
                    displayContent.director?.let { Text("Direção: $it", color = Color(0xFFBDBDC4), fontSize = 13.sp, maxLines = 1) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (displayContent.type == ContentType.MOVIE) TvActionButton("▶ Assistir", primary = true) { viewModel.play(displayContent) }
                        if (content.type == ContentType.SERIES && selectedEpisodes.isNotEmpty()) {
                            TvActionButton("Reproduzir ${selectedEpisodes.first().episodeCode()}", primary = true) { viewModel.play(selectedEpisodes.first()) }
                        }
                        TvActionButton(if (displayContent.isFavorite) "✓ Minha lista" else "+ Minha lista") { viewModel.toggleFavorite(displayContent) }
                        TvActionButton("Voltar", onClick = onBack)
                    }
                }
            }
        }
        if (content.type == ContentType.SERIES) {
            item("episodes-title") {
                Text("Episódios", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            }
            when (val currentEpisodes = episodes) {
                LoadState.Idle, LoadState.Loading -> item("episodes-loading") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(30.dp), strokeWidth = 3.dp)
                        Text("Carregando temporadas e episódios…", color = Color(0xFFCACAD0))
                    }
                }
                is LoadState.Error -> item("episodes-error") { Text(currentEpisodes.message, color = MaterialTheme.colorScheme.error) }
                is LoadState.Data -> if (currentEpisodes.value.isEmpty()) {
                    item("episodes-empty") { Text("Esta série não possui episódios disponíveis.", color = Color(0xFFCACAD0)) }
                } else {
                    item("season-selector") {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text("Escolha a temporada", color = Color(0xFFBDBDC5), fontSize = 14.sp)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                                items(seasons, key = { it }) { season ->
                                    TvFilterChip(season.displaySeasonName(), selected = selectedSeason == season) { selectedSeason = season }
                                }
                            }
                            Text(
                                "${selectedSeason?.displaySeasonName().orEmpty()} • ${selectedEpisodes.size} ${if (selectedEpisodes.size == 1) "episódio" else "episódios"}",
                                color = Color(0xFF9E9EA6),
                                fontSize = 13.sp
                            )
                        }
                    }
                    items(selectedEpisodes, key = { "${it.sourceId}-${it.id}" }) { episode ->
                        EpisodeRow(episode) { viewModel.play(episode) }
                    }
                    item("episodes-bottom-space") { Spacer(Modifier.height(28.dp)) }
                }
            }
        }
    }
}

@Composable private fun EpisodeRow(episode: MediaContent, onPlay: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        color = if (focused) Color(0xFF421216) else MaterialTheme.colorScheme.surface,
        contentColor = Color.White,
        shape = RoundedCornerShape(9.dp),
        border = if (focused) BorderStroke(4.dp, Color.White) else BorderStroke(1.dp, Color(0xFF34343A)),
        modifier = Modifier.fillMaxWidth().height(126.dp).onFocusChanged { focused = it.isFocused }.clickable(onClick = onPlay)
    ) {
        Row(Modifier.fillMaxSize().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(episode.episodeCode(), Modifier.width(58.dp), color = if (focused) Color.White else MaterialTheme.colorScheme.primary, fontSize = 18.sp, fontWeight = FontWeight.Black)
            Surface(Modifier.width(168.dp).height(94.dp), color = Color(0xFF101014), shape = RoundedCornerShape(6.dp)) {
                AsyncImage(episode.posterUrl ?: episode.logoUrl, episode.episodeDisplayTitle(), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.padding(horizontal = 18.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(episode.episodeDisplayTitle(), color = Color.White, fontSize = 18.sp, fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold, maxLines = 2)
                val episodeMeta = listOfNotNull(episode.durationMinutes?.let { "${it} min" }, episode.year, episode.rating?.let { "★ $it" }).joinToString(" • ")
                if (episodeMeta.isNotBlank()) Text(episodeMeta, color = Color(0xFFE0E0E4), fontSize = 12.sp, maxLines = 1)
                Text(episode.description ?: episode.category.displaySeasonName(), color = Color(0xFFC4C4CB), fontSize = 13.sp, maxLines = 2)
            }
            Text("REPRODUZIR", color = if (focused) Color.White else MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
    }
}

private fun String.displaySeasonName(): String = when (trim().toIntOrNull()) {
    0 -> "Especiais"
    null -> if (startsWith("temporada", true) || startsWith("season", true)) this else "Temporada $this"
    else -> "Temporada ${trim().toInt()}"
}

private fun MediaContent.episodeNumber(): Int? = Regex("S\\d+E(\\d+)", RegexOption.IGNORE_CASE)
    .find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()

private fun MediaContent.episodeCode(): String = episodeNumber()?.let { "E$it" } ?: "EP"
private fun MediaContent.episodeDisplayTitle(): String = title.substringAfter(" • ", title).trim()

@Composable private fun ContentRail(
    title: String,
    items: List<MediaContent>,
    onPlay: (MediaContent) -> Unit,
    onOpen: (MediaContent) -> Unit,
    initialFocusRequester: FocusRequester? = null,
    upFocusRequester: FocusRequester? = null
) {
    Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 16.dp)) {
        Text(title, Modifier.padding(horizontal = 42.dp, vertical = 8.dp), color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
        LazyRow(contentPadding = PaddingValues(start = 42.dp, end = 118.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(items, key = { _, item -> "${item.sourceId}-${item.id}" }) { index, item ->
                val focusModifier = if (index == 0 && initialFocusRequester != null) {
                    Modifier
                        .then(if (upFocusRequester != null) Modifier.focusProperties { up = upFocusRequester } else Modifier)
                        .focusRequester(initialFocusRequester)
                } else Modifier
                ContentCard(item, { if (item.type == ContentType.LIVE || item.type == ContentType.EPISODE) onPlay(item) else onOpen(item) }, modifier = focusModifier)
            }
        }
    }
}

@Composable private fun ContentCard(item: MediaContent, onClick: () -> Unit, modifier: Modifier = Modifier, progress: Float? = null) {
    var focused by remember { mutableStateOf(false) }
    val visualPerformance = LocalVisualPerformanceProfile.current
    val focusScale = animatedFocusScale(focused, visualPerformance.cardScale)
    val cardShape = RoundedCornerShape(9.dp)
    Card(modifier = modifier
        .width(224.dp)
        .aspectRatio(16f / 9f)
        .scale(focusScale)
        .then(if (focused && visualPerformance.useSoftGlow) Modifier.shadow(10.dp, cardShape) else Modifier)
        .background(if (focused) Color(0x99E50914) else Color.Transparent, cardShape)
        .padding(2.dp)
        .semantics { contentDescription = "Conteúdo: ${item.title}" }
        .onFocusChanged { focused = it.isFocused }
        .clickable(onClick = onClick), border = if (focused) BorderStroke(4.dp, Color.White) else BorderStroke(1.dp, Color(0xFF303036)), colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1B1F), contentColor = Color.White), shape = RoundedCornerShape(7.dp)) {
        Box(Modifier.fillMaxSize()) {
            (item.backdropUrl ?: item.posterUrl ?: item.logoUrl)?.let { AsyncImage(
                it,
                item.title,
                Modifier.fillMaxSize().padding(if (item.type == ContentType.LIVE) 14.dp else 0.dp),
                contentScale = if (item.type == ContentType.LIVE) ContentScale.Fit else ContentScale.Crop,
                filterQuality = if (visualPerformance.useHighQualityImageSampling) FilterQuality.Medium else FilterQuality.Low
            ) }
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(70.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF0000000)))))
            Text(item.title, Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp), color = Color.White, maxLines = 2, fontSize = 14.sp, fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium)
            if (item.isFavorite) Text("MINHA LISTA", Modifier.align(Alignment.TopStart).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(bottomEnd = 5.dp)).padding(horizontal = 7.dp, vertical = 4.dp), color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            if (focused) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(5.dp).background(MaterialTheme.colorScheme.primary))
            progress?.let { Surface(Modifier.align(Alignment.BottomStart).fillMaxWidth(it).height(4.dp), color = MaterialTheme.colorScheme.primary) {} }
        }
    }
}

@Composable private fun ChannelRow(item: MediaContent, onClick: () -> Unit, onFavorite: () -> Unit, onGuide: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val visualPerformance = LocalVisualPerformanceProfile.current
    val focusScale = animatedFocusScale(focused, if (visualPerformance.tier == VisualPerformanceTier.REDUCED) 1.008f else 1.015f)
    val background by animateColorAsState(
        if (focused) Color(0xFF421216) else Color(0xFF1A1A1E),
        animationSpec = tween(visualPerformance.focusAnimationMs),
        label = "channel-background"
    )
    Surface(modifier = Modifier.fillMaxWidth().height(82.dp).scale(focusScale).onFocusChanged { focused = it.isFocused }.clickable(onClick = onClick), color = background, contentColor = Color.White, shape = RoundedCornerShape(9.dp), border = if (focused) BorderStroke(4.dp, Color.White) else BorderStroke(1.dp, Color(0xFF333338))) {
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(item.logoUrl, item.title, Modifier.size(54.dp), contentScale = ContentScale.Fit)
            Column(Modifier.padding(start = 16.dp).weight(1f)) { Text(item.title, color = Color.White, fontSize = 18.sp, fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium); Text(item.category, color = Color(0xFFCACAD0), fontSize = 13.sp) }
            if (!item.catchupMode.isNullOrBlank()) Text("CATCH-UP", color = MaterialTheme.colorScheme.primary, fontSize = 11.sp)
            TvActionButton("Guia", compact = true, onClick = onGuide)
            Spacer(Modifier.width(8.dp))
            TvActionButton(if (item.isFavorite) "Na lista" else "+ Lista", compact = true, onClick = onFavorite)
        }
    }
}

@Composable private fun SearchScreen(viewModel: MainViewModel, onOpen: (MediaContent) -> Unit) {
    val results by viewModel.search.collectAsStateWithLifecycle()
    val searching by viewModel.searching.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(SearchScope.ALL) }
    var voiceUnavailable by remember { mutableStateOf(false) }
    val voiceSearch = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = if (result.resultCode == Activity.RESULT_OK) result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() else null
        spoken?.let { query = it; viewModel.search(it, scope.type) }
    }
    LaunchedEffect(scope) { if (query.isNotBlank()) viewModel.search(query, scope.type) }
    Column(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 18.dp)) {
        Text("Buscar", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black)
        Text("Pesquise em todas as fontes ativas ou restrinja por tipo de conteúdo.", color = Color(0xFFB9B9C0), fontSize = 14.sp)
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(value = query, onValueChange = { query = it; viewModel.search(it, scope.type) }, label = { Text("Canal, filme, série, episódio ou categoria") }, singleLine = true, modifier = Modifier.width(590.dp))
            TvActionButton("Busca por voz", onClick = {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PROMPT, "Diga o que deseja assistir")
                if (intent.resolveActivity(context.packageManager) != null) voiceSearch.launch(intent) else voiceUnavailable = true
            })
        }
        if (voiceUnavailable) Text("A busca por voz não está disponível neste dispositivo. Use o teclado da TV.", color = Color(0xFFBBBBBB), fontSize = 13.sp)
        Row(Modifier.padding(top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SearchScope.entries.forEach { item -> TvFilterChip(item.label, selected = scope == item) { scope = item } }
        }
        if (searching) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp), color = MaterialTheme.colorScheme.primary, trackColor = Color(0xFF2D2D32))
        when {
            query.isBlank() -> Text("Digite ou fale um termo para começar.", color = Color(0xFFB9B9C0), modifier = Modifier.padding(top = 24.dp))
            !searching && results.isEmpty() -> Text("Nenhum resultado para “$query” em ${scope.label.lowercase()}.", color = Color(0xFFB9B9C0), modifier = Modifier.padding(top = 24.dp))
            else -> LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 30.dp)) {
                if (scope == SearchScope.ALL) {
                    SearchScope.entries.drop(1).forEach { section ->
                        val sectionItems = results.filter { it.type == section.type }
                        if (sectionItems.isNotEmpty()) item(section.name) { ContentRail("${section.label} • ${sectionItems.size}", sectionItems, onOpen, onOpen) }
                    }
                } else item { ContentRail("${scope.label} • ${results.size}", results, onOpen, onOpen) }
            }
        }
    }
}

@Composable private fun SettingsHubScreen(sources: List<PlaylistSource>, busy: Boolean, viewModel: MainViewModel) {
    var section by rememberSaveable { mutableStateOf("preferences") }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Configurações", color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.Black)
                Text("Preferências e fontes IPTV em um único lugar.", color = Color(0xFFBFBFC5), fontSize = 14.sp)
            }
            TvFilterChip("Preferências", section == "preferences") { section = "preferences" }
            Spacer(Modifier.width(10.dp))
            TvFilterChip("Listas IPTV", section == "sources") { section = "sources" }
        }
        Box(Modifier.weight(1f)) {
            if (section == "sources") SourcesScreen(sources, busy, viewModel) else SettingsScreen(viewModel)
        }
    }
}

@Composable private fun SourcesScreen(sources: List<PlaylistSource>, busy: Boolean, viewModel: MainViewModel) {
    var epgUrl by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<PlaylistSource?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { viewModel.addM3uFile("Arquivo M3U", it, epgUrl) } }
    var type by remember { mutableStateOf("M3U") }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { Text("Listas e credenciais", fontSize = 28.sp); Text("Credenciais Xtream são cifradas no dispositivo. Prefira HTTPS: URLs HTTP trafegam sem criptografia.", color = Color(0xFFBBBBBB), fontSize = 14.sp) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvFilterChip("M3U / M3U8", selected = type == "M3U") { type = "M3U" }
                TvFilterChip("Xtream Codes", selected = type == "XTREAM") { type = "XTREAM" }
                TvActionButton("Importar arquivo") { picker.launch(arrayOf("audio/x-mpegurl", "application/x-mpegURL", "text/plain", "application/octet-stream")) }
            }
        }
        item {
            Column(Modifier.fillMaxWidth(0.68f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nome da fonte") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(url, { url = it }, label = { Text(if (type == "M3U") "URL HTTP/HTTPS da playlist" else "URL HTTP/HTTPS do servidor") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(epgUrl, { epgUrl = it }, label = { Text("URL XMLTV (opcional; detectada automaticamente quando possível)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (type == "XTREAM") { OutlinedTextField(user, { user = it }, label = { Text("Usuário") }, singleLine = true, modifier = Modifier.fillMaxWidth()); OutlinedTextField(password, { password = it }, label = { Text("Senha") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth()) }
                TvActionButton(if (busy) "Sincronizando…" else "Salvar e atualizar", primary = true, enabled = !busy, onClick = { if (type == "M3U") viewModel.addM3uUrl(name, url, epgUrl) else viewModel.addXtream(name, url, user, password, epgUrl) })
            }
        }
        item { HorizontalDivider() }
        if (sources.isEmpty()) item { Text("Ainda não há fontes adicionadas.", color = Color(0xFFBBBBBB)) }
        items(sources, key = { it.id }) { source ->
            Surface(color = Color(0xFF1A1A1E), contentColor = Color.White, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, Color(0xFF35353B)), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(source.name, fontSize = 18.sp); Text("${source.type} • ${if (source.epgUrl == null) "sem XMLTV" else "XMLTV configurado"}", color = Color(0xFFBBBBBB), fontSize = 13.sp) }
                    Switch(checked = source.enabled, onCheckedChange = { viewModel.setSourceEnabled(source, it) }, enabled = !busy)
                    Spacer(Modifier.width(8.dp)); TvActionButton("Editar", compact = true, enabled = !busy) { editing = source }
                    Spacer(Modifier.width(8.dp)); TvActionButton("Atualizar", compact = true, primary = true, enabled = !busy) { viewModel.refresh(source) }
                    if (source.epgUrl != null) { Spacer(Modifier.width(8.dp)); TvActionButton("EPG", compact = true, enabled = !busy) { viewModel.refreshEpg(source) } }
                    Spacer(Modifier.width(8.dp)); TvActionButton("Remover", compact = true, enabled = !busy) { viewModel.remove(source) }
                }
            }
        }
    }
    editing?.let { source -> SourceEditDialog(source, busy, onDismiss = { editing = null }) { name, url, xmltv, username, password ->
        viewModel.updateSource(source, name, url, xmltv, username, password)
        editing = null
    } }
}

@Composable private fun SourceEditDialog(source: PlaylistSource, busy: Boolean, onDismiss: () -> Unit, onSave: (String, String, String, String, String) -> Unit) {
    var name by remember(source.id) { mutableStateOf(source.name) }
    var url by remember(source.id) { mutableStateOf(source.url) }
    var epgUrl by remember(source.id) { mutableStateOf(source.epgUrl.orEmpty()) }
    var username by remember(source.id) { mutableStateOf("") }
    var password by remember(source.id) { mutableStateOf("") }
    val localFile = source.url.startsWith("content:")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar fonte") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nome") }, singleLine = true)
                OutlinedTextField(url, { url = it }, label = { Text(if (localFile) "Arquivo importado" else "URL HTTP/HTTPS") }, singleLine = true, enabled = !localFile)
                OutlinedTextField(epgUrl, { epgUrl = it }, label = { Text("URL XMLTV (opcional)") }, singleLine = true)
                if (source.type == br.com.pedroflix.tv.domain.model.SourceType.XTREAM) {
                    OutlinedTextField(username, { username = it }, label = { Text("Novo usuário (opcional)") }, singleLine = true)
                    OutlinedTextField(password, { password = it }, label = { Text("Nova senha (opcional)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    Text("Deixe os dois campos em branco para manter as credenciais protegidas já salvas.", color = Color(0xFFBBBBBB), fontSize = 12.sp)
                }
            }
        },
        confirmButton = { Button(enabled = !busy, onClick = { onSave(name, url, epgUrl, username, password) }) { Text("Salvar e atualizar") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable private fun SettingsScreen(viewModel: MainViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Configurações", fontSize = 28.sp); Text("Preferências armazenadas localmente no dispositivo.", color = Color(0xFFBBBBBB)) }
        item { PreferenceRow("Retomar filmes e episódios", "Exibe e aplica o progresso salvo em conteúdos sob demanda.", settings.resumeProgress, viewModel::setResumeProgress) }
        item { PreferenceRow("Próximo episódio automático", "Inicia o próximo episódio quando o atual termina.", settings.autoPlayNext, viewModel::setAutoPlayNext) }
        item { PreferenceRow("Retomar último canal", "Guarda o último canal ao vivo para a próxima abertura.", settings.resumeLastLive, viewModel::setResumeLastLive) }
        item { PreferenceRow("Diagnóstico de reprodução", "Mostra informações técnicas durante o player.", settings.diagnosticsEnabled, viewModel::setDiagnostics) }
        item { TvActionButton("Limpar cache de imagens e arquivos temporários", onClick = viewModel::clearTemporaryCache) }
        item { Text("Timeshift só aparece em streams ao vivo cuja fonte informe uma janela DVR pesquisável. Catch-up exige XMLTV e suporte explícito da fonte.", color = Color(0xFFBBBBBB), fontSize = 14.sp, modifier = Modifier.padding(top = 16.dp)) }
    }
}

@Composable private fun PreferenceRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, contentColor = Color.White, shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, Color(0xFF34343A)), modifier = Modifier.fillMaxWidth()) { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(title, color = Color.White, fontSize = 18.sp); Text(subtitle, color = Color(0xFFBBBBBB), fontSize = 13.sp) }; Switch(checked = checked, onCheckedChange = onChange) } }
}

@Composable private fun EmptyState(title: String, body: String, action: () -> Unit) { Column(Modifier.fillMaxWidth().padding(36.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { Text(title, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold); Text(body, color = Color(0xFFBBBBBB), fontSize = 16.sp); TvActionButton("Gerenciar listas", Modifier.padding(top = 8.dp), primary = true, onClick = action) } }
@Composable private fun Notice(message: UiMessage, modifier: Modifier = Modifier, dismiss: () -> Unit) {
    val accent = if (message.isError) Color(0xFFFF5A64) else Color(0xFF54D18B)
    Surface(color = Color(0xF51A1A1E), contentColor = Color.White, modifier = modifier.width(760.dp).padding(24.dp), shape = RoundedCornerShape(9.dp), border = BorderStroke(3.dp, accent), shadowElevation = 14.dp) {
        Row(Modifier.padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (message.isError) "ERRO" else "CONCLUÍDO", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Black, modifier = Modifier.padding(end = 14.dp))
            Text(message.text, Modifier.weight(1f), color = Color.White, fontSize = 15.sp)
            TvActionButton("OK", compact = true, onClick = dismiss)
        }
    }
}

@Composable private fun PlayerScreen(target: PlaybackTarget, viewModel: MainViewModel, onExit: () -> Unit) {
    val context = LocalContext.current
    val preferences by viewModel.settings.collectAsStateWithLifecycle()
    val nextEpisode by viewModel.nextEpisode.collectAsStateWithLifecycle()
    val player = remember(context.applicationContext) { PedroflixPlayer(context.applicationContext) }
    val playbackController = player
    var error by remember { mutableStateOf<String?>(null) }
    var recoveryNotice by remember { mutableStateOf<String?>(null) }
    var statusVersion by remember { mutableIntStateOf(0) }
    var showTracks by remember { mutableStateOf(false) }
    var hudVisible by remember { mutableStateOf(true) }
    var nextEpisodeRequested by remember(target.content.sourceId, target.content.id) { mutableStateOf(false) }
    val playerViewRef = remember { AtomicReference<PlayerView?>(null) }
    val consumedRemoteKeys = remember { mutableSetOf<Int>() }
    val status = remember(statusVersion) { player.status() }
    val currentTarget by rememberUpdatedState(target)
    val handleRemoteKey: (KeyEvent) -> Boolean = { event ->
        if (event.action == KeyEvent.ACTION_UP && consumedRemoteKeys.remove(event.keyCode)) {
            true
        } else {
            val playerView = playerViewRef.get()
            val command = planPlayerRemoteCommand(
                keyCode = event.keyCode,
                action = event.action,
                controlsVisible = playerView?.isControllerFullyVisible ?: hudVisible
            )
            if (command == null) {
                false
            } else {
                consumedRemoteKeys += event.keyCode
                when (command) {
                    PlayerRemoteCommand.SHOW_HUD -> Unit
                    PlayerRemoteCommand.SEEK_BACK -> playbackController.seekBy(-15_000L)
                    PlayerRemoteCommand.SEEK_FORWARD -> playbackController.seekBy(15_000L)
                    PlayerRemoteCommand.TOGGLE_PLAY_PAUSE -> playbackController.togglePlayPause()
                    PlayerRemoteCommand.PLAY -> playbackController.play()
                    PlayerRemoteCommand.PAUSE -> playbackController.pause()
                }
                playerView?.showController()
                playerView?.post { playerView.requestFocus() }
                hudVisible = true
                statusVersion++
                true
            }
        }
    }
    val currentRemoteHandler = rememberUpdatedState(handleRemoteKey)
    val activity = context as? MainActivity
    DisposableEffect(activity) {
        val bridge: (KeyEvent) -> Boolean = { currentRemoteHandler.value(it) }
        activity?.installPlayerKeyHandler(bridge)
        onDispose { activity?.removePlayerKeyHandler(bridge) }
    }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(playbackException: androidx.media3.common.PlaybackException) {
                val recovery = player.recoverFrom(playbackException)
                if (recovery != null) {
                    error = null
                    recoveryNotice = recovery
                } else {
                    recoveryNotice = null
                    error = player.describeError(playbackException)
                }
            }
            override fun onEvents(player: Player, events: Player.Events) {
                if (hudVisible) statusVersion++
                if (player.isPlaying) recoveryNotice = null
                if (player.playbackState == Player.STATE_ENDED) viewModel.onPlaybackEnded(currentTarget)
            }
        }
        player.exoPlayer.addListener(listener)
        onDispose {
            playerViewRef.set(null)
            player.exoPlayer.removeListener(listener)
            player.release()
        }
    }
    LaunchedEffect(target.url, target.resumePositionMs) {
        error = null
        recoveryNotice = null
        player.play(
            target.url,
            target.content.title,
            target.resumePositionMs,
            isLive = target.content.type == ContentType.LIVE && !target.isCatchup
        )
    }
    LaunchedEffect(player, target) {
        var elapsedSeconds = 0
        while (isActive) {
            delay(1_000)
            if (hudVisible) statusVersion++
            elapsedSeconds++
            val remaining = player.exoPlayer.duration.takeIf { it != C.TIME_UNSET }?.minus(player.exoPlayer.currentPosition) ?: Long.MAX_VALUE
            if (remaining in 1..20_000 && target.content.type == ContentType.EPISODE && nextEpisode == null && !nextEpisodeRequested) {
                nextEpisodeRequested = true
                viewModel.loadNextEpisode(target.content)
            }
            if (elapsedSeconds % 10 == 0 && target.content.type != ContentType.LIVE) {
                viewModel.saveProgress(target, player.exoPlayer.currentPosition, player.exoPlayer.duration.takeIf { it != C.TIME_UNSET } ?: 0L)
            }
        }
    }
    BackHandler { viewModel.saveProgress(target, player.exoPlayer.currentPosition, player.exoPlayer.duration.takeIf { it != C.TIME_UNSET } ?: 0L); onExit() }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    useController = true
                    this.player = player.exoPlayer
                    controllerAutoShow = true
                    controllerShowTimeoutMs = 4_500
                    keepScreenOn = true
                    isFocusable = true
                    isFocusableInTouchMode = true
                    playerViewRef.set(this)
                    setOnKeyListener { _, _, event -> currentRemoteHandler.value(event) }
                    requestFocus()
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { visibility ->
                        hudVisible = visibility == View.VISIBLE
                        if (visibility != View.VISIBLE) post { requestFocus() }
                    })
                }
            },
            update = {
                it.player = player.exoPlayer
                it.setOnKeyListener { _, _, event -> currentRemoteHandler.value(event) }
                if (!hudVisible) it.post { it.requestFocus() }
            },
            modifier = Modifier.fillMaxSize()
        )
        if (hudVisible) {
            Column(Modifier.align(Alignment.TopStart).padding(24.dp)) {
                Text(if (target.isCatchup) "REPLAY • ${target.programme?.title ?: target.content.title}" else target.content.title, Modifier.background(Color(0x99000000)).padding(10.dp), color = Color.White, fontSize = 18.sp)
                if (status.timeshiftAvailable && !target.isCatchup) Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { TvActionButton("Voltar 30 s", compact = true) { player.seekBackInLiveWindow(); statusVersion++ }; TvActionButton("Ao vivo", compact = true, primary = true) { player.seekToLive(); statusVersion++ } }
            }
            Row(Modifier.align(Alignment.BottomStart).padding(26.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { TvActionButton("Áudio e legendas", compact = true) { showTracks = true }; if (preferences.diagnosticsEnabled) Text("${if (status.isBuffering) "Buffering" else if (status.isPlaying) "Reproduzindo" else "Pausado"}${if (status.timeshiftAvailable) " • DVR disponível" else ""}", Modifier.background(Color(0xCC000000), RoundedCornerShape(6.dp)).padding(10.dp), color = Color.White) }
        }
        recoveryNotice?.let { notice -> Text(notice, Modifier.align(Alignment.TopEnd).padding(24.dp).background(Color(0xE6222228), RoundedCornerShape(7.dp)).padding(horizontal = 16.dp, vertical = 12.dp), color = Color.White, fontSize = 14.sp) }
        if (nextEpisode != null && target.content.type == ContentType.EPISODE) Surface(Modifier.align(Alignment.BottomEnd).padding(26.dp), color = Color(0xF0202024), contentColor = Color.White, shape = RoundedCornerShape(8.dp), border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)) { Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) { Text("A seguir: ${nextEpisode!!.title}", Modifier.width(300.dp), color = Color.White, maxLines = 2); TvActionButton("Próximo", compact = true, primary = true) { viewModel.playNextEpisode(target.content) } } }
        error?.let { message -> Surface(Modifier.align(Alignment.Center).width(620.dp), color = Color(0xF0251012), contentColor = Color.White, shape = RoundedCornerShape(10.dp), border = BorderStroke(3.dp, Color(0xFFFF5A64))) { Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) { Text("Falha na reprodução", color = Color(0xFFFF737C), fontSize = 22.sp, fontWeight = FontWeight.Bold); Text(message, color = Color.White, fontSize = 16.sp); TvActionButton("Tentar novamente", primary = true) { error = null; player.retry() } } } }
    }
    if (showTracks) TrackDialog(player, onDismiss = { showTracks = false })
}

@Composable private fun TrackDialog(player: PedroflixPlayer, onDismiss: () -> Unit) {
    val audio = player.audioTracks(); val subtitles = player.subtitleTracks()
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Áudio e legendas") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Áudio", color = MaterialTheme.colorScheme.primary); if (audio.isEmpty()) Text("Nenhuma faixa de áudio adicional.") else audio.forEach { TrackButton(it) { player.selectAudio(it) } }
            Spacer(Modifier.height(8.dp)); Text("Legendas", color = MaterialTheme.colorScheme.primary)
            TextButton(onClick = { player.selectSubtitle(null); onDismiss() }) { Text("Desativar legendas") }
            if (subtitles.isEmpty()) Text("Nenhuma legenda disponível.") else subtitles.forEach { TrackButton(it) { player.selectSubtitle(it) } }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Fechar") } })
}

@Composable private fun TrackButton(option: TrackOption, onClick: () -> Unit) { TextButton(onClick = onClick) { Text("${if (option.selected) "✓ " else ""}${option.label}") } }
private fun EpgProgram.timeRange(): String = "${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(startMs))} – ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(endMs))}"
