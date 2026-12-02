package br.com.pedroflix.tv.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PersistenceDaoTest {
    private lateinit var database: PedroflixDatabase
    private var sourceId = 0L

    @Before fun setUp() = runBlocking {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), PedroflixDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        sourceId = database.sourceDao().insert(SourceEntity(name = "Test", type = "M3U", url = "http://example.test/list.m3u"))
        database.contentDao().insertAll(listOf(
            ContentEntity(sourceId, "movie", "MOVIE", "Futebol documentary", "futebol documentary", "http://example.test/movie.mp4", "Sports"),
            ContentEntity(sourceId, "live", "LIVE", "News", "news", "http://example.test/live.m3u8", "News")
        ))
    }

    @After fun close() = database.close()

    @Test fun `search and favorite persist for enabled source`() = runBlocking {
        database.contentDao().setFavorite(sourceId, "movie", true)
        assertEquals("movie", database.contentDao().search("futebol").single().contentId)
        assertEquals("movie", database.contentDao().searchByType("futebol", "MOVIE").single().contentId)
        assertTrue(database.contentDao().searchByType("futebol", "LIVE").isEmpty())
        assertEquals("movie", database.contentDao().favorites().first().single().contentId)
    }

    @Test fun `continue watching returns a resumable movie`() = runBlocking {
        database.historyDao().save(WatchHistoryEntity(sourceId, "movie", positionMs = 120_000, durationMs = 600_000))
        val item = database.historyDao().continueWatching().first().single()
        assertEquals("movie", item.content.contentId)
        assertTrue(item.watchedPositionMs > 10_000)
    }

    @Test fun `series episodes are ordered by numeric season and episode`() = runBlocking {
        database.contentDao().insertAll(listOf(
            ContentEntity(sourceId, "episode:7:10:1", "EPISODE", "Show — S10E01 • Later", "show later", "http://example.test/10.mp4", "10"),
            ContentEntity(sourceId, "episode:7:2:2", "EPISODE", "Show — S02E02 • Second", "show second", "http://example.test/2-2.mp4", "2"),
            ContentEntity(sourceId, "episode:7:2:1", "EPISODE", "Show — S02E01 • First", "show first", "http://example.test/2-1.mp4", "2")
        ))

        assertEquals(
            listOf("episode:7:2:1", "episode:7:2:2", "episode:7:10:1"),
            database.contentDao().episodesForSeries(sourceId, "7").map { it.contentId }
        )
    }
}
