package com.example.travelmate.data.remote

import com.example.travelmate.data.mapper.*
import com.example.travelmate.di.NetworkModule
import com.example.travelmate.domain.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDate

/** Explicit opt-in; reads real sandbox data and consumes provider quota. Never books. */
class HotelGatewayLiveTest {
    @Test fun realGatewayReturnsHotelsDetailsReviewsAndRateResponses() = runBlocking {
        assumeTrue(System.getenv("HOTEL_LIVE") == "true")
        // Trust the Windows certificate store used by this development machine, including its
        // installed HTTPS inspection CA. Certificate and hostname verification remain enabled.
        System.setProperty("javax.net.ssl.trustStoreType", "Windows-ROOT")
        System.setProperty("javax.net.ssl.trustStore", "NUL")
        val client = NuiteeEdgeClient(NetworkModule.provideNuiteeGatewayRetrofit(NetworkModule.provideJson()))
        val page = client.searchHotels(21.0359, 105.8336, 3, 3, 0).toHotelPage(0, 3)
        assertTrue(page.items.isNotEmpty())
        assertEquals(3, page.nextOffset)
        assertTrue(page.items.all { it.latitude != null && it.longitude != null && !it.imageUrl.isNullOrBlank() })
        val detail = client.hotelDetail(page.items.first().id).toHotelDetails(page.items.first().id)
        assertEquals(page.items.first().id, detail.hotel.id)
        assertTrue(detail.imageUrls.isNotEmpty())
        assertTrue(client.hotelReviews(page.items.first().id).toHotelReviews().isNotEmpty())
        val request = StaySearchCriteria(LocalDate.now().plusDays(30).toString(), LocalDate.now().plusDays(32).toString(), currency = "USD").rateSearch(page.items.map { it.id })
        val offers = client.hotelRates(request).toHotelRateQuotes()
        assertTrue(offers.isNotEmpty())
        assertTrue(offers.any { it.totalPrice != null && it.totalPrice!! > 0 && it.currency == "USD" })
    }
}
