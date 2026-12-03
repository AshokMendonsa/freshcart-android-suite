package com.example.freshcart.models

data class Review(
    var reviewId: String = "",
    var productId: String = "",
    var productName: String = "",
    var userId: String = "",
    var userName: String = "",
    var rating: Float = 0f,
    var reviewText: String = "",
    var timestamp: Long = 0L
)
