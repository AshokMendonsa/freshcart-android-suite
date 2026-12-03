package com.example.freshcart.models

data class CarouselItem(
    var id: String = "",
    var imageUrl: String = "",
    var title: String = "",
    var category: String = "" // destination category or link
)
