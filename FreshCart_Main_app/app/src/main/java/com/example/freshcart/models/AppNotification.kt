package com.example.freshcart.models

data class AppNotification(
    var id: String = "",
    var userId: String? = null,
    var title: String = "",
    var message: String = "",
    var timestamp: Long = 0L,
    var type: String = "info", // "info", "promo", "order", "vip"
    var read: Boolean = false,
    var orderId: String? = null,
    var actionUrl: String? = null
)
