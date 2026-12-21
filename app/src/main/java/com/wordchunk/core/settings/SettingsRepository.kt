package com.wordchunk.core.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class AppSettings(
    val ttsAccent: String = "US",
    val ttsRate: Float = 1.0f,
    val dailyNewTarget: Int = 20,
    val currentBookId: Long? = null,
    val autoSpeak: Boolean = true
)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "wordchunk_settings")

/** 用 DataStore Preferences 而非数据库/序列化，设置项只有四个，没必要引入更重的东西。 */
class SettingsRepository(context: Context) {

    private val store = context.applicationContext.settingsStore

    val settings: Flow<AppSettings> = store.data.map { prefs ->
        AppSettings(
            ttsAccent = prefs[KEY_ACCENT] ?: "US",
            ttsRate = prefs[KEY_RATE] ?: 1.0f,
            dailyNewTarget = prefs[KEY_DAILY_NEW] ?: 20,
            currentBookId = prefs[KEY_CURRENT_BOOK],
            autoSpeak = prefs[KEY_AUTO_SPEAK] ?: true
        )
    }

    suspend fun setAccent(tag: String) = store.edit { it[KEY_ACCENT] = tag }

    suspend fun setRate(rate: Float) = store.edit { it[KEY_RATE] = rate }

    suspend fun setDailyNewTarget(count: Int) = store.edit { it[KEY_DAILY_NEW] = count }

    suspend fun setCurrentBook(bookId: Long) = store.edit { it[KEY_CURRENT_BOOK] = bookId }

    suspend fun setAutoSpeak(enabled: Boolean) = store.edit { it[KEY_AUTO_SPEAK] = enabled }

    suspend fun clearCurrentBook() = store.edit { it.remove(KEY_CURRENT_BOOK) }

    /** 一次性升级标记：内置词库例句补齐后只回填一次，不覆盖用户改过的内容。 */
    suspend fun examplesUpgraded(): Boolean = store.data.first()[KEY_EXAMPLES_UPGRADED] == true

    suspend fun setExamplesUpgraded() = store.edit { it[KEY_EXAMPLES_UPGRADED] = true }

    private companion object {
        val KEY_ACCENT = stringPreferencesKey("tts_accent")
        val KEY_RATE = floatPreferencesKey("tts_rate")
        val KEY_DAILY_NEW = intPreferencesKey("daily_new_target")
        val KEY_CURRENT_BOOK = longPreferencesKey("current_book_id")
        val KEY_AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val KEY_EXAMPLES_UPGRADED = booleanPreferencesKey("examples_upgraded_v040")
    }
}
