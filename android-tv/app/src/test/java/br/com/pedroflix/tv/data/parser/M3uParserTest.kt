package br.com.pedroflix.tv.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.StringReader

class M3uParserTest {
    private val parser = M3uParser()

    @Test fun `parses metadata, group and stream URL`() {
        val playlist = """
            #EXTM3U
            #EXTINF:-1 tvg-id="br.news" tvg-name="News BR" tvg-logo="https://images.example/news.png" group-title="Notícias", News Brasil
            https://stream.example/live/news.m3u8
        """.trimIndent()
        val channels = parser.parse(StringReader(playlist), 8)
        assertEquals(1, channels.size)
        assertEquals("br.news", channels.single().epgId)
        assertEquals("News Brasil", channels.single().title)
        assertEquals("Notícias", channels.single().category)
        assertEquals("https://stream.example/live/news.m3u8", channels.single().streamUrl)
    }

    @Test fun `keeps an uncategorized channel and ignores comments`() {
        val channels = parser.parse(StringReader("#EXTM3U\n# comment\n#EXTINF:-1, Canal 1\nhttps://example.test/a.ts"), 1)
        assertEquals("Sem categoria", channels.single().category)
        assertEquals("Canal 1", channels.single().title)
    }

    @Test fun `exposes absent optional metadata as null`() {
        val meta = parser.parseExtInf("#EXTINF:-1, Canal local")
        assertNull(meta.tvgId)
        assertEquals("Canal local", meta.title)
    }

    @Test fun `discovers XMLTV and catchup metadata`() {
        val parsed = parser.parseWithMetadata(StringReader("""
            #EXTM3U url-tvg="https://guide.example/epg.xml.gz"
            #EXTINF:-1 tvg-id="movie.one" catchup="append" catchup-days="7" catchup-source="https://replay.example/{utc}", Movie One
            https://stream.example/live/movie.m3u8
        """.trimIndent()), 3)

        assertEquals("https://guide.example/epg.xml.gz", parsed.epgUrl)
        assertEquals("append", parsed.channels.single().catchupMode)
        assertEquals(7, parsed.channels.single().catchupDays)
        assertEquals("https://replay.example/{utc}", parsed.channels.single().catchupSource)
    }
}
