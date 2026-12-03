package com.example.freshcart.ui.profile

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.models.Review
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MyReviewAdapter(
    private val reviews: List<Review>,
    private val onOpenProductClick: (String) -> Unit,
    private val onDeleteClick: (Review) -> Unit
) : RecyclerView.Adapter<MyReviewAdapter.MyReviewViewHolder>() {

    class MyReviewViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val txtProductName: TextView = itemView.findViewById(R.id.txtProductName)
        val txtStars: TextView = itemView.findViewById(R.id.txtReviewStars)
        val txtDate: TextView = itemView.findViewById(R.id.txtReviewDate)
        val txtText: TextView = itemView.findViewById(R.id.txtReviewText)
        val btnDeleteReview: ImageView = itemView.findViewById(R.id.btnDeleteReview)
        val btnOpenProduct: MaterialButton = itemView.findViewById(R.id.btnOpenProduct)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MyReviewViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_my_review, parent, false)
        return MyReviewViewHolder(view)
    }

    override fun onBindViewHolder(holder: MyReviewViewHolder, position: Int) {
        val review = reviews[position]
        holder.txtProductName.text = review.productName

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

        holder.btnDeleteReview.setOnClickListener {
            onDeleteClick(review)
        }

        holder.btnOpenProduct.setOnClickListener {
            onOpenProductClick(review.productId)
        }
    }

    override fun getItemCount(): Int = reviews.size
}
