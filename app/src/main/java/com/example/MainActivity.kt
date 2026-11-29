package com.example

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.printing.PdfInvoiceGenerator
import com.example.data.backup.BackupManager
import com.example.data.preferences.AppPreferences
import com.example.data.repository.ActiveSession
import com.example.domain.model.CurrencyCode
import com.example.domain.model.DigitStyle
import com.example.domain.model.UserRole
import com.example.ui.screens.BackupAndRestoreScreen
import com.example.ui.screens.CashLedgerAndExpensesScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.FirstRunSetupScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.InvoicesScreen
import com.example.ui.screens.MamoGlassLoginScreen
import com.example.ui.screens.MamoGlassSplashScreen
import com.example.ui.screens.MamoWelcomeScreen
import com.example.ui.screens.MoreMenuScreen
import com.example.ui.screens.MoreSubScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.PartiesAndDebtsScreen
import com.example.ui.screens.PosScreen
import com.example.ui.screens.QuickSaleDialog
import com.example.ui.components.FormattedSalesInvoiceDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WorkersAndAuditScreen
import com.example.ui.theme.LocalMamoColors
import com.example.ui.theme.MamoAccountingTheme
import com.example.ui.viewmodel.AuthGateState
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.InventoryViewModel
import com.example.ui.viewmodel.InvoicesAndFinanceViewModel
import com.example.ui.viewmodel.PosViewModel
import com.example.ui.viewmodel.SessionViewModel
import com.google.firebase.auth.FirebaseUser
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

private enum class MainTab(
    val label: String,
    val icon: ImageVector,
    val tag: String
) {
    HOME("الرئيسية", Icons.Filled.Home, "nav_tab_home"),
    INVENTORY("المخزون", Icons.Filled.Inventory2, "nav_tab_inventory"),
    POS("مبيع مباشر", Icons.Filled.PointOfSale, "nav_tab_pos"),
    INVOICES("الفواتير", Icons.Filled.ReceiptLong, "nav_tab_invoices"),
    MORE("المزيد", Icons.Filled.MoreHoriz, "nav_tab_more")
}

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject
    lateinit var pdfGenerator: PdfInvoiceGenerator

    @Inject
    lateinit var backupManager: BackupManager

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        setContent {
            val sessionViewModel: SessionViewModel = hiltViewModel()
            val prefs by sessionViewModel.preferences.collectAsStateWithLifecycle()
            val gateState by sessionViewModel.gateState.collectAsStateWithLifecycle()
            val hasAdmin by sessionViewModel.hasAdmin.collectAsStateWithLifecycle()
            val users by sessionViewModel.activeUsers.collectAsStateWithLifecycle()
            val firebaseUser by sessionViewModel.firebaseUser.collectAsStateWithLifecycle()
            val isBusy by sessionViewModel.isBusy.collectAsStateWithLifecycle()
            val errorMessage by sessionViewModel.errorMessage.collectAsStateWithLifecycle()

            LaunchedEffect(gateState) {
                when (gateState) {
                    AuthGateState.Splash -> enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    )
                    AuthGateState.PinLogin -> enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    )
                    is AuthGateState.Authenticated -> enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    )
                    else -> enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    )
                }
            }

            MamoAccountingTheme(themeMode = prefs.themeMode) {
                val context = LocalContext.current
                Crossfade(
                    targetState = gateState,
                    animationSpec = tween(500),
                    label = "auth_gate_crossfade"
                ) { gate ->
                    when (gate) {
                        AuthGateState.Splash -> {
                            MamoGlassSplashScreen(
                                onFinished = { sessionViewModel.onSplashFinished() }
                            )
                        }
                        is AuthGateState.Welcome -> {
                            MamoWelcomeScreen(
                                hasAdmin = gate.hasAdmin,
                                storeName = prefs.storeName,
                                storeSubtitle = prefs.storeSubtitle,
                                onContinueClick = { sessionViewModel.proceedFromWelcome() }
                            )
                        }
                        AuthGateState.FirstRunSetup -> {
                            BackHandler { sessionViewModel.backToLogin() }
                            FirstRunSetupScreen(
                                firebaseUser = firebaseUser,
                                isBusy = isBusy,
                                errorMessage = errorMessage,
                                onGoogleSignInClick = { sessionViewModel.signInWithGoogle(this@MainActivity) },
                                onCompleteSetup = { name, pin, rate, biometric ->
                                    sessionViewModel.completeFirstRunSetup(name, pin, rate, biometric)
                                },
                                onBackToWelcome = { sessionViewModel.backToLogin() }
                            )
                        }
                        AuthGateState.PinLogin -> {
                            MamoGlassLoginScreen(
                                hasAdmin = hasAdmin,
                                users = users,
                                firebaseUser = firebaseUser,
                                digitStyle = prefs.digitStyle,
                                storePhone = prefs.storePhone,
                                isBusy = isBusy,
                                errorMessage = errorMessage,
                                onToggleDigitStyle = {
                                    sessionViewModel.setDigitStyle(
                                        if (prefs.digitStyle == DigitStyle.ENGLISH) DigitStyle.ARABIC else DigitStyle.ENGLISH
                                    )
                                },
                                onPinLogin = { uid, pin -> sessionViewModel.loginWithPin(uid, pin) },
                                onBiometricUnlock = { sessionViewModel.unlockAdminWithBiometric() },
                                onGoogleSignInClick = { sessionViewModel.signInWithGoogle(this@MainActivity) },
                                onOpenFirstRunSetup = { sessionViewModel.openFirstRunSetup() }
                            )
                        }
                        is AuthGateState.Authenticated -> {
                            MainAppShell(
                                session = gate.session,
                                prefs = prefs,
                                firebaseUser = firebaseUser,
                                pdfGenerator = pdfGenerator,
                                backupManager = backupManager,
                                sessionViewModel = sessionViewModel,
                                onLinkGoogleClick = { sessionViewModel.signInWithGoogle(context) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainAppShell(
    session: ActiveSession,
    prefs: AppPreferences,
    firebaseUser: FirebaseUser?,
    pdfGenerator: PdfInvoiceGenerator,
    backupManager: BackupManager,
    sessionViewModel: SessionViewModel,
    onLinkGoogleClick: () -> Unit
) {
    val context = LocalContext.current
    val dashVm: DashboardViewModel = hiltViewModel()
    val invVm: InventoryViewModel = hiltViewModel()
    val posVm: PosViewModel = hiltViewModel()
    val backofficeVm: InvoicesAndFinanceViewModel = hiltViewModel()

    val dashState by dashVm.uiState.collectAsStateWithLifecycle()
    val dashBusy by dashVm.isBusy.collectAsStateWithLifecycle()
    val pendingDriveConsent by dashVm.pendingDriveConsent.collectAsStateWithLifecycle()
    val invState by invVm.uiState.collectAsStateWithLifecycle()
    val repricePreview by invVm.repricePreview.collectAsStateWithLifecycle()
    val posState by posVm.uiState.collectAsStateWithLifecycle()
    val posSubmitting by posVm.isSubmitting.collectAsStateWithLifecycle()
    val backofficeState by backofficeVm.uiState.collectAsStateWithLifecycle()
    val selectedSaleItems by backofficeVm.selectedSaleItems.collectAsStateWithLifecycle()

    val dashMsg by dashVm.statusMessage.collectAsStateWithLifecycle()
    val invMsg by invVm.statusMessage.collectAsStateWithLifecycle()
    val posMsg by posVm.statusMessage.collectAsStateWithLifecycle()
    val backofficeMsg by backofficeVm.statusMessage.collectAsStateWithLifecycle()

    val posPdf by posVm.generatedPdfFile.collectAsStateWithLifecycle()
    val backofficePdf by backofficeVm.pdfToShare.collectAsStateWithLifecycle()
    val lastCompletedInvoice by posVm.lastCompletedInvoice.collectAsStateWithLifecycle()
    val lastCompletedCustomerInfo by posVm.lastCompletedCustomerInfo.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(dashMsg) {
        dashMsg?.let {
            snackbarHostState.showSnackbar(it)
            dashVm.clearMessage()
        }
    }
    LaunchedEffect(invMsg) {
        invMsg?.let {
            snackbarHostState.showSnackbar(it)
            invVm.clearMessage()
        }
    }
    LaunchedEffect(posMsg) {
        posMsg?.let {
            snackbarHostState.showSnackbar(it)
            posVm.clearMessage()
        }
    }
    LaunchedEffect(backofficeMsg) {
        backofficeMsg?.let {
            snackbarHostState.showSnackbar(it)
            backofficeVm.clearMessage()
        }
    }

    LaunchedEffect(posPdf) {
        posPdf?.let { file ->
            context.startActivity(Intent.createChooser(pdfGenerator.buildSharePdfIntent(file), "مشاركة فاتورة PDF"))
            posVm.clearGeneratedPdf()
        }
    }
    LaunchedEffect(backofficePdf) {
        backofficePdf?.let { file ->
            context.startActivity(Intent.createChooser(pdfGenerator.buildSharePdfIntent(file), "مشاركة مستند PDF"))
            backofficeVm.clearPdf()
        }
    }

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var moreSubScreen by rememberSaveable { mutableStateOf(MoreSubScreen.MENU) }
    var showQuickSaleDialog by rememberSaveable { mutableStateOf(false) }

    if (selectedTab != MainTab.HOME && moreSubScreen == MoreSubScreen.MENU) {
        BackHandler {
            selectedTab = MainTab.HOME
        }
    }

    if (selectedTab == MainTab.MORE && moreSubScreen != MoreSubScreen.MENU) {
        Box(modifier = Modifier.fillMaxSize()) {
            when (moreSubScreen) {
                MoreSubScreen.PARTIES_DEBTS -> PartiesAndDebtsScreen(
                    uiState = backofficeState,
                    prefs = prefs,
                    onBack = { moreSubScreen = MoreSubScreen.MENU },
                    onAddCustomer = { n, p, a, l -> backofficeVm.addCustomer(n, p, a, l) },
                    onAddSupplier = { n, p, a -> backofficeVm.addSupplier(n, p, a) },
                    onPayDebt = { id, amt, curr, note -> backofficeVm.payDebt(id, amt, curr, note) },
                    onShareStatementPdf = { id, name, isCust, bal ->
                        backofficeVm.sharePartyStatementPdf(id, name, isCust, bal)
                    }
                )
                MoreSubScreen.FINANCE_LEDGER -> CashLedgerAndExpensesScreen(
                    uiState = backofficeState,
                    prefs = prefs,
                    onBack = { moreSubScreen = MoreSubScreen.MENU },
                    onAddExpense = { cat, amt, curr, loss, uri, note ->
                        backofficeVm.addExpense(cat, amt, curr, loss, uri, note)
                    },
                    onAddWithdrawal = { amt, curr, note -> backofficeVm.addWithdrawal(amt, curr, note) },
                    onAddCapital = { type, amt, curr, note -> backofficeVm.addCapital(type, amt, curr, note) },
                    onCloseCash = { usd, syp, note -> backofficeVm.closeCashRegister(usd, syp, note) }
                )
                MoreSubScreen.BACKUP_RESTORE -> BackupAndRestoreScreen(
                    dashboardState = dashState,
                    prefs = prefs,
                    firebaseUser = firebaseUser,
                    isBusy = dashBusy,
                    backupManager = backupManager,
                    pendingDriveConsent = pendingDriveConsent,
                    onBack = { moreSubScreen = MoreSubScreen.MENU },
                    onLinkGoogle = onLinkGoogleClick,
                    onSaveBackendUrl = { dashVm.saveTigrisBackendUrl(it) },
                    onSetSafFolder = { backofficeVm.setSafBackupUri(it) },
                    onRunLocalBackup = { dashVm.runLocalBackup() },
                    onRunCloudBackup = { dashVm.runCloudBackup() },
                    onLoadCloudBackups = { showErr -> dashVm.loadCloudBackups(showErr) },
                    onDriveAction = { action, allowPrompt -> dashVm.triggerDriveAction(action, allowPrompt) },
                    onDriveConsentResult = { token, err -> dashVm.onDriveConsentResult(token, err) },
                    onRestoreLocal = { dashVm.restoreLocalBackup(it) },
                    onRestoreSafUri = { dashVm.restoreFromSafUri(it) },
                    onRestoreCloud = { dashVm.restoreCloudBackup(it) },
                    onDeleteCloud = { dashVm.deleteCloudBackup(it) }
                )
                MoreSubScreen.WORKERS_AUDIT -> WorkersAndAuditScreen(
                    uiState = backofficeState,
                    prefs = prefs,
                    onBack = { moreSubScreen = MoreSubScreen.MENU },
                    onCreateWorker = { n, pin, perms -> backofficeVm.createWorker(n, pin, perms) },
                    onToggleActive = { id, active -> backofficeVm.toggleWorkerActive(id, active) },
                    onDeleteWorker = { backofficeVm.deleteWorker(it) }
                )
                MoreSubScreen.NOTIFICATIONS -> NotificationsScreen(
                    uiState = backofficeState,
                    prefs = prefs,
                    onBack = { moreSubScreen = MoreSubScreen.MENU },
                    onMarkRead = { backofficeVm.markNotificationRead(it) },
                    onMarkAllRead = { backofficeVm.markAllNotificationsRead() }
                )
                MoreSubScreen.SETTINGS -> SettingsScreen(
                    prefs = prefs,
                    firebaseUser = firebaseUser,
                    onBack = { moreSubScreen = MoreSubScreen.MENU },
                    onThemeChange = { sessionViewModel.setThemeMode(it) },
                    onDigitStyleChange = { sessionViewModel.setDigitStyle(it) },
                    onProfitModeChange = { sessionViewModel.setProfitFormulaMode(it) },
                    onSaveStoreProfile = { n, sub, ph, addr, f ->
                        backofficeVm.updateStoreProfile(n, sub, ph, addr, f)
                    },
                    onSavePrinter = { type, addr, name, width ->
                        backofficeVm.updatePrinterConfig(type, addr, name, width)
                    },
                    onTestPrinter = { backofficeVm.testThermalPrinter() },
                    onLinkGoogle = onLinkGoogleClick,
                    onUpdateAdminPin = { pin, bio ->
                        backofficeVm.updateAdminSecurity(pin.takeIf { it.isNotBlank() }, bio, firebaseUser)
                    }
                )
                MoreSubScreen.MENU -> Unit
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
            )
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp
        val ext = LocalMamoColors.current

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xFF1A334D),
                        titleContentColor = Color.White,
                        actionIconContentColor = Color.White
                    ),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFF54B948),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.Storefront,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = prefs.storeName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFFA3E635),
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${session.user.name} • ${if (session.role == UserRole.ADMIN) "المدير العام" else "مبيعات"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                selectedTab = MainTab.MORE
                                moreSubScreen = MoreSubScreen.NOTIFICATIONS
                            },
                            modifier = Modifier.testTag("topbar_notifications_btn")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (backofficeState.unreadNotifications > 0) {
                                        Badge(containerColor = Color(0xFFF59E0B), contentColor = Color.White) {
                                            Text(backofficeState.unreadNotifications.toString())
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Filled.Notifications, contentDescription = "الإشعارات")
                            }
                        }
                        IconButton(
                            onClick = {
                                selectedTab = MainTab.INVOICES
                                moreSubScreen = MoreSubScreen.MENU
                            },
                            modifier = Modifier.testTag("topbar_invoices_btn")
                        ) {
                            Icon(Icons.Filled.ReceiptLong, contentDescription = "الفواتير")
                        }
                        if (session.role == UserRole.ADMIN) {
                            IconButton(
                                onClick = {
                                    selectedTab = MainTab.MORE
                                    moreSubScreen = MoreSubScreen.SETTINGS
                                },
                                modifier = Modifier.testTag("topbar_settings_btn")
                            ) {
                                Icon(Icons.Filled.Settings, contentDescription = "الإعدادات")
                            }
                        }
                        IconButton(
                            onClick = { sessionViewModel.lockApp() },
                            modifier = Modifier.testTag("topbar_lock_btn")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = "قفل التطبيق")
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        MainTab.entries.forEach { tab ->
                            val isSelected = selectedTab == tab
                            NavigationBarItem(
                                selected = isSelected,
                                onClick = {
                                    if (tab == MainTab.POS) {
                                        showQuickSaleDialog = true
                                    } else {
                                        selectedTab = tab
                                        if (tab != MainTab.MORE) moreSubScreen = MoreSubScreen.MENU
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ext.profit,
                                    selectedTextColor = ext.profit,
                                    indicatorColor = ext.profitContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.tag)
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
                if (useRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        MainTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = selectedTab == tab,
                                onClick = {
                                    if (tab == MainTab.POS) {
                                        showQuickSaleDialog = true
                                    } else {
                                        selectedTab = tab
                                        if (tab != MainTab.MORE) moreSubScreen = MoreSubScreen.MENU
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (selectedTab) {
                        MainTab.HOME -> DashboardScreen(
                            uiState = dashState,
                            session = session,
                            prefs = prefs,
                            isBusy = dashBusy,
                            pdfGenerator = pdfGenerator,
                            onUpdateRate = { rate, note -> dashVm.updateDailyRate(rate, note) },
                            onUpdateRateForDate = { dateKey, rate, note -> dashVm.updateRateForDate(dateKey, rate, note) },
                            onRefreshSqlite = { dashVm.refreshSqliteHealthAndBackups() },
                            onLocalBackup = { dashVm.runLocalBackup() },
                            onCloudBackup = { dashVm.runCloudBackup() },
                            onOpenRestoreScreen = {
                                selectedTab = MainTab.MORE
                                moreSubScreen = MoreSubScreen.BACKUP_RESTORE
                            },
                            onNavigateToPos = { showQuickSaleDialog = true },
                            onExportCsv = { uri, rows -> dashVm.exportReportCsv(uri, rows) },
                            onNavigateToInventory = { selectedTab = MainTab.INVENTORY },
                            onNavigateToInvoices = { selectedTab = MainTab.INVOICES },
                            onToggleDisplayCurrency = {
                                sessionViewModel.setDisplayCurrency(
                                    if (prefs.displayCurrency == CurrencyCode.USD) CurrencyCode.SYP else CurrencyCode.USD
                                )
                            }
                        )
                        MainTab.INVENTORY -> InventoryScreen(
                            uiState = invState,
                            session = session,
                            prefs = prefs,
                            repricePreview = repricePreview,
                            onSearchChange = { invVm.setSearchQuery(it) },
                            onSelectCategory = { invVm.selectCategory(it) },
                            onSelectStatus = { invVm.setStatusFilter(it) },
                            onSaveProduct = { prod, isNew -> invVm.saveProduct(prod, isNew) },
                            onSaveMultiProducts = { invVm.saveMultiProducts(it) },
                            onImportCsv = { invVm.importCsvUri(it) },
                            onDeleteProduct = { invVm.deleteProduct(it) },
                            onAddCategory = { invVm.addCategory(it) },
                            onPreviewReprice = { catId, pct -> invVm.loadRepricePreview(catId, pct) },
                            onApplyReprice = { catId, pct -> invVm.applyBatchReprice(catId, pct) },
                            onRecordStocktake = { id, qty, note -> invVm.recordStocktake(id, qty, note) },
                            observeMovements = { invVm.observeProductMovements(it) }
                        )
                        MainTab.POS -> PosScreen(
                            uiState = posState,
                            session = session,
                            prefs = prefs,
                            isSubmitting = posSubmitting,
                            onSelectCategory = { posVm.selectCategory(it) },
                            onSearchChange = { posVm.setSearchQuery(it) },
                            onBarcodeScanned = { posVm.addByBarcode(it) },
                            onSaleModeChange = { posVm.setSalePriceMode(it) },
                            onDisplayCurrencyChange = { posVm.setDisplayCurrency(it) },
                            onAddProduct = { posVm.addProductToCart(it) },
                            onUpdateQty = { pid, qty -> posVm.updateItemQuantity(pid, qty) },
                            onUpdatePriceAndDiscount = { pid, p, d -> posVm.updateItemPriceAndDiscount(pid, p, d) },
                            onSelectCustomer = { id, name -> posVm.selectCustomer(id, name) },
                            onQuickAddCustomer = { name, phone -> posVm.quickAddCustomer(name, phone) },
                            onPaymentMethodChange = { posVm.setPaymentMethod(it) },
                            onPaidAmountChange = { posVm.setPaidAmountText(it) },
                            onDiscountChange = { posVm.setDiscountText(it) },
                            onNotesChange = { posVm.setNotes(it) },
                            onCompleteSale = { action, ctx -> posVm.completeSale(action, ctx) }
                        )
                        MainTab.INVOICES -> InvoicesScreen(
                            uiState = backofficeState,
                            selectedSaleItems = selectedSaleItems,
                            session = session,
                            prefs = prefs,
                            onLoadSaleItems = { backofficeVm.loadSaleItems(it) },
                            onPrintThermalSale = { backofficeVm.printThermalSale(it) },
                            onPrintA4Sale = { ctx, inv -> backofficeVm.printA4Sale(ctx, inv) },
                            onShareSalePdf = { backofficeVm.shareSalePdf(it) },
                            onSharePurchasePdf = { backofficeVm.sharePurchasePdf(it) },
                            onCancelSaleInvoice = { backofficeVm.cancelSaleInvoice(it) },
                            onCreatePurchase = { lines, supId, supName, curr, method, paid, disc, notes ->
                                backofficeVm.createPurchaseInvoice(lines, supId, supName, curr, method, paid, disc, notes)
                            },
                            onProcessReturn = { isSale, invId, pid, qty, reason ->
                                backofficeVm.processReturn(isSale, invId, pid, qty, reason)
                            }
                        )
                        MainTab.MORE -> MoreMenuScreen(
                            session = session,
                            unreadNotifications = backofficeState.unreadNotifications,
                            onNavigateSub = { moreSubScreen = it },
                            onLockApp = { sessionViewModel.lockApp() }
                        )
                    }
                }
            }
        }
    }

    if (showQuickSaleDialog) {
        QuickSaleDialog(
            uiState = posState,
            prefs = prefs,
            isSubmitting = posSubmitting,
            onDismiss = { showQuickSaleDialog = false },
            onOpenFullPos = {
                showQuickSaleDialog = false
                selectedTab = MainTab.POS
                moreSubScreen = MoreSubScreen.MENU
            },
            onSubmitCartSale = { cartItems, mode, curr, custId, custName, custPhone, custAddr, payMethod, paidAmt, disc, notes, action, ctx ->
                posVm.submitQuickCartSale(
                    cartItems = cartItems,
                    saleMode = mode,
                    currency = curr,
                    customerId = custId,
                    customerName = custName,
                    customerPhone = custPhone,
                    customerAddress = custAddr,
                    paymentMethod = payMethod,
                    paidAmountInCurrency = paidAmt,
                    discountInCurrency = disc,
                    notes = notes,
                    action = action,
                    contextForPrint = ctx,
                    onCompleted = { showQuickSaleDialog = false }
                )
            }
        )
    }

    lastCompletedInvoice?.let { (invoice, items) ->
        FormattedSalesInvoiceDialog(
            invoice = invoice,
            items = items,
            prefs = prefs,
            customerPhone = lastCompletedCustomerInfo.first,
            customerAddress = lastCompletedCustomerInfo.second,
            onPrintThermal = { posVm.printThermalInvoice(invoice, items) },
            onPrintA4 = { posVm.printA4Invoice(context, invoice, items, lastCompletedCustomerInfo.first, lastCompletedCustomerInfo.second) },
            onSharePdf = { posVm.shareInvoicePdf(invoice, items, lastCompletedCustomerInfo.first, lastCompletedCustomerInfo.second) },
            onDismiss = { posVm.clearLastInvoice() }
        )
    }
}
