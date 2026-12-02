package br.com.pedroflix.tv.domain.replay

import br.com.pedroflix.tv.domain.model.EpgProgram
import br.com.pedroflix.tv.domain.model.MediaContent
import java.net.URLEncoder
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Converts provider-declared catch-up formats to a playback URL. No recording or access bypass occurs. */
object CatchupUrlBuilder {
    fun build(channel: MediaContent, programme: EpgProgram): String? {
        if (!programme.isPast || channel.catchupMode.isNullOrBlank()) return null
        if (channel.catchupDays > 0 && programme.startMs < System.currentTimeMillis() - channel.catchupDays * 86_400_000L) return null
        return when (channel.catchupMode.lowercase()) {
            "xtream", "xc", "timeshift" -> buildXtream(channel, programme)
            else -> channel.catchupSource?.let { interpolate(it, programme) }
        }
    }

    private fun buildXtream(channel: MediaContent, programme: EpgProgram): String? {
        val parts = Regex("^(https?://.+?)/(?:live)/([^/]+)/([^/]+)/([^/.?]+)\\.([A-Za-z0-9]+)").find(channel.streamUrl) ?: return null
        val hours = ((programme.endMs - programme.startMs) / 3_600_000L).coerceAtLeast(1)
        val start = Instant.ofEpochMilli(programme.startMs).atZone(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm"))
        return "${parts.groupValues[1]}/timeshift/${parts.groupValues[2]}/${parts.groupValues[3]}/$hours/$start/${parts.groupValues[4]}.${parts.groupValues[5]}"
    }

    private fun interpolate(template: String, programme: EpgProgram): String {
        val start = Instant.ofEpochMilli(programme.startMs).atZone(ZoneOffset.UTC)
        val end = Instant.ofEpochMilli(programme.endMs).atZone(ZoneOffset.UTC)
        val duration = ((programme.endMs - programme.startMs) / 60_000L).coerceAtLeast(1)
        val values = mapOf(
            "{utc}" to programme.startMs.div(1000).toString(), "${'$'}{utc}" to programme.startMs.div(1000).toString(),
            "{start}" to start.format(DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm")), "${'$'}{start}" to start.format(DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm")), "${'$'}start" to start.format(DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm")),
            "{end}" to end.format(DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm")), "${'$'}{end}" to end.format(DateTimeFormatter.ofPattern("yyyy-MM-dd:HH-mm")),
            "{duration}" to duration.toString(), "${'$'}{duration}" to duration.toString()
        )
        return values.entries.fold(template) { url, (token, value) -> url.replace(token, URLEncoder.encode(value, "UTF-8").replace("+", "%20")) }
    }
}
