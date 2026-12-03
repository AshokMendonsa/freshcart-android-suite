package com.freshcart.admin.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;
import androidx.core.content.ContextCompat;

import com.freshcart.admin.R;
import com.freshcart.admin.databinding.ActivityRegisterBinding;
import com.freshcart.admin.ui.utils.ThemeUtils;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class RegisterActivity extends AppCompatActivity {

    private ActivityRegisterBinding binding;
    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private CredentialManager credentialManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Apply dynamic theme accent colors appwide
        ThemeUtils.applyTheme(this);

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Initialize Credential Manager (new API for Google Sign-In on play-services-auth 21.x)
        credentialManager = CredentialManager.create(this);

        // Sign Up button click
        binding.btnRegister.setOnClickListener(v -> performRegistration());

        // Back to sign in click
        binding.tvGoToLogin.setOnClickListener(v -> {
            Intent intent = new Intent(RegisterActivity.this, LoginActivity.class);
            startActivity(intent);
            finish();
        });

        // Google Register button - uses Credential Manager API
        android.widget.LinearLayout btnGoogleRegister = findViewById(R.id.btnGoogleRegister);
        if (btnGoogleRegister != null) {
            btnGoogleRegister.setOnClickListener(v -> {
                binding.progressBarRegister.setVisibility(android.view.View.VISIBLE);
                launchGoogleSignIn();
            });
        }
    }

    /**
     * Launches Google Sign-In using the modern Credential Manager API.
     * Required for play-services-auth 21.x which removed the legacy GoogleSignInClient.
     */
    private void launchGoogleSignIn() {
        launchGoogleSignInWithFallback(false);
    }

    /**
     * Try GetGoogleIdOption (fast path, uses cached/authorized accounts).
     * On NoCredentialException (e.g. multiple accounts, first-time use),
     *         fall back to GetSignInWithGoogleOption which always shows the full picker.
     */
    private void launchGoogleSignInWithFallback(boolean useFallback) {
        try {
            GetCredentialRequest request;
            if (useFallback) {
                GetSignInWithGoogleOption signInWithGoogleOption = new GetSignInWithGoogleOption
                        .Builder(getString(R.string.default_web_client_id))
                        .build();
                request = new GetCredentialRequest.Builder()
                        .addCredentialOption(signInWithGoogleOption)
                        .build();
            } else {
                GetGoogleIdOption googleIdOption = new GetGoogleIdOption.Builder()
                        .setFilterByAuthorizedAccounts(false)
                        .setServerClientId(getString(R.string.default_web_client_id))
                        .setAutoSelectEnabled(false)
                        .build();
                request = new GetCredentialRequest.Builder()
                        .addCredentialOption(googleIdOption)
                        .build();
            }

            credentialManager.getCredentialAsync(
                    this,
                    request,
                    null,
                    ContextCompat.getMainExecutor(this),
                    new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                        @Override
                        public void onResult(GetCredentialResponse result) {
                            handleCredentialResult(result);
                        }

                        @Override
                        public void onError(@NonNull GetCredentialException e) {
                            Log.e("GoogleSignIn", "Credential error (fallback=" + useFallback + ")", e);
                            if (!useFallback && e instanceof NoCredentialException) {
                                Log.d("GoogleSignIn", "Retrying with GetSignInWithGoogleOption fallback");
                                launchGoogleSignInWithFallback(true);
                            } else {
                                binding.progressBarRegister.setVisibility(android.view.View.GONE);
                                String msg = (e instanceof NoCredentialException)
                                        ? "No Google account found. Please add a Google account to your device."
                                        : "Google sign-up failed: " + e.getMessage();
                                Toast.makeText(RegisterActivity.this, msg, Toast.LENGTH_LONG).show();
                            }
                        }
                    }
            );
        } catch (Exception e) {
            binding.progressBarRegister.setVisibility(android.view.View.GONE);
            Log.e("GoogleSignIn", "Failed to launch Google Sign-In", e);
            Toast.makeText(this, "Google Sign-In setup error. Ensure SHA-1 is added to Firebase Console.", Toast.LENGTH_LONG).show();
        }
    }

    /**
     * Processes the credential returned by Credential Manager.
     */
    private void handleCredentialResult(GetCredentialResponse result) {
        if (result.getCredential() instanceof CustomCredential) {
            CustomCredential customCredential = (CustomCredential) result.getCredential();
            if (GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(customCredential.getType())) {
                try {
                    GoogleIdTokenCredential googleIdTokenCredential =
                            GoogleIdTokenCredential.createFrom(customCredential.getData());
                    String idToken = googleIdTokenCredential.getIdToken();
                    String displayName = googleIdTokenCredential.getDisplayName();
                    String email = googleIdTokenCredential.getId();
                    firebaseAuthWithGoogle(idToken, displayName, email);
                } catch (Exception e) {
                    binding.progressBarRegister.setVisibility(android.view.View.GONE);
                    Log.e("GoogleSignIn", "Failed to parse Google credential", e);
                    Toast.makeText(this, "Failed to process Google account.", Toast.LENGTH_SHORT).show();
                }
            } else {
                binding.progressBarRegister.setVisibility(android.view.View.GONE);
                Toast.makeText(this, "Unsupported credential type.", Toast.LENGTH_SHORT).show();
            }
        } else {
            binding.progressBarRegister.setVisibility(android.view.View.GONE);
            Toast.makeText(this, "Unexpected credential format.", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Handles account creation and auto-saving metadata to Firestore.
     */
    private void performRegistration() {
        String name = binding.etRegisterName.getText().toString().trim();
        String username = binding.etRegisterUsername.getText().toString().trim();
        String email = binding.etRegisterEmail.getText().toString().trim();
        String password = binding.etRegisterPassword.getText().toString().trim();
        String phone = binding.etRegisterPhone.getText().toString().trim();
        String address = binding.etRegisterAddress.getText().toString().trim();
        String location = binding.etRegisterLocation.getText().toString().trim();
        String role = "pending";

        if (name.isEmpty() || username.isEmpty() || email.isEmpty() || password.isEmpty() || phone.isEmpty() || address.isEmpty() || location.isEmpty()) {
            Toast.makeText(this, "Please fill in all fields", Toast.LENGTH_SHORT).show();
            return;
        }

        if (password.length() < 6) {
            Toast.makeText(this, "Password must be at least 6 characters", Toast.LENGTH_SHORT).show();
            return;
        }

        binding.progressBarRegister.setVisibility(android.view.View.VISIBLE);
        binding.btnRegister.setEnabled(false);
        binding.btnRegister.setAlpha(0.7f);

        Toast.makeText(this, "Creating account...", Toast.LENGTH_SHORT).show();

        // Register with Firebase Auth
        auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user != null) {
                        user.sendEmailVerification()
                                .addOnCompleteListener(task -> {
                                    if (task.isSuccessful()) {
                                        Toast.makeText(RegisterActivity.this, "Verification email sent. Please check your inbox.", Toast.LENGTH_LONG).show();
                                    } else {
                                        Toast.makeText(RegisterActivity.this, "Failed to send verification email.", Toast.LENGTH_SHORT).show();
                                    }
                                    saveUserProfileAndRoute(user.getUid(), name, username, email, role, phone, address, location, password);
                                });
                    }
                })
                .addOnFailureListener(e -> {
                    binding.progressBarRegister.setVisibility(android.view.View.GONE);
                    binding.btnRegister.setEnabled(true);
                    binding.btnRegister.setAlpha(1.0f);
                    Toast.makeText(RegisterActivity.this, "Registration failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    /**
     * Saves profile metadata to Firestore, then routes to LoginActivity.
     */
    private void saveUserProfileAndRoute(String uid, String name, String username, String email,
                                         String role, String phone, String address, String location, String password) {
        Map<String, Object> profile = new HashMap<>();
        profile.put("userId", uid);
        profile.put("name", name);
        profile.put("username", username);
        profile.put("email", email);
        // password is NOT stored in Firestore for security
        profile.put("role", role);
        profile.put("phone", phone);
        profile.put("address", address);
        profile.put("location", location);

        db.collection("users").document(uid).set(profile)
                .addOnSuccessListener(aVoid -> {
                    getSharedPreferences("freshcart_prefs", MODE_PRIVATE)
                            .edit()
                            .putString("last_logged_in_email", email)
                            .apply();

                    Toast.makeText(RegisterActivity.this,
                            "Registration submitted! A verification email has been sent to:\n" + email
                                    + "\n\nThe link expires in 24 hours. If it expires, log in and we'll offer to resend it.",
                            Toast.LENGTH_LONG).show();

                    // Sign out because auth automatically signs in the user
                    auth.signOut();

                    Intent intent = new Intent(RegisterActivity.this, LoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                })
                .addOnFailureListener(e -> {
                    // ATOMIC ROLLBACK: delete the Auth user if Firestore profile save fails
                    FirebaseUser user = auth.getCurrentUser();
                    if (user != null && user.getUid().equals(uid)) {
                        user.delete().addOnCompleteListener(task -> {
                            binding.progressBarRegister.setVisibility(android.view.View.GONE);
                            binding.btnRegister.setEnabled(true);
                            binding.btnRegister.setAlpha(1.0f);
                            Toast.makeText(RegisterActivity.this, "Registration blocked by server rules. Account rolled back. Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                        });
                    } else {
                        binding.progressBarRegister.setVisibility(android.view.View.GONE);
                        binding.btnRegister.setEnabled(true);
                        binding.btnRegister.setAlpha(1.0f);
                        Toast.makeText(RegisterActivity.this, "Failed to save profile: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
    }

    /**
     * Signs in to Firebase using the Google ID token and handles new vs existing user.
     */
    private void firebaseAuthWithGoogle(String idToken, String displayName, String email) {
        binding.progressBarRegister.setVisibility(android.view.View.VISIBLE);
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        auth.signInWithCredential(credential)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        FirebaseUser user = auth.getCurrentUser();
                        if (user != null) {
                            db.collection("users").document(user.getUid()).get()
                                .addOnSuccessListener(doc -> {
                                    if (doc.exists()) {
                                        // Already registered - redirect to login
                                        Toast.makeText(this, "Account already exists! Logging in...", Toast.LENGTH_SHORT).show();
                                        Intent intent = new Intent(RegisterActivity.this, LoginActivity.class);
                                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                        startActivity(intent);
                                        finish();
                                    } else {
                                        // New user - create profile
                                        String safeName = (displayName != null && !displayName.isEmpty()) ? displayName : "Google User";
                                        String safeEmail = (email != null && !email.isEmpty()) ? email : (user.getEmail() != null ? user.getEmail() : "");
                                        String username = safeEmail.contains("@")
                                                ? safeEmail.substring(0, safeEmail.indexOf("@"))
                                                : "user" + System.currentTimeMillis();
                                        saveUserProfileAndRoute(user.getUid(), safeName, username, safeEmail,
                                                "pending", "0000000000", "Not Provided", "Not Provided", "");
                                    }
                                })
                                .addOnFailureListener(e -> {
                                    binding.progressBarRegister.setVisibility(android.view.View.GONE);
                                    Toast.makeText(this, "Failed to verify account status.", Toast.LENGTH_SHORT).show();
                                });
                        }
                    } else {
                        binding.progressBarRegister.setVisibility(android.view.View.GONE);
                        String errorMsg = task.getException() != null ? task.getException().getMessage() : "Unknown error";
                        Log.e("GoogleSignIn", "Firebase auth with Google failed: " + errorMsg);
                        Toast.makeText(this, "Authentication Failed: " + errorMsg, Toast.LENGTH_SHORT).show();
                    }
                });
    }
}
