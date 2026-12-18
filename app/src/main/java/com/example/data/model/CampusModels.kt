package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.NumberFormat
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class AccountType(val label: String, val subtitle: String) {
    STUDENT("Student Buyer", "Browse, verify .edu email, chat & buy on campus"),
    MERCHANT("Campus Merchant", "Open a campus storefront, list items & manage stock");

    companion object {
        fun fromRaw(raw: String?): AccountType =
            entries.firstOrNull { it.name == raw } ?: STUDENT
    }
}

enum class ProductCategory(val label: String) {
    TEXTBOOKS("Textbooks"),
    ELECTRONICS("Electronics"),
    DORM("Dorm & Decor"),
    APPAREL("Apparel"),
    GEAR("Bikes & Gear"),
    SERVICES("Tutoring & Services"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String?): ProductCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class ProductCondition(val label: String) {
    NEW("Brand New"),
    LIKE_NEW("Like New"),
    GOOD("Good"),
    FAIR("Fair");

    companion object {
        fun fromRaw(raw: String?): ProductCondition =
            entries.firstOrNull { it.name == raw } ?: GOOD
    }
}

enum class OrderStatus(val label: String) {
    PENDING("Pending Meetup"),
    CONFIRMED("Confirmed"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled");

    companion object {
        fun fromRaw(raw: String?): OrderStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val accountType: String = AccountType.STUDENT.name,
    val storeName: String = "",
    val campusName: String = "",
    val universityDomain: String = "",
    val studentVerified: Boolean = false,
    val bio: String = "",
    val pickupSpot: String = "",
    val avatarUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedAccountType: AccountType get() = AccountType.fromRaw(accountType)
    val effectiveSellerTitle: String
        get() = if (resolvedAccountType == AccountType.MERCHANT && storeName.isNotBlank()) {
            storeName
        } else {
            displayName
        }
}

@Keep
@IgnoreExtraProperties
data class UserPrivateInfo(
    @DocumentId val id: String = "",
    val userId: String = "",
    val googleEmail: String = "",
    val universityEmail: String = "",
    @ServerTimestamp val verifiedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val sellerId: String = "",
    val sellerName: String = "",
    val sellerStoreName: String = "",
    val sellerVerified: Boolean = false,
    val campusName: String = "",
    val title: String = "",
    val description: String = "",
    val priceCents: Long = 0L,
    val category: String = ProductCategory.OTHER.name,
    val condition: String = ProductCondition.GOOD.name,
    val stockCount: Long = 1L,
    val outOfStock: Boolean = false,
    val listed: Boolean = true,
    val pickupLocation: String = "",
    val imageUrls: List<String> = emptyList(),
    val videoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedCategory: ProductCategory get() = ProductCategory.fromRaw(category)
    val resolvedCondition: ProductCondition get() = ProductCondition.fromRaw(condition)
    val isAvailable: Boolean get() = !outOfStock && stockCount > 0L
    val sellerDisplayLabel: String
        get() = sellerStoreName.ifBlank { sellerName }
}

@Keep
@IgnoreExtraProperties
data class Order(
    @DocumentId val id: String = "",
    val productId: String = "",
    val productTitle: String = "",
    val productImageUrl: String? = null,
    val buyerId: String = "",
    val buyerName: String = "",
    val sellerId: String = "",
    val sellerName: String = "",
    val quantity: Long = 1L,
    val totalCents: Long = 0L,
    val pickupLocation: String = "",
    val status: String = OrderStatus.PENDING.name,
    val participantIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedStatus: OrderStatus get() = OrderStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val buyerId: String = "",
    val buyerName: String = "",
    val sellerId: String = "",
    val sellerName: String = "",
    val productId: String = "",
    val productTitle: String = "",
    val productImageUrl: String? = null,
    val productPriceCents: Long = 0L,
    val lastMessage: String = "",
    val lastSenderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val participantIds: List<String> = emptyList(),
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

object CampusFormatters {
    private val universityEmailRegex =
        Regex("^[^@\\s]+@[^@\\s]+\\.(edu|ac\\.[a-zA-Z]{2,}|edu\\.[a-zA-Z]{2,})$", RegexOption.IGNORE_CASE)

    fun formatPriceCents(priceCents: Long): String {
        val dollars = priceCents / 100.0
        return NumberFormat.getCurrencyInstance(Locale.US).format(dollars)
    }

    fun isValidUniversityEmail(email: String): Boolean =
        email.trim().length in 6..120 && universityEmailRegex.matches(email.trim())

    fun extractDomain(email: String): String {
        val trimmed = email.trim().lowercase(Locale.US)
        val atIdx = trimmed.indexOf('@')
        return if (atIdx in 0 until trimmed.lastIndex) trimmed.substring(atIdx + 1) else ""
    }

    fun inferCampusName(domain: String): String {
        if (domain.isBlank()) return "University Campus"
        val host = domain.substringBefore('.')
        return host.replaceFirstChar { it.uppercase(Locale.US) } + " University"
    }
}
