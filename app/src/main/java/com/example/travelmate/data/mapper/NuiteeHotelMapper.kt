package com.example.travelmate.data.mapper

import com.example.travelmate.domain.model.HotelDetails
import com.example.travelmate.domain.model.HotelRateQuote
import com.example.travelmate.domain.model.HotelReview
import com.example.travelmate.domain.model.HotelSummary

internal fun Map<String, Any?>.toHotelSummaries(): List<HotelSummary> =
    responseItems().mapNotNull { it.toHotelSummary() }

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
        amenities = payload.stringList("amenities", "facilities"),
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
        val retailRate = rate["retailRate"].asStringMap()
        val total = retailRate["total"].asMapList().firstOrNull()
        val cancellation = rate["cancellationPolicies"].asStringMap()
        val cancellationDeadline = cancellation["cancelPolicyInfos"].asMapList()
            .firstOrNull()?.string("cancelTime")
        val refundableTag = cancellation.string("refundableTag")
        HotelRateQuote(
            offerId = offerId,
            hotelId = hotelId,
            currency = total?.string("currency") ?: retailRate.string("currency") ?: rate.string("currency"),
            totalPrice = total?.number("amount") ?: retailRate.number("amount") ?: rate.number("price"),
            roomName = rate.string("roomName", "name"),
            boardType = rate.string("boardType"),
            refundable = rate["refundable"] as? Boolean ?: when (refundableTag) {
                "RFN" -> true
                "NRFN" -> false
                else -> null
            },
            cancellationDeadline = cancellationDeadline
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
        type = string("type", "hotelType", "typeName", "hotelTypeId"),
        rating = number("rating", "reviewScore", "starRating", "stars"),
        reviewCount = number("reviewCount", "reviewsCount")?.toInt(),
        imageUrl = imageUrls().firstOrNull(),
        latitude = number("latitude") ?: location.number("latitude", "lat"),
        longitude = number("longitude") ?: location.number("longitude", "lng", "lon")
    )
}

private fun Map<String, Any?>.responseItems(): List<Map<String, Any?>> =
    this["data"].asMapList().ifEmpty { this["hotels"].asMapList() }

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
    }.ifEmpty {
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
