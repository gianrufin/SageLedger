package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.LedgerAnalytics
import com.example.data.categorization.MerchantCategorizer
import com.example.data.categorization.PurchaseNotificationParser
import com.example.data.model.AccentThemePalette
import com.example.data.model.CategoryBudget
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryDisplayInfo
import com.example.data.model.CustomCategory
import com.example.data.model.GitHubReleaseNotice
import com.example.data.model.MerchantRule
import com.example.data.model.PaymentSource
import com.example.data.model.PeriodReportData
import com.example.data.model.RecurringPreset
import com.example.data.model.ReportPeriod
import com.example.data.model.ReportTripFilter
import com.example.data.model.SavingsProjection
import com.example.data.model.SpendingTransaction
import com.example.data.model.ThemeModePreference
import com.example.data.model.Trip
import com.example.data.model.TripSummary
import com.example.data.model.UserFinanceSettings
import com.example.data.preferences.AppPreferencesStore
import com.example.data.remote.GitHubUpdateRepository
import com.example.data.repository.LedgerRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class UndoTransactionEvent(
    val transaction: SpendingTransaction,
    val eventId: Long = System.nanoTime()
)

data class DashboardSnapshot(
    val settings: UserFinanceSettings,
    val transactions: List<SpendingTransaction>,
    val monthTransactions: List<SpendingTransaction>,
    val monthSpentCents: Long,
    val budgets: List<CategoryBudget>,
    val recurringPresets: List<RecurringPreset>,
    val merchantRules: List<MerchantRule>,
    val savingsProjection: SavingsProjection,
    val unreviewedCount: Int,
    val trips: List<Trip> = emptyList(),
    val tripSummaries: List<TripSummary> = emptyList(),
    val activeTripSummary: TripSummary? = null,
    val customCategories: List<CustomCategory> = emptyList(),
    val categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories()
)

private data class CoreLedgerStreams(
    val transactions: List<SpendingTransaction>,
    val budgets: List<CategoryBudget>,
    val presets: List<RecurringPreset>,
    val rules: List<MerchantRule>,
    val settings: UserFinanceSettings
)

private data class ReportFilterParams(
    val period: ReportPeriod,
    val customStartMillis: Long?,
    val customEndMillis: Long?,
    val tripFilter: ReportTripFilter
)

class LedgerViewModel(
    private val repository: LedgerRepository,
    private val preferencesStore: AppPreferencesStore,
    private val categorizer: MerchantCategorizer,
    private val gitHubUpdateRepository: GitHubUpdateRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedPeriod = MutableStateFlow(ReportPeriod.MONTH)
    val selectedPeriod: StateFlow<ReportPeriod> = _selectedPeriod.asStateFlow()

    private val _customStartMillis = MutableStateFlow<Long?>(null)
    val customStartMillis: StateFlow<Long?> = _customStartMillis.asStateFlow()

    private val _customEndMillis = MutableStateFlow<Long?>(null)
    val customEndMillis: StateFlow<Long?> = _customEndMillis.asStateFlow()

    private val _reportTripFilter = MutableStateFlow<ReportTripFilter>(ReportTripFilter.ExcludeTrips)
    val reportTripFilter: StateFlow<ReportTripFilter> = _reportTripFilter.asStateFlow()

    private val _githubUpdateNotice = MutableStateFlow<GitHubReleaseNotice?>(null)
    val githubUpdateNotice: StateFlow<GitHubReleaseNotice?> = _githubUpdateNotice.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _lastAddedTransactionId = MutableStateFlow<String?>(null)
    val lastAddedTransactionId: StateFlow<String?> = _lastAddedTransactionId.asStateFlow()

    private val _undoTransactionEvent = MutableStateFlow<UndoTransactionEvent?>(null)
    val undoTransactionEvent: StateFlow<UndoTransactionEvent?> = _undoTransactionEvent.asStateFlow()

    private var hasCheckedUpdateForRepo: String? = null

    val themeMode: StateFlow<ThemeModePreference> = preferencesStore.themeModeFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = ThemeModePreference.SYSTEM
        )

    val accentPalette: StateFlow<AccentThemePalette> = preferencesStore.accentPaletteFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = AccentThemePalette.SAGE_EMERALD
        )

    val privacyMaskEnabled: StateFlow<Boolean> = preferencesStore.privacyMaskFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = false
        )

    val overviewSummaryCollapsed: StateFlow<Boolean> = preferencesStore.overviewSummaryCollapsedFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = false
        )

    val quickLogCollapsed: StateFlow<Boolean> = preferencesStore.quickLogCollapsedFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = false
        )

    private val transactionsFlow = repository.observeTransactions(currentUserId)
    private val budgetsFlow = repository.observeBudgets(currentUserId)
    private val presetsFlow = repository.observeRecurringPresets(currentUserId)
    private val rulesFlow = repository.observeMerchantRules(currentUserId)
    private val settingsFlow = repository.observeSettings(currentUserId)
    private val tripsFlow = repository.observeTrips(currentUserId)
    private val categoriesFlow = repository.observeCategories(currentUserId)

    private val coreStreamsFlow = combine(
        transactionsFlow,
        budgetsFlow,
        presetsFlow,
        rulesFlow,
        settingsFlow
    ) { transactions, budgets, presets, rules, settings ->
        CoreLedgerStreams(
            transactions = transactions,
            budgets = budgets,
            presets = presets,
            rules = rules,
            settings = settings
        )
    }

    val dashboardState: StateFlow<UiState<DashboardSnapshot>> = combine(
        coreStreamsFlow,
        tripsFlow,
        categoriesFlow
    ) { core, trips, customCategories ->
        val transactions = core.transactions
        val settings = core.settings
        val categories = CategoryCatalog.merge(customCategories)
        val (monthStart, monthEnd) = LedgerAnalytics.currentMonthBounds()
        // Regular monthly metrics exclude trip-tagged expenses
        val regularMonthTx = transactions.filter {
            it.tripId.isNullOrBlank() && it.occurredAtMillis in monthStart..monthEnd
        }
        val monthSpent = regularMonthTx.sumOf { it.amountCents }
        val projection = LedgerAnalytics.computeSavingsProjection(
            transactions = transactions,
            monthlyIncomeCents = settings.monthlyIncomeCents,
            monthlyBudgetCents = settings.monthlyBudgetCents
        )
        val unreviewed = transactions.count { it.needsReview }
        val activeId = settings.activeTripId.trim()
        val summaries = trips.map { trip ->
            LedgerAnalytics.computeTripSummary(
                trip = trip,
                allTransactions = transactions,
                homeCurrencyCode = settings.currencyCode,
                isActive = activeId.isNotEmpty() && trip.id == activeId,
                categories = categories
            )
        }
        val activeSummary = summaries.firstOrNull { it.isActive }

        DashboardSnapshot(
            settings = settings,
            transactions = transactions,
            monthTransactions = regularMonthTx,
            monthSpentCents = monthSpent,
            budgets = core.budgets,
            recurringPresets = core.presets,
            merchantRules = core.rules,
            savingsProjection = projection,
            unreviewedCount = unreviewed,
            trips = trips,
            tripSummaries = summaries,
            activeTripSummary = activeSummary,
            customCategories = customCategories,
            categories = categories
        )
    }
        .flowOn(Dispatchers.Default)
        .map<DashboardSnapshot, UiState<DashboardSnapshot>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing ledger dashboard", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to sync your spending data."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    private val reportFilterParamsFlow = combine(
        _selectedPeriod,
        _customStartMillis,
        _customEndMillis,
        _reportTripFilter
    ) { period, customStart, customEnd, tripFilter ->
        ReportFilterParams(
            period = period,
            customStartMillis = customStart,
            customEndMillis = customEnd,
            tripFilter = tripFilter
        )
    }

    private val reportBaseStreamsFlow = combine(
        transactionsFlow,
        budgetsFlow,
        tripsFlow,
        settingsFlow,
        categoriesFlow
    ) { transactions, budgets, trips, settings, customCategories ->
        Triple(transactions to budgets, trips to settings, CategoryCatalog.merge(customCategories))
    }

    val reportState: StateFlow<UiState<PeriodReportData>> = combine(
        reportBaseStreamsFlow,
        reportFilterParamsFlow
    ) { base, params ->
        val (txAndBudgets, tripsAndSettings, categories) = base
        val (transactions, budgets) = txAndBudgets
        val (trips, settings) = tripsAndSettings
        val safeFilter = when (val f = params.tripFilter) {
            is ReportTripFilter.SpecificTrip -> {
                if (trips.any { it.id == f.tripId }) f else ReportTripFilter.ExcludeTrips
            }
            else -> f
        }
        LedgerAnalytics.computePeriodReport(
            allTransactions = transactions,
            budgets = budgets,
            period = params.period,
            customStartMillis = params.customStartMillis,
            customEndMillis = params.customEndMillis,
            trips = trips,
            tripFilter = safeFilter,
            homeCurrencyCode = settings.currencyCode,
            categories = categories
        )
    }
        .flowOn(Dispatchers.Default)
        .map<PeriodReportData, UiState<PeriodReportData>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing period report", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to build report."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch {
            repository.migrateLegacyRecordsIfNeeded(currentUserId)
                .onSuccess { count ->
                    if (count > 0) {
                        _statusMessage.value = "Restored $count previous record${if (count == 1) "" else "s"}"
                    }
                }
            repository.ensureDefaultSettings(currentUserId)
        }
        viewModelScope.launch {
            settingsFlow.collect { settings ->
                val repo = settings.githubRepo.trim()
                if (repo.isNotEmpty() && repo != hasCheckedUpdateForRepo) {
                    hasCheckedUpdateForRepo = repo
                    checkGitHubUpdates(repo, showNoUpdateToast = false)
                }
            }
        }
    }

    fun restoreLegacyRecords() {
        viewModelScope.launch {
            repository.migrateLegacyRecordsIfNeeded(currentUserId)
                .onSuccess { count ->
                    _statusMessage.value = if (count > 0) {
                        "Restored $count previous record${if (count == 1) "" else "s"}"
                    } else {
                        "No earlier records found to restore."
                    }
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Could not restore previous records."
                }
        }
    }

    fun selectPeriod(period: ReportPeriod) {
        _selectedPeriod.value = period
    }

    fun setCustomDateRange(startMillis: Long, endMillis: Long) {
        _customStartMillis.value = startMillis
        _customEndMillis.value = endMillis
        _selectedPeriod.value = ReportPeriod.CUSTOM
    }

    fun selectReportTripFilter(filter: ReportTripFilter) {
        _reportTripFilter.value = filter
    }

    fun setThemeMode(mode: ThemeModePreference) {
        viewModelScope.launch {
            preferencesStore.setThemeMode(mode)
        }
    }

    fun setAccentPalette(palette: AccentThemePalette) {
        viewModelScope.launch {
            preferencesStore.setAccentPalette(palette)
        }
    }

    fun setPrivacyMask(enabled: Boolean) {
        viewModelScope.launch {
            preferencesStore.setPrivacyMaskEnabled(enabled)
        }
    }

    fun togglePrivacyMask() {
        val next = !privacyMaskEnabled.value
        setPrivacyMask(next)
    }

    fun toggleOverviewSummaryCollapsed() {
        val next = !overviewSummaryCollapsed.value
        viewModelScope.launch {
            preferencesStore.setOverviewSummaryCollapsed(next)
        }
    }

    fun toggleQuickLogCollapsed() {
        val next = !quickLogCollapsed.value
        viewModelScope.launch {
            preferencesStore.setQuickLogCollapsed(next)
        }
    }

    fun showTransientMessage(message: String) {
        _statusMessage.value = message
    }

    fun dismissStatusMessage() {
        _statusMessage.value = null
    }

    fun dismissUndoEvent() {
        _undoTransactionEvent.value = null
    }

    fun clearLastAddedTransactionId() {
        _lastAddedTransactionId.value = null
    }

    fun dismissUpdateNotice(permanentlyForTag: Boolean) {
        val current = _githubUpdateNotice.value
        _githubUpdateNotice.value = null
        if (permanentlyForTag && current != null) {
            viewModelScope.launch {
                preferencesStore.dismissReleaseTag(current.tagName)
            }
        }
    }

    fun checkGitHubUpdates(repoSlug: String, showNoUpdateToast: Boolean = true) {
        if (repoSlug.isBlank()) {
            if (showNoUpdateToast) {
                _statusMessage.value = "Set a GitHub owner/repo in Settings first."
            }
            return
        }
        viewModelScope.launch {
            val result = gitHubUpdateRepository.checkForUpdate(repoSlug)
            result.onSuccess { notice ->
                if (notice != null) {
                    val dismissed = preferencesStore.dismissedReleaseTagFlow.first()
                    if (showNoUpdateToast || dismissed != notice.tagName) {
                        _githubUpdateNotice.value = notice
                    }
                } else if (showNoUpdateToast) {
                    _statusMessage.value = "You are on the latest release."
                }
            }.onFailure {
                if (showNoUpdateToast) {
                    _statusMessage.value = "Could not check GitHub releases right now."
                }
            }
        }
    }

    fun suggestCategoryForMerchant(
        merchant: String,
        rawSnippet: String?,
        rules: List<MerchantRule>,
        categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories(),
        onResult: (String) -> Unit
    ) {
        val local = categorizer.categorizeLocal(merchant, rawSnippet, rules, categories)
        if (local != null) {
            onResult(local)
            return
        }
        viewModelScope.launch {
            val res = categorizer.categorizeWithFallback(merchant, rawSnippet, rules, categories)
            onResult(res.categoryId)
        }
    }

    fun parseSnippetAndCategorize(
        snippet: String,
        rules: List<MerchantRule>,
        categories: List<CategoryDisplayInfo> = CategoryCatalog.defaultCategories(),
        onParsed: (merchant: String, amountCents: Long, source: PaymentSource, categoryId: String) -> Unit,
        onUnrecognized: () -> Unit
    ) {
        val parsed = PurchaseNotificationParser.parseRawText(snippet)
        if (parsed == null) {
            onUnrecognized()
            return
        }
        val local = categorizer.categorizeLocal(parsed.merchant, parsed.rawSnippet, rules, categories)
        if (local != null) {
            onParsed(parsed.merchant, parsed.amountCents, parsed.paymentSource, local)
        } else {
            viewModelScope.launch {
                val res = categorizer.categorizeWithFallback(parsed.merchant, parsed.rawSnippet, rules, categories)
                onParsed(parsed.merchant, parsed.amountCents, parsed.paymentSource, res.categoryId)
            }
        }
    }

    fun saveTransaction(
        existingId: String?,
        merchant: String,
        amountCents: Long,
        categoryId: String,
        paymentSource: PaymentSource,
        note: String,
        rawSnippet: String?,
        occurredAtMillis: Long,
        rememberMerchantRule: Boolean,
        tripId: String? = null
    ) {
        viewModelScope.launch {
            val res: Result<Unit> = if (existingId.isNullOrBlank()) {
                repository.addTransaction(
                    userId = currentUserId,
                    merchant = merchant,
                    amountCents = amountCents,
                    categoryId = categoryId,
                    paymentSource = paymentSource,
                    note = note,
                    rawSnippet = rawSnippet,
                    occurredAtMillis = occurredAtMillis,
                    needsReview = false,
                    tripId = tripId
                ).map { txId ->
                    _lastAddedTransactionId.value = txId
                }
            } else {
                repository.updateTransaction(
                    userId = currentUserId,
                    transactionId = existingId,
                    merchant = merchant,
                    amountCents = amountCents,
                    categoryId = categoryId,
                    paymentSource = paymentSource,
                    note = note,
                    occurredAtMillis = occurredAtMillis,
                    needsReview = false,
                    tripId = tripId
                )
            }

            if (res.isSuccess && rememberMerchantRule && merchant.isNotBlank()) {
                repository.upsertMerchantRule(currentUserId, merchant.trim(), categoryId)
            }

            res.onSuccess {
                _statusMessage.value = if (existingId.isNullOrBlank()) {
                    "Recorded $merchant"
                } else {
                    "Updated $merchant"
                }
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to save transaction."
            }
        }
    }

    fun quickAddPreset(preset: RecurringPreset, tripId: String? = null) {
        viewModelScope.launch {
            val res = repository.addTransaction(
                userId = currentUserId,
                merchant = preset.merchant,
                amountCents = preset.amountCents,
                categoryId = preset.category,
                paymentSource = preset.paymentSourceEnum,
                note = "Quick-add: ${preset.label}",
                occurredAtMillis = System.currentTimeMillis(),
                needsReview = false,
                tripId = tripId
            )
            res.onSuccess { txId ->
                _lastAddedTransactionId.value = txId
                _statusMessage.value = "Added ${preset.label}"
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to add preset expense."
            }
        }
    }

    fun confirmTransaction(transaction: SpendingTransaction) {
        if (!transaction.needsReview || transaction.id.isBlank()) return
        viewModelScope.launch {
            repository.updateTransaction(
                userId = currentUserId,
                transactionId = transaction.id,
                merchant = transaction.merchant,
                amountCents = transaction.amountCents,
                categoryId = transaction.category,
                paymentSource = transaction.paymentSourceEnum,
                note = transaction.note,
                occurredAtMillis = transaction.occurredAtMillis,
                needsReview = false,
                tripId = transaction.tripId
            ).onSuccess {
                _statusMessage.value = "Confirmed ${transaction.merchant}"
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to confirm purchase."
            }
        }
    }

    fun confirmAllPendingTransactions(pendingAlerts: List<SpendingTransaction>) {
        val ids = pendingAlerts.filter { it.needsReview && it.id.isNotBlank() }.map { it.id }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            repository.confirmTransactionsBatch(currentUserId, ids)
                .onSuccess { count ->
                    if (count > 0) {
                        _statusMessage.value = "Confirmed $count alert${if (count == 1) "" else "s"}"
                    }
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to confirm alerts."
                }
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(currentUserId, transactionId)
                .onSuccess { _statusMessage.value = "Transaction removed" }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to delete transaction."
                }
        }
    }

    fun deleteTransactionWithUndo(transaction: SpendingTransaction) {
        if (transaction.id.isBlank()) return
        viewModelScope.launch {
            repository.deleteTransaction(currentUserId, transaction.id)
                .onSuccess {
                    _undoTransactionEvent.value = UndoTransactionEvent(transaction)
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to delete transaction."
                }
        }
    }

    fun undoLastDeletedTransaction() {
        val event = _undoTransactionEvent.value ?: return
        _undoTransactionEvent.value = null
        viewModelScope.launch {
            repository.restoreTransaction(currentUserId, event.transaction)
                .onSuccess {
                    _statusMessage.value = "Restored ${event.transaction.merchant}"
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Could not restore transaction."
                }
        }
    }

    fun saveTrip(
        existingId: String?,
        name: String,
        startDateMillis: Long,
        endDateMillis: Long,
        budgetCents: Long,
        currencyCode: String,
        exchangeRateToHome: Double,
        note: String,
        setAsActive: Boolean
    ) {
        viewModelScope.launch {
            if (existingId.isNullOrBlank()) {
                repository.addTrip(
                    userId = currentUserId,
                    name = name,
                    startDateMillis = startDateMillis,
                    endDateMillis = endDateMillis,
                    budgetCents = budgetCents,
                    currencyCode = currencyCode,
                    exchangeRateToHome = exchangeRateToHome,
                    note = note
                ).onSuccess { createdId ->
                    if (setAsActive) {
                        repository.setActiveTripId(currentUserId, createdId)
                    }
                    _statusMessage.value = if (setAsActive) {
                        "Created & activated $name"
                    } else {
                        "Saved trip $name"
                    }
                }.onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to save trip."
                }
            } else {
                repository.updateTrip(
                    userId = currentUserId,
                    tripId = existingId,
                    name = name,
                    startDateMillis = startDateMillis,
                    endDateMillis = endDateMillis,
                    budgetCents = budgetCents,
                    currencyCode = currencyCode,
                    exchangeRateToHome = exchangeRateToHome,
                    note = note
                ).onSuccess {
                    if (setAsActive) {
                        repository.setActiveTripId(currentUserId, existingId)
                    }
                    _statusMessage.value = "Updated $name"
                }.onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to update trip."
                }
            }
        }
    }

    fun deleteTrip(tripId: String) {
        viewModelScope.launch {
            repository.deleteTrip(currentUserId, tripId)
                .onSuccess {
                    val currentFilter = _reportTripFilter.value
                    if (currentFilter is ReportTripFilter.SpecificTrip && currentFilter.tripId == tripId) {
                        _reportTripFilter.value = ReportTripFilter.ExcludeTrips
                    }
                    _statusMessage.value = "Trip deleted (transactions kept in monthly)"
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to delete trip."
                }
        }
    }

    fun setActiveTrip(tripId: String?) {
        viewModelScope.launch {
            val activating = !tripId.isNullOrBlank()
            repository.setActiveTripId(currentUserId, tripId)
                .onSuccess {
                    _statusMessage.value = if (activating) {
                        "Active trip auto-tagging enabled"
                    } else {
                        "Auto-tagging paused for travel"
                    }
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to update active trip."
                }
        }
    }

    fun bulkAssignTransactionsToTrip(transactionIds: List<String>, tripId: String?) {
        viewModelScope.launch {
            repository.bulkAssignTransactionsToTrip(currentUserId, transactionIds, tripId)
                .onSuccess { count ->
                    if (count > 0) {
                        _statusMessage.value = if (tripId.isNullOrBlank()) {
                            "Detached $count transaction${if (count == 1) "" else "s"} to regular monthly"
                        } else {
                            "Assigned $count transaction${if (count == 1) "" else "s"} to trip"
                        }
                    }
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to assign transactions."
                }
        }
    }

    fun saveCategoryBudget(categoryId: String, displayLabel: String, monthlyLimitCents: Long) {
        viewModelScope.launch {
            repository.upsertCategoryBudget(currentUserId, categoryId, monthlyLimitCents)
                .onSuccess { _statusMessage.value = "Saved $displayLabel budget" }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to update budget."
                }
        }
    }

    fun saveCategory(
        existingId: String?,
        name: String,
        shortLabel: String,
        iconKey: String,
        colorHex: String,
        monthlyBudgetCents: Long,
        sortOrder: Int
    ) {
        viewModelScope.launch {
            repository.upsertCustomCategory(
                userId = currentUserId,
                existingId = existingId,
                name = name,
                shortLabel = shortLabel,
                iconKey = iconKey,
                colorHex = colorHex,
                defaultBudgetCents = monthlyBudgetCents,
                sortOrder = sortOrder
            ).onSuccess { savedId ->
                repository.upsertCategoryBudget(currentUserId, savedId, monthlyBudgetCents)
                _statusMessage.value = if (existingId == null) {
                    "Created category $name"
                } else {
                    "Updated $name"
                }
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to save category."
            }
        }
    }

    fun deleteOrResetCategory(category: CategoryDisplayInfo) {
        viewModelScope.launch {
            repository.deleteCategoryAndReassignToOther(currentUserId, category.id)
                .onSuccess {
                    _statusMessage.value = if (category.isBuiltIn) {
                        "Reset ${category.displayName} to default"
                    } else {
                        "Deleted ${category.displayName} · expenses moved to Other"
                    }
                }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to remove category."
                }
        }
    }

    fun addRecurringPreset(
        label: String,
        merchant: String,
        amountCents: Long,
        categoryId: String,
        paymentSource: PaymentSource
    ) {
        viewModelScope.launch {
            repository.addRecurringPreset(
                userId = currentUserId,
                label = label,
                merchant = merchant,
                amountCents = amountCents,
                categoryId = categoryId,
                paymentSource = paymentSource
            ).onSuccess {
                _statusMessage.value = "Saved quick-add preset"
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to save preset."
            }
        }
    }

    fun deleteRecurringPreset(presetId: String) {
        viewModelScope.launch {
            repository.deleteRecurringPreset(currentUserId, presetId)
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to remove preset."
                }
        }
    }

    fun saveMerchantRule(keyword: String, categoryId: String) {
        viewModelScope.launch {
            repository.upsertMerchantRule(currentUserId, keyword, categoryId)
                .onSuccess { _statusMessage.value = "Saved merchant rule" }
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to save rule."
                }
        }
    }

    fun deleteMerchantRule(ruleId: String) {
        viewModelScope.launch {
            repository.deleteMerchantRule(currentUserId, ruleId)
                .onFailure { err ->
                    _statusMessage.value = err.localizedMessage ?: "Failed to remove rule."
                }
        }
    }

    fun saveFinanceSettings(
        monthlyIncomeCents: Long,
        monthlyBudgetCents: Long,
        currencyCode: String,
        githubRepo: String
    ) {
        viewModelScope.launch {
            repository.saveSettings(
                userId = currentUserId,
                monthlyIncomeCents = monthlyIncomeCents,
                monthlyBudgetCents = monthlyBudgetCents,
                currencyCode = currencyCode,
                githubRepo = githubRepo
            ).onSuccess {
                _statusMessage.value = "Preferences saved"
                if (githubRepo.isNotBlank() && githubRepo.trim() != hasCheckedUpdateForRepo) {
                    hasCheckedUpdateForRepo = githubRepo.trim()
                    checkGitHubUpdates(githubRepo.trim(), showNoUpdateToast = false)
                }
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to save preferences."
            }
        }
    }

    private companion object {
        const val TAG = "LedgerVM"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
