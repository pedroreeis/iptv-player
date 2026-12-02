package br.com.pedroflix.tv.ui

import br.com.pedroflix.tv.domain.model.ContentType
import br.com.pedroflix.tv.domain.model.MediaContent
import java.text.Normalizer
import java.util.Locale

internal data class ConventionalRail(
    val title: String,
    val items: List<MediaContent>
)

private val repeatedWhitespace = Regex("\\s+")
private val leadingCategorySegment = Regex("^(.+?)\\s*(?:\\||:|/|\\p{Pd})\\s*(.+)$")

internal fun conventionalRailTitle(sectionTitle: String, rawCategory: String): String {
    val section = sectionTitle.trim().replace(repeatedWhitespace, " ")
    var suffix = rawCategory.trim().replace(repeatedWhitespace, " ").ifBlank { "Sem categoria" }
    val aliases = when (normalizeLabel(section)) {
        "filme", "filmes" -> setOf("filme", "filmes", "movie", "movies", "vod")
        "serie", "series" -> setOf("serie", "series", "seriado", "seriados", "show", "shows", "tv series")
        "tv", "tv ao vivo" -> setOf("tv", "tv ao vivo", "live tv", "televisao", "canal", "canais", "live", "ao vivo")
        else -> setOf(normalizeLabel(section))
    }

    // Only consume a provider's type marker when it is the complete leading
    // segment. Internal punctuation belongs to the category: for example,
    // "Sci-Fi", "Ação/Aventura" and "Cinema: Clássicos" must not be rewritten.
    while (true) {
        if (normalizeLabel(suffix) in aliases) return section
        val match = leadingCategorySegment.matchEntire(suffix) ?: break
        if (normalizeLabel(match.groupValues[1]) !in aliases) break
        suffix = match.groupValues[2].trim().replace(repeatedWhitespace, " ")
    }

    return "$section | $suffix"
}

internal fun conventionalRails(sectionTitle: String, contents: List<MediaContent>): List<ConventionalRail> {
    val groups = linkedMapOf<String, RailBucket>()
    contents.forEach { content ->
        val displayTitle = conventionalRailTitle(sectionTitle, content.category)
        val key = normalizeLabel(displayTitle)
        val bucket = groups.getOrPut(key) { RailBucket(displayTitle) }
        // The same logical item can arrive more than once when equivalent
        // provider categories are merged. Source id is part of the identity so
        // equal provider ids from two independently configured lists are kept.
        bucket.items.putIfAbsent(ContentIdentity(content.sourceId, content.type, content.id), content)
    }
    return groups.values
        .map { bucket -> ConventionalRail(bucket.title, bucket.items.values.toList()) }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
}

private data class ContentIdentity(val sourceId: Long, val type: ContentType, val contentId: String)

private class RailBucket(val title: String) {
    val items = linkedMapOf<ContentIdentity, MediaContent>()
}

private fun normalizeLabel(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "")
    .lowercase(Locale.ROOT)
    .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
    .trim()
