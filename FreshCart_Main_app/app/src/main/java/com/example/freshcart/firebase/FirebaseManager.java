package com.example.freshcart.firebase;

import com.example.freshcart.models.User;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * FirebaseManager - centralized singleton for Firebase Auth operations.
 *
 * Replaces the previous stub class with real Firebase SDK calls.
 * All data-layer operations (products, orders, users) are delegated to
 * their respective Repository classes for clean separation of concerns.
 */
public class FirebaseManager {

    private static final String ROLE_CUSTOMER = "CUSTOMER";
    private static final String ROLE_ADMIN = "ADMIN";

    private static FirebaseManager instance;

    private final FirebaseAuth auth;
    private final FirebaseFirestore db;

    private FirebaseManager() {
        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
    }

    public static FirebaseManager getInstance() {
        if (instance == null) {
            instance = new FirebaseManager();
        }
        return instance;
    }

    // Auth

    /**
     * Returns the currently signed-in Firebase user, or null if not authenticated.
     */
    public FirebaseUser getCurrentUser() {
        return auth.getCurrentUser();
    }

    /**
     * Returns true if a user is currently signed in.
     */
    public boolean isLoggedIn() {
        return auth.getCurrentUser() != null;
    }

    /**
     * Signs in an existing user with email and password.
     * On success, fetches the user's role from Firestore and calls back.
     *
     * @param email     User's email address
     * @param password  User's password
     * @param callback  Receives (success, role, errorMessage)
     */
    public void loginUser(String email, String password, AuthCallback callback) {
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user == null) {
                        callback.onResult(false, null, "Authentication failed");
                        return;
                    }
                    // Fetch role from Firestore users collection
                    db.collection("users").document(user.getUid())
                            .get()
                            .addOnSuccessListener(doc -> {
                                String role = doc.getString("role");
                                String name = doc.getString("name");
                                callback.onResult(true, role != null ? role : ROLE_CUSTOMER, null);
                            })
                            .addOnFailureListener(e -> {
                                // User exists in Auth but not in Firestore - treat as CUSTOMER
                                callback.onResult(true, ROLE_CUSTOMER, null);
                            });
                })
                .addOnFailureListener(e -> callback.onResult(false, null, e.getMessage()));
    }

    /**
     * Creates a new Firebase Auth account, then writes a user document to Firestore.
     *
     * @param name     Display name
     * @param email    Email address
     * @param phone    Phone number (10 digits)
     * @param password Password (min 6 chars)
     * @param callback Receives (success, role, errorMessage)
     */
    public void registerUser(String name, String email, String phone, String password,
                             AuthCallback callback) {
        auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser firebaseUser = authResult.getUser();
                    if (firebaseUser == null) {
                        callback.onResult(false, null, "Account creation failed");
                        return;
                    }
                    // Write user document to Firestore
                    User user = new User(
                            firebaseUser.getUid(),
                            name,
                            email,
                            phone,
                            ROLE_CUSTOMER,
                            System.currentTimeMillis()
                    );
                    user.setPassword(password);
                    UserRepository.createUserDocument(user,
                            () -> callback.onResult(true, ROLE_CUSTOMER, null),
                            error -> callback.onResult(true, ROLE_CUSTOMER, null) // Auth succeeded, Firestore write optional
                    );
                })
                .addOnFailureListener(e -> callback.onResult(false, null, e.getMessage()));
    }

    /**
     * Signs out the current user from Firebase Auth.
     */
    public void logoutUser() {
        auth.signOut();
    }

    /**
     * Returns the UID of the currently signed-in user, or null if not logged in.
     */
    public String getCurrentUid() {
        FirebaseUser user = auth.getCurrentUser();
        return user != null ? user.getUid() : null;
    }

    // Callback Interfaces

    /**
     * Callback for authentication operations.
     *
     * @param success      true if the operation succeeded
     * @param role         "ADMIN" or "CUSTOMER" (null on failure)
     * @param errorMessage human-readable error or null on success
     */
    public interface AuthCallback {
        void onResult(boolean success, String role, String errorMessage);
    }

    /** Simple callback for legacy stub compatibility */
    public interface OnDataFetchedListener {
        void onFetched(boolean success);
    }
}
