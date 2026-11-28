package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.network.IndianMarketService
import com.example.data.repository.TradingRepository
import com.example.ui.TradingViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutUser
import com.example.ui.components.TradeBottomSheet
import com.example.ui.screens.LearnScreen
import com.example.ui.screens.MarketScreen
import com.example.ui.screens.PortfolioScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.BasicTraderTheme
import com.example.ui.theme.EmeraldPrimary
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            BasicTraderTheme {
                var showSplash by rememberSaveable { mutableStateOf(true) }
                if (showSplash) {
                    SplashScreen(onFinished = { showSplash = false })
                } else {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            val viewModel: TradingViewModel = viewModel(
                key = user.uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        val repository = TradingRepository(
                            db = db,
                            marketService = IndianMarketService()
                        )
                        TradingViewModel(repository = repository, currentUserId = user.uid)
                    }
                }
            )
            BasicTraderAppShell(viewModel = viewModel)
        }
    }
}

private enum class TraderTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    MARKET(R.string.nav_market, Icons.Filled.ShowChart, Icons.Outlined.ShowChart, "tab_market"),
    PORTFOLIO(R.string.nav_portfolio, Icons.Filled.PieChart, Icons.Outlined.PieChart, "tab_portfolio"),
    LEARN(R.string.nav_learn, Icons.Filled.School, Icons.Outlined.School, "tab_learn")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BasicTraderAppShell(viewModel: TradingViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedStockSymbol by viewModel.selectedTradeStockSymbol.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(state.syncError) {
        state.syncError?.let { snackbarHostState.showSnackbar(it) }
    }

    if (selectedTabIndex != 0) {
        BackHandler {
            selectedTabIndex = 0
        }
    }

    val currentTab = TraderTab.entries[selectedTabIndex]

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = EmeraldPrimary,
                        titleContentColor = Color.White,
                        actionIconContentColor = Color.White
                    ),
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = stringResource(R.string.launched_by),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFCCFBF1)
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showResetDialog = true },
                            modifier = Modifier.testTag("reset_wallet_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Reset $10,000 paper wallet"
                            )
                        }
                        IconButton(
                            onClick = { showSignOutDialog = true },
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Sign out"
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        TraderTab.entries.forEachIndexed { idx, tab ->
                            val selected = idx == selectedTabIndex
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTabIndex = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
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
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        TraderTab.entries.forEachIndexed { idx, tab ->
                            val selected = idx == selectedTabIndex
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTabIndex = idx },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        TraderTab.MARKET -> MarketScreen(
                            state = state,
                            onSearchChanged = viewModel::onSearchQueryChanged,
                            onSectorSelected = viewModel::onSectorSelected,
                            onSortSelected = viewModel::onSortSelected,
                            onToggle24x7 = viewModel::toggle24x7Market,
                            onToggleHighRisk = viewModel::toggleRiskMode,
                            onRefreshLive = viewModel::refreshLiveMarket,
                            onStockClick = { stock -> viewModel.openTradeSheet(stock.symbol) }
                        )

                        TraderTab.PORTFOLIO -> PortfolioScreen(
                            state = state,
                            onManageHolding = viewModel::openTradeSheet,
                            onCloseHolding = { sym -> viewModel.sellStock(sym, 0.0, sellAll = true) },
                            onGoToMarket = { selectedTabIndex = 0 }
                        )

                        TraderTab.LEARN -> LearnScreen(
                            state = state,
                            onMarkLessonCompleted = viewModel::markLessonCompleted,
                            onClaimQuizReward = viewModel::claimQuizReward
                        )
                    }
                }
            }
        }
    }

    val activeStock = state.allStocks.firstOrNull { it.symbol == selectedStockSymbol }
    if (activeStock != null) {
        val activeHolding = state.holdings.firstOrNull { it.symbol == activeStock.symbol }
        TradeBottomSheet(
            stock = activeStock,
            holding = activeHolding,
            cashBalanceUsd = state.cashBalanceUsd,
            isMarketOpenNow = state.isMarketOpenNow,
            onDismiss = viewModel::closeTradeSheet,
            onBuy = { margin, leverage, sl, tp ->
                viewModel.buyStock(activeStock.symbol, margin, leverage, sl, tp)
            },
            onSell = { amt, sellAll ->
                viewModel.sellStock(activeStock.symbol, amt, sellAll)
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text("Reset Paper Wallet?") },
            text = {
                Text("This resets your fake money balance back to $10,000.00 and closes all open positions and trade history.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        viewModel.resetWallet()
                    },
                    modifier = Modifier.testTag("confirm_reset_wallet_button")
                ) {
                    Text("Reset to $10,000")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Sign Out?") },
            text = {
                Text("Your $10,000 paper portfolio and trade history stay safely saved in your Google account.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        signOutUser(credentialManager, scope)
                    },
                    modifier = Modifier.testTag("confirm_sign_out_button")
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
