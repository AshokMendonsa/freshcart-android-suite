package com.example.freshcart.ui.catalog

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import com.example.freshcart.R
import com.example.freshcart.models.Review
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.UUID

class ReviewBottomSheet : BottomSheetDialogFragment() {

    private lateinit var db: FirebaseFirestore
    private lateinit var auth: FirebaseAuth

    private var productId: String? = null
    private var productName: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        productId = arguments?.getString(ARG_PRODUCT_ID)
        productName = arguments?.getString(ARG_PRODUCT_NAME)
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.layout_review_bottom_sheet, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        db = FirebaseFirestore.getInstance()
        auth = FirebaseAuth.getInstance()

        val txtProductName = view.findViewById<TextView>(R.id.txtReviewProductName)
        val ratingBar = view.findViewById<RatingBar>(R.id.ratingBarReview)
        val etReviewText = view.findViewById<TextInputEditText>(R.id.etReviewText)
        val btnSubmit = view.findViewById<MaterialButton>(R.id.btnSubmitReview)

        txtProductName.text = productName ?: "Unknown Product"

        btnSubmit.setOnClickListener {
            val rating = ratingBar.rating
            val reviewText = etReviewText.text.toString().trim()
            val userId = auth.currentUser?.uid ?: "guest"
            val userName = auth.currentUser?.displayName ?: "Customer"

            if (rating == 0f) {
                Toast.makeText(requireContext(), "Please select a rating", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            btnSubmit.isEnabled = false
            btnSubmit.text = "Submitting..."

            val reviewId = UUID.randomUUID().toString()
            val review = Review(
                reviewId = reviewId,
                productId = productId ?: "",
                productName = productName ?: "",
                userId = userId,
                userName = userName,
                rating = rating,
                reviewText = reviewText,
                timestamp = System.currentTimeMillis()
            )

            db.collection("reviews").document(reviewId).set(review)
                .addOnSuccessListener {
                    Toast.makeText(requireContext(), "Review submitted!", Toast.LENGTH_SHORT).show()
                    parentFragmentManager.setFragmentResult("requestKey", Bundle())
                    dismiss()
                }
                .addOnFailureListener {
                    Toast.makeText(requireContext(), "Failed to submit review", Toast.LENGTH_SHORT).show()
                    btnSubmit.isEnabled = true
                    btnSubmit.text = "Submit Review"
                }
        }
    }

    companion object {
        private const val ARG_PRODUCT_ID = "product_id"
        private const val ARG_PRODUCT_NAME = "product_name"

        fun newInstance(productId: String, productName: String): ReviewBottomSheet {
            val fragment = ReviewBottomSheet()
            val args = Bundle().apply {
                putString(ARG_PRODUCT_ID, productId)
                putString(ARG_PRODUCT_NAME, productName)
            }
            fragment.arguments = args
            return fragment
        }
    }
}
