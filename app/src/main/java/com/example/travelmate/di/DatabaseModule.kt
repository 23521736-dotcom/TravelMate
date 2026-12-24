package com.example.travelmate.di

import android.content.Context
import androidx.room.Room
import com.example.travelmate.data.local.AppDatabase
import com.example.travelmate.data.local.DestinationDao
import com.example.travelmate.data.local.DatabaseMigrations
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "travelmate_db"
        ).addMigrations(
            DatabaseMigrations.MIGRATION_2_3,
            DatabaseMigrations.MIGRATION_3_4,
            DatabaseMigrations.MIGRATION_4_5,
            DatabaseMigrations.MIGRATION_5_6,
            DatabaseMigrations.MIGRATION_6_7,
            DatabaseMigrations.MIGRATION_7_8
        ).build()
    }

    @Provides
    @Singleton
    fun provideDestinationDao(appDatabase: AppDatabase): DestinationDao {
        return appDatabase.destinationDao()
    }

    @Provides
    @Singleton
    fun provideWeatherDao(appDatabase: AppDatabase): com.example.travelmate.data.local.WeatherDao {
        return appDatabase.weatherDao()
    }

    @Provides
    @Singleton
    fun provideTripDao(appDatabase: AppDatabase): com.example.travelmate.data.local.TripDao {
        return appDatabase.tripDao()
    }

    @Provides
    @Singleton
    fun provideReviewDao(appDatabase: AppDatabase): com.example.travelmate.data.local.ReviewDao {
        return appDatabase.reviewDao()
    }

    @Provides
    @Singleton
    fun provideExpenseDao(appDatabase: AppDatabase): com.example.travelmate.data.local.ExpenseDao {
        return appDatabase.expenseDao()
    }
}
