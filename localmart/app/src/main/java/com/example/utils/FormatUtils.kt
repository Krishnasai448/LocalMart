package com.example.utils

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object FormatUtils {
    private val inrFormat: NumberFormat by lazy {
        NumberFormat.getCurrencyInstance(Locale.Builder().setLanguage("en").setRegion("IN").build()).apply {
            maximumFractionDigits = 0
        }
    }

    fun formatPrice(price: Double): String {
        return try {
            if (price == 0.0) "Free" else inrFormat.format(price)
        } catch (_: Exception) {
            "₹${price.toLong()}"
        }
    }

    fun formatDistance(distanceKm: Double?): String? {
        if (distanceKm == null || distanceKm.isNaN() || distanceKm < 0) return null
        return when {
            distanceKm < 1.0 -> "${(distanceKm * 1000).toInt().coerceAtLeast(50)} m away"
            distanceKm < 10.0 -> String.format(Locale.US, "%.1f km away", distanceKm)
            else -> "${distanceKm.toInt()} km away"
        }
    }

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return r * 2 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
    }

    fun formatRelativeDate(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return ""
        val millis = parseIsoMillis(isoTimestamp) ?: return ""
        val diff = (System.currentTimeMillis() - millis).coerceAtLeast(0L)
        val mins = TimeUnit.MILLISECONDS.toMinutes(diff)
        val hours = TimeUnit.MILLISECONDS.toHours(diff)
        val days = TimeUnit.MILLISECONDS.toDays(diff)
        return when {
            mins < 1 -> "Just now"
            mins < 60 -> "${mins}m ago"
            hours < 24 -> "${hours}h ago"
            days == 1L -> "Yesterday"
            days < 7 -> "${days}d ago"
            days < 30 -> "${days / 7}w ago"
            else -> {
                val out = SimpleDateFormat("dd MMM", Locale.getDefault())
                out.format(millis)
            }
        }
    }

    fun formatMonthYear(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return "Recently"
        val millis = parseIsoMillis(isoTimestamp) ?: return "Recently"
        return SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(millis)
    }

    fun formatChatTime(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return ""
        val millis = parseIsoMillis(isoTimestamp) ?: return ""
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(millis)
    }

    private fun parseIsoMillis(iso: String): Long? {
        val cleaned = iso.replace("Z", "+00:00")
            .let { if (it.length > 26 && it.contains('.')) it.substringBefore('.') + "+" + it.substringAfter('+', "00:00") else it }
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd HH:mm:ssXXX"
        )
        for (p in patterns) {
            try {
                val sdf = SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                return sdf.parse(cleaned)?.time
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return null
    }

    fun isSafeHttpsUrl(url: String?): Boolean {
        return !url.isNullOrBlank() && url.startsWith("https://", ignoreCase = true)
    }

    fun isValidEmail(email: String): Boolean {
        val trimmed = email.trim()
        return trimmed.length in 5..120 &&
            Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$").matches(trimmed)
    }
}
