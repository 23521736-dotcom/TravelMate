package com.example.travelmate.di

import com.example.travelmate.data.repository.DestinationRepositoryImpl
import com.example.travelmate.data.repository.NotificationRepositoryImpl
import com.example.travelmate.data.repository.TripRepositoryImpl
import com.example.travelmate.data.repository.ChatRepositoryImpl
import com.example.travelmate.data.repository.BudgetRepositoryImpl
import com.example.travelmate.data.repository.ReviewRepositoryImpl
import com.example.travelmate.data.repository.StayRepositoryImpl
import com.example.travelmate.data.repository.NuiteeHotelRepositoryImpl
import com.example.travelmate.domain.repository.DestinationRepository
import com.example.travelmate.domain.repository.NotificationRepository
import com.example.travelmate.domain.repository.TripRepository
import com.example.travelmate.domain.repository.ChatRepository
import com.example.travelmate.domain.repository.BudgetRepository
import com.example.travelmate.domain.repository.ReviewRepository
import com.example.travelmate.domain.repository.StayRepository
import com.example.travelmate.domain.repository.HotelRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds @Singleton
    abstract fun bindSyncStatus(repository: com.example.travelmate.data.repository.RoomSyncStatusRepository): com.example.travelmate.domain.repository.SyncStatusRepository

    @Binds @Singleton
    abstract fun bindSearchHistory(store: com.example.travelmate.data.local.PreferenceDataStore): com.example.travelmate.domain.repository.SearchHistoryRepository


    @Binds
    @Singleton
    abstract fun bindMediaRepository(implementation: com.example.travelmate.data.repository.FirestoreMediaRepository): com.example.travelmate.domain.repository.MediaRepository

    @Binds
    @Singleton
    abstract fun bindDestinationRepository(
        destinationRepositoryImpl: DestinationRepositoryImpl
    ): DestinationRepository

    @Binds
    @Singleton
    abstract fun bindTripRepository(
        tripRepositoryImpl: TripRepositoryImpl
    ): TripRepository

    @Binds
    @Singleton
    abstract fun bindNotificationRepository(
        notificationRepositoryImpl: NotificationRepositoryImpl
    ): NotificationRepository

    @Binds
    @Singleton
    abstract fun bindChatRepository(
        chatRepositoryImpl: ChatRepositoryImpl
    ): ChatRepository

    @Binds
    @Singleton
    abstract fun bindBudgetRepository(
        budgetRepositoryImpl: BudgetRepositoryImpl
    ): BudgetRepository

    @Binds
    @Singleton
    abstract fun bindReviewRepository(
        reviewRepositoryImpl: ReviewRepositoryImpl
    ): ReviewRepository

    @Binds
    @Singleton
    abstract fun bindStayRepository(stayRepositoryImpl: StayRepositoryImpl): StayRepository

    @Binds
    @Singleton
    abstract fun bindHotelRepository(hotelRepositoryImpl: NuiteeHotelRepositoryImpl): HotelRepository

    @Binds
    @Singleton
    abstract fun bindGeoapifyRepository(
        geoapifyRepositoryImpl: com.example.travelmate.data.repository.GeoapifyRepositoryImpl
    ): com.example.travelmate.domain.repository.GeoapifyRepository
}
