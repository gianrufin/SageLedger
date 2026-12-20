package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.CurrencyFormatter
import com.example.core.LedgerAnalytics
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryDisplayInfo
import com.example.data.model.MerchantRule
import com.example.data.model.PaymentSource
import com.example.data.model.SpendingCategory
import com.example.data.model.SpendingTransaction
import com.example.data.model.Trip
import com.example.ui.components.icon
import com.example.ui.components.rememberLedgerHaptics
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ManualEntrySheet(
    editingTransaction: SpendingTransaction?,
    currencyCode: String,
    merchantRules: List<MerchantRule>,
    categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories(),
    trips: List<Trip> = emptyList(),
    defaultTripId: String? = null,
    onSuggestCategory: (merchant: String, snippet: String?, onResult: (String) -> Unit) -> Unit,
    onParseSnippet: (
        snippet: String,
        onParsed: (merchant: String, amountCents: Long, source: PaymentSource, categoryId: String) -> Unit,
        onUnrecognized: () -> Unit
    ) -> Unit,
    onSave: (
        existingId: String?,
        merchant: String,
        amountCents: Long,
        categoryId: String,
        paymentSource: PaymentSource,
        note: String,
        rawSnippet: String?,
        occurredAtMillis: Long,
        rememberMerchantRule: Boolean,
        tripId: String?
    ) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = rememberLedgerHaptics()

    var activeEditingTx by remember(editingTransaction) { mutableStateOf(editingTransaction) }
    var isDuplicating by remember(editingTransaction) { mutableStateOf(false) }

    val initialAmountStr = remember(editingTransaction) {
        editingTransaction?.let {
            String.format(Locale.US, "%.2f", it.amountCents / 100.0)
        }.orEmpty()
    }
    val initialCategoryId = remember(editingTransaction) {
        CategoryCatalog.sanitizeCategoryId(
            editingTransaction?.category ?: SpendingCategory.FOOD.name
        )
    }

    var merchant by remember(editingTransaction) { mutableStateOf(editingTransaction?.merchant.orEmpty()) }
    var amountText by remember(editingTransaction) { mutableStateOf(initialAmountStr) }
    var selectedCategoryId by remember(editingTransaction) { mutableStateOf(initialCategoryId) }
    var selectedSource by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.paymentSourceEnum ?: PaymentSource.CASH)
    }
    var selectedTripId by remember(editingTransaction, defaultTripId) {
        mutableStateOf(
            if (editingTransaction != null) {
                editingTransaction.tripId?.takeIf { it.isNotBlank() }
            } else {
                defaultTripId?.takeIf { it.isNotBlank() }
            }
        )
    }
    var note by remember(editingTransaction) { mutableStateOf(editingTransaction?.note.orEmpty()) }
    var rawSnippet by remember(editingTransaction) { mutableStateOf(editingTransaction?.rawSnippet.orEmpty()) }
    var occurredAtMillis by remember(editingTransaction) {
        mutableLongStateOf(editingTransaction?.occurredAtMillis ?: System.currentTimeMillis())
    }
    var rememberRule by remember(editingTransaction) { mutableStateOf(false) }
    var userTouchedRuleSwitch by remember(editingTransaction) { mutableStateOf(false) }

    var showSplitBar by remember(editingTransaction) { mutableStateOf(false) }
    var splitDivisor by remember(editingTransaction) { mutableIntStateOf(1) }
    var preSplitBaseCents by remember(editingTransaction) {
        mutableStateOf(editingTransaction?.amountCents)
    }

    var showSmsPasteBox by remember { mutableStateOf(false) }
    var smsPasteInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val activeCurrencyCode = remember(selectedTripId, trips, currencyCode) {
        selectedTripId?.let { id -> trips.firstOrNull { it.id == id }?.currencyCode } ?: currencyCode
    }

    val applyCategorySelection: (String) -> Unit = { nextCategoryId ->
        val sanitized = CategoryCatalog.sanitizeCategoryId(nextCategoryId)
        selectedCategoryId = sanitized
        if (activeEditingTx != null && !userTouchedRuleSwitch) {
            rememberRule = sanitized != initialCategoryId
        }
    }

    val applySplit: (Int) -> Unit = { divisor ->
        val currentTypedCents = amountText.toDoubleOrNull()?.let { (it * 100.0).roundToLong() } ?: 0L
        val baseCents = preSplitBaseCents ?: currentTypedCents.takeIf { it > 0L }
        if (baseCents != null && baseCents > 0L) {
            if (preSplitBaseCents == null) {
                preSplitBaseCents = baseCents
            }
            splitDivisor = divisor
            val divided = if (divisor <= 1) {
                baseCents
            } else {
                ((baseCents + divisor / 2L) / divisor.toLong()).coerceAtLeast(1L)
            }
            amountText = String.format(Locale.US, "%.2f", divided / 100.0)
            val cleanedNote = note
                .replace(Regex("(?:\\s*•\\s*)?Split ÷\\d+"), "")
                .trim()
            note = if (divisor > 1) {
                if (cleanedNote.isEmpty()) "Split ÷$divisor" else "$cleanedNote • Split ÷$divisor"
            } else {
                cleanedNote
            }.take(300)
            validationError = null
        }
    }

    val autoRuleActive = activeEditingTx != null &&
        selectedCategoryId != initialCategoryId &&
        rememberRule &&
        merchant.isNotBlank()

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        activeEditingTx != null -> "Review Purchase"
                        isDuplicating -> "Duplicate Purchase"
                        else -> "Record Purchase or Cash"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val currentEditing = activeEditingTx
                    if (currentEditing == null) {
                        TextButton(
                            onClick = { showSmsPasteBox = !showSmsPasteBox },
                            modifier = Modifier.testTag("toggle_paste_alert_button")
                        ) {
                            Text(if (showSmsPasteBox) "Hide alert parser" else "Paste SMS/Alert")
                        }
                    } else {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onDelete(currentEditing.id)
                                onDismiss()
                            },
                            modifier = Modifier.testTag("delete_transaction_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete transaction",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = isDuplicating && activeEditingTx == null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Duplicating as a new entry for right now",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (activeEditingTx != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            activeEditingTx = null
                            isDuplicating = true
                            occurredAtMillis = System.currentTimeMillis()
                            rawSnippet = ""
                            userTouchedRuleSwitch = false
                            rememberRule = false
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("duplicate_transaction_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Duplicate")
                    }
                    OutlinedButton(
                        onClick = {
                            haptics.tick()
                            showSplitBar = !showSplitBar
                        },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("split_transaction_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallSplit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(if (showSplitBar) "Hide Split" else "Split Bill")
                    }
                }

                AnimatedVisibility(visible = showSplitBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(2, 3, 4, 5).forEach { divisor ->
                            FilterChip(
                                selected = splitDivisor == divisor,
                                onClick = {
                                    haptics.tick()
                                    applySplit(divisor)
                                },
                                label = { Text("÷$divisor") },
                                modifier = Modifier.testTag("split_divisor_$divisor")
                            )
                        }
                        FilterChip(
                            selected = splitDivisor == 1,
                            onClick = {
                                haptics.tick()
                                applySplit(1)
                            },
                            label = { Text("Full") },
                            modifier = Modifier.testTag("split_divisor_1")
                        )
                    }
                }
            }

            AnimatedVisibility(visible = showSmsPasteBox) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = smsPasteInput,
                        onValueChange = { smsPasteInput = it },
                        label = { Text("Bank, E-Wallet, or SMS text") },
                        placeholder = { Text("e.g. Paid ₱245.00 via GCash at 7-Eleven") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("paste_sms_input")
                    )
                    OutlinedButton(
                        onClick = {
                            onParseSnippet(
                                smsPasteInput,
                                { m, cents, src, catId ->
                                    merchant = m
                                    amountText = String.format(Locale.US, "%.2f", cents / 100.0)
                                    preSplitBaseCents = cents
                                    splitDivisor = 1
                                    selectedSource = src
                                    applyCategorySelection(catId)
                                    rawSnippet = smsPasteInput
                                    validationError = null
                                    showSmsPasteBox = false
                                },
                                {
                                    validationError = "Could not detect an amount in that text."
                                }
                            )
                        },
                        enabled = smsPasteInput.isNotBlank(),
                        modifier = Modifier.testTag("parse_sms_button")
                    ) {
                        Text("Extract details")
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    val filtered = input.filter { it.isDigit() || it == '.' }
                    if (filtered.count { it == '.' } <= 1) {
                        amountText = filtered
                        splitDivisor = 1
                        preSplitBaseCents = filtered.toDoubleOrNull()?.let { (it * 100.0).roundToLong() }
                    }
                },
                label = { Text("Amount (${CurrencyFormatter.symbolFor(activeCurrencyCode)} $activeCurrencyCode)") },
                placeholder = { Text("0.00") },
                prefix = { Text("${CurrencyFormatter.symbolFor(activeCurrencyCode)} ") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("amount_input")
            )

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text("Store or merchant") },
                placeholder = { Text("e.g. Jollibee, Starbucks, Shell, 7-Eleven") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                trailingIcon = {
                    if (merchant.isNotBlank()) {
                        IconButton(
                            onClick = {
                                onSuggestCategory(merchant, rawSnippet.ifBlank { null }) { catId ->
                                    applyCategorySelection(catId)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = "Match store category",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("merchant_input")
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Payment source",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PaymentSource.entries.forEach { source ->
                        FilterChip(
                            selected = selectedSource == source,
                            onClick = {
                                haptics.tick()
                                selectedSource = source
                            },
                            label = { Text(source.displayName) },
                            leadingIcon = {
                                Icon(
                                    imageVector = source.icon(),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        val isSelected = selectedCategoryId == cat.id
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                haptics.tick()
                                applyCategorySelection(cat.id)
                            },
                            label = { Text(cat.shortLabel) },
                            leadingIcon = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(cat.color)
                                    )
                                    Icon(
                                        imageVector = cat.icon(),
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            },
                            modifier = Modifier.testTag("manual_category_chip_${cat.id}")
                        )
                    }
                }
            }

            if (trips.isNotEmpty() || selectedTripId != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Trip / Travel",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedTripId == null,
                            onClick = { selectedTripId = null },
                            label = { Text("Regular Monthly") },
                            modifier = Modifier.testTag("manual_trip_regular_chip")
                        )
                        trips.forEach { trip ->
                            FilterChip(
                                selected = selectedTripId == trip.id,
                                onClick = { selectedTripId = trip.id },
                                label = { Text("${trip.name} (${trip.currencyCode})") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.FlightTakeoff,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("manual_trip_chip_${trip.id}")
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
                    text = "Date: ${LedgerAnalytics.formatDateTime(occurredAtMillis)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = { showDatePicker = true }) {
                    Text("Change date")
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(300) },
                label = { Text("Note (optional)") },
                placeholder = { Text("Cash receipt, lunch split, etc.") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("note_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Remember store category",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = if (autoRuleActive) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (autoRuleActive) {
                            "Auto-updates store rule for ${merchant.trim()}"
                        } else {
                            "Auto-assign future alerts from this store"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (autoRuleActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Switch(
                    checked = rememberRule,
                    onCheckedChange = {
                        userTouchedRuleSwitch = true
                        rememberRule = it
                    },
                    modifier = Modifier.testTag("remember_store_rule_switch")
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
                    val cleanMerchant = merchant.trim()
                    val parsedDouble = amountText.toDoubleOrNull()
                    val cents = parsedDouble?.let { (it * 100.0).roundToLong() } ?: 0L
                    when {
                        cleanMerchant.isEmpty() -> validationError = "Please enter a store or merchant name."
                        cents <= 0L -> validationError = "Please enter an amount greater than zero."
                        else -> {
                            haptics.confirm()
                            onSave(
                                activeEditingTx?.id,
                                cleanMerchant,
                                cents,
                                selectedCategoryId,
                                selectedSource,
                                note.trim(),
                                rawSnippet.trim().takeIf { it.isNotEmpty() },
                                occurredAtMillis,
                                rememberRule,
                                selectedTripId
                            )
                            onDismiss()
                        }
                    }
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("save_transaction_button")
            ) {
                Text(
                    text = if (activeEditingTx == null) "Save Spending" else "Confirm & Update",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = occurredAtMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { picked ->
                            occurredAtMillis = picked + 12 * 3_600_000L
                        }
                        showDatePicker = false
                    }
                ) { Text("Set") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddRecurringPresetDialog(
    currencyCode: String,
    categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories(),
    onSave: (label: String, merchant: String, amountCents: Long, categoryId: String, source: PaymentSource) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf("") }
    var merchant by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var categoryId by remember(categories) {
        mutableStateOf(categories.firstOrNull()?.id ?: SpendingCategory.FOOD.name)
    }
    var source by remember { mutableStateOf(PaymentSource.GOOGLE_PAY) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Quick-Add Expense") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(40) },
                    label = { Text("Button label") },
                    placeholder = { Text("e.g. Morning Coffee") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it.take(120) },
                    label = { Text("Store") },
                    placeholder = { Text("e.g. Starbucks") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() || it == '.' }
                        if (filtered.count { it == '.' } <= 1) amountText = filtered
                    },
                    label = { Text("Amount (${CurrencyFormatter.symbolFor(currencyCode)})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = categoryId == cat.id,
                            onClick = { categoryId = cat.id },
                            label = { Text(cat.shortLabel) },
                            leadingIcon = {
                                Icon(
                                    imageVector = cat.icon(),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentSource.entries.forEach { src ->
                        FilterChip(
                            selected = source == src,
                            onClick = { source = src },
                            label = { Text(src.shortLabel) }
                        )
                    }
                }
                if (!errorText.isNullOrBlank()) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = amountText.toDoubleOrNull()?.let { (it * 100.0).roundToLong() } ?: 0L
                    when {
                        label.isBlank() -> errorText = "Enter a short button label."
                        merchant.isBlank() -> errorText = "Enter a store name."
                        cents <= 0L -> errorText = "Enter a valid amount."
                        else -> {
                            onSave(label.trim(), merchant.trim(), cents, categoryId, source)
                            onDismiss()
                        }
                    }
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
