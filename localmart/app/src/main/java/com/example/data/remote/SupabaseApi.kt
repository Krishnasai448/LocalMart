package com.example.data.remote

import com.example.data.models.AuthRequest
import com.example.data.models.AuthSessionDto
import com.example.data.models.BlockedUserDto
import com.example.data.models.CategoryDto
import com.example.data.models.ConversationDto
import com.example.data.models.FavouriteDto
import com.example.data.models.GetOrCreateConversationRequest
import com.example.data.models.ListingImageDto
import com.example.data.models.ListingRpcDto
import com.example.data.models.ListingStatusUpdateDto
import com.example.data.models.ListingTableDto
import com.example.data.models.MessageDto
import com.example.data.models.MessageReadUpdateDto
import com.example.data.models.NotificationDto
import com.example.data.models.NotificationReadDto
import com.example.data.models.ProfileDto
import com.example.data.models.ProfileUpdateDto
import com.example.data.models.RecoverRequest
import com.example.data.models.RefreshTokenRequest
import com.example.data.models.ReportDto
import com.example.data.models.SearchListingsRpcRequest
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface SupabaseApi {

    // --- AUTH ---
    @POST("auth/v1/signup")
    suspend fun signUp(@Body body: AuthRequest): Response<AuthSessionDto>

    @POST("auth/v1/token?grant_type=password")
    suspend fun signIn(@Body body: AuthRequest): Response<AuthSessionDto>

    @POST("auth/v1/token?grant_type=refresh_token")
    suspend fun refreshToken(@Body body: RefreshTokenRequest): Response<AuthSessionDto>

    @POST("auth/v1/logout")
    suspend fun signOut(): Response<Unit>

    @POST("auth/v1/recover")
    suspend fun recoverPassword(@Body body: RecoverRequest): Response<Unit>

    // --- PROFILES ---
    @GET("rest/v1/profiles")
    suspend fun getProfile(
        @Query("id") idFilter: String,
        @Query("select") select: String = "*"
    ): Response<List<ProfileDto>>

    @GET("rest/v1/profiles")
    suspend fun getProfilesByIds(
        @Query("id") idsFilter: String,
        @Query("select") select: String = "id,full_name,avatar_url,city,state,is_verified,show_phone,phone_number,created_at"
    ): Response<List<ProfileDto>>

    @PATCH("rest/v1/profiles")
    suspend fun updateProfile(
        @Query("id") idFilter: String,
        @Body update: ProfileUpdateDto,
        @Header("Prefer") prefer: String = "return=representation"
    ): Response<List<ProfileDto>>

    // --- CATEGORIES ---
    @GET("rest/v1/categories")
    suspend fun getCategories(
        @Query("is_active") isActive: String = "eq.true",
        @Query("order") order: String = "sort_order.asc"
    ): Response<List<CategoryDto>>

    // --- LISTINGS & SEARCH RPC ---
    @POST("rest/v1/rpc/search_listings")
    suspend fun searchListings(@Body request: SearchListingsRpcRequest): Response<List<ListingRpcDto>>

    @GET("rest/v1/listings")
    suspend fun getListings(
        @Query("id") idFilter: String? = null,
        @Query("seller_id") sellerIdFilter: String? = null,
        @Query("status") statusFilter: String? = null,
        @Query("order") order: String = "created_at.desc",
        @Query("limit") limit: Int = 50
    ): Response<List<ListingTableDto>>

    @POST("rest/v1/listings")
    suspend fun createListing(
        @Body listing: ListingTableDto,
        @Header("Prefer") prefer: String = "return=representation"
    ): Response<List<ListingTableDto>>

    @PATCH("rest/v1/listings")
    suspend fun updateListing(
        @Query("id") idFilter: String,
        @Body listing: ListingTableDto,
        @Header("Prefer") prefer: String = "return=representation"
    ): Response<List<ListingTableDto>>

    @PATCH("rest/v1/listings")
    suspend fun updateListingStatus(
        @Query("id") idFilter: String,
        @Body update: ListingStatusUpdateDto,
        @Header("Prefer") prefer: String = "return=representation"
    ): Response<List<ListingTableDto>>

    @DELETE("rest/v1/listings")
    suspend fun deleteListing(@Query("id") idFilter: String): Response<Unit>

    // --- LISTING IMAGES ---
    @GET("rest/v1/listing_images")
    suspend fun getListingImages(
        @Query("listing_id") listingIdFilter: String,
        @Query("order") order: String = "sort_order.asc"
    ): Response<List<ListingImageDto>>

    @GET("rest/v1/listing_images")
    suspend fun getListingImagesForIds(
        @Query("listing_id") listingIdsFilter: String,
        @Query("order") order: String = "sort_order.asc"
    ): Response<List<ListingImageDto>>

    @POST("rest/v1/listing_images")
    suspend fun insertListingImage(
        @Body image: ListingImageDto,
        @Header("Prefer") prefer: String = "return=representation"
    ): Response<List<ListingImageDto>>

    @DELETE("rest/v1/listing_images")
    suspend fun deleteListingImages(@Query("listing_id") listingIdFilter: String): Response<Unit>

    // --- FAVOURITES ---
    @GET("rest/v1/favourites")
    suspend fun getFavourites(
        @Query("user_id") userIdFilter: String
    ): Response<List<FavouriteDto>>

    @POST("rest/v1/favourites")
    suspend fun addFavourite(
        @Body fav: FavouriteDto,
        @Header("Prefer") prefer: String = "resolution=ignore-duplicates,return=representation"
    ): Response<List<FavouriteDto>>

    @DELETE("rest/v1/favourites")
    suspend fun removeFavourite(
        @Query("user_id") userIdFilter: String,
        @Query("listing_id") listingIdFilter: String
    ): Response<Unit>

    // --- CONVERSATIONS & MESSAGES ---
    @POST("rest/v1/rpc/get_or_create_conversation")
    suspend fun getOrCreateConversation(@Body request: GetOrCreateConversationRequest): Response<String>

    @GET("rest/v1/conversations")
    suspend fun getConversations(
        @Query("order") order: String = "last_message_at.desc"
    ): Response<List<ConversationDto>>

    @GET("rest/v1/messages")
    suspend fun getMessages(
        @Query("conversation_id") convIdFilter: String,
        @Query("order") order: String = "created_at.asc",
        @Query("limit") limit: Int = 100
    ): Response<List<MessageDto>>

    @POST("rest/v1/messages")
    suspend fun sendMessage(
        @Body message: MessageDto,
        @Header("Prefer") prefer: String = "return=representation"
    ): Response<List<MessageDto>>

    @PATCH("rest/v1/messages")
    suspend fun markMessagesRead(
        @Query("conversation_id") convIdFilter: String,
        @Query("sender_id") senderNotFilter: String,
        @Query("is_read") isReadFilter: String = "eq.false",
        @Body update: MessageReadUpdateDto = MessageReadUpdateDto(true)
    ): Response<Unit>

    @GET("rest/v1/messages")
    suspend fun getUnreadMessages(
        @Query("sender_id") senderNotFilter: String,
        @Query("is_read") isReadFilter: String = "eq.false",
        @Query("select") select: String = "conversation_id"
    ): Response<List<Map<String, String>>>

    // --- REPORTS & BLOCKS ---
    @POST("rest/v1/reports")
    suspend fun submitReport(@Body report: ReportDto): Response<Unit>

    @GET("rest/v1/blocked_users")
    suspend fun getBlockedUsers(@Query("blocker_id") blockerIdFilter: String): Response<List<BlockedUserDto>>

    @POST("rest/v1/blocked_users")
    suspend fun blockUser(
        @Body body: BlockedUserDto,
        @Header("Prefer") prefer: String = "resolution=ignore-duplicates"
    ): Response<Unit>

    @DELETE("rest/v1/blocked_users")
    suspend fun unblockUser(
        @Query("blocker_id") blockerIdFilter: String,
        @Query("blocked_id") blockedIdFilter: String
    ): Response<Unit>

    // --- NOTIFICATIONS ---
    @GET("rest/v1/notifications")
    suspend fun getNotifications(
        @Query("order") order: String = "created_at.desc",
        @Query("limit") limit: Int = 50
    ): Response<List<NotificationDto>>

    @PATCH("rest/v1/notifications")
    suspend fun markNotificationRead(
        @Query("id") idFilter: String,
        @Body body: NotificationReadDto = NotificationReadDto(true)
    ): Response<Unit>

    @PATCH("rest/v1/notifications")
    suspend fun markAllNotificationsRead(
        @Query("user_id") userIdFilter: String,
        @Query("is_read") isReadFilter: String = "eq.false",
        @Body body: NotificationReadDto = NotificationReadDto(true)
    ): Response<Unit>

    // --- ACCOUNT DELETION ---
    @POST("rest/v1/rpc/delete_my_account")
    suspend fun deleteMyAccount(): Response<Unit>

    // --- STORAGE ---
    @POST("storage/v1/object/{bucket}/{path}")
    suspend fun uploadStorageObject(
        @Path("bucket") bucket: String,
        @Path(value = "path", encoded = true) path: String,
        @Header("Content-Type") contentType: String,
        @Header("x-upsert") upsert: String = "true",
        @Body body: RequestBody
    ): Response<Unit>

    @DELETE("storage/v1/object/{bucket}/{path}")
    suspend fun deleteStorageObject(
        @Path("bucket") bucket: String,
        @Path(value = "path", encoded = true) path: String
    ): Response<Unit>
}
