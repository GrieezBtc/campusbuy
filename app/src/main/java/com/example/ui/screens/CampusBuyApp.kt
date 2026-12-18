package com.example.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sell
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.data.firebase.CampusBuyRepository
import com.example.data.firebase.MediaStorageRepository
import com.example.data.model.UiState
import com.example.ui.viewmodel.CampusSessionViewModel
import com.example.ui.viewmodel.ChatRoomViewModel
import com.example.ui.viewmodel.ProductDetailViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private object CampusRoutes {
    const val BROWSE = "browse"
    const val SELL = "sell"
    const val CHATS = "chats"
    const val ACCOUNT = "account"
    const val ONBOARDING = "onboarding"
    const val CREATE_LISTING = "create_listing"
    const val PRODUCT_DETAIL = "product/{productId}"
    const val CHAT_ROOM = "chat/{chatId}"

    fun productDetail(productId: String) = "product/$productId"
    fun chatRoom(chatId: String) = "chat/$chatId"
}

private enum class BottomNavTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    BROWSE(
        route = CampusRoutes.BROWSE,
        labelRes = R.string.tab_browse,
        selectedIcon = Icons.Filled.Storefront,
        unselectedIcon = Icons.Outlined.Storefront,
        tag = "nav_tab_browse"
    ),
    SELL(
        route = CampusRoutes.SELL,
        labelRes = R.string.tab_sell,
        selectedIcon = Icons.Filled.Sell,
        unselectedIcon = Icons.Outlined.Sell,
        tag = "nav_tab_sell"
    ),
    CHATS(
        route = CampusRoutes.CHATS,
        labelRes = R.string.tab_chats,
        selectedIcon = Icons.Filled.ChatBubble,
        unselectedIcon = Icons.Outlined.ChatBubbleOutline,
        tag = "nav_tab_chats"
    ),
    ACCOUNT(
        route = CampusRoutes.ACCOUNT,
        labelRes = R.string.tab_account,
        selectedIcon = Icons.Filled.Person,
        unselectedIcon = Icons.Outlined.Person,
        tag = "nav_tab_account"
    )
}

@Composable
fun CampusBuyApp(auth: FirebaseAuth = Firebase.auth) {
    var currentUser by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            currentUser = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = auth.currentUser }
        )
    } else {
        val uid = user.uid
        key(uid) {
            AuthenticatedCampusShell(currentUserId = uid)
        }
    }
}

@Composable
private fun AuthenticatedCampusShell(currentUserId: String) {
    val sessionViewModel: CampusSessionViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                CampusSessionViewModel(
                    repository = CampusBuyRepository(db),
                    mediaRepository = MediaStorageRepository(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val profileState by sessionViewModel.profileState.collectAsStateWithLifecycle()
    val privateInfoState by sessionViewModel.privateInfoState.collectAsStateWithLifecycle()
    val filteredProductsState by sessionViewModel.filteredProductsState.collectAsStateWithLifecycle()
    val myProductsState by sessionViewModel.myProductsState.collectAsStateWithLifecycle()
    val merchantsState by sessionViewModel.merchantsState.collectAsStateWithLifecycle()
    val myOrdersState by sessionViewModel.myOrdersState.collectAsStateWithLifecycle()
    val myChatsState by sessionViewModel.myChatsState.collectAsStateWithLifecycle()
    val searchQuery by sessionViewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedCategory by sessionViewModel.selectedCategory.collectAsStateWithLifecycle()
    val inStockOnly by sessionViewModel.inStockOnly.collectAsStateWithLifecycle()
    val selectedSellerFilter by sessionViewModel.selectedSellerFilter.collectAsStateWithLifecycle()
    val uploadState by sessionViewModel.uploadState.collectAsStateWithLifecycle()
    val isBusy by sessionViewModel.isBusy.collectAsStateWithLifecycle()
    val actionMessage by sessionViewModel.actionMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            sessionViewModel.clearActionMessage()
        }
    }

    when (val pState = profileState) {
        is UiState.Loading -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                CircularProgressIndicator()
            }
        }
        is UiState.Error -> {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().padding(24.dp)
            ) {
                Text(
                    text = pState.message,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        is UiState.Success -> {
            val userProfile = pState.data
            val privateInfo = (privateInfoState as? UiState.Success)?.data
            if (userProfile == null) {
                // Force initial Student/Merchant & University Email onboarding
                AccountOnboardingScreen(
                    existingProfile = null,
                    existingPrivateInfo = privateInfo,
                    isBusy = isBusy,
                    isEditingExisting = false,
                    onBack = null,
                    onSaveAccount = { name, type, store, campus, uniEmail, bio, pickup ->
                        sessionViewModel.saveAccountProfile(
                            displayName = name,
                            accountType = type,
                            storeName = store,
                            campusName = campus,
                            universityEmail = uniEmail,
                            bio = bio,
                            pickupSpot = pickup
                        )
                    }
                )
            } else {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route
                val showTopLevelNav = currentRoute in BottomNavTab.entries.map { it.route }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useNavRail = maxWidth >= 600.dp

                    Scaffold(
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                        contentWindowInsets = WindowInsets.safeDrawing,
                        bottomBar = {
                            if (showTopLevelNav && !useNavRail) {
                                NavigationBar {
                                    BottomNavTab.entries.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                if (!selected) {
                                                    navController.navigate(tab.route) {
                                                        popUpTo(CampusRoutes.BROWSE) { saveState = true }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                }
                                            },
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
                            if (showTopLevelNav && useNavRail) {
                                NavigationRail {
                                    BottomNavTab.entries.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = {
                                                if (!selected) {
                                                    navController.navigate(tab.route) {
                                                        popUpTo(CampusRoutes.BROWSE) { saveState = true }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                }
                                            },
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

                            NavHost(
                                navController = navController,
                                startDestination = CampusRoutes.BROWSE,
                                modifier = Modifier.weight(1f)
                            ) {
                                composable(CampusRoutes.BROWSE) {
                                    MarketplaceScreen(
                                        userProfile = userProfile,
                                        productsState = filteredProductsState,
                                        merchantsState = merchantsState,
                                        searchQuery = searchQuery,
                                        selectedCategory = selectedCategory,
                                        inStockOnly = inStockOnly,
                                        selectedSellerId = selectedSellerFilter,
                                        onSearchChange = sessionViewModel::updateSearchQuery,
                                        onCategorySelected = sessionViewModel::selectCategory,
                                        onToggleInStockOnly = sessionViewModel::toggleInStockOnly,
                                        onMerchantClicked = sessionViewModel::selectSellerFilter,
                                        onProductClick = { product ->
                                            navController.navigate(CampusRoutes.productDetail(product.id))
                                        },
                                        onCreateListingClick = {
                                            navController.navigate(CampusRoutes.CREATE_LISTING)
                                        }
                                    )
                                }

                                composable(CampusRoutes.SELL) {
                                    SellDashboardScreen(
                                        userProfile = userProfile,
                                        myProductsState = myProductsState,
                                        myOrdersState = myOrdersState,
                                        currentUserId = currentUserId,
                                        onCreateListingClick = {
                                            navController.navigate(CampusRoutes.CREATE_LISTING)
                                        },
                                        onUpgradeMerchantClick = {
                                            navController.navigate(CampusRoutes.ONBOARDING)
                                        },
                                        onProductClick = { product ->
                                            navController.navigate(CampusRoutes.productDetail(product.id))
                                        },
                                        onToggleOutOfStock = sessionViewModel::toggleOutOfStock,
                                        onAdjustStock = sessionViewModel::adjustStock,
                                        onDeleteProduct = sessionViewModel::deleteProduct,
                                        onUpdateOrderStatus = sessionViewModel::updateOrderStatus
                                    )
                                }

                                composable(CampusRoutes.CHATS) {
                                    ChatsListScreen(
                                        chatsState = myChatsState,
                                        currentUserId = currentUserId,
                                        onChatClick = { chat ->
                                            navController.navigate(CampusRoutes.chatRoom(chat.id))
                                        },
                                        onBrowseClick = {
                                            navController.navigate(CampusRoutes.BROWSE) {
                                                popUpTo(CampusRoutes.BROWSE) { inclusive = true }
                                            }
                                        }
                                    )
                                }

                                composable(CampusRoutes.ACCOUNT) {
                                    AccountScreen(
                                        userProfile = userProfile,
                                        privateInfo = privateInfo,
                                        myOrdersState = myOrdersState,
                                        currentUserId = currentUserId,
                                        onEditAccountClick = {
                                            navController.navigate(CampusRoutes.ONBOARDING)
                                        },
                                        onUpdateOrderStatus = sessionViewModel::updateOrderStatus
                                    )
                                }

                                composable(CampusRoutes.ONBOARDING) {
                                    AccountOnboardingScreen(
                                        existingProfile = userProfile,
                                        existingPrivateInfo = privateInfo,
                                        isBusy = isBusy,
                                        isEditingExisting = true,
                                        onBack = { navController.popBackStack() },
                                        onSaveAccount = { name, type, store, campus, uniEmail, bio, pickup ->
                                            sessionViewModel.saveAccountProfile(
                                                displayName = name,
                                                accountType = type,
                                                storeName = store,
                                                campusName = campus,
                                                universityEmail = uniEmail,
                                                bio = bio,
                                                pickupSpot = pickup,
                                                onSuccess = { navController.popBackStack() }
                                            )
                                        }
                                    )
                                }

                                composable(CampusRoutes.CREATE_LISTING) {
                                    CreateListingScreen(
                                        sellerProfile = userProfile,
                                        uploadState = uploadState,
                                        isBusy = isBusy,
                                        onBack = { navController.popBackStack() },
                                        onPublish = { title, desc, price, cat, cond, stock, pickup, imgs, vid ->
                                            sessionViewModel.createProductListing(
                                                sellerProfile = userProfile,
                                                title = title,
                                                description = desc,
                                                priceInput = price,
                                                category = cat,
                                                condition = cond,
                                                stockCount = stock,
                                                pickupLocation = pickup,
                                                imageUris = imgs,
                                                videoUri = vid,
                                                onSuccess = { navController.popBackStack() }
                                            )
                                        }
                                    )
                                }

                                composable(
                                    route = CampusRoutes.PRODUCT_DETAIL,
                                    arguments = listOf(navArgument("productId") { type = NavType.StringType })
                                ) { entry ->
                                    val productId = entry.arguments?.getString("productId").orEmpty()
                                    val detailVm: ProductDetailViewModel = viewModel(
                                        key = "${currentUserId}_prod_$productId",
                                        factory = viewModelFactory {
                                            initializer {
                                                val app = checkNotNull(this[APPLICATION_KEY])
                                                val db = FirebaseFirestore.getInstance(
                                                    app.getString(R.string.firestore_database_id)
                                                )
                                                ProductDetailViewModel(
                                                    repository = CampusBuyRepository(db),
                                                    productId = productId
                                                )
                                            }
                                        }
                                    )
                                    ProductDetailScreen(
                                        viewModel = detailVm,
                                        currentUserId = currentUserId,
                                        currentUserProfile = userProfile,
                                        isBusy = isBusy,
                                        onBack = { navController.popBackStack() },
                                        onChatSeller = { product ->
                                            sessionViewModel.openChatWithSeller(
                                                product = product,
                                                buyerProfile = userProfile,
                                                onChatCreated = { chatId ->
                                                    navController.navigate(CampusRoutes.chatRoom(chatId))
                                                }
                                            )
                                        },
                                        onBuyNow = { product ->
                                            sessionViewModel.placeOrder(product, userProfile)
                                        },
                                        onToggleOutOfStock = sessionViewModel::toggleOutOfStock
                                    )
                                }

                                composable(
                                    route = CampusRoutes.CHAT_ROOM,
                                    arguments = listOf(navArgument("chatId") { type = NavType.StringType })
                                ) { entry ->
                                    val chatId = entry.arguments?.getString("chatId").orEmpty()
                                    val chatVm: ChatRoomViewModel = viewModel(
                                        key = "${currentUserId}_chat_$chatId",
                                        factory = viewModelFactory {
                                            initializer {
                                                val app = checkNotNull(this[APPLICATION_KEY])
                                                val db = FirebaseFirestore.getInstance(
                                                    app.getString(R.string.firestore_database_id)
                                                )
                                                ChatRoomViewModel(
                                                    repository = CampusBuyRepository(db),
                                                    chatId = chatId,
                                                    currentUserId = currentUserId
                                                )
                                            }
                                        }
                                    )
                                    ChatRoomScreen(
                                        viewModel = chatVm,
                                        currentUserId = currentUserId,
                                        currentUserName = userProfile.displayName,
                                        onBack = { navController.popBackStack() },
                                        onProductClick = { pid ->
                                            navController.navigate(CampusRoutes.productDetail(pid))
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
