package com.example.freshcart.repository

import com.example.freshcart.models.Review
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await

object ReviewRepository {
    private const val COLLECTION_REVIEWS = "reviews"

    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance()
    }

    suspend fun addReview(review: Review): Boolean {
        return try {
            val documentRef = db.collection(COLLECTION_REVIEWS).document()
            review.reviewId = documentRef.id
            review.timestamp = System.currentTimeMillis()
            documentRef.set(review).await()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    suspend fun getReviewsForProduct(productId: String): List<Review> {
        return try {
            val snapshot = db.collection(COLLECTION_REVIEWS)
                .whereEqualTo("productId", productId)
                .orderBy("timestamp", Query.Direction.DESCENDING)
                .get()
                .await()
            
            snapshot.toObjects(Review::class.java)
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }
}
