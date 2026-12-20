package com.example.notifications

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.captureHealthDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sage_capture_health"
)

data class PersistedCaptureHealth(
    val lastKnownBound: Boolean = false,
    val lastConnectedAt: Long = 0L,
    val lastDisconnectedAt: Long = 0L,
    val lastNotificationSeenAt: Long = 0L,
    val lastCaptureSuccessAt: Long = 0L,
    val lastFailureReason: String? = null,
    val pendingQueue: List<PendingCaptureItem> = emptyList(),
    val recentLogs: List<DiagnosticEntry> = emptyList()
)

class CaptureHealthStore(private val context: Context) {

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val pendingListType = Types.newParameterizedType(List::class.java, PendingCaptureItem::class.java)
    private val pendingAdapter = moshi.adapter<List<PendingCaptureItem>>(pendingListType)

    private val logsListType = Types.newParameterizedType(List::class.java, DiagnosticEntry::class.java)
    private val logsAdapter = moshi.adapter<List<DiagnosticEntry>>(logsListType)

    private val fpMapType = Types.newParameterizedType(
        Map::class.java,
        String::class.java,
        Long::class.javaObjectType
    )
    private val fpAdapter = moshi.adapter<Map<String, Long>>(fpMapType)

    private val lastKnownBoundKey = booleanPreferencesKey("last_known_bound")
    private val lastConnectedAtKey = longPreferencesKey("last_connected_at")
    private val lastDisconnectedAtKey = longPreferencesKey("last_disconnected_at")
    private val lastNotificationSeenAtKey = longPreferencesKey("last_notif_seen_at")
    private val lastCaptureSuccessAtKey = longPreferencesKey("last_capture_success_at")
    private val lastFailureReasonKey = stringPreferencesKey("last_failure_reason")
    private val pendingQueueJsonKey = stringPreferencesKey("pending_queue_json")
    private val recentLogsJsonKey = stringPreferencesKey("recent_logs_json")
    private val fingerprintsJsonKey = stringPreferencesKey("dedup_fingerprints_json")

    val persistedFlow: Flow<PersistedCaptureHealth> = context.captureHealthDataStore.data.map { prefs ->
        PersistedCaptureHealth(
            lastKnownBound = prefs[lastKnownBoundKey] == true,
            lastConnectedAt = prefs[lastConnectedAtKey] ?: 0L,
            lastDisconnectedAt = prefs[lastDisconnectedAtKey] ?: 0L,
            lastNotificationSeenAt = prefs[lastNotificationSeenAtKey] ?: 0L,
            lastCaptureSuccessAt = prefs[lastCaptureSuccessAtKey] ?: 0L,
            lastFailureReason = prefs[lastFailureReasonKey]?.takeIf { it.isNotBlank() },
            pendingQueue = decodePending(prefs[pendingQueueJsonKey]),
            recentLogs = decodeLogs(prefs[recentLogsJsonKey])
        )
    }

    suspend fun getSnapshot(isBoundNow: Boolean): CaptureHealthSnapshot {
        val persisted = persistedFlow.first()
        return CaptureHealthSnapshot(
            isAccessEnabled = TransactionNotificationListenerService.isNotificationAccessEnabled(context),
            isBound = isBoundNow,
            postNotifGranted = SpendingAlertNotifier.hasPostPermission(context),
            isBatteryUnrestricted = isIgnoringBatteryOptimizations(context),
            lastConnectedAt = persisted.lastConnectedAt,
            lastDisconnectedAt = persisted.lastDisconnectedAt,
            lastNotificationSeenAt = persisted.lastNotificationSeenAt,
            lastCaptureSuccessAt = persisted.lastCaptureSuccessAt,
            lastFailureReason = persisted.lastFailureReason,
            pendingQueueCount = persisted.pendingQueue.size,
            recentLogs = persisted.recentLogs
        )
    }

    suspend fun markConnected(nowMillis: Long = System.currentTimeMillis()) {
        context.captureHealthDataStore.edit { prefs ->
            prefs[lastKnownBoundKey] = true
            prefs[lastConnectedAtKey] = nowMillis
            prefs[lastFailureReasonKey] = ""
        }
    }

    suspend fun markDisconnected(nowMillis: Long = System.currentTimeMillis()) {
        context.captureHealthDataStore.edit { prefs ->
            prefs[lastKnownBoundKey] = false
            prefs[lastDisconnectedAtKey] = nowMillis
        }
    }

    suspend fun markNotificationSeen(nowMillis: Long = System.currentTimeMillis()) {
        context.captureHealthDataStore.edit { prefs ->
            prefs[lastNotificationSeenAtKey] = nowMillis
        }
    }

    suspend fun markCaptureSuccess(nowMillis: Long = System.currentTimeMillis()) {
        context.captureHealthDataStore.edit { prefs ->
            prefs[lastCaptureSuccessAtKey] = nowMillis
            prefs[lastFailureReasonKey] = ""
        }
    }

    suspend fun recordFailure(reason: String) {
        context.captureHealthDataStore.edit { prefs ->
            prefs[lastFailureReasonKey] = reason.take(180)
        }
    }

    suspend fun appendDiagnostic(entry: DiagnosticEntry) {
        context.captureHealthDataStore.edit { prefs ->
            val current = decodeLogs(prefs[recentLogsJsonKey])
            val updated = (listOf(entry) + current).take(MAX_LOGS)
            prefs[recentLogsJsonKey] = logsAdapter.toJson(updated)
        }
    }

    suspend fun clearDiagnostics() {
        context.captureHealthDataStore.edit { prefs ->
            prefs[recentLogsJsonKey] = "[]"
            prefs[lastFailureReasonKey] = ""
        }
    }

    suspend fun enqueuePending(item: PendingCaptureItem) {
        context.captureHealthDataStore.edit { prefs ->
            val current = decodePending(prefs[pendingQueueJsonKey])
            val withoutDup = current.filterNot { it.fingerprint == item.fingerprint }
            val updated = (listOf(item) + withoutDup).take(MAX_PENDING)
            prefs[pendingQueueJsonKey] = pendingAdapter.toJson(updated)
        }
    }

    suspend fun removePending(fingerprint: String) {
        context.captureHealthDataStore.edit { prefs ->
            val current = decodePending(prefs[pendingQueueJsonKey])
            val updated = current.filterNot { it.fingerprint == fingerprint }
            prefs[pendingQueueJsonKey] = pendingAdapter.toJson(updated)
        }
    }

    suspend fun updatePendingRetry(fingerprint: String, error: String) {
        context.captureHealthDataStore.edit { prefs ->
            val current = decodePending(prefs[pendingQueueJsonKey])
            val updated = current.map { item ->
                if (item.fingerprint == fingerprint) {
                    item.copy(
                        retryCount = item.retryCount + 1,
                        lastError = error.take(160)
                    )
                } else {
                    item
                }
            }
            prefs[pendingQueueJsonKey] = pendingAdapter.toJson(updated)
        }
    }

    suspend fun getPendingItems(): List<PendingCaptureItem> {
        val prefs = context.captureHealthDataStore.data.first()
        return decodePending(prefs[pendingQueueJsonKey])
    }

    suspend fun clearPendingQueue() {
        context.captureHealthDataStore.edit { prefs ->
            prefs[pendingQueueJsonKey] = "[]"
        }
    }

    /**
     * Checks persisted dedup fingerprints and records [fingerprint] atomically if not duplicate.
     * Returns true when this fingerprint was already seen within [windowMs].
     */
    suspend fun checkAndRecordFingerprint(
        fingerprint: String,
        nowMillis: Long = System.currentTimeMillis(),
        windowMs: Long = DEFAULT_DEDUP_WINDOW_MS
    ): Boolean {
        var isDup = false
        context.captureHealthDataStore.edit { prefs ->
            val map = decodeFingerprints(prefs[fingerprintsJsonKey])
            if (FingerprintWindow.isDuplicate(map, fingerprint, nowMillis, windowMs)) {
                isDup = true
            } else {
                val updated = FingerprintWindow.pruneAndPut(
                    existing = map,
                    fingerprint = fingerprint,
                    nowMillis = nowMillis,
                    retentionMs = FINGERPRINT_RETENTION_MS
                )
                prefs[fingerprintsJsonKey] = fpAdapter.toJson(updated)
            }
        }
        return isDup
    }

    private fun decodePending(json: String?): List<PendingCaptureItem> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { pendingAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }

    private fun decodeLogs(json: String?): List<DiagnosticEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching { logsAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyList())
    }

    private fun decodeFingerprints(json: String?): Map<String, Long> {
        if (json.isNullOrBlank()) return emptyMap()
        return runCatching { fpAdapter.fromJson(json).orEmpty() }.getOrDefault(emptyMap())
    }

    companion object {
        private const val MAX_LOGS = 25
        private const val MAX_PENDING = 50
        const val DEFAULT_DEDUP_WINDOW_MS = 120_000L
        private const val FINGERPRINT_RETENTION_MS = 48L * 60L * 60L * 1000L

        @Volatile
        private var instance: CaptureHealthStore? = null

        fun getInstance(context: Context): CaptureHealthStore {
            return instance ?: synchronized(this) {
                instance ?: CaptureHealthStore(context.applicationContext).also { instance = it }
            }
        }

        fun isIgnoringBatteryOptimizations(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
            return pm.isIgnoringBatteryOptimizations(context.packageName)
        }

        fun openNotificationListenerSettings(context: Context) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }

        /**
         * Google Play–compliant battery settings jump (no restricted REQUEST_IGNORE_BATTERY_OPTIMIZATIONS permission).
         */
        fun openBatterySettings(context: Context) {
            val batteryListIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val started = runCatching { context.startActivity(batteryListIntent) }.isSuccess
            if (!started) {
                openAppInfoSettings(context)
            }
        }

        fun openAppInfoSettings(context: Context) {
            val appDetailsIntent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", context.packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(appDetailsIntent) }
        }
    }
}
