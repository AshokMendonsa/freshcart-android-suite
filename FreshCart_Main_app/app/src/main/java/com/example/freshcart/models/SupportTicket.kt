package com.example.freshcart.models

data class SupportTicket(
    var ticketId: String = "",
    var userId: String = "",
    var userName: String = "",
    var userEmail: String = "",
    var issueType: String = "",
    var description: String = "",
    var imageUrl: String = "",
    var orderId: String = "",
    var status: String = "OPEN", // OPEN, IN_PROGRESS, RESOLVED, CLOSED
    var rating: Float = 0f,
    var timestamp: Long = System.currentTimeMillis()
) : java.io.Serializable
