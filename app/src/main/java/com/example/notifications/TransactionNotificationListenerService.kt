package com.example.notifications

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.core.configureAppCheck
import com.example.data.categorization.MerchantCategorizer
import com.example.data.categorization.ParseEvaluationResult
import com.example.data.categorization.ParsedPurchase
import com.example.data.categorization.PurchaseNotificationParser
import com.example.data.model.CategoryCatalog
import com.example.data.model.PaymentSource
import com.example.data.repository.LedgerRepository
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.lang.ref.WeakReference

data class CatchUpScanResult(
    val listenerConnected: Boolean,
    val scannedCount: Int = 0,
    val savedCount: Int = 0,
    val queuedCount: Int = 0,
    val duplicateCount: Int = 0
)

class TransactionNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val repository by lazy { LedgerRepository(applicationContext) }
    private val categorizer by lazy { MerchantCategorizer() }
    private val healthStore by lazy { CaptureHealthStore.getInstance(applicationContext) }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isBoundFlow.value = true
        activeInstanceRef = WeakReference(this)
        SpendingAlertNotifier.ensureChannel(applicationContext)
        ensureFirebaseReady(applicationContext)
        Log.d(TAG, "SageLedger notification listener connected.")

        serviceScope.launch {
            healthStore.markConnected()
            flushPendingQueue(applicationContext)
            scanActiveNotificationsInternal(notifyUserWhenFound = true)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isBoundFlow.value = false
        if (activeInstanceRef?.get() === this) {
            activeInstanceRef = null
        }
        Log.w(TAG, "SageLedger notification listener disconnected — requesting rebind.")
        serviceScope.launch {
            healthStore.markDisconnected()
            healthStore.appendDiagnostic(
                DiagnosticEntry(
                    sourceLabel = "System",
                    status = CaptureDiagnosticStatus.ERROR,
                    summary = "Listener paused by phone",
                    reason = "Requested automatic reconnect"
                )
            )
        }
        requestRebindIfNeeded(applicationContext, force = true)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == applicationContext.packageName) return
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

        val extras = notification.extras ?: return
        val (title, body) = extractTitleAndBody(extras)
        val evaluation = PurchaseNotificationParser.evaluateNotification(pkg, title, body)
        val now = System.currentTimeMillis()
        val isFinancialPkg = PurchaseNotificationParser.isKnownFinancialPackage(pkg)

        if (evaluation is ParseEvaluationResult.Ignored) {
            if (isFinancialPkg) {
                serviceScope.launch {
                    healthStore.markNotificationSeen(now)
                    healthStore.appendDiagnostic(
                        DiagnosticEntry(
                            timestampMillis = now,
                            sourceLabel = evaluation.sourceLabel,
                            status = CaptureDiagnosticStatus.IGNORED,
                            summary = "Skipped non-purchase alert",
                            reason = evaluation.reason
                        )
                    )
                }
            }
            return
        }

        val matched = evaluation as ParseEvaluationResult.Matched
        val postTime = sbn.postTime.takeIf { it > 0L } ?: now
        val fingerprint = buildFingerprint(
            pkg = pkg,
            merchant = matched.purchase.merchant,
            amountCents = matched.purchase.amountCents,
            postTimeBucket = postTime / DEDUP_BUCKET_MS
        )

        serviceScope.launch {
            healthStore.markNotificationSeen(now)
            processMatchedPurchase(
                context = applicationContext,
                repository = repository,
                categorizer = categorizer,
                healthStore = healthStore,
                fingerprint = fingerprint,
                packageName = pkg,
                sourceLabel = matched.sourceLabel,
                purchase = matched.purchase,
                occurredAtMillis = postTime,
                dedupWindowMs = CaptureHealthStore.DEFAULT_DEDUP_WINDOW_MS
            )
        }
    }

    private suspend fun scanActiveNotificationsInternal(
        notifyUserWhenFound: Boolean
    ): CatchUpScanResult {
        val notifications = runCatching { activeNotifications }.getOrNull()
            ?: return CatchUpScanResult(listenerConnected = _isBoundFlow.value)

        var scanned = 0
        var saved = 0
        var queued = 0
        var duplicates = 0

        for (sbn in notifications) {
            val notification = sbn.notification ?: continue
            val pkg = sbn.packageName ?: continue
            if (pkg == applicationContext.packageName) continue
            if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) continue
            if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) continue

            val extras = notification.extras ?: continue
            val (title, body) = extractTitleAndBody(extras)
            val evaluation = PurchaseNotificationParser.evaluateNotification(pkg, title, body)
            if (evaluation !is ParseEvaluationResult.Matched) continue

            scanned++
            val postTime = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
            val shadeFingerprint = buildFingerprint(
                pkg = pkg,
                merchant = evaluation.purchase.merchant,
                amountCents = evaluation.purchase.amountCents,
                postTimeBucket = postTime / 1_000L
            )
            when (
                processMatchedPurchase(
                    context = applicationContext,
                    repository = repository,
                    categorizer = categorizer,
                    healthStore = healthStore,
                    fingerprint = shadeFingerprint,
                    packageName = pkg,
                    sourceLabel = evaluation.sourceLabel,
                    purchase = evaluation.purchase,
                    occurredAtMillis = postTime,
                    dedupWindowMs = SHADE_DEDUP_WINDOW_MS,
                    sendPopupAlert = notifyUserWhenFound
                )
            ) {
                ProcessOutcome.SAVED -> saved++
                ProcessOutcome.QUEUED -> queued++
                ProcessOutcome.DUPLICATE -> duplicates++
            }
        }

        return CatchUpScanResult(
            listenerConnected = true,
            scannedCount = scanned,
            savedCount = saved,
            queuedCount = queued,
            duplicateCount = duplicates
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        if (activeInstanceRef?.get() === this) {
            activeInstanceRef = null
        }
        _isBoundFlow.value = false
        serviceScope.cancel()
    }

    private enum class ProcessOutcome { SAVED, QUEUED, DUPLICATE }

    companion object {
        private const val TAG = "TxNotifListener"
        private const val DEDUP_BUCKET_MS = 60_000L
        private const val SHADE_DEDUP_WINDOW_MS = 24L * 60L * 60L * 1000L

        private val _isBoundFlow = MutableStateFlow(false)
        val isBoundFlow: StateFlow<Boolean> = _isBoundFlow.asStateFlow()

        @Volatile
        private var activeInstanceRef: WeakReference<TransactionNotificationListenerService>? = null
        private val queueFlushMutex = Mutex()

        private fun buildFingerprint(
            pkg: String,
            merchant: String,
            amountCents: Long,
            postTimeBucket: Long
        ): String {
            return "${pkg.lowercase()}_${merchant.trim().lowercase()}_${amountCents}_$postTimeBucket"
        }

        private fun ensureFirebaseReady(context: Context): Boolean {
            return try {
                val appCtx = context.applicationContext
                if (FirebaseApp.getApps(appCtx).isEmpty()) {
                    FirebaseApp.initializeApp(appCtx)
                    configureAppCheck(appCtx, null)
                }
                FirebaseApp.getApps(appCtx).isNotEmpty()
            } catch (e: Exception) {
                Log.e(TAG, "Failed initializing Firebase in background service", e)
                false
            }
        }

        private suspend fun processMatchedPurchase(
            context: Context,
            repository: LedgerRepository,
            categorizer: MerchantCategorizer,
            healthStore: CaptureHealthStore,
            fingerprint: String,
            packageName: String,
            sourceLabel: String,
            purchase: ParsedPurchase,
            occurredAtMillis: Long,
            dedupWindowMs: Long,
            sendPopupAlert: Boolean = true
        ): ProcessOutcome {
            val now = System.currentTimeMillis()
            val isDup = healthStore.checkAndRecordFingerprint(
                fingerprint = fingerprint,
                nowMillis = now,
                windowMs = dedupWindowMs
            )
            if (isDup) {
                healthStore.appendDiagnostic(
                    DiagnosticEntry(
                        timestampMillis = now,
                        sourceLabel = sourceLabel,
                        status = CaptureDiagnosticStatus.DUPLICATE,
                        summary = "Skipped duplicate alert",
                        merchant = purchase.merchant,
                        amountCents = purchase.amountCents,
                        reason = "Already captured recently"
                    )
                )
                return ProcessOutcome.DUPLICATE
            }

            if (!ensureFirebaseReady(context)) {
                enqueueForRetry(
                    healthStore = healthStore,
                    fingerprint = fingerprint,
                    packageName = packageName,
                    sourceLabel = sourceLabel,
                    purchase = purchase,
                    occurredAtMillis = occurredAtMillis,
                    reason = "Background service initializing — queued for retry"
                )
                return ProcessOutcome.QUEUED
            }

            val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
            if (uid.isNullOrBlank()) {
                enqueueForRetry(
                    healthStore = healthStore,
                    fingerprint = fingerprint,
                    packageName = packageName,
                    sourceLabel = sourceLabel,
                    purchase = purchase,
                    occurredAtMillis = occurredAtMillis,
                    reason = "Signed out — saved in retry queue"
                )
                return ProcessOutcome.QUEUED
            }

            return try {
                val userRules = repository.getMerchantRulesOnce(uid)
                val customCategories = repository.getCategoriesOnce(uid)
                val categories = CategoryCatalog.merge(customCategories)
                val captureCtx = repository.getCaptureContextOnce(uid)
                val activeTripId = captureCtx.activeTripId.takeIf { it.isNotBlank() }
                val displayCurrency = if (activeTripId != null) {
                    captureCtx.activeTripCurrencyCode ?: captureCtx.currencyCode
                } else {
                    captureCtx.currencyCode
                }
                val catResult = categorizer.categorizeWithFallback(
                    merchant = purchase.merchant,
                    rawSnippet = purchase.rawSnippet,
                    userRules = userRules,
                    categories = categories
                )
                val saveResult = repository.addTransaction(
                    userId = uid,
                    merchant = purchase.merchant,
                    amountCents = purchase.amountCents,
                    categoryId = catResult.categoryId,
                    paymentSource = purchase.paymentSource,
                    note = "",
                    rawSnippet = purchase.rawSnippet,
                    occurredAtMillis = occurredAtMillis,
                    needsReview = true,
                    tripId = activeTripId
                )

                val txId = saveResult.getOrElse { throw it }
                healthStore.markCaptureSuccess(now)
                healthStore.removePending(fingerprint)
                val categoryLabel = CategoryCatalog.resolveFromList(catResult.categoryId, categories).displayName
                healthStore.appendDiagnostic(
                    DiagnosticEntry(
                        timestampMillis = now,
                        sourceLabel = sourceLabel,
                        status = CaptureDiagnosticStatus.SAVED,
                        summary = "Saved to Alerts Inbox",
                        merchant = purchase.merchant,
                        amountCents = purchase.amountCents,
                        reason = categoryLabel
                    )
                )
                if (sendPopupAlert) {
                    SpendingAlertNotifier.showPurchaseCapturedAlert(
                        context = context,
                        transactionId = txId,
                        merchant = purchase.merchant,
                        amountCents = purchase.amountCents,
                        categoryLabel = categoryLabel,
                        currencyCode = displayCurrency
                    )
                }
                ProcessOutcome.SAVED
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage?.take(120) ?: "Sync failed"
                Log.e(TAG, "Failed saving captured purchase — queueing for retry", e)
                enqueueForRetry(
                    healthStore = healthStore,
                    fingerprint = fingerprint,
                    packageName = packageName,
                    sourceLabel = sourceLabel,
                    purchase = purchase,
                    occurredAtMillis = occurredAtMillis,
                    reason = msg
                )
                ProcessOutcome.QUEUED
            }
        }

        private suspend fun enqueueForRetry(
            healthStore: CaptureHealthStore,
            fingerprint: String,
            packageName: String,
            sourceLabel: String,
            purchase: ParsedPurchase,
            occurredAtMillis: Long,
            reason: String
        ) {
            healthStore.enqueuePending(
                PendingCaptureItem(
                    fingerprint = fingerprint,
                    packageName = packageName,
                    sourceLabel = sourceLabel,
                    merchant = purchase.merchant,
                    amountCents = purchase.amountCents,
                    paymentSourceName = purchase.paymentSource.name,
                    rawSnippet = purchase.rawSnippet,
                    occurredAtMillis = occurredAtMillis,
                    retryCount = 0,
                    lastError = reason
                )
            )
            healthStore.recordFailure(reason)
            healthStore.appendDiagnostic(
                DiagnosticEntry(
                    sourceLabel = sourceLabel,
                    status = CaptureDiagnosticStatus.QUEUED,
                    summary = "Queued for retry",
                    merchant = purchase.merchant,
                    amountCents = purchase.amountCents,
                    reason = reason
                )
            )
        }

        suspend fun flushPendingQueue(context: Context): Int = queueFlushMutex.withLock {
            val appCtx = context.applicationContext
            val healthStore = CaptureHealthStore.getInstance(appCtx)
            val pending = healthStore.getPendingItems()
            if (pending.isEmpty()) return 0
            if (!ensureFirebaseReady(appCtx)) return 0
            val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: return 0

            val repository = LedgerRepository(appCtx)
            val categorizer = MerchantCategorizer()
            var flushed = 0

            val userRules = runCatching { repository.getMerchantRulesOnce(uid) }.getOrDefault(emptyList())
            val customCategories = runCatching { repository.getCategoriesOnce(uid) }.getOrDefault(emptyList())
            val categories = CategoryCatalog.merge(customCategories)
            val captureCtx = runCatching { repository.getCaptureContextOnce(uid) }.getOrNull()

            for (item in pending) {
                try {
                    val paymentSource = runCatching { PaymentSource.valueOf(item.paymentSourceName) }
                        .getOrDefault(PaymentSource.E_WALLET)
                    val activeTripId = captureCtx?.activeTripId?.takeIf { it.isNotBlank() }
                    val displayCurrency = if (activeTripId != null) {
                        captureCtx.activeTripCurrencyCode ?: captureCtx.currencyCode
                    } else {
                        captureCtx?.currencyCode ?: "PHP"
                    }
                    val catResult = categorizer.categorizeWithFallback(
                        merchant = item.merchant,
                        rawSnippet = item.rawSnippet,
                        userRules = userRules,
                        categories = categories
                    )
                    val saveResult = repository.addTransaction(
                        userId = uid,
                        merchant = item.merchant,
                        amountCents = item.amountCents,
                        categoryId = catResult.categoryId,
                        paymentSource = paymentSource,
                        note = "",
                        rawSnippet = item.rawSnippet,
                        occurredAtMillis = item.occurredAtMillis,
                        needsReview = true,
                        tripId = activeTripId
                    )
                    val txId = saveResult.getOrElse { throw it }
                    healthStore.removePending(item.fingerprint)
                    healthStore.markCaptureSuccess()
                    val categoryLabel = CategoryCatalog.resolveFromList(catResult.categoryId, categories).displayName
                    healthStore.appendDiagnostic(
                        DiagnosticEntry(
                            sourceLabel = item.sourceLabel.ifBlank { "Retry Queue" },
                            status = CaptureDiagnosticStatus.SAVED,
                            summary = "Synced from retry queue",
                            merchant = item.merchant,
                            amountCents = item.amountCents,
                            reason = categoryLabel
                        )
                    )
                    SpendingAlertNotifier.showPurchaseCapturedAlert(
                        context = appCtx,
                        transactionId = txId,
                        merchant = item.merchant,
                        amountCents = item.amountCents,
                        categoryLabel = categoryLabel,
                        currencyCode = displayCurrency
                    )
                    flushed++
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    val msg = e.localizedMessage?.take(120) ?: "Retry failed"
                    healthStore.updatePendingRetry(item.fingerprint, msg)
                    healthStore.recordFailure(msg)
                }
            }
            flushed
        }

        suspend fun scanActiveNotificationsNow(context: Context): CatchUpScanResult {
            val instance = activeInstanceRef?.get()
            if (instance == null || !_isBoundFlow.value) {
                requestRebindIfNeeded(context, force = true)
                return CatchUpScanResult(listenerConnected = false)
            }
            return instance.scanActiveNotificationsInternal(notifyUserWhenFound = false)
        }

        fun requestRebindIfNeeded(context: Context, force: Boolean = false) {
            val appCtx = context.applicationContext
            if (!isNotificationAccessEnabled(appCtx)) {
                _isBoundFlow.value = false
                return
            }
            if (!force && _isBoundFlow.value) return
            runCatching {
                val componentName = ComponentName(appCtx, TransactionNotificationListenerService::class.java)
                requestRebind(componentName)
                Log.d(TAG, "Requested NotificationListenerService rebind.")
            }.onFailure { err ->
                Log.w(TAG, "requestRebind failed", err)
            }
        }

        internal fun extractTitleAndBody(extras: Bundle): Pair<String, String> {
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
            val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
            val lines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
                ?.mapNotNull { it?.toString()?.trim() }
                ?.filter { it.isNotEmpty() }
                ?.joinToString(" ")
                .orEmpty()

            val primaryBody = listOf(bigText, text, lines, subText)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" ")
            return title to primaryBody
        }

        fun isNotificationAccessEnabled(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val componentName = ComponentName(context, TransactionNotificationListenerService::class.java)
            return enabledListeners.split(':').any {
                it.equals(componentName.flattenToString(), ignoreCase = true) ||
                    it.equals(componentName.flattenToShortString(), ignoreCase = true)
            }
        }
    }
}
