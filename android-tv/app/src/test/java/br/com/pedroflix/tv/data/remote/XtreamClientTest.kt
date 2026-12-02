package br.com.pedroflix.tv.data.remote

import java.io.IOException
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class XtreamClientTest {
    private lateinit var server: MockWebServer
    private lateinit var baseUrl: String

    @Before fun startServer() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/").toString().removeSuffix("/")
    }

    @After fun stopServer() = server.shutdown()

    @Test fun `accepts an authenticated Xtream response`() {
        server.enqueue(MockResponse().setBody("""{"user_info":{"auth":"1","status":"Active"}}"""))
        XtreamClient().verify(baseUrl, "user", "pass")
    }

    @Test fun `rejects malformed Xtream response`() {
        server.enqueue(MockResponse().setBody("not-json"))
        assertThrows(IOException::class.java) { XtreamClient().verify(baseUrl, "user", "pass") }
    }

    @Test fun `normalizes live channels and provider catchup capability`() {
        server.enqueue(MockResponse().setBody("""{"user_info":{"auth":"1","status":"Active"}}"""))
        server.enqueue(MockResponse().setBody("""[{"stream_id":99,"name":"News","category_id":"4","epg_channel_id":"news.id","tv_archive":1,"tv_archive_duration":3,"container_extension":"m3u8"}]"""))
        server.enqueue(MockResponse().setBody("""[{"category_id":"4","category_name":"News"}]"""))

        val channel = XtreamClient().liveChannels(2, baseUrl, "user", "pass").single()
        assertEquals("live:99", channel.contentId)
        assertEquals("LIVE", channel.type)
        assertEquals("xtream", channel.catchupMode)
        assertEquals(3, channel.catchupDays)
        assertEquals("news.id", channel.epgId)
        assertEquals("News", channel.category)
    }

    @Test fun `loads live movie and series catalogs without id collisions`() = runBlocking {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body = when (request.requestUrl?.queryParameter("action")) {
                    null -> """{"user_info":{"auth":"1","status":"Active"}}"""
                    "get_live_streams" -> """[{"stream_id":7,"name":"Live 7","category_id":"1"}]"""
                    "get_live_categories" -> """[{"category_id":"1","category_name":"TV"}]"""
                    "get_vod_streams" -> """[{"stream_id":7,"name":"Movie 7","category_id":"2","container_extension":"mp4"}]"""
                    "get_vod_categories" -> """[{"category_id":"2","category_name":"Movies"}]"""
                    "get_series" -> """[{"series_id":7,"name":"Series 7","category_id":"3"}]"""
                    "get_series_categories" -> """[{"category_id":"3","category_name":"Series"}]"""
                    else -> "[]"
                }
                return MockResponse().setResponseCode(200).setBody(body)
            }
        }

        val catalog = XtreamClient().catalog(4, baseUrl, "user", "pass")
        assertEquals(setOf("live:7", "movie:7", "series:7"), (catalog.live + catalog.movies + catalog.series).map { it.contentId }.toSet())
        assertTrue(catalog.movies.single().streamUrl.endsWith("/movie/user/pass/7.mp4"))
        assertTrue(catalog.warnings.isEmpty())
    }

    @Test fun `loads all seasons even when provider repeats episode ids`() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setBody("""
                {"info":{"name":"Show","cover":"http://images.test/show.jpg"},"episodes":{
                    "1":[
                        {"id":"1","episode_num":1,"title":"Pilot","container_extension":"mkv"},
                        {"id":"2","episode_num":2,"title":"Second","container_extension":"mkv"}
                    ],
                    "2":[
                        {"id":"1","episode_num":1,"title":"Return","container_extension":"mkv"}
                    ]
                }}
            """.trimIndent())
        }

        val episodes = XtreamClient().seriesEpisodes(4, baseUrl, "user", "pass", "7")
        assertEquals(3, episodes.size)
        assertEquals(setOf("episode:7:1:1", "episode:7:1:2", "episode:7:2:1"), episodes.map { it.contentId }.toSet())
        assertTrue(episodes.first().streamUrl.endsWith("/series/user/pass/1.mkv"))
    }

    @Test fun `hydrates VOD metadata used by cinematic details`() {
        server.enqueue(MockResponse().setBody("""
            {"info":{
                "plot":"Uma descrição completa", "genre":"Drama, Aventura", "rating":"8.7",
                "releasedate":"2024-03-12", "duration_secs":7380,
                "movie_image":"http://images.test/poster.jpg",
                "backdrop_path":["http://images.test/backdrop.jpg"],
                "cast":"Pessoa Um, Pessoa Dois", "director":"Diretora Um"
            },"movie_data":{"added":"1700000000"}}
        """.trimIndent()))
        val existing = br.com.pedroflix.tv.data.local.ContentEntity(
            sourceId = 2, contentId = "movie:88", type = "MOVIE", title = "Filme",
            normalizedTitle = "filme", streamUrl = "http://stream.test/88.mp4", category = "Cinema"
        )

        val detailed = XtreamClient().vodDetails(existing, baseUrl, "user", "pass", "88")

        assertEquals("Uma descrição completa", detailed.description)
        assertEquals("Drama, Aventura", detailed.genre)
        assertEquals(123, detailed.durationMinutes)
        assertEquals("2024", detailed.year)
        assertEquals("http://images.test/backdrop.jpg", detailed.backdropUrl)
        assertNotNull(detailed.addedAtMs)
    }
}
