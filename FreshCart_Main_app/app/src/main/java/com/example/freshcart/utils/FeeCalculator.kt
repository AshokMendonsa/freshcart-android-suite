package com.example.freshcart.utils

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * FeeCalculator provides unified dynamic fee calculation across Cart, Checkout, and Orders.
 * 
 * Dynamic Rules:
 * - Free delivery if subtotal >= 299 or customer is Elite VIP.
 * - For subtotal < 299: Delivery fee scales dynamically at ~12% of cart subtotal (between 10% and 15%).
 * - For cheap products (e.g. ₹20-₹60 subtotal): Delivery fee is strictly capped at max 35% of subtotal so it never exceeds or dominates the product cost.
 * - Platform Commission: ~5% of cart subtotal (capped safely below subtotal).
 * - Vendor Share: ~85% - 93% net payout (7% - 15% commission rate).
 */
object FeeCalculator {

    const val FREE_DELIVERY_THRESHOLD = 299.0

    /**
     * Calculates dynamic delivery fee based on cart subtotal:
     * - Returns 0.0 if subtotal >= 299, or subtotal <= 0, or user is Elite.
     * - For subtotal < 299: ~12% of subtotal, with floor of ₹5-8 and max cap ₹35,
     *   always strictly capped lower than the cart subtotal (max 35% of subtotal).
     */
    @JvmStatic
    @JvmOverloads
    fun calculateDeliveryFee(subtotal: Double, isElite: Boolean = false): Double {
        if (subtotal <= 0.0 || subtotal >= FREE_DELIVERY_THRESHOLD || isElite) {
            return 0.0
        }

        // Base 12% calculation (10% to 15% range)
        val percentageFee = subtotal * 0.12

        // Nominal baseline between ₹8 and ₹35
        val nominalFee = min(35.0, max(8.0, percentageFee))

        // Ensure delivery fee is strictly and proportionately lower than subtotal
        val maxAllowedFee = max(1.0, subtotal * 0.35)
        val finalFee = min(nominalFee, maxAllowedFee)

        return finalFee.roundToInt().toDouble()
    }

    /**
     * Calculates platform commission (~5% of cart subtotal).
     */
    @JvmStatic
    fun calculatePlatformCommission(subtotal: Double): Double {
        if (subtotal <= 0.0) return 0.0
        val comm = subtotal * 0.05
        return min(comm, subtotal * 0.10).roundToInt().toDouble()
    }

    /**
     * Calculates vendor payout share (~88% net, 12% commission).
     */
    @JvmStatic
    fun calculateVendorShare(subtotal: Double): Double {
        if (subtotal <= 0.0) return 0.0
        return (subtotal * 0.88).roundToInt().toDouble()
    }
}
