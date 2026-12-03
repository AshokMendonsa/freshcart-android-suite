package com.example.freshcart.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.freshcart.R;
import com.example.freshcart.firebase.FirebaseManager;
import com.example.freshcart.firebase.UserRepository;
import com.example.freshcart.utils.SessionManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class ProfileActivity extends AppCompatActivity {

    private EditText etName, etPhone, etEmail, etAddress;
    private TextView txtHeaderName, txtHeaderEmail;
    private Button btnSave;
    private View btnActionLogout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        initializeViews();
        loadSavedProfile();
        setupActionListeners();
    }

    private void initializeViews() {
        txtHeaderName  = findViewById(R.id.txtTabHeaderName);
        txtHeaderEmail = findViewById(R.id.txtTabHeaderEmail);

        etName    = findViewById(R.id.etTabProfileName);
        etPhone   = findViewById(R.id.etTabProfilePhone);
        etEmail   = findViewById(R.id.etTabProfileEmail);
        etAddress = findViewById(R.id.etTabProfileAddress);

        btnSave   = findViewById(R.id.btnTabSaveProfile);

        btnActionLogout  = findViewById(R.id.btnActionLogout);
    }

    private void loadSavedProfile() {
        SessionManager session = new SessionManager(this);
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();

        String name = session.getUserName();
        String email = session.getUserEmail();
        String phone = session.getUserPhone();
        String address = session.getUserAddress();
        String role = session.getUserRole();

        if ((email == null || email.isEmpty()) && currentUser != null) {
            email = currentUser.getEmail();
        }

        if (txtHeaderName != null && name != null && !name.isEmpty()) txtHeaderName.setText(name);
        if (txtHeaderEmail != null && email != null && !email.isEmpty()) txtHeaderEmail.setText(email);

        if (etName != null) etName.setText(name != null ? name : "");
        if (etEmail != null) etEmail.setText(email != null ? email : "");
        if (etPhone != null) etPhone.setText(phone != null ? phone : "");
        if (etAddress != null) etAddress.setText(address != null ? address : "");

        String uid = session.getFirebaseUid();
        if (uid.isEmpty() && currentUser != null) {
            uid = currentUser.getUid();
        }

        if (uid != null && !uid.isEmpty()) {
            UserRepository.getUserDocument(uid, user -> {
                if (user != null) {
                    String fetchedName = user.getName() != null ? user.getName() : "";
                    String fetchedEmail = user.getEmail() != null ? user.getEmail() : "";
                    String fetchedPhone = user.getPhone() != null ? user.getPhone() : "";
                    String fetchedAddress = user.getAddress() != null ? user.getAddress() : "";
                    String fetchedRole = user.getRole() != null ? user.getRole() : "CUSTOMER";

                    if (!fetchedName.isEmpty() && etName != null) {
                        if (txtHeaderName != null) txtHeaderName.setText(fetchedName);
                        etName.setText(fetchedName);
                    }
                    if (!fetchedEmail.isEmpty() && etEmail != null) {
                        if (txtHeaderEmail != null) txtHeaderEmail.setText(fetchedEmail);
                        etEmail.setText(fetchedEmail);
                    }
                    if (!fetchedPhone.isEmpty() && etPhone != null) etPhone.setText(fetchedPhone);
                    if (!fetchedAddress.isEmpty() && etAddress != null) etAddress.setText(fetchedAddress);

                    session.updateUserProfile(fetchedName, fetchedPhone, fetchedEmail, fetchedAddress);
                }
            }, null);
        }
    }

    private void setupActionListeners() {
        if (btnSave != null) btnSave.setOnClickListener(v -> saveProfile());

        View btnActionEditProfile = findViewById(R.id.btnActionEditProfile);
        if (btnActionEditProfile != null) btnActionEditProfile.setOnClickListener(v -> startActivity(new Intent(this, com.example.freshcart.ui.customer.CustomerProfileActivity.class)));

        if (btnActionLogout != null) btnActionLogout.setOnClickListener(v -> logout(v));
    }

    private void saveProfile() {
        String name    = etName != null ? etName.getText().toString().trim() : "";
        String phone   = etPhone != null ? etPhone.getText().toString().trim() : "";
        String email   = etEmail != null ? etEmail.getText().toString().trim() : "";
        String address = etAddress != null ? etAddress.getText().toString().trim() : "";

        if (name.isEmpty() && etName != null) { etName.setError("Required"); etName.requestFocus(); return; }

        SessionManager session = new SessionManager(this);
        session.updateUserProfile(name, phone, email, address);

        if (txtHeaderName != null) txtHeaderName.setText(name);
        if (txtHeaderEmail != null && !email.isEmpty()) txtHeaderEmail.setText(email);

        String uid = session.getFirebaseUid();
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (uid.isEmpty() && currentUser != null) {
            uid = currentUser.getUid();
        }

        if (uid != null && !uid.isEmpty()) {
            UserRepository.updateUserField(uid, "name", name, null, null);
            UserRepository.updateUserField(uid, "phone", phone, null, null);
            UserRepository.updateUserField(uid, "email", email, null, null);
            UserRepository.updateUserField(uid, "address", address, null, null);
        }

        Toast.makeText(this, "Profile updated successfully!", Toast.LENGTH_SHORT).show();
    }

    public void openOrders(View v) { startActivity(new Intent(this, OrderHistoryActivity.class)); }
    public void openRatings(View v) { startActivity(new Intent(this, RatingsActivity.class)); }
    public void openSettings(View v) { startActivity(new Intent(this, SettingsActivity.class)); }

    public void logout(View v) {
        com.example.freshcart.utils.FreshCartNotificationManager.INSTANCE.clearUserSession(this);
        try {
            Intent stopIntent = new Intent(this, com.example.freshcart.services.NotificationListenerService.class);
            stopIntent.putExtra("stop_service", true);
            stopService(stopIntent);
        } catch (Exception ignored) {}
        FirebaseManager.getInstance().logoutUser();
        new SessionManager(this).logoutUser();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
