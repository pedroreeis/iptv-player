package br.com.pedroflix.tv.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pedroflixDataStore: DataStore<Preferences> by preferencesDataStore(name = "pedroflix_preferences")

data class PlaybackPreferences(
    val resumeProgress: Boolean = true,
    val autoPlayNext: Boolean = true,
    val resumeLastLive: Boolean = false,
    val diagnosticsEnabled: Boolean = false,
    val lastLiveSourceId: Long? = null,
    val lastLiveContentId: String? = null
)

class SettingsRepository(context: Context) {
    private val store = context.pedroflixDataStore
    val preferences: Flow<PlaybackPreferences> = store.data.map { value ->
        PlaybackPreferences(
            resumeProgress = value[Keys.resumeProgress] ?: true,
            autoPlayNext = value[Keys.autoPlayNext] ?: true,
            resumeLastLive = value[Keys.resumeLastLive] ?: false,
            diagnosticsEnabled = value[Keys.diagnosticsEnabled] ?: false,
            lastLiveSourceId = value[Keys.lastLiveSourceId],
            lastLiveContentId = value[Keys.lastLiveContentId]
        )
    }
    suspend fun setResumeProgress(enabled: Boolean) = store.edit { it[Keys.resumeProgress] = enabled }
    suspend fun setAutoPlayNext(enabled: Boolean) = store.edit { it[Keys.autoPlayNext] = enabled }
    suspend fun setResumeLastLive(enabled: Boolean) = store.edit { it[Keys.resumeLastLive] = enabled }
    suspend fun setDiagnostics(enabled: Boolean) = store.edit { it[Keys.diagnosticsEnabled] = enabled }
    suspend fun saveLastLive(sourceId: Long, contentId: String) = store.edit {
        it[Keys.lastLiveSourceId] = sourceId
        it[Keys.lastLiveContentId] = contentId
    }
    private object Keys {
        val resumeProgress = booleanPreferencesKey("resume_progress")
        val autoPlayNext = booleanPreferencesKey("auto_play_next")
        val resumeLastLive = booleanPreferencesKey("resume_last_live")
        val diagnosticsEnabled = booleanPreferencesKey("diagnostics_enabled")
        val lastLiveSourceId = longPreferencesKey("last_live_source_id")
        val lastLiveContentId = androidx.datastore.preferences.core.stringPreferencesKey("last_live_content_id")
    }
}
