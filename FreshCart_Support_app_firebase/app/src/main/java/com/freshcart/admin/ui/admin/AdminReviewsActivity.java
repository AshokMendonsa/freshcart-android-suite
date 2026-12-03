package com.freshcart.admin.ui.admin;

import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.freshcart.admin.data.Review;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.List;

public class AdminReviewsActivity extends AppCompatActivity {

    private RecyclerView rvReviews;
    private Spinner spinnerSort;
    private android.widget.EditText etSearchReview;
    private AdminReviewAdapter adapter;
    private List<Review> reviewList;
    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_reviews);

        ImageView btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        rvReviews = findViewById(R.id.rvAdminReviews);
        spinnerSort = findViewById(R.id.spinnerSort);
        etSearchReview = findViewById(R.id.etSearchReview);

        reviewList = new ArrayList<>();
        adapter = new AdminReviewAdapter(reviewList);
        rvReviews.setLayoutManager(new LinearLayoutManager(this));
        rvReviews.setAdapter(adapter);

        db = FirebaseFirestore.getInstance();

        adapter.setOnReviewDeleteListener(this::confirmDeleteReview);

        etSearchReview.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(android.text.Editable s) {
                filterReviews();
            }
        });

        setupSortSpinner();
        loadReviews(Query.Direction.DESCENDING, "timestamp");
    }

    private void setupSortSpinner() {
        String[] options = {"Latest First", "Highest Rating", "Lowest Rating"};
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, options);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerSort.setAdapter(spinnerAdapter);

        spinnerSort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position == 0) {
                    loadReviews(Query.Direction.DESCENDING, "timestamp");
                } else if (position == 1) {
                    loadReviews(Query.Direction.DESCENDING, "rating");
                } else if (position == 2) {
                    loadReviews(Query.Direction.ASCENDING, "rating");
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private void loadReviews(Query.Direction direction, String orderByField) {
        db.collection("reviews")
                .orderBy(orderByField, direction)
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    reviewList.clear();
                    for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                        Review review = doc.toObject(Review.class);
                        reviewList.add(review);
                    }
                    filterReviews();
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Failed to load reviews", Toast.LENGTH_SHORT).show());
    }

    private void filterReviews() {
        String query = etSearchReview.getText().toString().toLowerCase().trim();
        if (query.isEmpty()) {
            adapter.setReviews(reviewList);
            return;
        }

        List<Review> filteredList = new ArrayList<>();
        for (Review r : reviewList) {
            String pName = r.getProductName() != null ? r.getProductName().toLowerCase() : "";
            String uName = r.getUserName() != null ? r.getUserName().toLowerCase() : "";
            if (pName.contains(query) || uName.contains(query)) {
                filteredList.add(r);
            }
        }
        adapter.setReviews(filteredList);
    }

    private void confirmDeleteReview(Review review) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Delete Review")
                .setMessage("Are you sure you want to delete this review by " + review.getUserName() + "?")
                .setPositiveButton("Delete", (dialog, which) -> deleteReview(review))
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteReview(Review review) {
        if (review.getReviewId() == null || review.getReviewId().isEmpty()) {
            Toast.makeText(this, "Cannot delete review without ID", Toast.LENGTH_SHORT).show();
            return;
        }

        db.collection("reviews").document(review.getReviewId())
                .delete()
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Review deleted successfully", Toast.LENGTH_SHORT).show();
                    // Reload reviews to reflect the deletion
                    int position = spinnerSort.getSelectedItemPosition();
                    if (position == 1) {
                        loadReviews(Query.Direction.DESCENDING, "rating");
                    } else if (position == 2) {
                        loadReviews(Query.Direction.ASCENDING, "rating");
                    } else {
                        loadReviews(Query.Direction.DESCENDING, "timestamp");
                    }
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Failed to delete review", Toast.LENGTH_SHORT).show());
    }
}
