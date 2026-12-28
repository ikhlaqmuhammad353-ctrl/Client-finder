package com.clientfinder.app.data

import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ClientFinderApiQueryTest {
    @Test
    fun overpassQueryUsesSelectedCategoryAndExcludesWebsiteTags() {
        val query = ClientFinderApi().overpassQuery(
            ClientFinderApi.CityPoint(31.5204, 74.3587),
            "Restaurants & cafes"
        )

        assertTrue(query.contains("amenity"))
        assertTrue(query.contains("restaurant|cafe|fast_food"))
        assertTrue(query.contains("website"))
        assertTrue(query.contains("around:10000,31.5204,74.3587"))
    }

    @Test
    fun unsupportedCategoryIsRejectedInsteadOfSilentlySearchingAnotherType() {
        try {
            ClientFinderApi().overpassQuery(ClientFinderApi.CityPoint(0.0, 0.0), "unknown")
            fail("Unsupported categories should be rejected.")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message.orEmpty().contains("supported business category"))
        }
    }
}
