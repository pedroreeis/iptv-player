package br.com.pedroflix.tv.player

import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlaybackRequestPlannerTest {
    @Test
    fun `xtream live MPEG TS receives HLS fallback without losing query`() {
        val urls = PlaybackRequestPlanner.urls(
            "http://provider.test/live/user%40mail/password/42.ts?token=abc"
        )

        assertEquals(2, urls.size)
        assertEquals(
            "http://provider.test/live/user%40mail/password/42.m3u8?token=abc",
            urls[1]
        )
    }

    @Test
    fun `vod URL is never rewritten to another container`() {
        val original = "http://provider.test/movie/user/password/88.mkv"

        assertEquals(listOf(original), PlaybackRequestPlanner.urls(original))
    }

    @Test
    fun `adaptive formats receive explicit Media3 MIME types`() {
        assertEquals(MimeTypes.APPLICATION_M3U8, PlaybackRequestPlanner.mimeType("http://a.test/live.m3u8?x=1"))
        assertEquals(MimeTypes.APPLICATION_MPD, PlaybackRequestPlanner.mimeType("https://a.test/video.mpd"))
        assertEquals(null, PlaybackRequestPlanner.mimeType("http://a.test/movie.mp4"))
    }
}
