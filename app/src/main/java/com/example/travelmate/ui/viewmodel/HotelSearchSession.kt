package com.example.travelmate.ui.viewmodel

import com.example.travelmate.domain.model.StaySearchCriteria
import javax.inject.Inject
import javax.inject.Singleton

/** Search choices shared by search/detail/save screens, scoped by trip and bounded to this process. */
@Singleton
class HotelSearchSession @Inject constructor() {
    private val entries = LinkedHashMap<String, StaySearchCriteria>()
    @Synchronized fun get(tripId: String) = entries[tripId]
    @Synchronized fun put(tripId: String, criteria: StaySearchCriteria) {
        entries[tripId] = criteria
        while (entries.size > 16) entries.remove(entries.keys.first())
    }
}
