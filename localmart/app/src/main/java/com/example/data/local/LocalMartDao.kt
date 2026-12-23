package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocalMartDao {

    // Categories
    @Query("SELECT * FROM cached_categories ORDER BY sortOrder ASC")
    fun observeCategories(): Flow<List<CachedCategoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(items: List<CachedCategoryEntity>)

    // Listings
    @Query("SELECT * FROM cached_listings WHERE status = 'active' ORDER BY createdAt DESC LIMIT 60")
    fun observeActiveListings(): Flow<List<CachedListingEntity>>

    @Query("SELECT * FROM cached_listings WHERE id = :id LIMIT 1")
    suspend fun getListingById(id: String): CachedListingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertListings(items: List<CachedListingEntity>)

    @Query("DELETE FROM cached_listings WHERE id = :id")
    suspend fun deleteListingById(id: String)

    // Favourites
    @Query("SELECT listingId FROM cached_favourites WHERE userId = :userId")
    fun observeFavouriteIds(userId: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavourites(items: List<CachedFavouriteEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavourite(item: CachedFavouriteEntity)

    @Query("DELETE FROM cached_favourites WHERE userId = :userId AND listingId = :listingId")
    suspend fun deleteFavourite(userId: String, listingId: String)

    @Query("DELETE FROM cached_favourites WHERE userId = :userId")
    suspend fun clearFavouritesForUser(userId: String)

    // Recently viewed
    @Query(
        """
        SELECT l.* FROM cached_listings l
        INNER JOIN recently_viewed r ON r.listingId = l.id
        WHERE l.status = 'active'
        ORDER BY r.viewedAtMs DESC
        LIMIT 12
        """
    )
    fun observeRecentlyViewed(): Flow<List<CachedListingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecentlyViewed(entry: RecentlyViewedEntity)

    @Query("DELETE FROM cached_listings WHERE cachedAtMs < :cutoffMs")
    suspend fun pruneOldListings(cutoffMs: Long)
}
