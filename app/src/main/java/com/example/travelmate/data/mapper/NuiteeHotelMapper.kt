package com.example.travelmate.data.mapper

import com.example.travelmate.domain.model.HotelDetails
import com.example.travelmate.domain.model.HotelRateQuote
import com.example.travelmate.domain.model.HotelReview
import com.example.travelmate.domain.model.HotelSummary

internal fun Map<String, Any?>.toHotelSummaries(): List<HotelSummary> {
    val rows = responseItems()
    val hotels = rows.mapNotNull { it.toHotelSummary() }
    if (rows.isNotEmpty() && hotels.isEmpty()) throw com.example.travelmate.domain.model.HotelServiceException(com.example.travelmate.domain.model.HotelFailure.INVALID_RESPONSE)
    return hotels
}

internal fun Map<String, Any?>.toHotelPage(offset: Int, limit: Int): com.example.travelmate.domain.model.HotelSearchPage {
    val rawCount = responseItems().size
    return com.example.travelmate.domain.model.HotelSearchPage(toHotelSummaries(), offset + rawCount, rawCount >= limit)
}

internal fun Map<String, Any?>.toHotelDetails(requestedId: String): HotelDetails {
    val payload = (this["data"].asStringMap().takeIf { it.isNotEmpty() }
        ?: this["data"].asMapList().firstOrNull()
        ?: this)
    val hotel = payload.toHotelSummary(requestedId)
        ?: throw IllegalStateException("Nuitee returned an invalid hotel response.")
    return HotelDetails(
        hotel = hotel,
        description = payload.string("description", "hotelDescription"),
        phone = payload.string("phone", "phoneNumber"),
        website = payload.string("website", "websiteUrl"),
        amenities = payload.stringList("amenities", "facilities", "hotelFacilities"),
        imageUrls = payload.imageUrls()
    )
}

internal fun Map<String, Any?>.toHotelReviews(): List<HotelReview> = responseItems().map { review ->
    HotelReview(
        author = review.string("name", "author"),
        score = review.number("averageScore", "score", "rating"),
        title = review.string("headline", "title"),
        positive = review.string("pros", "positive"),
        negative = review.string("cons", "negative"),
        language = review.string("language"),
        source = review.string("source"),
        publishedAt = review.string("date", "publishedAt")
    )
}

internal fun Map<String, Any?>.toHotelRateQuotes(): List<HotelRateQuote> = responseItems().flatMap { hotel ->
    val hotelId = hotel.string("hotelId", "id") ?: return@flatMap emptyList()
    hotel.findRateOffers().mapNotNull { rate ->
        val offerId = rate.string("offerId") ?: return@mapNotNull null
        val children = rate["rates"].asMapList().ifEmpty { listOf(rate) }
        val totals = children.map { child ->
            val retail = child["retailRate"].asStringMap()
            retail["total"].asMapList().firstOrNull() ?: retail["total"].asStringMap().takeIf { it.isNotEmpty() }
        }
        val currencies = totals.mapNotNull { it?.string("currency") }.distinct()
        val amounts = totals.mapNotNull { it?.number("amount")?.takeIf { amount -> amount.isFinite() && amount >= 0 } }
        val offerTotal = rate["offerRetailRate"].asStringMap()
        val offerAmount = offerTotal.number("amount")?.takeIf { it.isFinite() && it >= 0 }
        val offerCurrency = offerTotal.string("currency")
        val cancellation = children.first()["cancellationPolicies"].asStringMap()
        val policy = cancellation["cancelPolicyInfos"].asMapList().firstOrNull()
        val cancellationDeadline = policy?.string("cancelTime")?.let { time -> listOfNotNull(time, policy.string("timezone")).joinToString(" ") }
        HotelRateQuote(
            offerId = offerId,
            hotelId = hotelId,
            currency = if (offerAmount != null && offerCurrency != null) offerCurrency else currencies.singleOrNull(),
            totalPrice = if (offerAmount != null && offerCurrency != null) offerAmount else if (amounts.size == children.size && currencies.size == 1) amounts.sum() else null,
            roomName = children.mapNotNull { it.string("roomName", "name") }.joinToString(" + ").ifBlank { null },
            boardType = children.mapNotNull { it.string("boardType") }.distinct().joinToString(" / ").ifBlank { null },
            refundable = children.map { child -> child["refundable"] as? Boolean ?: when (child["cancellationPolicies"].asStringMap().string("refundableTag")) { "RFN" -> true; "NRFN" -> false; else -> null } }.let { flags -> when { flags.any { it == false } -> false; flags.all { it == true } -> true; else -> null } },
            cancellationDeadline = cancellationDeadline.takeIf { children.size == 1 }
        )
    }
}

private fun Map<String, Any?>.toHotelSummary(fallbackId: String? = null): HotelSummary? {
    val location = this["location"].asStringMap()
    val id = string("id", "hotelId") ?: fallbackId ?: return null
    val name = string("name", "hotelName") ?: return null
    return HotelSummary(
        id = id,
        name = name,
        address = string("address", "addressLine1") ?: location.string("address", "addressLine1") ?: "",
        type = string("type", "hotelType", "typeName")?.takeUnless { it.all(Char::isDigit) }
            ?: when ((number("hotelTypeId") ?: string("hotelTypeId")?.toDoubleOrNull())?.toInt()) {
                201 -> "Apartment"; 203 -> "Hostel"; 204 -> "Hotel"; 206 -> "Resort"; 208 -> "Bed and breakfast"
                213 -> "Villa"; 216 -> "Guest house"; 219 -> "Aparthotel"; 220 -> "Holiday home"; 222 -> "Homestay"
                else -> null
            },
        rating = number("rating", "reviewScore")?.takeIf { it.isFinite() && it in 0.0..10.0 },
        starRating = number("starRating", "stars")?.takeIf { it.isFinite() && it in 1.0..5.0 },
        amenities = stringList("amenities", "facilities", "hotelFacilities"),
        reviewCount = number("reviewCount", "reviewsCount")?.toInt(),
        imageUrl = imageUrls().firstOrNull(),
        latitude = number("latitude") ?: location.number("latitude", "lat"),
        longitude = number("longitude") ?: location.number("longitude", "lng", "lon")
    )
}

private fun Map<String, Any?>.responseItems(): List<Map<String, Any?>> {
    if (this["error"] != null) throw com.example.travelmate.domain.model.HotelServiceException(com.example.travelmate.domain.model.HotelFailure.PROVIDER)
    val list = (this["data"] ?: this["hotels"]) as? List<*>
        ?: throw com.example.travelmate.domain.model.HotelServiceException(com.example.travelmate.domain.model.HotelFailure.INVALID_RESPONSE)
    return list.map { value -> value.asStringMap().also { if (it.isEmpty()) throw com.example.travelmate.domain.model.HotelServiceException(com.example.travelmate.domain.model.HotelFailure.INVALID_RESPONSE) } }
}

private fun Map<String, Any?>.findRateOffers(): List<Map<String, Any?>> {
    val offers = mutableListOf<Map<String, Any?>>()
    fun visit(value: Any?) {
        when (value) {
            is Map<*, *> -> {
                val map = value.asStringMap()
                if (map.containsKey("offerId")) offers += map else map.values.forEach(::visit)
            }
            is List<*> -> value.forEach(::visit)
        }
    }
    visit(this)
    return offers
}

private fun Map<String, Any?>.imageUrls(): List<String> =
    stringList("images", "imageUrls").ifEmpty {
        this["images"].asMapList().mapNotNull { it.string("url", "imageUrl", "src") }
    }.ifEmpty { this["hotelImages"].asMapList().mapNotNull { it.string("urlHd", "url", "imageUrl") } }.ifEmpty {
        listOfNotNull(string("image", "imageUrl", "mainImage", "main_photo", "thumbnail"))
    }

private fun Map<String, Any?>.string(vararg names: String): String? = names.firstNotNullOfOrNull { name ->
    (this[name] as? String)?.trim()?.takeIf { it.isNotEmpty() }
}

private fun Map<String, Any?>.number(vararg names: String): Double? = names.firstNotNullOfOrNull { name ->
    when (val value = this[name]) {
        is Number -> value.toDouble()
        is String -> value.toDoubleOrNull()
        else -> null
    }
}

private fun Map<String, Any?>.stringList(vararg names: String): List<String> = names.firstNotNullOfOrNull { name ->
    (this[name] as? List<*>)?.mapNotNull { it as? String }?.map(String::trim)?.filter(String::isNotEmpty)
} ?: emptyList()

private fun Any?.asMapList(): List<Map<String, Any?>> =
    (this as? List<*>)?.mapNotNull { it.asStringMap().takeIf { map -> map.isNotEmpty() } } ?: emptyList()

private fun Any?.asStringMap(): Map<String, Any?> =
    (this as? Map<*, *>)?.entries?.mapNotNull { (key, value) -> (key as? String)?.let { it to value } }?.toMap() ?: emptyMap()
