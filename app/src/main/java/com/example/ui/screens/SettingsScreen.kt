package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.core.CurrencyFormatter
import com.example.data.model.AccentThemePalette
import com.example.data.model.CategoryCatalog
import com.example.data.model.SpendingCategory
import com.example.data.model.ThemeModePreference
import androidx.compose.runtime.rememberCoroutineScope
import com.example.notifications.CaptureDiagnosticStatus
import com.example.notifications.CaptureHealthStore
import com.example.notifications.DiagnosticEntry
import com.example.notifications.SpendingAlertNotifier
import com.example.notifications.TransactionNotificationListenerService
import com.example.ui.components.CaptureDiagnosticsSheet
import com.example.ui.components.CaptureHealthStatusPill
import com.example.ui.components.CrispCard
import com.example.ui.components.EntranceStagger
import com.example.ui.components.OemBatteryGuideSheet
import com.example.ui.components.rememberCaptureHealthSnapshot
import com.example.ui.components.rememberLedgerHaptics
import com.example.ui.theme.LocalLedgerExtraColors
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.spec
import com.example.ui.viewmodel.DashboardSnapshot
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: UiState<DashboardSnapshot>,
    themeMode: ThemeModePreference,
    onSetThemeMode: (ThemeModePreference) -> Unit,
    accentPalette: AccentThemePalette,
    onSetAccentPalette: (AccentThemePalette) -> Unit,
    privacyMasked: Boolean,
    onSetPrivacyMask: (Boolean) -> Unit,
    onSaveFinanceSettings: (incomeCents: Long, budgetCents: Long, currency: String, githubRepo: String) -> Unit,
    onSaveMerchantRule: (keyword: String, categoryId: String) -> Unit,
    onDeleteMerchantRule: (String) -> Unit,
    onCheckGitHubUpdate: (repo: String) -> Unit,
    onRestoreLegacyRecords: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extraColors = LocalLedgerExtraColors.current
    val haptics = rememberLedgerHaptics()
    val currentUser = Firebase.auth.currentUser
    val captureHealth = rememberCaptureHealthSnapshot()
    val healthStore = remember(context) { CaptureHealthStore.getInstance(context) }

    val listenerEnabled = captureHealth.isAccessEnabled
    val postNotifGranted = captureHealth.postNotifGranted

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) onShowMessage("Confirmation popups enabled.")
        }
    )

    val snapshot = (state as? UiState.Success)?.data
    val settings = snapshot?.settings
    val categories = snapshot?.categories ?: CategoryCatalog.defaultCategories()

    var incomeInput by remember(settings) {
        mutableStateOf(
            settings?.let { String.format(java.util.Locale.US, "%.0f", it.monthlyIncomeCents / 100.0) } ?: "4000"
        )
    }
    var budgetInput by remember(settings) {
        mutableStateOf(
            settings?.let { String.format(java.util.Locale.US, "%.0f", it.monthlyBudgetCents / 100.0) } ?: "2400"
        )
    }
    var selectedCurrency by remember(settings) {
        mutableStateOf(settings?.currencyCode ?: "PHP")
    }
    var githubRepoInput by remember(settings) {
        mutableStateOf(settings?.githubRepo.orEmpty())
    }

    var showAddRuleDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var showCaptureDiagnosticsSheet by remember { mutableStateOf(false) }
    var showBatteryGuideSheet by remember { mutableStateOf(false) }

    if (showAddRuleDialog) {
        var keyword by remember { mutableStateOf("") }
        var ruleCategoryId by remember { mutableStateOf(SpendingCategory.FOOD.name) }
        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("Add Store Rule") },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = keyword,
                        onValueChange = { keyword = it.take(100) },
                        label = { Text("Store keyword") },
                        placeholder = { Text("e.g. Uncle John, DataBlitz") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = ruleCategoryId == cat.id,
                                onClick = { ruleCategoryId = cat.id },
                                label = { Text(cat.shortLabel) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (keyword.isNotBlank()) {
                            haptics.confirm()
                            onSaveMerchantRule(keyword, ruleCategoryId)
                            showAddRuleDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDiagnosticsDialog) {
        AlertDialog(
            onDismissRequest = { showDiagnosticsDialog = false },
            title = { Text("Updates & Recovery") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Installed version: v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = githubRepoInput,
                        onValueChange = { githubRepoInput = it.take(120) },
                        label = { Text("GitHub repository (owner/repo)") },
                        placeholder = { Text("e.g. gianrufin/SageLedger") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("github_repo_input")
                    )
                    OutlinedButton(
                        onClick = {
                            val inc = ((incomeInput.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong().coerceAtLeast(0L)
                            val bud = ((budgetInput.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong().coerceAtLeast(0L)
                            onSaveFinanceSettings(inc, bud, selectedCurrency, githubRepoInput)
                            onCheckGitHubUpdate(githubRepoInput)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("check_github_updates_button")
                    ) {
                        Text("Save & check updates")
                    }
                    HorizontalDivider(color = extraColors.hairlineBorder)
                    Text(
                        text = "Missing entries from an earlier app build? Pull previous records into your current ledger.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = {
                            onRestoreLegacyRecords()
                            showDiagnosticsDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_legacy_records_button")
                    ) {
                        Text("Restore previous records")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiagnosticsDialog = false }) {
                    Text("Close")
                }
            },
            modifier = Modifier.testTag("version_diagnostics_dialog")
        )
    }

    if (showCaptureDiagnosticsSheet) {
        CaptureDiagnosticsSheet(
            snapshot = captureHealth,
            currencyCode = selectedCurrency,
            merchantRules = snapshot?.merchantRules.orEmpty(),
            categories = categories,
            onReconnect = {
                TransactionNotificationListenerService.requestRebindIfNeeded(context, force = true)
                onShowMessage("Reconnecting auto-capture listener...")
            },
            onScanActive = {
                scope.launch {
                    val result = TransactionNotificationListenerService.scanActiveNotificationsNow(context)
                    onShowMessage(
                        when {
                            !result.listenerConnected -> "Listener paused — reconnecting now."
                            result.savedCount > 0 -> "Found ${result.savedCount} missed purchase${if (result.savedCount == 1) "" else "s"}!"
                            result.queuedCount > 0 -> "Queued ${result.queuedCount} alert${if (result.queuedCount == 1) "" else "s"} for sync."
                            result.duplicateCount > 0 -> "All active payment alerts are already logged."
                            else -> "No unread payment alerts found."
                        }
                    )
                }
            },
            onRetryQueue = {
                scope.launch {
                    val count = TransactionNotificationListenerService.flushPendingQueue(context)
                    onShowMessage(
                        if (count > 0) "Synced $count queued alert${if (count == 1) "" else "s"}!"
                        else "No queued alerts could be synced right now."
                    )
                }
            },
            onSendTestAlert = {
                val sent = SpendingAlertNotifier.showTestPurchaseAlert(context, selectedCurrency)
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
                    else "Allow confirmation popups first."
                )
            },
            onClearLogs = {
                scope.launch {
                    healthStore.clearDiagnostics()
                    onShowMessage("Capture log cleared.")
                }
            },
            onOpenBatteryGuide = {
                showCaptureDiagnosticsSheet = false
                showBatteryGuideSheet = true
            },
            onOpenListenerSettings = {
                CaptureHealthStore.openNotificationListenerSettings(context)
            },
            onDismiss = { showCaptureDiagnosticsSheet = false }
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
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .statusBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "settings_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = currentUser?.email ?: currentUser?.displayName ?: "Preferences & sync",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            val initial = (currentUser?.displayName ?: currentUser?.email ?: "S")
                                .firstOrNull()?.uppercaseChar()?.toString() ?: "S"
                            Text(
                                text = initial,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }

            // 1. Appearance: Mode chips + 5-palette Theme Color selector + Privacy Mask toggle
            item(key = "appearance_card") {
                SectionCard(title = "Appearance & Privacy") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Theme mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.9.dp, extraColors.hairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ThemeModePreference.entries.forEach { mode ->
                                    val selected = themeMode == mode
                                    Surface(
                                        onClick = {
                                            haptics.tick()
                                            onSetThemeMode(mode)
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("theme_mode_${mode.name.lowercase()}")
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 9.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = mode.label,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = extraColors.hairlineBorder)

                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Accent color",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = accentPalette.displayName,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AccentThemePalette.entries.forEach { palette ->
                                val spec = palette.spec()
                                val swatchColor = if (extraColors.isDark) spec.darkPrimary else spec.lightPrimary
                                val isSelected = accentPalette == palette
                                Surface(
                                    onClick = {
                                        haptics.tick()
                                        onSetAccentPalette(palette)
                                    },
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    border = if (isSelected) {
                                        BorderStroke(2.2.dp, swatchColor)
                                    } else {
                                        BorderStroke(1.dp, extraColors.hairlineBorder)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("accent_palette_${palette.name.lowercase()}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = swatchColor,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            if (isSelected) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = "${palette.displayName} selected",
                                                        tint = if (extraColors.isDark) spec.darkOnPrimary else spec.lightOnPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = extraColors.hairlineBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (privacyMasked) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Hide balances",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Mask monetary totals across all screens",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = privacyMasked,
                            onCheckedChange = { enabled ->
                                haptics.tick()
                                onSetPrivacyMask(enabled)
                            },
                            modifier = Modifier.testTag("settings_privacy_mask_switch")
                        )
                    }
                }
            }

            // 2. Budget & Currency
            item(key = "budget_income_card") {
                SectionCard(title = "Budget & Currency") {
                    OutlinedTextField(
                        value = incomeInput,
                        onValueChange = { incomeInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Monthly income ($selectedCurrency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = budgetInput,
                        onValueChange = { budgetInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("Monthly spending budget ($selectedCurrency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Home currency",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CurrencyFormatter.supportedCurrencies.forEach { code ->
                            FilterChip(
                                selected = selectedCurrency == code,
                                onClick = { selectedCurrency = code },
                                label = { Text("$code (${CurrencyFormatter.symbolFor(code)})") }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            haptics.confirm()
                            val inc = ((incomeInput.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong().coerceAtLeast(0L)
                            val bud = ((budgetInput.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong().coerceAtLeast(0L)
                            onSaveFinanceSettings(inc, bud, selectedCurrency, githubRepoInput)
                        },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_finance_settings_button")
                    ) {
                        Text("Save budget preferences")
                    }
                }
            }

            // 3. Store Rules & Automatic Purchase Capture (merged cleanly)
            item(key = "rules_capture_card") {
                SectionCard(title = "Store Rules & Auto-Capture") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Capture Status",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when {
                                    !listenerEnabled -> "Permission off — tap Manage to enable"
                                    !captureHealth.isBound -> "Permission on, but paused by phone"
                                    !captureHealth.isBatteryUnrestricted -> "Live — battery optimization may sleep it"
                                    else -> "Listening for GCash, Maya, bank & SMS alerts"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        CaptureHealthStatusPill(
                            snapshot = captureHealth,
                            onClick = { showCaptureDiagnosticsSheet = true }
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = { CaptureHealthStore.openNotificationListenerSettings(context) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(if (listenerEnabled) "Listener Access" else "Enable Access")
                        }
                        OutlinedButton(
                            onClick = { showCaptureDiagnosticsSheet = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("settings_open_diagnostics_button")
                        ) {
                            Text("Diagnostics & Test")
                        }
                        OutlinedButton(
                            onClick = { showBatteryGuideSheet = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("settings_open_battery_guide_button")
                        ) {
                            Text("Battery & Sleep Guide")
                        }
                    }

                    if (!postNotifGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Confirmation Popups",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Required for Confirm, Quick Edit & Delete buttons",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Text("Grant")
                            }
                        }
                    }

                    if (snapshot != null) {
                        HorizontalDivider(color = extraColors.hairlineBorder)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Custom store rules",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(onClick = { showAddRuleDialog = true }) {
                                Text("+ Add rule")
                            }
                        }

                        if (snapshot.merchantRules.isEmpty()) {
                            Text(
                                text = "No custom store overrides yet. Common chains and stores match automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            snapshot.merchantRules.forEach { rule ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val resolvedCat = CategoryCatalog.resolveFromList(rule.category, categories)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rule.merchantKeyword,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = resolvedCat.displayName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeleteMerchantRule(rule.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete store rule",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Google Account
            item(key = "account_card") {
                SectionCard(title = "Google Account") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Signed in",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = currentUser?.email ?: "Synced to your private cloud ledger",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Text("Sign out")
                        }
                    }
                }
            }

            // Quiet Version & Diagnostics footer row
            item(key = "version_footer") {
                CrispCard(
                    onClick = { showDiagnosticsDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("version_diagnostics_footer")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "SageLedger v${BuildConfig.VERSION_NAME} · Updates & Restore",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open updates and recovery",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            item(key = "settings_bottom_spacer") {
                Spacer(modifier = Modifier.height(132.dp))
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    EntranceStagger {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = title.uppercase(java.util.Locale.getDefault()),
                style = MonoCodeStyle.copy(fontSize = 10.5.sp, letterSpacing = 0.85.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            CrispCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    content()
                }
            }
        }
    }
}
