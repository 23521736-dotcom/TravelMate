package com.example.travelmate.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {
    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE trips ADD COLUMN mutationId TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE trips ADD COLUMN mutationBase TEXT")
            db.execSQL("ALTER TABLE expenses ADD COLUMN mutationId TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE expenses ADD COLUMN pendingActorUid TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE expenses ADD COLUMN cachedForUserId TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE expenses ADD COLUMN mutationBase TEXT")
            db.execSQL("UPDATE expenses SET cachedForUserId = userId, pendingActorUid = userId")
        }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL("ALTER TABLE trips ADD COLUMN destinationProvince TEXT NOT NULL DEFAULT ''")
            database.execSQL("ALTER TABLE trips ADD COLUMN destinationLatitude REAL")
            database.execSQL("ALTER TABLE trips ADD COLUMN destinationLongitude REAL")
            database.execSQL("ALTER TABLE destinations ADD COLUMN province TEXT NOT NULL DEFAULT ''")
        }
    }


    /** Version 2 contained only the destination cache. */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(database: SupportSQLiteDatabase) {
            createDestinationsTable(database, "destinations_v3", includeOfflineFlag = false)
            database.execSQL(
                """INSERT INTO destinations_v3 (
                    id, name, location, country, description, rating, reviewCount,
                    categoryTags, imageUrls, coverImage, isUnesco, priceLevel,
                    latitude, longitude, isPromoted, avgPricePerDay, cacheTimestamp,
                    wikiDescription, wikiArticleUrl, wikiLastUpdated
                ) SELECT
                    id, name, location, country, description, rating, reviewCount,
                    categoryTags, imageUrls, coverImage, isUnesco, priceLevel,
                    latitude, longitude, isPromoted, avgPricePerDay, cacheTimestamp,
                    NULL, NULL, 0
                FROM destinations""".trimIndent()
            )
            replaceDestinationsTable(database, "destinations_v3")
            database.execSQL(
                """CREATE TABLE IF NOT EXISTS weather_forecasts (
                    destinationId TEXT NOT NULL,
                    currentTemp REAL NOT NULL,
                    currentWeatherCode INTEGER NOT NULL,
                    humidity INTEGER NOT NULL,
                    forecastDays TEXT NOT NULL,
                    lastUpdated INTEGER NOT NULL,
                    PRIMARY KEY(destinationId)
                )""".trimIndent()
            )
        }
    }

    /** Adds the offline outbox tables while preserving the existing caches. */
    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(database: SupportSQLiteDatabase) {
            // Rebuild instead of ALTER so databases created directly at v4 and
            // databases migrated from v3 have identical Room column defaults.
            createDestinationsTable(database, "destinations_v4", includeOfflineFlag = true)
            database.execSQL(
                """INSERT INTO destinations_v4 (
                    id, name, location, country, description, rating, reviewCount,
                    categoryTags, imageUrls, coverImage, isUnesco, priceLevel,
                    latitude, longitude, isPromoted, avgPricePerDay, cacheTimestamp,
                    wikiDescription, wikiArticleUrl, wikiLastUpdated, isSavedOffline
                ) SELECT
                    id, name, location, country, description, rating, reviewCount,
                    categoryTags, imageUrls, coverImage, isUnesco, priceLevel,
                    latitude, longitude, isPromoted, avgPricePerDay, cacheTimestamp,
                    wikiDescription, wikiArticleUrl, wikiLastUpdated, 0
                FROM destinations""".trimIndent()
            )
            replaceDestinationsTable(database, "destinations_v4")

            database.execSQL(
                """CREATE TABLE IF NOT EXISTS trips (
                    id TEXT NOT NULL,
                    userId TEXT NOT NULL,
                    name TEXT NOT NULL,
                    destination TEXT NOT NULL,
                    destinationId TEXT NOT NULL,
                    description TEXT NOT NULL,
                    startDate INTEGER NOT NULL,
                    endDate INTEGER NOT NULL,
                    durationDays INTEGER NOT NULL,
                    budgetAmount REAL NOT NULL,
                    budgetLevel TEXT NOT NULL,
                    currency TEXT NOT NULL,
                    status TEXT NOT NULL,
                    coverImageUrl TEXT NOT NULL,
                    galleryUrls TEXT NOT NULL,
                    itinerary TEXT NOT NULL,
                    visibility TEXT NOT NULL,
                    shareToken TEXT NOT NULL,
                    inviteCode TEXT NOT NULL,
                    createdAt INTEGER NOT NULL,
                    syncStatus TEXT NOT NULL,
                    PRIMARY KEY(id)
                )""".trimIndent()
            )
            database.execSQL(
                """CREATE TABLE IF NOT EXISTS reviews (
                    id TEXT NOT NULL,
                    destinationId TEXT NOT NULL,
                    userId TEXT NOT NULL,
                    userName TEXT NOT NULL,
                    userPhotoUrl TEXT,
                    rating REAL NOT NULL,
                    comment TEXT NOT NULL,
                    imageUrls TEXT NOT NULL,
                    destinationName TEXT NOT NULL,
                    destinationImage TEXT NOT NULL,
                    createdAt INTEGER NOT NULL,
                    syncStatus TEXT NOT NULL,
                    localImageUris TEXT NOT NULL,
                    PRIMARY KEY(id)
                )""".trimIndent()
            )
            database.execSQL(
                """CREATE TABLE IF NOT EXISTS expenses (
                    id TEXT NOT NULL,
                    userId TEXT NOT NULL,
                    tripId TEXT NOT NULL,
                    amount REAL NOT NULL,
                    currency TEXT NOT NULL,
                    category TEXT NOT NULL,
                    description TEXT NOT NULL,
                    date INTEGER NOT NULL,
                    activityId TEXT,
                    syncStatus TEXT NOT NULL,
                    PRIMARY KEY(id)
                )""".trimIndent()
            )
        }
    }

    /** Version 5 scopes cached trips to the account that fetched them. */
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(database: SupportSQLiteDatabase) {
            database.execSQL(
                "ALTER TABLE trips ADD COLUMN cachedForUserId TEXT NOT NULL DEFAULT ''"
            )
            database.execSQL(
                "UPDATE trips SET cachedForUserId = userId WHERE cachedForUserId = ''"
            )
        }
    }

    /**
     * Normalizes the v5 destination schema. Some v5 builds created
     * isSavedOffline with DEFAULT 0 while later v5 builds expected no default.
     */
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(database: SupportSQLiteDatabase) {
            createDestinationsTable(database, "destinations_v6", includeOfflineFlag = true)
            database.execSQL(
                """INSERT INTO destinations_v6 (
                    id, name, location, country, description, rating, reviewCount,
                    categoryTags, imageUrls, coverImage, isUnesco, priceLevel,
                    latitude, longitude, isPromoted, avgPricePerDay, cacheTimestamp,
                    wikiDescription, wikiArticleUrl, wikiLastUpdated, isSavedOffline
                ) SELECT
                    id, name, location, country, description, rating, reviewCount,
                    categoryTags, imageUrls, coverImage, isUnesco, priceLevel,
                    latitude, longitude, isPromoted, avgPricePerDay, cacheTimestamp,
                    wikiDescription, wikiArticleUrl, wikiLastUpdated, isSavedOffline
                FROM destinations""".trimIndent()
            )
            replaceDestinationsTable(database, "destinations_v6")
        }
    }

    private fun createDestinationsTable(
        database: SupportSQLiteDatabase,
        tableName: String,
        includeOfflineFlag: Boolean
    ) {
        val offlineColumn = if (includeOfflineFlag) ", isSavedOffline INTEGER NOT NULL" else ""
        database.execSQL(
            """CREATE TABLE $tableName (
                id TEXT NOT NULL,
                name TEXT NOT NULL,
                location TEXT NOT NULL,
                country TEXT NOT NULL,
                description TEXT NOT NULL,
                rating REAL NOT NULL,
                reviewCount INTEGER NOT NULL,
                categoryTags TEXT NOT NULL,
                imageUrls TEXT NOT NULL,
                coverImage TEXT,
                isUnesco INTEGER NOT NULL,
                priceLevel INTEGER NOT NULL,
                latitude REAL NOT NULL,
                longitude REAL NOT NULL,
                isPromoted INTEGER NOT NULL,
                avgPricePerDay REAL NOT NULL,
                cacheTimestamp INTEGER NOT NULL,
                wikiDescription TEXT,
                wikiArticleUrl TEXT,
                wikiLastUpdated INTEGER NOT NULL
                $offlineColumn,
                PRIMARY KEY(id)
            )""".trimIndent()
        )
    }

    private fun replaceDestinationsTable(database: SupportSQLiteDatabase, replacement: String) {
        database.execSQL("DROP TABLE destinations")
        database.execSQL("ALTER TABLE $replacement RENAME TO destinations")
    }
}
