package com.example.travelmate.domain.model

private val isoCountryCode = Regex("^[A-Za-z]{2}$")
private val isoDate = Regex("^\\d{4}-\\d{2}-\\d{2}$")
private val isoCurrency = Regex("^[A-Z]{3}$")

sealed interface HotelSearchQuery {
    val limit: Int

    data class Nearby(
        val latitude: Double,
        val longitude: Double,
        val radiusKm: Int = 3,
        override val limit: Int = 20,
        val offset: Int = 0
    ) : HotelSearchQuery {
        init {
            require(latitude in -90.0..90.0 && longitude in -180.0..180.0)
            require(radiusKm in 1..50 && limit in 1..50)
            require(offset >= 0)
        }
    }

    data class City(
        val city: String,
        val countryCode: String,
        override val limit: Int = 20,
        val offset: Int = 0
    ) : HotelSearchQuery {
        init {
            require(city.isNotBlank())
            require(isoCountryCode.matches(countryCode))
            require(limit in 1..50)
            require(offset >= 0)
        }
    }
}

data class HotelSummary(
    val id: String,
    val name: String,
    val address: String = "",
    val type: String? = null,
    val rating: Double? = null,
    val reviewCount: Int? = null,
    val imageUrl: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val starRating: Double? = null,
    val amenities: List<String> = emptyList()
)

data class HotelSearchPage(val items: List<HotelSummary>, val nextOffset: Int, val hasMore: Boolean)

data class StaySearchCriteria(val checkIn: String, val checkOut: String, val rooms: Int = 1,
    val adultsPerRoom: Int = 2, val childrenAges: List<Int> = emptyList(), val currency: String = "VND") {
    fun rateSearch(ids: List<String>): HotelRateSearch {
        require(java.time.LocalDate.parse(checkIn) >= java.time.LocalDate.now()) { "Ngày nhận phòng phải từ hôm nay trở đi." }
        require(java.time.LocalDate.parse(checkOut) > java.time.LocalDate.parse(checkIn)) { "Ngày trả phòng phải sau ngày nhận phòng." }
        require(rooms in 1..8 && adultsPerRoom in 1..8)
        require(rooms * adultsPerRoom + childrenAges.size <= 32) { "Chuyến đi hỗ trợ tối đa 32 khách cho một chỗ ở." }
        require(childrenAges.size <= 8 && childrenAges.all { it in 0..17 }) { "Tuổi trẻ em phải từ 0 đến 17." }
        require(rooms == 1 || childrenAges.isEmpty()) { "Có trẻ em: chọn một phòng để tránh tự phân bổ sai khách." }
        return HotelRateSearch(ids, checkIn, checkOut, currency, "VN", List(rooms) { HotelOccupancy(adultsPerRoom, childrenAges) })
    }
}

data class HotelDetails(
    val hotel: HotelSummary,
    val description: String? = null,
    val phone: String? = null,
    val website: String? = null,
    val amenities: List<String> = emptyList(),
    val imageUrls: List<String> = emptyList()
)

data class HotelReview(
    val author: String? = null,
    val score: Double? = null,
    val title: String? = null,
    val positive: String? = null,
    val negative: String? = null,
    val language: String? = null,
    val source: String? = null,
    val publishedAt: String? = null
)

data class HotelOccupancy(
    val adults: Int,
    val childrenAges: List<Int> = emptyList()
) {
    init {
        require(adults in 1..8)
        require(childrenAges.all { it in 0..17 })
    }
}

data class HotelRateSearch(
    val hotelIds: List<String>,
    val checkIn: String,
    val checkOut: String,
    val currency: String,
    val guestNationality: String,
    val occupancies: List<HotelOccupancy>,
    val sessionId: String? = null
) {
    init {
        require(hotelIds.size in 1..20 && hotelIds.all { it.isNotBlank() })
        require(isoDate.matches(checkIn) && isoDate.matches(checkOut) && checkOut > checkIn)
        require(isoCurrency.matches(currency))
        require(isoCountryCode.matches(guestNationality))
        require(occupancies.size in 1..8)
    }
}

data class HotelRateQuote(
    val offerId: String,
    val hotelId: String,
    val currency: String? = null,
    val totalPrice: Double? = null,
    val roomName: String? = null,
    val boardType: String? = null,
    val refundable: Boolean? = null,
    val cancellationDeadline: String? = null
)
