package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.CategoryBudget
import com.example.data.model.CategoryCatalog
import com.example.data.model.CustomCategory
import com.example.data.model.MerchantRule
import com.example.data.model.PaymentSource
import com.example.data.model.RecurringPreset
import com.example.data.model.SpendingCategory
import com.example.data.model.SpendingTransaction
import com.example.data.model.Trip
import com.example.data.model.UserFinanceSettings
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import android.util.Log
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.Locale

data class CaptureContext(
    val currencyCode: String = "PHP",
    val activeTripId: String = "",
    val activeTripCurrencyCode: String? = null
)

class LedgerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val legacyDbProvider: (() -> FirebaseFirestore?)? = null
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        legacyDbProvider = {
            val activeDbId = context.applicationContext.getString(R.string.firestore_database_id)
            if (activeDbId != LEGACY_ANDROID_DATABASE_ID) {
                runCatching { FirebaseFirestore.getInstance(LEGACY_ANDROID_DATABASE_ID) }.getOrNull()
            } else {
                null
            }
        }
    )

    private val migrationMutex = Mutex()

    private fun requireActiveUid(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUid != null) {
            check(uid == expectedUid) { "Signed-in user changed; refusing cross-user access." }
        }
        return uid
    }

    fun observeTransactions(userId: String): Flow<List<SpendingTransaction>> {
        val path = "users/$userId/transactions"
        return db.collection("users").document(userId).collection("transactions")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    SpendingTransaction::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.occurredAtMillis }
            }
            .catch { error ->
                logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    fun observeTrips(userId: String): Flow<List<Trip>> {
        val path = "users/$userId/trips"
        return db.collection("users").document(userId).collection("trips")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    Trip::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.startDateMillis }
            }
            .catch { error ->
                logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    fun observeBudgets(userId: String): Flow<List<CategoryBudget>> {
        val path = "users/$userId/budgets"
        return db.collection("users").document(userId).collection("budgets")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CategoryBudget::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    fun observeRecurringPresets(userId: String): Flow<List<RecurringPreset>> {
        val path = "users/$userId/recurringPresets"
        return db.collection("users").document(userId).collection("recurringPresets")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    RecurringPreset::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.label.lowercase(Locale.US) }
            }
            .catch { error ->
                logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    fun observeMerchantRules(userId: String): Flow<List<MerchantRule>> {
        val path = "users/$userId/merchantRules"
        return db.collection("users").document(userId).collection("merchantRules")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    MerchantRule::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.merchantKeyword }
            }
            .catch { error ->
                logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    fun observeSettings(userId: String): Flow<UserFinanceSettings> {
        val path = "users/$userId/settings/preferences"
        return db.collection("users").document(userId)
            .collection("settings").document("preferences")
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        UserFinanceSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: UserFinanceSettings(userId = userId)
                } else {
                    UserFinanceSettings(userId = userId)
                }
            }
            .catch { error ->
                logStreamErrorIfActive(error, OperationType.GET, path, userId)
                throw error
            }
    }

    fun observeCategories(userId: String): Flow<List<CustomCategory>> {
        val path = "users/$userId/categories"
        return db.collection("users").document(userId).collection("categories")
            .whereEqualTo("userId", userId)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CustomCategory::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedBy { it.sortOrder }
            }
            .catch { error ->
                logStreamErrorIfActive(error, OperationType.LIST, path, userId)
                throw error
            }
    }

    suspend fun getCategoriesOnce(userId: String): List<CustomCategory> {
        val path = "users/$userId/categories"
        return try {
            requireActiveUid(userId)
            db.collection("users").document(userId).collection("categories")
                .whereEqualTo("userId", userId)
                .get()
                .await()
                .toObjects(
                    CustomCategory::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            emptyList()
        }
    }

    suspend fun getMerchantRulesOnce(userId: String): List<MerchantRule> {
        val path = "users/$userId/merchantRules"
        return try {
            requireActiveUid(userId)
            db.collection("users").document(userId).collection("merchantRules")
                .whereEqualTo("userId", userId)
                .get()
                .await()
                .toObjects(
                    MerchantRule::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            emptyList()
        }
    }

    suspend fun getCurrencyOnce(userId: String): String {
        return getCaptureContextOnce(userId).currencyCode
    }

    suspend fun getCaptureContextOnce(userId: String): CaptureContext {
        val path = "users/$userId/settings/preferences"
        return try {
            val uid = requireActiveUid(userId)
            val snap = db.collection("users").document(uid)
                .collection("settings").document("preferences")
                .get()
                .await()
            val homeCurrency = snap.getString("currencyCode") ?: "PHP"
            val rawActiveTripId = snap.getString("activeTripId").orEmpty().trim()
            if (rawActiveTripId.isBlank() || !VALID_DOC_ID_REGEX.matches(rawActiveTripId)) {
                CaptureContext(currencyCode = homeCurrency)
            } else {
                val tripSnap = db.collection("users").document(uid)
                    .collection("trips").document(rawActiveTripId)
                    .get()
                    .await()
                if (tripSnap.exists()) {
                    val tripCurrency = tripSnap.getString("currencyCode")?.takeIf { it.isNotBlank() }
                    CaptureContext(
                        currencyCode = homeCurrency,
                        activeTripId = rawActiveTripId,
                        activeTripCurrencyCode = tripCurrency ?: homeCurrency
                    )
                } else {
                    CaptureContext(currencyCode = homeCurrency)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            CaptureContext()
        }
    }

    suspend fun ensureDefaultSettings(userId: String): Result<Unit> {
        val path = "users/$userId/settings/preferences"
        return try {
            val uid = requireActiveUid(userId)
            val ref = db.collection("users").document(uid)
                .collection("settings").document("preferences")
            val existing = ref.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "monthlyIncomeCents" to 400_000L,
                    "monthlyBudgetCents" to 240_000L,
                    "currencyCode" to "PHP",
                    "githubRepo" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addTransaction(
        userId: String,
        merchant: String,
        amountCents: Long,
        categoryId: String,
        paymentSource: PaymentSource,
        note: String = "",
        rawSnippet: String? = null,
        occurredAtMillis: Long = System.currentTimeMillis(),
        needsReview: Boolean = false,
        tripId: String? = null
    ): Result<String> {
        var docPath = "users/$userId/transactions"
        return try {
            val uid = requireActiveUid(userId)
            val cleanMerchant = merchant.trim().take(120)
            require(cleanMerchant.isNotEmpty()) { "Merchant name is required." }
            require(amountCents in 1L..1_000_000_000L) { "Amount must be greater than zero." }
            require(occurredAtMillis > 0L) { "Invalid transaction timestamp." }
            val cleanTripId = tripId?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanTripId != null) {
                require(VALID_DOC_ID_REGEX.matches(cleanTripId)) { "Invalid trip identifier." }
            }
            val safeCategoryId = CategoryCatalog.sanitizeCategoryId(categoryId)

            val docRef = db.collection("users").document(uid)
                .collection("transactions").document()
            docPath = docRef.path

            val model = SpendingTransaction(
                userId = uid,
                merchant = cleanMerchant,
                amountCents = amountCents,
                category = safeCategoryId,
                paymentSource = paymentSource.name,
                note = note.trim().take(300),
                rawSnippet = rawSnippet?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                tripId = cleanTripId,
                occurredAtMillis = occurredAtMillis,
                needsReview = needsReview
            )
            docRef.set(model.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun restoreTransaction(
        userId: String,
        transaction: SpendingTransaction
    ): Result<String> {
        var docPath = "users/$userId/transactions"
        return try {
            val uid = requireActiveUid(userId)
            val cleanMerchant = transaction.merchant.trim().take(120)
            require(cleanMerchant.isNotEmpty()) { "Merchant name is required." }
            require(transaction.amountCents in 1L..1_000_000_000L) { "Invalid amount." }
            val txCol = db.collection("users").document(uid).collection("transactions")
            val docRef = if (transaction.id.isNotBlank() && VALID_DOC_ID_REGEX.matches(transaction.id)) {
                txCol.document(transaction.id)
            } else {
                txCol.document()
            }
            docPath = docRef.path

            val restored = transaction.copy(
                id = docRef.id,
                userId = uid,
                merchant = cleanMerchant,
                category = CategoryCatalog.sanitizeCategoryId(transaction.category),
                paymentSource = PaymentSource.fromRaw(transaction.paymentSource).name,
                note = transaction.note.trim().take(300),
                rawSnippet = transaction.rawSnippet?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                tripId = transaction.tripId?.trim()?.takeIf { it.isNotEmpty() && VALID_DOC_ID_REGEX.matches(it) },
                occurredAtMillis = transaction.occurredAtMillis.takeIf { it > 0L } ?: System.currentTimeMillis()
            )
            docRef.set(restored.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTransaction(
        userId: String,
        transactionId: String,
        merchant: String,
        amountCents: Long,
        categoryId: String,
        paymentSource: PaymentSource,
        note: String,
        occurredAtMillis: Long,
        needsReview: Boolean = false,
        tripId: String? = null
    ): Result<Unit> {
        val docPath = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireActiveUid(userId)
            require(transactionId.isNotBlank()) { "Transaction ID cannot be blank." }
            val cleanMerchant = merchant.trim().take(120)
            require(cleanMerchant.isNotEmpty()) { "Merchant name is required." }
            require(amountCents in 1L..1_000_000_000L) { "Amount must be greater than zero." }
            require(occurredAtMillis > 0L) { "Invalid transaction timestamp." }
            val cleanTripId = tripId?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanTripId != null) {
                require(VALID_DOC_ID_REGEX.matches(cleanTripId)) { "Invalid trip identifier." }
            }
            val safeCategoryId = CategoryCatalog.sanitizeCategoryId(categoryId)

            val updates = mapOf(
                "merchant" to cleanMerchant,
                "amountCents" to amountCents,
                "category" to safeCategoryId,
                "paymentSource" to paymentSource.name,
                "note" to note.trim().take(300),
                "tripId" to (cleanTripId ?: FieldValue.delete()),
                "occurredAtMillis" to occurredAtMillis,
                "needsReview" to needsReview,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid)
                .collection("transactions").document(transactionId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(userId: String, transactionId: String): Result<Unit> {
        val docPath = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireActiveUid(userId)
            require(transactionId.isNotBlank()) { "Transaction ID cannot be blank." }
            db.collection("users").document(uid)
                .collection("transactions").document(transactionId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun getTransactionOnce(userId: String, transactionId: String): SpendingTransaction? {
        val docPath = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireActiveUid(userId)
            if (transactionId.isBlank() || !VALID_DOC_ID_REGEX.matches(transactionId)) return null
            val snap = db.collection("users").document(uid)
                .collection("transactions").document(transactionId)
                .get()
                .await()
            if (!snap.exists()) null else snap.toObject(
                SpendingTransaction::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            null
        }
    }

    suspend fun getTripsOnce(userId: String): List<Trip> {
        val path = "users/$userId/trips"
        return try {
            val uid = requireActiveUid(userId)
            db.collection("users").document(uid)
                .collection("trips")
                .whereEqualTo("userId", uid)
                .get()
                .await()
                .toObjects(
                    Trip::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
                .sortedByDescending { it.startDateMillis }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            emptyList()
        }
    }

    suspend fun confirmTransactionById(userId: String, transactionId: String): Result<Unit> {
        val docPath = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireActiveUid(userId)
            require(transactionId.isNotBlank() && VALID_DOC_ID_REGEX.matches(transactionId)) {
                "Invalid transaction ID."
            }
            db.collection("users").document(uid)
                .collection("transactions").document(transactionId)
                .update(
                    mapOf(
                        "needsReview" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun confirmTransactionsBatch(userId: String, transactionIds: List<String>): Result<Int> {
        val docPath = "users/$userId/transactions"
        return try {
            val uid = requireActiveUid(userId)
            val targetIds = transactionIds.distinct()
                .filter { it.isNotBlank() && VALID_DOC_ID_REGEX.matches(it) }
            if (targetIds.isEmpty()) return Result.success(0)

            val txCol = db.collection("users").document(uid).collection("transactions")
            for (chunk in targetIds.chunked(BATCH_WRITE_LIMIT)) {
                val batch = db.batch()
                chunk.forEach { txId ->
                    batch.update(
                        txCol.document(txId),
                        mapOf(
                            "needsReview" to false,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(targetIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addTrip(
        userId: String,
        name: String,
        startDateMillis: Long,
        endDateMillis: Long,
        budgetCents: Long,
        currencyCode: String,
        exchangeRateToHome: Double,
        note: String = ""
    ): Result<String> {
        var docPath = "users/$userId/trips"
        return try {
            val uid = requireActiveUid(userId)
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Trip name is required." }
            require(startDateMillis > 0L) { "Valid trip start date is required." }
            require(endDateMillis == 0L || endDateMillis >= startDateMillis) {
                "End date cannot be earlier than start date."
            }
            val safeBudget = budgetCents.coerceIn(0L, 10_000_000_000L)
            val safeCurrency = sanitizeCurrency(currencyCode)
            val safeRate = exchangeRateToHome.coerceIn(0.0001, 100_000.0)

            val docRef = db.collection("users").document(uid)
                .collection("trips").document()
            docPath = docRef.path

            val model = Trip(
                userId = uid,
                name = cleanName,
                startDateMillis = startDateMillis,
                endDateMillis = endDateMillis,
                budgetCents = safeBudget,
                currencyCode = safeCurrency,
                exchangeRateToHome = safeRate,
                note = note.trim().take(200)
            )
            docRef.set(model.toCreateMap(uid)).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTrip(
        userId: String,
        tripId: String,
        name: String,
        startDateMillis: Long,
        endDateMillis: Long,
        budgetCents: Long,
        currencyCode: String,
        exchangeRateToHome: Double,
        note: String = ""
    ): Result<Unit> {
        val docPath = "users/$userId/trips/$tripId"
        return try {
            val uid = requireActiveUid(userId)
            require(tripId.isNotBlank() && VALID_DOC_ID_REGEX.matches(tripId)) { "Invalid trip ID." }
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Trip name is required." }
            require(startDateMillis > 0L) { "Valid trip start date is required." }
            require(endDateMillis == 0L || endDateMillis >= startDateMillis) {
                "End date cannot be earlier than start date."
            }
            val safeBudget = budgetCents.coerceIn(0L, 10_000_000_000L)
            val safeCurrency = sanitizeCurrency(currencyCode)
            val safeRate = exchangeRateToHome.coerceIn(0.0001, 100_000.0)

            db.collection("users").document(uid)
                .collection("trips").document(tripId)
                .update(
                    mapOf(
                        "name" to cleanName,
                        "startDateMillis" to startDateMillis,
                        "endDateMillis" to endDateMillis,
                        "budgetCents" to safeBudget,
                        "currencyCode" to safeCurrency,
                        "exchangeRateToHome" to safeRate,
                        "note" to note.trim().take(200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTrip(userId: String, tripId: String): Result<Unit> {
        val docPath = "users/$userId/trips/$tripId"
        return try {
            val uid = requireActiveUid(userId)
            require(tripId.isNotBlank() && VALID_DOC_ID_REGEX.matches(tripId)) { "Invalid trip ID." }

            // Detach linked transactions cleanly so no orphaned tripId remains
            val linkedSnap = db.collection("users").document(uid)
                .collection("transactions")
                .whereEqualTo("userId", uid)
                .whereEqualTo("tripId", tripId)
                .get()
                .await()

            for (chunk in linkedSnap.documents.chunked(BATCH_WRITE_LIMIT)) {
                val batch = db.batch()
                chunk.forEach { doc ->
                    batch.update(
                        doc.reference,
                        mapOf(
                            "tripId" to FieldValue.delete(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }

            // Clear activeTripId if this trip was currently active
            val prefsRef = db.collection("users").document(uid)
                .collection("settings").document("preferences")
            val prefsSnap = prefsRef.get().await()
            if (prefsSnap.exists() && prefsSnap.getString("activeTripId") == tripId) {
                prefsRef.update(
                    mapOf(
                        "activeTripId" to "",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            db.collection("users").document(uid)
                .collection("trips").document(tripId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setActiveTripId(userId: String, tripId: String?): Result<Unit> {
        val docPath = "users/$userId/settings/preferences"
        return try {
            val uid = requireActiveUid(userId)
            val cleanTripId = tripId?.trim().orEmpty()
            if (cleanTripId.isNotEmpty()) {
                require(VALID_DOC_ID_REGEX.matches(cleanTripId)) { "Invalid trip ID." }
            }
            val ref = db.collection("users").document(uid)
                .collection("settings").document("preferences")
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "activeTripId" to cleanTripId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "monthlyIncomeCents" to 400_000L,
                        "monthlyBudgetCents" to 240_000L,
                        "currencyCode" to "PHP",
                        "githubRepo" to "",
                        "activeTripId" to cleanTripId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun bulkAssignTransactionsToTrip(
        userId: String,
        transactionIds: List<String>,
        tripId: String?
    ): Result<Int> {
        val docPath = "users/$userId/transactions"
        return try {
            val uid = requireActiveUid(userId)
            val cleanTripId = tripId?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanTripId != null) {
                require(VALID_DOC_ID_REGEX.matches(cleanTripId)) { "Invalid trip ID." }
            }
            val targetIds = transactionIds.distinct().filter { it.isNotBlank() && VALID_DOC_ID_REGEX.matches(it) }
            if (targetIds.isEmpty()) return Result.success(0)

            val value: Any = cleanTripId ?: FieldValue.delete()
            val txCol = db.collection("users").document(uid).collection("transactions")
            for (chunk in targetIds.chunked(BATCH_WRITE_LIMIT)) {
                val batch = db.batch()
                chunk.forEach { txId ->
                    batch.update(
                        txCol.document(txId),
                        mapOf(
                            "tripId" to value,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(targetIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertCustomCategory(
        userId: String,
        existingId: String?,
        name: String,
        shortLabel: String,
        iconKey: String,
        colorHex: String,
        defaultBudgetCents: Long,
        sortOrder: Int
    ): Result<String> {
        val cleanName = name.trim().take(40)
        require(cleanName.isNotEmpty()) { "Category name is required." }
        val cleanShort = shortLabel.trim().take(16).ifBlank { cleanName.take(12) }
        val cleanIcon = iconKey.trim().replace(Regex("[^a-zA-Z0-9_]"), "_").take(40).ifBlank { "star" }
        val cleanHex = CategoryCatalog.normalizeColorHex(colorHex)
        val safeBudget = defaultBudgetCents.coerceIn(0L, 1_000_000_000L)
        val safeSort = sortOrder.coerceIn(0, 10_000)

        val targetId = existingId?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
            CategoryCatalog.sanitizeCategoryId(raw)
        } ?: CategoryCatalog.generateCustomCategoryId(cleanName)
        val isBuiltInOverride = SpendingCategory.entries.any { it.name == targetId }
        val docPath = "users/$userId/categories/$targetId"

        return try {
            val uid = requireActiveUid(userId)
            val ref = db.collection("users").document(uid)
                .collection("categories").document(targetId)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "name" to cleanName,
                        "shortLabel" to cleanShort,
                        "iconKey" to cleanIcon,
                        "colorHex" to cleanHex,
                        "defaultBudgetCents" to safeBudget,
                        "sortOrder" to safeSort,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val model = CustomCategory(
                    id = targetId,
                    userId = uid,
                    name = cleanName,
                    shortLabel = cleanShort,
                    iconKey = cleanIcon,
                    colorHex = cleanHex,
                    defaultBudgetCents = safeBudget,
                    builtInOverride = isBuiltInOverride,
                    sortOrder = safeSort
                )
                ref.set(model.toCreateMap(uid)).await()
            }
            Result.success(targetId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCategoryAndReassignToOther(
        userId: String,
        categoryId: String
    ): Result<Unit> {
        val safeCategoryId = CategoryCatalog.sanitizeCategoryId(categoryId)
        val isBuiltIn = SpendingCategory.entries.any { it.name == safeCategoryId }
        val docPath = "users/$userId/categories/$safeCategoryId"
        return try {
            val uid = requireActiveUid(userId)
            val userDoc = db.collection("users").document(uid)

            if (!isBuiltIn) {
                val txMatches = userDoc.collection("transactions")
                    .whereEqualTo("userId", uid)
                    .whereEqualTo("category", safeCategoryId)
                    .get()
                    .await()
                for (chunk in txMatches.documents.chunked(BATCH_WRITE_LIMIT)) {
                    val batch = db.batch()
                    chunk.forEach { doc ->
                        batch.update(
                            doc.reference,
                            mapOf(
                                "category" to SpendingCategory.OTHER.name,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }

                val presetMatches = userDoc.collection("recurringPresets")
                    .whereEqualTo("userId", uid)
                    .whereEqualTo("category", safeCategoryId)
                    .get()
                    .await()
                for (chunk in presetMatches.documents.chunked(BATCH_WRITE_LIMIT)) {
                    val batch = db.batch()
                    chunk.forEach { doc ->
                        batch.update(
                            doc.reference,
                            mapOf(
                                "category" to SpendingCategory.OTHER.name,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }

                val ruleMatches = userDoc.collection("merchantRules")
                    .whereEqualTo("userId", uid)
                    .whereEqualTo("category", safeCategoryId)
                    .get()
                    .await()
                for (chunk in ruleMatches.documents.chunked(BATCH_WRITE_LIMIT)) {
                    val batch = db.batch()
                    chunk.forEach { doc ->
                        batch.update(
                            doc.reference,
                            mapOf(
                                "category" to SpendingCategory.OTHER.name,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    batch.commit().await()
                }

                userDoc.collection("budgets").document(safeCategoryId).delete().await()
            }

            userDoc.collection("categories").document(safeCategoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertCategoryBudget(
        userId: String,
        categoryId: String,
        monthlyLimitCents: Long
    ): Result<Unit> {
        val safeCategoryId = CategoryCatalog.sanitizeCategoryId(categoryId)
        val docPath = "users/$userId/budgets/$safeCategoryId"
        return try {
            val uid = requireActiveUid(userId)
            require(monthlyLimitCents in 0L..1_000_000_000L) { "Budget limit out of bounds." }
            val ref = db.collection("users").document(uid)
                .collection("budgets").document(safeCategoryId)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "monthlyLimitCents" to monthlyLimitCents,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "category" to safeCategoryId,
                        "monthlyLimitCents" to monthlyLimitCents,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addRecurringPreset(
        userId: String,
        label: String,
        merchant: String,
        amountCents: Long,
        categoryId: String,
        paymentSource: PaymentSource
    ): Result<Unit> {
        var docPath = "users/$userId/recurringPresets"
        return try {
            val uid = requireActiveUid(userId)
            val cleanLabel = label.trim().take(40)
            val cleanMerchant = merchant.trim().take(120)
            require(cleanLabel.isNotEmpty()) { "Preset label is required." }
            require(cleanMerchant.isNotEmpty()) { "Merchant name is required." }
            require(amountCents in 1L..1_000_000_000L) { "Amount must be greater than zero." }
            val safeCategoryId = CategoryCatalog.sanitizeCategoryId(categoryId)

            val docRef = db.collection("users").document(uid)
                .collection("recurringPresets").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "label" to cleanLabel,
                    "merchant" to cleanMerchant,
                    "amountCents" to amountCents,
                    "category" to safeCategoryId,
                    "paymentSource" to paymentSource.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRecurringPreset(userId: String, presetId: String): Result<Unit> {
        val docPath = "users/$userId/recurringPresets/$presetId"
        return try {
            val uid = requireActiveUid(userId)
            require(presetId.isNotBlank())
            db.collection("users").document(uid)
                .collection("recurringPresets").document(presetId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertMerchantRule(
        userId: String,
        merchantKeyword: String,
        categoryId: String
    ): Result<Unit> {
        val normalized = merchantKeyword.trim().lowercase(Locale.US).take(100)
        val docId = normalized.replace(Regex("[^a-z0-9_\\-]"), "_").take(120).ifBlank { "rule" }
        val docPath = "users/$userId/merchantRules/$docId"
        return try {
            val uid = requireActiveUid(userId)
            require(normalized.isNotEmpty()) { "Keyword cannot be empty." }
            val safeCategoryId = CategoryCatalog.sanitizeCategoryId(categoryId)
            val ref = db.collection("users").document(uid)
                .collection("merchantRules").document(docId)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "merchantKeyword" to normalized,
                        "category" to safeCategoryId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "merchantKeyword" to normalized,
                        "category" to safeCategoryId,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMerchantRule(userId: String, ruleId: String): Result<Unit> {
        val docPath = "users/$userId/merchantRules/$ruleId"
        return try {
            val uid = requireActiveUid(userId)
            require(ruleId.isNotBlank())
            db.collection("users").document(uid)
                .collection("merchantRules").document(ruleId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveSettings(
        userId: String,
        monthlyIncomeCents: Long,
        monthlyBudgetCents: Long,
        currencyCode: String,
        githubRepo: String
    ): Result<Unit> {
        val docPath = "users/$userId/settings/preferences"
        return try {
            val uid = requireActiveUid(userId)
            val safeIncome = monthlyIncomeCents.coerceIn(0L, 10_000_000_000L)
            val safeBudget = monthlyBudgetCents.coerceIn(0L, 10_000_000_000L)
            val safeCurrency = sanitizeCurrency(currencyCode)
            val safeRepo = githubRepo.trim().take(120)

            val ref = db.collection("users").document(uid)
                .collection("settings").document("preferences")
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "monthlyIncomeCents" to safeIncome,
                        "monthlyBudgetCents" to safeBudget,
                        "currencyCode" to safeCurrency,
                        "githubRepo" to safeRepo,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "monthlyIncomeCents" to safeIncome,
                        "monthlyBudgetCents" to safeBudget,
                        "currencyCode" to safeCurrency,
                        "githubRepo" to safeRepo,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun migrateLegacyRecordsIfNeeded(userId: String): Result<Int> = migrationMutex.withLock {
        val docPath = "users/$userId"
        return@withLock try {
            val uid = requireActiveUid(userId)
            val legacyDb = legacyDbProvider?.invoke() ?: return@withLock Result.success(0)
            if (legacyDb === db) return@withLock Result.success(0)

            var migratedCount = 0
            val pendingWrites = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            val legacyTxSnap = readLegacyOrNull {
                legacyDb.collection("users").document(uid).collection("transactions")
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()
            }
            if (legacyTxSnap != null && !legacyTxSnap.isEmpty) {
                val existingTxIds = db.collection("users").document(uid).collection("transactions")
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()
                    .documents
                    .mapTo(HashSet()) { it.id }

                for (doc in legacyTxSnap.documents) {
                    val targetId = safeDocId(doc.id, "legacy_tx")
                    if (targetId in existingTxIds) continue
                    val tx = doc.toObject(
                        SpendingTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: continue
                    val cleanMerchant = tx.merchant.trim().take(120)
                    if (cleanMerchant.isEmpty() || tx.amountCents !in 1L..1_000_000_000L) continue
                    val safeOccurredAt = tx.occurredAtMillis.takeIf { it > 0L }
                        ?: tx.createdAt?.toDate()?.time
                        ?: System.currentTimeMillis()
                    val normalized = SpendingTransaction(
                        userId = uid,
                        merchant = cleanMerchant,
                        amountCents = tx.amountCents,
                        category = CategoryCatalog.sanitizeCategoryId(tx.category),
                        paymentSource = PaymentSource.fromRaw(tx.paymentSource).name,
                        note = tx.note.trim().take(300),
                        rawSnippet = tx.rawSnippet?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                        occurredAtMillis = safeOccurredAt,
                        needsReview = tx.needsReview
                    )
                    val targetRef = db.collection("users").document(uid)
                        .collection("transactions").document(targetId)
                    pendingWrites.add(targetRef to normalized.toCreateMap(uid))
                    existingTxIds.add(targetId)
                }
            }

            val legacyBudgetsSnap = readLegacyOrNull {
                legacyDb.collection("users").document(uid).collection("budgets")
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()
            }
            if (legacyBudgetsSnap != null && !legacyBudgetsSnap.isEmpty) {
                val existingBudgetIds = db.collection("users").document(uid).collection("budgets")
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()
                    .documents
                    .mapTo(HashSet()) { it.id }

                for (doc in legacyBudgetsSnap.documents) {
                    val budget = doc.toObject(
                        CategoryBudget::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: continue
                    val catId = CategoryCatalog.sanitizeCategoryId(budget.category.ifBlank { doc.id })
                    if (catId in existingBudgetIds) continue
                    val limitCents = budget.monthlyLimitCents.coerceIn(0L, 1_000_000_000L)
                    val targetRef = db.collection("users").document(uid)
                        .collection("budgets").document(catId)
                    pendingWrites.add(
                        targetRef to mapOf(
                            "userId" to uid,
                            "category" to catId,
                            "monthlyLimitCents" to limitCents,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    existingBudgetIds.add(catId)
                }
            }

            val legacyPresetsSnap = readLegacyOrNull {
                legacyDb.collection("users").document(uid).collection("recurringPresets")
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()
            }
            if (legacyPresetsSnap != null && !legacyPresetsSnap.isEmpty) {
                val existingPresetIds = db.collection("users").document(uid).collection("recurringPresets")
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()
                    .documents
                    .mapTo(HashSet()) { it.id }

                for (doc in legacyPresetsSnap.documents) {
                    val targetId = safeDocId(doc.id, "legacy_preset")
                    if (targetId in existingPresetIds) continue
                    val preset = doc.toObject(
                        RecurringPreset::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: continue
                    val cleanLabel = preset.label.trim().take(40)
                    val cleanMerchant = preset.merchant.trim().take(120)
                    if (cleanLabel.isEmpty() || cleanMerchant.isEmpty() || preset.amountCents !in 1L..1_000_000_000L) {
                        continue
                    }
                    val targetRef = db.collection("users").document(uid)
                        .collection("recurringPresets").document(targetId)
                    pendingWrites.add(
                        targetRef to mapOf(
                            "userId" to uid,
                            "label" to cleanLabel,
                            "merchant" to cleanMerchant,
                            "amountCents" to preset.amountCents,
                            "category" to CategoryCatalog.sanitizeCategoryId(preset.category),
                            "paymentSource" to preset.paymentSourceEnum.name,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    existingPresetIds.add(targetId)
                }
            }

            val legacyRulesSnap = readLegacyOrNull {
                legacyDb.collection("users").document(uid).collection("merchantRules")
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()
            }
            if (legacyRulesSnap != null && !legacyRulesSnap.isEmpty) {
                val existingRuleIds = db.collection("users").document(uid).collection("merchantRules")
                    .whereEqualTo("userId", uid)
                    .get()
                    .await()
                    .documents
                    .mapTo(HashSet()) { it.id }

                for (doc in legacyRulesSnap.documents) {
                    val rule = doc.toObject(
                        MerchantRule::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: continue
                    val keyword = rule.merchantKeyword.trim().lowercase(Locale.US).take(100)
                    if (keyword.isEmpty()) continue
                    val targetId = if (VALID_DOC_ID_REGEX.matches(doc.id)) {
                        doc.id
                    } else {
                        keyword.replace(Regex("[^a-z0-9_\\-]"), "_").take(120).ifBlank { "rule" }
                    }
                    if (targetId in existingRuleIds) continue
                    val targetRef = db.collection("users").document(uid)
                        .collection("merchantRules").document(targetId)
                    pendingWrites.add(
                        targetRef to mapOf(
                            "userId" to uid,
                            "merchantKeyword" to keyword,
                            "category" to CategoryCatalog.sanitizeCategoryId(rule.category),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    existingRuleIds.add(targetId)
                }
            }

            if (pendingWrites.isNotEmpty()) {
                for (chunk in pendingWrites.chunked(BATCH_WRITE_LIMIT)) {
                    val batch = db.batch()
                    chunk.forEach { (ref, payload) -> batch.set(ref, payload) }
                    batch.commit().await()
                }
                migratedCount += pendingWrites.size
            }

            val legacySettingsSnap = readLegacyOrNull {
                legacyDb.collection("users").document(uid)
                    .collection("settings").document("preferences")
                    .get()
                    .await()
            }
            if (legacySettingsSnap != null && legacySettingsSnap.exists()) {
                val legacySettings = legacySettingsSnap.toObject(
                    UserFinanceSettings::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserFinanceSettings(userId = uid)
                val currentSettingsSnap = db.collection("users").document(uid)
                    .collection("settings").document("preferences")
                    .get()
                    .await()
                val currentSettings = if (currentSettingsSnap.exists()) {
                    currentSettingsSnap.toObject(
                        UserFinanceSettings::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: UserFinanceSettings(userId = uid)
                } else {
                    null
                }
                val shouldCopySettings = currentSettings == null ||
                    (currentSettings.isUntouchedDefaults() && !legacySettings.isUntouchedDefaults())
                if (shouldCopySettings) {
                    saveSettings(
                        userId = uid,
                        monthlyIncomeCents = legacySettings.monthlyIncomeCents,
                        monthlyBudgetCents = legacySettings.monthlyBudgetCents,
                        currencyCode = legacySettings.currencyCode,
                        githubRepo = legacySettings.githubRepo
                    ).getOrThrow()
                    migratedCount++
                }
            }

            Result.success(migratedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun <T> readLegacyOrNull(block: suspend () -> T): T? {
        return try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.NOT_FOUND ||
                e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            ) {
                Log.i(TAG, "No accessible legacy records (${e.code}): ${e.message}")
                null
            } else {
                throw e
            }
        }
    }

    private fun sanitizeCurrency(currencyCode: String): String {
        val upper = currencyCode.trim().uppercase(Locale.US)
        return if (upper in listOf("PHP", "USD", "EUR", "GBP", "JPY", "SGD", "AUD", "CAD")) {
            upper
        } else {
            "PHP"
        }
    }

    private fun UserFinanceSettings.isUntouchedDefaults(): Boolean =
        monthlyIncomeCents == 400_000L &&
            monthlyBudgetCents == 240_000L &&
            currencyCode == "PHP" &&
            githubRepo.isBlank() &&
            activeTripId.isBlank()

    private fun safeDocId(rawId: String, prefix: String): String {
        if (VALID_DOC_ID_REGEX.matches(rawId)) return rawId
        val sanitized = rawId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .trim('_')
            .take(100)
            .ifBlank { rawId.hashCode().toUInt().toString(16) }
        return "${prefix}_$sanitized".take(128)
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        operationType: OperationType,
        path: String,
        userId: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    companion object {
        private const val TAG = "LedgerRepository"
        const val LEGACY_ANDROID_DATABASE_ID =
            "ai-studio-android-sageledg-b3129cfd-87b7-4e44-8114-5b3fc057fe61"
        private const val BATCH_WRITE_LIMIT = 400
        private val VALID_DOC_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
    }
}
