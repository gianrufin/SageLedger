package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.CsvExporter
import com.example.core.configureAppCheck
import com.example.data.categorization.MerchantCategorizer
import com.example.data.model.AccentThemePalette
import com.example.data.model.CategoryCatalog
import com.example.data.model.SpendingTransaction
import com.example.data.model.ThemeModePreference
import com.example.data.model.Trip
import com.example.data.preferences.AppPreferencesStore
import com.example.data.remote.GitHubUpdateRepository
import com.example.data.repository.LedgerRepository
import com.example.notifications.SpendingAlertNotifier
import com.example.notifications.TransactionNotificationListenerService
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.OnboardingScreen
import com.example.ui.auth.performSignOut
import com.example.ui.components.LedgerMotion
import com.example.ui.components.springPressScale
import com.example.ui.screens.AddRecurringPresetDialog
import com.example.ui.screens.CreateEditTripDialog
import com.example.ui.screens.ManualEntrySheet
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.PlanScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TripDetailSheet
import com.example.ui.theme.LocalLedgerExtraColors
import com.example.ui.theme.PlusJakartaSansFamily
import com.example.ui.theme.SageLedgerTheme
import com.example.ui.viewmodel.LedgerViewModel
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

private const val ROUTE_OVERVIEW = "overview"
private const val ROUTE_REPORTS = "reports"
private const val ROUTE_PLAN = "plan"
private const val ROUTE_SETTINGS = "settings"

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {

    private var deepLinkTransactionId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)
        enableEdgeToEdge()
        deepLinkTransactionId = intent?.getStringExtra(SpendingAlertNotifier.EXTRA_TRANSACTION_ID)

        val preferencesStore = AppPreferencesStore(applicationContext)

        setContent {
            val themeMode by preferencesStore.themeModeFlow.collectAsStateWithLifecycle(
                initialValue = ThemeModePreference.SYSTEM
            )
            val accentPalette by preferencesStore.accentPaletteFlow.collectAsStateWithLifecycle(
                initialValue = AccentThemePalette.SAGE_EMERALD
            )
            val privacyMasked by preferencesStore.privacyMaskFlow.collectAsStateWithLifecycle(
                initialValue = false
            )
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
                SageLedgerRoot(
                    preferencesStore = preferencesStore,
                    deepLinkTransactionId = deepLinkTransactionId,
                    onConsumeDeepLink = { deepLinkTransactionId = null }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        TransactionNotificationListenerService.requestRebindIfNeeded(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkTransactionId = intent.getStringExtra(SpendingAlertNotifier.EXTRA_TRANSACTION_ID)
    }
}

@Composable
private fun SageLedgerRoot(
    preferencesStore: AppPreferencesStore,
    deepLinkTransactionId: String?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val firebaseReady = remember(context) {
        if (FirebaseApp.getApps(context).isEmpty()) {
            runCatching { FirebaseApp.initializeApp(context) }.getOrNull() != null
        } else {
            true
        }
    }

    if (!firebaseReady) {
        FirebaseNotConfiguredScreen()
        return
    }

    val onboardingComplete by preferencesStore.onboardingCompleteFlow.collectAsStateWithLifecycle(initialValue = false)

    if (!onboardingComplete) {
        OnboardingScreen(
            onFinishOnboarding = {
                scope.launch {
                    preferencesStore.setOnboardingComplete(true)
                }
            }
        )
        return
    }

    val auth = remember { Firebase.auth }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            val initial = remember(user.displayName, user.email) {
                (user.displayName?.takeIf { it.isNotBlank() } ?: user.email ?: "S")
                    .firstOrNull()?.uppercaseChar()?.toString() ?: "S"
            }
            AuthenticatedLedgerShell(
                currentUserId = user.uid,
                userInitial = initial,
                userName = user.displayName.orEmpty(),
                userEmail = user.email.orEmpty(),
                deepLinkTransactionId = deepLinkTransactionId,
                onConsumeDeepLink = onConsumeDeepLink
            )
        }
    }
}

@Composable
private fun FirebaseNotConfiguredScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, LocalLedgerExtraColors.current.hairlineBorder),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp)
                )
                Text(
                    text = "Firebase config missing in this build",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "This APK was compiled without google-services.json. Add the GOOGLE_SERVICES_JSON and DEBUG_KEYSTORE_BASE64 secrets in GitHub repository settings and re-run the Build & Update APK workflow, or install the APK exported from AI Studio.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun AuthenticatedLedgerShell(
    currentUserId: String,
    userInitial: String,
    userName: String,
    userEmail: String,
    deepLinkTransactionId: String?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: LedgerViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                LedgerViewModel(
                    repository = LedgerRepository(app),
                    preferencesStore = AppPreferencesStore(app),
                    categorizer = MerchantCategorizer(),
                    gitHubUpdateRepository = GitHubUpdateRepository(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val reportState by viewModel.reportState.collectAsStateWithLifecycle()
    val selectedPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
    val reportTripFilter by viewModel.reportTripFilter.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val accentPalette by viewModel.accentPalette.collectAsStateWithLifecycle()
    val privacyMasked by viewModel.privacyMaskEnabled.collectAsStateWithLifecycle()
    val overviewSummaryCollapsed by viewModel.overviewSummaryCollapsed.collectAsStateWithLifecycle()
    val quickLogCollapsed by viewModel.quickLogCollapsed.collectAsStateWithLifecycle()
    val githubUpdateNotice by viewModel.githubUpdateNotice.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val undoTransactionEvent by viewModel.undoTransactionEvent.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.dismissStatusMessage()
        }
    }
    LaunchedEffect(undoTransactionEvent?.eventId) {
        val event = undoTransactionEvent ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = "Removed ${event.transaction.merchant}",
            actionLabel = "Undo",
            duration = SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.undoLastDeletedTransaction()
        } else {
            viewModel.dismissUndoEvent()
        }
    }

    var pendingCsvContent by remember { mutableStateOf<String?>(null) }
    val csvExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingCsvContent
        pendingCsvContent = null
        if (uri != null && content != null) {
            scope.launch {
                CsvExporter.writeCsvToUri(context, uri, content)
                    .onSuccess { viewModel.showTransientMessage("CSV exported successfully.") }
                    .onFailure { err ->
                        viewModel.showTransientMessage(err.localizedMessage ?: "Could not export CSV.")
                    }
            }
        }
    }

    var showManualEntrySheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<SpendingTransaction?>(null) }
    var manualEntryDefaultTripId by remember { mutableStateOf<String?>(null) }
    var showAddPresetDialog by remember { mutableStateOf(false) }
    var showTripEditorDialog by remember { mutableStateOf(false) }
    var editingTrip by remember { mutableStateOf<Trip?>(null) }
    var selectedTripDetailId by remember { mutableStateOf<String?>(null) }

    val dashboardData = (dashboardState as? com.example.ui.viewmodel.UiState.Success)?.data
    val currencyCode = dashboardData?.settings?.currencyCode ?: "PHP"
    val monthlyBudgetCents = dashboardData?.settings?.monthlyBudgetCents ?: 0L
    val merchantRules = dashboardData?.merchantRules.orEmpty()
    val categories = dashboardData?.categories ?: CategoryCatalog.defaultCategories()
    val trips = dashboardData?.trips.orEmpty()
    val activeTripId = dashboardData?.settings?.activeTripId?.takeIf { it.isNotBlank() }
    val selectedTripSummary = selectedTripDetailId?.let { id ->
        dashboardData?.tripSummaries?.firstOrNull { it.trip.id == id }
    }

    LaunchedEffect(deepLinkTransactionId, dashboardData) {
        if (!deepLinkTransactionId.isNullOrBlank() && dashboardData != null) {
            val match = dashboardData.transactions.firstOrNull { it.id == deepLinkTransactionId }
            if (match != null) {
                editingTransaction = match
                manualEntryDefaultTripId = null
                showManualEntrySheet = true
                onConsumeDeepLink()
            }
        }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_OVERVIEW

    val navItems = remember {
        listOf(
            NavDestinationItem(
                route = ROUTE_OVERVIEW,
                labelRes = R.string.nav_overview,
                selectedIcon = Icons.Rounded.Home,
                unselectedIcon = Icons.Outlined.Home,
                testTag = "nav_overview"
            ),
            NavDestinationItem(
                route = ROUTE_REPORTS,
                labelRes = R.string.nav_reports,
                selectedIcon = Icons.Rounded.Analytics,
                unselectedIcon = Icons.Outlined.Analytics,
                testTag = "nav_reports"
            ),
            NavDestinationItem(
                route = ROUTE_PLAN,
                labelRes = R.string.nav_plan,
                selectedIcon = Icons.Rounded.Savings,
                unselectedIcon = Icons.Outlined.Savings,
                testTag = "nav_plan"
            ),
            NavDestinationItem(
                route = ROUTE_SETTINGS,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Rounded.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_settings"
            )
        )
    }

    val navigateToTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val openNewExpense: () -> Unit = {
        editingTransaction = null
        manualEntryDefaultTripId = activeTripId
        showManualEntrySheet = true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
                    header = {
                        FloatingActionButton(
                            onClick = openNewExpense,
                            shape = CircleShape,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .springPressScale()
                                .testTag("fab_add_expense")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Record purchase or cash spend"
                            )
                        }
                    }
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    navItems.forEach { item ->
                        val selected = currentRoute == item.route
                        val label = stringResource(item.labelRes)
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToTab(item.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = label
                                )
                            },
                            label = { Text(label) },
                            modifier = Modifier.testTag(item.testTag)
                        )
                    }
                }
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(bottom = if (useNavRail) 12.dp else 80.dp)
                    )
                },
                contentWindowInsets = WindowInsets(0, 0, 0, 0)
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    val tabOrder = remember {
                        mapOf(
                            ROUTE_OVERVIEW to 0,
                            ROUTE_REPORTS to 1,
                            ROUTE_PLAN to 2,
                            ROUTE_SETTINGS to 3
                        )
                    }

                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_OVERVIEW,
                        enterTransition = {
                            val fromIdx = tabOrder[initialState.destination.route] ?: 0
                            val toIdx = tabOrder[targetState.destination.route] ?: 0
                            val dir = if (toIdx >= fromIdx) {
                                AnimatedContentTransitionScope.SlideDirection.Start
                            } else {
                                AnimatedContentTransitionScope.SlideDirection.End
                            }
                            slideIntoContainer(
                                towards = dir,
                                animationSpec = LedgerMotion.SpatialSpring,
                                initialOffset = { it / 6 }
                            ) + fadeIn(animationSpec = LedgerMotion.StandardSpring)
                        },
                        exitTransition = {
                            val fromIdx = tabOrder[initialState.destination.route] ?: 0
                            val toIdx = tabOrder[targetState.destination.route] ?: 0
                            val dir = if (toIdx >= fromIdx) {
                                AnimatedContentTransitionScope.SlideDirection.Start
                            } else {
                                AnimatedContentTransitionScope.SlideDirection.End
                            }
                            slideOutOfContainer(
                                towards = dir,
                                animationSpec = LedgerMotion.SpatialSpring,
                                targetOffset = { it / 6 }
                            ) + fadeOut(animationSpec = LedgerMotion.StandardSpring)
                        }
                    ) {
                        composable(ROUTE_OVERVIEW) {
                            OverviewScreen(
                                state = dashboardState,
                                updateNotice = githubUpdateNotice,
                                onQuickAddPreset = { preset -> viewModel.quickAddPreset(preset, activeTripId) },
                                onAddPresetClicked = { showAddPresetDialog = true },
                                onTransactionClick = { tx ->
                                    editingTransaction = tx
                                    manualEntryDefaultTripId = null
                                    showManualEntrySheet = true
                                },
                                onConfirmTransaction = { tx -> viewModel.confirmTransaction(tx) },
                                onConfirmAllAlerts = { pending -> viewModel.confirmAllPendingTransactions(pending) },
                                onDeleteTransaction = { tx -> viewModel.deleteTransactionWithUndo(tx) },
                                onManualEntryClick = openNewExpense,
                                onDismissUpdate = { perm -> viewModel.dismissUpdateNotice(perm) },
                                userInitial = userInitial,
                                userName = userName,
                                userEmail = userEmail,
                                themeMode = themeMode,
                                onSetThemeMode = { viewModel.setThemeMode(it) },
                                privacyMasked = privacyMasked,
                                onTogglePrivacyMask = { viewModel.togglePrivacyMask() },
                                overviewSummaryCollapsed = overviewSummaryCollapsed,
                                onToggleOverviewSummaryCollapsed = { viewModel.toggleOverviewSummaryCollapsed() },
                                quickLogCollapsed = quickLogCollapsed,
                                onToggleQuickLogCollapsed = { viewModel.toggleQuickLogCollapsed() },
                                onSignOut = {
                                    performSignOut(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                },
                                onNavigateToReports = { navigateToTab(ROUTE_REPORTS) },
                                onNavigateToPlan = { navigateToTab(ROUTE_PLAN) },
                                onNavigateToSettings = { navigateToTab(ROUTE_SETTINGS) },
                                onOpenTripDetail = { summary -> selectedTripDetailId = summary.trip.id },
                                onPauseActiveTrip = { viewModel.setActiveTrip(null) },
                                onLogActiveTripExpense = { tripId ->
                                    editingTransaction = null
                                    manualEntryDefaultTripId = tripId
                                    showManualEntrySheet = true
                                },
                                onShowMessage = { msg -> viewModel.showTransientMessage(msg) }
                            )
                        }

                        composable(ROUTE_REPORTS) {
                            ReportsScreen(
                                state = reportState,
                                selectedPeriod = selectedPeriod,
                                currencyCode = currencyCode,
                                monthlyBudgetCents = monthlyBudgetCents,
                                trips = trips,
                                reportTripFilter = reportTripFilter,
                                onSelectTripFilter = { viewModel.selectReportTripFilter(it) },
                                onSelectPeriod = { viewModel.selectPeriod(it) },
                                onSelectCustomRange = { s, e -> viewModel.setCustomDateRange(s, e) },
                                onExportCsv = { report ->
                                    pendingCsvContent = CsvExporter.buildReportCsv(
                                        report = report,
                                        trips = trips,
                                        homeCurrencyCode = currencyCode,
                                        categories = categories
                                    )
                                    csvExportLauncher.launch(
                                        CsvExporter.suggestReportFileName(report.periodLabel, reportTripFilter)
                                    )
                                }
                            )
                        }

                        composable(ROUTE_PLAN) {
                            PlanScreen(
                                state = dashboardState,
                                onSaveCategoryBudget = { catId, label, limit ->
                                    viewModel.saveCategoryBudget(catId, label, limit)
                                },
                                onSaveCategory = { existingId, name, shortLabel, iconKey, colorHex, budgetCents, sortOrder ->
                                    viewModel.saveCategory(
                                        existingId = existingId,
                                        name = name,
                                        shortLabel = shortLabel,
                                        iconKey = iconKey,
                                        colorHex = colorHex,
                                        monthlyBudgetCents = budgetCents,
                                        sortOrder = sortOrder
                                    )
                                },
                                onDeleteOrResetCategory = { cat ->
                                    viewModel.deleteOrResetCategory(cat)
                                },
                                onOpenSettings = { navigateToTab(ROUTE_SETTINGS) },
                                onCreateTrip = {
                                    editingTrip = null
                                    showTripEditorDialog = true
                                },
                                onSelectTrip = { summary -> selectedTripDetailId = summary.trip.id },
                                onToggleActiveTrip = { tripId -> viewModel.setActiveTrip(tripId) }
                            )
                        }

                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                state = dashboardState,
                                themeMode = themeMode,
                                onSetThemeMode = { viewModel.setThemeMode(it) },
                                accentPalette = accentPalette,
                                onSetAccentPalette = { viewModel.setAccentPalette(it) },
                                privacyMasked = privacyMasked,
                                onSetPrivacyMask = { viewModel.setPrivacyMask(it) },
                                onSaveFinanceSettings = { inc, bud, curr, repo ->
                                    viewModel.saveFinanceSettings(inc, bud, curr, repo)
                                },
                                onSaveMerchantRule = { kw, catId -> viewModel.saveMerchantRule(kw, catId) },
                                onDeleteMerchantRule = { viewModel.deleteMerchantRule(it) },
                                onCheckGitHubUpdate = { repo ->
                                    viewModel.checkGitHubUpdates(repo, showNoUpdateToast = true)
                                },
                                onRestoreLegacyRecords = { viewModel.restoreLegacyRecords() },
                                onShowMessage = { msg -> viewModel.showTransientMessage(msg) },
                                onSignOut = {
                                    performSignOut(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                }
                            )
                        }
                    }

                    if (!useNavRail) {
                        CleanDockedBottomBar(
                            items = navItems,
                            currentRoute = currentRoute,
                            onSelectRoute = navigateToTab,
                            onAddClick = openNewExpense,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
    }

    if (selectedTripSummary != null && dashboardData != null) {
        TripDetailSheet(
            summary = selectedTripSummary,
            allTransactions = dashboardData.transactions,
            allTrips = trips,
            homeCurrencyCode = currencyCode,
            categories = categories,
            onSetActive = { active ->
                viewModel.setActiveTrip(if (active) selectedTripSummary.trip.id else null)
            },
            onEditTrip = {
                editingTrip = selectedTripSummary.trip
                showTripEditorDialog = true
            },
            onDeleteTrip = {
                viewModel.deleteTrip(selectedTripSummary.trip.id)
                selectedTripDetailId = null
            },
            onLogExpense = {
                editingTransaction = null
                manualEntryDefaultTripId = selectedTripSummary.trip.id
                showManualEntrySheet = true
            },
            onTransactionClick = { tx ->
                editingTransaction = tx
                manualEntryDefaultTripId = null
                showManualEntrySheet = true
            },
            onConfirmTransaction = { tx -> viewModel.confirmTransaction(tx) },
            onSwipeDeleteTransaction = { tx -> viewModel.deleteTransactionWithUndo(tx) },
            onBulkAssign = { ids, assignToTrip ->
                viewModel.bulkAssignTransactionsToTrip(
                    transactionIds = ids,
                    tripId = if (assignToTrip) selectedTripSummary.trip.id else null
                )
            },
            onExportCsv = { summary ->
                pendingCsvContent = CsvExporter.buildTripCsv(
                    summary = summary,
                    homeCurrencyCode = currencyCode,
                    categories = categories
                )
                csvExportLauncher.launch(CsvExporter.suggestTripFileName(summary.trip.name))
            },
            onDismiss = { selectedTripDetailId = null }
        )
    }

    if (showTripEditorDialog) {
        CreateEditTripDialog(
            editingTrip = editingTrip,
            isCurrentlyActive = editingTrip != null && editingTrip?.id == activeTripId,
            homeCurrencyCode = currencyCode,
            onSave = { existingId, name, startMillis, endMillis, budgetCents, tripCurrency, rate, note, setAsActive ->
                viewModel.saveTrip(
                    existingId = existingId,
                    name = name,
                    startDateMillis = startMillis,
                    endDateMillis = endMillis,
                    budgetCents = budgetCents,
                    currencyCode = tripCurrency,
                    exchangeRateToHome = rate,
                    note = note,
                    setAsActive = setAsActive
                )
            },
            onDismiss = {
                showTripEditorDialog = false
                editingTrip = null
            }
        )
    }

    if (showManualEntrySheet) {
        ManualEntrySheet(
            editingTransaction = editingTransaction,
            currencyCode = currencyCode,
            merchantRules = merchantRules,
            categories = categories,
            trips = trips,
            defaultTripId = manualEntryDefaultTripId,
            onSuggestCategory = { merchant, snippet, callback ->
                viewModel.suggestCategoryForMerchant(merchant, snippet, merchantRules, categories, callback)
            },
            onParseSnippet = { snippet, onParsed, onUnrecognized ->
                viewModel.parseSnippetAndCategorize(snippet, merchantRules, categories, onParsed, onUnrecognized)
            },
            onSave = { existingId, merchant, amountCents, categoryId, source, note, snippet, millis, rememberRule, tripId ->
                viewModel.saveTransaction(
                    existingId = existingId,
                    merchant = merchant,
                    amountCents = amountCents,
                    categoryId = categoryId,
                    paymentSource = source,
                    note = note,
                    rawSnippet = snippet,
                    occurredAtMillis = millis,
                    rememberMerchantRule = rememberRule,
                    tripId = tripId
                )
            },
            onDelete = { txId -> viewModel.deleteTransaction(txId) },
            onDismiss = {
                showManualEntrySheet = false
                editingTransaction = null
                manualEntryDefaultTripId = null
            }
        )
    }

    if (showAddPresetDialog) {
        AddRecurringPresetDialog(
            currencyCode = currencyCode,
            categories = categories,
            onSave = { label, merchant, cents, categoryId, source ->
                viewModel.addRecurringPreset(label, merchant, cents, categoryId, source)
            },
            onDismiss = { showAddPresetDialog = false }
        )
    }
}

/**
 * Clean 5-slot Docked Bottom Navigation Bar (Home, Reports, centered +, Plan, Settings).
 */
@Composable
private fun CleanDockedBottomBar(
    items: List<NavDestinationItem>,
    currentRoute: String,
    onSelectRoute: (String) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extraColors = LocalLedgerExtraColors.current
    val addBtnBg = if (extraColors.isDark) {
        MaterialTheme.colorScheme.primary
    } else {
        extraColors.contrastPillBg
    }
    val addBtnContent = if (extraColors.isDark) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        extraColors.contrastPillText
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 6.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.8.dp, color = extraColors.hairlineBorder)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .height(64.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.take(2).forEach { item ->
                    DockedNavTab(
                        item = item,
                        selected = currentRoute == item.route,
                        onClick = { onSelectRoute(item.route) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        onClick = onAddClick,
                        shape = CircleShape,
                        color = addBtnBg,
                        shadowElevation = 4.dp,
                        modifier = Modifier
                            .size(46.dp)
                            .springPressScale()
                            .testTag("fab_add_expense")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Record purchase or cash spend",
                                tint = addBtnContent,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                items.drop(2).forEach { item ->
                    DockedNavTab(
                        item = item,
                        selected = currentRoute == item.route,
                        onClick = { onSelectRoute(item.route) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun DockedNavTab(
    item: NavDestinationItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(item.labelRes)
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(vertical = 6.dp)
            .testTag(item.testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else contentColor,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = PlusJakartaSansFamily,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
