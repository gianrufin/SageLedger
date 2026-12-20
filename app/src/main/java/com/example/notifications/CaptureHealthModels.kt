package com.example.notifications

import java.util.Locale

enum class CaptureDiagnosticStatus(val label: String) {
    SAVED("Saved"),
    QUEUED("Queued"),
    DUPLICATE("Duplicate"),
    IGNORED("Ignored"),
    ERROR("Error"),
    TEST("Test")
}

data class DiagnosticEntry(
    val id: String = "${System.currentTimeMillis()}_${System.nanoTime()}",
    val timestampMillis: Long = System.currentTimeMillis(),
    val sourceLabel: String = "",
    val status: CaptureDiagnosticStatus = CaptureDiagnosticStatus.IGNORED,
    val summary: String = "",
    val merchant: String? = null,
    val amountCents: Long? = null,
    val reason: String? = null
)

data class PendingCaptureItem(
    val fingerprint: String = "",
    val packageName: String = "",
    val sourceLabel: String = "",
    val merchant: String = "",
    val amountCents: Long = 0L,
    val paymentSourceName: String = "",
    val rawSnippet: String = "",
    val occurredAtMillis: Long = System.currentTimeMillis(),
    val retryCount: Int = 0,
    val lastError: String? = null
)

data class CaptureHealthSnapshot(
    val isAccessEnabled: Boolean = false,
    val isBound: Boolean = false,
    val postNotifGranted: Boolean = true,
    val isBatteryUnrestricted: Boolean = true,
    val lastConnectedAt: Long = 0L,
    val lastDisconnectedAt: Long = 0L,
    val lastNotificationSeenAt: Long = 0L,
    val lastCaptureSuccessAt: Long = 0L,
    val lastFailureReason: String? = null,
    val pendingQueueCount: Int = 0,
    val recentLogs: List<DiagnosticEntry> = emptyList()
)

enum class CaptureBannerIssue {
    NONE,
    ACCESS_OFF,
    POST_NOTIF_OFF,
    LISTENER_DISCONNECTED,
    PENDING_QUEUE,
    BATTERY_RESTRICTED
}

object CaptureHealthEvaluator {
    fun primaryIssue(snapshot: CaptureHealthSnapshot): CaptureBannerIssue {
        return when {
            !snapshot.isAccessEnabled -> CaptureBannerIssue.ACCESS_OFF
            !snapshot.postNotifGranted -> CaptureBannerIssue.POST_NOTIF_OFF
            !snapshot.isBound -> CaptureBannerIssue.LISTENER_DISCONNECTED
            snapshot.pendingQueueCount > 0 -> CaptureBannerIssue.PENDING_QUEUE
            !snapshot.isBatteryUnrestricted -> CaptureBannerIssue.BATTERY_RESTRICTED
            else -> CaptureBannerIssue.NONE
        }
    }

    fun statusLabel(snapshot: CaptureHealthSnapshot): String {
        return when {
            !snapshot.isAccessEnabled -> "Access Off"
            snapshot.pendingQueueCount > 0 -> "Syncing (${snapshot.pendingQueueCount})"
            !snapshot.isBound -> "Paused"
            !snapshot.postNotifGranted -> "Alerts Off"
            !snapshot.isBatteryUnrestricted -> "Live · Sleep Risk"
            else -> "Live"
        }
    }

    fun isHealthyAndListening(snapshot: CaptureHealthSnapshot): Boolean {
        return snapshot.isAccessEnabled && snapshot.isBound && snapshot.postNotifGranted
    }
}

enum class OemBrand(val label: String) {
    SAMSUNG("Samsung"),
    XIAOMI("Xiaomi / Poco"),
    OPPO_FAMILY("Oppo / Realme / Vivo"),
    PIXEL_STOCK("Pixel / Stock")
}

fun detectOemBrand(manufacturer: String): OemBrand {
    val m = manufacturer.trim().lowercase(Locale.US)
    return when {
        m.contains("samsung") -> OemBrand.SAMSUNG
        m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") -> OemBrand.XIAOMI
        m.contains("oppo") || m.contains("realme") || m.contains("vivo") ||
            m.contains("oneplus") || m.contains("iqoo") -> OemBrand.OPPO_FAMILY
        else -> OemBrand.PIXEL_STOCK
    }
}

fun oemSleepSteps(brand: OemBrand): List<Pair<String, String>> {
    return when (brand) {
        OemBrand.SAMSUNG -> listOf(
            "Unrestrict battery" to "Open App Info → Battery → select Unrestricted.",
            "Remove from Sleeping apps" to "Settings → Device care → Battery → Background usage limits → make sure SageLedger is NOT in Sleeping or Deep sleeping apps.",
            "Add to Never sleeping" to "In the same menu, add SageLedger to Never auto sleeping apps.",
            "Keep unlocked in Recents" to "Optional: in Recents, tap the SageLedger icon → Keep open."
        )
        OemBrand.XIAOMI -> listOf(
            "Enable Autostart" to "App Info → toggle Background autostart (or Security app → Permissions → Autostart) ON.",
            "Set No restrictions" to "App Info → Battery saver → select No restrictions.",
            "Lock app in Recents" to "Open Recents, press and hold SageLedger, then tap the lock icon."
        )
        OemBrand.OPPO_FAMILY -> listOf(
            "Allow background activity" to "App Info → Battery usage → enable Allow background activity and Allow auto-launch.",
            "Disable battery optimization" to "Settings → Battery → More settings → App battery management → select Don't optimize for SageLedger.",
            "Lock app in Recents" to "Open Recents, tap the menu on SageLedger, and choose Lock."
        )
        OemBrand.PIXEL_STOCK -> listOf(
            "Set battery to Unrestricted" to "App Info → App battery usage → tap Allow background usage → select Unrestricted.",
            "Keep Notification access ON" to "Settings → Apps → Special app access → Device & app notifications → verify SageLedger is allowed.",
            "Check App pausing" to "App Info → turn off Pause app activity if unused so idle days never disable capture."
        )
    }
}

/**
 * Pure Kotlin helper for deduplicating capture fingerprints with expiry timestamps.
 */
object FingerprintWindow {
    fun isDuplicate(
        existing: Map<String, Long>,
        fingerprint: String,
        nowMillis: Long,
        windowMs: Long
    ): Boolean {
        val prev = existing[fingerprint] ?: return false
        return (nowMillis - prev) in 0L until windowMs
    }

    fun pruneAndPut(
        existing: Map<String, Long>,
        fingerprint: String,
        nowMillis: Long,
        retentionMs: Long,
        maxEntries: Int = 120
    ): Map<String, Long> {
        val pruned = existing.filterValues { (nowMillis - it) < retentionMs }.toMutableMap()
        pruned[fingerprint] = nowMillis
        return if (pruned.size <= maxEntries) {
            pruned
        } else {
            pruned.entries
                .sortedByDescending { it.value }
                .take(maxEntries)
                .associate { it.key to it.value }
        }
    }
}
