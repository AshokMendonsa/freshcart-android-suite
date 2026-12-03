package com.example.freshcart.ui.profile

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.models.Review
import com.example.freshcart.ui.catalog.KotlinProductDetailsActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MyReviewsActivity : AppCompatActivity() {

    private lateinit var rvMyReviews: RecyclerView
    private lateinit var layoutEmptyReviews: View
    private lateinit var btnBack: ImageView
    private lateinit var myReviewAdapter: MyReviewAdapter
    private val reviewList = mutableListOf<Review>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_reviews)

        val themePrefs = getSharedPreferences("freshcart_theme", MODE_PRIVATE)
        val isDark = themePrefs.getBoolean("dark_mode", false)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            window.statusBarColor = android.graphics.Color.parseColor(if (isDark) "#0F172A" else "#FFFFFF")
            var flags = window.decorView.systemUiVisibility
            if (!isDark) {
                flags = flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            } else {
                flags = flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            }
            window.decorView.systemUiVisibility = flags
        }

        rvMyReviews = findViewById(R.id.rvMyReviews)
        layoutEmptyReviews = findViewById(R.id.layoutEmptyReviews)
        btnBack = findViewById(R.id.btnBack)

        btnBack.setOnClickListener { finish() }

        myReviewAdapter = MyReviewAdapter(reviewList, 
            onOpenProductClick = { productId ->
                val intent = Intent(this, KotlinProductDetailsActivity::class.java)
                intent.putExtra("productId", productId)
                intent.putExtra("product_id", productId)
                intent.putExtra("PRODUCT_ID", productId)
                startActivity(intent)
            },
            onDeleteClick = { review ->
                deleteReview(review)
            }
        )

        rvMyReviews.layoutManager = LinearLayoutManager(this)
        rvMyReviews.adapter = myReviewAdapter

        loadMyReviews()
    }

    private fun loadMyReviews() {
        val session = com.example.freshcart.utils.SessionManager(this)
        val currentUserId = FirebaseAuth.getInstance().currentUser?.uid ?: session.firebaseUid
        if (currentUserId.isNullOrEmpty()) {
            Toast.makeText(this, "Please log in to view your reviews", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val db = FirebaseFirestore.getInstance()
        db.collection("reviews")
            .whereEqualTo("userId", currentUserId)
            .get()
            .addOnSuccessListener { result ->
                reviewList.clear()
                for (doc in result) {
                    try {
                        val review = doc.toObject(Review::class.java) ?: Review()
                        if (review.reviewId.isNullOrEmpty()) {
                            review.reviewId = doc.id
                        }
                        reviewList.add(review)
                    } catch (e: Exception) {
                        try {
                            val rId = doc.getString("reviewId") ?: doc.id
                            val pId = doc.getString("productId") ?: ""
                            val pName = doc.getString("productName") ?: ""
                            val uId = doc.getString("userId") ?: ""
                            val uName = doc.getString("userName") ?: ""
                            val rating = (doc.getDouble("rating") ?: doc.getLong("rating")?.toDouble() ?: 0.0).toFloat()
                            val reviewText = doc.getString("reviewText") ?: ""
                            val timestamp = doc.getLong("timestamp") ?: 0L
                            reviewList.add(Review(rId, pId, pName, uId, uName, rating, reviewText, timestamp))
                        } catch (_: Exception) {}
                    }
                }
                reviewList.sortByDescending { it.timestamp }
                myReviewAdapter.notifyDataSetChanged()

                if (reviewList.isEmpty()) {
                    layoutEmptyReviews.visibility = View.VISIBLE
                    rvMyReviews.visibility = View.GONE
                } else {
                    layoutEmptyReviews.visibility = View.GONE
                    rvMyReviews.visibility = View.VISIBLE
                }
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to load reviews", Toast.LENGTH_SHORT).show()
            }
    }

    private fun deleteReview(review: Review) {
        if (review.reviewId.isNullOrEmpty()) {
            Toast.makeText(this, "Cannot delete review without ID", Toast.LENGTH_SHORT).show()
            return
        }
        val db = FirebaseFirestore.getInstance()
        db.collection("reviews").document(review.reviewId).delete()
            .addOnSuccessListener {
                Toast.makeText(this, "Review deleted successfully", Toast.LENGTH_SHORT).show()
                loadMyReviews() // Refresh list
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to delete review", Toast.LENGTH_SHORT).show()
            }
    }
}
