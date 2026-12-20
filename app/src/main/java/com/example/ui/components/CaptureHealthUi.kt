package com.example.ui.components

import android.content.Context
import android.os.Build
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.NotificationsPaused
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Troubleshoot
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.CurrencyFormatter
import com.example.data.categorization.MerchantCategorizer
import com.example.data.categorization.ParseEvaluationResult
import com.example.data.categorization.PurchaseNotificationParser
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryDisplayInfo
import com.example.data.model.MerchantRule
import com.example.notifications.CaptureBannerIssue
import com.example.notifications.CaptureDiagnosticStatus
import com.example.notifications.CaptureHealthEvaluator
import com.example.notifications.CaptureHealthSnapshot
import com.example.notifications.CaptureHealthStore
import com.example.notifications.DiagnosticEntry
import com.example.notifications.OemBrand
import com.example.notifications.PersistedCaptureHealth
import com.example.notifications.SpendingAlertNotifier
import com.example.notifications.TransactionNotificationListenerService
import com.example.notifications.detectOemBrand
import com.example.notifications.oemSleepSteps
import com.example.ui.theme.LocalLedgerExtraColors
import com.example.ui.theme.LocalPrivacyMask
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.TabularAmountStyle

@Composable
fun rememberCaptureHealthSnapshot(): CaptureHealthSnapshot {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val healthStore = remember(context) { CaptureHealthStore.getInstance(context) }

    val persisted by healthStore.persistedFlow.collectAsStateWithLifecycle(
        initialValue = PersistedCaptureHealth()
    )
    val isBound by TransactionNotificationListenerService.isBoundFlow.collectAsStateWithLifecycle()
    var refreshTick by remember { mutableIntStateOf(0) }

    val accessEnabled = remember(refreshTick) {
        TransactionNotificationListenerService.isNotificationAccessEnabled(context)
    }
    val postNotifGranted = remember(refreshTick) {
        SpendingAlertNotifier.hasPostPermission(context)
    }
    val batteryUnrestricted = remember(refreshTick) {
        CaptureHealthStore.isIgnoringBatteryOptimizations(context)
    }

    LaunchedEffect(accessEnabled, isBound) {
        if (accessEnabled && !isBound) {
            TransactionNotificationListenerService.requestRebindIfNeeded(context)
        }
        if (persisted.pendingQueue.isNotEmpty()) {
            TransactionNotificationListenerService.flushPendingQueue(context)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
                TransactionNotificationListenerService.requestRebindIfNeeded(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return remember(persisted, isBound, accessEnabled, postNotifGranted, batteryUnrestricted) {
        CaptureHealthSnapshot(
            isAccessEnabled = accessEnabled,
            isBound = isBound || (accessEnabled && persisted.lastKnownBound && persisted.lastConnectedAt > persisted.lastDisconnectedAt),
            postNotifGranted = postNotifGranted,
            isBatteryUnrestricted = batteryUnrestricted,
            lastConnectedAt = persisted.lastConnectedAt,
            lastDisconnectedAt = persisted.lastDisconnectedAt,
            lastNotificationSeenAt = persisted.lastNotificationSeenAt,
            lastCaptureSuccessAt = persisted.lastCaptureSuccessAt,
            lastFailureReason = persisted.lastFailureReason,
            pendingQueueCount = persisted.pendingQueue.size,
            recentLogs = persisted.recentLogs
        )
    }
}

@Composable
fun CaptureHealthStatusPill(
    snapshot: CaptureHealthSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalLedgerExtraColors.current
    val issue = CaptureHealthEvaluator.primaryIssue(snapshot)
    val label = CaptureHealthEvaluator.statusLabel(snapshot)

    val (bgColor, textColor, dotColor) = when (issue) {
        CaptureBannerIssue.NONE -> Triple(
            extraColors.positiveGreenContainer,
            extraColors.onPositiveGreenContainer,
            extraColors.positiveGreen
        )
        CaptureBannerIssue.LISTENER_DISCONNECTED,
        CaptureBannerIssue.BATTERY_RESTRICTED -> Triple(
            if (extraColors.isDark) Color(0xFF3E2A0B) else Color(0xFFFEF3C7),
            if (extraColors.isDark) Color(0xFFFCD34D) else Color(0xFF92400E),
            Color(0xFFD97706)
        )
        CaptureBannerIssue.PENDING_QUEUE -> Triple(
            extraColors.cobaltContainer,
            extraColors.onCobaltContainer,
            extraColors.cobaltAccent
        )
        CaptureBannerIssue.ACCESS_OFF,
        CaptureBannerIssue.POST_NOTIF_OFF -> Triple(
            extraColors.expenseCoralContainer,
            extraColors.onExpenseCoralContainer,
            extraColors.expenseCoral
        )
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor,
        modifier = modifier
            .defaultMinSize(minHeight = 34.dp)
            .testTag("capture_status_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CaptureHealthBanner(
    snapshot: CaptureHealthSnapshot,
    onOpenListenerSettings: () -> Unit,
    onRequestPostNotif: () -> Unit,
    onReconnectNow: () -> Unit,
    onRetryQueue: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenBatteryGuide: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalLedgerExtraColors.current
    val haptics = rememberLedgerHaptics()
    val issue = CaptureHealthEvaluator.primaryIssue(snapshot)

    AnimatedVisibility(
        visible = issue != CaptureBannerIssue.NONE,
        enter = expandVertically(LedgerMotion.SizeSpring) + fadeIn(LedgerMotion.StandardSpring),
        exit = shrinkVertically(LedgerMotion.SizeSpring) + fadeOut(LedgerMotion.StandardSpring),
        modifier = modifier
    ) {
        val isWarning = issue == CaptureBannerIssue.LISTENER_DISCONNECTED || issue == CaptureBannerIssue.BATTERY_RESTRICTED
        val isCobalt = issue == CaptureBannerIssue.PENDING_QUEUE

        val containerColor = when {
            isCobalt -> extraColors.cobaltContainer
            isWarning -> if (extraColors.isDark) Color(0xFF33240C) else Color(0xFFFFFBEB)
            else -> extraColors.expenseCoralContainer
        }
        val borderColor = when {
            isCobalt -> extraColors.cobaltAccent.copy(alpha = 0.28f)
            isWarning -> Color(0xFFD97706).copy(alpha = 0.35f)
            else -> extraColors.expenseCoral.copy(alpha = 0.32f)
        }
        val accentColor = when {
            isCobalt -> extraColors.cobaltAccent
            isWarning -> Color(0xFFD97706)
            else -> extraColors.expenseCoral
        }
        val contentColor = when {
            isCobalt -> extraColors.onCobaltContainer
            isWarning -> if (extraColors.isDark) Color(0xFFFDE68A) else Color(0xFF78350F)
            else -> extraColors.onExpenseCoralContainer
        }

        val (icon, title, subtitle, primaryLabel, primaryAction) = when (issue) {
            CaptureBannerIssue.ACCESS_OFF -> Quintuple(
                Icons.Rounded.NotificationsOff,
                "Enable automatic purchase capture",
                "Allow SageLedger to read GCash, Maya, bank, card, and SMS alerts.",
                "Enable Access",
                onOpenListenerSettings
            )
            CaptureBannerIssue.POST_NOTIF_OFF -> Quintuple(
                Icons.Rounded.NotificationsActive,
                "Allow confirmation popups",
                "Get Confirm, Quick Edit, and Delete buttons when a purchase is captured.",
                "Allow Alerts",
                onRequestPostNotif
            )
            CaptureBannerIssue.LISTENER_DISCONNECTED -> Quintuple(
                Icons.Rounded.NotificationsPaused,
                "Auto-capture was paused by your phone",
                "Permission is still ON, but background listening stopped. Reconnect or check battery limits.",
                "Reconnect Now",
                onReconnectNow
            )
            CaptureBannerIssue.PENDING_QUEUE -> Quintuple(
                Icons.Rounded.Sync,
                "${snapshot.pendingQueueCount} captured alert${if (snapshot.pendingQueueCount == 1) "" else "s"} waiting to sync",
                snapshot.lastFailureReason ?: "Queued safely on your device until connection is restored.",
                "Retry Now",
                onRetryQueue
            )
            CaptureBannerIssue.BATTERY_RESTRICTED -> Quintuple(
                Icons.Rounded.BatteryAlert,
                "Keep auto-capture awake when idle",
                "Battery optimization can stop listening after several days without opening the app.",
                "Unrestrict Battery",
                onOpenBatterySettings
            )
            CaptureBannerIssue.NONE -> return@AnimatedVisibility
        }

        CrispCard(
            shape = RoundedCornerShape(20.dp),
            containerColor = containerColor,
            borderColor = borderColor,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("capture_health_banner")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = contentColor
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor.copy(alpha = 0.85f)
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            haptics.confirm()
                            primaryAction()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .springPressScale()
                            .testTag("capture_health_primary_button")
                    ) {
                        Text(
                            text = primaryLabel,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }

                    if (issue == CaptureBannerIssue.LISTENER_DISCONNECTED || issue == CaptureBannerIssue.BATTERY_RESTRICTED) {
                        OutlinedButton(
                            onClick = onOpenBatteryGuide,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("capture_health_guide_button")
                        ) {
                            Text("Sleep Guide", color = contentColor)
                        }
                    } else {
                        TextButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("capture_health_details_button")
                        ) {
                            Text("Diagnostics", color = contentColor)
                        }
                    }
                }
            }
        }
    }
}

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CaptureDiagnosticsSheet(
    snapshot: CaptureHealthSnapshot,
    currencyCode: String,
    merchantRules: List<MerchantRule> = emptyList(),
    categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories(),
    onReconnect: () -> Unit,
    onScanActive: () -> Unit,
    onRetryQueue: () -> Unit,
    onSendTestAlert: () -> Unit,
    onClearLogs: () -> Unit,
    onOpenBatteryGuide: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val extraColors = LocalLedgerExtraColors.current
    val isPrivacyMasked = LocalPrivacyMask.current
    val haptics = rememberLedgerHaptics()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val categorizer = remember { MerchantCategorizer() }

    var testSnippet by remember { mutableStateOf("") }
    val evalResult = remember(testSnippet) {
        if (testSnippet.isBlank()) null else PurchaseNotificationParser.evaluateRawText(testSnippet)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("capture_diagnostics_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Capture Diagnostics",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Live connection health, retry queue & parser test",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CaptureHealthStatusPill(snapshot = snapshot, onClick = {})
            }

            if (!snapshot.lastFailureReason.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = extraColors.expenseCoralContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = extraColors.expenseCoral,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = snapshot.lastFailureReason,
                            style = MaterialTheme.typography.bodySmall,
                            color = extraColors.onExpenseCoralContainer
                        )
                    }
                }
            }

            // 2x2 Health Timestamps Grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DiagnosticMetricTile(
                        label = "Last Connected",
                        value = formatRelativeTimestamp(snapshot.lastConnectedAt),
                        modifier = Modifier.weight(1f)
                    )
                    DiagnosticMetricTile(
                        label = "Last Alert Seen",
                        value = formatRelativeTimestamp(snapshot.lastNotificationSeenAt),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DiagnosticMetricTile(
                        label = "Last Saved",
                        value = formatRelativeTimestamp(snapshot.lastCaptureSuccessAt),
                        modifier = Modifier.weight(1f)
                    )
                    DiagnosticMetricTile(
                        label = "Pending Queue",
                        value = if (snapshot.pendingQueueCount == 0) "0 queued" else "${snapshot.pendingQueueCount} waiting",
                        highlight = snapshot.pendingQueueCount > 0,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Battery Optimization Row
            CrispCard(
                shape = RoundedCornerShape(18.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (snapshot.isBatteryUnrestricted) {
                                Icons.Rounded.BatteryChargingFull
                            } else {
                                Icons.Rounded.BatteryAlert
                            },
                            contentDescription = null,
                            tint = if (snapshot.isBatteryUnrestricted) extraColors.positiveGreen else Color(0xFFD97706),
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = if (snapshot.isBatteryUnrestricted) "Battery: Unrestricted" else "Battery: Restricted",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = detectOemBrand(Build.MANUFACTURER).label + " phone detected",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TextButton(
                        onClick = onOpenBatteryGuide,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Sleep Guide")
                    }
                }
            }

            // Quick Actions Flow
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        haptics.confirm()
                        if (snapshot.isAccessEnabled) onReconnect() else onOpenListenerSettings()
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("diag_reconnect_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(if (snapshot.isAccessEnabled) "Reconnect" else "Enable Access")
                }

                OutlinedButton(
                    onClick = {
                        haptics.tick()
                        onScanActive()
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("diag_scan_active_button")
                ) {
                    Text("Scan Active")
                }

                OutlinedButton(
                    onClick = {
                        haptics.confirm()
                        onSendTestAlert()
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("diag_send_test_alert_button")
                ) {
                    Text("Send Test Alert")
                }

                if (snapshot.pendingQueueCount > 0) {
                    OutlinedButton(
                        onClick = {
                            haptics.confirm()
                            onRetryQueue()
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("diag_retry_queue_button")
                    ) {
                        Text("Retry Queue (${snapshot.pendingQueueCount})")
                    }
                }
            }

            HorizontalDivider(color = extraColors.hairlineBorder)

            // Paste-and-Test Parser Card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "PASTE-AND-TEST PARSER",
                    style = MonoCodeStyle.copy(fontSize = 10.5.sp, letterSpacing = 0.85.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = testSnippet,
                    onValueChange = { testSnippet = it.take(360) },
                    label = { Text("Paste bank SMS or wallet alert") },
                    placeholder = { Text("e.g. You paid PHP 245.00 to Jollibee via GCash") },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("diag_parser_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val samples = listOf(
                        "GCash" to "You have sent PHP 245.00 to Starbucks Reserve via QRPh.",
                        "BDO" to "Your BDO card ending 4821 was used for PHP 1,250.50 at Shell Station.",
                        "Maya" to "Successful payment of PHP 389.00 to Mercury Drug via Maya.",
                        "OTP (Ignored)" to "Your OTP verification code for PHP 50.00 login is 839201."
                    )
                    samples.forEach { (label, text) ->
                        FilterChip(
                            selected = testSnippet == text,
                            onClick = { testSnippet = text },
                            label = { Text(label) },
                            modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                        )
                    }
                }

                if (evalResult != null) {
                    when (evalResult) {
                        is ParseEvaluationResult.Matched -> {
                            val purchase = evalResult.purchase
                            val suggestedCatId = categorizer.categorizeLocal(
                                merchant = purchase.merchant,
                                rawSnippet = purchase.rawSnippet,
                                userRules = merchantRules,
                                categories = categories
                            ) ?: CategoryCatalog.resolveFromList("OTHER", categories).id
                            val suggestedCatName = CategoryCatalog.resolveFromList(suggestedCatId, categories).displayName

                            CrispCard(
                                shape = RoundedCornerShape(16.dp),
                                containerColor = extraColors.positiveGreenContainer,
                                borderColor = extraColors.positiveGreen.copy(alpha = 0.3f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("diag_parser_result_matched")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = extraColors.positiveGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Recognized · ${evalResult.sourceLabel}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = extraColors.onPositiveGreenContainer
                                        )
                                    }
                                    Text(
                                        text = "${purchase.merchant} · ${CurrencyFormatter.formatCents(purchase.amountCents, currencyCode)}",
                                        style = TabularAmountStyle.copy(
                                            fontSize = 15.sp,
                                            color = extraColors.onPositiveGreenContainer
                                        )
                                    )
                                    Text(
                                        text = "Source: ${purchase.paymentSource.displayName} · Category: $suggestedCatName (dry run — not saved)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = extraColors.onPositiveGreenContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                        is ParseEvaluationResult.Ignored -> {
                            CrispCard(
                                shape = RoundedCornerShape(16.dp),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("diag_parser_result_ignored")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Ignored",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = evalResult.reason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = extraColors.hairlineBorder)

            // Recent Capture Log (Local & Privacy-Safe)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RECENT CAPTURE LOG (${snapshot.recentLogs.size})",
                    style = MonoCodeStyle.copy(fontSize = 10.5.sp, letterSpacing = 0.85.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (snapshot.recentLogs.isNotEmpty()) {
                    TextButton(
                        onClick = onClearLogs,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CleaningServices,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("Clear")
                    }
                }
            }

            if (snapshot.recentLogs.isEmpty()) {
                CrispCard(
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Troubleshoot,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "No recent capture events yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    snapshot.recentLogs.take(12).forEach { entry ->
                        DiagnosticLogRow(
                            entry = entry,
                            currencyCode = currencyCode,
                            privacyMasked = isPrivacyMasked
                        )
                    }
                }
            }

            // Handy jump straight to app info
            TextButton(
                onClick = { CaptureHealthStore.openAppInfoSettings(context) },
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.size(6.dp))
                Text("Open Android App Info")
            }
        }
    }
}

@Composable
private fun DiagnosticMetricTile(
    label: String,
    value: String,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalLedgerExtraColors.current
    CrispCard(
        shape = RoundedCornerShape(16.dp),
        containerColor = if (highlight) extraColors.cobaltContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (highlight) extraColors.onCobaltContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = TabularAmountStyle.copy(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (highlight) extraColors.onCobaltContainer else MaterialTheme.colorScheme.onSurface
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DiagnosticLogRow(
    entry: DiagnosticEntry,
    currencyCode: String,
    privacyMasked: Boolean
) {
    val extraColors = LocalLedgerExtraColors.current
    val badgeColor = when (entry.status) {
        CaptureDiagnosticStatus.SAVED -> extraColors.positiveGreen
        CaptureDiagnosticStatus.QUEUED -> extraColors.cobaltAccent
        CaptureDiagnosticStatus.ERROR -> extraColors.expenseCoral
        CaptureDiagnosticStatus.DUPLICATE,
        CaptureDiagnosticStatus.IGNORED -> MaterialTheme.colorScheme.onSurfaceVariant
        CaptureDiagnosticStatus.TEST -> MaterialTheme.colorScheme.primary
    }

    CrispCard(
        shape = RoundedCornerShape(14.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = entry.status.label.uppercase(),
                        style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = badgeColor
                    )
                    if (entry.sourceLabel.isNotBlank()) {
                        Text(
                            text = "· ${entry.sourceLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                val primaryText = when {
                    entry.merchant != null && privacyMasked -> "Hidden merchant"
                    entry.merchant != null -> entry.merchant
                    else -> entry.summary
                }
                Text(
                    text = primaryText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!entry.reason.isNullOrBlank()) {
                    Text(
                        text = entry.reason,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (entry.amountCents != null) {
                    Text(
                        text = maskedAmount(
                            privacyMasked,
                            CurrencyFormatter.formatCents(entry.amountCents, currencyCode)
                        ),
                        style = TabularAmountStyle.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
                Text(
                    text = formatRelativeTimestamp(entry.timestampMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OemBatteryGuideSheet(
    isBatteryUnrestricted: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val extraColors = LocalLedgerExtraColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedBrand by remember { mutableStateOf(detectOemBrand(Build.MANUFACTURER)) }
    val steps = remember(selectedBrand) { oemSleepSteps(selectedBrand) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("oem_battery_guide_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Keep Auto-Capture Awake",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isBatteryUnrestricted) {
                        "Android battery optimization is already Unrestricted. Check your phone brand's sleep list below too."
                    } else {
                        "Some phones pause notification listeners after a few idle days. Follow these quick steps for your device."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OemBrand.entries.forEach { brand ->
                    FilterChip(
                        selected = selectedBrand == brand,
                        onClick = { selectedBrand = brand },
                        label = { Text(brand.label) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 44.dp)
                            .testTag("oem_tab_${brand.name.lowercase()}")
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                steps.forEachIndexed { idx, (stepTitle, stepBody) ->
                    CrispCard(
                        shape = RoundedCornerShape(16.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = stepTitle,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stepBody,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = extraColors.hairlineBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = { CaptureHealthStore.openBatterySettings(context) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("oem_open_battery_settings_button")
                ) {
                    Text("Battery Settings")
                }
                OutlinedButton(
                    onClick = { CaptureHealthStore.openAppInfoSettings(context) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("oem_open_app_info_button")
                ) {
                    Text("App Info")
                }
            }
        }
    }
}

private fun formatRelativeTimestamp(millis: Long): String {
    if (millis <= 0L) return "Not yet"
    val now = System.currentTimeMillis()
    if ((now - millis) in 0L..59_999L) return "Just now"
    return DateUtils.getRelativeTimeSpanString(
        millis,
        now,
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE
    ).toString()
}
