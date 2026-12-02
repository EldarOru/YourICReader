package com.example.youricreader.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.scanHistoryStore by preferencesDataStore(
    name = "scan_history",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/** Local scan history; records contain no card identifier. */
interface ScanHistoryRepository {
    val historyFlow: Flow<List<ScanRecord>>
    suspend fun add(record: ScanRecord)
    suspend fun clear()
}

class LocalScanHistoryRepository @Inject constructor(
    @ApplicationContext context: Context,
) : ScanHistoryRepository {
    private val store = context.applicationContext.scanHistoryStore
    private val recordsKey = stringPreferencesKey("records_v1")

    override val historyFlow: Flow<List<ScanRecord>> = store.data.map { preferences ->
        ScanHistoryCodec.decode(preferences[recordsKey])
    }

    override suspend fun add(record: ScanRecord) {
        store.edit { preferences ->
            val records = (listOf(record) + ScanHistoryCodec.decode(preferences[recordsKey]))
                .distinctBy { it.id }
                .take(ScanHistoryCodec.MAX_RECORDS)
            preferences[recordsKey] = ScanHistoryCodec.encode(records)
        }
    }

    override suspend fun clear() {
        store.edit { preferences -> preferences.remove(recordsKey) }
    }
}
