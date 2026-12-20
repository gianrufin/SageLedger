package com.example.data.categorization

import android.util.Log
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryDisplayInfo
import com.example.data.model.MerchantRule
import com.example.data.model.SpendingCategory
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

data class CategorizationResult(
    val categoryId: String,
    val usedAiFallback: Boolean
)

class MerchantCategorizer {

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        categoryIds: List<String>
    ): GenerativeModel {
        val enumValues = categoryIds.distinct().ifEmpty { SpendingCategory.entries.map { it.name } }
        val schema = Schema.obj(
            properties = mapOf(
                "category" to Schema.enumeration(
                    values = enumValues,
                    description = "Best matching spending category ID for the store or merchant"
                )
            )
        )
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )
    }

    fun categorizeLocal(
        merchant: String,
        rawSnippet: String? = null,
        userRules: List<MerchantRule> = emptyList(),
        categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories()
    ): String? {
        val normalizedMerchant = merchant.lowercase(Locale.US).trim()
        val combined = "$normalizedMerchant ${rawSnippet.orEmpty().lowercase(Locale.US)}"
        val activeIds = categories.map { it.id }.toSet()

        // 1. User-learned overrides take highest precedence (longest keyword first)
        val matchedUserRule = userRules
            .sortedByDescending { it.merchantKeyword.length }
            .firstOrNull { rule ->
                val kw = rule.merchantKeyword.lowercase(Locale.US).trim()
                kw.isNotEmpty() && normalizedMerchant.contains(kw)
            }
        if (matchedUserRule != null) {
            val resolvedId = CategoryCatalog.resolveFromList(matchedUserRule.category, categories).id
            return resolvedId
        }

        // 2. Match custom category names/labels directly if merchant text clearly mentions them
        val customMatch = categories
            .filter { !it.isBuiltIn }
            .firstOrNull { custom ->
                val name = custom.displayName.lowercase(Locale.US).trim()
                val short = custom.shortLabel.lowercase(Locale.US).trim()
                (name.length >= 3 && combined.contains(name)) ||
                    (short.length >= 3 && combined.contains(short))
            }
        if (customMatch != null) {
            return customMatch.id
        }

        // 3. Deterministic store dictionary rules for expanded built-in categories
        for ((category, keywords) in builtInCategoryRules) {
            if (keywords.any { combined.contains(it) }) {
                return if (category.name in activeIds) category.name else SpendingCategory.OTHER.name
            }
        }
        return null
    }

    suspend fun categorizeWithFallback(
        merchant: String,
        rawSnippet: String? = null,
        userRules: List<MerchantRule> = emptyList(),
        categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories()
    ): CategorizationResult {
        categorizeLocal(merchant, rawSnippet, userRules, categories)?.let { matchedId ->
            return CategorizationResult(categoryId = matchedId, usedAiFallback = false)
        }

        val activeIds = categories.map { it.id }.distinct()
        val prompt = buildString {
            append("Classify this purchase merchant into exactly one spending category ID.\n")
            append("Merchant: ").append(merchant.trim()).append("\n")
            if (!rawSnippet.isNullOrBlank()) {
                append("Alert context: ").append(rawSnippet.take(200)).append("\n")
            }
            append("Available categories:\n")
            categories.forEach { cat ->
                append("- ").append(cat.id).append(" (").append(cat.displayName).append(")\n")
            }
        }

        return try {
            val primaryModel by lazy {
                buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, activeIds)
            }
            val fallbackModel by lazy {
                buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, activeIds)
            }

            val rawJson = runWithFallback(primaryModel, fallbackModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            if (rawJson.isNotBlank()) {
                val json = JSONObject(rawJson)
                val catId = json.optString("category", SpendingCategory.OTHER.name)
                val resolved = CategoryCatalog.resolveFromList(catId, categories).id
                CategorizationResult(categoryId = resolved, usedAiFallback = true)
            } else {
                CategorizationResult(categoryId = SpendingCategory.OTHER.name, usedAiFallback = false)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI fallback categorization timed out for merchant '$merchant'", e)
            CategorizationResult(categoryId = SpendingCategory.OTHER.name, usedAiFallback = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI fallback categorization failed for merchant '$merchant'", e)
            CategorizationResult(categoryId = SpendingCategory.OTHER.name, usedAiFallback = false)
        }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    companion object {
        private const val TAG = "MerchantCategorizer"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )

        private val builtInCategoryRules: List<Pair<SpendingCategory, List<String>>> = listOf(
            SpendingCategory.CONVENIENCE to listOf(
                "7-eleven", "7 eleven", "7eleven", "ministop", "uncle john", "familymart",
                "lawson", "circle k", "wawa", "sheetz", "alfamart", "convenience", "mini mart",
                "minimart", "quick stop", "am pm", "ampm"
            ),
            SpendingCategory.SUBSCRIPTIONS to listOf(
                "netflix", "spotify", "icloud", "google one", "youtube premium", "disney+",
                "disney plus", "hbo max", "prime video", "apple music", "playstation plus",
                "xbox game pass", "patreon", "substack", "chatgpt", "notion", "adobe",
                "microsoft 365", "dropbox", "subscription"
            ),
            SpendingCategory.ENTERTAINMENT to listOf(
                "cinema", "imax", "sm cinema", "ayala cinema", "amc ", "regal ", "movie",
                "ticketmaster", "steam", "nintendo", "playstation", "xbox", "bowling",
                "arcade", "timezone", "concert", "theater", "museum", "theme park", "karaoke"
            ),
            SpendingCategory.PETS to listOf(
                "pet express", "petco", "petsmart", "chewy", "vet ", "veterinary",
                "animal clinic", "pet shop", "pet grooming", "bow & wow", "pet warehouse"
            ),
            SpendingCategory.HEALTH to listOf(
                "mercury drug", "watsons", "southstar drug", "generika", "cvs", "walgreens",
                "hospital", "clinic", "dental", "dentist", "optical", "eye care",
                "pharmacy", "drugstore", "vitamin", "gnc", "anytime fitness", "gold's gym", "gym"
            ),
            SpendingCategory.PERSONAL_CARE to listOf(
                "salon", "barber", "barbershop", "spa ", "massage", "facial", "nail ",
                "manicure", "pedicure", "sephora", "ulta", "skincare", "lush", "bench fix", "david's salon"
            ),
            SpendingCategory.EDUCATION to listOf(
                "national book store", "fully booked", "kinokuniya", "barnes & noble",
                "coursera", "udemy", "tuition", "university", "college", "school", "bookstore",
                "audible", "kindle"
            ),
            SpendingCategory.GIFTS to listOf(
                "flowerstore", "flowers", "florist", "gift shop", "hallmark", "papemelroti",
                "party city", "greeting card", "donation", "charity"
            ),
            SpendingCategory.GADGETS to listOf(
                "apple store", "apple.com", "best buy", "samsung", "sony", "lenovo",
                "power mac", "beyond the box", "digital walker", "octagon", "micro center",
                "b&h", "newegg", "xiaomi", "abenson", "datablitz", "itech", "gadget",
                "electronics", "computer", "pc express", "cyberzone", "logitech", "anker"
            ),
            SpendingCategory.TRANSPORT_FUEL to listOf(
                "shell", "petron", "caltex", "chevron", "exxon", "mobil", "bp ", "cleanfuel",
                "seaoil", "phoenix", "unioil", "gas station", "fuel", "petrol", "diesel",
                "toll", "easytrip", "autosweep", "ez-pass", "ezpass", "fastrak", "sunpass",
                "uber", "lyft", "grab ", "angkas", "joyride", "metro", "mrt", "lrt",
                "transit", "parking", "valet", "airline", "skyway", "nlex", "slex"
            ),
            SpendingCategory.GROCERIES to listOf(
                "trader joe", "whole foods", "walmart", "target", "costco", "aldi", "kroger",
                "safeway", "publix", "wegmans", "sm supermarket", "sm hypermarket",
                "robinsons supermarket", "puregold", "landers", "s&r", "marketplace",
                "rustan's", "supermarket", "grocery", "groceries", "fresh market"
            ),
            SpendingCategory.FOOD to listOf(
                "jollibee", "mcdonald", "kfc", "burger king", "wendy", "popeyes", "chowking",
                "mang inasal", "greenwich", "shake shack", "chipotle", "subway", "taco bell",
                "chick-fil-a", "panda express", "starbucks", "coffee", "cafe", "bistro",
                "ramen", "sushi", "pizza", "bakery", "bakeshop", "grill", "kitchen",
                "diner", "restaurant", "eatery", "grabfood", "foodpanda", "doordash",
                "ubereats", "deliveroo", "tim hortons", "dunkin", "bo's coffee", "pickup coffee"
            ),
            SpendingCategory.UTILITIES to listOf(
                "electric", "meralco", "water", "maynilad", "manila water", "internet",
                "fiber", "converge", "pldt", "globe", "smart", "verizon", "at&t", "t-mobile",
                "comcast", "xfinity", "insurance", "utility", "bill", "power"
            ),
            SpendingCategory.SHOPPING to listOf(
                "amazon", "shopee", "lazada", "uniqlo", "zara", "h&m", "nike", "adidas",
                "ikea", "decathlon", "department store", "boutique", "apparel", "mall"
            )
        )
    }
}
