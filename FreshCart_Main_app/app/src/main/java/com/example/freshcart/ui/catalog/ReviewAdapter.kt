package com.example.freshcart.ui.catalog

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.models.Review
import com.google.firebase.auth.FirebaseAuth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ReviewAdapter(
    private val reviews: List<Review>,
    private val onDeleteClick: ((Review) -> Unit)? = null
) : RecyclerView.Adapter<ReviewAdapter.ReviewViewHolder>() {

    class ReviewViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val txtName: TextView = itemView.findViewById(R.id.txtReviewerName)
        val txtStars: TextView = itemView.findViewById(R.id.txtReviewStars)
        val txtDate: TextView = itemView.findViewById(R.id.txtReviewDate)
        val txtText: TextView = itemView.findViewById(R.id.txtReviewText)
        val btnDeleteReview: ImageView = itemView.findViewById(R.id.btnDeleteReview)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ReviewViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_product_review, parent, false)
        return ReviewViewHolder(view)
    }

    override fun onBindViewHolder(holder: ReviewViewHolder, position: Int) {
        val review = reviews[position]
        holder.txtName.text = review.userName.ifEmpty { "Anonymous" }
        
        // Generate stars string
        val stars = StringBuilder()
        for (i in 0 until review.rating.toInt()) {
            stars.append("⭐")
        }
        holder.txtStars.text = stars.toString()
        
        holder.txtText.text = review.reviewText
        if (review.reviewText.isEmpty()) {
            holder.txtText.visibility = View.GONE
        } else {
            holder.txtText.visibility = View.VISIBLE
        }
        
        val sdf = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        holder.txtDate.text = "Reviewed on " + sdf.format(Date(review.timestamp))

        val currentUserId = FirebaseAuth.getInstance().currentUser?.uid
        if (currentUserId != null && currentUserId == review.userId) {
            holder.btnDeleteReview.visibility = View.VISIBLE
            holder.btnDeleteReview.setOnClickListener {
                onDeleteClick?.invoke(review)
            }
        } else {
            holder.btnDeleteReview.visibility = View.GONE
        }
    }

    override fun getItemCount(): Int = reviews.size
}
