package de.fishingpvalues.pegel.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.fishingpvalues.pegel.dsp.FrequencyWeighting
import de.fishingpvalues.pegel.dsp.TimeWeighting
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store: DataStore<Preferences> by preferencesDataStore(name = "pegel")

/** Everything the app keeps: settings, the level-match list and a held spectrum. Local only. */
class SettingsRepository(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.store)

    private object Keys {
        val weighting = stringPreferencesKey("weighting")
        val time = stringPreferencesKey("time")
        val offset = doublePreferencesKey("offset_db")
        val calibratedAt = longPreferencesKey("calibrated_at")
        val target = doublePreferencesKey("target_db")
        val keepOn = booleanPreferencesKey("keep_screen_on")
        val captureSeconds = intPreferencesKey("capture_seconds")
        val session = stringPreferencesKey("match_session")
        val spectrumRef = stringPreferencesKey("spectrum_reference")
    }

    val settings: Flow<Settings> = store.data.map { p ->
        val d = Settings()
        Settings(
            weighting =
            p[Keys.weighting]?.let { runCatching { FrequencyWeighting.valueOf(it) }.getOrNull() } ?: d.weighting,
            timeWeighting =
            p[Keys.time]?.let { runCatching { TimeWeighting.valueOf(it) }.getOrNull() } ?: d.timeWeighting,
            offsetDb = p[Keys.offset] ?: d.offsetDb,
            calibratedAt = p[Keys.calibratedAt] ?: d.calibratedAt,
            targetDb = p[Keys.target] ?: d.targetDb,
            keepScreenOn = p[Keys.keepOn] ?: d.keepScreenOn,
            captureSeconds = p[Keys.captureSeconds] ?: d.captureSeconds,
        )
    }

    val session: Flow<MatchSession> = store.data.map { MatchSession.fromJson(it[Keys.session]) }

    val spectrumReference: Flow<SpectrumReference?> = store.data.map {
        SpectrumReference.fromJson(it[Keys.spectrumRef])
    }

    suspend fun setWeighting(w: FrequencyWeighting) = store.edit { it[Keys.weighting] = w.name }

    suspend fun setTimeWeighting(t: TimeWeighting) = store.edit { it[Keys.time] = t.name }

    suspend fun setOffset(offsetDb: Double, calibratedAt: Long) = store.edit {
        it[Keys.offset] = offsetDb
        it[Keys.calibratedAt] = calibratedAt
    }

    suspend fun setTarget(db: Double) = store.edit { it[Keys.target] = db }

    suspend fun setKeepScreenOn(on: Boolean) = store.edit { it[Keys.keepOn] = on }

    suspend fun setCaptureSeconds(s: Int) = store.edit { it[Keys.captureSeconds] = s }

    suspend fun setSession(s: MatchSession) = store.edit { it[Keys.session] = s.toJson() }

    suspend fun setSpectrumReference(r: SpectrumReference?) = store.edit {
        if (r == null) it.remove(Keys.spectrumRef) else it[Keys.spectrumRef] = r.toJson()
    }
}
