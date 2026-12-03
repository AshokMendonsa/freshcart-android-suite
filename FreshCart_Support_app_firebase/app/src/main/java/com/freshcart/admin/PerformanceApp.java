package com.freshcart.admin;

import android.app.Application;
import android.util.Log;

import com.bumptech.glide.Glide;
import com.bumptech.glide.MemoryCategory;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;

import java.util.HashMap;
import java.util.Map;

public class PerformanceApp extends Application {

    public static final boolean USE_LOCAL_EMULATOR = false;
    private static final String TAG = "PerformanceApp";
    private static final long FIRESTORE_CACHE_CAP_BYTES = 50 * 1024 * 1024; // 50MB

    // RTDB connection listener - kept alive for the entire app lifetime
    private ValueEventListener connectedListener;
    private DatabaseReference connectedRef;

    @Override
    public void onCreate() {
        super.onCreate();

        // 1. Image Caching limits
        try {
            Glide.get(this).setMemoryCategory(MemoryCategory.LOW);
            Log.d(TAG, "Glide Memory Category successfully configured to LOW.");
        } catch (Exception e) {
            Log.e(TAG, "Failed to configure Glide Memory Category: " + e.getMessage());
        }

        // 2. Firestore Cache Threshold (offline persistence)
        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            FirebaseFirestoreSettings settings = new FirebaseFirestoreSettings.Builder()
                    .setPersistenceEnabled(true)
                    .setCacheSizeBytes(FIRESTORE_CACHE_CAP_BYTES)
                    .build();
            db.setFirestoreSettings(settings);
            Log.d(TAG, "Firestore Offline Persistence Cache size capped at 50MB.");

            if (USE_LOCAL_EMULATOR) {
                db.useEmulator("10.0.2.2", 8080);
                FirebaseAuth.getInstance().useEmulator("10.0.2.2", 9099);
                Log.w(TAG, "Connecting to LOCAL FIREBASE EMULATORS.");
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to apply Firestore settings: " + e.getMessage());
        }

        // Global uncaught exception handler has been intentionally removed.
        // Routing all crashes to CrashReportActivity caused app instability on many devices
        // because the handler itself can throw (e.g. startActivity from Application context
        // on Android 10+ with background activity restriction). Each Activity handles its own
        // errors. Firebase Crashlytics (if added) is the proper solution for remote crash reporting.

        // 3. RTDB-based Presence System
        setupRtdbPresence();
    }

    /**
     * Sets up Firebase Realtime Database presence tracking.
     *
     * How it works:
     * 1. Listen to /.info/connected - fires true when socket is up, false when down.
     * 2. On connect: register onDisconnect().setValue(offline) first, THEN set active.
     *    This ensures the server marks the user offline even on force-kill/crash.
     * 3. The "break" status is preserved: if Firestore says "break", we don't overwrite
     *    it to "active" on reconnect - but the server will still set "offline" on disconnect.
     */
    private void setupRtdbPresence() {
        // Listen for auth state - only track presence when logged in
        FirebaseAuth.getInstance().addAuthStateListener(firebaseAuth -> {
            FirebaseUser user = firebaseAuth.getCurrentUser();

            // Remove any existing connection listener when auth state changes
            if (connectedRef != null && connectedListener != null) {
                connectedRef.removeEventListener(connectedListener);
            }

            if (user == null) {
                // User logged out - nothing to track
                return;
            }

            String uid = user.getUid();
            FirebaseDatabase rtdb = FirebaseDatabase.getInstance();
            DatabaseReference presenceRef = rtdb.getReference("presence").child(uid);

            // /.info/connected is a special RTDB node that reflects socket connection state
            connectedRef = rtdb.getReference(".info/connected");
            connectedListener = new ValueEventListener() {
                @Override
                public void onDataChange(DataSnapshot snapshot) {
                    boolean connected = Boolean.TRUE.equals(snapshot.getValue(Boolean.class));
                    if (!connected) return;

                    // We are connected. First, register what happens on disconnect
                    // (fires server-side even on force-kill / battery death)
                    Map<String, Object> offlineData = new HashMap<>();
                    offlineData.put("status", "offline");
                    offlineData.put("lastSeen", ServerValue.TIMESTAMP);

                    presenceRef.onDisconnect().setValue(offlineData)
                            .addOnSuccessListener(aVoid -> {
                                // onDisconnect registered - now check if user is on break
                                // before overwriting to "active"
                                FirebaseFirestore.getInstance()
                                        .collection("users").document(uid).get()
                                        .addOnSuccessListener(doc -> {
                                            String currentStatus = doc.getString("activeStatus");
                                            // Don't overwrite "break" status with "active"
                                            if ("break".equalsIgnoreCase(currentStatus)) {
                                                Map<String, Object> breakData = new HashMap<>();
                                                breakData.put("status", "break");
                                                breakData.put("lastSeen", ServerValue.TIMESTAMP);
                                                presenceRef.setValue(breakData);
                                            } else {
                                                Map<String, Object> activeData = new HashMap<>();
                                                activeData.put("status", "active");
                                                activeData.put("lastSeen", ServerValue.TIMESTAMP);
                                                presenceRef.setValue(activeData);
                                                // Also sync to Firestore for consistency
                                                FirebaseFirestore.getInstance()
                                                        .collection("users").document(uid)
                                                        .update("activeStatus", "active")
                                                        .addOnFailureListener(e ->
                                                                Log.w(TAG, "Could not sync active status to Firestore: " + e.getMessage()));
                                            }
                                        })
                                        .addOnFailureListener(e -> {
                                            // Firestore unreadable - just set active in RTDB
                                            Map<String, Object> activeData = new HashMap<>();
                                            activeData.put("status", "active");
                                            activeData.put("lastSeen", ServerValue.TIMESTAMP);
                                            presenceRef.setValue(activeData);
                                        });
                            });
                }

                @Override
                public void onCancelled(DatabaseError error) {
                    Log.e(TAG, "RTDB presence listener cancelled: " + error.getMessage());
                }
            };

            connectedRef.addValueEventListener(connectedListener);
        });
    }
}
