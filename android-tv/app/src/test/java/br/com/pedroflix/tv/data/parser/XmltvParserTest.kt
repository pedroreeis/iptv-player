package br.com.pedroflix.tv.data.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream

@RunWith(RobolectricTestRunner::class)
class XmltvParserTest {
    @Test fun `streams valid programmes and ignores malformed entries`() {
        val xml = """
            <tv>
              <channel id="br.news"><display-name>Noticias Brasil</display-name></channel>
              <programme channel="br.news" start="20240101100000 -0300" stop="20240101110000 -0300">
                <title>Morning news</title><desc>Headlines</desc>
              </programme>
              <programme channel="bad" start="invalid" stop="20240101110000 +0000"><title>Ignored</title></programme>
            </tv>
        """.trimIndent()
        val rows = XmltvParser().parse(ByteArrayInputStream(xml.toByteArray()), 7)

        assertEquals(1, rows.size)
        assertEquals("br.news", rows.single().channelId)
        assertEquals("Morning news", rows.single().title)
        assertEquals("Headlines", rows.single().description)

        val withChannels = XmltvParser().parseWithChannels(ByteArrayInputStream(xml.toByteArray()), 7)
        assertEquals("br.news", withChannels.channels.single().channelId)
        assertEquals("noticias brasil", withChannels.channels.single().normalizedName)
    }

    @Test fun `rejects invalid XMLTV date`() {
        assertNull(XmltvParser().parseDate("bad date"))
    }
}
