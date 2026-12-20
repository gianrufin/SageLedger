package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.CurrencyFormatter
import com.example.data.model.CategoryCatalog
import com.example.data.model.GitHubReleaseNotice
import com.example.data.model.PaymentSource
import com.example.data.model.RecurringPreset
import com.example.data.model.SavingsProjection
import com.example.data.model.SpendingTransaction
import com.example.data.model.ThemeModePreference
import com.example.data.model.Trip
import com.example.data.model.TripSummary
import com.example.notifications.CaptureBannerIssue
import com.example.notifications.CaptureDiagnosticStatus
import com.example.notifications.CaptureHealthEvaluator
import com.example.notifications.CaptureHealthStore
import com.example.notifications.DiagnosticEntry
import com.example.notifications.SpendingAlertNotifier
import com.example.notifications.TransactionNotificationListenerService
import com.example.ui.components.AccountProfileSheet
import com.example.ui.components.AlertsInboxSheet
import com.example.ui.components.CaptureDiagnosticsSheet
import com.example.ui.components.CaptureHealthBanner
import com.example.ui.components.CollapsibleSectionBody
import com.example.ui.components.CollapsibleSectionHeader
import com.example.ui.components.CrispCard
import com.example.ui.components.EntranceStagger
import com.example.ui.components.HeroBudgetGaugeRing
import com.example.ui.components.LedgerTransactionRow
import com.example.ui.components.OemBatteryGuideSheet
import com.example.ui.components.maskedAmount
import com.example.ui.components.rememberCaptureHealthSnapshot
import com.example.ui.components.rememberLedgerHaptics
import com.example.ui.components.springPressScale
import com.example.ui.theme.LocalLedgerExtraColors
import com.example.ui.theme.LocalPrivacyMask
import com.example.ui.theme.TabularAmountStyle
import com.example.ui.viewmodel.DashboardSnapshot
import com.example.ui.viewmodel.UiState
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private enum class TransactionFilter(val label: String, val source: PaymentSource? = null) {
    ALL("All"),
    TRIPS("Trips"),
    E_WALLET("E-Wallet", PaymentSource.E_WALLET),
    GOOGLE_PAY("GPay", PaymentSource.GOOGLE_PAY),
    CREDIT_CARD("Card", PaymentSource.CREDIT_CARD),
    SMS_ALERT("SMS", PaymentSource.SMS_ALERT),
    CASH("Cash", PaymentSource.CASH),
    NEEDS_REVIEW("To Confirm")
}

private data class DayTransactionGroup(
    val dayKey: Long,
    val headerLabel: String,
    val dayTotalCents: Long,
    val items: List<SpendingTransaction>
)

@Composable
fun OverviewScreen(
    state: UiState<DashboardSnapshot>,
    updateNotice: GitHubReleaseNotice?,
    onQuickAddPreset: (RecurringPreset) -> Unit,
    onAddPresetClicked: () -> Unit,
    onTransactionClick: (SpendingTransaction) -> Unit,
    onConfirmTransaction: (SpendingTransaction) -> Unit = {},
    onConfirmAllAlerts: (List<SpendingTransaction>) -> Unit = {},
    onDeleteTransaction: (SpendingTransaction) -> Unit = {},
    onManualEntryClick: () -> Unit,
    onDismissUpdate: (permanentlyForTag: Boolean) -> Unit,
    userInitial: String = "S",
    userName: String = "",
    userEmail: String = "",
    themeMode: ThemeModePreference = ThemeModePreference.SYSTEM,
    onSetThemeMode: (ThemeModePreference) -> Unit = {},
    privacyMasked: Boolean = false,
    onTogglePrivacyMask: () -> Unit = {},
    overviewSummaryCollapsed: Boolean = false,
    onToggleOverviewSummaryCollapsed: () -> Unit = {},
    quickLogCollapsed: Boolean = false,
    onToggleQuickLogCollapsed: () -> Unit = {},
    onSignOut: () -> Unit = {},
    onNavigateToReports: () -> Unit = {},
    onNavigateToPlan: () -> Unit = {},
    onNavigateToSettings: () -> Unit = {},
    onOpenTripDetail: (TripSummary) -> Unit = {},
    onPauseActiveTrip: () -> Unit = {},
    onLogActiveTripExpense: (String) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val extraColors = LocalLedgerExtraColors.current
    val isPrivacyMasked = LocalPrivacyMask.current || privacyMasked
    val haptics = rememberLedgerHaptics()
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val captureHealth = rememberCaptureHealthSnapshot()
    val healthStore = remember(context) { CaptureHealthStore.getInstance(context) }

    var showAccountSheet by remember { mutableStateOf(false) }
    var showAlertsSheet by remember { mutableStateOf(false) }
    var showDiagnosticsSheet by remember { mutableStateOf(false) }
    var showBatteryGuideSheet by remember { mutableStateOf(false) }
    var showSearchField by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(TransactionFilter.ALL) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                onShowMessage("Confirmation popups enabled.")
            }
        }
    )

    val triggerReconnect: () -> Unit = {
        TransactionNotificationListenerService.requestRebindIfNeeded(context, force = true)
        onShowMessage("Reconnecting auto-capture listener...")
    }

    val triggerScanActive: () -> Unit = {
        scope.launch {
            val result = TransactionNotificationListenerService.scanActiveNotificationsNow(context)
            val msg = when {
                !result.listenerConnected -> "Listener paused — reconnecting now. Try again in a moment."
                result.savedCount > 0 -> "Found ${result.savedCount} missed purchase${if (result.savedCount == 1) "" else "s"}!"
                result.queuedCount > 0 -> "Queued ${result.queuedCount} alert${if (result.queuedCount == 1) "" else "s"} for sync."
                result.duplicateCount > 0 -> "All active payment alerts are already logged."
                else -> "No unread payment alerts found in notification shade."
            }
            onShowMessage(msg)
        }
    }

    val triggerRetryQueue: () -> Unit = {
        scope.launch {
            val count = TransactionNotificationListenerService.flushPendingQueue(context)
            onShowMessage(
                if (count > 0) "Synced $count queued alert${if (count == 1) "" else "s"}!"
                else "No queued alerts could be synced right now."
            )
        }
    }

    if (updateNotice != null) {
        GitHubUpdateDialog(
            notice = updateNotice,
            onOpenRelease = {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(updateNotice.htmlUrl))
                runCatching { context.startActivity(intent) }
                onDismissUpdate(false)
            },
            onDismiss = { permanent -> onDismissUpdate(permanent) }
        )
    }

    val snapshotData = (state as? UiState.Success)?.data
    if (showAccountSheet && snapshotData != null) {
        AccountProfileSheet(
            userName = userName,
            userEmail = userEmail,
            userInitial = userInitial,
            currencyCode = snapshotData.settings.currencyCode,
            monthlyBudgetCents = snapshotData.settings.monthlyBudgetCents,
            monthlyIncomeCents = snapshotData.settings.monthlyIncomeCents,
            themeMode = themeMode,
            onSetThemeMode = onSetThemeMode,
            onOpenSettings = onNavigateToSettings,
            onSignOut = onSignOut,
            onDismiss = { showAccountSheet = false }
        )
    }

    if (showAlertsSheet && snapshotData != null) {
        val pendingAlerts = remember(snapshotData.transactions) {
            snapshotData.transactions.filter { it.needsReview }
        }
        AlertsInboxSheet(
            pendingAlerts = pendingAlerts,
            currencyCode = snapshotData.settings.currencyCode,
            categories = snapshotData.categories,
            captureHealth = captureHealth,
            onRequestPostNotif = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onOpenListenerSettings = {
                CaptureHealthStore.openNotificationListenerSettings(context)
            },
            onReconnect = triggerReconnect,
            onScanActive = triggerScanActive,
            onOpenDiagnostics = { showDiagnosticsSheet = true },
            onConfirmAlert = onConfirmTransaction,
            onConfirmAll = onConfirmAllAlerts,
            onDeleteAlert = onDeleteTransaction,
            onEditAlert = onTransactionClick,
            onDismiss = { showAlertsSheet = false }
        )
    }

    if (showDiagnosticsSheet && snapshotData != null) {
        CaptureDiagnosticsSheet(
            snapshot = captureHealth,
            currencyCode = snapshotData.settings.currencyCode,
            merchantRules = snapshotData.merchantRules,
            categories = snapshotData.categories,
            onReconnect = triggerReconnect,
            onScanActive = triggerScanActive,
            onRetryQueue = triggerRetryQueue,
            onSendTestAlert = {
                val sent = SpendingAlertNotifier.showTestPurchaseAlert(
                    context = context,
                    currencyCode = snapshotData.settings.currencyCode
                )
                scope.launch {
                    healthStore.appendDiagnostic(
                        DiagnosticEntry(
                            sourceLabel = "Test Tool",
                            status = if (sent) CaptureDiagnosticStatus.TEST else CaptureDiagnosticStatus.ERROR,
                            summary = if (sent) "Sent test alert popup" else "Notification permission blocked",
                            reason = if (sent) "Check your notification shade" else "Grant alert permission first"
                        )
                    )
                }
                onShowMessage(
                    if (sent) "Test alert sent — check your notification shade."
                    else "Allow confirmation popups first to send a test alert."
                )
            },
            onClearLogs = {
                scope.launch {
                    healthStore.clearDiagnostics()
                    onShowMessage("Capture log cleared.")
                }
            },
            onOpenBatteryGuide = {
                showDiagnosticsSheet = false
                showBatteryGuideSheet = true
            },
            onOpenListenerSettings = {
                CaptureHealthStore.openNotificationListenerSettings(context)
            },
            onDismiss = { showDiagnosticsSheet = false }
        )
    }

    if (showBatteryGuideSheet) {
        OemBatteryGuideSheet(
            isBatteryUnrestricted = captureHealth.isBatteryUnrestricted,
            onDismiss = { showBatteryGuideSheet = false }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        when (state) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CrispCard(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(20.dp)
                        )
                    }
                }
            }
            is UiState.Success -> {
                val data = state.data
                val currency = data.settings.currencyCode
                val tripMap = remember(data.trips) { data.trips.associateBy { it.id } }

                val filteredTransactions = remember(data.transactions, data.categories, tripMap, searchQuery, activeFilter) {
                    val query = searchQuery.trim().lowercase(Locale.US)
                    data.transactions
                        .filter { tx ->
                            val matchesFilter = when (activeFilter) {
                                TransactionFilter.ALL -> true
                                TransactionFilter.TRIPS -> !tx.tripId.isNullOrBlank()
                                TransactionFilter.NEEDS_REVIEW -> tx.needsReview
                                else -> tx.paymentSourceEnum == activeFilter.source
                            }
                            val tripNameMatch = tx.tripId?.let { tripMap[it]?.name?.lowercase(Locale.US)?.contains(query) } == true
                            val categoryDisplay = CategoryCatalog.resolveFromList(tx.category, data.categories).displayName
                            val matchesQuery = query.isEmpty() ||
                                tx.merchant.lowercase(Locale.US).contains(query) ||
                                categoryDisplay.lowercase(Locale.US).contains(query) ||
                                tx.note.lowercase(Locale.US).contains(query) ||
                                tripNameMatch
                            matchesFilter && matchesQuery
                        }
                        .take(30)
                }
                val groupedTransactions = remember(filteredTransactions, tripMap, currency) {
                    groupTransactionsByDay(filteredTransactions, tripMap, currency)
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .statusBarsPadding(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 112.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Clean Greeting Header (Avatar + Greeting/Name + Privacy Eye + Search + Bell)
                    item(key = "overview_greeting_header") {
                        OverviewGreetingHeader(
                            userInitial = userInitial,
                            userName = userName,
                            unreviewedCount = data.unreviewedCount,
                            listenerNeedsAttention = CaptureHealthEvaluator.primaryIssue(captureHealth) != CaptureBannerIssue.NONE,
                            searchActive = showSearchField,
                            privacyMasked = isPrivacyMasked,
                            onTogglePrivacy = {
                                haptics.tick()
                                onTogglePrivacyMask()
                            },
                            onAvatarClick = { showAccountSheet = true },
                            onSearchClick = {
                                val next = !showSearchField
                                showSearchField = next
                                if (!next) {
                                    searchQuery = ""
                                } else {
                                    scope.launch { listState.animateScrollToItem(3) }
                                }
                            },
                            onBellClick = { showAlertsSheet = true }
                        )
                    }

                    // 2. Signature Charcoal Hero Card + Ring Gauge (regular monthly spending)
                    item(key = "charcoal_spending_hero") {
                        EntranceStagger(index = 0) {
                            MonthlySpendingHeroCard(
                                spentCents = data.monthSpentCents,
                                budgetCents = data.settings.monthlyBudgetCents,
                                currencyCode = currency,
                                onPeriodClick = onNavigateToReports,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                    }

                    // 2b. Active Trip Auto-Tag Banner (when a trip is currently active)
                    val activeTrip = data.activeTripSummary
                    if (activeTrip != null) {
                        item(key = "active_trip_banner") {
                            EntranceStagger(index = 1) {
                                ActiveTripBannerCard(
                                    summary = activeTrip,
                                    homeCurrencyCode = currency,
                                    onOpenTrip = { onOpenTripDetail(activeTrip) },
                                    onLogTripSpend = { onLogActiveTripExpense(activeTrip.trip.id) },
                                    onPauseAutoTag = onPauseActiveTrip,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            }
                        }
                    }

                    // 3. Collapsible 2-Column Metric Summary Cards
                    item(key = "summary_bento_row") {
                        EntranceStagger(index = 2) {
                            val isOver = data.settings.monthlyBudgetCents - data.monthSpentCents < 0L
                            val safeSummary = if (isOver || data.savingsProjection.dailyAllowanceCents <= 0L) {
                                "Limit hit"
                            } else {
                                "Safe ${
                                    maskedAmount(
                                        isPrivacyMasked,
                                        CurrencyFormatter.formatCompactCents(
                                            data.savingsProjection.dailyAllowanceCents,
                                            currency
                                        )
                                    )
                                }/day"
                            }
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CollapsibleSectionHeader(
                                    title = "At a Glance",
                                    collapsed = overviewSummaryCollapsed,
                                    onToggle = {
                                        haptics.tick()
                                        onToggleOverviewSummaryCollapsed()
                                    },
                                    collapsedSummary = safeSummary,
                                    modifier = Modifier.testTag("collapse_summary_header")
                                )
                                CollapsibleSectionBody(collapsed = overviewSummaryCollapsed) {
                                    OverviewSummaryRow(
                                        projection = data.savingsProjection,
                                        budgetCents = data.settings.monthlyBudgetCents,
                                        spentCents = data.monthSpentCents,
                                        currencyCode = currency,
                                        onSafeLimitClick = onNavigateToPlan,
                                        onProjectedSavingsClick = onNavigateToReports
                                    )
                                }
                            }
                        }
                    }

                    // 4. Contextual Review Inbox Strip (only if pending review items exist)
                    if (data.unreviewedCount > 0) {
                        item(key = "unreviewed_inbox_strip") {
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                CrispCard(
                                    onClick = { showAlertsSheet = true },
                                    shape = RoundedCornerShape(18.dp),
                                    containerColor = extraColors.expenseCoralContainer,
                                    borderColor = extraColors.expenseCoral.copy(alpha = 0.3f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .springPressScale()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Bolt,
                                                contentDescription = null,
                                                tint = extraColors.expenseCoral,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "${data.unreviewedCount} captured alert${if (data.unreviewedCount > 1) "s" else ""} ready to confirm",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = extraColors.onExpenseCoralContainer,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = extraColors.expenseCoral,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Smart Capture Health Banner (only when attention is needed)
                    if (CaptureHealthEvaluator.primaryIssue(captureHealth) != CaptureBannerIssue.NONE) {
                        item(key = "capture_health_banner") {
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                CaptureHealthBanner(
                                    snapshot = captureHealth,
                                    onOpenListenerSettings = {
                                        CaptureHealthStore.openNotificationListenerSettings(context)
                                    },
                                    onRequestPostNotif = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    onReconnectNow = triggerReconnect,
                                    onRetryQueue = triggerRetryQueue,
                                    onOpenBatterySettings = {
                                        CaptureHealthStore.openBatterySettings(context)
                                    },
                                    onOpenBatteryGuide = { showBatteryGuideSheet = true },
                                    onOpenDiagnostics = { showDiagnosticsSheet = true }
                                )
                            }
                        }
                    }

                    // 6. Collapsible Quick Log Shortcuts
                    item(key = "quick_add_recurring") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            CollapsibleSectionHeader(
                                title = "Quick Log",
                                collapsed = quickLogCollapsed,
                                onToggle = {
                                    haptics.tick()
                                    onToggleQuickLogCollapsed()
                                },
                                collapsedSummary = "${data.recurringPresets.size} shortcuts",
                                trailingAction = {
                                    Text(
                                        text = "+ New shortcut",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .clickable(onClick = onAddPresetClicked)
                                            .padding(horizontal = 6.dp, vertical = 4.dp)
                                            .testTag("add_preset_button")
                                    )
                                },
                                modifier = Modifier
                                    .padding(horizontal = 16.dp)
                                    .testTag("collapse_quick_log_header")
                            )

                            CollapsibleSectionBody(collapsed = quickLogCollapsed) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(data.recurringPresets, key = { it.id }) { preset ->
                                        CrispCard(
                                            onClick = {
                                                haptics.confirm()
                                                onQuickAddPreset(preset)
                                            },
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .springPressScale()
                                                .testTag("quick_add_chip_${preset.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = preset.label,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = maskedAmount(
                                                        isPrivacyMasked,
                                                        CurrencyFormatter.formatCents(preset.amountCents, currency)
                                                    ),
                                                    style = TabularAmountStyle.copy(
                                                        fontSize = 13.sp,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 7. Recent Activity Section Header, Search & Filter Pills
                    item(key = "transactions_controls") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Recent Activity",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Add cash",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable(onClick = onManualEntryClick)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("manual_reconcile_link")
                                )
                            }

                            AnimatedVisibility(visible = showSearchField) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("Search merchant, category, or note...") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                if (searchQuery.isNotEmpty()) {
                                                    searchQuery = ""
                                                } else {
                                                    showSearchField = false
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear or close search"
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .testTag("tx_search_input")
                                )
                            }

                            val visibleFilters = remember(data.transactions, data.trips, data.unreviewedCount, activeFilter) {
                                val usedSources = data.transactions.map { it.paymentSourceEnum }.toSet()
                                TransactionFilter.entries.filter { filter ->
                                    when (filter) {
                                        TransactionFilter.ALL -> true
                                        TransactionFilter.TRIPS -> data.trips.isNotEmpty() || data.transactions.any { !it.tripId.isNullOrBlank() }
                                        TransactionFilter.NEEDS_REVIEW -> data.unreviewedCount > 0 || activeFilter == TransactionFilter.NEEDS_REVIEW
                                        else -> filter.source in usedSources || activeFilter == filter
                                    }
                                }
                            }
                            LaunchedEffect(visibleFilters) {
                                if (activeFilter !in visibleFilters) {
                                    activeFilter = TransactionFilter.ALL
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                visibleFilters.forEach { filter ->
                                    val selected = activeFilter == filter
                                    val chipLabel = if (filter == TransactionFilter.NEEDS_REVIEW && data.unreviewedCount > 0) {
                                        "${filter.label} (${data.unreviewedCount})"
                                    } else {
                                        filter.label
                                    }
                                    val selectedBg = when {
                                        filter == TransactionFilter.E_WALLET || filter == TransactionFilter.TRIPS -> extraColors.cobaltAccent
                                        filter == TransactionFilter.NEEDS_REVIEW -> extraColors.expenseCoral
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                    val selectedText = when {
                                        filter == TransactionFilter.E_WALLET || filter == TransactionFilter.TRIPS || filter == TransactionFilter.NEEDS_REVIEW -> Color.White
                                        else -> MaterialTheme.colorScheme.onPrimary
                                    }

                                    Surface(
                                        onClick = { activeFilter = filter },
                                        shape = RoundedCornerShape(50),
                                        color = if (selected) selectedBg else MaterialTheme.colorScheme.surface,
                                        border = if (selected) null else BorderStroke(0.8.dp, extraColors.hairlineBorder),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 36.dp)
                                            .testTag("tx_filter_${filter.name.lowercase()}")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = chipLabel,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) selectedText else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 8. Activity Rows grouped by day
                    if (data.transactions.isEmpty()) {
                        item(key = "empty_transactions") {
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                CrispCard(
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ReceiptLong,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(32.dp)
                                        )
                                        Text(
                                            text = "No activity recorded yet",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Tap + below to add a cash or e-wallet purchase, or allow notification access for automatic capture.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedButton(onClick = onManualEntryClick) {
                                            Text("Record first purchase")
                                        }
                                    }
                                }
                            }
                        }
                    } else if (groupedTransactions.isEmpty()) {
                        item(key = "empty_filtered") {
                            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                CrispCard(
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "No matching activity",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Try clearing your search or switching back to All sources.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(
                                            onClick = {
                                                searchQuery = ""
                                                activeFilter = TransactionFilter.ALL
                                            }
                                        ) {
                                            Text("Reset filters")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = groupedTransactions,
                            key = { "day_sheet_${it.dayKey}" }
                        ) { group ->
                            Column(
                                modifier = Modifier
                                    .animateItem()
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = group.headerLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = maskedAmount(
                                            isPrivacyMasked,
                                            CurrencyFormatter.formatCents(group.dayTotalCents, currency)
                                        ),
                                        style = TabularAmountStyle.copy(
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                    )
                                }

                                CrispCard(
                                    shape = RoundedCornerShape(22.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(22.dp))
                                ) {
                                    group.items.forEachIndexed { idx, tx ->
                                        val txTrip = tx.tripId?.let { tripMap[it] }
                                        val catInfo = CategoryCatalog.resolveFromList(tx.category, data.categories)
                                        LedgerTransactionRow(
                                            transaction = tx,
                                            currencyCode = txTrip?.currencyCode ?: currency,
                                            categoryInfo = catInfo,
                                            tripName = txTrip?.name,
                                            onClick = { onTransactionClick(tx) },
                                            onSwipeConfirm = { confirmed ->
                                                haptics.confirm()
                                                onConfirmTransaction(confirmed)
                                            },
                                            onSwipeDelete = { deleted ->
                                                haptics.tick()
                                                onDeleteTransaction(deleted)
                                            },
                                            showBottomDivider = idx < group.items.lastIndex
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewGreetingHeader(
    userInitial: String,
    userName: String,
    unreviewedCount: Int,
    listenerNeedsAttention: Boolean,
    searchActive: Boolean,
    privacyMasked: Boolean,
    onTogglePrivacy: () -> Unit,
    onAvatarClick: () -> Unit,
    onSearchClick: () -> Unit,
    onBellClick: () -> Unit
) {
    val extraColors = LocalLedgerExtraColors.current
    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Good morning"
            hour < 18 -> "Good afternoon"
            else -> "Good evening"
        }
    }
    val displayName = remember(userName) {
        userName.trim().ifBlank { "SageLedger" }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Circular Avatar + Greeting + Name
        Row(
            modifier = Modifier
                .weight(1f)
                .defaultMinSize(minHeight = 48.dp)
                .clip(RoundedCornerShape(50))
                .clickable(onClick = onAvatarClick)
                .padding(end = 10.dp)
                .testTag("header_avatar_button"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = extraColors.heroCardBg,
                border = BorderStroke(1.dp, extraColors.hairlineBorder),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = userInitial.take(1).uppercase(Locale.US),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = extraColors.heroCardInk
                    )
                }
            }
            Column {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Right: Privacy Eye, Search & Bell circular action buttons
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onTogglePrivacy,
                shape = CircleShape,
                color = if (privacyMasked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.8.dp, extraColors.hairlineBorder),
                modifier = Modifier
                    .size(44.dp)
                    .testTag("privacy_mask_toggle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (privacyMasked) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                        contentDescription = if (privacyMasked) "Show balances" else "Hide balances",
                        tint = if (privacyMasked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Surface(
                onClick = onSearchClick,
                shape = CircleShape,
                color = if (searchActive) extraColors.contrastPillBg else MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.8.dp, extraColors.hairlineBorder),
                modifier = Modifier
                    .size(44.dp)
                    .testTag("toggle_tx_search_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (searchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "Search activity",
                        tint = if (searchActive) extraColors.contrastPillText else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Surface(
                onClick = onBellClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.8.dp, extraColors.hairlineBorder),
                modifier = Modifier
                    .size(44.dp)
                    .testTag("header_bell_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Notifications,
                        contentDescription = "Open alerts inbox",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                    if (listenerNeedsAttention || unreviewedCount > 0) {
                        Surface(
                            shape = CircleShape,
                            color = extraColors.expenseCoral,
                            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(9.dp)
                                .size(9.dp)
                        ) {}
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlySpendingHeroCard(
    spentCents: Long,
    budgetCents: Long,
    currencyCode: String,
    onPeriodClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalLedgerExtraColors.current
    val safeTarget = budgetCents.coerceAtLeast(1L)
    val remainingCents = budgetCents - spentCents
    val isOver = remainingCents < 0L
    val pctUsed = ((spentCents.toDouble() / safeTarget.toDouble()) * 100.0).roundToInt()

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = extraColors.heroCardBg,
        border = BorderStroke(0.8.dp, extraColors.heroCardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onPeriodClick,
                    shape = RoundedCornerShape(50),
                    color = Color.White,
                    modifier = Modifier.defaultMinSize(minHeight = 32.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "This Month",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color(0xFF181C20)
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Open reports",
                            tint = Color(0xFF181C20),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Total Monthly Spending",
                        style = MaterialTheme.typography.bodySmall,
                        color = extraColors.heroCardMuted
                    )
                    val isPrivacyMasked = LocalPrivacyMask.current
                    Text(
                        text = maskedAmount(
                            isPrivacyMasked,
                            CurrencyFormatter.formatCents(spentCents, currencyCode)
                        ),
                        style = TabularAmountStyle.copy(
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.8).sp,
                            color = extraColors.heroCardInk
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = extraColors.heroCardChipBg
                ) {
                    val isPrivacyMasked = LocalPrivacyMask.current
                    val chipInk = if (isOver) Color(0xFFFCA5A5) else extraColors.heroAccentChipInk
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TrendingUp,
                            contentDescription = null,
                            tint = if (isOver) Color(0xFFF87171) else extraColors.heroAccentChipInk,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (isOver) {
                                "Over by ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCompactCents(-remainingCents, currencyCode))}"
                            } else {
                                "Left ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCompactCents(remainingCents, currencyCode))}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = chipInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HeroBudgetGaugeRing(
                percentage = pctUsed,
                isOverBudget = isOver,
                centerLabel = "Total Spending",
                size = 114.dp
            )
        }
    }
}

@Composable
private fun OverviewSummaryRow(
    projection: SavingsProjection,
    budgetCents: Long,
    spentCents: Long,
    currencyCode: String,
    onSafeLimitClick: () -> Unit,
    onProjectedSavingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalLedgerExtraColors.current
    val isPrivacyMasked = LocalPrivacyMask.current
    val isOver = budgetCents - spentCents < 0L
    val projectedPositive = projection.projectedSavingsCents >= 0L
    val absProjected = if (projectedPositive) projection.projectedSavingsCents else -projection.projectedSavingsCents
    val projectedPrefix = if (projectedPositive && absProjected > 0L) "+" else if (!projectedPositive) "-" else ""

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SummaryBentoCard(
            icon = Icons.Rounded.Shield,
            label = "Safe Daily Allowance",
            value = if (isOver || projection.dailyAllowanceCents <= 0L) {
                "Limit hit"
            } else {
                maskedAmount(
                    isPrivacyMasked,
                    CurrencyFormatter.formatCents(projection.dailyAllowanceCents, currencyCode)
                )
            },
            subLabel = "${projection.remainingDaysInMonth}d left · Cap ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCompactCents(budgetCents, currencyCode))}",
            valueColor = if (isOver) extraColors.expenseCoral else MaterialTheme.colorScheme.onSurface,
            onClick = onSafeLimitClick,
            modifier = Modifier
                .weight(1f)
                .testTag("safe_to_spend_pill")
        )

        SummaryBentoCard(
            icon = Icons.Rounded.Savings,
            label = if (projectedPositive) "Projected Savings" else "Projected Deficit",
            value = maskedAmount(
                isPrivacyMasked,
                projectedPrefix + CurrencyFormatter.formatCompactCents(absProjected, currencyCode)
            ),
            subLabel = "${projection.noSpendDaysThisMonth} no-spend ${if (projection.noSpendDaysThisMonth == 1) "day" else "days"}",
            valueColor = if (projectedPositive) MaterialTheme.colorScheme.onSurface else extraColors.expenseCoral,
            onClick = onProjectedSavingsClick,
            modifier = Modifier
                .weight(1f)
                .testTag("no_spend_days_badge")
        )
    }
}

@Composable
private fun SummaryBentoCard(
    icon: ImageVector,
    label: String,
    value: String,
    subLabel: String,
    valueColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalLedgerExtraColors.current
    CrispCard(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        modifier = modifier.springPressScale()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = extraColors.iconWellBg,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = value,
                    style = TabularAmountStyle.copy(
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = valueColor
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun groupTransactionsByDay(
    transactions: List<SpendingTransaction>,
    tripMap: Map<String, Trip> = emptyMap(),
    homeCurrencyCode: String = "PHP"
): List<DayTransactionGroup> {
    if (transactions.isEmpty()) return emptyList()
    val cal = Calendar.getInstance()
    val nowCal = Calendar.getInstance()
    val todayDayOfYear = nowCal.get(Calendar.DAY_OF_YEAR)
    val todayYear = nowCal.get(Calendar.YEAR)

    nowCal.add(Calendar.DAY_OF_YEAR, -1)
    val yestDayOfYear = nowCal.get(Calendar.DAY_OF_YEAR)
    val yestYear = nowCal.get(Calendar.YEAR)

    val fullDateFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())

    return transactions
        .groupBy { tx ->
            cal.timeInMillis = tx.occurredAtMillis
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }
        .entries
        .sortedByDescending { it.key }
        .map { (dayStart, list) ->
            cal.timeInMillis = dayStart
            val dYear = cal.get(Calendar.YEAR)
            val dDay = cal.get(Calendar.DAY_OF_YEAR)
            val label = when {
                dYear == todayYear && dDay == todayDayOfYear -> "Today"
                dYear == yestYear && dDay == yestDayOfYear -> "Yesterday"
                else -> fullDateFmt.format(Date(dayStart))
            }
            val dayHomeTotal = list.sumOf { tx ->
                val trip = tx.tripId?.let { tripMap[it] }
                if (trip != null && !trip.currencyCode.equals(homeCurrencyCode, ignoreCase = true)) {
                    (tx.amountCents.toDouble() * trip.exchangeRateToHome.coerceAtLeast(0.0001)).roundToLong()
                } else {
                    tx.amountCents
                }
            }
            DayTransactionGroup(
                dayKey = dayStart,
                headerLabel = label,
                dayTotalCents = dayHomeTotal,
                items = list.sortedByDescending { it.occurredAtMillis }
            )
        }
}


@Composable
private fun GitHubUpdateDialog(
    notice: GitHubReleaseNotice,
    onOpenRelease: () -> Unit,
    onDismiss: (Boolean) -> Unit
) {
    AlertDialog(
        onDismissRequest = { onDismiss(false) },
        icon = {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = "Update available",
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(text = "Update available (${notice.tagName})")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = notice.releaseName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = notice.notes.take(360),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenRelease,
                modifier = Modifier.testTag("github_update_open_button")
            ) {
                Text(
                    if (notice.htmlUrl.endsWith(".apk", ignoreCase = true)) {
                        "Download APK"
                    } else {
                        "View release"
                    }
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onDismiss(true) },
                modifier = Modifier.testTag("github_update_dismiss_button")
            ) {
                Text("Skip ${notice.tagName}")
            }
        },
        modifier = Modifier.testTag("github_update_dialog")
    )
}
