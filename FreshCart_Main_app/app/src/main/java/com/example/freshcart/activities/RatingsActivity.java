package com.example.freshcart.activities;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.example.freshcart.R;

/**
 * RatingsActivity provides the Feedback & Help screen described in the PPT.
 * Users rate their overall experience via a RatingBar and optionally write a comment.
 * Ratings are saved to SharedPreferences so they persist across sessions for the demo.
 */
public class RatingsActivity extends AppCompatActivity {

    private RatingBar ratingBar;
    private EditText etFeedback;
    private Button btnSubmit;
    private ImageView btnBack;
    private TextView txtCurrentRating;

    private static final String PREFS      = "FreshCartPrefs";
    private static final String KEY_RATING = "last_rating";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ratings);
        // Header cart button - navigate to unified cart tab
        View btnHeaderCart = findViewById(R.id.btnHeaderCart);
        if (btnHeaderCart != null) {
            btnHeaderCart.setOnClickListener(v -> com.example.freshcart.utils.NavigationUtils.openCartTab(this));
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        ratingBar       = findViewById(R.id.ratingBar);
        etFeedback      = findViewById(R.id.etFeedbackText);
        btnSubmit       = findViewById(R.id.btnSubmitFeedback);
        btnBack         = findViewById(R.id.btnRatingsBack);
        txtCurrentRating= findViewById(R.id.txtCurrentRating);

        // Restore last saved rating so users see continuity across sessions
        float savedRating = getSharedPreferences(PREFS, MODE_PRIVATE).getFloat(KEY_RATING, 0f);
        if (ratingBar != null) ratingBar.setRating(savedRating);

        if (ratingBar != null) {
            // Update the label text whenever the user drags the star slider
            ratingBar.setOnRatingBarChangeListener((bar, rating, fromUser) -> {
                if (txtCurrentRating != null) {
                    txtCurrentRating.setText(getRatingLabel(rating));
                }
            });
        }

        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        if (btnSubmit != null) {
            btnSubmit.setOnClickListener(v -> submitFeedback());
        }
    }

    /**
     * Converts a numeric star rating into a human-friendly label for better UX.
     * Displaying labels avoids ambiguity (e.g. "3 stars" could mean different things to users).
     */
    private String getRatingLabel(float rating) {
        if (rating <= 1) return "Poor";
        if (rating <= 2) return "Fair";
        if (rating <= 3) return "Good";
        if (rating <= 4) return "Very Good";
        return "Excellent!";
    }

    /**
     * Validates that a star rating was selected, saves it, and shows a confirmation toast.
     * Using apply() (async write) prevents UI jank on the main thread.
     */
    private void submitFeedback() {
        if (ratingBar == null || ratingBar.getRating() == 0) {
            Toast.makeText(this, "Please select a star rating", Toast.LENGTH_SHORT).show();
            return;
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putFloat(KEY_RATING, ratingBar.getRating())
                .apply();

        Toast.makeText(this, "Thank you for your feedback!", Toast.LENGTH_SHORT).show();
        finish();
    }
}
