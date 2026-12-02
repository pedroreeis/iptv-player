package br.com.pedroflix.tv.domain.replay

import br.com.pedroflix.tv.domain.model.ContentType
import br.com.pedroflix.tv.domain.model.EpgProgram
import br.com.pedroflix.tv.domain.model.MediaContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatchupUrlBuilderTest {
    private val programme = EpgProgram(1, "news", "News", startMs = 1_700_000_000_000, endMs = 1_700_000_300_000)

    @Test fun `creates Xtream timeshift replay URL`() {
        val channel = MediaContent(
            id = "news", sourceId = 1, type = ContentType.LIVE, title = "News",
            streamUrl = "http://provider.example/live/user/pass/42.ts", catchupMode = "xtream"
        )

        assertEquals(
            "http://provider.example/timeshift/user/pass/1/2023-11-14:22-13/42.ts",
            CatchupUrlBuilder.build(channel, programme)
        )
    }

    @Test fun `does not construct replay outside declared catchup window`() {
        val channel = MediaContent(
            id = "news", sourceId = 1, type = ContentType.LIVE, title = "News",
            streamUrl = "http://provider.example/live/user/pass/42.ts", catchupMode = "xtream", catchupDays = 1
        )
        assertNull(CatchupUrlBuilder.build(channel, programme))
    }
}
