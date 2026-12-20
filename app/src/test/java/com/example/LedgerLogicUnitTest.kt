package com.example

import com.example.core.CsvExporter
import com.example.core.LedgerAnalytics
import com.example.data.categorization.MerchantCategorizer
import com.example.data.categorization.PurchaseNotificationParser
import com.example.data.model.AccentThemePalette
import com.example.data.model.CategoryCatalog
import com.example.data.model.CustomCategory
import com.example.data.model.MerchantRule
import com.example.data.model.PaymentSource
import com.example.data.model.ReportPeriod
import com.example.data.model.ReportTripFilter
import com.example.data.model.SpendingCategory
import com.example.data.model.SpendingTransaction
import com.example.data.model.Trip
import com.example.data.categorization.ParseEvaluationResult
import com.example.data.remote.GitHubUpdateRepository
import com.example.notifications.CaptureBannerIssue
import com.example.notifications.CaptureHealthEvaluator
import com.example.notifications.CaptureHealthSnapshot
import com.example.notifications.FingerprintWindow
import com.example.notifications.OemBrand
import com.example.notifications.detectOemBrand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class LedgerLogicUnitTest {

    @Test
    fun parsesGoogleWalletNotification() {
        val parsed = PurchaseNotificationParser.parseNotification(
            packageName = "com.google.android.apps.walletnfcrel",
            title = "Starbucks",
            body = "You paid $6.75 with Google Pay"
        )
        assertNotNull(parsed)
        assertEquals("Starbucks", parsed?.merchant)
        assertEquals(675L, parsed?.amountCents)
        assertEquals(PaymentSource.GOOGLE_PAY, parsed?.paymentSource)
    }

    @Test
    fun parsesBankSmsAlertAndIgnoresOtp() {
        val sms = PurchaseNotificationParser.parseNotification(
            packageName = "com.google.android.apps.messaging",
            title = "BankAlert",
            body = "You spent PHP 1,250.50 at Shell Station using Credit Card ending 4821."
        )
        assertNotNull(sms)
        assertEquals("Shell Station", sms?.merchant)
        assertEquals(125050L, sms?.amountCents)
        assertEquals(PaymentSource.CREDIT_CARD, sms?.paymentSource)

        val walletBullet = PurchaseNotificationParser.parseNotification(
            packageName = "com.google.android.apps.walletnfcrel",
            title = "7-Eleven",
            body = "$8.40 • Visa •••• 1234"
        )
        assertNotNull(walletBullet)
        assertEquals("7-Eleven", walletBullet?.merchant)
        assertEquals(840L, walletBullet?.amountCents)
        assertEquals(PaymentSource.GOOGLE_PAY, walletBullet?.paymentSource)

        val bankApp = PurchaseNotificationParser.parseNotification(
            packageName = "com.chase.sig.android",
            title = "Credit Card Transaction Alert",
            body = "Your card ending in 9912 was used for $42.19 at Trader Joe's on 11/18."
        )
        assertNotNull(bankApp)
        assertEquals("Trader Joe's", bankApp?.merchant)
        assertEquals(4219L, bankApp?.amountCents)
        assertEquals(PaymentSource.CREDIT_CARD, bankApp?.paymentSource)

        val otp = PurchaseNotificationParser.parseNotification(
            packageName = "com.google.android.apps.messaging",
            title = "BankAlert",
            body = "Your OTP verification code for $50.00 login is 839201."
        )
        assertNull(otp)
    }

    @Test
    fun categorizerMatchesStoresAndUserRules() {
        val categorizer = MerchantCategorizer()
        assertEquals(SpendingCategory.CONVENIENCE.name, categorizer.categorizeLocal("7-Eleven #123"))
        assertEquals(SpendingCategory.GADGETS.name, categorizer.categorizeLocal("Best Buy"))
        assertEquals(SpendingCategory.FOOD.name, categorizer.categorizeLocal("Jollibee"))
        assertEquals(SpendingCategory.TRANSPORT_FUEL.name, categorizer.categorizeLocal("Shell Station"))
        assertEquals(SpendingCategory.GROCERIES.name, categorizer.categorizeLocal("Trader Joe's"))
        assertEquals(SpendingCategory.ENTERTAINMENT.name, categorizer.categorizeLocal("SM Cinema"))
        assertEquals(SpendingCategory.PETS.name, categorizer.categorizeLocal("Pet Express"))
        assertEquals(SpendingCategory.HEALTH.name, categorizer.categorizeLocal("Mercury Drug"))
        assertEquals(SpendingCategory.SUBSCRIPTIONS.name, categorizer.categorizeLocal("Spotify Premium"))
        assertEquals(SpendingCategory.PERSONAL_CARE.name, categorizer.categorizeLocal("David's Salon"))
        assertEquals(SpendingCategory.EDUCATION.name, categorizer.categorizeLocal("National Book Store"))
        assertEquals(SpendingCategory.GIFTS.name, categorizer.categorizeLocal("FlowerStore PH"))

        val customRules = listOf(
            MerchantRule(id = "r1", merchantKeyword = "kissa corner", category = SpendingCategory.FOOD.name)
        )
        assertEquals(
            SpendingCategory.FOOD.name,
            categorizer.categorizeLocal("Kissa Corner Cafe", userRules = customRules)
        )
    }

    @Test
    fun gitHubSemverComparisonWorks() {
        assertTrue(GitHubUpdateRepository.isNewerVersion("v1.2.0", "1.0"))
        assertTrue(GitHubUpdateRepository.isNewerVersion("1.0.1", "1.0"))
        assertFalse(GitHubUpdateRepository.isNewerVersion("v1.0.0", "1.0"))
        assertFalse(GitHubUpdateRepository.isNewerVersion("v0.9.5", "1.0"))
    }

    @Test
    fun moshiParsesApkManifestAndReleaseDtos() {
        val moshi = com.squareup.moshi.Moshi.Builder()
            .addLast(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
            .build()
        val manifestJson = """
            {"versionName":"1.0.2","versionCode":3,"apkFile":"SageLedger-latest.apk","notes":"New build"}
        """.trimIndent()
        val manifest = moshi.adapter(com.example.data.remote.RepoApkManifestDto::class.java)
            .fromJson(manifestJson)
        assertNotNull(manifest)
        assertEquals("1.0.2", manifest?.versionName)
        assertEquals(3, manifest?.versionCode)
        assertEquals("SageLedger-latest.apk", manifest?.apkFile)
    }

    @Test
    fun parsesEWalletNotificationsAndSnippets() {
        val gcashNotif = PurchaseNotificationParser.parseNotification(
            packageName = "com.globe.gcash.android",
            title = "GCash Payment",
            body = "You have sent PHP 245.00 to Starbucks Reserve via QRPh."
        )
        assertNotNull(gcashNotif)
        assertEquals(24500L, gcashNotif?.amountCents)
        assertEquals(PaymentSource.E_WALLET, gcashNotif?.paymentSource)

        val mayaText = PurchaseNotificationParser.parseRawText(
            snippet = "Paid \$18.50 via Maya Wallet at 7-Eleven"
        )
        assertNotNull(mayaText)
        assertEquals("7-Eleven", mayaText?.merchant)
        assertEquals(1850L, mayaText?.amountCents)
        assertEquals(PaymentSource.E_WALLET, mayaText?.paymentSource)

        val paypalNotif = PurchaseNotificationParser.parseNotification(
            packageName = "com.paypal.android.p2pmobile",
            title = "PayPal",
            body = "You paid \$32.40 at Steam"
        )
        assertNotNull(paypalNotif)
        assertEquals("Steam", paypalNotif?.merchant)
        assertEquals(3240L, paypalNotif?.amountCents)
        assertEquals(PaymentSource.E_WALLET, paypalNotif?.paymentSource)
    }

    @Test
    fun savingsProjectionComputesExpectedMonthEndTrajectory() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.NOVEMBER)
            set(Calendar.DAY_OF_MONTH, 10)
            set(Calendar.HOUR_OF_DAY, 12)
        }
        val now = cal.timeInMillis
        val tx = listOf(
            SpendingTransaction(
                id = "t1",
                merchant = "Grocery",
                amountCents = 100_000L,
                occurredAtMillis = now
            )
        )
        val proj = LedgerAnalytics.computeSavingsProjection(
            transactions = tx,
            monthlyIncomeCents = 500_000L,
            monthlyBudgetCents = 300_000L,
            nowMillis = now
        )
        assertEquals(30, proj.daysInMonth)
        assertEquals(10, proj.currentDayOfMonth)
        assertEquals(21, proj.remainingDaysInMonth)
        assertEquals(100_000L, proj.spentToDateCents)
        assertEquals(300_000L, proj.projectedMonthEndSpendCents)
        assertEquals(200_000L, proj.projectedSavingsCents)
        assertEquals(200_000L / 21L, proj.dailyAllowanceCents)
        assertEquals(9, proj.noSpendDaysThisMonth)
    }

    @Test
    fun savingsProjectionExcludesTripTransactions() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.NOVEMBER)
            set(Calendar.DAY_OF_MONTH, 10)
            set(Calendar.HOUR_OF_DAY, 12)
        }
        val now = cal.timeInMillis
        val tx = listOf(
            SpendingTransaction(
                id = "m1",
                merchant = "Grocery",
                amountCents = 50_000L,
                occurredAtMillis = now
            ),
            SpendingTransaction(
                id = "tr1",
                merchant = "Shinkansen",
                amountCents = 250_000L,
                tripId = "trip_tokyo",
                occurredAtMillis = now
            )
        )
        val proj = LedgerAnalytics.computeSavingsProjection(
            transactions = tx,
            monthlyIncomeCents = 400_000L,
            monthlyBudgetCents = 200_000L,
            nowMillis = now
        )
        assertEquals(50_000L, proj.spentToDateCents)
    }

    @Test
    fun tripSummaryAndPeriodReportsHandleExclusionInclusionAndCurrencyConversion() {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.NOVEMBER)
            set(Calendar.DAY_OF_MONTH, 12)
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val day12 = cal.timeInMillis
        cal.set(Calendar.DAY_OF_MONTH, 10)
        val day10 = cal.timeInMillis

        val tokyoTrip = Trip(
            id = "trip_tokyo",
            name = "Tokyo",
            startDateMillis = day10,
            endDateMillis = day12,
            budgetCents = 1_000_000L,
            currencyCode = "JPY",
            exchangeRateToHome = 0.38
        )
        val transactions = listOf(
            SpendingTransaction(
                id = "reg1",
                merchant = "Mercato",
                amountCents = 40_000L,
                category = SpendingCategory.FOOD.name,
                paymentSource = PaymentSource.CASH.name,
                occurredAtMillis = day10
            ),
            SpendingTransaction(
                id = "trip1",
                merchant = "Ichiran Ramen",
                amountCents = 200_000L,
                category = SpendingCategory.FOOD.name,
                paymentSource = PaymentSource.GOOGLE_PAY.name,
                tripId = "trip_tokyo",
                occurredAtMillis = day12
            )
        )

        val summary = LedgerAnalytics.computeTripSummary(
            trip = tokyoTrip,
            allTransactions = transactions,
            homeCurrencyCode = "PHP",
            isActive = true,
            nowMillis = day12
        )
        assertEquals(1, summary.transactions.size)
        assertEquals(200_000L, summary.totalSpentCents)
        assertEquals(76_000L, summary.homeEquivalentSpentCents)
        assertEquals(3, summary.daysElapsed)
        assertEquals(200_000L / 3L, summary.dailyBurnCents)
        assertEquals(1, summary.paymentSources.size)

        val monthlyOnly = LedgerAnalytics.computePeriodReport(
            allTransactions = transactions,
            budgets = emptyList(),
            period = ReportPeriod.MONTH,
            customStartMillis = null,
            customEndMillis = null,
            nowMillis = day12,
            trips = listOf(tokyoTrip),
            tripFilter = ReportTripFilter.ExcludeTrips,
            homeCurrencyCode = "PHP"
        )
        assertEquals(40_000L, monthlyOnly.totalSpentCents)
        assertEquals("PHP", monthlyOnly.currencyCode)
        assertFalse(monthlyOnly.includesConvertedTrips)

        val combined = LedgerAnalytics.computePeriodReport(
            allTransactions = transactions,
            budgets = emptyList(),
            period = ReportPeriod.MONTH,
            customStartMillis = null,
            customEndMillis = null,
            nowMillis = day12,
            trips = listOf(tokyoTrip),
            tripFilter = ReportTripFilter.IncludeAllTrips,
            homeCurrencyCode = "PHP"
        )
        assertEquals(40_000L + 76_000L, combined.totalSpentCents)
        assertEquals("PHP", combined.currencyCode)
        assertTrue(combined.includesConvertedTrips)

        val specificTripReport = LedgerAnalytics.computePeriodReport(
            allTransactions = transactions,
            budgets = emptyList(),
            period = ReportPeriod.MONTH,
            customStartMillis = null,
            customEndMillis = null,
            nowMillis = day12,
            trips = listOf(tokyoTrip),
            tripFilter = ReportTripFilter.SpecificTrip("trip_tokyo"),
            homeCurrencyCode = "PHP"
        )
        assertEquals(200_000L, specificTripReport.totalSpentCents)
        assertEquals("JPY", specificTripReport.currencyCode)
        assertFalse(specificTripReport.includesConvertedTrips)
    }

    @Test
    fun csvExporterEscapesCommasNeutralizesFormulasAndConvertsTrips() {
        val trip = Trip(
            id = "trip_1",
            name = "Tokyo, Japan",
            currencyCode = "JPY",
            exchangeRateToHome = 0.38
        )
        val transactions = listOf(
            SpendingTransaction(
                id = "t1",
                merchant = "=SUM(A1:A2)",
                amountCents = 100_000L,
                category = SpendingCategory.FOOD.name,
                paymentSource = PaymentSource.GOOGLE_PAY.name,
                tripId = "trip_1",
                occurredAtMillis = 1_794_484_800_000L,
                needsReview = true,
                note = "Ramen, extra egg"
            )
        )
        val csv = CsvExporter.buildTransactionsCsv(
            transactions = transactions,
            tripMap = mapOf(trip.id to trip),
            homeCurrencyCode = "PHP"
        )
        assertTrue(csv.contains("Date,Time,Merchant,Category,Payment Source,Amount,Currency,Home Amount,Home Currency,Trip,Status,Notes"))
        assertTrue(csv.contains("'=SUM(A1:A2)"))
        assertTrue(csv.contains("\"Tokyo, Japan\""))
        assertTrue(csv.contains("\"Ramen, extra egg\""))
        assertTrue(csv.contains(",JPY,380.00,PHP,"))
        assertTrue(csv.contains(",Pending Review,"))
    }

    @Test
    fun accentThemePaletteResolvesAndFallsBackGracefully() {
        assertEquals(AccentThemePalette.OCEAN_COBALT, AccentThemePalette.fromRaw("OCEAN_COBALT"))
        assertEquals(AccentThemePalette.SAGE_EMERALD, AccentThemePalette.fromRaw("UNKNOWN_PALETTE"))
        assertEquals(AccentThemePalette.SAGE_EMERALD, AccentThemePalette.fromRaw(null))
    }

    @Test
    fun customCategoriesMergeCategorizeAnalyzeAndExport() {
        assertEquals(15, SpendingCategory.entries.size)

        val customPetOverride = CustomCategory(
            id = SpendingCategory.PETS.name,
            name = "Fur Babies",
            shortLabel = "FurKids",
            iconKey = "pets",
            colorHex = "#E91E63",
            builtInOverride = true,
            sortOrder = 5
        )
        val customHobby = CustomCategory(
            id = "cat_board_games_ab12",
            name = "Board Games",
            shortLabel = "Games",
            iconKey = "star",
            colorHex = "#8B5CF6",
            builtInOverride = false,
            sortOrder = 15
        )
        val merged = CategoryCatalog.merge(listOf(customPetOverride, customHobby))
        assertEquals(16, merged.size)

        val resolvedPet = CategoryCatalog.resolveFromList(SpendingCategory.PETS.name, merged)
        assertEquals("Fur Babies", resolvedPet.displayName)
        assertEquals("FurKids", resolvedPet.shortLabel)
        assertTrue(resolvedPet.hasOverride)

        val resolvedHobby = CategoryCatalog.resolveFromList("cat_board_games_ab12", merged)
        assertEquals("Board Games", resolvedHobby.displayName)
        assertFalse(resolvedHobby.isBuiltIn)

        val fallback = CategoryCatalog.resolveFromList("non_existent_cat", merged)
        assertEquals(SpendingCategory.OTHER.name, fallback.id)

        val categorizer = MerchantCategorizer()
        assertEquals(
            "cat_board_games_ab12",
            categorizer.categorizeLocal("Board Games Cafe", categories = merged)
        )

        val generatedId = CategoryCatalog.generateCustomCategoryId("Side Hustle!")
        assertTrue(generatedId.startsWith("cat_side_hustle_"))

        val now = System.currentTimeMillis()
        val txs = listOf(
            SpendingTransaction(
                id = "t_custom",
                merchant = "Dice & Meeples",
                amountCents = 15_000L,
                category = "cat_board_games_ab12",
                paymentSource = PaymentSource.CASH.name,
                occurredAtMillis = now
            )
        )
        val report = LedgerAnalytics.computePeriodReport(
            allTransactions = txs,
            budgets = emptyList(),
            period = ReportPeriod.MONTH,
            customStartMillis = null,
            customEndMillis = null,
            nowMillis = now,
            homeCurrencyCode = "PHP",
            categories = merged
        )
        assertEquals(16, report.categoryBreakdown.size)
        assertEquals("Board Games", report.categoryBreakdown.first().categoryInfo.displayName)
        assertEquals(15_000L, report.categoryBreakdown.first().spentCents)

        val csv = CsvExporter.buildReportCsv(
            report = report,
            trips = emptyList(),
            homeCurrencyCode = "PHP",
            categories = merged
        )
        assertTrue(csv.contains(",Board Games,"))
    }

    @Test
    fun parsesPhilippineBanksAndEWalletsAndIgnoresIncomingCredits() {
        val gotyme = PurchaseNotificationParser.evaluateNotification(
            packageName = "ph.gotyme.app",
            title = "GoTyme Bank",
            body = "Successful payment of PHP 620.00 to Mercury Drug via QR Ph."
        )
        assertTrue(gotyme is ParseEvaluationResult.Matched)
        gotyme as ParseEvaluationResult.Matched
        assertEquals("GoTyme", gotyme.sourceLabel)
        assertEquals(62_000L, gotyme.purchase.amountCents)
        assertEquals("Mercury Drug", gotyme.purchase.merchant)
        assertEquals(PaymentSource.E_WALLET, gotyme.purchase.paymentSource)

        val bpi = PurchaseNotificationParser.evaluateNotification(
            packageName = "com.bpi.ng.app",
            title = "BPI Mobile",
            body = "You paid PHP 1,850.00 to Meralco using InstaPay."
        )
        assertTrue(bpi is ParseEvaluationResult.Matched)
        bpi as ParseEvaluationResult.Matched
        assertEquals("BPI", bpi.sourceLabel)
        assertEquals(185_000L, bpi.purchase.amountCents)

        val received = PurchaseNotificationParser.evaluateNotification(
            packageName = "com.globe.gcash.android",
            title = "GCash",
            body = "You have received PHP 500.00 from Juan Dela Cruz."
        )
        assertTrue(received is ParseEvaluationResult.Ignored)

        val cashIn = PurchaseNotificationParser.evaluateRawText(
            "Cash in of ₱1,000.00 successful via BDO."
        )
        assertTrue(cashIn is ParseEvaluationResult.Ignored)

        val bdoCard = PurchaseNotificationParser.evaluateNotification(
            packageName = "com.bdo.pay",
            title = "BDO Pay",
            body = "Your BDO card ending 4421 was used for ₱499.50 at Jollibee."
        )
        assertTrue(bdoCard is ParseEvaluationResult.Matched)
        bdoCard as ParseEvaluationResult.Matched
        assertEquals(49_950L, bdoCard.purchase.amountCents)
        assertEquals("Jollibee", bdoCard.purchase.merchant)
        assertEquals(PaymentSource.CREDIT_CARD, bdoCard.purchase.paymentSource)
    }

    @Test
    fun captureHealthEvaluatorPrioritizesIssuesCorrectly() {
        assertEquals(
            CaptureBannerIssue.ACCESS_OFF,
            CaptureHealthEvaluator.primaryIssue(
                CaptureHealthSnapshot(isAccessEnabled = false, isBound = false, postNotifGranted = false)
            )
        )
        assertEquals(
            CaptureBannerIssue.POST_NOTIF_OFF,
            CaptureHealthEvaluator.primaryIssue(
                CaptureHealthSnapshot(isAccessEnabled = true, isBound = false, postNotifGranted = false)
            )
        )
        assertEquals(
            CaptureBannerIssue.LISTENER_DISCONNECTED,
            CaptureHealthEvaluator.primaryIssue(
                CaptureHealthSnapshot(isAccessEnabled = true, isBound = false, postNotifGranted = true, pendingQueueCount = 2)
            )
        )
        assertEquals(
            CaptureBannerIssue.PENDING_QUEUE,
            CaptureHealthEvaluator.primaryIssue(
                CaptureHealthSnapshot(isAccessEnabled = true, isBound = true, postNotifGranted = true, pendingQueueCount = 1)
            )
        )
        assertEquals(
            CaptureBannerIssue.BATTERY_RESTRICTED,
            CaptureHealthEvaluator.primaryIssue(
                CaptureHealthSnapshot(
                    isAccessEnabled = true,
                    isBound = true,
                    postNotifGranted = true,
                    pendingQueueCount = 0,
                    isBatteryUnrestricted = false
                )
            )
        )
        assertEquals(
            CaptureBannerIssue.NONE,
            CaptureHealthEvaluator.primaryIssue(
                CaptureHealthSnapshot(
                    isAccessEnabled = true,
                    isBound = true,
                    postNotifGranted = true,
                    pendingQueueCount = 0,
                    isBatteryUnrestricted = true
                )
            )
        )
    }

    @Test
    fun fingerprintWindowAndOemBrandDetectionWork() {
        val now = 1_000_000L
        val map = FingerprintWindow.pruneAndPut(emptyMap(), "fp_a", now - 30_000L, retentionMs = 60_000L)
        assertTrue(FingerprintWindow.isDuplicate(map, "fp_a", now, windowMs = 60_000L))
        assertFalse(FingerprintWindow.isDuplicate(map, "fp_a", now, windowMs = 15_000L))
        val pruned = FingerprintWindow.pruneAndPut(map, "fp_b", now + 40_000L, retentionMs = 60_000L)
        assertFalse(pruned.containsKey("fp_a"))
        assertTrue(pruned.containsKey("fp_b"))

        assertEquals(OemBrand.SAMSUNG, detectOemBrand("samsung"))
        assertEquals(OemBrand.XIAOMI, detectOemBrand("Xiaomi"))
        assertEquals(OemBrand.XIAOMI, detectOemBrand("POCO"))
        assertEquals(OemBrand.OPPO_FAMILY, detectOemBrand("OnePlus"))
        assertEquals(OemBrand.OPPO_FAMILY, detectOemBrand("realme"))
        assertEquals(OemBrand.PIXEL_STOCK, detectOemBrand("Google"))
    }
}
