package com.example

import com.example.data.models.DistanceFilter
import com.example.data.models.ListingCondition
import com.example.data.models.ListingStatus
import com.example.data.models.SearchFilters
import com.example.utils.FormatUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMartUnitTest {

    @Test
    fun formatPrice_formatsZeroAsFreeAndPositiveInr() {
        assertEquals("Free", FormatUtils.formatPrice(0.0))
        val formatted = FormatUtils.formatPrice(12500.0)
        assertTrue("Expected formatted price to contain 12,500 or 12500, got $formatted", formatted.contains("12,500") || formatted.contains("12500"))
    }

    @Test
    fun haversineKm_calculatesAccurateDistance() {
        // Hyderabad (17.3850, 78.4867) to Secunderabad (17.4399, 78.4983) ~6.2 km
        val km = FormatUtils.haversineKm(17.3850, 78.4867, 17.4399, 78.4983)
        assertTrue("Expected ~6.2 km, got $km", km in 5.5..7.0)
        assertEquals(0.0, FormatUtils.haversineKm(17.0, 78.0, 17.0, 78.0), 0.001)
    }

    @Test
    fun formatDistance_formatsMetersAndKilometers() {
        assertNull(FormatUtils.formatDistance(null))
        assertEquals("500 m away", FormatUtils.formatDistance(0.5))
        assertEquals("3.4 km away", FormatUtils.formatDistance(3.4))
        assertEquals("18 km away", FormatUtils.formatDistance(18.7))
    }

    @Test
    fun emailAndUrlValidation_rejectInvalidInputs() {
        assertTrue(FormatUtils.isValidEmail("neighbor@example.com"))
        assertFalse(FormatUtils.isValidEmail("not-an-email"))
        assertFalse(FormatUtils.isValidEmail("a@b"))
        assertTrue(FormatUtils.isSafeHttpsUrl("https://example.supabase.co/img.webp"))
        assertFalse(FormatUtils.isSafeHttpsUrl("http://insecure.example.com/img.jpg"))
        assertFalse(FormatUtils.isSafeHttpsUrl("javascript:alert(1)"))
    }

    @Test
    fun searchFilters_countsActiveFiltersCorrectly() {
        assertEquals(0, SearchFilters().activeFilterCount)
        val filtered = SearchFilters(
            categoryId = "cat-1",
            condition = ListingCondition.LIKE_NEW,
            minPrice = 500.0,
            distance = DistanceFilter.KM_10,
            negotiableOnly = true
        )
        assertEquals(5, filtered.activeFilterCount)
    }

    @Test
    fun enumParsing_fallsBackSafely() {
        assertEquals(ListingCondition.LIKE_NEW, ListingCondition.fromApi("like_new"))
        assertEquals(ListingCondition.GOOD, ListingCondition.fromApi("unknown_value"))
        assertEquals(ListingStatus.SOLD, ListingStatus.fromApi("sold"))
        assertEquals(ListingStatus.ACTIVE, ListingStatus.fromApi(null))
        assertNotNull(FormatUtils.formatRelativeDate("2026-12-20T10:00:00Z"))
    }
}
