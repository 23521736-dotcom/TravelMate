package com.example.travelmate.domain
import com.example.travelmate.domain.model.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
class StaySearchCriteriaTest {
    private fun criteria() = StaySearchCriteria(LocalDate.now().plusDays(7).toString(), LocalDate.now().plusDays(10).toString(), rooms = 2, adultsPerRoom = 3)
    @Test fun eachRoomHasRequestedOccupancy() {
        val request = criteria().rateSearch(listOf("lp1"))
        assertEquals(2, request.occupancies.size); assertTrue(request.occupancies.all { it.adults == 3 })
    }
    @Test fun childAgesArePreserved() { assertEquals(listOf(4, 10), criteria().copy(rooms = 1, childrenAges = listOf(4, 10)).rateSearch(listOf("lp1")).occupancies.single().childrenAges) }
    @Test(expected = IllegalArgumentException::class) fun ambiguousMultiRoomChildrenAreRejected() { criteria().copy(childrenAges = listOf(4)).rateSearch(listOf("lp1")) }
    @Test(expected = IllegalArgumentException::class) fun pastCheckinIsRejected() { criteria().copy(checkIn = LocalDate.now().minusDays(1).toString()).rateSearch(listOf("lp1")) }
    @Test(expected = IllegalArgumentException::class) fun checkoutBeforeCheckinIsRejected() { criteria().copy(checkOut = LocalDate.now().toString()).rateSearch(listOf("lp1")) }
}
