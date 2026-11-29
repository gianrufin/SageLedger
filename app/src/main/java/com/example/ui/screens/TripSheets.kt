package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CurrencyFormatter
import com.example.core.LedgerAnalytics
import com.example.data.model.Trip
import com.example.data.model.TripSummary
import com.example.ui.components.CrispCard
import com.example.ui.components.SplitCurrencyText
import com.example.ui.components.maskedAmount
import com.example.ui.components.springPressScale
import com.example.ui.theme.LocalLedgerExtraColors
import com.example.ui.theme.LocalPrivacyMask
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.TabularAmountStyle
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Composable
fun ActiveTripBannerCard(
    summary: TripSummary,
    homeCurrencyCode: String,
    onOpenTrip: () -> Unit,
    onLogTripSpend: () -> Unit,
    onPauseAutoTag: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalLedgerExtraColors.current
    val isPrivacyMasked = LocalPrivacyMask.current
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

    Surface(
        onClick = onOpenTrip,
        shape = RoundedCornerShape(24.dp),
        color = extraColors.heroCardBg,
        border = BorderStroke(0.9.dp, extraColors.cobaltAccent.copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_trip_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = extraColors.heroCardChipBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = extraColors.positiveGreen,
                            modifier = Modifier.size(7.dp)
                        ) {}
                        Text(
                            text = "ACTIVE TRIP · AUTO-TAG ON",
                            style = MonoCodeStyle.copy(
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = extraColors.heroCardInk
                            )
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = extraColors.cobaltAccent.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = if (isForeign) {
                            "$tripCurrency · 1 = ${formatRate(trip.exchangeRateToHome)} $homeCurrencyCode"
                        } else {
                            tripCurrency
                        },
                        style = MonoCodeStyle.copy(
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = extraColors.heroCardInk
                        ),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FlightTakeoff,
                            contentDescription = null,
                            tint = extraColors.cobaltAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = trip.name,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = extraColors.heroCardInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${LedgerAnalytics.formatTripDateRange(trip.startDateMillis, trip.endDateMillis)} · ${summary.transactions.size} items · ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCompactCents(summary.dailyBurnCents, tripCurrency))}/day",
                        style = MaterialTheme.typography.bodySmall,
                        color = extraColors.heroCardMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    SplitCurrencyText(
                        amountCents = summary.totalSpentCents,
                        currencyCode = tripCurrency,
                        style = TabularAmountStyle.copy(fontSize = 22.sp),
                        color = extraColors.heroCardInk
                    )
                    if (isForeign) {
                        Text(
                            text = "≈ ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCompactCents(summary.homeEquivalentSpentCents, homeCurrencyCode))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extraColors.heroCardMuted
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
                            text = "Cap ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(trip.budgetCents, tripCurrency))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = extraColors.heroCardMuted
                        )
                        val diff = trip.budgetCents - summary.totalSpentCents
                        Text(
                            text = if (diff >= 0L) {
                                "${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(diff, tripCurrency))} left"
                            } else {
                                "${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(-diff, tripCurrency))} over"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (diff >= 0L) Color(0xFF86EFAC) else Color(0xFFFCA5A5)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onLogTripSpend,
                    shape = RoundedCornerShape(50),
                    color = Color.White,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .springPressScale()
                        .testTag("active_trip_log_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Log trip spend",
                            tint = Color(0xFF181C20),
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            text = "Log Spend",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF181C20),
                            maxLines = 1
                        )
                    }
                }

                Surface(
                    onClick = onPauseAutoTag,
                    shape = RoundedCornerShape(50),
                    color = extraColors.heroCardChipBg,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("active_trip_pause_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = "Pause trip auto-tagging",
                            tint = extraColors.heroCardInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            text = "Pause",
                            style = MaterialTheme.typography.labelLarge,
                            color = extraColors.heroCardInk,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TripSummaryCard(
    summary: TripSummary,
    homeCurrencyCode: String,
    onClick: () -> Unit,
    onToggleActive: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalLedgerExtraColors.current
    val isPrivacyMasked = LocalPrivacyMask.current
    val trip = summary.trip
    val tripCurrency = trip.currencyCode
    val isForeign = !tripCurrency.equals(homeCurrencyCode, ignoreCase = true)
    val hasBudget = trip.budgetCents > 0L
    val ratio = if (hasBudget) {
        (summary.totalSpentCents.toFloat() / trip.budgetCents.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val isOver = hasBudget && summary.totalSpentCents > trip.budgetCents

    CrispCard(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        borderColor = if (summary.isActive) extraColors.cobaltAccent.copy(alpha = 0.55f) else extraColors.hairlineBorder,
        modifier = modifier
            .fillMaxWidth()
            .springPressScale()
            .testTag("trip_card_${trip.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(13.dp),
                    color = if (summary.isActive) extraColors.cobaltContainer else extraColors.iconWellBg,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.FlightTakeoff,
                            contentDescription = null,
                            tint = if (summary.isActive) extraColors.cobaltAccent else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(21.dp)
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
                            text = trip.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = extraColors.iconWellBg
                        ) {
                            Text(
                                text = tripCurrency,
                                style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "${LedgerAnalytics.formatTripDateRange(trip.startDateMillis, trip.endDateMillis)} · ${summary.transactions.size} items",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    onClick = onToggleActive,
                    shape = RoundedCornerShape(50),
                    color = if (summary.isActive) extraColors.positiveGreenContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        0.8.dp,
                        if (summary.isActive) extraColors.positiveGreen.copy(alpha = 0.45f) else extraColors.hairlineBorder
                    ),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .testTag("trip_toggle_active_${trip.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (summary.isActive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (summary.isActive) "Pause active trip" else "Set active trip",
                            tint = if (summary.isActive) extraColors.onPositiveGreenContainer else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (summary.isActive) "Active" else "Start",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (summary.isActive) extraColors.onPositiveGreenContainer else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    SplitCurrencyText(
                        amountCents = summary.totalSpentCents,
                        currencyCode = tripCurrency,
                        style = TabularAmountStyle.copy(fontSize = 24.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isForeign) {
                        Text(
                            text = "≈ ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(summary.homeEquivalentSpentCents, homeCurrencyCode))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = "${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCompactCents(summary.dailyBurnCents, tripCurrency))}/day · ${summary.daysElapsed}d",
                    style = MonoCodeStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (hasBudget) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { ratio },
                        color = if (isOver) extraColors.expenseCoral else extraColors.cobaltAccent,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${(ratio * 100f).roundToInt()}% of ${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCompactCents(trip.budgetCents, tripCurrency))} cap",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val diff = trip.budgetCents - summary.totalSpentCents
                        Text(
                            text = if (diff >= 0L) {
                                "${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(diff, tripCurrency))} left"
                            } else {
                                "${maskedAmount(isPrivacyMasked, CurrencyFormatter.formatCents(-diff, tripCurrency))} over"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (diff >= 0L) extraColors.positiveGreen else extraColors.expenseCoral
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateEditTripDialog(
    editingTrip: Trip?,
    isCurrentlyActive: Boolean,
    homeCurrencyCode: String,
    onSave: (
        existingId: String?,
        name: String,
        startMillis: Long,
        endMillis: Long,
        budgetCents: Long,
        currencyCode: String,
        exchangeRateToHome: Double,
        note: String,
        setAsActive: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val now = remember { System.currentTimeMillis() }
    val dayMs = 86_400_000L

    var name by remember(editingTrip) { mutableStateOf(editingTrip?.name.orEmpty()) }
    var startMillis by remember(editingTrip) {
        mutableLongStateOf(editingTrip?.startDateMillis?.takeIf { it > 0L } ?: LedgerAnalytics.normalizeDayStart(now))
    }
    var hasEndDate by remember(editingTrip) {
        mutableStateOf(editingTrip == null || editingTrip.endDateMillis > 0L)
    }
    var endMillis by remember(editingTrip) {
        mutableLongStateOf(
            editingTrip?.endDateMillis?.takeIf { it > 0L }
                ?: LedgerAnalytics.normalizeDayEnd(now + 4 * dayMs)
        )
    }
    var budgetText by remember(editingTrip) {
        mutableStateOf(
            editingTrip?.budgetCents?.takeIf { it > 0L }?.let {
                String.format(Locale.US, "%.0f", it / 100.0)
            }.orEmpty()
        )
    }
    var selectedCurrency by remember(editingTrip, homeCurrencyCode) {
        mutableStateOf(editingTrip?.currencyCode?.ifBlank { homeCurrencyCode } ?: homeCurrencyCode)
    }
    var rateText by remember(editingTrip) {
        mutableStateOf(
            editingTrip?.exchangeRateToHome?.takeIf { it > 0.0 && it != 1.0 }?.toString() ?: "1.0"
        )
    }
    var note by remember(editingTrip) { mutableStateOf(editingTrip?.note.orEmpty()) }
    var setAsActive by remember(editingTrip, isCurrentlyActive) {
        mutableStateOf(if (editingTrip == null) true else isCurrentlyActive)
    }
    var validationError by remember { mutableStateOf<String?>(null) }
    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }

    val isForeignCurrency = !selectedCurrency.equals(homeCurrencyCode, ignoreCase = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = if (editingTrip == null) "New Trip Tracker" else "Edit Trip",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(80) },
                label = { Text("Trip name") },
                placeholder = { Text("e.g. Tokyo Autumn, Cebu Weekend") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("trip_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CrispCard(
                    onClick = { pickingStartDate = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Start date",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = LedgerAnalytics.formatShortDate(startMillis),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                CrispCard(
                    onClick = { if (hasEndDate) pickingEndDate = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "End date",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = null,
                                tint = if (hasEndDate) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (hasEndDate) LedgerAnalytics.formatShortDate(endMillis) else "Open-ended",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (hasEndDate) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Set fixed return date",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(
                    checked = hasEndDate,
                    onCheckedChange = { checked ->
                        hasEndDate = checked
                        if (checked && endMillis < startMillis) {
                            endMillis = LedgerAnalytics.normalizeDayEnd(startMillis + 4 * dayMs)
                        }
                    }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Trip currency",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CurrencyFormatter.supportedCurrencies.forEach { code ->
                        FilterChip(
                            selected = selectedCurrency.equals(code, ignoreCase = true),
                            onClick = {
                                selectedCurrency = code
                                if (code.equals(homeCurrencyCode, ignoreCase = true)) {
                                    rateText = "1.0"
                                }
                            },
                            label = { Text("$code (${CurrencyFormatter.symbolFor(code)})") },
                            modifier = Modifier.testTag("trip_currency_${code.lowercase()}")
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isForeignCurrency) {
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() || it == '.' }
                        if (filtered.count { it == '.' } <= 1) rateText = filtered
                    },
                    label = { Text("Exchange rate (1 $selectedCurrency in $homeCurrencyCode)") },
                    placeholder = { Text("e.g. 0.38 or 58.5") },
                    supportingText = {
                        Text("Used to convert this trip when combined into monthly or date-range Reports.")
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("trip_rate_input")
                )
            }

            OutlinedTextField(
                value = budgetText,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() || it == '.' }
                    if (filtered.count { it == '.' } <= 1) budgetText = filtered
                },
                label = { Text("Trip budget cap in $selectedCurrency (optional)") },
                placeholder = { Text("Leave blank for open tracking") },
                prefix = { Text("${CurrencyFormatter.symbolFor(selectedCurrency)} ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("trip_budget_input")
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(200) },
                label = { Text("Notes (optional)") },
                placeholder = { Text("Flights, hotel, itinerary reminder") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Active Trip auto-tagging",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Auto-tag captured alerts and new entries to this trip",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = setAsActive,
                    onCheckedChange = { setAsActive = it },
                    modifier = Modifier.testTag("trip_set_active_switch")
                )
            }

            if (!validationError.isNullOrBlank()) {
                Text(
                    text = validationError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val cleanName = name.trim()
                    val budgetCents = if (budgetText.isBlank()) {
                        0L
                    } else {
                        ((budgetText.toDoubleOrNull() ?: -1.0) * 100.0).roundToLong()
                    }
                    val parsedRate = if (!isForeignCurrency) 1.0 else (rateText.toDoubleOrNull() ?: 0.0)
                    val resolvedEnd = if (hasEndDate) maxOf(endMillis, LedgerAnalytics.normalizeDayEnd(startMillis)) else 0L

                    when {
                        cleanName.isEmpty() -> validationError = "Enter a trip name."
                        budgetCents < 0L -> validationError = "Enter a valid budget amount or leave blank."
                        parsedRate <= 0.0 -> validationError = "Enter a positive exchange rate to $homeCurrencyCode."
                        else -> {
                            onSave(
                                editingTrip?.id,
                                cleanName,
                                LedgerAnalytics.normalizeDayStart(startMillis),
                                resolvedEnd,
                                budgetCents,
                                selectedCurrency,
                                parsedRate,
                                note.trim(),
                                setAsActive
                            )
                            onDismiss()
                        }
                    }
                },
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_trip_button")
            ) {
                Text(
                    text = if (editingTrip == null) "Create Trip" else "Save Changes",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (pickingStartDate) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = startMillis)
        DatePickerDialog(
            onDismissRequest = { pickingStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { picked ->
                            startMillis = LedgerAnalytics.normalizeDayStart(picked)
                            if (hasEndDate && endMillis < startMillis) {
                                endMillis = LedgerAnalytics.normalizeDayEnd(startMillis + 4 * dayMs)
                            }
                        }
                        pickingStartDate = false
                    }
                ) { Text("Set") }
            },
            dismissButton = {
                TextButton(onClick = { pickingStartDate = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (pickingEndDate) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = endMillis)
        DatePickerDialog(
            onDismissRequest = { pickingEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { picked ->
                            endMillis = LedgerAnalytics.normalizeDayEnd(picked)
                        }
                        pickingEndDate = false
                    }
                ) { Text("Set") }
            },
            dismissButton = {
                TextButton(onClick = { pickingEndDate = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

private fun formatRate(rate: Double): String {
    return if (rate >= 10.0) {
        String.format(Locale.US, "%.2f", rate)
    } else {
        String.format(Locale.US, "%.3f", rate).trimEnd('0').trimEnd('.')
    }
}
