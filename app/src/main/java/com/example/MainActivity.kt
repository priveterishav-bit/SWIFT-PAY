package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.local.PayPulseDatabase
import com.example.data.model.AuthSession
import com.example.data.model.BankAccount
import com.example.data.model.ThemeMode
import com.example.data.model.TxType
import com.example.data.model.UiState
import com.example.data.model.UpiRecipient
import com.example.data.preferences.LocalSupportTicket
import com.example.data.preferences.SavedUpiContact
import com.example.data.preferences.UserPreferencesRepository
import com.example.util.UpiQrParser
import com.example.data.repository.FirestorePaymentRepository
import com.example.data.repository.RoomPaymentRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.attemptAutoSignIn
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutGoogle
import com.example.ui.components.MyUpiQrSheet
import com.example.ui.components.NotificationsSheet
import com.example.ui.components.PayPulseBottomBar
import com.example.ui.components.ProfileSettingsSheet
import com.example.ui.history.HistoryScreen
import com.example.ui.home.BankTransferSheet
import com.example.ui.home.HomeScreen
import com.example.ui.home.PayContactsSheet
import com.example.ui.home.SelfTransferSheet
import com.example.ui.insights.InsightsScreen
import com.example.ui.navigation.HelpCenterRoute
import com.example.ui.navigation.HistoryRoute
import com.example.ui.navigation.HomeRoute
import com.example.ui.navigation.InsightsRoute
import com.example.ui.navigation.PaymentAmountRoute
import com.example.ui.navigation.ReceiptRoute
import com.example.ui.navigation.ScannerRoute
import com.example.ui.navigation.UpiPinRoute
import com.example.ui.payment.PaymentAmountScreen
import com.example.ui.payment.UpiPinScreen
import com.example.ui.receipt.ReceiptScreen
import com.example.ui.scanner.QrScannerScreen
import com.example.ui.support.HelpCenterScreen
import com.example.ui.theme.PayPulseTheme
import com.example.ui.viewmodel.WalletViewModel
import com.example.util.IndianFormatters
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val prefsRepo = remember(context) { UserPreferencesRepository(context.applicationContext) }
            val themeMode by prefsRepo.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val soundMuted by prefsRepo.soundMuted.collectAsStateWithLifecycle(initialValue = false)
            val virtualCardOrdered by prefsRepo.virtualCardOrdered.collectAsStateWithLifecycle(initialValue = false)
            val supportTickets by prefsRepo.supportTickets.collectAsStateWithLifecycle(initialValue = emptyList())
            val savedContacts by prefsRepo.savedContacts.collectAsStateWithLifecycle(initialValue = emptyList())

            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            val scope = rememberCoroutineScope()

            PayPulseTheme(darkTheme = isDarkTheme) {
                var showSplashOverlay by remember { mutableStateOf(true) }

                LaunchedEffect(Unit) {
                    delay(900L)
                    showSplashOverlay = false
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    PayPulseAppRoot(
                        prefsRepo = prefsRepo,
                        themeMode = themeMode,
                        isDarkTheme = isDarkTheme,
                        soundMuted = soundMuted,
                        virtualCardOrdered = virtualCardOrdered,
                        supportTickets = supportTickets,
                        savedContacts = savedContacts,
                        onToggleSoundMuted = { muted ->
                            scope.launch { prefsRepo.setSoundMuted(muted) }
                        },
                        onChangeThemeMode = { mode ->
                            scope.launch { prefsRepo.setThemeMode(mode) }
                        },
                        onToggleTheme = {
                            val next = if (isDarkTheme) ThemeMode.LIGHT else ThemeMode.DARK
                            scope.launch { prefsRepo.setThemeMode(next) }
                        },
                        onOrderVirtualCard = { ordered ->
                            scope.launch { prefsRepo.setVirtualCardOrdered(ordered) }
                        },
                        onSubmitSupportTicket = { topic, message ->
                            scope.launch {
                                prefsRepo.addSupportTicket(
                                    LocalSupportTicket(
                                        id = UUID.randomUUID().toString(),
                                        topic = topic,
                                        message = message,
                                        createdAtMillis = System.currentTimeMillis()
                                    )
                                )
                            }
                        },
                        onSaveContact = { id, label, upiId ->
                            scope.launch {
                                prefsRepo.saveContact(
                                    SavedUpiContact(
                                        id = id ?: UUID.randomUUID().toString(),
                                        label = label,
                                        upiId = upiId,
                                        bankName = UpiQrParser.resolveBankName(upiId),
                                        updatedAtMillis = System.currentTimeMillis()
                                    )
                                )
                            }
                        },
                        onDeleteContact = { id ->
                            scope.launch { prefsRepo.deleteContact(id) }
                        }
                    )

                    AnimatedVisibility(
                        visible = showSplashOverlay,
                        exit = fadeOut()
                    ) {
                        SwiftPaySplashOverlay(
                            onDismiss = { showSplashOverlay = false }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwiftPaySplashOverlay(onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF141414))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .testTag("launch_splash_overlay")
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF242424),
                modifier = Modifier.size(84.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.swift_pay_emblem_fg),
                    contentDescription = "Swift Pay Emblem",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                )
            }
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            )
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color.White.copy(alpha = 0.12f)
            ) {
                Text(
                    text = "UI Prototype • Fintech Concept",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        // Frame 1 Subtle Biometric / Fingerprint Mark at bottom center
        Icon(
            imageVector = Icons.Default.Fingerprint,
            contentDescription = "Biometric ready",
            tint = Color.White.copy(alpha = 0.35f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 56.dp)
                .size(48.dp)
        )
    }
}

@Composable
private fun PayPulseAppRoot(
    prefsRepo: UserPreferencesRepository,
    themeMode: ThemeMode,
    isDarkTheme: Boolean,
    soundMuted: Boolean,
    virtualCardOrdered: Boolean,
    supportTickets: List<LocalSupportTicket>,
    savedContacts: List<SavedUpiContact>,
    onToggleSoundMuted: (Boolean) -> Unit,
    onChangeThemeMode: (ThemeMode) -> Unit,
    onToggleTheme: () -> Unit,
    onOrderVirtualCard: (Boolean) -> Unit,
    onSubmitSupportTicket: (topic: String, message: String) -> Unit,
    onSaveContact: (id: String?, label: String, upiId: String) -> Unit,
    onDeleteContact: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val latestSoundMuted by rememberUpdatedState(soundMuted)

    val firebaseUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    val sandboxSession by prefsRepo.sandboxSession.collectAsStateWithLifecycle(initialValue = null)

    var autoSignInChecked by remember { mutableStateOf(Firebase.auth.currentUser != null) }

    LaunchedEffect(Unit) {
        if (Firebase.auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { autoSignInChecked = true },
                onUnauthenticated = { autoSignInChecked = true },
                scope = scope
            )
        }
    }

    val session: AuthSession = when {
        firebaseUser != null -> AuthSession.Google(
            uid = firebaseUser!!.uid,
            displayName = firebaseUser!!.displayName?.takeIf { it.isNotBlank() } ?: "Swift Pay User",
            email = firebaseUser!!.email.orEmpty()
        )
        sandboxSession != null -> AuthSession.MobileSandbox(
            phone = sandboxSession!!.phone,
            displayName = sandboxSession!!.displayName
        )
        !autoSignInChecked -> AuthSession.Loading
        else -> AuthSession.Unauthenticated
    }

    when (session) {
        AuthSession.Loading -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }

        AuthSession.Unauthenticated -> {
            AuthScreen(
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                onGoogleAuthSuccess = {
                    // FirebaseAuth.authStateFlow() automatically transitions session
                },
                onMobileOtpVerified = { phone, displayName ->
                    scope.launch {
                        prefsRepo.saveSandboxSession(phone, displayName)
                    }
                }
            )
        }

        is AuthSession.Google -> {
            key("google_${session.uid}") {
                val viewModel: WalletViewModel = viewModel(
                    key = "google_${session.uid}",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val databaseId = app.getString(R.string.firestore_database_id)
                            val db = FirebaseFirestore.getInstance(databaseId)
                            val handle = session.email.substringBefore("@")
                                .ifBlank { session.displayName }
                            WalletViewModel(
                                repository = FirestorePaymentRepository(db, Firebase.auth, session.uid),
                                holderName = session.displayName,
                                phoneNumber = "",
                                upiHandlePrefix = handle,
                                isSoundMuted = { latestSoundMuted }
                            )
                        }
                    }
                )
                PayPulseAuthenticatedShell(
                    session = session,
                    viewModel = viewModel,
                    themeMode = themeMode,
                    soundMuted = soundMuted,
                    virtualCardOrdered = virtualCardOrdered,
                    supportTickets = supportTickets,
                    savedContacts = savedContacts,
                    onToggleSoundMuted = onToggleSoundMuted,
                    onChangeThemeMode = onChangeThemeMode,
                    onOrderVirtualCard = onOrderVirtualCard,
                    onSubmitSupportTicket = onSubmitSupportTicket,
                    onSaveContact = onSaveContact,
                    onDeleteContact = onDeleteContact,
                    onSignOut = {
                        signOutGoogle(credentialManager, scope)
                    }
                )
            }
        }

        is AuthSession.MobileSandbox -> {
            key("mobile_${session.phone}") {
                val viewModel: WalletViewModel = viewModel(
                    key = "mobile_${session.phone}",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val roomDb = PayPulseDatabase.getInstance(app)
                            WalletViewModel(
                                repository = RoomPaymentRepository(roomDb.localBankDao(), session.phone),
                                holderName = session.displayName,
                                phoneNumber = session.phone,
                                upiHandlePrefix = session.phone,
                                isSoundMuted = { latestSoundMuted }
                            )
                        }
                    }
                )
                PayPulseAuthenticatedShell(
                    session = session,
                    viewModel = viewModel,
                    themeMode = themeMode,
                    soundMuted = soundMuted,
                    virtualCardOrdered = virtualCardOrdered,
                    supportTickets = supportTickets,
                    savedContacts = savedContacts,
                    onToggleSoundMuted = onToggleSoundMuted,
                    onChangeThemeMode = onChangeThemeMode,
                    onOrderVirtualCard = onOrderVirtualCard,
                    onSubmitSupportTicket = onSubmitSupportTicket,
                    onSaveContact = onSaveContact,
                    onDeleteContact = onDeleteContact,
                    onSignOut = {
                        scope.launch {
                            prefsRepo.clearSandboxSession()
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PayPulseAuthenticatedShell(
    session: AuthSession,
    viewModel: WalletViewModel,
    themeMode: ThemeMode,
    soundMuted: Boolean,
    virtualCardOrdered: Boolean,
    supportTickets: List<LocalSupportTicket>,
    savedContacts: List<SavedUpiContact>,
    onToggleSoundMuted: (Boolean) -> Unit,
    onChangeThemeMode: (ThemeMode) -> Unit,
    onOrderVirtualCard: (Boolean) -> Unit,
    onSubmitSupportTicket: (topic: String, message: String) -> Unit,
    onSaveContact: (id: String?, label: String, upiId: String) -> Unit,
    onDeleteContact: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val accountsState by viewModel.accountsState.collectAsStateWithLifecycle()
    val transactionsState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val revealedBalanceIds by viewModel.revealedBalanceAccountIds.collectAsStateWithLifecycle()
    val selectedRecipient by viewModel.selectedRecipient.collectAsStateWithLifecycle()
    val pinActionMode by viewModel.pinActionMode.collectAsStateWithLifecycle()
    val activeReceipt by viewModel.activeReceipt.collectAsStateWithLifecycle()
    val isProcessingPayment by viewModel.isProcessingPayment.collectAsStateWithLifecycle()
    val isSimulatingIncoming by viewModel.isSimulatingIncoming.collectAsStateWithLifecycle()
    val isRefilling by viewModel.isRefilling.collectAsStateWithLifecycle()
    val pinError by viewModel.pinError.collectAsStateWithLifecycle()
    val initError by viewModel.initError.collectAsStateWithLifecycle()

    LaunchedEffect(initError) {
        initError?.let { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val accounts = (accountsState as? UiState.Success)?.data.orEmpty()
    val primaryAccount = accounts.firstOrNull { it.primary } ?: accounts.firstOrNull()
    val transactions = (transactionsState as? UiState.Success)?.data.orEmpty()

    var showProfileSheet by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    var myQrAccount by remember { mutableStateOf<BankAccount?>(null) }
    var showPayContactsSheet by remember { mutableStateOf(false) }
    var showBankTransferSheet by remember { mutableStateOf(false) }
    var showSelfTransferSheet by remember { mutableStateOf(false) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination
    val showBottomBar = currentDest?.hasRoute<HomeRoute>() == true ||
        currentDest?.hasRoute<InsightsRoute>() == true ||
        currentDest?.hasRoute<HistoryRoute>() == true

    val currentTab = when {
        showProfileSheet -> "profile"
        currentDest?.hasRoute<InsightsRoute>() == true -> "insights"
        currentDest?.hasRoute<HistoryRoute>() == true -> "history"
        else -> "home"
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                PayPulseBottomBar(
                    currentTab = currentTab,
                    onNavigateHome = {
                        navController.navigate(HomeRoute) {
                            popUpTo(HomeRoute) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                    onNavigateInsights = {
                        navController.navigate(InsightsRoute) {
                            popUpTo(HomeRoute) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenScanner = {
                        navController.navigate(ScannerRoute)
                    },
                    onNavigateHistory = {
                        navController.navigate(HistoryRoute) {
                            popUpTo(HomeRoute) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenProfile = {
                        showProfileSheet = true
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier.fillMaxSize()
        ) {
            composable<HomeRoute> {
                HomeScreen(
                    accountsState = accountsState,
                    transactionsState = transactionsState,
                    revealedBalanceIds = revealedBalanceIds,
                    virtualCardOrdered = virtualCardOrdered,
                    isRefilling = isRefilling,
                    onOpenProfile = { showProfileSheet = true },
                    onOpenSupport = {
                        navController.navigate(HelpCenterRoute) {
                            launchSingleTop = true
                        }
                    },
                    onOpenNotifications = { showNotificationsSheet = true },
                    onOpenSearch = {
                        navController.navigate(HistoryRoute) {
                            popUpTo(HomeRoute) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenInsights = {
                        navController.navigate(InsightsRoute) {
                            popUpTo(HomeRoute) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenMyQr = { acct -> myQrAccount = acct },
                    onOpenScanner = { navController.navigate(ScannerRoute) },
                    onOpenPayContacts = { showPayContactsSheet = true },
                    onOpenBankTransfer = { showBankTransferSheet = true },
                    onOpenSelfTransfer = { showSelfTransferSheet = true },
                    onCheckBalanceClick = { acct ->
                        viewModel.startCheckBalancePinFlow(acct)
                        navController.navigate(UpiPinRoute)
                    },
                    onHideBalanceClick = { acctId ->
                        viewModel.hideBalance(acctId)
                    },
                    onRefillAccount = { acct ->
                        viewModel.refillAccount(acct) { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    },
                    onOrderVirtualCard = { ordered ->
                        onOrderVirtualCard(ordered)
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (ordered) "Virtual prototype card activated" else "Virtual card unlinked"
                            )
                        }
                    },
                    onPayAgain = { recipient ->
                        viewModel.selectRecipient(recipient)
                        navController.navigate(PaymentAmountRoute())
                    },
                    onOpenReceipt = { tx ->
                        viewModel.openReceipt(tx)
                        navController.navigate(ReceiptRoute(autoClose = false))
                    },
                    onViewAllHistory = {
                        navController.navigate(HistoryRoute) {
                            popUpTo(HomeRoute) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                )
            }

            composable<InsightsRoute> {
                InsightsScreen(
                    accountsState = accountsState,
                    transactionsState = transactionsState,
                    onOpenScanner = { navController.navigate(ScannerRoute) },
                    onOpenReceipt = { tx ->
                        viewModel.openReceipt(tx)
                        navController.navigate(ReceiptRoute(autoClose = false))
                    },
                    modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                )
            }

            composable<HistoryRoute> {
                HistoryScreen(
                    transactionsState = transactionsState,
                    onOpenReceipt = { tx ->
                        viewModel.openReceipt(tx)
                        navController.navigate(ReceiptRoute(autoClose = false))
                    },
                    onBack = { navController.popBackStack() },
                    modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                )
            }

            composable<HelpCenterRoute> {
                HelpCenterScreen(
                    supportTickets = supportTickets,
                    onBack = { navController.popBackStack() },
                    onSubmitTicket = { topic, message ->
                        onSubmitSupportTicket(topic, message)
                        scope.launch {
                            snackbarHostState.showSnackbar("Support note saved locally")
                        }
                    }
                )
            }

            composable<ScannerRoute> {
                QrScannerScreen(
                    onBack = { navController.popBackStack() },
                    onOpenMyQr = {
                        primaryAccount?.let { myQrAccount = it }
                    },
                    onRecipientScanned = { recipient ->
                        viewModel.selectRecipient(recipient)
                        navController.navigate(PaymentAmountRoute()) {
                            popUpTo(ScannerRoute) { inclusive = true }
                        }
                    }
                )
            }

            composable<PaymentAmountRoute> { entry ->
                val args = entry.toRoute<PaymentAmountRoute>()
                val recipient = selectedRecipient
                if (recipient == null) {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                } else {
                    PaymentAmountScreen(
                        recipient = recipient,
                        accounts = accounts,
                        initialSourceAccountId = args.sourceAccountId,
                        onBack = { navController.popBackStack() },
                        onProceedToPin = { sourceAccount, amountPaise, note ->
                            viewModel.startPaymentPinFlow(
                                recipient = recipient,
                                sourceAccount = sourceAccount,
                                amountPaise = amountPaise,
                                note = note
                            )
                            navController.navigate(UpiPinRoute)
                        }
                    )
                }
            }

            composable<UpiPinRoute> {
                val mode = pinActionMode
                if (mode == null) {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                } else {
                    UpiPinScreen(
                        mode = mode,
                        isProcessing = isProcessingPayment,
                        errorMessage = pinError,
                        onClearError = { viewModel.clearPinError() },
                        onBack = { navController.popBackStack() },
                        onCancelProcessing = { viewModel.cancelProcessingPayment() },
                        onSubmitPin = { enteredPin ->
                            viewModel.verifyPinAndExecute(
                                enteredPin = enteredPin,
                                onBalanceVerified = { acct ->
                                    navController.popBackStack()
                                    scope.launch {
                                        snackbarHostState.showSnackbar(
                                            "${acct.bankName} Balance: ${IndianFormatters.formatInr(acct.balancePaise)}"
                                        )
                                    }
                                },
                                onPaymentSuccess = { _, wasAutoRefilled ->
                                    if (wasAutoRefilled) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Account refilled to ₹1,00,000.00")
                                        }
                                    }
                                    navController.navigate(ReceiptRoute(autoClose = true)) {
                                        popUpTo(HomeRoute) { inclusive = false }
                                    }
                                }
                            )
                        }
                    )
                }
            }

            composable<ReceiptRoute> { entry ->
                val args = entry.toRoute<ReceiptRoute>()
                val tx = activeReceipt
                if (tx == null) {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                } else {
                    ReceiptScreen(
                        transaction = tx,
                        senderUpiId = primaryAccount?.upiId.orEmpty(),
                        accounts = accounts,
                        autoClose = args.autoClose,
                        onPayAgain = { recipient ->
                            viewModel.selectRecipient(recipient)
                            navController.navigate(PaymentAmountRoute()) {
                                popUpTo(HomeRoute) { inclusive = false }
                            }
                        },
                        onDone = {
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showProfileSheet) {
        ProfileSettingsSheet(
            session = session,
            primaryAccount = primaryAccount,
            themeMode = themeMode,
            soundMuted = soundMuted,
            isRefilling = isRefilling,
            onToggleSoundMuted = onToggleSoundMuted,
            onChangeThemeMode = onChangeThemeMode,
            onChangeUpiPin = { newPin, cb ->
                viewModel.updateUpiPin(newPin) { res ->
                    cb(res)
                    if (res.isSuccess) {
                        scope.launch { snackbarHostState.showSnackbar("UPI PIN updated") }
                    }
                }
            },
            onRefillAccount = { acct ->
                viewModel.refillAccount(acct) { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                }
            },
            onOpenSupport = {
                navController.navigate(HelpCenterRoute) {
                    launchSingleTop = true
                }
            },
            onSignOut = onSignOut,
            onDismiss = { showProfileSheet = false }
        )
    }

    if (showNotificationsSheet) {
        NotificationsSheet(
            transactions = transactions,
            onDismiss = { showNotificationsSheet = false },
            onOpenReceipt = { tx ->
                viewModel.openReceipt(tx)
                navController.navigate(ReceiptRoute(autoClose = false))
            }
        )
    }

    myQrAccount?.let { acct ->
        MyUpiQrSheet(
            account = acct,
            isSimulatingIncoming = isSimulatingIncoming,
            onSimulateIncoming = { targetAcct, amountPaise ->
                viewModel.simulateIncomingPayment(
                    targetAccount = targetAcct,
                    amountPaise = amountPaise,
                    onCreditSuccess = {
                        myQrAccount = null
                        navController.navigate(ReceiptRoute(autoClose = true)) {
                            popUpTo(HomeRoute) { inclusive = false }
                        }
                    },
                    onError = { errMsg ->
                        scope.launch { snackbarHostState.showSnackbar(errMsg) }
                    }
                )
            },
            onDismiss = { myQrAccount = null }
        )
    }

    if (showPayContactsSheet) {
        PayContactsSheet(
            savedContacts = savedContacts,
            onSaveContact = { id, label, upiId ->
                onSaveContact(id, label, upiId)
                scope.launch { snackbarHostState.showSnackbar("Saved $label locally") }
            },
            onDeleteContact = { id ->
                onDeleteContact(id)
                scope.launch { snackbarHostState.showSnackbar("Removed saved contact") }
            },
            onRecipientSelected = { recipient ->
                viewModel.selectRecipient(recipient)
                navController.navigate(PaymentAmountRoute())
            },
            onDismiss = { showPayContactsSheet = false }
        )
    }

    if (showBankTransferSheet) {
        BankTransferSheet(
            onRecipientSelected = { recipient ->
                viewModel.selectRecipient(recipient)
                navController.navigate(PaymentAmountRoute())
            },
            onDismiss = { showBankTransferSheet = false }
        )
    }

    if (showSelfTransferSheet) {
        SelfTransferSheet(
            accounts = accounts,
            onSelectSelfTransferTarget = { source, target ->
                val recipient = UpiRecipient(
                    displayName = "Self (${target.bankName})",
                    bankingName = target.holderName.uppercase(),
                    upiId = target.upiId,
                    bankName = "${target.bankName} ${target.maskedAccount}",
                    txType = TxType.SELF_TRANSFER,
                    targetAccountId = target.id
                )
                viewModel.selectRecipient(recipient)
                navController.navigate(PaymentAmountRoute(sourceAccountId = source.id))
            },
            onDismiss = { showSelfTransferSheet = false }
        )
    }
}
