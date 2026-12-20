package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CurrencyFormatter
import com.example.core.LedgerAnalytics
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryDisplayInfo
import com.example.data.model.PaymentSource
import com.example.data.model.SpendingTransaction
import com.example.data.model.Trip
import com.example.data.model.TripSummary
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.CrispCard
import com.example.ui.components.LedgerTransactionRow
import com.example.ui.components.SplitCurrencyText
import com.example.ui.components.icon
import com.example.ui.components.maskedAmount
import com.example.ui.components.rememberLedgerHaptics
import com.example.ui.theme.LocalLedgerExtraColors
import com.example.ui.theme.LocalPrivacyMask
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.TabularAmountStyle
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TripDetailSheet(
    summary: TripSummary,
    allTransactions: List<SpendingTransaction>,
    allTrips: List<Trip>,
    homeCurrencyCode: String,
    categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories(),
    onSetActive: (Boolean) -> Unit,
    onEditTrip: () -> Unit,
    onDeleteTrip: () -> Unit,
    onLogExpense: () -> Unit,
    onTransactionClick: (SpendingTransaction) -> Unit,
    onConfirmTransaction: (SpendingTransaction) -> Unit,
    onSwipeDeleteTransaction: ((SpendingTransaction) -> Unit)? = null,
    onBulkAssign: (selectedIds: List<String>, assignToTrip: Boolean) -> Unit,
    onExportCsv: (TripSummary) -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extraColors = LocalLedgerExtraColors.current
    val isPrivacyMasked = LocalPrivacyMask.current
    val haptics = rememberLedgerHaptics()
    val trip = summary.trip
    val tripCurrency = trip.currencyCode
    val isForeign = !tripCurrency.equals(homeCurrencyCode, ignoreCase = true)
    val hasBudget = trip.budgetCents > 0L
    val budgetRatio = if (hasBudget) {
        (summary.totalSpentCents.toFloat() / trip.budgetCents.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val isOver = hasBudget && summary.totalSpentCents > trip.budgetCents

    var selectedCatIdx by remember { mutableStateOf<Int?>(null) }
    var showBulkAssignDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete \"${trip.name}\"?") },
            text = {
                Text("This removes the trip container only. Your transactions stay safe and return to your regular monthly ledger.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteTrip()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("confirm_delete_trip_button")
                ) {
                    Text("Delete Trip")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showBulkAssignDialog) {
        BulkAssignTransactionsDialog(
            trip = trip,
            allTransactions = allTransactions,
            allTrips = allTrips,
            categories = categories,
            homeCurrencyCode = homeCurrencyCode,
            onAssign = { ids ->
                haptics.confirm()
                onBulkAssign(ids, true)
                showBulkAssignDialog = false
            },
            onDetach = { ids ->
                haptics.tick()
                onBulkAssign(ids, false)
                showBulkAssignDialog = false
            },
            onDismiss = { showBulkAssignDialog = false }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "trip_detail_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = trip.name,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${LedgerAnalytics.formatTripDateRange(trip.startDateMillis, trip.endDateMillis)} · $tripCurrency",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onExportCsv(summary)
                            },
                            modifier = Modifier.testTag("trip_detail_export_csv_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Export trip CSV",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = onEditTrip,
                            modifier = Modifier.testTag("trip_detail_edit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit trip",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("trip_detail_delete_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete trip",
                                tint = extraColors.expenseCoral
                            )
                        }
                    }
                }
            }

            item(key = "trip_detail_hero") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = extraColors.heroCardBg,
                    border = BorderStroke(0.8.dp, extraColors.heroCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Trip Spending",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extraColors.heroCardMuted
                                )
                                SplitCurrencyText(
                                    amountCents = summary.totalSpentCents,
                                    currencyCode = tripCurrency,
                                    style = TabularAmountStyle.copy(fontSize = 30.sp),
                                    color = extraColors.heroCardInk
                                )
                                if (isForeign) {
                                    Text(
                                        text = "≈ ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(summary.homeEquivalentSpentCents, homeCurrencyCode))} (1 $tripCurrency = ${trip.exchangeRateToHome} $homeCurrencyCode)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extraColors.heroCardMuted
                                    )
                                }
                            }

                            Surface(
                                onClick = {
                                    haptics.tick()
                                    onSetActive(!summary.isActive)
                                },
                                shape = RoundedCornerShape(50),
                                color = if (summary.isActive) extraColors.positiveGreen else extraColors.heroCardChipBg,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 40.dp)
                                    .testTag("trip_detail_active_toggle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (summary.isActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = if (summary.isActive) Color.White else extraColors.heroCardInk,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (summary.isActive) "Auto-Tag On" else "Set Active",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (summary.isActive) Color.White else extraColors.heroCardInk
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extraColors.heroCardChipBg,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Text(
                                        text = "Daily burn rate",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extraColors.heroCardMuted
                                    )
                                    Text(
                                        text = "${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(summary.dailyBurnCents, tripCurrency))}/day",
                                        style = TabularAmountStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                        color = extraColors.heroCardInk
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = extraColors.heroCardChipBg,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                    Text(
                                        text = "Trip window",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extraColors.heroCardMuted
                                    )
                                    val daysText = buildString {
                                        append("${summary.daysElapsed}d elapsed")
                                        summary.plannedDays?.let { append(" / ${it}d") }
                                    }
                                    Text(
                                        text = daysText,
                                        style = TabularAmountStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
                                        color = extraColors.heroCardInk
                                    )
                                }
                            }
                        }

                        if (hasBudget) {
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                LinearProgressIndicator(
                                    progress = { budgetRatio },
                                    color = if (isOver) extraColors.expenseCoral else extraColors.positiveGreen,
                                    trackColor = extraColors.heroCardTrack,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${(budgetRatio * 100f).roundToInt()}% of ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(trip.budgetCents, tripCurrency))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = extraColors.heroCardMuted
                                    )
                                    val diff = trip.budgetCents - summary.totalSpentCents
                                    Text(
                                        text = if (diff >= 0L) {
                                            "${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(diff, tripCurrency))} remaining"
                                        } else {
                                            "${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(-diff, tripCurrency))} over cap"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (diff >= 0L) Color(0xFF86EFAC) else Color(0xFFFCA5A5)
                                    )
                                }
                            }
                        }

                        if (trip.note.isNotBlank()) {
                            Text(
                                text = trip.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = extraColors.heroCardMuted
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = onLogExpense,
                                shape = RoundedCornerShape(50),
                                color = Color.White,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("trip_detail_log_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = Color(0xFF181C20),
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text(
                                        text = "Add Expense",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFF181C20)
                                    )
                                }
                            }

                            Surface(
                                onClick = { showBulkAssignDialog = true },
                                shape = RoundedCornerShape(50),
                                color = extraColors.heroCardChipBg,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("trip_detail_bulk_assign_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = extraColors.heroCardInk,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text(
                                        text = "Bulk Assign",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = extraColors.heroCardInk
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (summary.categoryBreakdown.isNotEmpty()) {
                item(key = "trip_category_breakdown") {
                    CrispCard(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Categories on this Trip",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            CategoryDonutChart(
                                items = summary.categoryBreakdown,
                                totalSpentCents = summary.totalSpentCents,
                                currencyCode = tripCurrency,
                                budgetCapCents = trip.budgetCents.takeIf { it > 0L },
                                selectedCategoryIndex = selectedCatIdx,
                                onSelectCategoryIndex = { selectedCatIdx = it }
                            )
                            summary.categoryBreakdown.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedCatIdx = if (selectedCatIdx == idx) null else idx
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = item.categoryInfo.icon(),
                                            contentDescription = null,
                                            tint = item.categoryInfo.color,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Column {
                                            Text(
                                                text = item.categoryInfo.displayName,
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${(item.shareFraction * 100f).roundToInt()}% · ${item.transactionCount} items",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    SplitCurrencyText(
                                        amountCents = item.spentCents,
                                        currencyCode = tripCurrency,
                                        style = TabularAmountStyle.copy(fontSize = 15.sp),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (summary.paymentSources.isNotEmpty()) {
                item(key = "trip_payment_channels") {
                    CrispCard(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Payment Channels Used",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            summary.paymentSources.forEach { src ->
                                val isEWallet = src.source == PaymentSource.E_WALLET
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = src.source.icon(),
                                            contentDescription = src.source.displayName,
                                            tint = if (isEWallet) extraColors.eWalletTint else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "${src.source.displayName} (${(src.shareFraction * 100f).roundToInt()}%)",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    SplitCurrencyText(
                                        amountCents = src.totalCents,
                                        currencyCode = tripCurrency,
                                        style = TabularAmountStyle.copy(fontSize = 15.sp),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "trip_tx_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TRIP TRANSACTIONS (${summary.transactions.size})",
                        style = MonoCodeStyle.copy(fontSize = 11.sp, letterSpacing = 0.7.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    TextButton(onClick = { showBulkAssignDialog = true }) {
                        Text("Attach / Detach")
                    }
                }
            }

            if (summary.transactions.isEmpty()) {
                item(key = "trip_empty_tx") {
                    CrispCard(
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FlightTakeoff,
                                contentDescription = null,
                                tint = extraColors.cobaltAccent,
                                modifier = Modifier.size(26.dp)
                            )
                            Text(
                                text = "No expenses tagged to ${trip.name} yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Log a new spend or use Bulk Assign to pull in existing travel receipts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                item(key = "trip_tx_list_card") {
                    CrispCard(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                    ) {
                        summary.transactions.forEachIndexed { idx, tx ->
                            LedgerTransactionRow(
                                transaction = tx,
                                currencyCode = tripCurrency,
                                categoryInfo = CategoryCatalog.resolveFromList(tx.category, categories),
                                onClick = { onTransactionClick(tx) },
                                onSwipeConfirm = { confirmed ->
                                    haptics.confirm()
                                    onConfirmTransaction(confirmed)
                                },
                                onSwipeDelete = onSwipeDeleteTransaction?.let { deleter ->
                                    { deleted ->
                                        haptics.tick()
                                        deleter(deleted)
                                    }
                                },
                                showBottomDivider = idx < summary.transactions.lastIndex
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BulkAssignTransactionsDialog(
    trip: Trip,
    allTransactions: List<SpendingTransaction>,
    allTrips: List<Trip>,
    categories: List<CategoryDisplayInfo>,
    homeCurrencyCode: String,
    onAssign: (List<String>) -> Unit,
    onDetach: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val tripNamesById = remember(allTrips) { allTrips.associate { it.id to it.name } }
    val tripCurrenciesById = remember(allTrips) { allTrips.associate { it.id to it.currencyCode } }
    val selectedIds = remember { mutableStateListOf<String>() }
    var search by remember { mutableStateOf("") }
    var filterByTripDates by remember(trip) { mutableStateOf(trip.startDateMillis > 0L) }

    val filtered = remember(allTransactions, search, filterByTripDates, trip, categories) {
        val q = search.trim().lowercase(Locale.US)
        val startBound = LedgerAnalytics.normalizeDayStart(trip.startDateMillis)
        val endBound = if (trip.endDateMillis > 0L) {
            LedgerAnalytics.normalizeDayEnd(trip.endDateMillis)
        } else {
            Long.MAX_VALUE
        }
        allTransactions.filter { tx ->
            val inDates = !filterByTripDates || tx.occurredAtMillis in startBound..endBound
            val catName = CategoryCatalog.resolveFromList(tx.category, categories).displayName.lowercase(Locale.US)
            val matchesQuery = q.isEmpty() ||
                tx.merchant.lowercase(Locale.US).contains(q) ||
                catName.contains(q)
            inDates && matchesQuery
        }
    }

    val selectedTx = allTransactions.filter { it.id in selectedIds }
    val assignableIds = selectedTx.filter { it.tripId != trip.id }.map { it.id }
    val detachableIds = selectedTx.filter { it.tripId == trip.id }.map { it.id }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Manage ${trip.name} Expenses") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search merchant...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (search.isNotEmpty()) {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = filterByTripDates,
                        onClick = { filterByTripDates = true },
                        label = { Text("Trip dates") }
                    )
                    FilterChip(
                        selected = !filterByTripDates,
                        onClick = { filterByTripDates = false },
                        label = { Text("All dates") }
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                ) {
                    if (filtered.isEmpty()) {
                        item {
                            Text(
                                text = "No transactions in this range.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 16.dp)
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { tx ->
                            val isChecked = tx.id in selectedIds
                            val txCurrency = tx.tripId?.let { tripCurrenciesById[it] } ?: homeCurrencyCode
                            val statusTag = when (tx.tripId) {
                                trip.id -> "In this trip"
                                null, "" -> "Monthly"
                                else -> tripNamesById[tx.tripId] ?: "Other trip"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isChecked) selectedIds.remove(tx.id) else selectedIds.add(tx.id)
                                    }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (!isChecked) selectedIds.add(tx.id)
                                        } else {
                                            selectedIds.remove(tx.id)
                                        }
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tx.merchant,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${LedgerAnalytics.formatShortDate(tx.occurredAtMillis)} · $statusTag",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = maskedAmount(
                                        LocalPrivacyMask.current,
                                        CurrencyFormatter.formatCompactCents(tx.amountCents, txCurrency)
                                    ),
                                    style = TabularAmountStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                )
                            }
                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (detachableIds.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onDetach(detachableIds) },
                        modifier = Modifier.testTag("bulk_detach_button")
                    ) {
                        Text("Detach (${detachableIds.size})")
                    }
                }
                Button(
                    onClick = { onAssign(assignableIds) },
                    enabled = assignableIds.isNotEmpty(),
                    modifier = Modifier.testTag("bulk_assign_confirm_button")
                ) {
                    Text("Assign (${assignableIds.size})")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
