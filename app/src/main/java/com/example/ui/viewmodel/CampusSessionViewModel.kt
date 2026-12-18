package com.example.ui.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.CampusBuyRepository
import com.example.data.firebase.MediaStorageRepository
import com.example.data.model.AccountType
import com.example.data.model.ChatThread
import com.example.data.model.Order
import com.example.data.model.OrderStatus
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.data.model.ProductCondition
import com.example.data.model.UiState
import com.example.data.model.UserPrivateInfo
import com.example.data.model.UserProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

data class UploadProgressState(
    val isUploading: Boolean = false,
    val progress: Float = 0f,
    val statusText: String = ""
)

class CampusSessionViewModel(
    private val repository: CampusBuyRepository,
    private val mediaRepository: MediaStorageRepository,
    val currentUserId: String
) : ViewModel() {

    private companion object {
        const val TAG = "CampusSessionVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }

    private fun <T> Flow<T>.toUiStateFlow(label: String): StateFlow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $label"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val profileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId).toUiStateFlow("profile")

    val privateInfoState: StateFlow<UiState<UserPrivateInfo?>> =
        repository.observePrivateInfo(currentUserId).toUiStateFlow("verification info")

    val marketplaceProductsState: StateFlow<UiState<List<Product>>> =
        repository.observeMarketplaceProducts().toUiStateFlow("marketplace listings")

    val myProductsState: StateFlow<UiState<List<Product>>> =
        repository.observeMyProducts(currentUserId).toUiStateFlow("your listings")

    val merchantsState: StateFlow<UiState<List<UserProfile>>> =
        repository.observeMerchants().toUiStateFlow("campus merchants")

    val myOrdersState: StateFlow<UiState<List<Order>>> =
        repository.observeMyOrders(currentUserId).toUiStateFlow("orders")

    val myChatsState: StateFlow<UiState<List<ChatThread>>> =
        repository.observeMyChats(currentUserId).toUiStateFlow("chats")

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedCategory = MutableStateFlow<ProductCategory?>(null)
    val selectedCategory: StateFlow<ProductCategory?> = _selectedCategory.asStateFlow()

    private val _inStockOnly = MutableStateFlow(false)
    val inStockOnly: StateFlow<Boolean> = _inStockOnly.asStateFlow()

    private val _selectedSellerFilter = MutableStateFlow<String?>(null)
    val selectedSellerFilter: StateFlow<String?> = _selectedSellerFilter.asStateFlow()

    private val _uploadState = MutableStateFlow(UploadProgressState())
    val uploadState: StateFlow<UploadProgressState> = _uploadState.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val filteredProductsState: StateFlow<UiState<List<Product>>> = combine(
        marketplaceProductsState,
        _searchQuery,
        _selectedCategory,
        _inStockOnly,
        _selectedSellerFilter
    ) { state, query, category, onlyAvailable, sellerIdFilter ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> state
            is UiState.Success -> {
                val q = query.trim().lowercase()
                val filtered = state.data.filter { product ->
                    val matchesQuery = q.isEmpty() ||
                        product.title.lowercase().contains(q) ||
                        product.description.lowercase().contains(q) ||
                        product.sellerDisplayLabel.lowercase().contains(q) ||
                        product.campusName.lowercase().contains(q)
                    val matchesCategory = category == null || product.resolvedCategory == category
                    val matchesStock = !onlyAvailable || product.isAvailable
                    val matchesSeller = sellerIdFilter == null || product.sellerId == sellerIdFilter
                    matchesQuery && matchesCategory && matchesStock && matchesSeller
                }
                UiState.Success(filtered)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectCategory(category: ProductCategory?) {
        _selectedCategory.value = category
    }

    fun toggleInStockOnly() {
        _inStockOnly.value = !_inStockOnly.value
    }

    fun selectSellerFilter(sellerId: String?) {
        _selectedSellerFilter.value = if (_selectedSellerFilter.value == sellerId) null else sellerId
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun saveAccountProfile(
        displayName: String,
        accountType: AccountType,
        storeName: String,
        campusName: String,
        universityEmail: String,
        bio: String,
        pickupSpot: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveAccountAndVerifyUniversityEmail(
                displayName = displayName,
                accountType = accountType,
                storeName = storeName,
                campusName = campusName,
                universityEmail = universityEmail,
                bio = bio,
                pickupSpot = pickupSpot
            )
            _isBusy.value = false
            result.fold(
                onSuccess = {
                    _actionMessage.value = if (accountType == AccountType.MERCHANT) {
                        "Merchant storefront & campus profile saved!"
                    } else {
                        "Campus profile saved!"
                    }
                    onSuccess()
                },
                onFailure = { e ->
                    _actionMessage.value = e.localizedMessage ?: "Failed to save profile"
                }
            )
        }
    }

    fun createProductListing(
        sellerProfile: UserProfile,
        title: String,
        description: String,
        priceInput: String,
        category: ProductCategory,
        condition: ProductCondition,
        stockCount: Long,
        pickupLocation: String,
        imageUris: List<Uri>,
        videoUri: Uri?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val parsedPrice = priceInput.trim().toDoubleOrNull()
            if (parsedPrice == null || parsedPrice < 0.0) {
                _actionMessage.value = "Enter a valid price (e.g., 24.50)"
                return@launch
            }
            val priceCents = (parsedPrice * 100.0).roundToLong()

            _isBusy.value = true
            val totalFiles = imageUris.size + (if (videoUri != null) 1 else 0)
            val uploadedImages = mutableListOf<String>()
            var uploadedVideo: String? = null

            if (totalFiles > 0) {
                _uploadState.value = UploadProgressState(
                    isUploading = true,
                    progress = 0.05f,
                    statusText = "Preparing media upload..."
                )
            }

            try {
                for ((idx, uri) in imageUris.withIndex()) {
                    _uploadState.value = UploadProgressState(
                        isUploading = true,
                        progress = (idx.toFloat() / totalFiles.toFloat()).coerceIn(0.05f, 0.95f),
                        statusText = "Uploading photo ${idx + 1} of ${imageUris.size}..."
                    )
                    val uploadRes = mediaRepository.uploadProductImage(uri) { fileProg ->
                        val overall = (idx + fileProg) / totalFiles.toFloat()
                        _uploadState.value = UploadProgressState(
                            isUploading = true,
                            progress = overall,
                            statusText = "Uploading photo ${idx + 1} of ${imageUris.size}..."
                        )
                    }
                    uploadRes.fold(
                        onSuccess = { url -> uploadedImages.add(url) },
                        onFailure = { err ->
                            _uploadState.value = UploadProgressState()
                            _isBusy.value = false
                            _actionMessage.value = err.localizedMessage ?: "Failed to upload photo"
                            return@launch
                        }
                    )
                }

                if (videoUri != null) {
                    _uploadState.value = UploadProgressState(
                        isUploading = true,
                        progress = (imageUris.size.toFloat() / totalFiles.toFloat()).coerceIn(0.1f, 0.95f),
                        statusText = "Uploading product video..."
                    )
                    val videoRes = mediaRepository.uploadProductVideo(videoUri) { fileProg ->
                        val overall = (imageUris.size + fileProg) / totalFiles.toFloat()
                        _uploadState.value = UploadProgressState(
                            isUploading = true,
                            progress = overall,
                            statusText = "Uploading product video..."
                        )
                    }
                    videoRes.fold(
                        onSuccess = { url -> uploadedVideo = url },
                        onFailure = { err ->
                            _uploadState.value = UploadProgressState()
                            _isBusy.value = false
                            _actionMessage.value = err.localizedMessage ?: "Failed to upload video"
                            return@launch
                        }
                    )
                }

                _uploadState.value = UploadProgressState(
                    isUploading = true,
                    progress = 0.98f,
                    statusText = "Publishing listing to CampusBuy..."
                )

                val result = repository.createProduct(
                    sellerProfile = sellerProfile,
                    title = title,
                    description = description,
                    priceCents = priceCents,
                    category = category,
                    condition = condition,
                    stockCount = stockCount,
                    pickupLocation = pickupLocation,
                    imageUrls = uploadedImages,
                    videoUrl = uploadedVideo
                )

                _uploadState.value = UploadProgressState()
                _isBusy.value = false
                result.fold(
                    onSuccess = {
                        _actionMessage.value = "Listing published to CampusBuy!"
                        onSuccess()
                    },
                    onFailure = { err ->
                        _actionMessage.value = err.localizedMessage ?: "Failed to publish listing"
                    }
                )
            } catch (e: CancellationException) {
                _uploadState.value = UploadProgressState()
                _isBusy.value = false
                throw e
            }
        }
    }

    fun toggleOutOfStock(product: Product) {
        viewModelScope.launch {
            val markOut = !product.outOfStock
            val newStock = if (!markOut && product.stockCount == 0L) 1L else product.stockCount
            val res = repository.updateProductStock(
                productId = product.id,
                newStockCount = newStock,
                markOutOfStock = markOut
            )
            res.fold(
                onSuccess = {
                    _actionMessage.value = if (markOut || newStock == 0L) {
                        "${product.title} marked Out of Stock"
                    } else {
                        "${product.title} is back In Stock"
                    }
                },
                onFailure = { e ->
                    _actionMessage.value = e.localizedMessage ?: "Could not update stock"
                }
            )
        }
    }

    fun adjustStock(product: Product, delta: Long) {
        viewModelScope.launch {
            val nextStock = (product.stockCount + delta).coerceIn(0L, 10_000L)
            val res = repository.updateProductStock(
                productId = product.id,
                newStockCount = nextStock,
                markOutOfStock = nextStock == 0L
            )
            res.onFailure { e ->
                _actionMessage.value = e.localizedMessage ?: "Could not adjust stock"
            }
        }
    }

    fun deleteProduct(productId: String) {
        viewModelScope.launch {
            repository.deleteProduct(productId).fold(
                onSuccess = { _actionMessage.value = "Listing removed" },
                onFailure = { e -> _actionMessage.value = e.localizedMessage ?: "Could not remove listing" }
            )
        }
    }

    fun placeOrder(product: Product, buyerProfile: UserProfile) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.placeCampusOrder(product, buyerProfile)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _actionMessage.value = "Order placed! Coordinate meetup in Chats or Orders."
                },
                onFailure = { e ->
                    _actionMessage.value = e.localizedMessage ?: "Could not place order"
                }
            )
        }
    }

    fun updateOrderStatus(orderId: String, status: OrderStatus) {
        viewModelScope.launch {
            repository.updateOrderStatus(orderId, status).fold(
                onSuccess = { _actionMessage.value = "Order updated to ${status.label}" },
                onFailure = { e -> _actionMessage.value = e.localizedMessage ?: "Could not update order" }
            )
        }
    }

    fun openChatWithSeller(
        product: Product,
        buyerProfile: UserProfile,
        onChatCreated: (String) -> Unit
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.getOrCreateChatThread(product, buyerProfile)
            _isBusy.value = false
            res.fold(
                onSuccess = { chatId -> onChatCreated(chatId) },
                onFailure = { e ->
                    _actionMessage.value = e.localizedMessage ?: "Could not open chat"
                }
            )
        }
    }
}
