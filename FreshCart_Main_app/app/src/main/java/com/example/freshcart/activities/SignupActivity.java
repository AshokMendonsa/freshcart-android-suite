package com.example.freshcart.activities;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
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

import com.example.freshcart.R;
import com.example.freshcart.firebase.FirebaseManager;
import com.example.freshcart.utils.SessionManager;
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

public class SignupActivity extends AppCompatActivity {

    private static final String TAG = "SignupActivity";

    private EditText etName, etEmail, etPhone, etPassword, etConfirmPassword;
    private Button btnSignup;
    private LinearLayout googleLayout;
    private ProgressBar progressBar;

    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private CredentialManager credentialManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_signup);
        com.example.freshcart.utils.FirebaseCartManager.INSTANCE.init(this);

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        auth = FirebaseAuth.getInstance();
        db   = FirebaseFirestore.getInstance();
        credentialManager = CredentialManager.create(this);

        etName           = findViewById(R.id.etName);
        etEmail          = findViewById(R.id.etEmail);
        etPhone          = findViewById(R.id.etPhone);
        etPassword       = findViewById(R.id.etPassword);
        etConfirmPassword = findViewById(R.id.etConfirmPassword);
        btnSignup        = findViewById(R.id.btnSignup);
        googleLayout     = findViewById(R.id.googleLayout);
        progressBar      = findViewById(R.id.progressBar);

        // Back button
        View btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        // Google Sign-Up button - direct CredentialManager flow (no LoginActivity bounce)
        if (googleLayout != null) {
            googleLayout.setOnClickListener(v -> {
                setLoading(true);
                launchGoogleSignIn();
            });
        }

        // "Already have an account? Sign In" link
        View txtLogin = findViewById(R.id.txtLogin);
        if (txtLogin != null) {
            txtLogin.setOnClickListener(v -> {
                startActivity(new Intent(SignupActivity.this, LoginActivity.class));
                finish();
            });
        }

        // Pre-fill email if navigated from "Account Not Found" dialog in LoginActivity
        String prefillEmail = getIntent().getStringExtra("prefill_email");
        if (prefillEmail != null && !prefillEmail.isEmpty() && etEmail != null) {
            etEmail.setText(prefillEmail);
            if (etName != null) etName.requestFocus();
        }

        btnSignup.setOnClickListener(v -> performSignup());
    }

    //  Email/Password Registration

    private void performSignup() {
        String name            = etName.getText().toString().trim();
        String email           = etEmail.getText().toString().trim();
        String phone           = etPhone.getText().toString().trim();
        String password        = etPassword.getText().toString().trim();
        String confirmPassword = etConfirmPassword.getText().toString().trim();

        if (name.isEmpty()) { etName.setError("Enter your name"); etName.requestFocus(); return; }
        if (email.isEmpty()) { etEmail.setError("Enter email"); etEmail.requestFocus(); return; }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Enter valid email"); etEmail.requestFocus(); return;
        }
        if (phone.isEmpty()) { etPhone.setError("Enter phone number"); etPhone.requestFocus(); return; }
        if (phone.length() != 10) { etPhone.setError("Phone number must be 10 digits"); etPhone.requestFocus(); return; }
        if (password.isEmpty()) { etPassword.setError("Enter password"); etPassword.requestFocus(); return; }
        if (password.length() < 6) { etPassword.setError("Password must be at least 6 characters"); etPassword.requestFocus(); return; }
        if (!password.equals(confirmPassword)) { etConfirmPassword.setError("Passwords do not match"); etConfirmPassword.requestFocus(); return; }

        setLoading(true);

        FirebaseManager.getInstance().registerUser(name, email, phone, password, (success, role, errorMessage) -> {
            if (success) {
                FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                if (user != null) {
                    // Send verification email, then sign out
                    user.sendEmailVerification().addOnCompleteListener(verifyTask -> {
                        FirebaseAuth.getInstance().signOut();
                        setLoading(false);
                        new androidx.appcompat.app.AlertDialog.Builder(SignupActivity.this)
                                .setTitle("Account Created")
                                .setMessage("Registration successful!\n\nA verification link has been sent to:\n" + email
                                        + "\n\nThe link expires in 24 hours. Please verify your email, then log in.\n\nIf the link expires, we'll help you resend it on the login page.")
                                .setPositiveButton("Go to Login", (dialog, which) -> {
                                    Intent intent = new Intent(SignupActivity.this, LoginActivity.class);
                                    intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                                    startActivity(intent);
                                    finish();
                                })
                                .setCancelable(false)
                                .show();
                    });
                } else {
                    setLoading(false);
                }
            } else {
                setLoading(false);
                Toast.makeText(SignupActivity.this, "Registration failed: " + errorMessage, Toast.LENGTH_LONG).show();
            }
        });
    }

    //  Google Sign-Up - CredentialManager API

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
                            Log.e(TAG, "Google credential error (fallback=" + useFallback + ")", e);
                            if (!useFallback && e instanceof NoCredentialException) {
                                Log.d(TAG, "Retrying with GetSignInWithGoogleOption fallback");
                                launchGoogleSignInWithFallback(true);
                            } else {
                                setLoading(false);
                                String msg = (e instanceof NoCredentialException)
                                        ? "No Google account found. Please add a Google account in device Settings."
                                        : "Google sign-up failed: " + e.getMessage();
                                Toast.makeText(SignupActivity.this, msg, Toast.LENGTH_LONG).show();
                            }
                        }
                    }
            );
        } catch (Exception e) {
            setLoading(false);
            Log.e(TAG, "Failed to launch Google Sign-In", e);
            Toast.makeText(this, "Google Sign-In error. Ensure SHA-1 is added to Firebase Console.", Toast.LENGTH_LONG).show();
        }
    }

    private void handleCredentialResult(GetCredentialResponse result) {
        if (result.getCredential() instanceof CustomCredential) {
            CustomCredential custom = (CustomCredential) result.getCredential();
            if (GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(custom.getType())) {
                try {
                    GoogleIdTokenCredential googleCredential =
                            GoogleIdTokenCredential.createFrom(custom.getData());
                    firebaseAuthWithGoogle(
                            googleCredential.getIdToken(),
                            googleCredential.getDisplayName(),
                            googleCredential.getId());
                } catch (Exception e) {
                    setLoading(false);
                    Log.e(TAG, "Failed to parse Google credential", e);
                    Toast.makeText(this, "Failed to process Google account.", Toast.LENGTH_SHORT).show();
                }
            } else {
                setLoading(false);
                Toast.makeText(this, "Unsupported credential type.", Toast.LENGTH_SHORT).show();
            }
        } else {
            setLoading(false);
            Toast.makeText(this, "Unexpected credential format.", Toast.LENGTH_SHORT).show();
        }
    }

    private void firebaseAuthWithGoogle(String idToken, String displayName, String email) {
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        auth.signInWithCredential(credential)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        FirebaseUser user = auth.getCurrentUser();
                        if (user != null) {
                            db.collection("users").document(user.getUid()).get()
                                    .addOnSuccessListener(doc -> {
                                        if (doc.exists()) {
                                            // Account already exists - log them in directly
                                            String role    = doc.getString("role");
                                            String name    = doc.getString("name");
                                            String phone   = doc.getString("phone");
                                            String address = doc.getString("address");
                                            String safeEmail = (email != null) ? email :
                                                    (user.getEmail() != null ? user.getEmail() : "");
                                            String effectiveName = (name != null && !name.isEmpty()) ? name :
                                                    (displayName != null ? displayName : safeEmail);
                                            String effectiveRole = (role != null && !role.isEmpty()) ? role : "CUSTOMER";

                                            SessionManager session = new SessionManager(SignupActivity.this);
                                            session.createLoginSession(
                                                    user.getUid(), effectiveName, safeEmail,
                                                    phone != null ? phone : "",
                                                    address != null ? address : "",
                                                    effectiveRole);
                                            setLoading(false);
                                            Toast.makeText(this,
                                                    "Account already exists! Signing you in as " + effectiveName + ".",
                                                    Toast.LENGTH_SHORT).show();
                                            routeByRole(effectiveRole);
                                        } else {
                                            // New Google user - auto-create CUSTOMER profile
                                            createGoogleCustomerProfile(user, displayName, email);
                                        }
                                    })
                                    .addOnFailureListener(e -> {
                                        setLoading(false);
                                        Toast.makeText(this, "Failed to verify account status. Check connection.", Toast.LENGTH_SHORT).show();
                                        auth.signOut();
                                    });
                        }
                    } else {
                        setLoading(false);
                        String err = task.getException() != null ? task.getException().getMessage() : "Unknown error";
                        Log.e(TAG, "Google Firebase auth failed: " + err);
                        Toast.makeText(this, "Google sign-up failed: " + err, Toast.LENGTH_LONG).show();
                    }
                });
    }

    /**
     * Creates a new CUSTOMER profile for a Google-authenticated user.
     * Google accounts are already email-verified by Google - no verification email needed.
     */
    private void createGoogleCustomerProfile(FirebaseUser user, String displayName, String email) {
        String safeName  = (displayName != null && !displayName.isEmpty()) ? displayName : "Google User";
        String safeEmail = (email != null && !email.isEmpty()) ? email :
                (user.getEmail() != null ? user.getEmail() : "");
        String username = safeEmail.contains("@")
                ? safeEmail.substring(0, safeEmail.indexOf("@"))
                : "user" + System.currentTimeMillis();

        Map<String, Object> profile = new HashMap<>();
        profile.put("userId", user.getUid());
        profile.put("name", safeName);
        profile.put("email", safeEmail);
        profile.put("phone", "");
        profile.put("address", "");
        profile.put("role", "CUSTOMER");
        profile.put("createdAt", System.currentTimeMillis());
        profile.put("signupMethod", "google");

        db.collection("users").document(user.getUid()).set(profile)
                .addOnSuccessListener(unused -> {
                    setLoading(false);
                    SessionManager session = new SessionManager(this);
                    session.createLoginSession(user.getUid(), safeName, safeEmail, "", "", "CUSTOMER");
                    Toast.makeText(this, "Welcome to FreshCart, " + safeName + "!", Toast.LENGTH_SHORT).show();
                    // Google accounts are pre-verified - go directly to home
                    routeByRole("CUSTOMER");
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    Toast.makeText(this, "Account creation failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    auth.signOut();
                });
    }

    //  Role-based routing

    private void routeByRole(String role) {
        Intent intent = new Intent(SignupActivity.this, HomeActivity.class);
        if ("VENDOR".equalsIgnoreCase(role)) {
            intent.putExtra("open_tab", 10);
        } else if ("DELIVERY".equalsIgnoreCase(role)) {
            intent.putExtra("open_tab", 20);
        } else {
            intent.putExtra("open_tab", 0);
        }
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    //  UI Helpers

    private void setLoading(boolean isLoading) {
        if (btnSignup != null) {
            btnSignup.setEnabled(!isLoading);
            btnSignup.setAlpha(isLoading ? 0.7f : 1.0f);
        }
        if (googleLayout != null) googleLayout.setEnabled(!isLoading);
        if (progressBar != null) progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
    }
}