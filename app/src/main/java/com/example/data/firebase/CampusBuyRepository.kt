package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AccountType
import com.example.data.model.CampusFormatters
import com.example.data.model.ChatMessage
import com.example.data.model.ChatThread
import com.example.data.model.Order
import com.example.data.model.OrderStatus
import com.example.data.model.Product
import com.example.data.model.ProductCategory
import com.example.data.model.ProductCondition
import com.example.data.model.UserPrivateInfo
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CampusBuyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing CampusBuy.")

    private fun <T> Flow<T>.logAndRethrowFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        require(userId.isNotBlank())
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logAndRethrowFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observePrivateInfo(userId: String): Flow<UserPrivateInfo?> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$userId/private/info"
        emitAll(
            db.collection("users").document(userId)
                .collection("private").document("info")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserPrivateInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logAndRethrowFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeMerchants(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "users"
        emitAll(
            db.collection("users")
                .whereEqualTo("accountType", AccountType.MERCHANT.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrowFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun saveAccountAndVerifyUniversityEmail(
        displayName: String,
        accountType: AccountType,
        storeName: String,
        campusName: String,
        universityEmail: String,
        bio: String,
        pickupSpot: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            val trimmedName = displayName.trim()
            val trimmedStore = storeName.trim()
            val trimmedCampus = campusName.trim()
            val trimmedUniEmail = universityEmail.trim().lowercase()
            val trimmedBio = bio.trim()
            val trimmedPickup = pickupSpot.trim()

            require(trimmedName.length in 2..60) { "Display name must be 2 to 60 characters." }
            if (accountType == AccountType.MERCHANT) {
                require(trimmedStore.length in 2..60) { "Merchant store name must be 2 to 60 characters." }
            } else {
                require(trimmedStore.length <= 60) { "Store name must be under 60 characters." }
            }
            require(trimmedCampus.length in 2..80) { "Campus name must be 2 to 80 characters." }
            require(trimmedBio.length <= 240) { "Bio must be under 240 characters." }
            require(trimmedPickup.length <= 80) { "Pickup spot must be under 80 characters." }

            val isVerified = trimmedUniEmail.isNotEmpty() && CampusFormatters.isValidUniversityEmail(trimmedUniEmail)
            if (trimmedUniEmail.isNotEmpty()) {
                require(isVerified) {
                    "Enter a valid university email ending in .edu, .ac.*, or .edu.*"
                }
            }

            val domain = if (isVerified) {
                CampusFormatters.extractDomain(trimmedUniEmail)
            } else {
                CampusFormatters.extractDomain(auth.currentUser?.email.orEmpty()).ifBlank { "campus.edu" }
            }
            require(domain.length in 3..60) { "University domain must be 3 to 60 characters." }

            val userRef = db.collection("users").document(activeUid)
            val privateRef = userRef.collection("private").document("info")
            val existingUserSnap = userRef.get().await()
            val existingPrivateSnap = privateRef.get().await()

            val googleEmail = (auth.currentUser?.email ?: "").take(120)
            val batch = db.batch()

            if (!existingPrivateSnap.exists()) {
                val privateCreatePayload = buildMap<String, Any> {
                    put("userId", activeUid)
                    put("googleEmail", googleEmail)
                    put("universityEmail", trimmedUniEmail)
                    if (isVerified) {
                        put("verifiedAt", FieldValue.serverTimestamp())
                    }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(privateRef, privateCreatePayload)
            } else {
                val privateUpdatePayload = buildMap<String, Any> {
                    put("googleEmail", googleEmail)
                    put("universityEmail", trimmedUniEmail)
                    if (isVerified) {
                        put("verifiedAt", FieldValue.serverTimestamp())
                    }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.update(privateRef, privateUpdatePayload)
            }

            val avatarUrl = auth.currentUser?.photoUrl?.toString()?.take(500)
            if (!existingUserSnap.exists()) {
                val userCreatePayload = buildMap<String, Any> {
                    put("userId", activeUid)
                    put("displayName", trimmedName)
                    put("accountType", accountType.name)
                    put("storeName", if (accountType == AccountType.MERCHANT) trimmedStore else "")
                    put("campusName", trimmedCampus)
                    put("universityDomain", domain)
                    put("studentVerified", isVerified)
                    put("bio", trimmedBio)
                    put("pickupSpot", trimmedPickup)
                    if (!avatarUrl.isNullOrBlank()) {
                        put("avatarUrl", avatarUrl)
                    }
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.set(userRef, userCreatePayload)
            } else {
                val userUpdatePayload = buildMap<String, Any> {
                    put("displayName", trimmedName)
                    put("accountType", accountType.name)
                    put("storeName", if (accountType == AccountType.MERCHANT) trimmedStore else "")
                    put("campusName", trimmedCampus)
                    put("universityDomain", domain)
                    put("studentVerified", isVerified)
                    put("bio", trimmedBio)
                    put("pickupSpot", trimmedPickup)
                    if (!avatarUrl.isNullOrBlank()) {
                        put("avatarUrl", avatarUrl)
                    }
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                batch.update(userRef, userUpdatePayload)
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeMarketplaceProducts(): Flow<List<Product>> = flow {
        val uid = requireUserId()
        val path = "products"
        emitAll(
            db.collection("products")
                .whereEqualTo("listed", true)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrowFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeMyProducts(sellerId: String): Flow<List<Product>> = flow {
        val uid = requireUserId()
        check(uid == sellerId)
        val path = "products"
        emitAll(
            db.collection("products")
                .whereEqualTo("sellerId", sellerId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrowFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeProduct(productId: String): Flow<Product?> = flow {
        val uid = requireUserId()
        require(productId.isNotBlank())
        val path = "products/$productId"
        emitAll(
            db.collection("products").document(productId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(Product::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logAndRethrowFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun createProduct(
        sellerProfile: UserProfile,
        title: String,
        description: String,
        priceCents: Long,
        category: ProductCategory,
        condition: ProductCondition,
        stockCount: Long,
        pickupLocation: String,
        imageUrls: List<String>,
        videoUrl: String?
    ): Result<String> {
        var docPath = "products"
        return try {
            val uid = requireUserId()
            check(uid == sellerProfile.userId) { "Signed-in user does not match seller profile." }
            val trimmedTitle = title.trim()
            val trimmedDesc = description.trim()
            val trimmedPickup = pickupLocation.trim()
            val cleanImages = imageUrls.map { it.trim() }.filter { it.isNotBlank() }.take(5)
            val cleanVideo = videoUrl?.trim()?.takeIf { it.isNotBlank() }

            require(trimmedTitle.length in 2..100) { "Title must be 2 to 100 characters." }
            require(trimmedDesc.length <= 1000) { "Description must be under 1000 characters." }
            require(priceCents in 0L..100_000_000L) { "Price must be between $0 and $1,000,000." }
            require(stockCount in 0L..10_000L) { "Stock count must be between 0 and 10,000." }
            require(trimmedPickup.length in 2..100) { "Pickup location must be 2 to 100 characters." }

            val docRef = db.collection("products").document()
            docPath = docRef.path

            val payload = buildMap<String, Any> {
                put("sellerId", uid)
                put("sellerName", sellerProfile.displayName.take(60))
                put("sellerStoreName", sellerProfile.storeName.take(60))
                put("sellerVerified", sellerProfile.studentVerified)
                put("campusName", sellerProfile.campusName.take(80))
                put("title", trimmedTitle)
                put("description", trimmedDesc)
                put("priceCents", priceCents)
                put("category", category.name)
                put("condition", condition.name)
                put("stockCount", stockCount)
                put("outOfStock", stockCount == 0L)
                put("listed", true)
                put("pickupLocation", trimmedPickup)
                put("imageUrls", cleanImages)
                if (cleanVideo != null) {
                    put("videoUrl", cleanVideo.take(800))
                }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProductStock(
        productId: String,
        newStockCount: Long,
        markOutOfStock: Boolean
    ): Result<Unit> {
        val docPath = "products/$productId"
        return try {
            requireUserId()
            require(productId.isNotBlank()) { "Product ID cannot be blank." }
            require(newStockCount in 0L..10_000L) { "Stock count must be between 0 and 10,000." }
            val effectiveOutOfStock = markOutOfStock || newStockCount == 0L
            db.collection("products").document(productId)
                .update(
                    mapOf(
                        "stockCount" to newStockCount,
                        "outOfStock" to effectiveOutOfStock,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(productId: String): Result<Unit> {
        val docPath = "products/$productId"
        return try {
            requireUserId()
            require(productId.isNotBlank())
            db.collection("products").document(productId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun placeCampusOrder(product: Product, buyerProfile: UserProfile): Result<String> {
        var docPath = "orders"
        return try {
            val uid = requireUserId()
            check(uid == buyerProfile.userId)
            require(product.id.isNotBlank()) { "Invalid product." }
            require(product.sellerId != uid) { "You cannot buy your own listing." }
            require(!product.outOfStock && product.stockCount >= 1L) { "This item is currently out of stock." }

            val orderRef = db.collection("orders").document()
            docPath = orderRef.path
            val productRef = db.collection("products").document(product.id)

            val newStock = (product.stockCount - 1L).coerceAtLeast(0L)
            val newOutOfStock = newStock == 0L

            val orderPayload = buildMap<String, Any> {
                put("productId", product.id)
                put("productTitle", product.title.take(100))
                product.imageUrls.firstOrNull()?.takeIf { it.isNotBlank() }?.let {
                    put("productImageUrl", it.take(800))
                }
                put("buyerId", uid)
                put("buyerName", buyerProfile.displayName.take(60))
                put("sellerId", product.sellerId)
                put("sellerName", product.sellerDisplayLabel.take(60))
                put("quantity", 1L)
                put("totalCents", product.priceCents)
                put("pickupLocation", product.pickupLocation.take(100))
                put("status", OrderStatus.PENDING.name)
                put("participantIds", listOf(uid, product.sellerId))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }

            val batch = db.batch()
            batch.set(orderRef, orderPayload)
            batch.update(
                productRef,
                mapOf(
                    "stockCount" to newStock,
                    "outOfStock" to newOutOfStock,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(orderRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeMyOrders(userId: String): Flow<List<Order>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "orders"
        emitAll(
            db.collection("orders")
                .whereArrayContains("participantIds", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(Order::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrowFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun updateOrderStatus(orderId: String, newStatus: OrderStatus): Result<Unit> {
        val docPath = "orders/$orderId"
        return try {
            requireUserId()
            require(orderId.isNotBlank())
            db.collection("orders").document(orderId)
                .update(
                    mapOf(
                        "status" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun observeMyChats(userId: String): Flow<List<ChatThread>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "chats"
        emitAll(
            db.collection("chats")
                .whereArrayContains("participantIds", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .logAndRethrowFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    fun observeChatThread(chatId: String): Flow<ChatThread?> = flow {
        val uid = requireUserId()
        require(chatId.isNotBlank())
        val path = "chats/$chatId"
        emitAll(
            db.collection("chats").document(chatId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logAndRethrowFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    fun observeChatMessages(chatId: String, userId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        require(chatId.isNotBlank())
        val path = "chats/$chatId/messages"
        emitAll(
            db.collection("chats").document(chatId)
                .collection("messages")
                .whereArrayContains("participantIds", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp.now() }
                }
                .logAndRethrowFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun getOrCreateChatThread(product: Product, buyerProfile: UserProfile): Result<String> {
        var docPath = "chats"
        return try {
            val uid = requireUserId()
            check(uid == buyerProfile.userId)
            require(product.id.isNotBlank())
            require(product.sellerId != uid) { "You cannot start a chat with yourself." }

            val safeProd = product.id.replace(Regex("[^a-zA-Z0-9_-]"), "").take(28)
            val safeBuyer = uid.replace(Regex("[^a-zA-Z0-9_-]"), "").take(28)
            val safeSeller = product.sellerId.replace(Regex("[^a-zA-Z0-9_-]"), "").take(28)
            val chatId = "c_${safeProd}_${safeBuyer}_${safeSeller}".take(120)

            val chatRef = db.collection("chats").document(chatId)
            docPath = chatRef.path
            val existing = chatRef.get().await()
            if (!existing.exists()) {
                val payload = buildMap<String, Any> {
                    put("participantIds", listOf(uid, product.sellerId))
                    put("buyerId", uid)
                    put("buyerName", buyerProfile.displayName.take(60))
                    put("sellerId", product.sellerId)
                    put("sellerName", product.sellerDisplayLabel.take(60))
                    put("productId", product.id)
                    put("productTitle", product.title.take(100))
                    product.imageUrls.firstOrNull()?.takeIf { it.isNotBlank() }?.let {
                        put("productImageUrl", it.take(800))
                    }
                    put("productPriceCents", product.priceCents)
                    put("lastMessage", "")
                    put("lastSenderId", "")
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                chatRef.set(payload).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendChatMessage(
        chat: ChatThread,
        senderName: String,
        text: String
    ): Result<Unit> {
        val docPath = "chats/${chat.id}/messages"
        return try {
            val uid = requireUserId()
            val trimmed = text.trim()
            require(trimmed.length in 1..1000) { "Message must be 1 to 1000 characters." }
            require(chat.id.isNotBlank())
            require(uid in chat.participantIds) { "You are not a participant in this chat." }

            val chatRef = db.collection("chats").document(chat.id)
            val msgRef = chatRef.collection("messages").document()

            val msgPayload = mapOf(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName.trim().ifBlank { "Student" }.take(60),
                "participantIds" to chat.participantIds,
                "text" to trimmed,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val chatUpdate = mapOf(
                "lastMessage" to trimmed.take(500),
                "lastSenderId" to uid,
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(chatRef, chatUpdate)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
