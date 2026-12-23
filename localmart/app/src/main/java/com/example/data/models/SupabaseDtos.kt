package com.example.data.models

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

// --- Auth DTOs ---

@JsonClass(generateAdapter = true)
data class AuthRequest(
    val email: String,
    val password: String,
    val data: Map<String, String>? = null
)

@JsonClass(generateAdapter = true)
data class RefreshTokenRequest(
    @Json(name = "refresh_token") val refreshToken: String
)

@JsonClass(generateAdapter = true)
data class RecoverRequest(
    val email: String
)

@JsonClass(generateAdapter = true)
data class AuthUserDto(
    val id: String,
    val email: String? = null,
    @Json(name = "email_confirmed_at") val emailConfirmedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class AuthSessionDto(
    @Json(name = "access_token") val accessToken: String? = null,
    @Json(name = "refresh_token") val refreshToken: String? = null,
    @Json(name = "expires_in") val expiresIn: Long? = null,
    val user: AuthUserDto? = null
)

// --- Database DTOs ---

@JsonClass(generateAdapter = true)
data class ProfileDto(
    val id: String,
    @Json(name = "full_name") val fullName: String = "Neighbor",
    @Json(name = "avatar_url") val avatarUrl: String? = null,
    val bio: String? = null,
    val city: String? = null,
    val state: String? = null,
    val locality: String? = null,
    @Json(name = "phone_number") val phoneNumber: String? = null,
    @Json(name = "show_phone") val showPhone: Boolean = false,
    @Json(name = "is_verified") val isVerified: Boolean = false,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class ProfileUpdateDto(
    @Json(name = "full_name") val fullName: String,
    val bio: String,
    val city: String,
    val state: String,
    val locality: String,
    @Json(name = "phone_number") val phoneNumber: String?,
    @Json(name = "show_phone") val showPhone: Boolean,
    @Json(name = "avatar_url") val avatarUrl: String? = null
)

@JsonClass(generateAdapter = true)
data class CategoryDto(
    val id: String,
    val name: String,
    val slug: String,
    @Json(name = "icon_name") val iconName: String = "category",
    @Json(name = "parent_id") val parentId: String? = null,
    @Json(name = "sort_order") val sortOrder: Int = 0
)

@JsonClass(generateAdapter = true)
data class SearchListingsRpcRequest(
    @Json(name = "p_query") val query: String? = null,
    @Json(name = "p_category_id") val categoryId: String? = null,
    @Json(name = "p_subcategory_id") val subcategoryId: String? = null,
    @Json(name = "p_condition") val condition: String? = null,
    @Json(name = "p_min_price") val minPrice: Double? = null,
    @Json(name = "p_max_price") val maxPrice: Double? = null,
    @Json(name = "p_negotiable_only") val negotiableOnly: Boolean = false,
    @Json(name = "p_user_lat") val userLat: Double? = null,
    @Json(name = "p_user_lon") val userLon: Double? = null,
    @Json(name = "p_max_distance_km") val maxDistanceKm: Double? = null,
    @Json(name = "p_city") val city: String? = null,
    @Json(name = "p_sort") val sort: String = "newest",
    @Json(name = "p_limit") val limit: Int = 20,
    @Json(name = "p_offset") val offset: Int = 0
)

@JsonClass(generateAdapter = true)
data class ListingRpcDto(
    val id: String,
    @Json(name = "seller_id") val sellerId: String,
    @Json(name = "seller_name") val sellerName: String? = null,
    @Json(name = "seller_avatar") val sellerAvatar: String? = null,
    @Json(name = "seller_verified") val sellerVerified: Boolean = false,
    val title: String,
    val description: String,
    @Json(name = "category_id") val categoryId: String,
    @Json(name = "category_name") val categoryName: String? = null,
    @Json(name = "subcategory_id") val subcategoryId: String? = null,
    val price: Double,
    val condition: String,
    val brand: String? = null,
    val state: String,
    val city: String,
    val locality: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @Json(name = "distance_km") val distanceKm: Double? = null,
    @Json(name = "is_negotiable") val isNegotiable: Boolean = false,
    @Json(name = "contact_preference") val contactPreference: String = "chat_only",
    val status: String = "active",
    @Json(name = "is_featured") val isFeatured: Boolean = false,
    @Json(name = "cover_image_url") val coverImageUrl: String? = null,
    @Json(name = "created_at") val createdAt: String? = null,
    @Json(name = "updated_at") val updatedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class ListingTableDto(
    val id: String? = null,
    @Json(name = "seller_id") val sellerId: String,
    val title: String,
    val description: String,
    @Json(name = "category_id") val categoryId: String,
    @Json(name = "subcategory_id") val subcategoryId: String? = null,
    val price: Double,
    val condition: String,
    val brand: String? = null,
    val state: String,
    val city: String,
    val locality: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @Json(name = "is_negotiable") val isNegotiable: Boolean = false,
    @Json(name = "contact_preference") val contactPreference: String = "chat_only",
    val status: String = "active",
    @Json(name = "is_featured") val isFeatured: Boolean = false,
    @Json(name = "created_at") val createdAt: String? = null,
    @Json(name = "updated_at") val updatedAt: String? = null
)

@JsonClass(generateAdapter = true)
data class ListingStatusUpdateDto(
    val status: String
)

@JsonClass(generateAdapter = true)
data class ListingImageDto(
    val id: String? = null,
    @Json(name = "listing_id") val listingId: String,
    @Json(name = "image_url") val imageUrl: String,
    @Json(name = "storage_path") val storagePath: String,
    @Json(name = "sort_order") val sortOrder: Int = 0
)

@JsonClass(generateAdapter = true)
data class FavouriteDto(
    val id: String? = null,
    @Json(name = "user_id") val userId: String,
    @Json(name = "listing_id") val listingId: String
)

@JsonClass(generateAdapter = true)
data class GetOrCreateConversationRequest(
    @Json(name = "p_listing_id") val listingId: String,
    @Json(name = "p_seller_id") val sellerId: String
)

@JsonClass(generateAdapter = true)
data class ConversationDto(
    val id: String,
    @Json(name = "listing_id") val listingId: String? = null,
    @Json(name = "buyer_id") val buyerId: String,
    @Json(name = "seller_id") val sellerId: String,
    @Json(name = "last_message_text") val lastMessageText: String? = null,
    @Json(name = "last_message_at") val lastMessageAt: String? = null
)

@JsonClass(generateAdapter = true)
data class MessageDto(
    val id: String? = null,
    @Json(name = "conversation_id") val conversationId: String,
    @Json(name = "sender_id") val senderId: String,
    val body: String,
    @Json(name = "is_read") val isRead: Boolean = false,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class MessageReadUpdateDto(
    @Json(name = "is_read") val isRead: Boolean = true
)

@JsonClass(generateAdapter = true)
data class ReportDto(
    @Json(name = "reporter_id") val reporterId: String,
    @Json(name = "listing_id") val listingId: String? = null,
    @Json(name = "conversation_id") val conversationId: String? = null,
    @Json(name = "reported_user_id") val reportedUserId: String? = null,
    val reason: String
)

@JsonClass(generateAdapter = true)
data class BlockedUserDto(
    val id: String? = null,
    @Json(name = "blocker_id") val blockerId: String,
    @Json(name = "blocked_id") val blockedId: String
)

@JsonClass(generateAdapter = true)
data class NotificationDto(
    val id: String,
    @Json(name = "user_id") val userId: String,
    val type: String,
    val title: String,
    val body: String,
    @Json(name = "reference_id") val referenceId: String? = null,
    @Json(name = "is_read") val isRead: Boolean = false,
    @Json(name = "created_at") val createdAt: String? = null
)

@JsonClass(generateAdapter = true)
data class NotificationReadDto(
    @Json(name = "is_read") val isRead: Boolean = true
)

@JsonClass(generateAdapter = true)
data class SupabaseErrorDto(
    val message: String? = null,
    val error: String? = null,
    @Json(name = "error_description") val errorDescription: String? = null,
    val msg: String? = null,
    val details: String? = null,
    val hint: String? = null
)
