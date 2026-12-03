package com.example.freshcart.repository

import com.example.freshcart.models.SupportTicket
import com.google.firebase.firestore.FirebaseFirestore

object KotlinSupportRepository {

    private const val COLLECTION = "supportTickets"
    private val db get() = FirebaseFirestore.getInstance()

    fun submitTicket(ticket: SupportTicket, onSuccess: (String) -> Unit, onFailure: (String) -> Unit) {
        val docRef = db.collection(COLLECTION).document()
        ticket.ticketId = docRef.id
        docRef.set(ticket)
            .addOnSuccessListener { onSuccess(docRef.id) }
            .addOnFailureListener { e -> onFailure(e.localizedMessage ?: "Failed to submit ticket") }
    }

    fun getUserTickets(userId: String, onSuccess: (List<SupportTicket>) -> Unit, onFailure: (String) -> Unit) {
        db.collection(COLLECTION)
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onFailure(error.localizedMessage ?: "Failed to fetch tickets")
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    doc.toObject(SupportTicket::class.java)?.apply { ticketId = doc.id }
                }?.sortedByDescending { it.timestamp } ?: emptyList()
                onSuccess(list)
            }
    }
}
