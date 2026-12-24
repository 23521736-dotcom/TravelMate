package com.example.travelmate.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    private data class Fixture(
        val label: String,
        val version: Int,
        val legacyV5Default: Boolean = false
    )

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseNames = mutableListOf<String>()

    @After
    fun cleanUp() {
        databaseNames.forEach(context::deleteDatabase)
    }

    @Test
    fun migrateVersions2Through7To8_preservesDataAndValidatesSchema() {
        val fixtures = listOf(
            Fixture("v2", 2),
            Fixture("v3", 3),
            Fixture("v4", 4),
            Fixture("v5_current", 5),
            Fixture("v6", 6),
            Fixture("v7", 7),
            Fixture("v5_legacy_default", 5, legacyV5Default = true)
        )

        fixtures.forEach { fixture ->
            val name = "migration_${fixture.label}_to_6.db"
            databaseNames += name
            createDatabase(name, fixture.version, fixture.legacyV5Default)

            val room = Room.databaseBuilder(context, AppDatabase::class.java, name)
                .addMigrations(
                    DatabaseMigrations.MIGRATION_2_3,
                    DatabaseMigrations.MIGRATION_3_4,
                    DatabaseMigrations.MIGRATION_4_5,
                    DatabaseMigrations.MIGRATION_5_6,
                    DatabaseMigrations.MIGRATION_6_7,
                    DatabaseMigrations.MIGRATION_7_8
                )
                .allowMainThreadQueries()
                .build()

            val database = room.openHelper.writableDatabase
            assertEquals(8, database.query("PRAGMA user_version").use { cursor ->
                cursor.moveToFirst()
                cursor.getInt(0)
            })
            assertDestinationPreserved(database, expectedSavedOffline = fixture.version >= 4)
            assertRequiredTablesExist(database)
            if (fixture.version >= 4) assertTripOwnerCachePreserved(database)
        }
    }

    private fun createDatabase(name: String, targetVersion: Int, legacyV5Default: Boolean) {
        context.deleteDatabase(name)
        val configuration = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    createVersion2Schema(db)
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()

        FrameworkSQLiteOpenHelperFactory().create(configuration).use { helper ->
            val database = helper.writableDatabase
            insertDestination(database)

            if (targetVersion >= 3) DatabaseMigrations.MIGRATION_2_3.migrate(database)
            if (targetVersion >= 4) {
                DatabaseMigrations.MIGRATION_3_4.migrate(database)
                database.execSQL(
                    "UPDATE destinations SET isSavedOffline = 1 WHERE id = 'destination-1'"
                )
                insertVersion4Trip(database)
            }
            if (targetVersion >= 5) DatabaseMigrations.MIGRATION_4_5.migrate(database)
            if (legacyV5Default) rebuildDestinationsWithLegacyDefault(database)
            if (targetVersion >= 6) DatabaseMigrations.MIGRATION_5_6.migrate(database)
            if (targetVersion >= 7) DatabaseMigrations.MIGRATION_6_7.migrate(database)
            database.execSQL("PRAGMA user_version = $targetVersion")
        }
    }

    private fun rebuildDestinationsWithLegacyDefault(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE destinations RENAME TO destinations_v5_source")
        database.execSQL(
            """CREATE TABLE destinations (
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
                wikiLastUpdated INTEGER NOT NULL,
                isSavedOffline INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(id)
            )""".trimIndent()
        )
        database.execSQL(
            """INSERT INTO destinations (
                id, name, location, country, description, rating, reviewCount,
                categoryTags, imageUrls, coverImage, isUnesco, priceLevel,
                latitude, longitude, isPromoted, avgPricePerDay, cacheTimestamp,
                wikiDescription, wikiArticleUrl, wikiLastUpdated, isSavedOffline
            ) SELECT
                id, name, location, country, description, rating, reviewCount,
                categoryTags, imageUrls, coverImage, isUnesco, priceLevel,
                latitude, longitude, isPromoted, avgPricePerDay, cacheTimestamp,
                wikiDescription, wikiArticleUrl, wikiLastUpdated, isSavedOffline
            FROM destinations_v5_source""".trimIndent()
        )
        database.execSQL("DROP TABLE destinations_v5_source")
    }

    private fun createVersion2Schema(database: SupportSQLiteDatabase) {
        database.execSQL(
            """CREATE TABLE destinations (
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
                PRIMARY KEY(id)
            )""".trimIndent()
        )
    }

    private fun insertDestination(database: SupportSQLiteDatabase) {
        database.execSQL(
            """INSERT INTO destinations (
                id, name, location, country, description, rating, reviewCount,
                categoryTags, imageUrls, coverImage, isUnesco, priceLevel,
                latitude, longitude, isPromoted, avgPricePerDay, cacheTimestamp
            ) VALUES (
                'destination-1', 'Ha Noi', 'Ha Noi', 'Viet Nam', 'Test destination',
                4.5, 10, '[]', '[]', NULL, 0, 2, 21.0, 105.8, 0, 100.0, 1
            )""".trimIndent()
        )
    }

    private fun insertVersion4Trip(database: SupportSQLiteDatabase) {
        database.execSQL(
            """INSERT INTO trips (
                id, userId, name, destination, destinationId, description,
                startDate, endDate, durationDays, budgetAmount, budgetLevel,
                currency, status, coverImageUrl, galleryUrls, itinerary,
                visibility, shareToken, inviteCode, createdAt, syncStatus
            ) VALUES (
                'trip-1', 'owner-1', 'Offline trip', 'Ha Noi', 'destination-1', '',
                1, 2, 2, 100.0, 'MEDIUM', 'VND', 'PLANNING', '', '[]', '[]',
                'PRIVATE', 'token', 'code', 1, 'SYNCED'
            )""".trimIndent()
        )
    }

    private fun assertDestinationPreserved(
        database: SupportSQLiteDatabase,
        expectedSavedOffline: Boolean
    ) {
        database.query(
            "SELECT name, wikiLastUpdated, isSavedOffline " +
                "FROM destinations WHERE id = 'destination-1'"
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Ha Noi", cursor.getString(0))
            assertEquals(0L, cursor.getLong(1))
            assertEquals(if (expectedSavedOffline) 1 else 0, cursor.getInt(2))
        }
    }

    private fun assertRequiredTablesExist(database: SupportSQLiteDatabase) {
        val required = setOf("destinations", "weather_forecasts", "trips", "reviews", "expenses")
        database.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
            val actual = buildSet {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
            assertTrue(actual.containsAll(required))
        }
    }

    private fun assertTripOwnerCachePreserved(database: SupportSQLiteDatabase) {
        database.query("SELECT cachedForUserId FROM trips WHERE id = 'trip-1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("owner-1", cursor.getString(0))
        }
    }
}
