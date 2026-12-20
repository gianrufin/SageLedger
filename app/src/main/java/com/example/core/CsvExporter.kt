package com.example.core

import android.content.Context
import android.net.Uri
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryDisplayInfo
import com.example.data.model.PeriodReportData
import com.example.data.model.ReportTripFilter
import com.example.data.model.SpendingTransaction
import com.example.data.model.Trip
import com.example.data.model.TripSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

object CsvExporter {

    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.US)

    fun buildReportCsv(
        report: PeriodReportData,
        trips: List<Trip>,
        homeCurrencyCode: String,
        categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories()
    ): String {
        val tripMap = trips.associateBy { it.id }
        return buildTransactionsCsv(
            transactions = report.filteredTransactions,
            tripMap = tripMap,
            homeCurrencyCode = homeCurrencyCode,
            categories = categories
        )
    }

    fun buildTripCsv(
        summary: TripSummary,
        homeCurrencyCode: String,
        categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories()
    ): String {
        val tripMap = mapOf(summary.trip.id to summary.trip)
        return buildTransactionsCsv(
            transactions = summary.transactions,
            tripMap = tripMap,
            homeCurrencyCode = homeCurrencyCode,
            categories = categories
        )
    }

    fun buildTransactionsCsv(
        transactions: List<SpendingTransaction>,
        tripMap: Map<String, Trip>,
        homeCurrencyCode: String,
        categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories()
    ): String {
        val sb = StringBuilder()
        sb.appendLine(
            "Date,Time,Merchant,Category,Payment Source,Amount,Currency,Home Amount,Home Currency,Trip,Status,Notes"
        )
        val sorted = transactions.sortedByDescending { it.occurredAtMillis }
        for (tx in sorted) {
            val trip = tx.tripId?.takeIf { it.isNotBlank() }?.let { tripMap[it] }
            val txCurrency = trip?.currencyCode ?: homeCurrencyCode
            val homeAmountCents = if (trip != null && !trip.currencyCode.equals(homeCurrencyCode, ignoreCase = true)) {
                (tx.amountCents.toDouble() * trip.exchangeRateToHome.coerceAtLeast(0.0001)).roundToLong()
            } else {
                tx.amountCents
            }
            val categoryLabel = CategoryCatalog.resolveFromList(tx.category, categories).displayName
            val dateObj = Date(tx.occurredAtMillis.coerceAtLeast(0L))
            val row = listOf(
                dateFmt.format(dateObj),
                timeFmt.format(dateObj),
                sanitizeTextCell(tx.merchant),
                sanitizeTextCell(categoryLabel),
                sanitizeTextCell(tx.paymentSourceEnum.displayName),
                formatPlainDecimal(tx.amountCents, txCurrency),
                txCurrency.uppercase(Locale.US),
                formatPlainDecimal(homeAmountCents, homeCurrencyCode),
                homeCurrencyCode.uppercase(Locale.US),
                sanitizeTextCell(trip?.name ?: ""),
                if (tx.needsReview) "Pending Review" else "Confirmed",
                sanitizeTextCell(tx.note)
            )
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    fun suggestReportFileName(periodLabel: String, tripFilter: ReportTripFilter): String {
        val slug = slugify(periodLabel).ifBlank { "report" }
        val suffix = when (tripFilter) {
            is ReportTripFilter.ExcludeTrips -> "monthly"
            is ReportTripFilter.IncludeAllTrips -> "with-trips"
            is ReportTripFilter.SpecificTrip -> "trip"
        }
        return "sageledger-$slug-$suffix.csv"
    }

    fun suggestTripFileName(tripName: String): String {
        val slug = slugify(tripName).ifBlank { "trip" }
        return "sageledger-trip-$slug.csv"
    }

    suspend fun writeCsvToUri(context: Context, uri: Uri, csvContent: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    OutputStreamWriter(stream, StandardCharsets.UTF_8).use { writer ->
                        writer.write("\uFEFF") // UTF-8 BOM for clean Excel/Sheets parsing
                        writer.write(csvContent)
                    }
                } ?: throw IllegalStateException("Could not open selected destination.")
            }
        }

    private fun formatPlainDecimal(cents: Long, currencyCode: String): String {
        val upper = currencyCode.uppercase(Locale.US)
        return if (upper == "JPY") {
            String.format(Locale.US, "%d", (cents / 100.0).roundToLong())
        } else {
            String.format(Locale.US, "%.2f", cents / 100.0)
        }
    }

    private fun sanitizeTextCell(raw: String): String {
        val clean = raw.replace('\r', ' ').replace('\n', ' ').trim()
        return if (clean.isNotEmpty() && clean.first() in charArrayOf('=', '+', '-', '@')) {
            "'$clean"
        } else {
            clean
        }
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun slugify(raw: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(40)
}
