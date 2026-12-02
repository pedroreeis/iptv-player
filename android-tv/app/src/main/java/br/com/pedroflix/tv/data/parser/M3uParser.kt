package br.com.pedroflix.tv.data.parser

import br.com.pedroflix.tv.data.local.ContentEntity
import java.io.BufferedReader
import java.io.Reader
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale

/** Line-oriented parser: safe for large playlists and tolerant of harmless unknown tags. */
class M3uParser {
    fun parse(reader: Reader, sourceId: Long): List<ContentEntity> = parseWithMetadata(reader, sourceId).channels

    fun parseWithMetadata(reader: Reader, sourceId: Long): PlaylistParseResult {
        val result = ArrayList<ContentEntity>()
        var pending: Entry? = null
        var pendingGroup: String? = null
        var epgUrl: String? = null
        BufferedReader(reader).useLines { lines ->
            lines.forEach { raw ->
                val line = raw.trim().removePrefix("\uFEFF")
                when {
                    line.startsWith("#EXTM3U", ignoreCase = true) -> {
                        val attributes = attributes(line.substringAfter(' ', ""))
                        epgUrl = attributes["url-tvg"] ?: attributes["x-tvg-url"] ?: attributes["tvg-url"]
                    }
                    line.startsWith("#EXTINF:", ignoreCase = true) -> pending = extInf(line)
                    line.startsWith("#EXTGRP:", ignoreCase = true) -> {
                        pendingGroup = line.substringAfter(':').trim().ifBlank { null }
                        pending = pending?.copy(group = pendingGroup)
                    }
                    line.isNotEmpty() && !line.startsWith('#') && pending != null -> {
                        val entry = pending!!
                        val title = entry.title.ifBlank { entry.tvgName ?: "Canal sem nome" }
                        val category = entry.group ?: pendingGroup ?: "Sem categoria"
                        result += ContentEntity(
                            sourceId = sourceId,
                            // tvg-id identifies EPG channels, but is not guaranteed to be unique in a
                            // playlist (SD/HD/4K variants commonly share it). Keep a separate stable row id.
                            contentId = stableId(title, category, line),
                            type = "LIVE",
                            title = title,
                            normalizedTitle = title.normalize(),
                            streamUrl = line,
                            category = category,
                            logoUrl = entry.logo,
                            epgId = entry.tvgId?.takeIf { it.isNotBlank() },
                            catchupMode = entry.catchupMode,
                            catchupSource = entry.catchupSource,
                            catchupDays = entry.catchupDays,
                            streamExtension = line.substringBefore('?').substringAfterLast('.', "").takeIf { it.length in 2..5 }
                        )
                        pending = null
                    }
                }
            }
        }
        return PlaylistParseResult(result, epgUrl)
    }

    fun parseExtInf(line: String): ParsedMetadata = extInf(line).let {
        ParsedMetadata(it.tvgId, it.tvgName, it.logo, it.group, it.title)
    }

    private fun extInf(line: String): Entry {
        val body = line.substringAfter(':', "")
        val attributes = attributes(body)
        val title = body.substringAfterLast(',', "").trim()
        return Entry(
            title = title,
            tvgId = attributes["tvg-id"],
            tvgName = attributes["tvg-name"],
            logo = attributes["tvg-logo"],
            group = attributes["group-title"],
            catchupMode = attributes["catchup"]?.takeUnless { it.equals("default", true) || it.equals("none", true) },
            catchupSource = attributes["catchup-source"],
            catchupDays = attributes["catchup-days"]?.toIntOrNull()?.coerceIn(0, 31) ?: 0
        )
    }

    private fun attributes(value: String): Map<String, String> = attributeRegex.findAll(value).associate { match ->
        match.groupValues[1].lowercase(Locale.ROOT) to match.groupValues[3]
    }

    private fun stableId(title: String, group: String, url: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest("$title|$group|$url".toByteArray())
        return bytes.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun String.normalize() = Normalizer.normalize(this, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT)
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()
    private data class Entry(
        val title: String,
        val tvgId: String?,
        val tvgName: String?,
        val logo: String?,
        val group: String?,
        val catchupMode: String? = null,
        val catchupSource: String? = null,
        val catchupDays: Int = 0
    )
    data class ParsedMetadata(val tvgId: String?, val tvgName: String?, val logoUrl: String?, val groupTitle: String?, val title: String)
    data class PlaylistParseResult(val channels: List<ContentEntity>, val epgUrl: String?)

    private companion object {
        val attributeRegex = Regex("""([\w-]+)=(['"])(.*?)\2""")
    }
}
