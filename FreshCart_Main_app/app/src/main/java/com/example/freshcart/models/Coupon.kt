package com.example.freshcart.models

import com.google.firebase.firestore.PropertyName
import java.io.Serializable

data class Coupon(
    var id: String = "",
    var code: String = "",
    var description: String = "",
    var discountType: String = "PERCENTAGE", // "PERCENTAGE" or "FLAT"
    var discountValue: Double = 0.0,
    var minOrderValue: Double = 0.0,
    var maxDiscountAmount: Double = 0.0,
    @get:PropertyName("active") @set:PropertyName("active") var active: Boolean = true,
    var createdAt: Long = 0L
) : Serializable {

    /**
     * Computes the discount amount for a given basket subtotal.
     * Returns a Pair of (discountAmount: Double, discountFractionForSession: Double).
     */
    fun calculateDiscount(subtotal: Double): Pair<Double, Double> {
        if (subtotal <= 0.0) return Pair(0.0, 0.0)

        val discountAmount = if ("FLAT".equals(discountType, ignoreCase = true)) {
            minOf(discountValue, subtotal)
        } else {
            val raw = subtotal * (discountValue / 100.0)
            if (maxDiscountAmount > 0.0) {
                minOf(raw, maxDiscountAmount)
            } else {
                raw
            }
        }

        val discountFraction = if (subtotal > 0) discountAmount / subtotal else 0.0
        return Pair(discountAmount, discountFraction)
    }
}
