package com.example.freshcart.utils

import java.text.NumberFormat
import java.util.Locale

object CurrencyUtils {
    private val indianLocale = Locale("en", "IN")

    @JvmStatic
    fun formatRupee(amount: Double): String {
        return try {
            val formatter = NumberFormat.getNumberInstance(indianLocale)
            "₹" + formatter.format(amount.toLong())
        } catch (e: Exception) {
            "₹${amount.toInt()}"
        }
    }

    @JvmStatic
    fun formatRupee(amount: Long): String {
        return try {
            val formatter = NumberFormat.getNumberInstance(indianLocale)
            "₹" + formatter.format(amount)
        } catch (e: Exception) {
            "₹$amount"
        }
    }

    @JvmStatic
    fun formatRupee(amount: Int): String {
        return formatRupee(amount.toLong())
    }

    @JvmStatic
    fun formatRupeeWithPlus(amount: Double): String {
        return "+" + formatRupee(amount)
    }

    @JvmStatic
    fun formatRupeeWithPlus(amount: Long): String {
        return "+" + formatRupee(amount)
    }
}
