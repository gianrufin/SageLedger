package com.example.data.categorization

import com.example.data.model.PaymentSource
import java.util.Locale
import kotlin.math.roundToLong

data class ParsedPurchase(
    val merchant: String,
    val amountCents: Long,
    val paymentSource: PaymentSource,
    val rawSnippet: String
)

sealed interface ParseEvaluationResult {
    data class Matched(
        val purchase: ParsedPurchase,
        val sourceLabel: String
    ) : ParseEvaluationResult

    data class Ignored(
        val reason: String,
        val sourceLabel: String
    ) : ParseEvaluationResult
}

object PurchaseNotificationParser {

    private val walletPackages = setOf(
        "com.google.android.apps.walletnfcrel",
        "com.google.android.apps.nbu.paisa.user"
    )

    private val eWalletPackages = setOf(
        "com.globe.gcash.android",
        "com.paymaya",
        "com.grabtaxi.passenger",
        "com.shopee.ph",
        "com.paypal.android.p2pmobile",
        "com.venmo",
        "com.squareup.cash",
        "ph.coins.wallet",
        "ph.gotyme.app",
        "ph.seabank.seabank",
        "com.cimb.ph",
        "ph.tonik.mobile"
    )

    private val bankPackages = setOf(
        "com.bpi.ng.app",
        "com.bpi.ng.mobile",
        "ph.com.bdo.retail",
        "com.bdo.pay",
        "com.unionbankph.online",
        "ph.com.metrobank.mcc.mbonline",
        "com.metrobank.online",
        "com.rcbc.diskartech",
        "com.rcbc.online",
        "com.securitybank.bbx",
        "com.landbank.mobilebanking",
        "com.pnb.mobile",
        "com.chinabank.mobile",
        "com.eastwestbanker.ewmobile",
        "com.chase.sig.android"
    )

    private val packageLabels = mapOf(
        "com.google.android.apps.walletnfcrel" to "Google Wallet",
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.globe.gcash.android" to "GCash",
        "com.paymaya" to "Maya",
        "com.grabtaxi.passenger" to "GrabPay",
        "com.shopee.ph" to "ShopeePay",
        "com.paypal.android.p2pmobile" to "PayPal",
        "com.venmo" to "Venmo",
        "com.squareup.cash" to "Cash App",
        "ph.coins.wallet" to "Coins.ph",
        "ph.gotyme.app" to "GoTyme",
        "ph.seabank.seabank" to "SeaBank",
        "com.cimb.ph" to "CIMB",
        "ph.tonik.mobile" to "Tonik",
        "com.bpi.ng.app" to "BPI",
        "com.bpi.ng.mobile" to "BPI",
        "ph.com.bdo.retail" to "BDO",
        "com.bdo.pay" to "BDO Pay",
        "com.unionbankph.online" to "UnionBank",
        "ph.com.metrobank.mcc.mbonline" to "Metrobank",
        "com.metrobank.online" to "Metrobank",
        "com.rcbc.diskartech" to "RCBC DiskarTech",
        "com.rcbc.online" to "RCBC",
        "com.securitybank.bbx" to "Security Bank",
        "com.landbank.mobilebanking" to "Landbank",
        "com.pnb.mobile" to "PNB",
        "com.chinabank.mobile" to "Chinabank",
        "com.eastwestbanker.ewmobile" to "EastWest",
        "com.chase.sig.android" to "Chase",
        "com.google.android.apps.messaging" to "Messages",
        "com.samsung.android.messaging" to "Samsung Messages",
        "com.android.mms" to "SMS"
    )

    private val eWalletKeywords = listOf(
        "gcash", "paymaya", "maya", "grabpay", "shopeepay", "paypal",
        "venmo", "cash app", "coins.ph", "gotyme", "seabank", "cimb", "tonik",
        "e-wallet", "ewallet", "qrph", "qr ph"
    )

    private val bankKeywords = listOf(
        "bpi", "bdo", "unionbank", "metrobank", "rcbc", "security bank",
        "landbank", "pnb", "chinabank", "eastwest", "instapay", "pesonet"
    )

    private val smsPackages = setOf(
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms"
    )

    private val ignoreKeywords = listOf(
        "otp", "one-time password", "one time pin", "verification code", "security code",
        "login code", "2fa", "declined", "failed", "unsuccessful", "refunded",
        "credited to your", "salary credited", "deposit received", "promo", "voucher",
        "cashback earned", "statement ready", "due date", "minimum payment",
        "you received", "you have received", "received php", "received ₱", "received p",
        "cash in", "cash-in", "incoming transfer", "deposited to your",
        "transfer received", "fund transfer received", "money received",
        "load received", "added to your", "rewards points"
    )

    private val spendSignalKeywords = listOf(
        "spent", "paid", "you paid", "purchase", "purchased", "charged", "charge",
        "payment", "successful payment", "payment successful", "bills payment",
        "pay bills", "buy load", "debited", "debit", "transaction", "transferred",
        "tap", "tapped", "google pay", "google wallet", "card ending", "credit card",
        "debit card", "visa", "mastercard", "amex", "pos", "approved", "used for",
        "used at", "authorized", "sent", "you have sent", "you sent", "qrph", "qr ph",
        "instapay", "pesonet", "billed"
    )

    private val amountRegex = Regex(
        """(?i)(?:USD|PHP|EUR|GBP|SGD|AUD|CAD|JPY|Php|[$₱€£¥])\s*([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)"""
    )

    private val postCurrencyAmountRegex = Regex(
        """(?i)([0-9]{1,3}(?:,[0-9]{3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)\s*(?:USD|PHP|EUR|GBP|SGD|AUD|CAD|pesos?)"""
    )

    private val merchantPatterns = listOf(
        Regex("""(?i)\b(?:successful\s+)?payment\s+to\s+([A-Za-z0-9&'.,\-/# ]{2,45}?)(?:\s+(?:on|for|using|via|with|ref|reference|was|is|balance|avail|thru|through)\b|[.!?\n•|]|$)"""),
        Regex("""(?i)\b(?:billed\s+by|merchant:?|store:?)\s+([A-Za-z0-9&'.,\-/# ]{2,45}?)(?:\s+(?:on|for|using|via|with|card|ending|ref|was|is|balance|avail)\b|[.!?\n•|]|$)"""),
        Regex("""(?i)\b(?:at|to|from)\s+([A-Za-z0-9&'.,\-/# ]{2,45}?)(?:\s+(?:on|for|using|via|with|card|ending|ref|reference|was|is|balance|avail|thru|through)\b|[.!?\n•|]|$)"""),
        Regex("""(?i)\bpaid\s+([A-Za-z0-9&'.,\-/# ]{2,40}?)\s+(?:[$₱€£¥]|USD|PHP|EUR|GBP)"""),
        Regex("""(?i)^([A-Za-z0-9&'.,\-/# ]{2,40}?)\s*[-•|]\s*(?:[$₱€£¥]|USD|PHP|EUR|GBP)""")
    )

    fun sourceLabelForPackage(packageName: String): String {
        val exact = packageLabels[packageName]
        if (exact != null) return exact
        val lower = packageName.lowercase(Locale.US)
        return when {
            lower.contains("gcash") -> "GCash"
            lower.contains("maya") -> "Maya"
            lower.contains("gotyme") -> "GoTyme"
            lower.contains("seabank") -> "SeaBank"
            lower.contains("bpi") -> "BPI"
            lower.contains("bdo") -> "BDO"
            lower.contains("unionbank") -> "UnionBank"
            lower.contains("metrobank") -> "Metrobank"
            lower.contains("rcbc") -> "RCBC"
            lower.contains("securitybank") -> "Security Bank"
            lower.contains("landbank") -> "Landbank"
            lower.contains("grab") -> "GrabPay"
            lower.contains("shopee") -> "ShopeePay"
            lower.contains("wallet") -> "Google Wallet"
            lower.contains("messaging") || lower.contains("mms") || lower.contains("sms") -> "SMS"
            packageName.isBlank() -> "Manual Text"
            else -> packageName.substringAfterLast('.').replaceFirstChar { it.titlecase(Locale.US) }
        }
    }

    fun isKnownFinancialPackage(packageName: String): Boolean {
        return packageName in walletPackages ||
            packageName in eWalletPackages ||
            packageName in bankPackages ||
            packageName in smsPackages
    }

    fun parseNotification(
        packageName: String,
        title: String,
        body: String
    ): ParsedPurchase? {
        return (evaluateNotification(packageName, title, body) as? ParseEvaluationResult.Matched)?.purchase
    }

    fun evaluateNotification(
        packageName: String,
        title: String,
        body: String
    ): ParseEvaluationResult {
        val sourceLabel = sourceLabelForPackage(packageName)
        val combined = listOf(title.trim(), body.trim())
            .filter { it.isNotBlank() }
            .joinToString(" — ")
        if (combined.isBlank()) {
            return ParseEvaluationResult.Ignored("Empty notification text", sourceLabel)
        }

        val lower = combined.lowercase(Locale.US)
        val matchedIgnore = ignoreKeywords.firstOrNull { lower.contains(it) }
        if (matchedIgnore != null) {
            return ParseEvaluationResult.Ignored("Filtered non-spend alert (\"$matchedIgnore\")", sourceLabel)
        }

        val isWalletPkg = packageName in walletPackages
        val isEWalletPkg = packageName in eWalletPackages
        val isBankPkg = packageName in bankPackages
        val isSmsPkg = packageName in smsPackages
        val hasSpendSignal = spendSignalKeywords.any { lower.contains(it) }

        if (!isWalletPkg && !isEWalletPkg && !isBankPkg && !hasSpendSignal) {
            return ParseEvaluationResult.Ignored("No purchase keyword detected", sourceLabel)
        }

        val amountCents = extractAmountCents(combined)
            ?: return ParseEvaluationResult.Ignored("No currency amount found", sourceLabel)
        if (amountCents <= 0L) {
            return ParseEvaluationResult.Ignored("Amount must be greater than zero", sourceLabel)
        }

        val merchant = extractMerchant(title, body, isWalletPkg || isEWalletPkg || isBankPkg)
            ?.takeIf { it.isNotBlank() }
            ?: "Unknown Store"

        val source = resolvePaymentSource(
            lower = lower,
            isWalletPkg = isWalletPkg,
            isEWalletPkg = isEWalletPkg,
            isBankPkg = isBankPkg,
            isSmsPkg = isSmsPkg
        )

        val inferredSourceLabel = when {
            packageName.isNotBlank() -> sourceLabel
            lower.contains("gcash") -> "GCash"
            lower.contains("maya") -> "Maya"
            lower.contains("gotyme") -> "GoTyme"
            lower.contains("seabank") -> "SeaBank"
            lower.contains("bpi") -> "BPI"
            lower.contains("bdo") -> "BDO"
            lower.contains("unionbank") -> "UnionBank"
            lower.contains("metrobank") -> "Metrobank"
            else -> source.displayName
        }

        return ParseEvaluationResult.Matched(
            purchase = ParsedPurchase(
                merchant = merchant.take(120),
                amountCents = amountCents,
                paymentSource = source,
                rawSnippet = combined.take(500)
            ),
            sourceLabel = inferredSourceLabel
        )
    }

    fun parseRawText(snippet: String): ParsedPurchase? {
        return (evaluateRawText(snippet) as? ParseEvaluationResult.Matched)?.purchase
    }

    fun evaluateRawText(snippet: String): ParseEvaluationResult {
        val trimmed = snippet.trim()
        if (trimmed.isBlank()) {
            return ParseEvaluationResult.Ignored("Paste a notification or SMS first", "Test Input")
        }
        val lower = trimmed.lowercase(Locale.US)
        val matchedIgnore = ignoreKeywords.firstOrNull { lower.contains(it) }
        if (matchedIgnore != null) {
            return ParseEvaluationResult.Ignored("Filtered non-spend alert (\"$matchedIgnore\")", "Test Input")
        }
        val amountCents = extractAmountCents(trimmed)
            ?: return ParseEvaluationResult.Ignored("No currency amount found (e.g. PHP 250.00 or ₱250)", "Test Input")
        if (amountCents <= 0L) {
            return ParseEvaluationResult.Ignored("Amount must be greater than zero", "Test Input")
        }
        val merchant = extractMerchant("", trimmed, isWalletPkg = false) ?: "Store Purchase"
        val source = resolvePaymentSource(
            lower = lower,
            isWalletPkg = false,
            isEWalletPkg = false,
            isBankPkg = bankKeywords.any { lower.contains(it) },
            isSmsPkg = true
        )
        val label = when {
            lower.contains("gcash") -> "GCash"
            lower.contains("maya") -> "Maya"
            lower.contains("gotyme") -> "GoTyme"
            lower.contains("seabank") -> "SeaBank"
            lower.contains("bpi") -> "BPI"
            lower.contains("bdo") -> "BDO"
            lower.contains("unionbank") -> "UnionBank"
            lower.contains("metrobank") -> "Metrobank"
            else -> source.displayName
        }
        return ParseEvaluationResult.Matched(
            purchase = ParsedPurchase(
                merchant = merchant.take(120),
                amountCents = amountCents,
                paymentSource = source,
                rawSnippet = trimmed.take(500)
            ),
            sourceLabel = label
        )
    }

    private fun resolvePaymentSource(
        lower: String,
        isWalletPkg: Boolean,
        isEWalletPkg: Boolean,
        isBankPkg: Boolean,
        isSmsPkg: Boolean
    ): PaymentSource {
        return when {
            isEWalletPkg || eWalletKeywords.any { lower.contains(it) } -> PaymentSource.E_WALLET
            isWalletPkg || lower.contains("google pay") || lower.contains("google wallet") || lower.contains("gpay") ->
                PaymentSource.GOOGLE_PAY
            lower.contains("credit card") || lower.contains("debit card") || lower.contains("card ending") ||
                lower.contains("visa") || lower.contains("mastercard") || lower.contains("amex") ->
                PaymentSource.CREDIT_CARD
            isBankPkg || bankKeywords.any { lower.contains(it) } -> PaymentSource.CREDIT_CARD
            isSmsPkg -> PaymentSource.SMS_ALERT
            else -> PaymentSource.CREDIT_CARD
        }
    }

    private fun extractAmountCents(text: String): Long? {
        val match = amountRegex.find(text) ?: postCurrencyAmountRegex.find(text) ?: return null
        val numericStr = match.groupValues.getOrNull(1)?.replace(",", "") ?: return null
        val value = numericStr.toDoubleOrNull() ?: return null
        return (value * 100.0).roundToLong()
    }

    private fun extractMerchant(title: String, body: String, isWalletPkg: Boolean): String? {
        val combined = "$title $body".trim()
        for (pattern in merchantPatterns) {
            val match = pattern.find(combined)
            val candidate = match?.groupValues?.getOrNull(1)?.trim()
                ?.trimEnd('.', ',', '-', ':')
                ?.replace(Regex("\\s+"), " ")
            if (!candidate.isNullOrBlank() && !isGenericTitle(candidate)) {
                return candidate
            }
        }
        if (isWalletPkg && title.isNotBlank() && !isGenericTitle(title)) {
            return title.trim().take(60)
        }
        return null
    }

    private fun isGenericTitle(text: String): Boolean {
        val lower = text.trim().lowercase(Locale.US)
        return lower in setOf(
            "google wallet", "google pay", "wallet", "payment alert", "transaction alert",
            "card alert", "bank alert", "purchase alert", "new message", "sms", "messages",
            "gcash", "gcash payment", "maya", "paymaya", "maya payment", "bpi", "bdo",
            "bdo online", "bdo pay", "unionbank", "metrobank", "gotyme", "seabank",
            "successful payment", "payment successful", "instapay", "pesonet"
        )
    }
}
