package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CurrencyFormatter
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryDisplayInfo
import com.example.data.model.TripSummary
import com.example.ui.components.CircularPercentRing
import com.example.ui.components.CrispCard
import com.example.ui.components.EntranceStagger
import com.example.ui.components.HatchedGoalProgressBar
import com.example.ui.components.SavingsProjectionChart
import com.example.ui.components.SplitCurrencyText
import com.example.ui.components.icon
import com.example.ui.components.maskedAmount
import com.example.ui.components.rememberLedgerHaptics
import com.example.ui.components.springPressScale
import com.example.ui.theme.BentoEyebrowStyle
import com.example.ui.theme.LocalLedgerExtraColors
import com.example.ui.theme.LocalPrivacyMask
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.TabularAmountStyle
import com.example.ui.viewmodel.DashboardSnapshot
import com.example.ui.viewmodel.UiState
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun PlanScreen(
    state: UiState<DashboardSnapshot>,
    onSaveCategoryBudget: (categoryId: String, displayLabel: String, monthlyLimitCents: Long) -> Unit,
    onSaveCategory: (
        existingId: String?,
        name: String,
        shortLabel: String,
        iconKey: String,
        colorHex: String,
        monthlyBudgetCents: Long,
        sortOrder: Int
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onDeleteOrResetCategory: (CategoryDisplayInfo) -> Unit = {},
    onOpenSettings: () -> Unit,
    onCreateTrip: () -> Unit = {},
    onSelectTrip: (TripSummary) -> Unit = {},
    onToggleActiveTrip: (String?) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val extraColors = LocalLedgerExtraColors.current
    val isPrivacyMasked = LocalPrivacyMask.current
    val haptics = rememberLedgerHaptics()
    val snapshot = (state as? UiState.Success)?.data
    var editingBudgetCategory by remember { mutableStateOf<CategoryDisplayInfo?>(null) }
    var showCategoryEditor by remember { mutableStateOf(false) }
    var editingCategoryDesign by remember { mutableStateOf<CategoryDisplayInfo?>(null) }

    if (showCategoryEditor && snapshot != null) {
        val editingCat = editingCategoryDesign
        val existingBudgetCents = editingCat?.let { cat ->
            snapshot.budgets.firstOrNull {
                CategoryCatalog.sanitizeCategoryId(it.category) == cat.id
            }?.monthlyLimitCents
        }
        val maxSortOrder = snapshot.categories.maxOfOrNull { it.sortOrder } ?: 14
        CategoryEditorSheet(
            existingCategory = editingCat,
            existingBudgetCents = existingBudgetCents,
            currencyCode = snapshot.settings.currencyCode,
            nextSortOrder = maxSortOrder + 1,
            onSave = onSaveCategory,
            onDeleteOrReset = onDeleteOrResetCategory,
            onDismiss = {
                showCategoryEditor = false
                editingCategoryDesign = null
            }
        )
    }

    if (editingBudgetCategory != null && snapshot != null) {
        val cat = editingBudgetCategory!!
        val existingLimit = snapshot.budgets.firstOrNull {
            CategoryCatalog.sanitizeCategoryId(it.category) == cat.id
        }?.monthlyLimitCents ?: cat.defaultBudgetCents
        var limitText by remember(cat.id) {
            mutableStateOf(String.format(java.util.Locale.US, "%.0f", existingLimit / 100.0))
        }
        val currency = snapshot.settings.currencyCode
        AlertDialog(
            onDismissRequest = { editingBudgetCategory = null },
            title = { Text("${cat.displayName} Budget") },
            text = {
                OutlinedTextField(
                    value = limitText,
                    onValueChange = { limitText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Monthly limit ($currency)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.confirm()
                        val cents = ((limitText.toDoubleOrNull() ?: 0.0) * 100.0).roundToLong().coerceAtLeast(0L)
                        onSaveCategoryBudget(cat.id, cat.shortLabel, cents)
                        editingBudgetCategory = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingBudgetCategory = null }) { Text("Cancel") }
            }
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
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
                val data = state.data
                val currency = data.settings.currencyCode
                val proj = data.savingsProjection
                val budgetMap = remember(data.budgets) {
                    data.budgets.associateBy { CategoryCatalog.sanitizeCategoryId(it.category) }
                }
                val spentByCat = remember(data.monthTransactions, data.categories) {
                    data.monthTransactions
                        .groupBy { CategoryCatalog.resolveFromList(it.category, data.categories).id }
                        .mapValues { (_, list) -> list.sumOf { it.amountCents } }
                }
                val sortedCategories = remember(data.categories, budgetMap, spentByCat) {
                    data.categories.sortedByDescending { cat ->
                        val limit = (budgetMap[cat.id]?.monthlyLimitCents ?: cat.defaultBudgetCents).coerceAtLeast(1L)
                        (spentByCat[cat.id] ?: 0L).toFloat() / limit.toFloat()
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 760.dp)
                        .statusBarsPadding(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item(key = "plan_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "My Plan",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "SAVINGS PACE & CATEGORY LIMITS",
                                    style = MonoCodeStyle.copy(fontSize = 10.5.sp, letterSpacing = 0.7.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Surface(
                                    onClick = onOpenSettings,
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, extraColors.hairlineBorder),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Tune,
                                            contentDescription = "Edit monthly income & budget",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Surface(
                                    onClick = onCreateTrip,
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .springPressScale()
                                        .testTag("plan_header_add_trip_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "Create new trip",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "goals_hero") {
                        val budgetTarget = proj.monthlyBudgetCents.coerceAtLeast(1L)
                        val spendFrac = (proj.spentToDateCents.toFloat() / budgetTarget.toFloat()).coerceIn(0f, 1f)
                        val remainingCents = proj.monthlyBudgetCents - proj.spentToDateCents
                        val isOnTrack = proj.projectedMonthEndSpendCents <= proj.monthlyBudgetCents
                        val barColor = if (isOnTrack) extraColors.positiveGreen else extraColors.expenseCoral

                        EntranceStagger(index = 0) {
                            CrispCard(
                                shape = RoundedCornerShape(24.dp),
                                accentGlowColor = barColor,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = barColor.copy(alpha = 0.14f),
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Savings,
                                                contentDescription = null,
                                                tint = barColor,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Monthly Spending Guardrail",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Day ${proj.currentDayOfMonth} of ${proj.daysInMonth} • Income ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCompactCents(proj.monthlyIncomeCents, currency))}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = onOpenSettings) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "Edit income or budget",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.Bottom,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SplitCurrencyText(
                                        amountCents = proj.spentToDateCents,
                                        currencyCode = currency,
                                        style = TabularAmountStyle.copy(fontSize = 30.sp),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "of ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(proj.monthlyBudgetCents, currency))}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(bottom = 3.dp)
                                    )
                                }

                                HatchedGoalProgressBar(
                                    fraction = spendFrac,
                                    fillColor = barColor
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${(spendFrac * 100f).roundToInt()}% of budget used",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (remainingCents >= 0L) {
                                            "${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(remainingCents, currency))} left"
                                        } else {
                                            "${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(-remainingCents, currency))} over"
                                        },
                                        style = TabularAmountStyle.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (remainingCents >= 0L) MaterialTheme.colorScheme.onSurface else extraColors.expenseCoral
                                        )
                                    )
                                }

                                val bannerColor = if (isOnTrack) extraColors.positiveGreen else extraColors.expenseCoral
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = bannerColor,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isOnTrack) Icons.Rounded.CheckCircleOutline else Icons.Rounded.Info,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        val msg = if (proj.projectedSavingsCents >= 0L) {
                                            if (isOnTrack) {
                                                "On track for ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(proj.projectedSavingsCents, currency, showPlusSign = true))} savings this month."
                                            } else {
                                                "Spend pace exceeds budget, still +${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(proj.projectedSavingsCents, currency))} vs income."
                                            }
                                        } else {
                                            "Projected ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(-proj.projectedSavingsCents, currency))} above monthly income pace."
                                        }
                                        Text(
                                            text = msg,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color.White
                                        )
                                    }
                                }

                                SavingsProjectionChart(
                                    projection = proj,
                                    currencyCode = currency
                                )
                            }
                        }
                        }
                    }

                    item(key = "trips_section_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TRIPS & TRAVEL",
                                style = MonoCodeStyle.copy(fontSize = 11.sp, letterSpacing = 0.7.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = onCreateTrip,
                                modifier = Modifier.testTag("add_trip_button")
                            ) {
                                Text("+ New trip")
                            }
                        }
                    }

                    if (data.tripSummaries.isEmpty()) {
                        item(key = "empty_trips_card") {
                            CrispCard(
                                onClick = onCreateTrip,
                                shape = RoundedCornerShape(20.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = extraColors.cobaltContainer,
                                        modifier = Modifier.size(42.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.FlightTakeoff,
                                                contentDescription = null,
                                                tint = extraColors.cobaltAccent,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Separate travel spending",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Track a trip in its own currency & budget without skewing your monthly pace.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(onClick = onCreateTrip) {
                                        Text("Create")
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = data.tripSummaries,
                            key = { "trip_card_${it.trip.id}" }
                        ) { summary ->
                            TripSummaryCard(
                                summary = summary,
                                homeCurrencyCode = currency,
                                onClick = { onSelectTrip(summary) },
                                onToggleActive = {
                                    haptics.tick()
                                    onToggleActiveTrip(if (summary.isActive) null else summary.trip.id)
                                },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }

                    item(key = "budgets_section_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "CATEGORY BUDGETS",
                                    style = MonoCodeStyle.copy(fontSize = 11.sp, letterSpacing = 0.7.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Tap row for limit · Pencil to customize",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = {
                                    editingCategoryDesign = null
                                    showCategoryEditor = true
                                },
                                modifier = Modifier.testTag("plan_add_category_button")
                            ) {
                                Text("+ New category")
                            }
                        }
                    }

                    item(key = "unified_budgets_sheet") {
                        EntranceStagger(index = 1) {
                            CrispCard(
                                shape = RoundedCornerShape(22.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                            ) {
                                sortedCategories.forEachIndexed { idx, cat ->
                                    val limit = budgetMap[cat.id]?.monthlyLimitCents ?: cat.defaultBudgetCents
                                    val spent = spentByCat[cat.id] ?: 0L
                                    val pct = if (limit > 0L) ((spent.toDouble() / limit.toDouble()) * 100.0).roundToInt() else 0
                                    val ringColor = if (pct > 100) extraColors.expenseCoral else cat.color

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { editingBudgetCategory = cat }
                                            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)
                                            .testTag("plan_budget_${cat.id.lowercase()}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                                            border = BorderStroke(0.8.dp, extraColors.hairlineBorder),
                                            modifier = Modifier.size(40.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = cat.icon(),
                                                    contentDescription = cat.displayName,
                                                    tint = cat.color,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                            }
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = cat.displayName,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                if (!cat.isBuiltIn || cat.hasOverride) {
                                                    Surface(
                                                        shape = RoundedCornerShape(50),
                                                        color = cat.color.copy(alpha = 0.14f)
                                                    ) {
                                                        Text(
                                                            text = if (!cat.isBuiltIn) "Custom" else "Edited",
                                                            style = BentoEyebrowStyle.copy(fontSize = 9.sp),
                                                            color = cat.color,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(spent, currency))} of ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(limit, currency))}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                editingCategoryDesign = cat
                                                showCategoryEditor = true
                                            },
                                            modifier = Modifier
                                                .size(40.dp)
                                                .testTag("plan_edit_category_${cat.id.lowercase()}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Edit,
                                                contentDescription = "Edit ${cat.displayName}",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }

                                        CircularPercentRing(
                                            percentage = pct,
                                            ringColor = ringColor,
                                            size = 44.dp
                                        )
                                    }

                                    if (idx < sortedCategories.lastIndex) {
                                        HorizontalDivider(
                                            thickness = 0.75.dp,
                                            color = extraColors.hairlineBorder,
                                            modifier = Modifier.padding(start = 68.dp, end = 16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item(key = "plan_bottom_spacer") {
                        Spacer(modifier = Modifier.height(132.dp))
                    }
                }
            }
        }
    }
}
