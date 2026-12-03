package com.freshcart.admin.ui.auth;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;

import com.freshcart.admin.R;
import com.freshcart.admin.databinding.ActivityLoginBinding;
import com.freshcart.admin.ui.common.DashboardActivity;
import com.freshcart.admin.ui.utils.ThemeUtils;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;

import java.util.concurrent.Executor;

public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;
    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private CredentialManager credentialManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        android.content.SharedPreferences themePrefs = getSharedPreferences("freshcart_prefs", MODE_PRIVATE);
        boolean isMaterialTheme = themePrefs.getBoolean("material_theme_enabled", true);
        setTheme(isMaterialTheme ? R.style.Theme_FreshCart : R.style.Theme_FreshCart_Default);

        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Apply dynamic theme accent colors appwide
        ThemeUtils.applyTheme(this);

        // Initialize Firebase instances
        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Enable offline persistence
        try {
            FirebaseFirestoreSettings settings = new FirebaseFirestoreSettings.Builder()
                    .setPersistenceEnabled(true)
                    .build();
            db.setFirestoreSettings(settings);
        } catch (Exception e) {
            // Already initialized settings in this run
        }

        // Initialize Credential Manager (new API for Google Sign-In on play-services-auth 21.x)
        credentialManager = CredentialManager.create(this);

        // Prefill email if saved in preferences
        android.content.SharedPreferences prefs = getSharedPreferences("freshcart_prefs", MODE_PRIVATE);
        String lastEmail = prefs.getString("last_logged_in_email", "");
        if (!lastEmail.isEmpty()) {
            binding.etLoginEmail.setText(lastEmail);
        }

        // Sign In Button Click
        binding.btnLogin.setOnClickListener(v -> performLogin());

        // Google Login button - uses Credential Manager API
        android.widget.LinearLayout btnGoogleLogin = findViewById(R.id.btnGoogleLogin);
        if (btnGoogleLogin != null) {
            btnGoogleLogin.setOnClickListener(v -> {
                binding.progressBarLogin.setVisibility(android.view.View.VISIBLE);
                launchGoogleSignIn();
            });
        }

        // Redirect to Register Activity
        binding.tvGoToRegister.setOnClickListener(v -> {
            Intent intent = new Intent(LoginActivity.this, RegisterActivity.class);
            startActivity(intent);
        });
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
                                binding.progressBarLogin.setVisibility(android.view.View.GONE);
                                String msg = (e instanceof NoCredentialException)
                                        ? "No Google account found. Please add a Google account to your device."
                                        : "Google sign-in failed: " + e.getMessage();
                                Toast.makeText(LoginActivity.this, msg, Toast.LENGTH_LONG).show();
                            }
                        }
                    }
            );
        } catch (Exception e) {
            binding.progressBarLogin.setVisibility(android.view.View.GONE);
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
                    String email = googleIdTokenCredential.getId();  // email for Google accounts
                    firebaseAuthWithGoogle(idToken, displayName, email);
                } catch (Exception e) {
                    binding.progressBarLogin.setVisibility(android.view.View.GONE);
                    Log.e("GoogleSignIn", "Failed to parse Google credential", e);
                    Toast.makeText(this, "Failed to process Google account.", Toast.LENGTH_SHORT).show();
                }
            } else {
                binding.progressBarLogin.setVisibility(android.view.View.GONE);
                Toast.makeText(this, "Unsupported credential type.", Toast.LENGTH_SHORT).show();
            }
        } else {
            binding.progressBarLogin.setVisibility(android.view.View.GONE);
            Toast.makeText(this, "Unexpected credential format.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (auth != null && auth.getCurrentUser() != null) {
            binding.progressBarLogin.setVisibility(android.view.View.VISIBLE);
            binding.btnLogin.setEnabled(false);
            binding.btnLogin.setAlpha(0.7f);
            checkUserRoleAndRoute(auth.getCurrentUser().getUid(), false);
        }
    }



    /**
     * Executes credentials validation and signs in to Firebase Auth.
     */
    private void performLogin() {
        String inputEmail = binding.etLoginEmail.getText().toString().trim();
        String password = binding.etLoginPassword.getText().toString().trim();

        if (inputEmail.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Please enter email/username and password", Toast.LENGTH_SHORT).show();
            return;
        }

        binding.progressBarLogin.setVisibility(android.view.View.VISIBLE);
        binding.btnLogin.setEnabled(false);
        binding.btnLogin.setAlpha(0.7f);

        Toast.makeText(this, "Authenticating...", Toast.LENGTH_SHORT).show();

        if (!inputEmail.contains("@")) {
            // Unauthenticated read: try to resolve username
            db.collection("users")
                    .whereEqualTo("username", inputEmail)
                    .get()
                    .addOnSuccessListener(userDocs -> {
                        String resolvedEmail;
                        if (userDocs != null && !userDocs.isEmpty()) {
                            com.google.firebase.firestore.DocumentSnapshot userDoc = userDocs.getDocuments().get(0);
                            resolvedEmail = userDoc.getString("email");
                            if (resolvedEmail == null || resolvedEmail.isEmpty()) {
                                resolvedEmail = inputEmail.equalsIgnoreCase("SuperAdmin") ? "superadmin@freshcart.com" : inputEmail + "@freshcart.com";
                            }
                        } else {
                            resolvedEmail = inputEmail.equalsIgnoreCase("SuperAdmin") ? "superadmin@freshcart.com" : inputEmail + "@freshcart.com";
                        }
                        proceedWithFirebaseAuth(resolvedEmail, password, inputEmail, true);
                    })
                    .addOnFailureListener(e -> {
                        String fallbackEmail = inputEmail.equalsIgnoreCase("SuperAdmin") ? "superadmin@freshcart.com" : inputEmail + "@freshcart.com";
                        proceedWithFirebaseAuth(fallbackEmail, password, inputEmail, true);
                    });
        } else {
            proceedWithFirebaseAuth(inputEmail, password, inputEmail, false);
        }
    }

    private void showLoginError(String message) {
        binding.progressBarLogin.setVisibility(android.view.View.GONE);
        binding.btnLogin.setEnabled(true);
        binding.btnLogin.setAlpha(1.0f);
        Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show();
    }

    private void proceedWithFirebaseAuth(String email, String password, String lastLoggedInInput, boolean usedUsername) {
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser user = authResult.getUser();
                    if (user != null) {
                        // Reload user to get fresh email-verified state from server
                        user.reload().addOnCompleteListener(reloadTask -> {
                            FirebaseUser refreshed = auth.getCurrentUser();
                            if (refreshed == null) {
                                showLoginError("Session error. Please try again.");
                                return;
                            }
                            if (!refreshed.isEmailVerified()) {
                                // Capture reference before signOut so we can still resend
                                final FirebaseUser userForResend = refreshed;
                                auth.signOut();
                                showLoginError(""); // clear loading state
                                showVerificationResendDialog(userForResend, email, password);
                                return;
                            }

                            android.content.SharedPreferences.Editor editor = getSharedPreferences("freshcart_prefs", MODE_PRIVATE).edit();
                            editor.remove("last_logged_in_email");
                            editor.putBoolean("remember_me_enabled", false);
                            editor.putInt("auto_login_count", 0);
                            editor.apply();

                            checkUserRoleAndRoute(refreshed.getUid(), usedUsername);
                        });
                    }
                })
                .addOnFailureListener(e -> {
                    binding.progressBarLogin.setVisibility(android.view.View.GONE);
                    binding.btnLogin.setEnabled(true);
                    binding.btnLogin.setAlpha(1.0f);
                    Toast.makeText(LoginActivity.this, "Authentication failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    /**
     * Shows a dialog informing the user their verification link may be expired,
     * and offers to resend a fresh link. Falls back to password re-auth if token expired.
     */
    private void showVerificationResendDialog(FirebaseUser staleUser, String email, String password) {
        binding.progressBarLogin.setVisibility(android.view.View.GONE);
        binding.btnLogin.setEnabled(true);
        binding.btnLogin.setAlpha(1.0f);

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Email Not Verified")
                .setMessage("Your email address has not been verified.\n\n"
                        + "The verification link may have expired (links expire after 24 hours).\n\n"
                        + "Resend a fresh verification link to:\n" + email + "?")
                .setPositiveButton("Resend Verification Email", (dialog, which) -> {
                    binding.progressBarLogin.setVisibility(android.view.View.VISIBLE);
                    // Try with stale token first
                    staleUser.sendEmailVerification()
                            .addOnSuccessListener(unused -> {
                                binding.progressBarLogin.setVisibility(android.view.View.GONE);
                                new com.google.android.material.dialog.MaterialAlertDialogBuilder(LoginActivity.this)
                                        .setTitle("Verification Email Sent ✓")
                                        .setMessage("A fresh verification link has been sent to:\n" + email
                                                + "\n\nThe link expires in 24 hours. Please verify your email, then log in again.")
                                        .setPositiveButton("OK", null)
                                        .setCancelable(false)
                                        .show();
                            })
                            .addOnFailureListener(e -> {
                                // Stale token expired - re-authenticate to resend
                                resendVerificationWithPassword(email, password);
                            });
                })
                .setNegativeButton("Cancel", null)
                .setCancelable(true)
                .show();
    }

    /**
     * Re-authenticates with password to get a valid token, then resends verification email.
     */
    private void resendVerificationWithPassword(String email, String password) {
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(ar -> {
                    FirebaseUser user = auth.getCurrentUser();
                    if (user != null) {
                        user.sendEmailVerification().addOnCompleteListener(t -> {
                            auth.signOut();
                            binding.progressBarLogin.setVisibility(android.view.View.GONE);
                            Toast.makeText(LoginActivity.this,
                                    t.isSuccessful()
                                            ? "Verification email sent! Check your inbox."
                                            : "Failed to send. Please try again later.",
                                    Toast.LENGTH_LONG).show();
                        });
                    } else {
                        binding.progressBarLogin.setVisibility(android.view.View.GONE);
                    }
                })
                .addOnFailureListener(e -> {
                    binding.progressBarLogin.setVisibility(android.view.View.GONE);
                    Toast.makeText(LoginActivity.this,
                            "Could not resend. Please try signing in again.", Toast.LENGTH_SHORT).show();
                });
    }

    /**
     * Fetches user role from Firestore, validates ban state, and redirects to DashboardActivity.
     */
    private void checkUserRoleAndRoute(String uid, boolean usedUsername) {
        db.collection("config").document("app_settings").get().addOnSuccessListener(configSnap -> {
            boolean maintenance = false;
            long maxAutoLogins = 5;

            if (configSnap.exists()) {
                if (configSnap.getBoolean("maintenanceMode") != null) {
                    maintenance = configSnap.getBoolean("maintenanceMode");
                }
                if (configSnap.getLong("maxAutoLogins") != null) {
                    maxAutoLogins = configSnap.getLong("maxAutoLogins");
                }
            }

            SharedPreferences prefs = getSharedPreferences("freshcart_prefs", MODE_PRIVATE);
            prefs.edit().putInt("max_auto_login_sessions", (int) maxAutoLogins).apply();

            routeUserByRole(uid, maintenance, usedUsername);
        }).addOnFailureListener(e -> {
            routeUserByRole(uid, false, usedUsername);
        });
    }

    /**
     * Reads the user document and navigates to DashboardActivity based on role.
     */
    private void routeUserByRole(String uid, boolean isMaintenance, boolean usedUsername) {
        db.collection("users").document(uid).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists()) {
                        Boolean isBanned = documentSnapshot.getBoolean("isBanned");
                        if (isBanned != null && isBanned) {
                            binding.progressBarLogin.setVisibility(android.view.View.GONE);
                            binding.btnLogin.setEnabled(true);
                            binding.btnLogin.setAlpha(1.0f);
                            Toast.makeText(LoginActivity.this, "Access Denied: This account has been banned.", Toast.LENGTH_LONG).show();
                            auth.signOut();
                            return;
                        }

                        if (documentSnapshot.contains("role")) {
                            String role = documentSnapshot.getString("role");
                            if ("pending".equalsIgnoreCase(role)) {
                                binding.progressBarLogin.setVisibility(android.view.View.GONE);
                                binding.btnLogin.setEnabled(true);
                                binding.btnLogin.setAlpha(1.0f);
                                Toast.makeText(LoginActivity.this, "Access Denied: Your account is pending role assignment. Admin will assign your role within 4 business days.", Toast.LENGTH_LONG).show();
                                auth.signOut();
                                return;
                            }

                            if (isMaintenance && !"admin".equalsIgnoreCase(role) && !"superadmin".equalsIgnoreCase(role)) {
                                binding.progressBarLogin.setVisibility(android.view.View.GONE);
                                binding.btnLogin.setEnabled(true);
                                binding.btnLogin.setAlpha(1.0f);
                                auth.signOut();
                                Intent intent = new Intent(LoginActivity.this, com.freshcart.admin.ui.common.MaintenanceNoticeActivity.class);
                                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                startActivity(intent);
                                finish();
                                return;
                            }

                            if (usedUsername) {
                                db.collection("config").document("store_settings").get().addOnSuccessListener(storeConfig -> {
                                    boolean allowed = false;
                                    boolean masterEnabled = storeConfig.getBoolean("usernameLoginEnabled") != null && storeConfig.getBoolean("usernameLoginEnabled");
                                    
                                    if (masterEnabled) {
                                        if ("admin".equalsIgnoreCase(role) || "superadmin".equalsIgnoreCase(role)) {
                                            allowed = storeConfig.getBoolean("usernameAdminEnabled") != null && storeConfig.getBoolean("usernameAdminEnabled");
                                        } else if ("vendor".equalsIgnoreCase(role)) {
                                            allowed = storeConfig.getBoolean("usernameVendorEnabled") != null && storeConfig.getBoolean("usernameVendorEnabled");
                                        } else if ("delivery".equalsIgnoreCase(role)) {
                                            allowed = storeConfig.getBoolean("usernameDeliveryEnabled") != null && storeConfig.getBoolean("usernameDeliveryEnabled");
                                        } else if ("guest".equalsIgnoreCase(role)) {
                                            allowed = storeConfig.getBoolean("usernameGuestEnabled") != null && storeConfig.getBoolean("usernameGuestEnabled");
                                        }
                                    }

                                    if (!allowed) {
                                        showLoginError("Username sign-in is disabled for your account type. Please use your email address.");
                                        auth.signOut();
                                        return;
                                    }
                                    
                                    finalizeLoginRoute(uid, role);
                                }).addOnFailureListener(e -> {
                                    showLoginError("Unable to verify username permissions. Please check connection.");
                                    auth.signOut();
                                });
                            } else {
                                finalizeLoginRoute(uid, role);
                            }
                        } else {
                            binding.progressBarLogin.setVisibility(android.view.View.GONE);
                            binding.btnLogin.setEnabled(true);
                            binding.btnLogin.setAlpha(1.0f);
                            Toast.makeText(LoginActivity.this, "Access Denied: Role metadata not found.", Toast.LENGTH_LONG).show();
                        }
                    } else {
                        auth.signOut();
                        binding.progressBarLogin.setVisibility(android.view.View.GONE);
                        binding.btnLogin.setEnabled(true);
                        binding.btnLogin.setAlpha(1.0f);
                        Toast.makeText(LoginActivity.this, "Access Denied: Profile records not found or account was deleted.", Toast.LENGTH_LONG).show();
                    }
                })
                .addOnFailureListener(e -> {
                    binding.progressBarLogin.setVisibility(android.view.View.GONE);
                    binding.btnLogin.setEnabled(true);
                    binding.btnLogin.setAlpha(1.0f);
                    Toast.makeText(LoginActivity.this, "Database error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void finalizeLoginRoute(String uid, String role) {
        if ("vendor".equalsIgnoreCase(role) || "delivery".equalsIgnoreCase(role) || "customer".equalsIgnoreCase(role)) {
            binding.progressBarLogin.setVisibility(android.view.View.GONE);
            binding.btnLogin.setEnabled(true);
            binding.btnLogin.setAlpha(1.0f);
            
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("🏪 App Relocated")
                    .setMessage("Please use the FreshCart Main App.")
                    .setCancelable(false)
                    .setPositiveButton("Open Main App", (dialog, which) -> {
                        try {
                            Intent launchIntent = getPackageManager().getLaunchIntentForPackage("com.example.freshcart");
                            if (launchIntent != null) {
                                startActivity(launchIntent);
                            } else {
                                Toast.makeText(this, "Please open FreshCart Main App on your device", Toast.LENGTH_LONG).show();
                            }
                        } catch (Exception e) {
                            Toast.makeText(this, "Please open FreshCart Main App on your device", Toast.LENGTH_LONG).show();
                        }
                    })
                    .setNegativeButton("Sign Out", (dialog, which) -> {
                        auth.signOut();
                    })
                    .show();
            return;
        }

        Toast.makeText(LoginActivity.this, "Access Granted: " + role, Toast.LENGTH_SHORT).show();
        
        Intent intent = new Intent(LoginActivity.this, DashboardActivity.class);
        intent.putExtra("userId", uid);
        intent.putExtra("role", role);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    /**
     * Signs in to Firebase using the Google ID token obtained from Credential Manager.
     */
    private void firebaseAuthWithGoogle(String idToken, String displayName, String email) {
        binding.progressBarLogin.setVisibility(android.view.View.VISIBLE);
        AuthCredential credential = GoogleAuthProvider.getCredential(idToken, null);
        auth.signInWithCredential(credential)
                .addOnCompleteListener(this, task -> {
                    if (task.isSuccessful()) {
                        FirebaseUser user = auth.getCurrentUser();
                        if (user != null) {
                            db.collection("users").document(user.getUid()).get()
                                    .addOnSuccessListener(doc -> {
                                        if (doc.exists()) {
                                            // Existing user - route normally
                                            checkUserRoleAndRoute(user.getUid(), false);
                                        } else {
                                            // New user - offer auto-registration
                                            binding.progressBarLogin.setVisibility(android.view.View.GONE);
                                            showGoogleRegisterPrompt(user, displayName, email);
                                        }
                                    })
                                    .addOnFailureListener(e -> {
                                        binding.progressBarLogin.setVisibility(android.view.View.GONE);
                                        Toast.makeText(this, "Could not verify account. Check connection.", Toast.LENGTH_SHORT).show();
                                        auth.signOut();
                                    });
                        }
                    } else {
                        binding.progressBarLogin.setVisibility(android.view.View.GONE);
                        String errorMsg = task.getException() != null ? task.getException().getMessage() : "Unknown error";
                        Log.e("GoogleSignIn", "Firebase auth with Google failed: " + errorMsg);
                        Toast.makeText(LoginActivity.this, "Authentication Failed: " + errorMsg, Toast.LENGTH_LONG).show();
                    }
                });
    }

    /**
     * When a Google account is used on Login screen but has no profile,
     * offer to create a pending profile. User must wait for admin role assignment.
     */
    private void showGoogleRegisterPrompt(FirebaseUser user, String displayName, String email) {
        String safeName = (displayName != null && !displayName.isEmpty()) ? displayName : "Google User";
        String safeEmail = (email != null && !email.isEmpty()) ? email : (user.getEmail() != null ? user.getEmail() : "");

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("No Account Found")
                .setMessage("No FreshCart Support account is linked to '" + safeEmail
                        + "'.\n\nWould you like to register now?")
                .setPositiveButton("Yes, Register Me", (dialog, which) -> {
                    binding.progressBarLogin.setVisibility(android.view.View.VISIBLE);
                    String username = safeEmail.contains("@")
                            ? safeEmail.substring(0, safeEmail.indexOf("@"))
                            : "user" + System.currentTimeMillis();
                    java.util.Map<String, Object> profile = new java.util.HashMap<>();
                    profile.put("userId", user.getUid());
                    profile.put("name", safeName);
                    profile.put("username", username);
                    profile.put("email", safeEmail);
                    profile.put("role", "pending");
                    profile.put("phone", "");
                    profile.put("createdAt", System.currentTimeMillis());
                    profile.put("signupMethod", "google");
                    db.collection("users").document(user.getUid()).set(profile)
                            .addOnSuccessListener(unused -> {
                                binding.progressBarLogin.setVisibility(android.view.View.GONE);
                                auth.signOut();
                                new com.google.android.material.dialog.MaterialAlertDialogBuilder(LoginActivity.this)
                                        .setTitle("Registration Submitted")
                                        .setMessage("Account registered. An admin will assign your access role. Please log in again once approved.")
                                        .setPositiveButton("OK", null)
                                        .setCancelable(false)
                                        .show();
                            })
                            .addOnFailureListener(e -> {
                                binding.progressBarLogin.setVisibility(android.view.View.GONE);
                                Toast.makeText(LoginActivity.this, "Registration failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                auth.signOut();
                            });
                })
                .setNegativeButton("No, Cancel", (dialog, which) -> {
                    auth.signOut();
                    Toast.makeText(this, "Sign-in cancelled.", Toast.LENGTH_SHORT).show();
                })
                .setCancelable(false)
                .show();
    }
}