package com.minishop.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.minishop.app.data.CatalogData
import com.minishop.app.data.ProductScanRepository
import com.minishop.app.data.ShopRepository
import com.minishop.app.data.Translations
import com.minishop.app.firebase.authStateFlow
import com.minishop.app.firebase.configureAppCheck
import com.minishop.app.firebase.isVerifiedBootstrappedAdmin
import com.minishop.app.firebase.signOutUser
import com.minishop.app.model.AppCurrency
import com.minishop.app.model.AppLanguage
import com.minishop.app.model.Product
import com.minishop.app.model.UiState
import com.minishop.app.ui.components.MainNavTab
import com.minishop.app.ui.components.MiniShopBottomBar
import com.minishop.app.ui.screens.*
import com.minishop.app.ui.theme.MiniShopTheme
import com.minishop.app.viewmodel.ShopViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // App Check MUST be configured first before setContent, ViewModels, or any Firebase call
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        setContent {
            MiniShopTheme {
                MiniShopRootApp()
            }
        }
    }
}

@Composable
private fun MiniShopRootApp() {
    val context = LocalContext.current
    val credentialManager = remember { CredentialManager.create(context) }
    val currentUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    var preAuthLanguage by remember { mutableStateOf(AppLanguage.LO) }

    val signedInUser = currentUser
    if (signedInUser == null) {
        AuthScreen(
            credentialManager = credentialManager,
            language = preAuthLanguage,
            onLanguageChange = { preAuthLanguage = it }
        )
    } else {
        key(signedInUser.uid) {
            AuthenticatedShopShell(
                user = signedInUser,
                credentialManager = credentialManager,
                onSignedOut = {}
            )
        }
    }
}

@Composable
private fun AuthenticatedShopShell(
    user: FirebaseUser,
    credentialManager: CredentialManager,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isAdmin = remember(user.uid, user.email, user.isEmailVerified) {
        user.isVerifiedBootstrappedAdmin()
    }

    val viewModel: ShopViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                ShopViewModel(
                    repository = ShopRepository(context.applicationContext),
                    scanRepository = ProductScanRepository(),
                    currentUserId = user.uid,
                    userDisplayName = user.displayName.orEmpty(),
                    userPhotoUrl = user.photoUrl?.toString(),
                    isAdmin = isAdmin
                )
            }
        }
    )

    val profile by viewModel.profileState.collectAsStateWithLifecycle()
    val workspace by viewModel.workspaceState.collectAsStateWithLifecycle()
    val ordersState by viewModel.ordersState.collectAsStateWithLifecycle()
    val products by viewModel.filteredProducts.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val selectedCollection by viewModel.selectedCollection.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val currency by viewModel.currency.collectAsStateWithLifecycle()
    val selectedCartKeys by viewModel.selectedCartKeys.collectAsStateWithLifecycle()
    val bankSettings by viewModel.bankSettings.collectAsStateWithLifecycle()
    val scanState by viewModel.scanState.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val strings = remember(workspace.language) { Translations.get(workspace.language) }
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableStateOf(MainNavTab.HOME) }
    var selectedProduct by remember { mutableStateOf<Product?>(null) }
    var showAiScanSheet by remember { mutableStateOf(false) }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Back button returns to Home from secondary tabs
    BackHandler(enabled = currentTab != MainNavTab.HOME) {
        currentTab = MainNavTab.HOME
    }

    val pendingOrderCount = remember(ordersState) {
        (ordersState as? UiState.Success)?.data?.count { it.fulfillmentStage == "pending_payment" } ?: 0
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            MiniShopBottomBar(
                currentTab = currentTab,
                cartItemCount = workspace.cart.sumOf { it.quantity },
                pendingOrderCount = pendingOrderCount,
                isAdmin = isAdmin,
                strings = strings,
                onSelectTab = { currentTab = it }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                MainNavTab.HOME -> {
                    HomeScreen(
                        products = products,
                        selectedCategory = selectedCategory,
                        selectedCollection = selectedCollection,
                        searchQuery = searchQuery,
                        language = workspace.language,
                        currency = currency,
                        welcomeCouponClaimed = workspace.welcomeCouponClaimed,
                        strings = strings,
                        onSearchChange = viewModel::updateSearchQuery,
                        onCategorySelect = viewModel::selectCategory,
                        onCollectionSelect = viewModel::selectCollection,
                        onCurrencyCycle = {
                            val entries = AppCurrency.entries
                            val next = entries[(entries.indexOf(currency) + 1) % entries.size]
                            viewModel.setCurrency(next)
                        },
                        onOpenAiScan = {
                            viewModel.resetScanState()
                            showAiScanSheet = true
                        },
                        onClaimCoupon = viewModel::claimWelcomeCoupon,
                        onProductClick = { selectedProduct = it },
                        onQuickAdd = { prod ->
                            val variant = prod.variants.firstOrNull() ?: CatalogData.COLOR_SKY
                            val size = prod.sizes.firstOrNull()
                            viewModel.addToCart(prod, variant, size, 1)
                        }
                    )
                }

                MainNavTab.CART -> {
                    CartCheckoutScreen(
                        cart = workspace.cart,
                        selectedKeys = selectedCartKeys,
                        welcomeCouponClaimed = workspace.welcomeCouponClaimed,
                        ordersState = ordersState,
                        addresses = profile.addresses,
                        bankSettings = bankSettings,
                        language = workspace.language,
                        currency = currency,
                        strings = strings,
                        onToggleSelect = viewModel::toggleCartSelection,
                        onUpdateQty = viewModel::updateCartQuantity,
                        onRemoveItem = viewModel::removeCartItem,
                        onAddAddress = viewModel::addAddress,
                        onPlaceOrder = { items, addr, bank, slip, slipNote, note, onDone ->
                            viewModel.placeOrder(items, addr, bank, slip, slipNote, note) {
                                onDone()
                            }
                        },
                        onAttachSlipToOrder = viewModel::attachOrderSlip,
                        onConfirmDelivery = viewModel::confirmDelivery,
                        onSubmitReview = viewModel::submitReview,
                        onCancelPendingOrder = viewModel::cancelPendingOrder
                    )
                }

                MainNavTab.PROFILE -> {
                    ProfileScreen(
                        profile = profile,
                        userEmail = user.email,
                        isAdmin = isAdmin,
                        language = workspace.language,
                        currency = currency,
                        notifications = workspace.notifications,
                        strings = strings,
                        onSaveProfile = viewModel::saveProfileDetails,
                        onAddAddress = viewModel::addAddress,
                        onRemoveAddress = viewModel::removeAddress,
                        onSaveBank = viewModel::saveLinkedBank,
                        onLanguageChange = viewModel::setLanguage,
                        onCurrencyChange = viewModel::setCurrency,
                        onSignOut = {
                            signOutUser(credentialManager, scope, onSignedOut)
                        }
                    )
                }

                MainNavTab.ADMIN -> {
                    if (isAdmin) {
                        AdminScreen(
                            ordersState = ordersState,
                            bankSettings = bankSettings,
                            currency = currency,
                            strings = strings,
                            onApproveOrder = viewModel::adminApproveOrder,
                            onRejectOrder = viewModel::adminRejectOrder,
                            onAdvanceOrder = viewModel::adminAdvanceOrder,
                            onSaveBankSettings = viewModel::adminSaveBankSettings
                        )
                    } else {
                        currentTab = MainNavTab.HOME
                    }
                }
            }
        }
    }

    if (selectedProduct != null) {
        ProductDetailSheet(
            product = selectedProduct!!,
            language = workspace.language,
            currency = currency,
            strings = strings,
            onDismiss = { selectedProduct = null },
            onAddToCart = { variant, size, qty ->
                viewModel.addToCart(selectedProduct!!, variant, size, qty)
            },
            onBuyNow = { variant, size, qty ->
                viewModel.addToCart(selectedProduct!!, variant, size, qty)
                currentTab = MainNavTab.CART
            }
        )
    }

    if (showAiScanSheet) {
        ProductScanSheet(
            scanState = scanState,
            language = workspace.language,
            currency = currency,
            strings = strings,
            onScanBitmap = viewModel::scanProductImage,
            onSelectProduct = { selectedProduct = it },
            onDismiss = { showAiScanSheet = false }
        )
    }
}
