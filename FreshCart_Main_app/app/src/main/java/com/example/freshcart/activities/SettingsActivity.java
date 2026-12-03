package com.example.freshcart.activities;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.Switch;
import androidx.appcompat.app.AppCompatActivity;
import com.example.freshcart.R;

public class SettingsActivity extends AppCompatActivity {

    private Switch switchNotifications, switchDarkMode;
    private ImageView btnBack;
    private static final String PREFS_NAME = "FreshCartPrefs";
    private static final String KEY_NOTIFICATIONS = "notifications_enabled";
    private static final String KEY_DARK_MODE = "dark_mode_enabled";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);
        // Header cart button - navigate to unified cart tab
        View btnHeaderCart = findViewById(R.id.btnHeaderCart);
        if (btnHeaderCart != null) {
            btnHeaderCart.setOnClickListener(v -> com.example.freshcart.utils.NavigationUtils.openCartTab(this));
        }

        switchNotifications = findViewById(R.id.switchNotifications);
        switchDarkMode = findViewById(R.id.switchDarkMode);
        btnBack = findViewById(R.id.btnBack);

        // Make Status Bar Icons Dark (to match the rest of the app style)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            );
        }

        loadSavedPreferences();
        setupListeners();
    }

    /**
     * Loads user preferences from SharedPreferences.
     * This ensures that when the user returns to the settings page,
     * their previous choices (like toggling Dark Mode) are preserved and displayed correctly.
     */
    private void loadSavedPreferences() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        if (switchNotifications != null && switchDarkMode != null) {
            // Default values are set to 'true' for a better initial user experience
            switchNotifications.setChecked(prefs.getBoolean(KEY_NOTIFICATIONS, true));
            switchDarkMode.setChecked(prefs.getBoolean(KEY_DARK_MODE, true));
        }
    }

    private void setupListeners() {
        SharedPreferences.Editor editor = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit();

        switchNotifications.setOnCheckedChangeListener((buttonView, isChecked) -> {
            editor.putBoolean(KEY_NOTIFICATIONS, isChecked);
            editor.apply();
        });

        switchDarkMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            editor.putBoolean(KEY_DARK_MODE, isChecked);
            editor.apply();
            getSharedPreferences("freshcart_theme", MODE_PRIVATE).edit().putBoolean("dark_mode", isChecked).apply();
            androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                isChecked ? androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES : androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
            );
        });

        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }
    }
}
