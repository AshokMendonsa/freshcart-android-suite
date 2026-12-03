package com.example.freshcart.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.Toast;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import com.example.freshcart.R;

/**
 * AppUtils - a static utility class shared across all activities.
 * Centralising these helpers prevents code duplication and makes the codebase
 * easier to maintain; if behaviour needs to change, it changes in one place only.
 */
public class AppUtils {

    private static final String PREFS = "FreshCartPrefs";

    /** Private constructor - this class should never be instantiated. */
    private AppUtils() {}

    /**
     * Displays a short Toast message. Wraps the standard call to reduce boilerplate.
     */
    private static Toast currentToast;

    public static void showToast(Context context, String message) {
        if (context != null && message != null) {
            if (currentToast != null) {
                currentToast.cancel();
            }
            try {
                LayoutInflater inflater = LayoutInflater.from(context);
                View layout = inflater.inflate(R.layout.custom_toast, null);
                TextView text = layout.findViewById(R.id.tvToastMessage);
                text.setText(message);
                
                currentToast = new Toast(context.getApplicationContext());
                currentToast.setDuration(Toast.LENGTH_SHORT);
                currentToast.setView(layout);
                currentToast.show();
            } catch (Exception e) {
                // Fallback
                currentToast = Toast.makeText(context, message, Toast.LENGTH_SHORT);
                currentToast.show();
            }
        }
    }

    /**
     * Reads the logged-in user's display name from SharedPreferences.
     * Returns a default value so the UI never shows an empty name string.
     */
    public static String getSavedName(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.getString("profile_name", "Guest");
    }

    /**
     * Reads the saved notification preference.
     * Defaults to true (enabled) for better first-launch experience.
     */
    public static boolean areNotificationsEnabled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.getBoolean("notifications_enabled", true);
    }

    /**
     * Reads the saved dark mode preference.
     */
    public static boolean isDarkModeEnabled(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return prefs.getBoolean("dark_mode_enabled", true);
    }

    /**
     * Formats a rupee price value as a display string, e.g. 120.0 → "₹120".
     * All price display formatting is done through this method to ensure consistency.
     */
    public static String formatPrice(double price) {
        return "₹" + (int) price;
    }

    /**
     * Generates a random order ID for demo invoices.
     * Prefixed with FC- to match FreshCart branding.
     */
    public static String generateOrderId() {
        int randomId = 10000 + (int) (Math.random() * 89999);
        return "FC-" + randomId;
    }
}
