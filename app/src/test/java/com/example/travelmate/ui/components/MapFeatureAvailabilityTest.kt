package com.example.travelmate.ui.components

import org.junit.Assert.*
import org.junit.Test

class MapFeatureAvailabilityTest {
    @Test fun disabledFeatureNeverEnablesPaidActionsEvenWithKeys() {
        val availability = MapFeatureAvailability(false, true, true)
        assertFalse(availability.mapReady)
        assertFalse(availability.routingReady)
    }
    @Test fun missingKeysKeepMapAndRoutingDisabled() {
        val availability = MapFeatureAvailability(true, false, false)
        assertFalse(availability.mapReady)
        assertFalse(availability.routingReady)
    }
    @Test fun tilesOnlyAllowViewingWithoutPaidRestActions() {
        val availability = MapFeatureAvailability(true, false, true)
        assertTrue(availability.mapReady)
        assertFalse(availability.routingReady)
    }
    @Test fun restOnlyAllowsRoutingWithoutCreatingAMapView() {
        val availability = MapFeatureAvailability(true, true, false)
        assertFalse(availability.mapReady)
        assertTrue(availability.routingReady)
    }
    @Test fun bothKeysAllowMapAndRouting() {
        val availability = MapFeatureAvailability(true, true, true)
        assertTrue(availability.mapReady)
        assertTrue(availability.routingReady)
    }
}
