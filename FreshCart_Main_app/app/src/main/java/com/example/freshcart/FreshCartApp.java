package com.example.freshcart;

import android.app.Application;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;

public class FreshCartApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();

        try {
            FirebaseApp.initializeApp(this);
        } catch (Exception ignored) {}

        // Enable Firestore offline persistence safely
        try {
            FirebaseFirestoreSettings settings = new FirebaseFirestoreSettings.Builder()
                    .setPersistenceEnabled(true)
                    .setCacheSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                    .build();
            FirebaseFirestore.getInstance().setFirestoreSettings(settings);
        } catch (Exception ignored) {}

        // Initialize Notifications Channels & Manager
        try {
            com.example.freshcart.utils.FreshCartNotificationManager.INSTANCE.init(this);
            com.example.freshcart.services.EmailNotificationService.INSTANCE.loadConfigFromFirestore();
        } catch (Exception ignored) {}
    }
}
