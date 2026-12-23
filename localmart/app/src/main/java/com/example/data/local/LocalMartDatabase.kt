package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CachedCategoryEntity::class,
        CachedListingEntity::class,
        CachedFavouriteEntity::class,
        RecentlyViewedEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LocalMartDatabase : RoomDatabase() {
    abstract fun dao(): LocalMartDao

    companion object {
        @Volatile
        private var INSTANCE: LocalMartDatabase? = null

        fun getInstance(context: Context): LocalMartDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalMartDatabase::class.java,
                    "localmart_cache.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
