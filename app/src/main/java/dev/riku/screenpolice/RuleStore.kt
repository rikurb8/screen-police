package dev.riku.screenpolice

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("screen_police")

/** The rule (written by the settings screen) and tonight's progress (written by the service). */
class RuleStore(context: Context) {
    private val store = context.applicationContext.dataStore

    val rule: Flow<Rule> = store.data.map(::readRule).distinctUntilChanged()

    val progress: Flow<Progress> = store.data.map { p ->
        Progress(p[WINDOW_START] ?: 0, p[USED] ?: 0, p[BLOCKED_UNTIL] ?: 0)
    }.distinctUntilChanged()

    suspend fun updateRule(change: (Rule) -> Rule) {
        store.edit { p ->
            val r = change(readRule(p))
            p[ENABLED] = r.enabled
            p[PACKAGES] = r.packages
            p[START] = r.startMinute
            p[END] = r.endMinute
            p[ALLOWANCE] = r.allowanceMinutes
            p[BLOCK] = r.blockMinutes
        }
    }

    suspend fun saveProgress(progress: Progress) {
        store.edit { p ->
            p[WINDOW_START] = progress.windowStart
            p[USED] = progress.usedMs
            p[BLOCKED_UNTIL] = progress.blockedUntil
        }
    }

    private fun readRule(p: Preferences): Rule {
        val d = Rule()
        return Rule(
            enabled = p[ENABLED] ?: d.enabled,
            packages = p[PACKAGES] ?: d.packages,
            startMinute = p[START] ?: d.startMinute,
            endMinute = p[END] ?: d.endMinute,
            allowanceMinutes = p[ALLOWANCE] ?: d.allowanceMinutes,
            blockMinutes = p[BLOCK] ?: d.blockMinutes,
        )
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("enabled")
        val PACKAGES = stringSetPreferencesKey("packages")
        val START = intPreferencesKey("start_minute")
        val END = intPreferencesKey("end_minute")
        val ALLOWANCE = intPreferencesKey("allowance_minutes")
        val BLOCK = intPreferencesKey("block_minutes")
        val WINDOW_START = longPreferencesKey("window_start")
        val USED = longPreferencesKey("used_ms")
        val BLOCKED_UNTIL = longPreferencesKey("blocked_until")
    }
}
