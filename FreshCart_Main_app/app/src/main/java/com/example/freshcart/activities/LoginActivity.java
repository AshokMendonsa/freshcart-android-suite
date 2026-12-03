package com.example.freshcart.activities;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;
import androidx.core.content.ContextCompat;

import java.util.concurrent.Executor;

import com.example.freshcart.R;
import com.example.freshcart.firebase.UserRepository;
import com.example.freshcart.firebase.FirebaseManager;
import com.example.freshcart.utils.SessionManager;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.GoogleAuthProvider;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class LoginActivity extends AppCompatActivity {

    private static final String TAG = "LoginActivity";

    private TextView txtSignup, txtForgot, txtSkip;
    private LinearLayout googleLayout;
    private Button btnLogin;
    private EditText etEmail, etPassword;
    private ProgressBar progressBar;

    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private CredentialManager credentialManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        com.example.freshcart.utils.FirebaseCartManager.INSTANCE.init(this);

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        auth = FirebaseAuth.getInstance();
        db   = FirebaseFirestore.getInstance();

        // Modern Credential Manager API (required for play-services-auth 21.x)
        credentialManager = CredentialManager.create(this);

        btnLogin    = findViewById(R.id.btnLogin);
        txtSignup   = findViewById(R.id.txtSignup);
        txtForgot   = findViewById(R.id.txtForgot);
        googleLayout = findViewById(R.id.googleLayout);
        txtSkip     = findViewById(R.id.txtSkip);
        etEmail     = findViewById(R.id.etEmail);
        etPassword  = findViewById(R.id.etPassword);
        progressBar  = findViewById(R.id.progressBar);

        btnLogin.setOnClickListener(view -> performLogin());

        txtSignup.setOnClickListener(v ->
                startActivity(new Intent(LoginActivity.this, SignupActivity.class)));

        // Forgot password - sends Firebase password-reset email
        txtForgot.setOnClickListener(v -> {
            String email = etEmail.getText().toString().trim();
            if (email.isEmpty()) {
                etEmail.setError("Enter your email first");
                etEmail.requestFocus();
                return;
            }
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                etEmail.setError("Enter a valid email address");
                etEmail.requestFocus();
                return;
            }
            setLoading(true);
            auth.sendPasswordResetEmail(email).addOnCompleteListener(task -> {
                setLoading(false);
                if (task.isSuccessful()) {
                    new androidx.appcompat.app.AlertDialog.Builder(this)
                            .setTitle("Password Reset Sent")
                            .setMessage("A password reset link has been sent to:\n" + email
                                    + "\n\nCheck your inbox and spam folder.")
                            .setPositiveButton("OK", null)
                            .show();
                } else {
                    String err = task.getException() != null ? task.getException().getMessage() : "Failed";
                    Toast.makeText(this, "Error: " + err, Toast.LENGTH_LONG).show();
                }
            });
        });

        // Google Sign-In button - modern CredentialManager flow
        if (googleLayout != null) {
            googleLayout.setOnClickListener(v -> {
                setLoading(true);
                launchGoogleSignIn();
            });
        }

        if (txtSkip != null) {
            txtSkip.setOnClickListener(v -> {
                startActivity(new Intent(LoginActivity.this, HomeActivity.class));
                finish();
            });
        }

        // Auto-trigger Google sign-in if launched from SignupActivity
        if (getIntent().getBooleanExtra("start_google_login", false) && googleLayout != null) {
            googleLayout.performClick();
        }
    }

    //  Email/Password Login

    private void performLogin() {
        String email = etEmail.getText().toString().trim();
        String pass  = etPassword.getText().toString().trim();

        if (email.isEmpty() || pass.isEmpty()) {
            Toast.makeText(this, "Please enter email and password", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Please enter a valid email address");
            etEmail.requestFocus();
            return;
        }

        setLoading(true);

        auth.signInWithEmailAndPassword(email, pass)
                .addOnSuccessListener(authResult -> {
                    FirebaseUser fbUser = authResult.getUser();
                    if (fbUser == null) {
                        setLoading(false);
                        Toast.makeText(this, "Login failed. Please try again.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    // Reload user to get fresh token/verification state from server
                    fbUser.reload().addOnCompleteListener(reloadTask -> {
                        FirebaseUser refreshedUser = auth.getCurrentUser();
                        if (refreshedUser == null) { setLoading(false); return; }

                        if (!refreshedUser.isEmailVerified()) {
                            // Sign out AFTER capturing reference - so we can still resend
                            final FirebaseUser userForResend = refreshedUser;
                            auth.signOut();
                            setLoading(false);
                            showVerificationDialog(userForResend, email);
                            return;
                        }

                        // Verified - fetch Firestore profile and route
                        String uid = refreshedUser.getUid();
                        SessionManager session = new SessionManager(LoginActivity.this);
                        UserRepository.getUserDocument(uid, user -> {
                            setLoading(false);
                            String name     = (user != null && user.getName()    != null) ? user.getName()    : email.split("@")[0];
                            String phone    = (user != null && user.getPhone()   != null) ? user.getPhone()   : "";
                            String address  = (user != null && user.getAddress() != null) ? user.getAddress() : "";
                            String userRole = (user != null && user.getRole()    != null) ? user.getRole()    : "CUSTOMER";
                            session.createLoginSession(uid, name, email, phone, address, userRole);
                            routeByRole(userRole);
                        }, error -> {
                            setLoading(false);
                            session.createLoginSession(uid, email.split("@")[0], email, "", "", "CUSTOMER");
                            routeByRole("CUSTOMER");
                        });
                    });
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    if (e instanceof FirebaseAuthInvalidUserException) {
                        showAccountNotFoundDialog(email);
                    } else if (e instanceof FirebaseAuthInvalidCredentialsException) {
                        Toast.makeText(this,
                                "Incorrect password. Try again or use \"Forgot Password?\".",
                                Toast.LENGTH_LONG).show();
                    } else {
                        String msg = e.getMessage() != null ? e.getMessage() : "Login failed";
                        Toast.makeText(this, "Login failed: " + msg, Toast.LENGTH_LONG).show();
                    }
                });
    }

    /**
     * Shows a dialog when email is not verified.
     * Allows the user to resend the verification link even if the old one expired.
     * signOut() has already been called; we use the stale FirebaseUser reference
     * just for sendEmailVerification() which works with a fresh sign-in token internally.
     * To reliably resend we sign the user back in temporarily.
     */
    private void showVerificationDialog(FirebaseUser staleUser, String email) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Email Not Verified")
                .setMessage("Your email address is not verified.\n\n"
                        + "The verification link may have expired (links expire after 24 hours).\n\n"
                        + "Would you like us to resend a fresh verification link to:\n" + email + "?")
                .setPositiveButton("Resend Verification Email", (dialog, which) -> {
                    // Re-sign-in is needed to get a valid token for resend
                    // We can't do that without password, so use sendEmailVerification via
                    // a fresh sign-in - instead prompt password re-entry if needed.
                    // Since staleUser may still have a valid token for a few minutes, try directly:
                    setLoading(true);
                    staleUser.sendEmailVerification()
                            .addOnSuccessListener(unused -> {
                                setLoading(false);
                                new androidx.appcompat.app.AlertDialog.Builder(LoginActivity.this)
                                        .setTitle("Verification Email Sent")
                                        .setMessage("A new verification link has been sent to:\n" + email
                                                + "\n\nPlease check your inbox and spam folder, then log in again.")
                                        .setPositiveButton("OK", null)
                                        .setCancelable(false)
                                        .show();
                            })
                            .addOnFailureListener(e -> {
                                setLoading(false);
                                // Token fully expired - ask user to enter password for resend
                                showResendWithPasswordDialog(email);
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /**
     * Fallback: if stale token is fully expired, re-authenticate with password to resend.
     */
    private void showResendWithPasswordDialog(String email) {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_resend_verification, null);
        EditText etPass = dialogView != null ? dialogView.findViewById(R.id.etResendPassword) : null;

        // Fallback if dialog layout doesn't exist - just show instructions
        if (etPass == null) {
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Resend Verification")
                    .setMessage("Your session has fully expired.\n\nPlease enter your password in the login form and try signing in again — you will be prompted to resend the verification email immediately.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Confirm Password to Resend")
                .setMessage("Enter your password to send a fresh verification email:")
                .setView(dialogView)
                .setPositiveButton("Send", (dialog, which) -> {
                    String pass = etPass.getText().toString().trim();
                    if (pass.isEmpty()) return;
                    setLoading(true);
                    auth.signInWithEmailAndPassword(email, pass).addOnSuccessListener(ar -> {
                        FirebaseUser user = auth.getCurrentUser();
                        if (user != null) {
                            user.sendEmailVerification().addOnCompleteListener(t -> {
                                auth.signOut();
                                setLoading(false);
                                Toast.makeText(this,
                                        t.isSuccessful()
                                                ? "Verification email sent! Check your inbox."
                                                : "Failed to send. Please try again later.",
                                        Toast.LENGTH_LONG).show();
                            });
                        } else {
                            setLoading(false);
                        }
                    }).addOnFailureListener(e -> {
                        setLoading(false);
                        Toast.makeText(this, "Incorrect password.", Toast.LENGTH_SHORT).show();
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Shows a dialog when the email has no registered account, offering to create one. */
    private void showAccountNotFoundDialog(String email) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Account Not Found")
                .setMessage("No FreshCart account found for:\n" + email
                        + "\n\nWould you like to create a new account?")
                .setPositiveButton("Create Account", (dialog, which) -> {
                    Intent intent = new Intent(LoginActivity.this, SignupActivity.class);
                    intent.putExtra("prefill_email", email);
                    startActivity(intent);
                })
                .setNegativeButton("Try Again", null)
                .show();
    }

    //  Google Sign-In - CredentialManager API (play-services-auth 21.x)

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
                // Fallback: GetSignInWithGoogleOption always shows the full Google account picker
                GetSignInWithGoogleOption signInWithGoogleOption = new GetSignInWithGoogleOption
                        .Builder(getString(R.string.default_web_client_id))
                        .build();
                request = new GetCredentialRequest.Builder()
                        .addCredentialOption(signInWithGoogleOption)
                        .build();
            } else {
                // Primary: GetGoogleIdOption (fast, works with previously-used accounts)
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
                            Log.e(TAG, "CredentialManager error (fallback=" + useFallback + ")", e);
                            if (!useFallback && e instanceof NoCredentialException) {
                                // Retry with the full account picker (handles multiple accounts)
                                Log.d(TAG, "Retrying with GetSignInWithGoogleOption fallback");
                                launchGoogleSignInWithFallback(true);
                            } else {
                                setLoading(false);
                                String msg = (e instanceof NoCredentialException)
                                        ? "No Google account found on this device. Please add a Google account in Settings."
                                        : "Google sign-in failed: " + e.getMessage();
                                Toast.makeText(LoginActivity.this, msg, Toast.LENGTH_LONG).show();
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
            CustomCredential customCredential = (CustomCredential) result.getCredential();
            if (GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(customCredential.getType())) {
                try {
                    GoogleIdTokenCredential googleCredential =
                            GoogleIdTokenCredential.createFrom(customCredential.getData());
                    String idToken     = googleCredential.getIdToken();
                    String displayName = googleCredential.getDisplayName();
                    String email       = googleCredential.getId();
                    firebaseAuthWithGoogle(idToken, displayName, email);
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
                            // Check if Firestore profile exists
                            db.collection("users").document(user.getUid()).get()
                                    .addOnSuccessListener(doc -> {
                                        if (doc.exists()) {
                                            // Existing user - fetch role and route correctly
                                            String role = doc.getString("role");
                                            String name = doc.getString("name");
                                            String phone = doc.getString("phone");
                                            String address = doc.getString("address");
                                            String effectiveName = (name != null && !name.isEmpty()) ? name :
                                                    (displayName != null ? displayName : email);
                                            String effectiveRole = (role != null && !role.isEmpty()) ? role : "CUSTOMER";
                                            String effectiveEmail = (email != null && !email.isEmpty()) ? email :
                                                    (user.getEmail() != null ? user.getEmail() : "");

                                            SessionManager session = new SessionManager(LoginActivity.this);
                                            session.createLoginSession(
                                                    user.getUid(), effectiveName, effectiveEmail,
                                                    phone != null ? phone : "",
                                                    address != null ? address : "",
                                                    effectiveRole);

                                            setLoading(false);
                                            Toast.makeText(this, "Welcome, " + effectiveName + "!", Toast.LENGTH_SHORT).show();
                                            routeByRole(effectiveRole);
                                        } else {
                                            // New Google user - offer profile creation
                                            setLoading(false);
                                            showGoogleNewUserDialog(user, displayName, email);
                                        }
                                    })
                                    .addOnFailureListener(e -> {
                                        setLoading(false);
                                        Toast.makeText(this, "Could not verify account. Check connection.", Toast.LENGTH_SHORT).show();
                                        auth.signOut();
                                    });
                        }
                    } else {
                        setLoading(false);
                        String err = task.getException() != null ? task.getException().getMessage() : "Unknown error";
                        Log.e(TAG, "Firebase Google auth failed: " + err);
                        Toast.makeText(this, "Google authentication failed: " + err, Toast.LENGTH_LONG).show();
                    }
                });
    }

    /**
     * When a new Google account is used that has no Firestore profile,
     * offer to auto-create a CUSTOMER account. Google accounts are already email-verified
     * by Google, so no extra verification step is needed.
     */
    private void showGoogleNewUserDialog(FirebaseUser user, String displayName, String email) {
        String safeName  = (displayName != null && !displayName.isEmpty()) ? displayName : "Google User";
        String safeEmail = (email != null && !email.isEmpty()) ? email :
                (user.getEmail() != null ? user.getEmail() : "");

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("New to FreshCart?")
                .setMessage("No account found for:\n" + safeEmail
                        + "\n\nWould you like to create a FreshCart account with this Google account?")
                .setPositiveButton("Yes, Create Account", (dialog, which) -> {
                    setLoading(true);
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
                                routeByRole("CUSTOMER");
                            })
                            .addOnFailureListener(e -> {
                                setLoading(false);
                                Toast.makeText(this, "Account creation failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                                auth.signOut();
                            });
                })
                .setNegativeButton("No, Cancel", (dialog, which) -> auth.signOut())
                .setCancelable(false)
                .show();
    }

    //  Role-based routing

    /**
     * Routes user to HomeActivity with the correct opening tab based on role.
     * VENDOR → tab 10 (Vendor Dashboard)
     * DELIVERY → tab 20 (Delivery Dashboard)
     * CUSTOMER / all others → tab 0 (Home)
     */
    private void routeByRole(String role) {
        Intent intent = new Intent(LoginActivity.this, HomeActivity.class);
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
        if (btnLogin != null) {
            btnLogin.setEnabled(!isLoading);
            btnLogin.setText(isLoading ? "Please wait..." : "SIGN IN");
            btnLogin.setAlpha(isLoading ? 0.7f : 1.0f);
        }
        if (googleLayout != null) googleLayout.setEnabled(!isLoading);
        if (progressBar != null) progressBar.setVisibility(isLoading ? View.VISIBLE : View.GONE);
    }
}