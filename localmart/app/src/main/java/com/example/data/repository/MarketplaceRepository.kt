package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.data.local.CachedCategoryEntity
import com.example.data.local.CachedFavouriteEntity
import com.example.data.local.CachedListingEntity
import com.example.data.local.LocalMartDao
import com.example.data.local.RecentlyViewedEntity
import com.example.data.models.Category
import com.example.data.models.ContactPreference
import com.example.data.models.FavouriteDto
import com.example.data.models.Listing
import com.example.data.models.ListingCondition
import com.example.data.models.ListingImage
import com.example.data.models.ListingImageDto
import com.example.data.models.ListingRpcDto
import com.example.data.models.ListingStatus
import com.example.data.models.ListingStatusUpdateDto
import com.example.data.models.ListingTableDto
import com.example.data.models.ReportDto
import com.example.data.models.SearchFilters
import com.example.data.models.SearchListingsRpcRequest
import com.example.data.models.UserLocation
import com.example.data.remote.SessionStore
import com.example.data.remote.SupabaseClient
import com.example.data.remote.SupabaseConfig
import com.example.utils.FormatUtils
import com.example.utils.ImageCompressor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.UUID

data class ListingDraftInput(
    val existingId: String? = null,
    val title: String,
    val description: String,
    val categoryId: String,
    val subcategoryId: String?,
    val price: Double,
    val condition: ListingCondition,
    val brand: String?,
    val state: String,
    val city: String,
    val locality: String,
    val latitude: Double?,
    val longitude: Double?,
    val isNegotiable: Boolean,
    val contactPreference: ContactPreference,
    val status: ListingStatus
)

class MarketplaceRepository(
    private val client: SupabaseClient,
    private val dao: LocalMartDao,
    private val sessionStore: SessionStore
) {
    val cachedCategories: Flow<List<Category>> =
        dao.observeCategories().map { list -> list.map { it.toDomain() } }

    val cachedActiveListings: Flow<List<Listing>> =
        dao.observeActiveListings().map { list -> list.map { it.toDomain() } }

    val recentlyViewedListings: Flow<List<Listing>> =
        dao.observeRecentlyViewed().map { list -> list.map { it.toDomain() } }

    @OptIn(ExperimentalCoroutinesApi::class)
    val favouriteIds: Flow<Set<String>> = sessionStore.session.flatMapLatest { sess ->
        if (sess == null) flowOf(emptySet())
        else dao.observeFavouriteIds(sess.userId).map { it.toSet() }
    }

    suspend fun refreshCategories(): Result<List<Category>> {
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            val res = client.api.getCategories()
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            val categories = res.body().orEmpty().map {
                Category(
                    id = it.id,
                    name = it.name,
                    slug = it.slug,
                    iconName = it.iconName,
                    parentId = it.parentId,
                    sortOrder = it.sortOrder
                )
            }
            dao.upsertCategories(categories.map { it.toEntity() })
            Result.success(categories)
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun searchListings(
        filters: SearchFilters,
        userLocation: UserLocation,
        limit: Int = 20,
        offset: Int = 0,
        cacheResults: Boolean = false
    ): Result<List<Listing>> {
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            client.ensureFreshTokenIfNeeded()
            val req = SearchListingsRpcRequest(
                query = filters.query.trim().takeIf { it.isNotBlank() },
                categoryId = filters.categoryId,
                subcategoryId = filters.subcategoryId,
                condition = filters.condition?.apiValue,
                minPrice = filters.minPrice,
                maxPrice = filters.maxPrice,
                negotiableOnly = filters.negotiableOnly,
                userLat = userLocation.latitude,
                userLon = userLocation.longitude,
                maxDistanceKm = filters.distance.km,
                city = filters.cityFilter?.takeIf { it.isNotBlank() },
                sort = filters.sort.apiValue,
                limit = limit,
                offset = offset
            )
            val res = client.api.searchListings(req)
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            val items = res.body().orEmpty().map { it.toDomain() }
            if (cacheResults && offset == 0) {
                dao.upsertListings(items.map { it.toEntity() })
                // Prune entries older than 7 days to keep local storage light
                val cutoff = System.currentTimeMillis() - (7L * 24L * 60L * 60L * 1000L)
                dao.pruneOldListings(cutoff)
            }
            Result.success(items)
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun getListingDetails(
        listingId: String,
        userLocation: UserLocation
    ): Result<Pair<Listing, List<Listing>>> {
        if (!SupabaseConfig.isConfigured) {
            val cached = dao.getListingById(listingId)?.toDomain()
            return if (cached != null) Result.success(cached to emptyList())
            else Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            client.ensureFreshTokenIfNeeded()
            val listingRes = client.api.getListings(idFilter = "eq.$listingId", limit = 1)
            if (!listingRes.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(listingRes)))
            }
            val dto = listingRes.body()?.firstOrNull()
                ?: return Result.failure(IllegalStateException("Listing not found or removed."))

            val imagesRes = client.api.getListingImages("eq.$listingId")
            val images = imagesRes.body().orEmpty().map {
                ListingImage(
                    id = it.id.orEmpty(),
                    listingId = it.listingId,
                    imageUrl = it.imageUrl,
                    storagePath = it.storagePath,
                    sortOrder = it.sortOrder
                )
            }

            val profileRes = client.api.getProfile("eq.${dto.sellerId}")
            val seller = profileRes.body()?.firstOrNull()

            val dist = if (userLocation.latitude != null && userLocation.longitude != null &&
                dto.latitude != null && dto.longitude != null
            ) {
                FormatUtils.haversineKm(
                    userLocation.latitude, userLocation.longitude,
                    dto.latitude, dto.longitude
                )
            } else null

            val categoryName = dao.observeCategories().let { null } // resolved below if needed
            val listing = Listing(
                id = dto.id.orEmpty(),
                sellerId = dto.sellerId,
                sellerName = seller?.fullName ?: "Neighbor",
                sellerAvatar = seller?.avatarUrl,
                sellerVerified = seller?.isVerified ?: false,
                sellerPhone = if (seller?.showPhone == true && dto.contactPreference == ContactPreference.CHAT_AND_CALL.apiValue) {
                    seller.phoneNumber
                } else null,
                sellerShowPhone = seller?.showPhone == true,
                title = dto.title,
                description = dto.description,
                categoryId = dto.categoryId,
                categoryName = categoryName.orEmpty(),
                subcategoryId = dto.subcategoryId,
                price = dto.price,
                condition = ListingCondition.fromApi(dto.condition),
                brand = dto.brand,
                state = dto.state,
                city = dto.city,
                locality = dto.locality,
                latitude = dto.latitude,
                longitude = dto.longitude,
                distanceKm = dist,
                isNegotiable = dto.isNegotiable,
                contactPreference = ContactPreference.fromApi(dto.contactPreference),
                status = ListingStatus.fromApi(dto.status),
                isFeatured = dto.isFeatured,
                coverImageUrl = images.firstOrNull()?.imageUrl,
                images = images,
                createdAt = dto.createdAt.orEmpty(),
                updatedAt = dto.updatedAt.orEmpty()
            )

            // Cache & track recently viewed
            if (listing.status == ListingStatus.ACTIVE) {
                dao.upsertListings(listOf(listing.toEntity()))
                dao.upsertRecentlyViewed(RecentlyViewedEntity(listingId = listing.id))
            }

            // Seller's other active listings
            val otherRes = client.api.getListings(
                sellerIdFilter = "eq.${dto.sellerId}",
                statusFilter = "eq.active",
                limit = 10
            )
            val othersRaw = otherRes.body().orEmpty().filter { it.id != listingId }
            val otherCoverMap = fetchCoverImages(othersRaw.mapNotNull { it.id })
            val otherListings = othersRaw.map { o ->
                Listing(
                    id = o.id.orEmpty(),
                    sellerId = o.sellerId,
                    sellerName = seller?.fullName ?: "Neighbor",
                    sellerVerified = seller?.isVerified ?: false,
                    title = o.title,
                    description = o.description,
                    categoryId = o.categoryId,
                    price = o.price,
                    condition = ListingCondition.fromApi(o.condition),
                    state = o.state,
                    city = o.city,
                    locality = o.locality,
                    isNegotiable = o.isNegotiable,
                    status = ListingStatus.fromApi(o.status),
                    coverImageUrl = otherCoverMap[o.id],
                    createdAt = o.createdAt.orEmpty()
                )
            }

            Result.success(listing to otherListings)
        } catch (t: Throwable) {
            val cached = dao.getListingById(listingId)?.toDomain()
            if (cached != null) Result.success(cached to emptyList())
            else Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun getMyListings(): Result<List<Listing>> {
        val uid = sessionStore.currentUserId
            ?: return Result.failure(IllegalStateException("Please sign in to view your listings."))
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.getListings(sellerIdFilter = "eq.$uid", limit = 100)
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            val raw = res.body().orEmpty()
            val covers = fetchCoverImages(raw.mapNotNull { it.id })
            Result.success(
                raw.map { dto ->
                    Listing(
                        id = dto.id.orEmpty(),
                        sellerId = dto.sellerId,
                        title = dto.title,
                        description = dto.description,
                        categoryId = dto.categoryId,
                        subcategoryId = dto.subcategoryId,
                        price = dto.price,
                        condition = ListingCondition.fromApi(dto.condition),
                        brand = dto.brand,
                        state = dto.state,
                        city = dto.city,
                        locality = dto.locality,
                        latitude = dto.latitude,
                        longitude = dto.longitude,
                        isNegotiable = dto.isNegotiable,
                        contactPreference = ContactPreference.fromApi(dto.contactPreference),
                        status = ListingStatus.fromApi(dto.status),
                        coverImageUrl = covers[dto.id],
                        createdAt = dto.createdAt.orEmpty(),
                        updatedAt = dto.updatedAt.orEmpty()
                    )
                }
            )
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun publishOrUpdateListing(
        context: Context,
        input: ListingDraftInput,
        newPhotoUris: List<Uri>,
        keptExistingImages: List<ListingImage> = emptyList(),
        onProgress: (uploaded: Int, total: Int, statusText: String) -> Unit
    ): Result<String> {
        val uid = sessionStore.currentUserId
            ?: return Result.failure(IllegalStateException("Please sign in to publish a listing."))
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        if (newPhotoUris.size + keptExistingImages.size > 8) {
            return Result.failure(IllegalStateException("A maximum of 8 photos is allowed per listing."))
        }

        return try {
            client.ensureFreshTokenIfNeeded()
            onProgress(0, newPhotoUris.size, "Saving listing details…")
            val dto = ListingTableDto(
                sellerId = uid,
                title = input.title.trim(),
                description = input.description.trim(),
                categoryId = input.categoryId,
                subcategoryId = input.subcategoryId,
                price = input.price,
                condition = input.condition.apiValue,
                brand = input.brand?.trim()?.takeIf { it.isNotBlank() },
                state = input.state.trim(),
                city = input.city.trim(),
                locality = input.locality.trim(),
                latitude = input.latitude,
                longitude = input.longitude,
                isNegotiable = input.isNegotiable,
                contactPreference = input.contactPreference.apiValue,
                status = input.status.apiValue
            )

            val savedId = if (input.existingId.isNullOrBlank()) {
                val res = client.api.createListing(dto)
                if (!res.isSuccessful) {
                    return Result.failure(IllegalStateException(client.parseError(res)))
                }
                res.body()?.firstOrNull()?.id
                    ?: return Result.failure(IllegalStateException("Failed to create listing record."))
            } else {
                val res = client.api.updateListing("eq.${input.existingId}", dto)
                if (!res.isSuccessful) {
                    return Result.failure(IllegalStateException(client.parseError(res)))
                }
                input.existingId
            }

            // Re-sync existing images order if editing
            if (!input.existingId.isNullOrBlank()) {
                client.api.deleteListingImages("eq.$savedId")
                keptExistingImages.forEachIndexed { idx, img ->
                    client.api.insertListingImage(
                        ListingImageDto(
                            listingId = savedId,
                            imageUrl = img.imageUrl,
                            storagePath = img.storagePath,
                            sortOrder = idx
                        )
                    )
                }
            }

            // Compress and upload new photos one by one with retry
            var sortIndex = keptExistingImages.size
            newPhotoUris.forEachIndexed { idx, uri ->
                onProgress(idx, newPhotoUris.size, "Compressing photo ${idx + 1} of ${newPhotoUris.size}…")
                val compressed = ImageCompressor.compress(context, uri)
                    .getOrElse { return Result.failure(IllegalStateException("Photo ${idx + 1}: ${it.message}")) }

                val path = "$uid/$savedId/${UUID.randomUUID()}.${compressed.extension}"
                onProgress(idx, newPhotoUris.size, "Uploading photo ${idx + 1} of ${newPhotoUris.size}…")

                var uploaded = false
                var lastErr = "Upload failed"
                repeat(2) {
                    if (!uploaded) {
                        val uploadRes = client.api.uploadStorageObject(
                            bucket = "listing-images",
                            path = path,
                            contentType = compressed.contentType,
                            body = compressed.bytes.toRequestBody(compressed.contentType.toMediaType())
                        )
                        if (uploadRes.isSuccessful) {
                            uploaded = true
                        } else {
                            lastErr = client.parseError(uploadRes)
                        }
                    }
                }
                if (!uploaded) {
                    return Result.failure(IllegalStateException("Photo ${idx + 1} upload failed: $lastErr"))
                }

                val publicUrl = SupabaseConfig.publicStorageUrl("listing-images", path)
                val metaRes = client.api.insertListingImage(
                    ListingImageDto(
                        listingId = savedId,
                        imageUrl = publicUrl,
                        storagePath = path,
                        sortOrder = sortIndex++
                    )
                )
                if (!metaRes.isSuccessful) {
                    return Result.failure(IllegalStateException(client.parseError(metaRes)))
                }
                onProgress(idx + 1, newPhotoUris.size, "Uploaded ${idx + 1} of ${newPhotoUris.size}")
            }

            Result.success(savedId)
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun updateListingStatus(listingId: String, status: ListingStatus): Result<Unit> {
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.updateListingStatus(
                idFilter = "eq.$listingId",
                update = ListingStatusUpdateDto(status.apiValue)
            )
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            if (status != ListingStatus.ACTIVE) {
                dao.deleteListingById(listingId)
            }
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun deleteListing(listingId: String): Result<Unit> {
        return try {
            client.ensureFreshTokenIfNeeded()
            // Clean up storage objects best-effort before cascading DB delete
            val imgs = try {
                client.api.getListingImages("eq.$listingId").body().orEmpty()
            } catch (_: Exception) {
                emptyList()
            }
            val res = client.api.deleteListing("eq.$listingId")
            if (!res.isSuccessful) {
                return Result.failure(IllegalStateException(client.parseError(res)))
            }
            imgs.forEach {
                try {
                    client.api.deleteStorageObject("listing-images", it.storagePath)
                } catch (_: Exception) {
                    // Best-effort cleanup
                }
            }
            dao.deleteListingById(listingId)
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun refreshFavourites(): Result<Set<String>> {
        val uid = sessionStore.currentUserId ?: return Result.success(emptySet())
        if (!SupabaseConfig.isConfigured) return Result.success(emptySet())
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.getFavourites("eq.$uid")
            if (!res.isSuccessful) return Result.failure(IllegalStateException(client.parseError(res)))
            val ids = res.body().orEmpty().map { it.listingId }
            dao.clearFavouritesForUser(uid)
            dao.upsertFavourites(ids.map { CachedFavouriteEntity(it, uid) })
            Result.success(ids.toSet())
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun toggleFavourite(listingId: String, currentlyFav: Boolean): Result<Boolean> {
        val uid = sessionStore.currentUserId
            ?: return Result.failure(IllegalStateException("Sign in to save favourites."))
        if (!SupabaseConfig.isConfigured) {
            return Result.failure(IllegalStateException("Supabase backend is not configured yet."))
        }
        return try {
            client.ensureFreshTokenIfNeeded()
            if (currentlyFav) {
                val res = client.api.removeFavourite("eq.$uid", "eq.$listingId")
                if (!res.isSuccessful) return Result.failure(IllegalStateException(client.parseError(res)))
                dao.deleteFavourite(uid, listingId)
                Result.success(false)
            } else {
                val res = client.api.addFavourite(FavouriteDto(userId = uid, listingId = listingId))
                if (!res.isSuccessful) return Result.failure(IllegalStateException(client.parseError(res)))
                dao.upsertFavourite(CachedFavouriteEntity(listingId, uid))
                Result.success(true)
            }
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun fetchFavouriteListings(): Result<List<Listing>> {
        val uid = sessionStore.currentUserId
            ?: return Result.failure(IllegalStateException("Sign in to view favourites."))
        return try {
            client.ensureFreshTokenIfNeeded()
            val favRes = client.api.getFavourites("eq.$uid")
            if (!favRes.isSuccessful) return Result.failure(IllegalStateException(client.parseError(favRes)))
            val ids = favRes.body().orEmpty().map { it.listingId }
            if (ids.isEmpty()) return Result.success(emptyList())
            val joined = ids.joinToString(",")
            val listRes = client.api.getListings(idFilter = "in.($joined)", limit = 50)
            if (!listRes.isSuccessful) return Result.failure(IllegalStateException(client.parseError(listRes)))
            val raw = listRes.body().orEmpty()
            val covers = fetchCoverImages(raw.mapNotNull { it.id })
            Result.success(
                raw.map { dto ->
                    Listing(
                        id = dto.id.orEmpty(),
                        sellerId = dto.sellerId,
                        title = dto.title,
                        description = dto.description,
                        categoryId = dto.categoryId,
                        price = dto.price,
                        condition = ListingCondition.fromApi(dto.condition),
                        state = dto.state,
                        city = dto.city,
                        locality = dto.locality,
                        isNegotiable = dto.isNegotiable,
                        status = ListingStatus.fromApi(dto.status),
                        coverImageUrl = covers[dto.id],
                        isFavourite = true,
                        createdAt = dto.createdAt.orEmpty()
                    )
                }
            )
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    suspend fun reportListing(listingId: String, reason: String): Result<Unit> {
        val uid = sessionStore.currentUserId
            ?: return Result.failure(IllegalStateException("Please sign in to submit a report."))
        return try {
            client.ensureFreshTokenIfNeeded()
            val res = client.api.submitReport(
                ReportDto(reporterId = uid, listingId = listingId, reason = reason.trim())
            )
            if (res.isSuccessful) Result.success(Unit)
            else Result.failure(IllegalStateException(client.parseError(res)))
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(client.mapThrowable(t)))
        }
    }

    private suspend fun fetchCoverImages(listingIds: List<String>): Map<String, String> {
        if (listingIds.isEmpty()) return emptyMap()
        return try {
            val joined = listingIds.distinct().joinToString(",")
            val res = client.api.getListingImagesForIds("in.($joined)")
            res.body().orEmpty()
                .groupBy { it.listingId }
                .mapValues { (_, list) -> list.minByOrNull { it.sortOrder }?.imageUrl.orEmpty() }
                .filterValues { it.isNotBlank() }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun CachedCategoryEntity.toDomain() = Category(id, name, slug, iconName, parentId, sortOrder)
    private fun Category.toEntity() = CachedCategoryEntity(id, name, slug, iconName, parentId, sortOrder)

    private fun ListingRpcDto.toDomain() = Listing(
        id = id,
        sellerId = sellerId,
        sellerName = sellerName ?: "Neighbor",
        sellerAvatar = sellerAvatar,
        sellerVerified = sellerVerified,
        title = title,
        description = description,
        categoryId = categoryId,
        categoryName = categoryName.orEmpty(),
        subcategoryId = subcategoryId,
        price = price,
        condition = ListingCondition.fromApi(condition),
        brand = brand,
        state = state,
        city = city,
        locality = locality,
        latitude = latitude,
        longitude = longitude,
        distanceKm = distanceKm,
        isNegotiable = isNegotiable,
        contactPreference = ContactPreference.fromApi(contactPreference),
        status = ListingStatus.fromApi(status),
        isFeatured = isFeatured,
        coverImageUrl = coverImageUrl,
        createdAt = createdAt.orEmpty(),
        updatedAt = updatedAt.orEmpty()
    )

    private fun Listing.toEntity() = CachedListingEntity(
        id = id,
        sellerId = sellerId,
        sellerName = sellerName,
        sellerAvatar = sellerAvatar,
        sellerVerified = sellerVerified,
        title = title,
        description = description,
        categoryId = categoryId,
        categoryName = categoryName,
        subcategoryId = subcategoryId,
        price = price,
        condition = condition.apiValue,
        brand = brand,
        state = state,
        city = city,
        locality = locality,
        latitude = latitude,
        longitude = longitude,
        distanceKm = distanceKm,
        isNegotiable = isNegotiable,
        contactPreference = contactPreference.apiValue,
        status = status.apiValue,
        isFeatured = isFeatured,
        coverImageUrl = coverImageUrl,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

    private fun CachedListingEntity.toDomain() = Listing(
        id = id,
        sellerId = sellerId,
        sellerName = sellerName,
        sellerAvatar = sellerAvatar,
        sellerVerified = sellerVerified,
        title = title,
        description = description,
        categoryId = categoryId,
        categoryName = categoryName,
        subcategoryId = subcategoryId,
        price = price,
        condition = ListingCondition.fromApi(condition),
        brand = brand,
        state = state,
        city = city,
        locality = locality,
        latitude = latitude,
        longitude = longitude,
        distanceKm = distanceKm,
        isNegotiable = isNegotiable,
        contactPreference = ContactPreference.fromApi(contactPreference),
        status = ListingStatus.fromApi(status),
        isFeatured = isFeatured,
        coverImageUrl = coverImageUrl,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}
