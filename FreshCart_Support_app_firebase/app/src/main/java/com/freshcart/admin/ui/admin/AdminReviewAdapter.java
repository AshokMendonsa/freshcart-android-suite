package com.freshcart.admin.ui.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.freshcart.admin.data.Review;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AdminReviewAdapter extends RecyclerView.Adapter<AdminReviewAdapter.ReviewViewHolder> {

    public interface OnReviewDeleteListener {
        void onDeleteClick(Review review);
    }

    private List<Review> reviewList;
    private OnReviewDeleteListener deleteListener;

    public AdminReviewAdapter(List<Review> reviewList) {
        this.reviewList = reviewList;
    }

    public void setOnReviewDeleteListener(OnReviewDeleteListener listener) {
        this.deleteListener = listener;
    }

    public void setReviews(List<Review> reviewList) {
        this.reviewList = reviewList;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ReviewViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_review_admin, parent, false);
        return new ReviewViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ReviewViewHolder holder, int position) {
        Review review = reviewList.get(position);

        holder.txtProduct.setText("Product: " + review.getProductName());
        holder.txtUser.setText("By: " + (review.getUserName() == null || review.getUserName().isEmpty() ? "Anonymous" : review.getUserName()));
        
        StringBuilder stars = new StringBuilder();
        for (int i = 0; i < (int) review.getRating(); i++) {
            stars.append("⭐");
        }
        holder.txtStars.setText(stars.toString());

        if (review.getReviewText() == null || review.getReviewText().isEmpty()) {
            holder.txtText.setVisibility(View.GONE);
        } else {
            holder.txtText.setVisibility(View.VISIBLE);
            holder.txtText.setText(review.getReviewText());
        }

        SimpleDateFormat sdf = new SimpleDateFormat("MMM d, yyyy", Locale.getDefault());
        holder.txtDate.setText(sdf.format(new Date(review.getTimestamp())));

        if (holder.btnDelete != null) {
            holder.btnDelete.setOnClickListener(v -> {
                if (deleteListener != null) {
                    deleteListener.onDeleteClick(review);
                }
            });
        }
    }

    @Override
    public int getItemCount() {
        return reviewList != null ? reviewList.size() : 0;
    }

    static class ReviewViewHolder extends RecyclerView.ViewHolder {
        TextView txtProduct, txtStars, txtDate, txtUser, txtText;
        android.widget.ImageView btnDelete;

        public ReviewViewHolder(@NonNull View itemView) {
            super(itemView);
            txtProduct = itemView.findViewById(R.id.txtAdminReviewProductName);
            txtStars = itemView.findViewById(R.id.txtAdminReviewStars);
            txtDate = itemView.findViewById(R.id.txtAdminReviewDate);
            txtUser = itemView.findViewById(R.id.txtAdminReviewUser);
            txtText = itemView.findViewById(R.id.txtAdminReviewText);
            btnDelete = itemView.findViewById(R.id.btnAdminDeleteReview);
        }
    }
}
