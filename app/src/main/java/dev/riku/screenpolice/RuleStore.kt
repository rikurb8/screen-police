package dev.riku.screenpolice

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("screen_police")

/** The rule (written by the settings screen) and current progress (written by the service). */
class RuleStore(context: Context) {
    private val store = context.applicationContext.dataStore

    val rule: Flow<Rule> = store.data.map(::readRule).distinctUntilChanged()

    val progress: Flow<Progress> = store.data.map { p ->
        Progress(p[PERIOD_START] ?: 0, p[USED] ?: 0, p[BLOCKED_UNTIL] ?: 0, p[BLOCK_MS] ?: 0)
    }.distinctUntilChanged()

    suspend fun updateRule(change: (Rule) -> Rule) {
        store.edit { p ->
            val r = change(readRule(p))
            p[ENABLED] = r.enabled
            p[PACKAGES] = r.packages
            p[NIGHT_START] = r.nightStart
            p[NIGHT_END] = r.nightEnd
            p[NIGHT_ALLOWANCE] = r.night.allowanceMinutes
            p[NIGHT_BLOCK] = r.night.blockMinutes
            p[DAY_ALLOWANCE] = r.day.allowanceMinutes
            p[DAY_BLOCK] = r.day.blockMinutes
        }
    }

    val nights: Flow<List<Night>> = store.data.map { NightLog.decode(it[NIGHTS] ?: "") }.distinctUntilChanged()

    val notices: Flow<Notices> = store.data.map { Notices(it[NOTICES_ON] ?: false, it[NOTICED_NIGHT] ?: 0) }.distinctUntilChanged()

    suspend fun setNotices(notices: Notices) {
        store.edit {
            it[NOTICES_ON] = notices.areOn
            it[NOTICED_NIGHT] = notices.lastNight
        }
    }

    suspend fun saveProgress(progress: Progress, nights: List<Night>) {
        store.edit { p ->
            p[NIGHTS] = NightLog.encode(nights)
            p[PERIOD_START] = progress.periodStart
            p[USED] = progress.usedMs
            p[BLOCKED_UNTIL] = progress.blockedUntil
            p[BLOCK_MS] = progress.blockMs
        }
    }

    private fun readRule(p: Preferences): Rule {
        val d = Rule()
        return Rule(
            enabled = p[ENABLED] ?: d.enabled,
            packages = p[PACKAGES] ?: d.packages,
            nightStart = p[NIGHT_START] ?: d.nightStart,
            nightEnd = p[NIGHT_END] ?: d.nightEnd,
            night = Limit(p[NIGHT_ALLOWANCE] ?: d.night.allowanceMinutes, p[NIGHT_BLOCK] ?: d.night.blockMinutes),
            day = Limit(p[DAY_ALLOWANCE] ?: d.day.allowanceMinutes, p[DAY_BLOCK] ?: d.day.blockMinutes),
        )
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("enabled")
        val PACKAGES = stringSetPreferencesKey("packages")
        val NIGHT_START = intPreferencesKey("start_minute")
        val NIGHT_END = intPreferencesKey("end_minute")
        val NIGHT_ALLOWANCE = intPreferencesKey("allowance_minutes")
        val NIGHT_BLOCK = intPreferencesKey("block_minutes")
        val DAY_ALLOWANCE = intPreferencesKey("day_allowance_minutes")
        val DAY_BLOCK = intPreferencesKey("day_block_minutes")
        val PERIOD_START = longPreferencesKey("window_start")
        val USED = longPreferencesKey("used_ms")
        val BLOCKED_UNTIL = longPreferencesKey("blocked_until")
        val BLOCK_MS = longPreferencesKey("block_ms")
        val NIGHTS = stringPreferencesKey("nights")
        val NOTICES_ON = booleanPreferencesKey("notices_on")
        val NOTICED_NIGHT = longPreferencesKey("noticed_night")
    }
}
