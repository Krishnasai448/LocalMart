package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_categories")
data class CachedCategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val slug: String,
    val iconName: String,
    val parentId: String?,
    val sortOrder: Int
)

@Entity(tableName = "cached_listings")
data class CachedListingEntity(
    @PrimaryKey val id: String,
    val sellerId: String,
    val sellerName: String,
    val sellerAvatar: String?,
    val sellerVerified: Boolean,
    val title: String,
    val description: String,
    val categoryId: String,
    val categoryName: String,
    val subcategoryId: String?,
    val price: Double,
    val condition: String,
    val brand: String?,
    val state: String,
    val city: String,
    val locality: String,
    val latitude: Double?,
    val longitude: Double?,
    val distanceKm: Double?,
    val isNegotiable: Boolean,
    val contactPreference: String,
    val status: String,
    val isFeatured: Boolean,
    val coverImageUrl: String?,
    val createdAt: String,
    val updatedAt: String,
    val cachedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_favourites")
data class CachedFavouriteEntity(
    @PrimaryKey val listingId: String,
    val userId: String,
    val addedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "recently_viewed")
data class RecentlyViewedEntity(
    @PrimaryKey val listingId: String,
    val viewedAtMs: Long = System.currentTimeMillis()
)
