package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CurrencyFormatter
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryDisplayInfo
import com.example.data.model.SpendingTransaction
import com.example.data.model.ThemeModePreference
import com.example.notifications.CaptureBannerIssue
import com.example.notifications.CaptureHealthEvaluator
import com.example.notifications.CaptureHealthSnapshot
import com.example.ui.theme.BentoEyebrowStyle
import com.example.ui.theme.LocalLedgerExtraColors
import com.example.ui.theme.LocalPrivacyMask
import com.example.ui.theme.TabularAmountStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountProfileSheet(
    userName: String,
    userEmail: String,
    userInitial: String,
    currencyCode: String,
    monthlyBudgetCents: Long,
    monthlyIncomeCents: Long,
    themeMode: ThemeModePreference,
    onSetThemeMode: (ThemeModePreference) -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extraColors = LocalLedgerExtraColors.current
    val isPrivacyMasked = LocalPrivacyMask.current
    val haptics = rememberLedgerHaptics()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .testTag("account_profile_sheet"),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = userInitial,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = userName.ifBlank { "SageLedger Account" },
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (userEmail.isNotBlank()) {
                        Text(
                            text = userEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Bento Budget Snapshot
            CrispCard(
                shape = RoundedCornerShape(22.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                accentGlowColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "MONTHLY INCOME",
                            style = BentoEyebrowStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = maskedAmount(
                                isPrivacyMasked,
                                CurrencyFormatter.formatCents(monthlyIncomeCents, currencyCode)
                            ),
                            style = TabularAmountStyle.copy(fontSize = 18.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "MONTHLY LIMIT",
                            style = BentoEyebrowStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = maskedAmount(
                                isPrivacyMasked,
                                CurrencyFormatter.formatCents(monthlyBudgetCents, currencyCode)
                            ),
                            style = TabularAmountStyle.copy(fontSize = 18.sp),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Quick Theme Mode Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "APPEARANCE",
                    style = BentoEyebrowStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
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

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CrispCard(
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                    shape = RoundedCornerShape(20.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Budget, Store Rules & Updates",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onSignOut()
                    },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, extraColors.expenseCoral.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = extraColors.expenseCoral),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("account_sheet_sign_out")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(
                        text = "Sign out of Google",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlertsInboxSheet(
    pendingAlerts: List<SpendingTransaction>,
    currencyCode: String,
    categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories(),
    captureHealth: CaptureHealthSnapshot,
    onRequestPostNotif: () -> Unit,
    onOpenListenerSettings: () -> Unit,
    onReconnect: () -> Unit = {},
    onScanActive: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onConfirmAlert: (SpendingTransaction) -> Unit,
    onConfirmAll: (List<SpendingTransaction>) -> Unit = {},
    onDeleteAlert: ((SpendingTransaction) -> Unit)? = null,
    onEditAlert: (SpendingTransaction) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extraColors = LocalLedgerExtraColors.current
    val haptics = rememberLedgerHaptics()
    val primaryIssue = CaptureHealthEvaluator.primaryIssue(captureHealth)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .testTag("alerts_inbox_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Alerts Inbox",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (pendingAlerts.isEmpty()) {
                            "Auto-capture feed & pending confirmations"
                        } else {
                            "${pendingAlerts.size} awaiting your confirmation"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                CaptureHealthStatusPill(
                    snapshot = captureHealth,
                    onClick = {
                        onDismiss()
                        onOpenDiagnostics()
                    }
                )
            }

            // Streamlined Capture Health & Catch-Up Card
            CrispCard(
                shape = RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (captureHealth.isAccessEnabled) {
                                Icons.Rounded.NotificationsActive
                            } else {
                                Icons.Rounded.NotificationsOff
                            },
                            contentDescription = null,
                            tint = when (primaryIssue) {
                                CaptureBannerIssue.NONE -> extraColors.positiveGreen
                                CaptureBannerIssue.LISTENER_DISCONNECTED,
                                CaptureBannerIssue.BATTERY_RESTRICTED -> Color(0xFFD97706)
                                CaptureBannerIssue.PENDING_QUEUE -> extraColors.cobaltAccent
                                else -> extraColors.expenseCoral
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Wallet, Bank & SMS Auto-Capture",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = when (primaryIssue) {
                                    CaptureBannerIssue.NONE -> "Listening for GCash, Maya, bank & card alerts"
                                    CaptureBannerIssue.ACCESS_OFF -> "Permission off — enable to capture purchases"
                                    CaptureBannerIssue.POST_NOTIF_OFF -> "Allow confirmation popups for quick actions"
                                    CaptureBannerIssue.LISTENER_DISCONNECTED -> "Listener paused by phone — tap Reconnect"
                                    CaptureBannerIssue.PENDING_QUEUE -> "${captureHealth.pendingQueueCount} alert(s) queued to sync"
                                    CaptureBannerIssue.BATTERY_RESTRICTED -> "Battery optimization may pause idle capture"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!captureHealth.isAccessEnabled) {
                            Button(
                                onClick = onOpenListenerSettings,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Enable Access")
                            }
                        } else if (!captureHealth.postNotifGranted) {
                            Button(
                                onClick = onRequestPostNotif,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Allow Popups")
                            }
                        } else if (!captureHealth.isBound) {
                            Button(
                                onClick = {
                                    haptics.confirm()
                                    onReconnect()
                                },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("alerts_reconnect_button")
                            ) {
                                Text("Reconnect")
                            }
                        } else {
                            OutlinedButton(
                                onClick = {
                                    haptics.tick()
                                    onScanActive()
                                },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("alerts_scan_active_button")
                            ) {
                                Text("Scan Active Alerts")
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenDiagnostics()
                            },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("alerts_open_diagnostics_button")
                        ) {
                            Text("Diagnostics")
                        }
                    }
                }
            }

            if (pendingAlerts.isEmpty()) {
                CrispCard(
                    shape = RoundedCornerShape(22.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = null,
                            tint = extraColors.positiveGreen,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "All alerts caught up",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Captured Google Pay, GCash/Maya E-Wallet, bank card, and SMS alerts appear here for 1-tap approval.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PENDING ALERTS",
                        style = BentoEyebrowStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            haptics.confirm()
                            onConfirmAll(pendingAlerts)
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = extraColors.positiveGreen,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("alerts_confirm_all_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = "Confirm All (${pendingAlerts.size})",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(pendingAlerts, key = { "inbox_${it.id}" }) { tx ->
                        val catInfo = CategoryCatalog.resolveFromList(tx.category, categories)
                        Column(
                            modifier = Modifier.animateItem(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SwipeableTransactionRowCard(
                                transaction = tx,
                                currencyCode = currencyCode,
                                categoryInfo = catInfo,
                                dismissOutOnConfirm = true,
                                onClick = {
                                    onDismiss()
                                    onEditAlert(tx)
                                },
                                onSwipeConfirm = { confirmed ->
                                    haptics.confirm()
                                    onConfirmAlert(confirmed)
                                },
                                onSwipeDelete = onDeleteAlert?.let { cb ->
                                    { deleted ->
                                        haptics.tick()
                                        cb(deleted)
                                    }
                                }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = {
                                        onDismiss()
                                        onEditAlert(tx)
                                    }
                                ) {
                                    Text("Edit category")
                                }
                                Surface(
                                    onClick = {
                                        haptics.confirm()
                                        onConfirmAlert(tx)
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = extraColors.positiveGreenContainer
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = extraColors.onPositiveGreenContainer,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Confirm",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = extraColors.onPositiveGreenContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
