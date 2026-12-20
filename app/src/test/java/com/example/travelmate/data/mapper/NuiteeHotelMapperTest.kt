package com.example.travelmate.data.mapper

import com.example.travelmate.domain.model.HotelServiceException
import org.junit.Assert.*
import org.junit.Test

class NuiteeHotelMapperTest {
    private fun hotel() = mapOf("id" to "lp1", "name" to "Hotel", "rating" to 8.7, "starRating" to 4.0,
        "hotelImages" to listOf(mapOf("url" to "https://example.com/hotel.jpg")))
    @Test fun starsAndReviewsStaySeparateAndImagesAreMapped() {
        val result = mapOf("data" to listOf(hotel())).toHotelSummaries().single()
        assertEquals(8.7, result.rating!!, 0.0); assertEquals(4.0, result.starRating!!, 0.0)
        assertEquals("https://example.com/hotel.jpg", result.imageUrl)
    }
    @Test fun starsDoNotInventReviewScore() {
        val result = mapOf("data" to listOf(hotel() - "rating")).toHotelSummaries().single()
        assertNull(result.rating)
    }
    @Test(expected = HotelServiceException::class) fun wrongResponseIsNotEmptySearch() { emptyMap<String, Any?>().toHotelSummaries() }
    @Test(expected = HotelServiceException::class) fun providerErrorIsNotEmptySearch() { mapOf("error" to mapOf("code" to 2000)).toHotelSummaries() }
    @Test(expected = HotelServiceException::class) fun invalidRecordsAreNotEmptySearch() { mapOf("data" to listOf(mapOf("unknown" to 1))).toHotelSummaries() }
    @Test fun validEmptyListIsAnEmptySearch() { assertTrue(mapOf("data" to emptyList<Any>()).toHotelSummaries().isEmpty()) }
    @Test fun paginationUsesRawRowCount() {
        val page = mapOf("data" to listOf(hotel(), mapOf("unmapped" to 1))).toHotelPage(20, 2)
        assertEquals(22, page.nextOffset); assertTrue(page.hasMore); assertEquals(1, page.items.size)
    }
    private fun child(amount: Double, currency: String = "VND") = mapOf("name" to "Double", "retailRate" to mapOf("total" to listOf(mapOf("amount" to amount, "currency" to currency))))
    private fun offer(children: List<Map<String, Any?>>) = mapOf("data" to listOf(mapOf("hotelId" to "lp1", "roomTypes" to listOf(mapOf("offerId" to "offer1", "rates" to children)))))
    @Test fun multipleRoomsAreSummedWithinTheSameOffer() {
        val result = offer(listOf(child(100.0), child(200.0))).toHotelRateQuotes().single()
        assertEquals(300.0, result.totalPrice!!, 0.0); assertEquals("VND", result.currency)
    }
    @Test fun mixedCurrenciesAreNeverAddedTogether() { assertNull(offer(listOf(child(100.0), child(200.0, "USD"))).toHotelRateQuotes().single().totalPrice) }
    @Test fun missingRoomAmountDoesNotBecomePartialTotal() { assertNull(offer(listOf(child(100.0), mapOf("name" to "Missing"))).toHotelRateQuotes().single().totalPrice) }
}
