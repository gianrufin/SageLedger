package com.example.notifications

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FlightTakeoff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.CurrencyFormatter
import com.example.core.configureAppCheck
import com.example.data.model.AccentThemePalette
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryDisplayInfo
import com.example.data.model.SpendingCategory
import com.example.data.model.SpendingTransaction
import com.example.data.model.ThemeModePreference
import com.example.data.model.Trip
import com.example.data.preferences.AppPreferencesStore
import com.example.data.repository.LedgerRepository
import com.example.ui.components.CrispCard
import com.example.ui.components.LedgerMotion
import com.example.ui.components.icon
import com.example.ui.components.rememberLedgerHaptics
import com.example.ui.theme.LocalLedgerExtraColors
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.SageLedgerTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToLong

class QuickEditNotificationActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)

        if (FirebaseApp.getApps(applicationContext).isEmpty()) {
            runCatching { FirebaseApp.initializeApp(applicationContext) }
        }

        val uid = Firebase.auth.currentUser?.uid
        val txId = intent?.getStringExtra(SpendingAlertNotifier.EXTRA_TRANSACTION_ID).orEmpty()
        val notifId = intent?.getIntExtra(
            SpendingAlertNotifier.EXTRA_NOTIFICATION_ID,
            txId.hashCode()
        ) ?: txId.hashCode()

        if (uid.isNullOrBlank() || txId.isBlank()) {
            Toast.makeText(
                applicationContext,
                if (uid.isNullOrBlank()) "Please sign in to SageLedger first." else "Transaction unavailable.",
                Toast.LENGTH_SHORT
            ).show()
            finish()
            return
        }

        val prefsStore = AppPreferencesStore(applicationContext)
        val repository = LedgerRepository(applicationContext)

        setContent {
            val themeMode by prefsStore.themeModeFlow.collectAsStateWithLifecycle(ThemeModePreference.SYSTEM)
            val accentPalette by prefsStore.accentPaletteFlow.collectAsStateWithLifecycle(AccentThemePalette.SAGE_EMERALD)
            val privacyMasked by prefsStore.privacyMaskFlow.collectAsStateWithLifecycle(false)
            val isDark = when (themeMode) {
                ThemeModePreference.SYSTEM -> isSystemInDarkTheme()
                ThemeModePreference.LIGHT -> false
                ThemeModePreference.DARK -> true
            }

            SageLedgerTheme(
                darkTheme = isDark,
                accentPalette = accentPalette,
                privacyMasked = privacyMasked
            ) {
                QuickEditFloatingOverlay(
                    uid = uid,
                    transactionId = txId,
                    notificationId = notifId,
                    repository = repository,
                    onFinished = { finish() }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickEditFloatingOverlay(
    uid: String,
    transactionId: String,
    notificationId: Int,
    repository: LedgerRepository,
    onFinished: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val extraColors = LocalLedgerExtraColors.current
    val haptics = rememberLedgerHaptics()
    val scope = rememberCoroutineScope()

    var isLoading by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var cardVisible by remember { mutableStateOf(false) }
    var transaction by remember { mutableStateOf<SpendingTransaction?>(null) }
    var trips by remember { mutableStateOf<List<Trip>>(emptyList()) }
    var categories by remember { mutableStateOf(CategoryCatalog.defaultCategories()) }
    var homeCurrencyCode by remember { mutableStateOf("PHP") }

    var merchant by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf(SpendingCategory.OTHER.name) }
    var selectedTripId by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        cardVisible = true
    }

    LaunchedEffect(uid, transactionId) {
        val loadedTx = repository.getTransactionOnce(uid, transactionId)
        if (loadedTx == null) {
            Toast.makeText(context.applicationContext, "Capture entry no longer exists.", Toast.LENGTH_SHORT).show()
            SpendingAlertNotifier.cancelNotification(context.applicationContext, transactionId, notificationId)
            onFinished()
            return@LaunchedEffect
        }
        val loadedTrips = repository.getTripsOnce(uid)
        val loadedCategories = CategoryCatalog.merge(repository.getCategoriesOnce(uid))
        val currency = repository.getCurrencyOnce(uid)

        transaction = loadedTx
        trips = loadedTrips
        categories = loadedCategories
        homeCurrencyCode = currency
        merchant = loadedTx.merchant
        amountText = String.format(Locale.US, "%.2f", loadedTx.amountCents / 100.0)
        selectedCategoryId = CategoryCatalog.resolveFromList(loadedTx.category, loadedCategories).id
        selectedTripId = loadedTx.tripId?.takeIf { it.isNotBlank() }
        isLoading = false
    }

    val activeCurrency = remember(selectedTripId, trips, homeCurrencyCode) {
        selectedTripId?.let { id -> trips.firstOrNull { it.id == id }?.currencyCode } ?: homeCurrencyCode
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = cardVisible,
            enter = fadeIn(animationSpec = LedgerMotion.StandardSpring) +
                scaleIn(initialScale = 0.94f, animationSpec = LedgerMotion.StandardSpring)
        ) {
            CrispCard(
                shape = RoundedCornerShape(26.dp),
                containerColor = MaterialTheme.colorScheme.surface,
                borderColor = extraColors.hairlineBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 440.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("quick_edit_floating_card")
            ) {
            if (isLoading || transaction == null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            } else {
                val tx = transaction!!
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "${tx.paymentSourceEnum.shortLabel.uppercase(Locale.US)} CAPTURE",
                                    style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(
                                text = "Quick Edit Alert",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                enabled = !isSaving,
                                onClick = {
                                    isSaving = true
                                    scope.launch {
                                        repository.deleteTransaction(uid, tx.id)
                                            .onSuccess {
                                                haptics.tick()
                                                SpendingAlertNotifier.cancelNotification(
                                                    context.applicationContext,
                                                    tx.id,
                                                    notificationId
                                                )
                                                Toast.makeText(context.applicationContext, "Alert removed", Toast.LENGTH_SHORT).show()
                                                onFinished()
                                            }
                                            .onFailure {
                                                isSaving = false
                                                errorMessage = it.localizedMessage ?: "Failed to delete alert."
                                            }
                                    }
                                },
                                modifier = Modifier.testTag("quick_edit_delete_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete captured alert",
                                    tint = extraColors.expenseCoral
                                )
                            }
                            IconButton(
                                enabled = !isSaving,
                                onClick = onFinished,
                                modifier = Modifier.testTag("quick_edit_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close quick edit",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (!tx.rawSnippet.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(0.8.dp, extraColors.hairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = tx.rawSnippet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = merchant,
                        onValueChange = {
                            merchant = it.take(120)
                            errorMessage = null
                        },
                        label = { Text("Store / Merchant") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_edit_merchant_input")
                    )

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { input ->
                            val filtered = input.filter { it.isDigit() || it == '.' }
                            if (filtered.count { it == '.' } <= 1) {
                                amountText = filtered
                                errorMessage = null
                            }
                        },
                        label = { Text("Amount ($activeCurrency)") },
                        prefix = { Text("${CurrencyFormatter.symbolFor(activeCurrency)} ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_edit_amount_input")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Category",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            categories.forEach { cat ->
                                val selected = selectedCategoryId == cat.id
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        haptics.tick()
                                        selectedCategoryId = cat.id
                                    },
                                    label = { Text(cat.shortLabel) },
                                    leadingIcon = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(cat.color)
                                            )
                                            Icon(
                                                imageVector = cat.icon(),
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                )
                            }
                        }
                    }

                    if (trips.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Budget Scope",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = selectedTripId == null,
                                    onClick = {
                                        haptics.tick()
                                        selectedTripId = null
                                    },
                                    label = { Text("Regular Monthly") }
                                )
                                trips.forEach { trip ->
                                    FilterChip(
                                        selected = selectedTripId == trip.id,
                                        onClick = {
                                            haptics.tick()
                                            selectedTripId = trip.id
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Rounded.FlightTakeoff,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        },
                                        label = { Text("${trip.name} (${trip.currencyCode})") }
                                    )
                                }
                            }
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isSaving,
                            onClick = onFinished,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            enabled = !isSaving,
                            onClick = {
                                val cleanMerchant = merchant.trim()
                                val cents = amountText.toDoubleOrNull()?.let { (it * 100.0).roundToLong() } ?: 0L
                                when {
                                    cleanMerchant.isEmpty() -> errorMessage = "Enter a merchant name."
                                    cents <= 0L -> errorMessage = "Enter an amount above zero."
                                    else -> {
                                        isSaving = true
                                        scope.launch {
                                            repository.updateTransaction(
                                                userId = uid,
                                                transactionId = tx.id,
                                                merchant = cleanMerchant,
                                                amountCents = cents,
                                                categoryId = selectedCategoryId,
                                                paymentSource = tx.paymentSourceEnum,
                                                note = tx.note,
                                                occurredAtMillis = tx.occurredAtMillis,
                                                needsReview = false,
                                                tripId = selectedTripId
                                            ).onSuccess {
                                                haptics.confirm()
                                                SpendingAlertNotifier.cancelNotification(
                                                    context.applicationContext,
                                                    tx.id,
                                                    notificationId
                                                )
                                                Toast.makeText(
                                                    context.applicationContext,
                                                    "Saved & confirmed",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                                onFinished()
                                            }.onFailure { err ->
                                                isSaving = false
                                                errorMessage = err.localizedMessage ?: "Could not save changes."
                                            }
                                        }
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.4f)
                                .testTag("quick_edit_save_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Save & Confirm")
                        }
                    }
                }
            }
        }
        }
    }
}
