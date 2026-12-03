package com.example.freshcart.repository

import com.example.freshcart.models.SupportTicket
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot

object SupportTicketRepository {

    private const val COLLECTION = "supportTickets"
    private val db get() = FirebaseFirestore.getInstance()

    fun createTicket(ticket: SupportTicket, onSuccess: (String) -> Unit, onFailure: (String) -> Unit) {
        val docRef = db.collection(COLLECTION).document()
        ticket.ticketId = docRef.id
        docRef.set(ticket)
            .addOnSuccessListener { onSuccess(docRef.id) }
            .addOnFailureListener { e -> onFailure(e.localizedMessage ?: "Failed to submit ticket") }
    }

    fun getAllTickets(onSuccess: (List<SupportTicket>) -> Unit, onFailure: (String) -> Unit) {
        db.collection(COLLECTION)
            .get()
            .addOnSuccessListener { snapshot: QuerySnapshot ->
                val list = snapshot.documents.mapNotNull { doc ->
                    val ticket = doc.toObject(SupportTicket::class.java)
                    ticket?.apply { ticketId = doc.id }
                }.sortedByDescending { it.timestamp }
                onSuccess(list)
            }
            .addOnFailureListener { e -> onFailure(e.localizedMessage ?: "Failed to fetch tickets") }
    }

    fun updateTicketStatus(ticketId: String, newStatus: String, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        db.collection(COLLECTION).document(ticketId)
            .update("status", newStatus)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e -> onFailure(e.localizedMessage ?: "Failed to update ticket status") }
    }

    fun deleteTicket(ticketId: String, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        db.collection(COLLECTION).document(ticketId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e -> onFailure(e.localizedMessage ?: "Failed to delete ticket") }
    }
}
