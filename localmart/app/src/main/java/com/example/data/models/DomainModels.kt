package com.example.data.models

enum class ListingCondition(val apiValue: String, val label: String) {
    NEW("new", "New"),
    LIKE_NEW("like_new", "Like New"),
    GOOD("good", "Good"),
    FAIR("fair", "Fair"),
    FOR_PARTS("for_parts", "For Parts / Repair");

    companion object {
        fun fromApi(value: String?): ListingCondition =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: GOOD
    }
}

enum class ListingStatus(val apiValue: String, val label: String) {
    ACTIVE("active", "Active"),
    SOLD("sold", "Sold"),
    DRAFT("draft", "Draft");

    companion object {
        fun fromApi(value: String?): ListingStatus =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: ACTIVE
    }
}

enum class ContactPreference(val apiValue: String, val label: String) {
    CHAT_ONLY("chat_only", "Chat only (Recommended)"),
    CHAT_AND_CALL("chat_and_call", "Chat & Call");

    companion object {
        fun fromApi(value: String?): ContactPreference =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: CHAT_ONLY
    }
}

enum class SortOption(val apiValue: String, val label: String) {
    NEWEST("newest", "Newest first"),
    PRICE_LOW("price_low", "Lowest price"),
    PRICE_HIGH("price_high", "Highest price"),
    DISTANCE("distance", "Nearest first")
}

enum class DistanceFilter(val km: Double?, val label: String) {
    KM_1(1.0, "1 km"),
    KM_5(5.0, "5 km"),
    KM_10(10.0, "10 km"),
    KM_25(25.0, "25 km"),
    KM_50(50.0, "50 km"),
    ANYWHERE(null, "Anywhere")
}

data class UserProfile(
    val id: String,
    val fullName: String,
    val avatarUrl: String? = null,
    val bio: String = "",
    val city: String = "",
    val state: String = "",
    val locality: String = "",
    val phoneNumber: String? = null,
    val showPhone: Boolean = false,
    val isVerified: Boolean = false,
    val createdAt: String = ""
)

data class Category(
    val id: String,
    val name: String,
    val slug: String,
    val iconName: String,
    val parentId: String? = null,
    val sortOrder: Int = 0
)

data class ListingImage(
    val id: String,
    val listingId: String,
    val imageUrl: String,
    val storagePath: String,
    val sortOrder: Int = 0
)

data class Listing(
    val id: String,
    val sellerId: String,
    val sellerName: String = "Neighbor",
    val sellerAvatar: String? = null,
    val sellerVerified: Boolean = false,
    val sellerPhone: String? = null,
    val sellerShowPhone: Boolean = false,
    val title: String,
    val description: String,
    val categoryId: String,
    val categoryName: String = "",
    val subcategoryId: String? = null,
    val price: Double,
    val condition: ListingCondition = ListingCondition.GOOD,
    val brand: String? = null,
    val state: String = "",
    val city: String = "",
    val locality: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val distanceKm: Double? = null,
    val isNegotiable: Boolean = false,
    val contactPreference: ContactPreference = ContactPreference.CHAT_ONLY,
    val status: ListingStatus = ListingStatus.ACTIVE,
    val isFeatured: Boolean = false,
    val coverImageUrl: String? = null,
    val images: List<ListingImage> = emptyList(),
    val isFavourite: Boolean = false,
    val createdAt: String = "",
    val updatedAt: String = ""
)

data class UserLocation(
    val state: String = "",
    val city: String = "",
    val locality: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isGps: Boolean = false
) {
    val displayLabel: String
        get() = when {
            locality.isNotBlank() && city.isNotBlank() -> "$locality, $city"
            city.isNotBlank() -> city
            state.isNotBlank() -> state
            isGps && latitude != null -> "Current location"
            else -> "Anywhere"
        }
}

data class SearchFilters(
    val query: String = "",
    val categoryId: String? = null,
    val subcategoryId: String? = null,
    val condition: ListingCondition? = null,
    val minPrice: Double? = null,
    val maxPrice: Double? = null,
    val distance: DistanceFilter = DistanceFilter.ANYWHERE,
    val negotiableOnly: Boolean = false,
    val sort: SortOption = SortOption.NEWEST,
    val cityFilter: String? = null
) {
    val activeFilterCount: Int
        get() = listOf(
            categoryId != null,
            subcategoryId != null,
            condition != null,
            minPrice != null || maxPrice != null,
            distance != DistanceFilter.ANYWHERE,
            negotiableOnly
        ).count { it }
}

data class ConversationSummary(
    val id: String,
    val listingId: String?,
    val listingTitle: String?,
    val listingPrice: Double?,
    val listingImageUrl: String?,
    val buyerId: String,
    val sellerId: String,
    val otherUserId: String,
    val otherUserName: String,
    val otherUserAvatar: String?,
    val lastMessageText: String,
    val lastMessageAt: String,
    val unreadCount: Int = 0
)

data class ChatMessage(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val body: String,
    val isRead: Boolean = false,
    val createdAt: String = ""
)

data class AppNotification(
    val id: String,
    val userId: String,
    val type: String,
    val title: String,
    val body: String,
    val referenceId: String? = null,
    val isRead: Boolean = false,
    val createdAt: String = ""
)

sealed class UiResult<out T> {
    data object Loading : UiResult<Nothing>()
    data class Success<T>(val data: T) : UiResult<T>()
    data class Error(val message: String) : UiResult<Nothing>()
}
