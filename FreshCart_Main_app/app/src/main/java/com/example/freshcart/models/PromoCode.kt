package com.example.freshcart.models

import java.io.Serializable

data class PromoCode(
    var id: String = "",
    var code: String = "",
    var discountAmount: Double = 0.0,
    var minOrderValue: Double = 0.0,
    var isActive: Boolean = true
) : Serializable
