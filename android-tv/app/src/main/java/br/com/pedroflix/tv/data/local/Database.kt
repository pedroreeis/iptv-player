package br.com.pedroflix.tv.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Embedded
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "sources")
data class SourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String,
    val url: String,
    val epgUrl: String? = null,
    val usernameEncrypted: String? = null,
    val passwordEncrypted: String? = null,
    val enabled: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "content",
    primaryKeys = ["sourceId", "contentId"],
    indices = [Index("sourceId"), Index("type"), Index("category"), Index("normalizedTitle")]
)
data class ContentEntity(
    val sourceId: Long,
    val contentId: String,
    val type: String,
    val title: String,
    val normalizedTitle: String,
    val streamUrl: String,
    val category: String,
    val logoUrl: String? = null,
    val epgId: String? = null,
    val description: String? = null,
    val posterUrl: String? = null,
    val year: String? = null,
    val durationMinutes: Int? = null,
    val isFavorite: Boolean = false,
    val catchupMode: String? = null,
    val catchupSource: String? = null,
    val catchupDays: Int = 0,
    val streamExtension: String? = null,
    val genre: String? = null,
    val rating: String? = null,
    val backdropUrl: String? = null,
    val cast: String? = null,
    val director: String? = null,
    val addedAtMs: Long? = null
)

@Entity(
    tableName = "epg_programs",
    primaryKeys = ["sourceId", "channelId", "startMs"],
    indices = [Index(value = ["sourceId", "channelId", "startMs"]), Index("endMs")]
)
data class EpgProgramEntity(
    val sourceId: Long,
    val channelId: String,
    val title: String,
    val description: String? = null,
    val startMs: Long,
    val endMs: Long
)

@Entity(
    tableName = "epg_channels",
    primaryKeys = ["sourceId", "channelId"],
    indices = [Index(value = ["sourceId", "normalizedName"])]
)
data class EpgChannelEntity(
    val sourceId: Long,
    val channelId: String,
    val displayName: String,
    val normalizedName: String
)

@Entity(tableName = "watch_history", primaryKeys = ["sourceId", "contentId"])
data class WatchHistoryEntity(
    val sourceId: Long,
    val contentId: String,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long = System.currentTimeMillis()
)

data class ContinueWatchingRow(
    @Embedded val content: ContentEntity,
    val watchedPositionMs: Long,
    val watchedDurationMs: Long,
    val watchedUpdatedAt: Long
)

@Dao
interface SourceDao {
    @Query("SELECT * FROM sources ORDER BY updatedAt DESC") fun observeAll(): Flow<List<SourceEntity>>
    @Query("SELECT * FROM sources WHERE id = :id") suspend fun byId(id: Long): SourceEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insert(source: SourceEntity): Long
    @Update suspend fun update(source: SourceEntity)
    @Query("DELETE FROM sources WHERE id = :sourceId") suspend fun delete(sourceId: Long)
}

@Dao
interface ContentDao {
    @Query("SELECT * FROM content WHERE sourceId = :sourceId AND contentId = :contentId LIMIT 1") suspend fun byId(sourceId: Long, contentId: String): ContentEntity?
    @Query("SELECT * FROM content WHERE type = :type AND sourceId IN (SELECT id FROM sources WHERE enabled = 1) ORDER BY title COLLATE NOCASE") fun observeByType(type: String): Flow<List<ContentEntity>>
    @Query("SELECT * FROM content WHERE sourceId = :sourceId AND type = :type ORDER BY category, title COLLATE NOCASE") suspend fun bySourceAndType(sourceId: Long, type: String): List<ContentEntity>
    @Query("SELECT DISTINCT category FROM content WHERE type = :type AND sourceId IN (SELECT id FROM sources WHERE enabled = 1) ORDER BY category COLLATE NOCASE") fun categories(type: String): Flow<List<String>>
    @Query("SELECT * FROM content WHERE type IN ('LIVE', 'MOVIE', 'SERIES', 'EPISODE') AND (normalizedTitle LIKE '%' || :query || '%' OR lower(category) LIKE '%' || :query || '%') AND sourceId IN (SELECT id FROM sources WHERE enabled = 1) ORDER BY title COLLATE NOCASE LIMIT :limit") suspend fun search(query: String, limit: Int = 120): List<ContentEntity>
    @Query("SELECT * FROM content WHERE type = :type AND (normalizedTitle LIKE '%' || :query || '%' OR lower(category) LIKE '%' || :query || '%') AND sourceId IN (SELECT id FROM sources WHERE enabled = 1) ORDER BY title COLLATE NOCASE LIMIT :limit") suspend fun searchByType(query: String, type: String, limit: Int = 120): List<ContentEntity>
    @Query("SELECT * FROM content WHERE isFavorite = 1 AND sourceId IN (SELECT id FROM sources WHERE enabled = 1) ORDER BY title COLLATE NOCASE") fun favorites(): Flow<List<ContentEntity>>
    @Query("SELECT contentId FROM content WHERE sourceId = :sourceId AND isFavorite = 1") suspend fun favoriteIdsForSource(sourceId: Long): List<String>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(items: List<ContentEntity>)
    @Query("DELETE FROM content WHERE sourceId = :sourceId") suspend fun deleteBySource(sourceId: Long)
    @Transaction suspend fun replaceForSource(sourceId: Long, items: List<ContentEntity>) {
        deleteBySource(sourceId)
        items.chunked(400).forEach { insertAll(it) }
    }
    @Query("UPDATE content SET isFavorite = :favorite WHERE sourceId = :sourceId AND contentId = :contentId") suspend fun setFavorite(sourceId: Long, contentId: String, favorite: Boolean)
    @Query("SELECT * FROM content WHERE sourceId = :sourceId AND type = 'EPISODE' AND contentId LIKE 'episode:' || :seriesId || ':%' ORDER BY CAST(category AS INTEGER), title COLLATE NOCASE") suspend fun episodesForSeries(sourceId: Long, seriesId: String): List<ContentEntity>
    @Query("DELETE FROM content WHERE sourceId = :sourceId AND type = 'EPISODE' AND contentId LIKE 'episode:' || :seriesId || ':%'") suspend fun deleteEpisodesForSeries(sourceId: Long, seriesId: String)
}

@Dao
interface HistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(item: WatchHistoryEntity)
    @Query("SELECT * FROM watch_history WHERE sourceId = :sourceId AND contentId = :contentId") suspend fun get(sourceId: Long, contentId: String): WatchHistoryEntity?
    @Query("DELETE FROM watch_history WHERE sourceId = :sourceId") suspend fun deleteBySource(sourceId: Long)
    @Query("SELECT c.*, h.positionMs AS watchedPositionMs, h.durationMs AS watchedDurationMs, h.updatedAt AS watchedUpdatedAt FROM watch_history h INNER JOIN content c ON c.sourceId = h.sourceId AND c.contentId = h.contentId WHERE h.durationMs > 0 AND h.positionMs > 10000 AND h.positionMs < h.durationMs - 10000 ORDER BY h.updatedAt DESC LIMIT :limit") fun continueWatching(limit: Int = 30): Flow<List<ContinueWatchingRow>>
}

@Dao
interface EpgDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(programmes: List<EpgProgramEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertChannels(channels: List<EpgChannelEntity>)
    @Query("DELETE FROM epg_programs WHERE sourceId = :sourceId") suspend fun deleteBySource(sourceId: Long)
    @Query("DELETE FROM epg_channels WHERE sourceId = :sourceId") suspend fun deleteChannelsBySource(sourceId: Long)
    @Query("SELECT * FROM epg_programs WHERE sourceId = :sourceId AND channelId = :channelId AND endMs > :fromMs ORDER BY startMs ASC LIMIT :limit") suspend fun forChannel(sourceId: Long, channelId: String, fromMs: Long, limit: Int = 48): List<EpgProgramEntity>
    @Query("SELECT channelId FROM epg_channels WHERE sourceId = :sourceId AND normalizedName = :normalizedName LIMIT 1") suspend fun channelIdForNormalizedName(sourceId: Long, normalizedName: String): String?
}

@Database(entities = [SourceEntity::class, ContentEntity::class, WatchHistoryEntity::class, EpgProgramEntity::class, EpgChannelEntity::class], version = 4, exportSchema = true)
abstract class PedroflixDatabase : RoomDatabase() {
    abstract fun sourceDao(): SourceDao
    abstract fun contentDao(): ContentDao
    abstract fun historyDao(): HistoryDao
    abstract fun epgDao(): EpgDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sources ADD COLUMN epgUrl TEXT")
                db.execSQL("ALTER TABLE content ADD COLUMN catchupMode TEXT")
                db.execSQL("ALTER TABLE content ADD COLUMN catchupSource TEXT")
                db.execSQL("ALTER TABLE content ADD COLUMN catchupDays INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE content ADD COLUMN streamExtension TEXT")
                db.execSQL("CREATE TABLE IF NOT EXISTS epg_programs (sourceId INTEGER NOT NULL, channelId TEXT NOT NULL, title TEXT NOT NULL, description TEXT, startMs INTEGER NOT NULL, endMs INTEGER NOT NULL, PRIMARY KEY(sourceId, channelId, startMs))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_epg_programs_sourceId_channelId_startMs ON epg_programs(sourceId, channelId, startMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_epg_programs_endMs ON epg_programs(endMs)")
            }
        }
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS epg_channels (sourceId INTEGER NOT NULL, channelId TEXT NOT NULL, displayName TEXT NOT NULL, normalizedName TEXT NOT NULL, PRIMARY KEY(sourceId, channelId))")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_epg_channels_sourceId_normalizedName ON epg_channels(sourceId, normalizedName)")
            }
        }
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE content ADD COLUMN genre TEXT")
                db.execSQL("ALTER TABLE content ADD COLUMN rating TEXT")
                db.execSQL("ALTER TABLE content ADD COLUMN backdropUrl TEXT")
                db.execSQL("ALTER TABLE content ADD COLUMN `cast` TEXT")
                db.execSQL("ALTER TABLE content ADD COLUMN director TEXT")
                db.execSQL("ALTER TABLE content ADD COLUMN addedAtMs INTEGER")
            }
        }
    }
}
