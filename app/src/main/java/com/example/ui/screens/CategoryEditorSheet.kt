package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.CurrencyFormatter
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryDisplayInfo
import com.example.data.model.SpendingCategory
import com.example.ui.components.CategoryIconCatalog
import com.example.ui.components.CrispCard
import com.example.ui.components.rememberLedgerHaptics
import com.example.ui.components.springPressScale
import com.example.ui.theme.CustomCategoryColorPaletteHex
import com.example.ui.theme.LocalLedgerExtraColors
import com.example.ui.theme.MonoCodeStyle
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CategoryEditorSheet(
    existingCategory: CategoryDisplayInfo?,
    existingBudgetCents: Long?,
    currencyCode: String,
    nextSortOrder: Int,
    onSave: (
        existingId: String?,
        name: String,
        shortLabel: String,
        iconKey: String,
        colorHex: String,
        monthlyBudgetCents: Long,
        sortOrder: Int
    ) -> Unit,
    onDeleteOrReset: (CategoryDisplayInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extraColors = LocalLedgerExtraColors.current
    val haptics = rememberLedgerHaptics()

    var name by remember(existingCategory) { mutableStateOf(existingCategory?.displayName.orEmpty()) }
    var shortLabel by remember(existingCategory) { mutableStateOf(existingCategory?.shortLabel.orEmpty()) }
    var shortLabelTouched by remember(existingCategory) { mutableStateOf(existingCategory != null) }
    var selectedIconKey by remember(existingCategory) {
        mutableStateOf(existingCategory?.iconKey ?: "star")
    }
    var selectedColorHex by remember(existingCategory) {
        mutableStateOf(
            existingCategory?.colorHex ?: CustomCategoryColorPaletteHex.first()
        )
    }
    var budgetText by remember(existingCategory, existingBudgetCents) {
        val initialCents = existingBudgetCents ?: existingCategory?.defaultBudgetCents ?: 15_000L
        mutableStateOf(String.format(Locale.US, "%.0f", initialCents / 100.0))
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val previewColor = remember(selectedColorHex) { CategoryCatalog.parseColor(selectedColorHex) }
    val previewIcon = remember(selectedIconKey) { CategoryIconCatalog.iconForKey(selectedIconKey) }
    val previewName = name.trim().ifBlank { "New Category" }
    val previewShort = shortLabel.trim().ifBlank { previewName.take(12) }

    if (showDeleteConfirm && existingCategory != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = {
                Text(
                    if (existingCategory.isBuiltIn) {
                        "Reset ${existingCategory.displayName}?"
                    } else {
                        "Delete ${existingCategory.displayName}?"
                    }
                )
            },
            text = {
                Text(
                    if (existingCategory.isBuiltIn) {
                        "This restores its built-in name, icon, and color."
                    } else {
                        "All expenses, quick-add presets, and store rules using this category will automatically move to Other."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.tick()
                        showDeleteConfirm = false
                        onDeleteOrReset(existingCategory)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (existingCategory.isBuiltIn) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            extraColors.expenseCoral
                        }
                    ),
                    modifier = Modifier.testTag("confirm_delete_category_button")
                ) {
                    Text(if (existingCategory.isBuiltIn) "Reset" else "Delete & Move to Other")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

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
                .imePadding()
                .testTag("category_editor_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = when {
                            existingCategory == null -> "New Category"
                            existingCategory.isBuiltIn -> "Customize Category"
                            else -> "Edit Category"
                        },
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Icons, colors, and monthly limit sync across devices",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (existingCategory != null && (!existingCategory.isBuiltIn || existingCategory.hasOverride)) {
                    val isBuiltInReset = existingCategory.isBuiltIn
                    OutlinedButton(
                        onClick = { showDeleteConfirm = true },
                        border = BorderStroke(
                            1.dp,
                            if (isBuiltInReset) extraColors.hairlineBorder else extraColors.expenseCoral.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.testTag("category_delete_or_reset_button")
                    ) {
                        Icon(
                            imageVector = if (isBuiltInReset) Icons.Rounded.RestartAlt else Icons.Rounded.DeleteOutline,
                            contentDescription = if (isBuiltInReset) "Reset category" else "Delete category",
                            tint = if (isBuiltInReset) MaterialTheme.colorScheme.onSurface else extraColors.expenseCoral,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text(
                            text = if (isBuiltInReset) "Reset" else "Delete",
                            color = if (isBuiltInReset) MaterialTheme.colorScheme.onSurface else extraColors.expenseCoral
                        )
                    }
                }
            }

            // Live Preview Tile + Pill
            CrispCard(
                shape = RoundedCornerShape(18.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(13.dp),
                            color = previewColor.copy(alpha = if (extraColors.isDark) 0.16f else 0.14f),
                            border = BorderStroke(1.dp, previewColor.copy(alpha = 0.35f)),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = previewIcon,
                                    contentDescription = previewName,
                                    tint = previewColor,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = previewName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "PREVIEW",
                                style = MonoCodeStyle.copy(fontSize = 9.5.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = previewColor.copy(alpha = 0.15f),
                        border = BorderStroke(0.8.dp, previewColor.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = previewIcon,
                                contentDescription = null,
                                tint = previewColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = previewShort,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { input ->
                    val clipped = input.take(40)
                    name = clipped
                    if (!shortLabelTouched) {
                        shortLabel = clipped.trim().take(12)
                    }
                    errorMessage = null
                },
                label = { Text("Category name") },
                placeholder = { Text("e.g. Coffee Runs, Vet & Pet Care, Hobbies") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("category_name_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = shortLabel,
                    onValueChange = { input ->
                        shortLabelTouched = true
                        shortLabel = input.take(16)
                    },
                    label = { Text("Chip label") },
                    placeholder = { Text("Short") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("category_short_label_input")
                )
                OutlinedTextField(
                    value = budgetText,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isDigit() || it == '.' }
                        if (filtered.count { it == '.' } <= 1) {
                            budgetText = filtered
                        }
                    },
                    label = { Text("Monthly cap ($currencyCode)") },
                    prefix = { Text("${CurrencyFormatter.symbolFor(currencyCode)} ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("category_budget_input")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "COLOR",
                    style = MonoCodeStyle.copy(fontSize = 10.5.sp, letterSpacing = 0.7.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CustomCategoryColorPaletteHex.forEach { hex ->
                        val swatchColor = CategoryCatalog.parseColor(hex)
                        val isSelected = selectedColorHex.equals(hex, ignoreCase = true)
                        Surface(
                            onClick = {
                                haptics.tick()
                                selectedColorHex = hex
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
                                .testTag("category_color_${hex.removePrefix("#").lowercase()}")
                        ) {
                            Box(
                                modifier = Modifier.padding(4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = swatchColor,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    if (isSelected) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected color",
                                                tint = Color.White,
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

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "ICON",
                    style = MonoCodeStyle.copy(fontSize = 10.5.sp, letterSpacing = 0.7.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CategoryIconCatalog.options.forEach { option ->
                        val isSelected = selectedIconKey.equals(option.key, ignoreCase = true)
                        Surface(
                            onClick = {
                                haptics.tick()
                                selectedIconKey = option.key
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) {
                                previewColor.copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 0.8.dp,
                                color = if (isSelected) previewColor else extraColors.hairlineBorder
                            ),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("category_icon_${option.key}")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = option.icon,
                                    contentDescription = option.label,
                                    tint = if (isSelected) previewColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            val isOtherBuiltIn = existingCategory?.id == SpendingCategory.OTHER.name
            if (isOtherBuiltIn) {
                Text(
                    text = "Note: Other is the fallback category when custom categories are removed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = {
                    val cleanName = name.trim().take(40)
                    if (cleanName.isEmpty()) {
                        errorMessage = "Enter a category name."
                        return@Button
                    }
                    val cleanShort = shortLabel.trim().take(16).ifBlank { cleanName.take(12) }
                    val budgetCents = ((budgetText.toDoubleOrNull() ?: 0.0) * 100.0)
                        .roundToLong()
                        .coerceIn(0L, 1_000_000_000L)
                    haptics.confirm()
                    onSave(
                        existingCategory?.id,
                        cleanName,
                        cleanShort,
                        selectedIconKey,
                        selectedColorHex,
                        budgetCents,
                        existingCategory?.sortOrder ?: nextSortOrder
                    )
                    onDismiss()
                },
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .springPressScale()
                    .testTag("save_category_button")
            ) {
                Text(
                    text = if (existingCategory == null) "Create Category" else "Save Category",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
