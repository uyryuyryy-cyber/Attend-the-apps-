package com.focus.studyblocker.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "study_blocker_prefs")

/**
 * الحالة الكاملة لجلسة الحظر الحالية.
 */
data class SessionState(
    val isActive: Boolean,
    val endTimeMillis: Long,
    val blockedPackages: Set<String>
)

/**
 * مصدر الحقيقة الوحيد لحالة الجلسة. يُستخدم من الواجهة (MainActivity)
 * ومن الخدمة (AppMonitorService) في آن واحد.
 */
class BlockSessionRepository(private val context: Context) {

    private object Keys {
        val IS_ACTIVE = booleanPreferencesKey("is_active")
        val END_TIME = longPreferencesKey("end_time")
        val BLOCKED_PACKAGES = stringSetPreferencesKey("blocked_packages")
    }

    val sessionState: Flow<SessionState> = context.dataStore.data.map { prefs ->
        SessionState(
            isActive = prefs[Keys.IS_ACTIVE] ?: false,
            endTimeMillis = prefs[Keys.END_TIME] ?: 0L,
            blockedPackages = prefs[Keys.BLOCKED_PACKAGES] ?: emptySet()
        )
    }

    suspend fun getCurrentState(): SessionState = sessionState.first()

    suspend fun getBlockedPackages(): Set<String> =
        context.dataStore.data.map { it[Keys.BLOCKED_PACKAGES] ?: emptySet() }.first()

    suspend fun setBlockedPackages(packages: Set<String>) {
        context.dataStore.edit { it[Keys.BLOCKED_PACKAGES] = packages }
    }

    suspend fun startSession(durationMinutes: Int) {
        val end = System.currentTimeMillis() + durationMinutes * 60_000L
        context.dataStore.edit { prefs ->
            prefs[Keys.IS_ACTIVE] = true
            prefs[Keys.END_TIME] = end
        }
    }

    /**
     * إنهاء الجلسة. هذا الإجراء متاح فقط من داخل شاشة التطبيق الرئيسية،
     * أي أن المستخدم هو من يملك زمام التحكم الكامل كما طُلب.
     */
    suspend fun stopSession() {
        context.dataStore.edit { prefs ->
            prefs[Keys.IS_ACTIVE] = false
            prefs[Keys.END_TIME] = 0L
        }
    }
}
