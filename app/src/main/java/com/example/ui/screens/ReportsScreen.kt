package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.InsertChartOutlined
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.data.model.CategoryBreakdownItem
import com.example.data.model.ReportPeriod
import com.example.data.model.ReportTripFilter
import com.example.data.model.Trip
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.CrispCard
import com.example.ui.components.EntranceStagger
import com.example.ui.components.LedgerMotion
import com.example.ui.components.SpendingTrendBarChart
import com.example.ui.components.SplitCurrencyText
import com.example.ui.components.icon
import com.example.ui.components.maskedAmount
import com.example.ui.components.rememberLedgerHaptics
import com.example.ui.theme.LocalLedgerExtraColors
import com.example.ui.theme.LocalPrivacyMask
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.TabularAmountStyle
import com.example.ui.viewmodel.UiState
import kotlin.math.roundToInt

private enum class ReportChartStyle {
    DONUT,
    BAR
}

private enum class ReportSectionTab(val label: String) {
    EXPENSES("Expenses"),
    INSIGHTS("Channels & Top")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    state: UiState<com.example.data.model.PeriodReportData>,
    selectedPeriod: ReportPeriod,
    currencyCode: String,
    monthlyBudgetCents: Long = 0L,
    trips: List<Trip> = emptyList(),
    reportTripFilter: ReportTripFilter = ReportTripFilter.ExcludeTrips,
    onSelectTripFilter: (ReportTripFilter) -> Unit = {},
    onSelectPeriod: (ReportPeriod) -> Unit,
    onSelectCustomRange: (startMillis: Long, endMillis: Long) -> Unit,
    onExportCsv: (com.example.data.model.PeriodReportData) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val extraColors = LocalLedgerExtraColors.current
    val isPrivacyMasked = LocalPrivacyMask.current
    val haptics = rememberLedgerHaptics()
    var showDateRangeDialog by remember { mutableStateOf(false) }
    var chartStyle by remember { mutableStateOf(ReportChartStyle.DONUT) }
    var activeTab by remember { mutableStateOf(ReportSectionTab.EXPENSES) }
    var selectedCategoryIdx by remember { mutableStateOf<Int?>(null) }

    if (showDateRangeDialog) {
        val rangeState = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showDateRangeDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val s = rangeState.selectedStartDateMillis
                        val e = rangeState.selectedEndDateMillis ?: s
                        if (s != null && e != null) {
                            onSelectCustomRange(s, e)
                        }
                        showDateRangeDialog = false
                    }
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangeDialog = false }) { Text("Cancel") }
            }
        ) {
            DateRangePicker(
                state = rangeState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
            )
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 760.dp)
                .statusBarsPadding()
        ) {
            // Editorial top bar: "Report" + clean Export CSV & date range controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Report",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                val successReport = (state as? UiState.Success)?.data
                val periodTitle = successReport?.periodLabel ?: selectedPeriod.label
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (successReport != null) {
                        Surface(
                            onClick = {
                                haptics.tick()
                                onExportCsv(successReport)
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(0.9.dp, extraColors.hairlineBorder),
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("export_report_csv_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Export CSV",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    CrispCard(
                        onClick = { showDateRangeDialog = true },
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = "Choose period",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = periodTitle,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Bento segment switcher ("Expenses" vs "Channels & Top")
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extraColors.hairlineBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ReportSectionTab.entries.forEach { tab ->
                        val isSelected = activeTab == tab
                        Surface(
                            onClick = { activeTab = tab },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isSelected) {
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

            // Period filter pills (Day / Week / Month / Year / Period)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ReportPeriod.entries.forEach { period ->
                    val tag = "filter_${period.name.lowercase()}"
                    val selected = selectedPeriod == period
                    Surface(
                        onClick = {
                            selectedCategoryIdx = null
                            if (period == ReportPeriod.CUSTOM) {
                                showDateRangeDialog = true
                            } else {
                                onSelectPeriod(period)
                            }
                        },
                        shape = RoundedCornerShape(50),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = if (selected) null else BorderStroke(0.9.dp, extraColors.hairlineBorder),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .testTag(tag)
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = period.label,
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

            // Trip Scope filter strip (Monthly Only / Include Trips / Specific Trip)
            if (trips.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isExclude = reportTripFilter is ReportTripFilter.ExcludeTrips
                    val isIncludeAll = reportTripFilter is ReportTripFilter.IncludeAllTrips

                    FilterChip(
                        selected = isExclude,
                        onClick = {
                            selectedCategoryIdx = null
                            onSelectTripFilter(ReportTripFilter.ExcludeTrips)
                        },
                        label = { Text("Monthly Only") },
                        modifier = Modifier.testTag("report_trip_exclude")
                    )
                    FilterChip(
                        selected = isIncludeAll,
                        onClick = {
                            selectedCategoryIdx = null
                            onSelectTripFilter(ReportTripFilter.IncludeAllTrips)
                        },
                        label = { Text("Include All Trips") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.FlightTakeoff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("report_trip_include_all")
                    )
                    trips.forEach { trip ->
                        val isThisTrip = (reportTripFilter as? ReportTripFilter.SpecificTrip)?.tripId == trip.id
                        FilterChip(
                            selected = isThisTrip,
                            onClick = {
                                selectedCategoryIdx = null
                                onSelectTripFilter(ReportTripFilter.SpecificTrip(trip.id))
                            },
                            label = { Text("${trip.name} (${trip.currencyCode})") },
                            modifier = Modifier.testTag("report_trip_${trip.id}")
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(6.dp))
            }

            when (state) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                is UiState.Success -> {
                    val report = state.data
                    val displayCurrency = report.currencyCode.ifBlank { currencyCode }
                    val isMonthlyBaselineScope = selectedPeriod == ReportPeriod.MONTH &&
                        reportTripFilter is ReportTripFilter.ExcludeTrips
                    val nonZeroCategories = remember(report.categoryBreakdown) {
                        report.categoryBreakdown.filter { it.spentCents > 0L }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = 148.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (report.includesConvertedTrips) {
                            item(key = "converted_trips_notice") {
                                CrispCard(
                                    shape = RoundedCornerShape(14.dp),
                                    containerColor = extraColors.cobaltContainer,
                                    borderColor = extraColors.cobaltAccent.copy(alpha = 0.28f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Info,
                                            contentDescription = null,
                                            tint = extraColors.cobaltAccent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Includes travel expenses converted to $displayCurrency using each trip's exchange rate.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = extraColors.onCobaltContainer
                                        )
                                    }
                                }
                            }
                        }

                        if (activeTab == ReportSectionTab.EXPENSES) {
                            item(key = "expenses_chart_card") {
                                CrispCard(
                                    shape = RoundedCornerShape(24.dp),
                                    accentGlowColor = MaterialTheme.colorScheme.primary,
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
                                                    text = "Expenses Report",
                                                    style = MaterialTheme.typography.titleLarge,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${report.transactionCount} purchases • Avg ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCompactCents(report.averagePerTransactionCents, displayCurrency))}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }

                                            // Mockup-style Bar | Donut toggle pill
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = MaterialTheme.colorScheme.surfaceContainer
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(4.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                ) {
                                                    Surface(
                                                        onClick = { chartStyle = ReportChartStyle.BAR },
                                                        shape = CircleShape,
                                                        color = if (chartStyle == ReportChartStyle.BAR) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            Color.Transparent
                                                        },
                                                        modifier = Modifier.size(34.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.BarChart,
                                                                contentDescription = "Bar chart view",
                                                                tint = if (chartStyle == ReportChartStyle.BAR) {
                                                                    MaterialTheme.colorScheme.onPrimary
                                                                } else {
                                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                                },
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                    Surface(
                                                        onClick = { chartStyle = ReportChartStyle.DONUT },
                                                        shape = CircleShape,
                                                        color = if (chartStyle == ReportChartStyle.DONUT) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            Color.Transparent
                                                        },
                                                        modifier = Modifier.size(34.dp)
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.DonutLarge,
                                                                contentDescription = "Donut chart view",
                                                                tint = if (chartStyle == ReportChartStyle.DONUT) {
                                                                    MaterialTheme.colorScheme.onPrimary
                                                                } else {
                                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                                },
                                                                modifier = Modifier.size(18.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (report.totalSpentCents == 0L) {
                                            EmptyChartPlaceholder()
                                        } else {
                                            AnimatedContent(
                                                targetState = chartStyle,
                                                transitionSpec = {
                                                    fadeIn(LedgerMotion.StandardSpring) togetherWith fadeOut(LedgerMotion.StandardSpring)
                                                },
                                                label = "reportChartMode"
                                            ) { mode ->
                                                when (mode) {
                                                    ReportChartStyle.DONUT -> {
                                                        CategoryDonutChart(
                                                            items = nonZeroCategories,
                                                            totalSpentCents = report.totalSpentCents,
                                                            currencyCode = displayCurrency,
                                                            budgetCapCents = if (isMonthlyBaselineScope && monthlyBudgetCents > 0L) {
                                                                monthlyBudgetCents
                                                            } else {
                                                                null
                                                            },
                                                            selectedCategoryIndex = selectedCategoryIdx,
                                                            onSelectCategoryIndex = { selectedCategoryIdx = it }
                                                        )
                                                    }
                                                    ReportChartStyle.BAR -> {
                                                        SpendingTrendBarChart(
                                                            buckets = report.trendBuckets,
                                                            currencyCode = displayCurrency
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            item(key = "all_expenses_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "ALL CATEGORIES",
                                        style = MonoCodeStyle.copy(fontSize = 11.sp, letterSpacing = 0.7.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    SplitCurrencyText(
                                        amountCents = report.totalSpentCents,
                                        currencyCode = displayCurrency,
                                        style = TabularAmountStyle.copy(fontSize = 15.sp),
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }

                            if (report.categoryBreakdown.isEmpty()) {
                                item(key = "empty_categories") {
                                    CrispCard(
                                        shape = RoundedCornerShape(18.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Box(modifier = Modifier.padding(18.dp)) {
                                            EmptyChartPlaceholder()
                                        }
                                    }
                                }
                            } else {
                                item(key = "unified_categories_sheet") {
                                    EntranceStagger(index = 0) {
                                        CrispCard(
                                            shape = RoundedCornerShape(22.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(22.dp))
                                                .animateItem()
                                        ) {
                                            report.categoryBreakdown.forEachIndexed { idx, item ->
                                                val nonZeroIdx = nonZeroCategories.indexOfFirst { it.categoryId == item.categoryId }
                                                val isHighlighted = selectedCategoryIdx != null && nonZeroIdx == selectedCategoryIdx
                                                CategoryBreakdownRow(
                                                    item = item,
                                                    currencyCode = displayCurrency,
                                                    showBudgetRatio = isMonthlyBaselineScope,
                                                    highlighted = isHighlighted,
                                                    showDivider = idx < report.categoryBreakdown.lastIndex,
                                                    onClick = {
                                                        if (nonZeroIdx >= 0) {
                                                            selectedCategoryIdx =
                                                                if (selectedCategoryIdx == nonZeroIdx) null else nonZeroIdx
                                                        }
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            // Channels, Trend Summary & Top Merchants tab
                            item(key = "period_trend_card") {
                                CrispCard(
                                    shape = RoundedCornerShape(24.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "Spending Trend",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (report.totalSpentCents == 0L) {
                                            EmptyChartPlaceholder()
                                        } else {
                                            SpendingTrendBarChart(
                                                buckets = report.trendBuckets,
                                                currencyCode = displayCurrency
                                            )
                                        }
                                    }
                                }
                            }

                            if (report.paymentSources.isNotEmpty()) {
                                item(key = "payment_sources") {
                                    CrispCard(
                                        shape = RoundedCornerShape(24.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(18.dp),
                                            verticalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            Text(
                                                text = "By Payment Channel",
                                                style = MaterialTheme.typography.titleLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            report.paymentSources.forEach { srcItem ->
                                                val isEWallet = srcItem.source == com.example.data.model.PaymentSource.E_WALLET
                                                val badgeBg = if (isEWallet) extraColors.cobaltContainer else MaterialTheme.colorScheme.primaryContainer
                                                val badgeTint = if (isEWallet) extraColors.eWalletTint else MaterialTheme.colorScheme.primary
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Surface(
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = badgeBg,
                                                            modifier = Modifier.size(38.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = srcItem.source.icon(),
                                                                    contentDescription = srcItem.source.displayName,
                                                                    tint = badgeTint,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        }
                                                        Column {
                                                            Text(
                                                                text = srcItem.source.displayName,
                                                                style = MaterialTheme.typography.titleMedium,
                                                                color = MaterialTheme.colorScheme.onSurface
                                                            )
                                                            Text(
                                                                text = "${(srcItem.shareFraction * 100).roundToInt()}% of spend",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                    SplitCurrencyText(
                                                        amountCents = srcItem.totalCents,
                                                        currencyCode = displayCurrency,
                                                        style = TabularAmountStyle.copy(fontSize = 16.sp),
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (report.topMerchants.isNotEmpty()) {
                                item(key = "top_merchants") {
                                    CrispCard(
                                        shape = RoundedCornerShape(24.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(18.dp),
                                            verticalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            Text(
                                                text = "Top Merchants",
                                                style = MaterialTheme.typography.titleLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            report.topMerchants.forEach { m ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        modifier = Modifier.weight(1f),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Surface(
                                                            shape = RoundedCornerShape(12.dp),
                                                            color = m.primaryCategory.color.copy(alpha = 0.14f),
                                                            modifier = Modifier.size(38.dp)
                                                        ) {
                                                            Box(contentAlignment = Alignment.Center) {
                                                                Icon(
                                                                    imageVector = m.primaryCategory.icon(),
                                                                    contentDescription = null,
                                                                    tint = m.primaryCategory.color,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        }
                                                        Column {
                                                            Text(
                                                                text = m.merchant,
                                                                style = MaterialTheme.typography.titleSmall,
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = "${m.primaryCategory.shortLabel} • ${m.count}x",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                    SplitCurrencyText(
                                                        amountCents = m.totalCents,
                                                        currencyCode = displayCurrency,
                                                        style = TabularAmountStyle.copy(fontSize = 15.sp),
                                                        color = extraColors.expenseCoral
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
        }
    }
}

@Composable
private fun CategoryBreakdownRow(
    item: CategoryBreakdownItem,
    currencyCode: String,
    showBudgetRatio: Boolean,
    highlighted: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    val extraColors = LocalLedgerExtraColors.current
    val ratio = if (showBudgetRatio && item.budgetCents > 0L) {
        (item.spentCents.toFloat() / item.budgetCents.toFloat()).coerceIn(0f, 1f)
    } else {
        item.shareFraction.coerceIn(0f, 1f)
    }
    val animatedRatio by animateFloatAsState(
        targetValue = ratio,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "categoryRatio"
    )
    val isOver = showBudgetRatio && item.budgetCents > 0L && item.spentCents > item.budgetCents
    val sharePct = (item.shareFraction * 100f).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (highlighted) item.categoryInfo.color.copy(alpha = 0.08f) else Color.Transparent
            )
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(0.8.dp, extraColors.hairlineBorder),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = item.categoryInfo.icon(),
                            contentDescription = item.categoryInfo.displayName,
                            tint = item.categoryInfo.color,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.categoryInfo.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${sharePct}% of total",
                        style = MonoCodeStyle.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    SplitCurrencyText(
                        amountCents = item.spentCents,
                        currencyCode = currencyCode,
                        style = TabularAmountStyle.copy(fontSize = 16.sp),
                        color = if (isOver) extraColors.expenseCoral else MaterialTheme.colorScheme.onSurface
                    )
                    if (showBudgetRatio && item.budgetCents > 0L) {
                        val budgetPct = ((item.spentCents.toDouble() / item.budgetCents.toDouble()) * 100.0).roundToInt()
                        Text(
                            text = "${budgetPct}% of limit",
                            style = MonoCodeStyle.copy(
                                fontSize = 10.5.sp,
                                color = if (isOver) extraColors.expenseCoral else extraColors.positiveGreen
                            )
                        )
                    }
                }
            }

            LinearProgressIndicator(
                progress = { animatedRatio },
                color = if (isOver) extraColors.expenseCoral else item.categoryInfo.color,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
            )
        }

        if (showDivider) {
            HorizontalDivider(
                thickness = 0.75.dp,
                color = extraColors.hairlineBorder,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}

@Composable
private fun EmptyChartPlaceholder() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.InsertChartOutlined,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = "No spending recorded in this period.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
