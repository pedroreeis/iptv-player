package br.com.pedroflix.tv.data.parser

import android.util.Xml
import br.com.pedroflix.tv.data.local.EpgChannelEntity
import br.com.pedroflix.tv.data.local.EpgProgramEntity
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.text.Normalizer
import java.util.Locale
import java.util.zip.GZIPInputStream

/** Streaming XMLTV parser. It only retains programme rows, avoiding a full XML document in memory. */
class XmltvParser {
    fun parse(input: InputStream, sourceId: Long): List<EpgProgramEntity> = parseWithChannels(input, sourceId).programmes

    fun parseWithChannels(input: InputStream, sourceId: Long): XmltvParseResult {
        val stream = input.buffered().let { buffered ->
            buffered.mark(2)
            val first = buffered.read(); val second = buffered.read(); buffered.reset()
            if (first == 0x1f && second == 0x8b) GZIPInputStream(buffered) else buffered
        }
        val parser = Xml.newPullParser().apply { setInput(stream, null) }
        val programmes = ArrayList<EpgProgramEntity>()
        val channels = ArrayList<EpgChannelEntity>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "channel" -> parseChannel(parser, sourceId)?.let(channels::add)
                    "programme" -> parseProgramme(parser, sourceId)?.let(programmes::add)
                }
            }
            event = parser.next()
        }
        return XmltvParseResult(programmes, channels)
    }

    private fun parseChannel(parser: XmlPullParser, sourceId: Long): EpgChannelEntity? {
        val channelId = parser.getAttributeValue(null, "id")?.trim().orEmpty()
        var displayName: String? = null
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.name == "channel") && event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) when (parser.name) {
                "display-name" -> if (displayName == null) displayName = parser.nextText().trim().ifBlank { null }
                else -> skipTag(parser)
            }
            event = parser.next()
        }
        val name = displayName ?: return null
        return if (channelId.isBlank()) null else EpgChannelEntity(sourceId, channelId, name, normalizeName(name))
    }

    private fun parseProgramme(parser: XmlPullParser, sourceId: Long): EpgProgramEntity? {
        val channelId = parser.getAttributeValue(null, "channel")?.trim().orEmpty()
        val start = parseDate(parser.getAttributeValue(null, "start")) ?: return skipProgramme(parser)
        val stop = parseDate(parser.getAttributeValue(null, "stop")) ?: return skipProgramme(parser)
        var title = "Programa sem título"
        var description: String? = null
        var event = parser.next()
        while (!(event == XmlPullParser.END_TAG && parser.name == "programme") && event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) when (parser.name) {
                "title" -> title = parser.nextText().trim().ifBlank { title }
                "desc" -> description = parser.nextText().trim().ifBlank { null }
                else -> skipTag(parser)
            }
            event = parser.next()
        }
        return if (channelId.isBlank() || stop <= start) null else EpgProgramEntity(sourceId, channelId, title, description, start, stop)
    }

    private fun skipProgramme(parser: XmlPullParser): Nothing? { skipTag(parser); return null }

    private fun skipTag(parser: XmlPullParser) {
        var depth = 1
        while (depth > 0) when (parser.next()) {
            XmlPullParser.START_TAG -> depth++
            XmlPullParser.END_TAG -> depth--
        }
    }

    internal fun parseDate(raw: String?): Long? {
        if (raw.isNullOrBlank() || raw.length < 14) return null
        return try {
            val date = LocalDateTime.parse(raw.take(14), DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
            val timezone = Regex("([+-])(\\d{2})(\\d{2})").find(raw)?.let { match ->
                val seconds = (match.groupValues[2].toInt() * 3600 + match.groupValues[3].toInt() * 60) * if (match.groupValues[1] == "-") -1 else 1
                ZoneOffset.ofTotalSeconds(seconds)
            } ?: ZoneOffset.UTC
            date.toInstant(timezone).toEpochMilli()
        } catch (_: Exception) { null }
    }

    companion object {
        fun normalizeName(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()
    }
}

data class XmltvParseResult(val programmes: List<EpgProgramEntity>, val channels: List<EpgChannelEntity>)
