package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.CatConvenienceColor
import com.example.ui.theme.CatEducationColor
import com.example.ui.theme.CatEntertainmentColor
import com.example.ui.theme.CatFoodColor
import com.example.ui.theme.CatGadgetsColor
import com.example.ui.theme.CatGiftsColor
import com.example.ui.theme.CatGroceriesColor
import com.example.ui.theme.CatHealthColor
import com.example.ui.theme.CatOtherColor
import com.example.ui.theme.CatPersonalCareColor
import com.example.ui.theme.CatPetsColor
import com.example.ui.theme.CatShoppingColor
import com.example.ui.theme.CatSubscriptionsColor
import com.example.ui.theme.CatTransportColor
import com.example.ui.theme.CatUtilitiesColor
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Locale

enum class SpendingCategory(
    val displayName: String,
    val shortLabel: String,
    val chartColor: Color,
    val defaultColorHex: String,
    val defaultIconKey: String,
    val defaultBudgetCents: Long
) {
    FOOD("Food & Dining", "Food", CatFoodColor, "#F97316", "restaurant", 45_000L),
    GROCERIES("Groceries", "Groceries", CatGroceriesColor, "#0EA5E9", "grocery", 50_000L),
    TRANSPORT_FUEL("Fuel, Transpo & Tolls", "Transpo", CatTransportColor, "#22C55E", "car", 30_000L),
    CONVENIENCE("Convenience Stores", "Convenience", CatConvenienceColor, "#14B8A6", "convenience", 15_000L),
    ENTERTAINMENT("Entertainment", "Fun", CatEntertainmentColor, "#8B5CF6", "movie", 20_000L),
    PETS("Pets & Vet", "Pets", CatPetsColor, "#10B981", "pets", 15_000L),
    HEALTH("Health & Wellness", "Health", CatHealthColor, "#EF4444", "health", 20_000L),
    SUBSCRIPTIONS("Subscriptions", "Subs", CatSubscriptionsColor, "#3B82F6", "subscriptions", 15_000L),
    PERSONAL_CARE("Personal Care", "Care", CatPersonalCareColor, "#F43F5E", "spa", 15_000L),
    EDUCATION("Education & Books", "Learn", CatEducationColor, "#06B6D4", "school", 15_000L),
    GIFTS("Gifts & Celebrations", "Gifts", CatGiftsColor, "#D946EF", "gift", 15_000L),
    GADGETS("Gadgets & Tech", "Gadgets", CatGadgetsColor, "#6366F1", "devices", 25_000L),
    UTILITIES("Bills & Utilities", "Bills", CatUtilitiesColor, "#EAB308", "bolt", 35_000L),
    SHOPPING("Shopping", "Shopping", CatShoppingColor, "#EC4899", "shopping", 25_000L),
    OTHER("Other", "Other", CatOtherColor, "#64748B", "receipt", 15_000L);

    fun toDisplayInfo(): CategoryDisplayInfo = CategoryDisplayInfo(
        id = name,
        displayName = displayName,
        shortLabel = shortLabel,
        iconKey = defaultIconKey,
        color = chartColor,
        colorHex = defaultColorHex,
        defaultBudgetCents = defaultBudgetCents,
        isBuiltIn = true,
        hasOverride = false,
        sortOrder = ordinal
    )

    companion object {
        fun fromRaw(raw: String?): SpendingCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OTHER
    }
}

@Keep
@IgnoreExtraProperties
data class CustomCategory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val shortLabel: String = "",
    val iconKey: String = "star",
    val colorHex: String = "#64748B",
    val defaultBudgetCents: Long = 15_000L,
    val builtInOverride: Boolean = false,
    val sortOrder: Int = 100,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val cleanName = name.trim().take(40).ifBlank { "Custom" }
        val cleanShort = shortLabel.trim().take(16).ifBlank { cleanName.take(12) }
        return mapOf(
            "userId" to ownerUid,
            "name" to cleanName,
            "shortLabel" to cleanShort,
            "iconKey" to iconKey.trim().take(40).ifBlank { "star" },
            "colorHex" to CategoryCatalog.normalizeColorHex(colorHex),
            "defaultBudgetCents" to defaultBudgetCents.coerceIn(0L, 1_000_000_000L),
            "builtInOverride" to builtInOverride,
            "sortOrder" to sortOrder.coerceIn(0, 10_000),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

data class CategoryDisplayInfo(
    val id: String,
    val displayName: String,
    val shortLabel: String,
    val iconKey: String,
    val color: Color,
    val colorHex: String,
    val defaultBudgetCents: Long,
    val isBuiltIn: Boolean,
    val hasOverride: Boolean,
    val sortOrder: Int
)

object CategoryCatalog {
    private val validCategoryIdRegex = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
    private val validHexRegex = Regex("^#[0-9A-Fa-f]{6}$")

    fun isValidCategoryId(raw: String): Boolean = validCategoryIdRegex.matches(raw.trim())

    fun sanitizeCategoryId(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty()) return SpendingCategory.OTHER.name
        val builtIn = SpendingCategory.entries.firstOrNull { it.name.equals(clean, ignoreCase = true) }
        if (builtIn != null) return builtIn.name
        return if (validCategoryIdRegex.matches(clean)) clean else SpendingCategory.OTHER.name
    }

    fun normalizeColorHex(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (validHexRegex.matches(trimmed)) {
            trimmed.uppercase(Locale.US)
        } else {
            "#64748B"
        }
    }

    fun parseColor(colorHex: String, fallback: Color = CatOtherColor): Color {
        val clean = colorHex.trim()
        if (!validHexRegex.matches(clean)) return fallback
        return runCatching {
            val rgb = clean.removePrefix("#").toLong(16)
            Color(0xFF000000L or rgb)
        }.getOrDefault(fallback)
    }

    fun defaultCategories(): List<CategoryDisplayInfo> =
        SpendingCategory.entries.map { it.toDisplayInfo() }

    fun merge(customCategories: List<CustomCategory>): List<CategoryDisplayInfo> {
        val customById = customCategories.associateBy { it.id }
        val builtInMerged = SpendingCategory.entries.map { builtIn ->
            val override = customById[builtIn.name]
            if (override != null) {
                val safeHex = normalizeColorHex(override.colorHex)
                CategoryDisplayInfo(
                    id = builtIn.name,
                    displayName = override.name.trim().ifBlank { builtIn.displayName },
                    shortLabel = override.shortLabel.trim().ifBlank { builtIn.shortLabel },
                    iconKey = override.iconKey.trim().ifBlank { builtIn.defaultIconKey },
                    color = parseColor(safeHex, builtIn.chartColor),
                    colorHex = safeHex,
                    defaultBudgetCents = override.defaultBudgetCents.coerceAtLeast(0L),
                    isBuiltIn = true,
                    hasOverride = true,
                    sortOrder = override.sortOrder
                )
            } else {
                builtIn.toDisplayInfo()
            }
        }
        val builtInIds = SpendingCategory.entries.map { it.name }.toSet()
        val extraCustom = customCategories
            .filter { it.id.isNotBlank() && it.id !in builtInIds }
            .map { cat ->
                val safeHex = normalizeColorHex(cat.colorHex)
                val safeName = cat.name.trim().ifBlank { cat.id }
                val safeShort = cat.shortLabel.trim().ifBlank { safeName.take(12) }
                CategoryDisplayInfo(
                    id = cat.id,
                    displayName = safeName,
                    shortLabel = safeShort,
                    iconKey = cat.iconKey.trim().ifBlank { "star" },
                    color = parseColor(safeHex),
                    colorHex = safeHex,
                    defaultBudgetCents = cat.defaultBudgetCents.coerceAtLeast(0L),
                    isBuiltIn = false,
                    hasOverride = false,
                    sortOrder = cat.sortOrder
                )
            }

        val combined = builtInMerged.filter { it.id != SpendingCategory.OTHER.name } +
            extraCustom +
            builtInMerged.filter { it.id == SpendingCategory.OTHER.name }
        return combined.sortedWith(
            compareBy<CategoryDisplayInfo> { it.id == SpendingCategory.OTHER.name }
                .thenBy { it.sortOrder }
                .thenBy { it.displayName.lowercase(Locale.US) }
        )
    }

    fun resolve(
        categoryId: String?,
        customCategories: List<CustomCategory> = emptyList()
    ): CategoryDisplayInfo {
        val merged = if (customCategories.isEmpty()) defaultCategories() else merge(customCategories)
        return resolveFromList(categoryId, merged)
    }

    fun resolveFromList(
        categoryId: String?,
        categories: List<CategoryDisplayInfo>
    ): CategoryDisplayInfo {
        val raw = categoryId?.trim().orEmpty()
        if (raw.isNotEmpty()) {
            categories.firstOrNull { it.id.equals(raw, ignoreCase = true) }?.let { return it }
            SpendingCategory.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }?.let {
                return it.toDisplayInfo()
            }
        }
        return categories.firstOrNull { it.id == SpendingCategory.OTHER.name }
            ?: SpendingCategory.OTHER.toDisplayInfo()
    }

    fun generateCustomCategoryId(name: String, nowMillis: Long = System.currentTimeMillis()): String {
        val slug = name.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .take(24)
            .ifBlank { "custom" }
        val suffix = (nowMillis % 100_000L).toString(36)
        return "cat_${slug}_$suffix".take(64)
    }
}

enum class PaymentSource(val displayName: String, val shortLabel: String) {
    GOOGLE_PAY("Google Pay", "GPay"),
    E_WALLET("E-Wallet", "E-Wallet"),
    CREDIT_CARD("Credit Card", "Card"),
    SMS_ALERT("SMS Alert", "SMS"),
    CASH("Cash", "Cash"),
    MANUAL("Manual Entry", "Manual");

    companion object {
        fun fromRaw(raw: String?): PaymentSource =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MANUAL
    }
}

enum class ThemeModePreference(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromRaw(raw: String?): ThemeModePreference =
            entries.firstOrNull { it.name == raw } ?: SYSTEM
    }
}

enum class AccentThemePalette(val displayName: String) {
    SAGE_EMERALD("Sage Emerald"),
    OCEAN_COBALT("Ocean Cobalt"),
    DEEP_TEAL("Deep Teal"),
    SLATE_INDIGO("Slate Indigo"),
    WARM_TERRACOTTA("Warm Terracotta");

    companion object {
        fun fromRaw(raw: String?): AccentThemePalette =
            entries.firstOrNull { it.name == raw } ?: SAGE_EMERALD
    }
}

enum class ReportPeriod(val label: String) {
    DAY("Day"),
    WEEK("Week"),
    MONTH("Month"),
    YEAR("Year"),
    CUSTOM("Period")
}

sealed interface ReportTripFilter {
    data object ExcludeTrips : ReportTripFilter
    data object IncludeAllTrips : ReportTripFilter
    data class SpecificTrip(val tripId: String) : ReportTripFilter
}

@Keep
@IgnoreExtraProperties
data class SpendingTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val merchant: String = "",
    val amountCents: Long = 0L,
    val category: String = SpendingCategory.OTHER.name,
    val paymentSource: String = PaymentSource.MANUAL.name,
    val note: String = "",
    val rawSnippet: String? = null,
    val tripId: String? = null,
    val occurredAtMillis: Long = 0L,
    val needsReview: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: SpendingCategory
        get() = SpendingCategory.fromRaw(category)

    val paymentSourceEnum: PaymentSource
        get() = PaymentSource.fromRaw(paymentSource)

    fun toCreateMap(ownerUid: String): Map<String, Any> {
        val base = mutableMapOf<String, Any?>(
            "userId" to ownerUid,
            "merchant" to merchant.trim().take(120),
            "amountCents" to amountCents,
            "category" to CategoryCatalog.sanitizeCategoryId(category),
            "paymentSource" to PaymentSource.fromRaw(paymentSource).name,
            "note" to note.trim().take(300),
            "rawSnippet" to rawSnippet?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
            "tripId" to tripId?.trim()?.take(128)?.takeIf { it.isNotEmpty() },
            "occurredAtMillis" to occurredAtMillis,
            "needsReview" to needsReview,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return base.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class Trip(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val startDateMillis: Long = 0L,
    val endDateMillis: Long = 0L,
    val budgetCents: Long = 0L,
    val currencyCode: String = "PHP",
    val exchangeRateToHome: Double = 1.0,
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "name" to name.trim().take(80),
        "startDateMillis" to startDateMillis,
        "endDateMillis" to endDateMillis,
        "budgetCents" to budgetCents.coerceIn(0L, 10_000_000_000L),
        "currencyCode" to currencyCode.uppercase(Locale.US),
        "exchangeRateToHome" to exchangeRateToHome.coerceIn(0.0001, 100_000.0),
        "note" to note.trim().take(200),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class CategoryBudget(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = SpendingCategory.OTHER.name,
    val monthlyLimitCents: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: SpendingCategory
        get() = SpendingCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class RecurringPreset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val label: String = "",
    val merchant: String = "",
    val amountCents: Long = 0L,
    val category: String = SpendingCategory.OTHER.name,
    val paymentSource: String = PaymentSource.GOOGLE_PAY.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: SpendingCategory
        get() = SpendingCategory.fromRaw(category)

    val paymentSourceEnum: PaymentSource
        get() = PaymentSource.fromRaw(paymentSource)
}

@Keep
@IgnoreExtraProperties
data class MerchantRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val merchantKeyword: String = "",
    val category: String = SpendingCategory.OTHER.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: SpendingCategory
        get() = SpendingCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class UserFinanceSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val monthlyIncomeCents: Long = 400_000L,
    val monthlyBudgetCents: Long = 240_000L,
    val currencyCode: String = "PHP",
    val githubRepo: String = "",
    val activeTripId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class SavingsProjection(
    val daysInMonth: Int,
    val currentDayOfMonth: Int,
    val spentToDateCents: Long,
    val projectedMonthEndSpendCents: Long,
    val monthlyIncomeCents: Long,
    val monthlyBudgetCents: Long,
    val projectedSavingsCents: Long,
    val actualCumulativeDailyCents: List<Long>,
    val projectedDailyCents: List<Long>,
    val remainingDaysInMonth: Int = (daysInMonth - currentDayOfMonth + 1).coerceAtLeast(1),
    val dailyAllowanceCents: Long = 0L,
    val noSpendDaysThisMonth: Int = 0
)

data class TrendBucket(
    val label: String,
    val amountCents: Long
)

data class CategoryBreakdownItem(
    val categoryInfo: CategoryDisplayInfo,
    val spentCents: Long,
    val budgetCents: Long,
    val shareFraction: Float,
    val transactionCount: Int
) {
    val categoryId: String get() = categoryInfo.id
}

data class MerchantTotalItem(
    val merchant: String,
    val totalCents: Long,
    val count: Int,
    val primaryCategory: CategoryDisplayInfo
)

data class PaymentSourceBreakdown(
    val source: PaymentSource,
    val totalCents: Long,
    val shareFraction: Float
)

data class PeriodReportData(
    val periodLabel: String,
    val totalSpentCents: Long,
    val transactionCount: Int,
    val averagePerTransactionCents: Long,
    val trendBuckets: List<TrendBucket>,
    val categoryBreakdown: List<CategoryBreakdownItem>,
    val topMerchants: List<MerchantTotalItem>,
    val paymentSources: List<PaymentSourceBreakdown>,
    val currencyCode: String = "PHP",
    val includesConvertedTrips: Boolean = false,
    val filteredTransactions: List<SpendingTransaction> = emptyList()
)

data class TripSummary(
    val trip: Trip,
    val transactions: List<SpendingTransaction>,
    val totalSpentCents: Long,
    val homeEquivalentSpentCents: Long,
    val daysElapsed: Int,
    val plannedDays: Int?,
    val dailyBurnCents: Long,
    val categoryBreakdown: List<CategoryBreakdownItem>,
    val paymentSources: List<PaymentSourceBreakdown>,
    val isActive: Boolean
)

data class GitHubReleaseNotice(
    val tagName: String,
    val releaseName: String,
    val notes: String,
    val htmlUrl: String
)
