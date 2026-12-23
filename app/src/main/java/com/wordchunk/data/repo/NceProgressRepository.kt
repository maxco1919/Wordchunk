package com.wordchunk.data.repo

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nceProgressStore: DataStore<Preferences> by preferencesDataStore(name = "nce_progress")

data class NceProgress(
    val doneUnits: Set<String> = emptySet(),
    val scores: Map<String, Int> = emptyMap(),
    val lastUnitId: String? = null
)

/** 新概念英语模块的学习进度：哪些单元已完成、练习最高分、上次打开的单元。 */
class NceProgressRepository(context: Context) {

    private val store = context.applicationContext.nceProgressStore

    val progress: Flow<NceProgress> = store.data.map { prefs ->
        val done = prefs.asMap().entries
            .filter { it.key.name.startsWith(DONE_PREFIX) && it.value == true }
            .map { it.key.name.removePrefix(DONE_PREFIX) }
            .toSet()
        val scores = prefs.asMap().entries
            .filter { it.key.name.startsWith(SCORE_PREFIX) }
            .associate { it.key.name.removePrefix(SCORE_PREFIX) to ((it.value as? Int) ?: 0) }
        NceProgress(
            doneUnits = done,
            scores = scores,
            lastUnitId = prefs[KEY_LAST_UNIT]
        )
    }

    suspend fun markDone(unitId: String, score: Int) {
        store.edit { prefs ->
            prefs[doneKey(unitId)] = true
            val previous = prefs[scoreKey(unitId)] ?: 0
            if (score > previous) prefs[scoreKey(unitId)] = score
        }
    }

    suspend fun setLastUnit(unitId: String) {
        store.edit { prefs -> prefs[KEY_LAST_UNIT] = unitId }
    }

    private fun doneKey(unitId: String) = booleanPreferencesKey(DONE_PREFIX + unitId)
    private fun scoreKey(unitId: String) = intPreferencesKey(SCORE_PREFIX + unitId)

    private companion object {
        const val DONE_PREFIX = "done_"
        const val SCORE_PREFIX = "score_"
        val KEY_LAST_UNIT = stringPreferencesKey("last_unit")
    }
}
