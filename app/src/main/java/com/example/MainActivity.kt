package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import com.example.data.local.KiranaDatabase
import com.example.data.model.Bill
import com.example.data.model.LooseEntryMode
import com.example.data.model.PaymentMethod
import com.example.data.model.Product
import com.example.data.model.UiState
import com.example.data.model.KhataCustomer
import com.example.data.model.MoneyFlowType
import com.example.data.repository.HisabRepository
import com.example.data.repository.KiranaRepository
import com.example.ui.auth.AuthManager
import com.example.ui.auth.AuthScreen
import com.example.ui.hisab.AddDebtOrRecordSheet
import com.example.ui.hisab.CollectPaymentSheet
import com.example.ui.hisab.CustomerEditorSheet
import com.example.ui.hisab.CustomerProfileSheet
import com.example.ui.hisab.DailyOpeningSheet
import com.example.ui.hisab.HisabScreen
import com.example.ui.hisab.MoneyEntrySheet
import com.example.ui.hisab.SetReminderSheet
import com.example.ui.hisab.VoiceHisabSheet
import com.example.ui.scanner.BarcodeScannerSheet
import com.example.ui.scanner.QuickAddAndBillBarcodeSheet
import com.example.ui.screens.BillsHistoryScreen
import com.example.ui.screens.CatalogScreen
import com.example.ui.screens.PosBillingScreen
import com.example.ui.screens.ProfitInsightsScreen
import com.example.ui.sheets.AppUpdateCenterSheet
import com.example.ui.sheets.AuditLogsSheet
import com.example.ui.sheets.BarcodeLabelSheet
import com.example.ui.sheets.BillReceiptSheet
import com.example.ui.sheets.CartCheckoutSheet
import com.example.ui.sheets.CustomQuickItemSheet
import com.example.ui.sheets.LooseItemWeightSheet
import com.example.ui.sheets.MultiBarcodePrintSheet
import com.example.ui.sheets.ProductEditorSheet
import com.example.ui.sheets.ShopLogoStudioSheet
import com.example.ui.sheets.ShopSettingsSheet
import com.example.ui.theme.KiranaFlowTheme
import com.example.ui.viewmodel.HisabViewModel
import com.example.ui.viewmodel.HisabVoiceAiViewModel
import com.example.ui.viewmodel.PosViewModel
import com.example.ui.viewmodel.ScanResolution
import com.example.util.AppUpdateCheckState
import com.example.util.AppUpdateDownloadState
import com.example.util.BarcodeAndReceiptUtils
import com.example.util.GitHubUpdateManager
import com.example.util.KhataReminderScheduler
import com.example.util.ShopLogoGenerator
import com.example.util.configureAppCheck
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object Routes {
    const val BILL = "bill"
    const val CATALOG = "catalog"
    const val HISAB = "hisab"
    const val ORDERS = "orders"
    const val PROFIT = "profit"
}

private data class NavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navTabs = listOf(
    NavTab(Routes.BILL, R.string.nav_bill, Icons.Rounded.PointOfSale, Icons.Outlined.PointOfSale, "nav_bill"),
    NavTab(Routes.CATALOG, R.string.nav_catalog, Icons.Rounded.Inventory2, Icons.Outlined.Inventory2, "nav_catalog"),
    NavTab(Routes.HISAB, R.string.nav_hisab, Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_hisab"),
    NavTab(Routes.ORDERS, R.string.nav_orders, Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong, "nav_orders"),
    NavTab(Routes.PROFIT, R.string.nav_profit, Icons.Rounded.AutoGraph, Icons.Outlined.AutoGraph, "nav_profit")
)

class MainActivity : ComponentActivity() {
    private var openCustomerIdState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Must run before setContent, ViewModels, or any Firebase operations.
        configureAppCheck(this, intent)
        openCustomerIdState.value = intent?.getStringExtra(KhataReminderScheduler.EXTRA_OPEN_CUSTOMER_ID)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        setContent {
            KiranaFlowTheme {
                AppContent(
                    deepLinkCustomerId = openCustomerIdState.value,
                    onDeepLinkConsumed = { openCustomerIdState.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val cid = intent.getStringExtra(KhataReminderScheduler.EXTRA_OPEN_CUSTOMER_ID)
        if (!cid.isNullOrBlank()) {
            openCustomerIdState.value = cid
        }
    }
}

@Composable
fun AppContent(
    deepLinkCustomerId: String? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val authInstance = remember { AuthManager.safeAuth() }
    var currentUser by remember { mutableStateOf(authInstance?.currentUser) }
    var localOfflineUserId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(authInstance) {
        if (authInstance != null) {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            authInstance.addAuthStateListener(listener)
            onDispose { authInstance.removeAuthStateListener(listener) }
        } else {
            onDispose { }
        }
    }

    val user = currentUser
    val activeUserId = user?.uid ?: localOfflineUserId
    if (activeUserId == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = AuthManager.safeAuth()?.currentUser },
            onContinueOfflineLocal = { localOfflineUserId = KiranaRepository.OFFLINE_LOCAL_USER_ID }
        )
    } else {
        key(activeUserId) {
            MainPosShell(
                currentUserId = activeUserId,
                displayName = user?.displayName ?: "Shopkeeper",
                deepLinkCustomerId = deepLinkCustomerId,
                onDeepLinkConsumed = onDeepLinkConsumed,
                onSignedOut = { localOfflineUserId = null }
            )
        }
    }
}

@Composable
private fun MainPosShell(
    currentUserId: String,
    displayName: String?,
    deepLinkCustomerId: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
    onSignedOut: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val hisabRepository = remember(context) {
        val hisabDao = KiranaDatabase.getInstance(context).hisabDao()
        HisabRepository(hisabDao = hisabDao, context = context.applicationContext)
    }

    val viewModel: PosViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = KiranaRepository.createConfiguredFirestore(app)
                val roomDb = KiranaDatabase.getInstance(app)
                val localDao = roomDb.kiranaDao()
                val hRepo = HisabRepository(roomDb.hisabDao(), app.applicationContext)
                PosViewModel(
                    repository = KiranaRepository(
                        db = db,
                        localDao = localDao,
                        context = app.applicationContext,
                        hisabDao = roomDb.hisabDao()
                    ),
                    currentUserId = currentUserId,
                    initialDisplayName = displayName,
                    appContext = app.applicationContext,
                    hisabRepository = hRepo
                )
            }
        }
    )

    val hisabViewModel: HisabViewModel = viewModel(
        key = "hisab_$currentUserId",
        factory = viewModelFactory {
            initializer {
                HisabViewModel(
                    repository = hisabRepository,
                    currentUserId = currentUserId,
                    billsFlow = viewModel.billsState
                )
            }
        }
    )

    val voiceAiViewModel: HisabVoiceAiViewModel = viewModel(key = "voice_ai_$currentUserId")
    val voiceAiUiState by voiceAiViewModel.uiState.collectAsStateWithLifecycle()

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val productsState by viewModel.productsState.collectAsStateWithLifecycle()
    val billsState by viewModel.billsState.collectAsStateWithLifecycle()
    val logsState by viewModel.logsState.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val negotiatedTotal by viewModel.negotiatedTotal.collectAsStateWithLifecycle()
    val cartSummary by viewModel.cartSummary.collectAsStateWithLifecycle()
    val parkedCarts by viewModel.parkedCarts.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val lastCompletedBill by viewModel.lastCompletedBill.collectAsStateWithLifecycle()
    val showOfflineMigrationPrompt by viewModel.showOfflineMigrationPrompt.collectAsStateWithLifecycle()

    val hisabCustomerSummaries by hisabViewModel.customerSummaries.collectAsStateWithLifecycle()
    val hisabMoneyEntries by hisabViewModel.moneyEntries.collectAsStateWithLifecycle()
    val hisabBalances by hisabViewModel.accountBalances.collectAsStateWithLifecycle()
    val hisabSelectedPeriod by hisabViewModel.selectedPeriod.collectAsStateWithLifecycle()
    val hisabPeriodReport by hisabViewModel.periodReport.collectAsStateWithLifecycle()
    val hisabTodayReport by hisabViewModel.todayReport.collectAsStateWithLifecycle()
    val hisabMonthReport by hisabViewModel.monthReport.collectAsStateWithLifecycle()
    val hisabSmartAnswer by hisabViewModel.smartAnswer.collectAsStateWithLifecycle()
    val hisabAnswerPulse by hisabViewModel.answerPulse.collectAsStateWithLifecycle()
    val dueReminderBadgeCount = hisabBalances.overdueRemindersCount + hisabBalances.dueTodayRemindersCount

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }
    LaunchedEffect(hisabViewModel) {
        hisabViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    var showScanner by remember { mutableStateOf(false) }
    var multiScanEnabled by remember { mutableStateOf(true) }
    var lastScanFeedback by remember { mutableStateOf<String?>(null) }
    var lastScannedProductId by remember { mutableStateOf<String?>(null) }
    var pendingUnknownBarcode by remember { mutableStateOf<String?>(null) }
    var looseTargetProduct by remember { mutableStateOf<Product?>(null) }
    var showCustomItemSheet by remember { mutableStateOf(false) }
    var showAuditLogsSheet by remember { mutableStateOf(false) }
    var showCheckoutSheet by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var showAddProductSheet by remember { mutableStateOf(false) }
    var prefilledNewBarcode by remember { mutableStateOf("") }
    var labelTargetProduct by remember { mutableStateOf<Product?>(null) }
    var showMultiStickerSheet by remember { mutableStateOf(false) }
    var multiStickerInitialProductId by remember { mutableStateOf<String?>(null) }
    var selectedReceiptBill by remember { mutableStateOf<Bill?>(null) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showLogoStudioSheet by remember { mutableStateOf(false) }
    var logoRevision by remember { mutableStateOf(0) }
    var showUpdateCenterSheet by remember { mutableStateOf(false) }
    var showKhataLedgerSheet by remember { mutableStateOf(false) }
    var showWipeConfirmDialog by remember { mutableStateOf(false) }

    // Hisab Khata sheet states
    var showCustomerEditorSheet by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<KhataCustomer?>(null) }
    var activeProfileCustomerId by remember { mutableStateOf<String?>(null) }
    var debtTargetCustomerId by remember { mutableStateOf<String?>(null) }
    var debtTargetIsHistorical by remember { mutableStateOf(false) }
    var collectTargetCustomerId by remember { mutableStateOf<String?>(null) }
    var reminderTargetCustomerId by remember { mutableStateOf<String?>(null) }
    var moneyEntryFlowType by remember { mutableStateOf<MoneyFlowType?>(null) }
    var showDailyOpeningSheet by remember { mutableStateOf(false) }
    var showVoiceAiSheet by remember { mutableStateOf(false) }
    var voiceAiMorningMode by remember { mutableStateOf(false) }

    var autoCheckUpdates by remember {
        mutableStateOf(GitHubUpdateManager.isAutoCheckEnabled(context))
    }
    var lastCheckedLabel by remember {
        mutableStateOf(GitHubUpdateManager.getLastCheckedLabel(context))
    }
    var updateCheckState by remember {
        mutableStateOf<AppUpdateCheckState>(AppUpdateCheckState.Idle)
    }
    var updateDownloadState by remember {
        mutableStateOf<AppUpdateDownloadState>(AppUpdateDownloadState.Idle)
    }
    var activeDownloadJob by remember { mutableStateOf<Job?>(null) }

    fun refreshUpdateCheck() {
        scope.launch {
            updateCheckState = AppUpdateCheckState.Checking
            val checkResult = GitHubUpdateManager.checkForUpdates(context)
            updateCheckState = checkResult
            lastCheckedLabel = GitHubUpdateManager.getLastCheckedLabel(context)
            if (checkResult is AppUpdateCheckState.UpdateAvailable) {
                val cachedApk = withContext(Dispatchers.IO) {
                    GitHubUpdateManager.findCachedVerifiedApk(context, checkResult.latestRelease)
                }
                if (cachedApk != null && updateDownloadState !is AppUpdateDownloadState.Downloading) {
                    updateDownloadState = if (GitHubUpdateManager.canInstallPackages(context)) {
                        AppUpdateDownloadState.ReadyToInstall(cachedApk, cachedApk.name)
                    } else {
                        AppUpdateDownloadState.NeedsInstallPermission(cachedApk, cachedApk.name)
                    }
                }
            } else if (updateDownloadState !is AppUpdateDownloadState.Downloading) {
                updateDownloadState = AppUpdateDownloadState.Idle
            }
        }
    }

    fun installVerifiedApk(apkFile: java.io.File) {
        if (!GitHubUpdateManager.canInstallPackages(context)) {
            updateDownloadState = AppUpdateDownloadState.NeedsInstallPermission(apkFile, apkFile.name)
            return
        }
        val launchRes = GitHubUpdateManager.launchApkInstaller(context, apkFile)
        updateDownloadState = launchRes.fold(
            onSuccess = { AppUpdateDownloadState.InstallerLaunched(apkFile, apkFile.name) },
            onFailure = { err ->
                AppUpdateDownloadState.Failed(
                    err.localizedMessage ?: "Could not open the Android package installer."
                )
            }
        )
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            BarcodeAndReceiptUtils.pruneOldCachedShareFiles(context)
        }
        if (autoCheckUpdates) {
            refreshUpdateCheck()
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportBackupToUri(context, uri)
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importBackupFromUri(
                context = context,
                sourceUri = uri,
                onBackupRestored = {
                    logoRevision++
                    hisabViewModel.rescheduleReminders()
                }
            )
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, hisabViewModel) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                hisabViewModel.refreshNow()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: Routes.BILL

    LaunchedEffect(deepLinkCustomerId) {
        if (!deepLinkCustomerId.isNullOrBlank()) {
            navController.navigate(Routes.HISAB) {
                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
            activeProfileCustomerId = deepLinkCustomerId
            onDeepLinkConsumed()
        }
    }

    val rawProfile = (profileState as? UiState.Success)?.data
    val shopProfile = remember(rawProfile, currentUserId) {
        BarcodeAndReceiptUtils.resolveEffectiveShopProfile(context, rawProfile, currentUserId)
    }
    val shopName = shopProfile.shopName.ifBlank { "My Kirana Store" }
    val activeLogoBitmap = remember(shopProfile, logoRevision) {
        ShopLogoGenerator.loadActiveShopOrAppLogoBitmap(context, shopProfile)
    }
    val allBills = (billsState as? UiState.Success)?.data.orEmpty()
    val allProducts = (productsState as? UiState.Success)?.data.orEmpty()
    val logsCount = (logsState as? UiState.Success)?.data?.size ?: 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedWidth = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!isExpandedWidth) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 4.dp
                    ) {
                        navTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    if (tab.route == Routes.HISAB && dueReminderBadgeCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$dueReminderBadgeCount") } }) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isExpandedWidth) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        navTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    if (tab.route == Routes.HISAB && dueReminderBadgeCount > 0) {
                                        BadgedBox(badge = { Badge { Text("$dueReminderBadgeCount") } }) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = Routes.BILL,
                        enterTransition = {
                            fadeIn(animationSpec = tween(220)) + slideIntoContainer(
                                AnimatedContentTransitionScope.SlideDirection.Start,
                                animationSpec = tween(220),
                                initialOffset = { it / 12 }
                            )
                        },
                        exitTransition = {
                            fadeOut(animationSpec = tween(180))
                        }
                    ) {
                        composable(Routes.BILL) {
                            PosBillingScreen(
                                profileState = profileState,
                                productsState = productsState,
                                cartItems = cartItems,
                                cartSummary = cartSummary,
                                parkedCarts = parkedCarts,
                                isExpandedWidth = isExpandedWidth,
                                updateState = updateCheckState,
                                customLogoBitmap = activeLogoBitmap,
                                onOpenLogoStudio = { showLogoStudioSheet = true },
                                onOpenScanner = {
                                    lastScanFeedback = null
                                    showScanner = true
                                },
                                onIncrementPack = { viewModel.incrementPackInCart(it) },
                                onDecrementPack = { viewModel.decrementPackInCart(it) },
                                onQuickAddLooseWeight = { product, weightKg ->
                                    viewModel.addLooseItemToCart(
                                        product = product,
                                        mode = LooseEntryMode.KILOGRAM,
                                        rawValue = weightKg,
                                        replaceExisting = false
                                    )
                                },
                                onOpenLooseSheet = { looseTargetProduct = it },
                                onOpenCustomItem = { showCustomItemSheet = true },
                                onOpenAuditLogs = { showAuditLogsSheet = true },
                                onOpenCheckout = { showCheckoutSheet = true },
                                onParkCurrentCart = { viewModel.parkCurrentCart() },
                                onResumeParkedCart = { viewModel.resumeParkedCart(it) },
                                onDiscardParkedCart = { viewModel.discardParkedCart(it) },
                                onOpenSettings = { showSettingsSheet = true },
                                onOpenAddProduct = {
                                    prefilledNewBarcode = ""
                                    editingProduct = null
                                    showAddProductSheet = true
                                },
                                onOpenMultiStickerPrinter = {
                                    multiStickerInitialProductId = null
                                    showMultiStickerSheet = true
                                },
                                onOpenUpdateCenter = { showUpdateCenterSheet = true },
                                onSeedStarterCatalog = { viewModel.seedStarterCatalog() }
                            )
                        }
                        composable(Routes.CATALOG) {
                            CatalogScreen(
                                productsState = productsState,
                                onAddProduct = {
                                    prefilledNewBarcode = ""
                                    editingProduct = null
                                    showAddProductSheet = true
                                },
                                onEditProduct = { product ->
                                    editingProduct = product
                                    showAddProductSheet = true
                                },
                                onQuickRestock = { product, deltaQty ->
                                    viewModel.quickRestockProduct(product, deltaQty)
                                },
                                onShowBarcodeLabel = { labelTargetProduct = it },
                                onOpenMultiStickerPrinter = {
                                    multiStickerInitialProductId = null
                                    showMultiStickerSheet = true
                                },
                                onDeleteProduct = { deletedProduct ->
                                    viewModel.deleteProduct(deletedProduct) { target ->
                                        scope.launch {
                                            val result = snackbarHostState.showSnackbar(
                                                message = "Deleted ${target.name}",
                                                actionLabel = "Undo",
                                                duration = androidx.compose.material3.SnackbarDuration.Long
                                            )
                                            if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                                                viewModel.restoreDeletedProduct(target)
                                            }
                                        }
                                    }
                                },
                                onLoadStarterCatalog = { viewModel.seedStarterCatalog() }
                            )
                        }
                        composable(Routes.HISAB) {
                            HisabScreen(
                                shopProfile = shopProfile,
                                balances = hisabBalances,
                                customerSummaries = hisabCustomerSummaries,
                                moneyEntries = hisabMoneyEntries,
                                selectedPeriod = hisabSelectedPeriod,
                                periodReport = hisabPeriodReport,
                                todayReport = hisabTodayReport,
                                monthReport = hisabMonthReport,
                                smartAnswer = hisabSmartAnswer,
                                answerPulse = hisabAnswerPulse,
                                onSelectPeriod = { hisabViewModel.selectPeriod(it) },
                                onAskQuestion = { hisabViewModel.askQuestion(it) },
                                onOpenNewCustomer = {
                                    editingCustomer = null
                                    showCustomerEditorSheet = true
                                },
                                onOpenCustomerProfile = { activeProfileCustomerId = it.customer.id },
                                onQuickAddDebt = {
                                    debtTargetCustomerId = it.customer.id
                                    debtTargetIsHistorical = false
                                },
                                onQuickCollect = { collectTargetCustomerId = it.customer.id },
                                onQuickReminder = { reminderTargetCustomerId = it.customer.id },
                                onOpenMoneyEntry = { moneyEntryFlowType = it },
                                onOpenDailyOpening = { showDailyOpeningSheet = true },
                                onOpenVoiceAi = { isMorning ->
                                    voiceAiMorningMode = isMorning
                                    voiceAiViewModel.reset()
                                    showVoiceAiSheet = true
                                },
                                onDeleteMoneyEntry = { hisabViewModel.deleteMoneyEntry(it.id) }
                            )
                        }
                        composable(Routes.ORDERS) {
                            BillsHistoryScreen(
                                billsState = billsState,
                                onSelectBill = { selectedReceiptBill = it },
                                onOpenKhataLedger = { showKhataLedgerSheet = true }
                            )
                        }
                        composable(Routes.PROFIT) {
                            ProfitInsightsScreen(
                                billsState = billsState,
                                productsState = productsState,
                                shopProfile = shopProfile,
                                logsCount = logsCount,
                                updateState = updateCheckState,
                                onSelectBill = { selectedReceiptBill = it },
                                onQuickRestock = { product, deltaQty ->
                                    viewModel.quickRestockProduct(product, deltaQty)
                                },
                                onOpenAuditLogs = { showAuditLogsSheet = true },
                                onOpenUpdateCenter = { showUpdateCenterSheet = true },
                                onOpenSettings = { showSettingsSheet = true }
                            )
                        }
                    }
                }
            }
        }
    }

    // Active Sheets & Modals
    if (showScanner) {
        val scannerPaused = pendingUnknownBarcode != null || looseTargetProduct != null
        BarcodeScannerSheet(
            multiScanEnabled = multiScanEnabled,
            cartItems = cartItems,
            cartSummary = cartSummary,
            lastScanFeedback = lastScanFeedback,
            lastScannedProductId = lastScannedProductId,
            isPaused = scannerPaused,
            isBusy = isBusy,
            onToggleMultiScan = { multiScanEnabled = it },
            onBarcodeScanned = { code ->
                when (val resolution = viewModel.resolveBarcode(code)) {
                    is ScanResolution.AddedPack -> {
                        lastScannedProductId = resolution.product.id
                        lastScanFeedback = "Added ${resolution.product.name} (${BarcodeAndReceiptUtils.formatRupees(resolution.product.sellingPrice)})"
                        if (!multiScanEnabled) {
                            showScanner = false
                        }
                    }
                    is ScanResolution.AddedPrePackedLoose -> {
                        lastScannedProductId = resolution.product.id
                        lastScanFeedback = "Added ${resolution.product.name} (${resolution.weightLabel})"
                        if (!multiScanEnabled) {
                            showScanner = false
                        }
                    }
                    is ScanResolution.NeedsLooseWeight -> {
                        // Keep live scanner open in background (paused) so adding weight resumes scanning smoothly
                        looseTargetProduct = resolution.product
                    }
                    is ScanResolution.UnknownBarcode -> {
                        // Keep live scanner open in background (paused) & open instant Add + Bill overlay
                        pendingUnknownBarcode = resolution.barcode
                    }
                }
            },
            onIncrementPack = { product ->
                lastScannedProductId = product.id
                viewModel.incrementPackInCart(product)
            },
            onDecrementPack = { productId -> viewModel.decrementPackInCart(productId) },
            onEditLooseWeight = { product -> looseTargetProduct = product },
            onRemoveCartLine = { cartKey -> viewModel.removeCartLine(cartKey) },
            onQuickCashBill = {
                pendingUnknownBarcode = null
                showScanner = false
                viewModel.completeCheckout(
                    customerName = "",
                    paymentMethod = PaymentMethod.CASH
                )
            },
            onViewBill = {
                pendingUnknownBarcode = null
                showScanner = false
                showCheckoutSheet = true
            },
            onDismiss = {
                pendingUnknownBarcode = null
                showScanner = false
            }
        )
    }

    pendingUnknownBarcode?.let { unknownCode ->
        QuickAddAndBillBarcodeSheet(
            scannedBarcode = unknownCode,
            isBusy = isBusy,
            onSaveAndScanNext = { name, category, barcode, unitType, sellPrice, costPrice, stockQty, sellQty ->
                viewModel.saveProductAndAddToBill(
                    name = name,
                    category = category,
                    barcode = barcode,
                    unitType = unitType,
                    sellingPrice = sellPrice,
                    costPrice = costPrice,
                    stockQty = stockQty,
                    initialSellQuantity = sellQty,
                    onSavedAndBilled = { saved ->
                        lastScannedProductId = saved.id
                        lastScanFeedback = "Saved & added ${saved.name} (${BarcodeAndReceiptUtils.formatRupees(saved.sellingPrice)})"
                        pendingUnknownBarcode = null
                        if (!multiScanEnabled) {
                            showScanner = false
                        }
                    }
                )
            },
            onSaveAndCheckoutNow = { name, category, barcode, unitType, sellPrice, costPrice, stockQty, sellQty ->
                viewModel.saveProductAndAddToBill(
                    name = name,
                    category = category,
                    barcode = barcode,
                    unitType = unitType,
                    sellingPrice = sellPrice,
                    costPrice = costPrice,
                    stockQty = stockQty,
                    initialSellQuantity = sellQty,
                    onSavedAndBilled = { saved ->
                        lastScannedProductId = saved.id
                        pendingUnknownBarcode = null
                        showScanner = false
                        showCheckoutSheet = true
                    }
                )
            },
            onDismiss = {
                pendingUnknownBarcode = null
            }
        )
    }

    looseTargetProduct?.let { product ->
        val existingLoose = remember(cartItems, product.id) {
            cartItems.firstOrNull { it.product.id == product.id }
        }
        LooseItemWeightSheet(
            product = product,
            existingCartItem = existingLoose,
            onAddLooseItem = { mode, value, replaceExisting ->
                viewModel.addLooseItemToCart(
                    product = product,
                    mode = mode,
                    rawValue = value,
                    replaceExisting = replaceExisting
                )
                lastScannedProductId = product.id
                lastScanFeedback = "Added ${product.name} to bill"
                looseTargetProduct = null
                if (showScanner && !multiScanEnabled) {
                    showScanner = false
                }
            },
            onDismiss = { looseTargetProduct = null }
        )
    }

    if (showCustomItemSheet) {
        CustomQuickItemSheet(
            onAddCustomItem = { name, sell, cost ->
                viewModel.addCustomCounterItem(name, sell, cost)
            },
            onDismiss = { showCustomItemSheet = false }
        )
    }

    if (showAuditLogsSheet) {
        AuditLogsSheet(
            logsState = logsState,
            bills = allBills,
            products = allProducts,
            shopProfile = shopProfile,
            onDismiss = { showAuditLogsSheet = false }
        )
    }

    if (showCheckoutSheet && cartSummary.lines.isNotEmpty()) {
        CartCheckoutSheet(
            summary = cartSummary,
            shopProfile = shopProfile,
            negotiatedTotal = negotiatedTotal,
            isBusy = isBusy,
            onIncrementPack = { viewModel.incrementPackInCart(it) },
            onDecrementPack = { viewModel.decrementPackInCart(it) },
            onRemoveLine = { viewModel.removeCartLine(it) },
            onClearCart = {
                val snapshotItems = cartItems
                val snapshotNegotiated = negotiatedTotal
                viewModel.clearCart()
                showCheckoutSheet = false
                if (snapshotItems.isNotEmpty()) {
                    scope.launch {
                        val res = snackbarHostState.showSnackbar(
                            message = "Cleared ${snapshotItems.size} item(s) from bill",
                            actionLabel = "Undo",
                            duration = androidx.compose.material3.SnackbarDuration.Long
                        )
                        if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                            viewModel.restoreCart(snapshotItems, snapshotNegotiated)
                        }
                    }
                }
            },
            onApplyNegotiatedTotal = { viewModel.applyNegotiatedTotal(it) },
            onParkCart = { customerName ->
                viewModel.parkCurrentCart(customerName)
                showCheckoutSheet = false
            },
            onOpenSettings = { showSettingsSheet = true },
            onOpenScanner = {
                showCheckoutSheet = false
                showScanner = true
            },
            onCompleteBill = { customerName, paymentMethod, cashReceived, negotiatedOverride ->
                showCheckoutSheet = false
                viewModel.completeCheckout(customerName, paymentMethod, cashReceived, negotiatedOverride)
            },
            onDismiss = { showCheckoutSheet = false }
        )
    }

    val activeReceipt = lastCompletedBill ?: selectedReceiptBill
    if (activeReceipt != null) {
        BillReceiptSheet(
            bill = activeReceipt,
            shopProfile = shopProfile,
            customLogoBitmap = activeLogoBitmap,
            onSettleUdhaar = { method ->
                viewModel.settleUdhaarBill(activeReceipt, method)
                if (selectedReceiptBill?.id == activeReceipt.id) {
                    selectedReceiptBill = activeReceipt.copy(paymentMethod = method.name)
                }
            },
            onRefundBill = {
                viewModel.refundBill(activeReceipt) {
                    selectedReceiptBill = null
                }
            },
            onDismiss = {
                viewModel.dismissCompletedBill()
                selectedReceiptBill = null
            }
        )
    }

    if (showKhataLedgerSheet) {
        val khataList = remember(allBills) {
            PosViewModel.groupPendingUdhaarByCustomer(allBills)
        }
        com.example.ui.sheets.CustomerKhataSheet(
            khataList = khataList,
            shopProfile = shopProfile,
            onSettleAllCustomerBills = { entry, method ->
                viewModel.settleCustomerUdhaar(entry.customerName, entry.pendingBills, method)
            },
            onSelectBill = { bill ->
                selectedReceiptBill = bill
            },
            onOpenFullHisab = {
                showKhataLedgerSheet = false
                navController.navigate(Routes.HISAB) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            },
            onDismiss = { showKhataLedgerSheet = false }
        )
    }

    if (showAddProductSheet) {
        ProductEditorSheet(
            existingProduct = editingProduct,
            prefilledBarcode = prefilledNewBarcode,
            onSave = { name, category, barcode, unitType, sp, cp, stock ->
                viewModel.saveProduct(
                    productId = editingProduct?.id,
                    name = name,
                    category = category,
                    barcode = barcode,
                    unitType = unitType,
                    sellingPrice = sp,
                    costPrice = cp,
                    stockQty = stock,
                    onSaved = {
                        showAddProductSheet = false
                        editingProduct = null
                        prefilledNewBarcode = ""
                    }
                )
            },
            onDismiss = {
                showAddProductSheet = false
                editingProduct = null
                prefilledNewBarcode = ""
            }
        )
    }

    labelTargetProduct?.let { product ->
        BarcodeLabelSheet(
            product = product,
            shopName = shopName,
            onOpenMultiPrint = {
                labelTargetProduct = null
                multiStickerInitialProductId = product.id
                showMultiStickerSheet = true
            },
            onPrinted = { selections ->
                viewModel.recordStickerPrintLog(selections)
            },
            onDismiss = { labelTargetProduct = null }
        )
    }

    if (showMultiStickerSheet) {
        MultiBarcodePrintSheet(
            products = allProducts,
            shopName = shopName,
            initialProductId = multiStickerInitialProductId,
            onPrinted = { selections ->
                viewModel.recordStickerPrintLog(selections)
            },
            onDismiss = {
                showMultiStickerSheet = false
                multiStickerInitialProductId = null
            }
        )
    }

    if (showSettingsSheet) {
        ShopSettingsSheet(
            profile = shopProfile,
            customLogoBitmap = activeLogoBitmap,
            updateState = updateCheckState,
            installedVersion = GitHubUpdateManager.currentInstalledVersion(),
            onSave = { sName, owner, upi, phone ->
                viewModel.updateShopProfile(sName, owner, upi, phone)
            },
            onOpenLogoStudio = {
                showSettingsSheet = false
                showLogoStudioSheet = true
            },
            onOpenUpdateCenter = {
                showSettingsSheet = false
                showUpdateCenterSheet = true
            },
            onExportBackup = {
                exportBackupLauncher.launch("kiranaflow_backup_${System.currentTimeMillis()}.json")
            },
            onImportBackup = {
                importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            },
            onSignOut = {
                showSettingsSheet = false
                AuthManager.signOut(
                    credentialManager = credentialManager,
                    scope = scope,
                    onBeforeSignOut = {
                        KiranaRepository.clearLocalDeviceData(
                            context = context,
                            wipeRoomRecords = false
                        )
                    },
                    onSignOutComplete = onSignedOut
                )
            },
            onWipeLocalAndSignOut = {
                showSettingsSheet = false
                showWipeConfirmDialog = true
            },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showLogoStudioSheet) {
        ShopLogoStudioSheet(
            userId = currentUserId,
            shopName = shopName,
            onLogoSaved = {
                logoRevision++
                scope.launch {
                    snackbarHostState.showSnackbar("Shop logo saved for bills & WhatsApp receipts")
                }
            },
            onLogoReset = {
                logoRevision++
                scope.launch {
                    snackbarHostState.showSnackbar("Restored default Dasmo KiranaFlow logo")
                }
            },
            onDismiss = { showLogoStudioSheet = false }
        )
    }

    if (showUpdateCenterSheet) {
        AppUpdateCenterSheet(
            updateState = updateCheckState,
            downloadState = updateDownloadState,
            autoCheckOnStartup = autoCheckUpdates,
            lastCheckedLabel = lastCheckedLabel,
            onCheckNow = { refreshUpdateCheck() },
            onToggleAutoCheck = { enabled ->
                autoCheckUpdates = enabled
                GitHubUpdateManager.setAutoCheckEnabled(context, enabled)
            },
            onDownloadAndInstall = { release ->
                activeDownloadJob?.cancel()
                activeDownloadJob = scope.launch {
                    val result = GitHubUpdateManager.downloadAndVerifyApk(
                        context = context,
                        release = release,
                        onProgress = { progressState ->
                            updateDownloadState = progressState
                        }
                    )
                    updateDownloadState = result
                    if (result is AppUpdateDownloadState.ReadyToInstall) {
                        installVerifiedApk(result.apkFile)
                    }
                }
            },
            onCancelDownload = {
                activeDownloadJob?.cancel()
                activeDownloadJob = null
                updateDownloadState = AppUpdateDownloadState.Idle
            },
            onInstallApk = { apkFile ->
                installVerifiedApk(apkFile)
            },
            onPermissionReturned = { apkFile ->
                if (GitHubUpdateManager.canInstallPackages(context)) {
                    installVerifiedApk(apkFile)
                } else {
                    updateDownloadState = AppUpdateDownloadState.NeedsInstallPermission(apkFile, apkFile.name)
                }
            },
            onDismiss = { showUpdateCenterSheet = false }
        )
    }

    if (showOfflineMigrationPrompt) {
        com.example.ui.sheets.ConfirmOfflineMigrationDialog(
            onMigrate = {
                viewModel.migrateOfflineDataToCurrentAccount {
                    logoRevision++
                }
            },
            onKeepSeparate = {
                viewModel.dismissOfflineMigrationPrompt()
            }
        )
    }

    if (showWipeConfirmDialog) {
        com.example.ui.sheets.ConfirmWipeLocalDataDialog(
            onConfirm = {
                showWipeConfirmDialog = false
                AuthManager.signOut(
                    credentialManager = credentialManager,
                    scope = scope,
                    onBeforeSignOut = {
                        hisabRepository.clearAllForUser(currentUserId)
                        KiranaRepository.clearLocalDeviceData(
                            context = context,
                            localDao = KiranaDatabase.getInstance(context).kiranaDao(),
                            userId = currentUserId,
                            wipeRoomRecords = true
                        )
                    },
                    onSignOutComplete = onSignedOut
                )
            },
            onDismiss = { showWipeConfirmDialog = false }
        )
    }

    // Hisab Khata Modal Sheets
    if (showCustomerEditorSheet) {
        CustomerEditorSheet(
            existingCustomer = editingCustomer,
            onSave = { name, phone, address, notes, oldDebt, oldReason ->
                hisabViewModel.saveCustomer(
                    existingId = editingCustomer?.id,
                    name = name,
                    phone = phone,
                    address = address,
                    notes = notes,
                    openingOldDebt = oldDebt,
                    openingDebtReason = oldReason,
                    onSaved = {
                        showCustomerEditorSheet = false
                        editingCustomer = null
                    }
                )
            },
            onDismiss = {
                showCustomerEditorSheet = false
                editingCustomer = null
            }
        )
    }

    activeProfileCustomerId?.let { cid ->
        val summary = hisabCustomerSummaries.firstOrNull { it.customer.id == cid }
        if (summary != null) {
            CustomerProfileSheet(
                summary = summary,
                shopProfile = shopProfile,
                onEditCustomer = {
                    editingCustomer = summary.customer
                    showCustomerEditorSheet = true
                },
                onDeleteCustomer = {
                    hisabViewModel.deleteCustomer(summary.customer) {
                        activeProfileCustomerId = null
                    }
                },
                onAddDebt = { isHistorical ->
                    debtTargetCustomerId = summary.customer.id
                    debtTargetIsHistorical = isHistorical
                },
                onCollectPayment = {
                    collectTargetCustomerId = summary.customer.id
                },
                onSetReminder = {
                    reminderTargetCustomerId = summary.customer.id
                },
                onDeleteTransaction = { tx ->
                    hisabViewModel.deleteKhataTransaction(tx.id)
                },
                onDismiss = { activeProfileCustomerId = null }
            )
        }
    }

    debtTargetCustomerId?.let { cid ->
        val summary = hisabCustomerSummaries.firstOrNull { it.customer.id == cid }
        if (summary != null) {
            AddDebtOrRecordSheet(
                customer = summary.customer,
                initialIsHistorical = debtTargetIsHistorical,
                onSave = { amount, isHistorical, reason, category, notes, occurredAt, deductAccount, reminderMillis ->
                    hisabViewModel.addCustomerDebt(
                        customerId = summary.customer.id,
                        amount = amount,
                        isHistoricalRecord = isHistorical,
                        reason = reason,
                        serviceCategory = category,
                        notes = notes,
                        occurredAtMillis = occurredAt,
                        deductFromAccount = deductAccount,
                        reminderMillis = reminderMillis,
                        currentBalanceBefore = summary.currentBalance,
                        onSaved = { debtTargetCustomerId = null }
                    )
                },
                onDismiss = { debtTargetCustomerId = null }
            )
        }
    }

    collectTargetCustomerId?.let { cid ->
        val summary = hisabCustomerSummaries.firstOrNull { it.customer.id == cid }
        if (summary != null) {
            CollectPaymentSheet(
                customer = summary.customer,
                currentBalance = summary.currentBalance,
                onCollect = { amount, account, notes, occurredAt, clearReminder ->
                    hisabViewModel.collectCustomerPayment(
                        customerId = summary.customer.id,
                        amount = amount,
                        account = account,
                        notes = notes,
                        occurredAtMillis = occurredAt,
                        clearReminderIfSettled = clearReminder,
                        currentBalanceBefore = summary.currentBalance,
                        onSaved = { collectTargetCustomerId = null }
                    )
                },
                onDismiss = { collectTargetCustomerId = null }
            )
        }
    }

    reminderTargetCustomerId?.let { cid ->
        val summary = hisabCustomerSummaries.firstOrNull { it.customer.id == cid }
        if (summary != null) {
            SetReminderSheet(
                customer = summary.customer,
                currentBalance = summary.currentBalance,
                onSaveReminder = { reminderMillis, note ->
                    hisabViewModel.setCustomerReminder(
                        customer = summary.customer,
                        reminderMillis = reminderMillis,
                        note = note,
                        currentAmountDue = summary.currentBalance.coerceAtLeast(0.0)
                    )
                    reminderTargetCustomerId = null
                },
                onDismiss = { reminderTargetCustomerId = null }
            )
        }
    }

    moneyEntryFlowType?.let { initialType ->
        MoneyEntrySheet(
            initialFlowType = initialType,
            currentBalances = hisabBalances,
            onSave = { flowType, account, targetAccount, amount, tendered, change, title, notes, occurredAt ->
                hisabViewModel.recordMoneyEntry(
                    flowType = flowType,
                    account = account,
                    targetAccount = targetAccount,
                    amount = amount,
                    cashTendered = tendered,
                    changeReturned = change,
                    title = title,
                    notes = notes,
                    occurredAtMillis = occurredAt,
                    onSaved = { moneyEntryFlowType = null }
                )
            },
            onSaveAeps = { amount, commission, commissionAccount, sourceCashAccount, customerName, notes, occurredAt ->
                hisabViewModel.recordAepsWithdrawal(
                    amount = amount,
                    commission = commission,
                    commissionAccount = commissionAccount,
                    sourceCashAccount = sourceCashAccount,
                    customerName = customerName,
                    notes = notes,
                    occurredAtMillis = occurredAt,
                    onSaved = { moneyEntryFlowType = null }
                )
            },
            onDismiss = { moneyEntryFlowType = null }
        )
    }

    if (showDailyOpeningSheet) {
        DailyOpeningSheet(
            currentBalances = hisabBalances,
            onSaveOpening = { targetDrawer, targetBank, targetAepsCash, targetAepsBank, addOnTop, note ->
                hisabViewModel.saveDailyOpeningBalance(
                    targetDrawer = targetDrawer,
                    targetBank = targetBank,
                    targetAepsCash = targetAepsCash,
                    targetAepsBank = targetAepsBank,
                    currentDrawer = hisabBalances.drawerBalance,
                    currentBank = hisabBalances.bankBalance,
                    currentAepsCash = hisabBalances.aepsCashBalance,
                    currentAepsBank = hisabBalances.aepsBankBalance,
                    addOnTop = addOnTop,
                    note = note,
                    onSaved = { showDailyOpeningSheet = false }
                )
            },
            onDismiss = { showDailyOpeningSheet = false }
        )
    }

    if (showVoiceAiSheet) {
        val knownNames = remember(hisabCustomerSummaries) {
            hisabCustomerSummaries.map { it.customer.name }
        }
        VoiceHisabSheet(
            uiState = voiceAiUiState,
            currentBalances = hisabBalances,
            isMorningOnboarding = voiceAiMorningMode,
            existingCustomerNames = knownNames,
            onParseTranscript = { spoken ->
                voiceAiViewModel.parseTranscript(
                    transcript = spoken,
                    currentBalances = hisabBalances,
                    existingCustomerNames = knownNames,
                    isMorningOnboardingHint = voiceAiMorningMode
                )
            },
            onUpdateOpening = { transform -> voiceAiViewModel.updateOpening(transform) },
            onUpdateEntry = { id, transform -> voiceAiViewModel.updateEntry(id, transform) },
            onSwitchEntryAccount = { id, acc -> voiceAiViewModel.switchAccount(id, acc) },
            onRemoveEntry = { id -> voiceAiViewModel.removeEntry(id) },
            onResetToInput = { voiceAiViewModel.reset() },
            onConfirmPlan = { verifiedPlan ->
                hisabViewModel.applyVerifiedVoicePlan(verifiedPlan) {
                    showVoiceAiSheet = false
                    voiceAiViewModel.reset()
                }
            },
            onDismiss = {
                showVoiceAiSheet = false
                voiceAiViewModel.reset()
            }
        )
    }
}
