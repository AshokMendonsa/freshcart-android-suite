package com.freshcart.admin.ui.admin;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.google.android.material.chip.ChipGroup;
import com.google.firebase.database.ChildEventListener;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.freshcart.admin.ui.utils.ImageUtils;

public class AllUsersActivity extends AppCompatActivity {

    private FirebaseFirestore db;
    private RecyclerView recyclerAllUsers;
    private EditText etSearchUsers;
    private ImageButton btnSortUsers;
    private ChipGroup chipGroupUserRoles;

    private List<Map<String, Object>> allUsersList = new ArrayList<>();
    private List<Map<String, Object>> filteredUsersList = new ArrayList<>();
    private UserAdapter userAdapter;
    private int currentSortPosition = 0;

    // Live listener registrations - must be removed in onDestroy to prevent memory leaks
    private ListenerRegistration usersSnapshotListener;
    // RTDB presence: Map of uid → status ("active", "offline", "break")
    private final Map<String, String> presenceMap = new HashMap<>();
    private ChildEventListener presenceChildListener;
    private DatabaseReference presenceRef;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_all_users);

        db = FirebaseFirestore.getInstance();

        ImageView btnBack = findViewById(R.id.btnAllUsersBack);
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        recyclerAllUsers = findViewById(R.id.recyclerAllUsers);
        etSearchUsers = findViewById(R.id.etSearchUsers);
        btnSortUsers = findViewById(R.id.btnSortUsers);
        chipGroupUserRoles = findViewById(R.id.chipGroupUserRoles);

        recyclerAllUsers.setLayoutManager(new LinearLayoutManager(this));
        userAdapter = new UserAdapter(filteredUsersList);
        recyclerAllUsers.setAdapter(userAdapter);

        setupFilters();
        attachLiveListeners();

        com.google.android.material.floatingactionbutton.FloatingActionButton fab = findViewById(R.id.fabScrollToTop);
        recyclerAllUsers.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
                if (dy > 0 && fab.getVisibility() == View.GONE) {
                    fab.setVisibility(View.VISIBLE);
                } else if (dy < 0 && fab.getVisibility() == View.VISIBLE) {
                    // Optional: hide when scrolling up? Or hide only when at top.
                    if (!recyclerView.canScrollVertically(-1)) {
                        fab.setVisibility(View.GONE);
                    }
                }
                
                if (!recyclerView.canScrollVertically(-1)) {
                    fab.setVisibility(View.GONE);
                }
            }
        });
        fab.setOnClickListener(v -> recyclerAllUsers.smoothScrollToPosition(0));

        View fabAddUser = findViewById(R.id.fabAddUser);
        if (fabAddUser != null) {
            fabAddUser.setOnClickListener(v -> showAddUserDialog());
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Clean up live Firestore listener
        if (usersSnapshotListener != null) {
            usersSnapshotListener.remove();
            usersSnapshotListener = null;
        }
        if (presenceRef != null && presenceChildListener != null) {
            presenceRef.removeEventListener(presenceChildListener);
        }
    }

    private void showAddUserDialog() {
        android.app.AlertDialog.Builder builder = new android.app.AlertDialog.Builder(this);
        builder.setTitle("Create New User Account");

        android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
        layout.setOrientation(android.widget.LinearLayout.VERTICAL);
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding, padding, padding);

        EditText etName = new EditText(this);
        etName.setHint("Full Name");
        layout.addView(etName);

        EditText etEmail = new EditText(this);
        etEmail.setHint("Email Address");
        etEmail.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        layout.addView(etEmail);

        EditText etPhone = new EditText(this);
        etPhone.setHint("Phone Number");
        etPhone.setInputType(android.text.InputType.TYPE_CLASS_PHONE);
        layout.addView(etPhone);

        EditText etPassword = new EditText(this);
        etPassword.setHint("Password (Default: FreshCart@123)");
        etPassword.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        layout.addView(etPassword);

        TextView tvRoleLabel = new TextView(this);
        tvRoleLabel.setText("Account Role:");
        tvRoleLabel.setPadding(0, 16, 0, 8);
        layout.addView(tvRoleLabel);

        Spinner spinnerRole = new Spinner(this);
        String[] roles = {"customer", "vendor", "delivery", "admin"};
        ArrayAdapter<String> roleAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, roles);
        spinnerRole.setAdapter(roleAdapter);
        layout.addView(spinnerRole);

        builder.setView(layout);

        builder.setPositiveButton("Create", (dialog, which) -> {
            String name = etName.getText().toString().trim();
            String email = etEmail.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
            String password = etPassword.getText().toString().trim();
            if (password.isEmpty()) password = "FreshCart@123";
            String role = spinnerRole.getSelectedItem().toString();

            if (name.isEmpty() || email.isEmpty()) {
                Toast.makeText(this, "Name and Email are required", Toast.LENGTH_SHORT).show();
                return;
            }

            String newUserId = "user-" + System.currentTimeMillis();
            Map<String, Object> userData = new HashMap<>();
            userData.put("userId", newUserId);
            userData.put("name", name);
            userData.put("email", email);
            userData.put("phone", phone);
            userData.put("password", password);
            userData.put("role", role);
            userData.put("isBanned", false);
            userData.put("activeStatus", "offline");
            userData.put("createdAt", System.currentTimeMillis());
            userData.put("eliteSubscription", false);

            db.collection("users").document(newUserId)
                    .set(userData)
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(this, "User created successfully: " + name, Toast.LENGTH_SHORT).show();
                    })
                    .addOnFailureListener(e -> {
                        Toast.makeText(this, "Failed to create user: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    });
        });
        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    private void setupFilters() {
        btnSortUsers.setOnClickListener(v -> {
            android.widget.PopupMenu popup = new android.widget.PopupMenu(AllUsersActivity.this, v);
            popup.getMenu().add(0, 0, 0, "Recent");
            popup.getMenu().add(0, 1, 0, "Oldest");
            popup.getMenu().add(0, 2, 0, "Name (A-Z)");
            popup.getMenu().add(0, 3, 0, "Name (Z-A)");

            popup.setOnMenuItemClickListener(item -> {
                currentSortPosition = item.getItemId();
                applyFilters();
                return true;
            });
            popup.show();
        });

        etSearchUsers.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                applyFilters();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        chipGroupUserRoles.setOnCheckedChangeListener((group, checkedId) -> applyFilters());
    }

    /**
     * Attaches live real-time listeners:
     * 1. Firestore addSnapshotListener on "users" collection - updates whenever any user doc changes
     * 2. RTDB ChildEventListener on "presence/" - updates online status dots in real-time
     */
    private void attachLiveListeners() {
        // --- 1. Live Firestore snapshot listener ---
        usersSnapshotListener = db.collection("users").addSnapshotListener((queryDocumentSnapshots, error) -> {
            if (error != null) {
                Toast.makeText(this, "Live update error: " + error.getMessage(), Toast.LENGTH_SHORT).show();
                return;
            }
            if (queryDocumentSnapshots == null) return;

            allUsersList.clear();
            for (DocumentSnapshot doc : queryDocumentSnapshots) {
                Map<String, Object> data = doc.getData();
                if (data != null) {
                    data.put("userId", doc.getId());
                    // Overlay the presence status from RTDB (more accurate than Firestore)
                    String rtdbStatus = presenceMap.get(doc.getId());
                    if (rtdbStatus != null) {
                        data.put("activeStatus", rtdbStatus);
                    }
                    allUsersList.add(data);
                }
            }
            applyFilters();
        });

        // --- 2. Live RTDB presence listener ---
        presenceRef = FirebaseDatabase.getInstance().getReference("presence");
        presenceChildListener = new ChildEventListener() {
            @Override
            public void onChildAdded(@NonNull DataSnapshot snapshot, String previousChildName) {
                updatePresenceFromSnapshot(snapshot);
            }

            @Override
            public void onChildChanged(@NonNull DataSnapshot snapshot, String previousChildName) {
                updatePresenceFromSnapshot(snapshot);
            }

            @Override
            public void onChildRemoved(@NonNull DataSnapshot snapshot) {
                presenceMap.remove(snapshot.getKey());
                refreshPresenceInList();
            }

            @Override public void onChildMoved(@NonNull DataSnapshot snapshot, String previousChildName) {}

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                // Presence data unavailable - dots will fall back to Firestore activeStatus
            }
        };
        presenceRef.addChildEventListener(presenceChildListener);
    }

    /** Reads a presence/{uid} snapshot and overlays the status onto the in-memory user list */
    private void updatePresenceFromSnapshot(DataSnapshot snapshot) {
        String uid = snapshot.getKey();
        if (uid == null) return;
        Object statusObj = snapshot.child("status").getValue();
        String status = statusObj != null ? statusObj.toString() : "offline";
        presenceMap.put(uid, status);
        refreshPresenceInList();
    }

    /** Overlays the latest presenceMap onto allUsersList and refreshes the adapter */
    private void refreshPresenceInList() {
        for (Map<String, Object> user : allUsersList) {
            String uid = (String) user.get("userId");
            if (uid == null) continue;
            String rtdbStatus = presenceMap.get(uid);
            if (rtdbStatus != null) {
                user.put("activeStatus", rtdbStatus);
            }
        }
        // Re-apply filters to propagate status changes to filteredUsersList
        applyFilters();
    }

    private void applyFilters() {
        filteredUsersList.clear();
        String query = etSearchUsers.getText().toString().toLowerCase().trim();

        int checkedChipId = chipGroupUserRoles.getCheckedChipId();
        String selectedRole = "all";
        if (checkedChipId == R.id.chipRoleAdmin) selectedRole = "admin";
        else if (checkedChipId == R.id.chipRoleVendor) selectedRole = "vendor";
        else if (checkedChipId == R.id.chipRoleDelivery) selectedRole = "delivery";
        else if (checkedChipId == R.id.chipRoleCustomer) selectedRole = "customer";

        for (Map<String, Object> user : allUsersList) {
            String name = (String) user.get("name");
            String role = (String) user.get("role");
            if (name == null) name = "";
            String normalizedRole = (role == null || role.isEmpty() || "guest".equalsIgnoreCase(role)) ? "customer" : role.toLowerCase();

            boolean matchesSearch = name.toLowerCase().contains(query) ||
                    (user.get("email") != null && ((String) user.get("email")).toLowerCase().contains(query)) ||
                    (user.get("phone") != null && ((String) user.get("phone")).toLowerCase().contains(query));
            boolean matchesRole = "all".equals(selectedRole) || selectedRole.equalsIgnoreCase(normalizedRole);

            if (matchesSearch && matchesRole) {
                filteredUsersList.add(user);
            }
        }

        int sortPosition = currentSortPosition;
        Collections.sort(filteredUsersList, (u1, u2) -> {
            String name1 = (String) u1.get("name");
            if (name1 == null) name1 = "";
            String name2 = (String) u2.get("name");
            if (name2 == null) name2 = "";

            switch (sortPosition) {
                case 1: // Oldest
                case 0: // Recent
                    Object t1 = u1.get("createdAt");
                    if (t1 == null) t1 = u1.get("timestamp");
                    Object t2 = u2.get("createdAt");
                    if (t2 == null) t2 = u2.get("timestamp");

                    if (t1 instanceof Long && t2 instanceof Long) {
                        return sortPosition == 0 ? ((Long) t2).compareTo((Long) t1) : ((Long) t1).compareTo((Long) t2);
                    } else if (t1 instanceof com.google.firebase.Timestamp && t2 instanceof com.google.firebase.Timestamp) {
                        return sortPosition == 0 ? ((com.google.firebase.Timestamp) t2).compareTo((com.google.firebase.Timestamp) t1) : ((com.google.firebase.Timestamp) t1).compareTo((com.google.firebase.Timestamp) t2);
                    } else if (t1 instanceof String && t2 instanceof String) {
                        return sortPosition == 0 ? ((String) t2).compareTo((String) t1) : ((String) t1).compareTo((String) t2);
                    }
                    return sortPosition == 0 ? name2.compareToIgnoreCase(name1) : name1.compareToIgnoreCase(name2);
                case 2: // Name (A-Z)
                    return name1.compareToIgnoreCase(name2);
                case 3: // Name (Z-A)
                    return name2.compareToIgnoreCase(name1);
                default:
                    return 0;
            }
        });

        userAdapter.notifyDataSetChanged();
    }

    private void showComprehensiveUserDetailsDialog(Map<String, Object> user) {
        String userIdStr = (String) user.get("userId");
        if (userIdStr == null && user.get("uid") != null) userIdStr = (String) user.get("uid");
        if (userIdStr == null) return;
        final String finalUserId = userIdStr;

        androidx.appcompat.app.AlertDialog.Builder builder = new androidx.appcompat.app.AlertDialog.Builder(this);
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_comprehensive_user_details, null);
        builder.setView(dialogView);

        androidx.appcompat.app.AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }

        TextView tvTitle = dialogView.findViewById(R.id.tvDialogTitle);
        TextView tvUserId = dialogView.findViewById(R.id.tvUserId);
        ImageView ivProfile = dialogView.findViewById(R.id.ivUserProfile);
        TextView tvName = dialogView.findViewById(R.id.tvUserName);
        TextView tvRole = dialogView.findViewById(R.id.tvUserRole);
        TextView tvStatus = dialogView.findViewById(R.id.tvUserStatus);

        TextView tvEmail = dialogView.findViewById(R.id.tvEmail);
        TextView tvPhone = dialogView.findViewById(R.id.tvPhone);
        TextView tvAddress = dialogView.findViewById(R.id.tvAddress);
        TextView tvLocation = dialogView.findViewById(R.id.tvLocation);

        TextView tvJoinedDate = dialogView.findViewById(R.id.tvJoinedDate);
        TextView tvSub = dialogView.findViewById(R.id.tvSubscription);
        TextView tvWallet = dialogView.findViewById(R.id.tvWalletBalance);
        TextView tvBan = dialogView.findViewById(R.id.tvBanStatus);

        TextView tvPassword = dialogView.findViewById(R.id.tvPassword);
        android.widget.Button btnTogglePwd = dialogView.findViewById(R.id.btnTogglePassword);

        android.widget.Button btnClose = dialogView.findViewById(R.id.btnCloseDialog);
        android.widget.Button btnDelete = dialogView.findViewById(R.id.btnDeleteUser);
        android.widget.Button btnEdit = dialogView.findViewById(R.id.btnEditUser);

        String name = user.get("name") != null ? (String) user.get("name") : "Unnamed User";
        String role = user.get("role") != null ? ((String) user.get("role")).toUpperCase() : "CUSTOMER";
        String emailInfo = user.get("email") != null ? (String) user.get("email") : "N/A";
        String phoneInfo = user.get("phone") != null ? (String) user.get("phone") : (user.get("phoneNumber") != null ? (String) user.get("phoneNumber") : "N/A");
        String addressInfo = user.get("address") != null ? (String) user.get("address") : "N/A";
        
        // Extract richest real GPS & city location info
        String city = (String) user.get("city");
        if (city == null || city.isEmpty()) city = (String) user.get("delivery_city");
        String rawLocation = (String) user.get("location");
        if (rawLocation == null || rawLocation.isEmpty()) rawLocation = (String) user.get("geoAddress");

        Double lat = null;
        Double lng = null;
        Object currentLocObj = user.get("currentLocation");
        if (currentLocObj instanceof com.google.firebase.firestore.GeoPoint) {
            com.google.firebase.firestore.GeoPoint gp = (com.google.firebase.firestore.GeoPoint) currentLocObj;
            lat = gp.getLatitude();
            lng = gp.getLongitude();
        } else if (user.get("latitude") instanceof Number && user.get("longitude") instanceof Number) {
            lat = ((Number) user.get("latitude")).doubleValue();
            lng = ((Number) user.get("longitude")).doubleValue();
        }

        StringBuilder locBuilder = new StringBuilder();
        if (rawLocation != null && !rawLocation.isEmpty()) {
            locBuilder.append(rawLocation);
        } else if (city != null && !city.isEmpty()) {
            locBuilder.append(city);
        }

        if (lat != null && lng != null) {
            if (locBuilder.length() > 0) {
                locBuilder.append("\n📍 GPS: ").append(String.format(java.util.Locale.getDefault(), "%.4f, %.4f", lat, lng));
            } else {
                locBuilder.append("📍 GPS: ").append(String.format(java.util.Locale.getDefault(), "%.4f, %.4f", lat, lng));
            }

            Object updateTimeObj = user.get("lastLocationUpdate");
            if (updateTimeObj instanceof Long) {
                long diff = System.currentTimeMillis() - (Long) updateTimeObj;
                long mins = diff / (1000 * 60);
                if (mins < 60) {
                    locBuilder.append(" (").append(Math.max(1, mins)).append("m ago)");
                } else {
                    long hours = mins / 60;
                    locBuilder.append(" (").append(hours).append("h ago)");
                }
            }
        }

        if (locBuilder.length() == 0) {
            Object addrObj = user.get("addresses");
            if (addrObj instanceof List && !((List<?>) addrObj).isEmpty()) {
                Object firstAddr = ((List<?>) addrObj).get(0);
                if (firstAddr instanceof Map) {
                    Map<?, ?> m = (Map<?, ?>) firstAddr;
                    String aCity = (String) m.get("city");
                    String aLine = (String) m.get("addressLine");
                    if (aLine != null) locBuilder.append(aLine);
                    if (aCity != null) {
                        if (locBuilder.length() > 0) locBuilder.append(", ");
                        locBuilder.append(aCity);
                    }
                }
            }
        }

        String locationInfo = locBuilder.length() > 0 ? locBuilder.toString() : "Not Provided (GPS inactive)";

        if (tvTitle != null) tvTitle.setText(name + " - Profile");
        if (tvUserId != null) tvUserId.setText("ID: " + finalUserId);
        if (tvName != null) tvName.setText(name);
        if (tvRole != null) tvRole.setText(role);
        if (tvEmail != null) tvEmail.setText(emailInfo);
        if (tvPhone != null) tvPhone.setText(phoneInfo);
        if (tvAddress != null) tvAddress.setText(addressInfo);
        if (tvLocation != null) {
            tvLocation.setText(locationInfo);
            if (lat != null && lng != null) {
                final double finalLat = lat;
                final double finalLng = lng;
                final String finalName = name;
                tvLocation.setOnClickListener(v -> {
                    try {
                        Uri gmmIntentUri = Uri.parse("geo:" + finalLat + "," + finalLng + "?q=" + finalLat + "," + finalLng + "(" + Uri.encode(finalName + " Location") + ")");
                        Intent mapIntent = new Intent(Intent.ACTION_VIEW, gmmIntentUri);
                        startActivity(mapIntent);
                    } catch (Exception e) {
                        Toast.makeText(AllUsersActivity.this, "Coordinates: " + finalLat + ", " + finalLng, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        }

        String profileImg = (String) user.get("profileImageUrl");
        if (profileImg == null || profileImg.isEmpty()) profileImg = (String) user.get("profileImageUri");
        if (profileImg == null || profileImg.isEmpty()) profileImg = (String) user.get("photoUrl");
        if (profileImg == null || profileImg.isEmpty()) profileImg = (String) user.get("avatar");
        if (profileImg == null || profileImg.isEmpty()) profileImg = (String) user.get("image");
        if (ivProfile != null) {
            ImageUtils.loadProfileImage(this, profileImg, ivProfile);
        }

        String activeStatus = (String) user.get("activeStatus");
        if (tvStatus != null) {
            if ("active".equalsIgnoreCase(activeStatus)) {
                tvStatus.setText("● Online");
                tvStatus.setTextColor(0xFF10B981);
            } else if ("offline".equalsIgnoreCase(activeStatus)) {
                tvStatus.setText("● Offline");
                tvStatus.setTextColor(0xFF9CA3AF);
            } else {
                tvStatus.setText("● Break");
                tvStatus.setTextColor(0xFFF59E0B);
            }
        }

        Object createdAtObj = user.get("createdAt");
        if (tvJoinedDate != null) {
            if (createdAtObj instanceof Long) {
                java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("MMM dd, yyyy - hh:mm a", java.util.Locale.getDefault());
                tvJoinedDate.setText(sdf.format(new java.util.Date((Long) createdAtObj)));
            } else {
                tvJoinedDate.setText("N/A");
            }
        }

        Boolean elite = false;
        if (user.containsKey("isEliteSubscription") && user.get("isEliteSubscription") instanceof Boolean) {
            elite = (Boolean) user.get("isEliteSubscription");
        }
        boolean isEliteFinalDialog = elite != null && elite;
        if (tvSub != null) {
            tvSub.setText(isEliteFinalDialog ? "Active (VIP Member)" : "Standard (Inactive)");
        }
        androidx.appcompat.widget.SwitchCompat switchElite = dialogView.findViewById(R.id.switchElite);
        if (switchElite != null) {
            switchElite.setOnCheckedChangeListener(null);
            switchElite.setChecked(isEliteFinalDialog);
            switchElite.setOnCheckedChangeListener((buttonView, isChecked) -> {
                long expiryMillis = 0L;
                if (isChecked) {
                    // Give them 1 year manually
                    expiryMillis = System.currentTimeMillis() + (365L * 24 * 60 * 60 * 1000);
                }
                
                java.util.Map<String, Object> updates = new java.util.HashMap<>();
                updates.put("isEliteSubscription", isChecked);
                updates.put("subscriptionExpiry", expiryMillis);
                if (isChecked) updates.put("subscriptionPlan", "Admin Granted");
                else updates.put("subscriptionPlan", null);
                
                db.collection("users").document(finalUserId).update(updates)
                        .addOnSuccessListener(aVoid -> {
                            Toast.makeText(AllUsersActivity.this, "VIP status updated", Toast.LENGTH_SHORT).show();
                            user.put("isEliteSubscription", isChecked);
                            if (tvSub != null) {
                                tvSub.setText(isChecked ? "Active (VIP Member)" : "Standard (Inactive)");
                            }
                        })
                        .addOnFailureListener(e -> {
                            Toast.makeText(AllUsersActivity.this, "Failed to update VIP status", Toast.LENGTH_SHORT).show();
                        });
            });
        }

        Object balObj = user.get("walletBalance");
        if (tvWallet != null) {
            tvWallet.setText((balObj != null ? balObj.toString() : "0") + " FreshCoins");
        }

        Boolean isBanned = (Boolean) user.get("isBanned");
        if (tvBan != null) {
            tvBan.setText(isBanned != null && isBanned ? "Suspended / Banned" : "Active (Good Standing)");
            tvBan.setTextColor(isBanned != null && isBanned ? 0xFFEF4444 : 0xFF10B981);
        }

        String pwd = (String) user.get("password");
        if (pwd == null || pwd.isEmpty()) pwd = (String) user.get("savedPassword");
        final String storedPwd = pwd;

        if (tvPassword != null && btnTogglePwd != null) {
            if (storedPwd != null && !storedPwd.isEmpty()) {
                tvPassword.setText("[••••••••]");
                btnTogglePwd.setText("Show");
                final boolean[] isShown = {false};
                btnTogglePwd.setOnClickListener(v -> {
                    isShown[0] = !isShown[0];
                    if (isShown[0]) {
                        tvPassword.setText(storedPwd);
                        btnTogglePwd.setText("Hide");
                    } else {
                        tvPassword.setText("[••••••••]");
                        btnTogglePwd.setText("Show");
                    }
                });
            } else {
                tvPassword.setText("[Google / Phone Auth]");
                btnTogglePwd.setText("Set Password");
                btnTogglePwd.setOnClickListener(v -> {
                    showSetPasswordDialog(finalUserId, name, tvPassword, btnTogglePwd, user);
                });
            }
        }

        ImageView ivHeaderClose = dialogView.findViewById(R.id.ivHeaderClose);
        if (ivHeaderClose != null) ivHeaderClose.setOnClickListener(v -> dialog.dismiss());
        if (btnClose != null) btnClose.setOnClickListener(v -> dialog.dismiss());
        if (btnEdit != null) btnEdit.setOnClickListener(v -> {
            dialog.dismiss();
            showAdminEditUserDialog(user);
        });
        if (btnDelete != null) btnDelete.setOnClickListener(v -> {
            dialog.dismiss();
            new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Delete Account")
                    .setMessage("Permanently delete " + name + "? This action cannot be undone.")
                    .setPositiveButton("Delete", (d, w) -> {
                        db.collection("users").document(finalUserId).delete()
                                .addOnSuccessListener(res -> Toast.makeText(this, name + " deleted", Toast.LENGTH_SHORT).show());
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        dialog.show();
    }

    private void showSetPasswordDialog(String userIdStr, String userName, TextView tvPassword, android.widget.Button btnTogglePwd, Map<String, Object> user) {
        EditText etNewPassword = new EditText(this);
        etNewPassword.setHint("Enter new password (e.g. Vendor@123)");
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        etNewPassword.setPadding(padding, padding, padding, padding);

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Set Password for " + userName)
                .setMessage("Save a test/login password for this account in Firestore:")
                .setView(etNewPassword)
                .setPositiveButton("Save", (dialog, which) -> {
                    String newPwd = etNewPassword.getText().toString().trim();
                    if (newPwd.isEmpty()) {
                        Toast.makeText(this, "Password cannot be empty", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    db.collection("users").document(userIdStr).update("password", newPwd)
                            .addOnSuccessListener(aVoid -> {
                                Toast.makeText(this, "Password updated in Firestore!", Toast.LENGTH_SHORT).show();
                                user.put("password", newPwd);
                                tvPassword.setText("🔑 Password: " + newPwd);
                                btnTogglePwd.setText("Hide");
                                final boolean[] shown = {true};
                                btnTogglePwd.setOnClickListener(v2 -> {
                                    shown[0] = !shown[0];
                                    if (shown[0]) { tvPassword.setText("🔑 Password: " + newPwd); btnTogglePwd.setText("Hide"); }
                                    else { tvPassword.setText("🔑 Password: [********]"); btnTogglePwd.setText("Show"); }
                                });
                            });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAdminEditUserDialog(Map<String, Object> user) {
        String userIdStr = (String) user.get("userId");
        if (userIdStr == null) return;

        androidx.appcompat.app.AlertDialog.Builder builder = new androidx.appcompat.app.AlertDialog.Builder(this);
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_generic_input, null);
        builder.setView(dialogView);

        androidx.appcompat.app.AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }

        TextView tvTitle = dialogView.findViewById(R.id.tvTitle);
        TextView tvSubTitle = dialogView.findViewById(R.id.tvSubTitle);
        if (tvTitle != null) tvTitle.setText("Edit User Details");
        if (tvSubTitle != null) tvSubTitle.setText("Update user information directly.");

        EditText etName = dialogView.findViewById(R.id.etName);
        EditText etPhone = dialogView.findViewById(R.id.etPhone);
        EditText etAddress = dialogView.findViewById(R.id.etAddress);
        EditText etLocation = dialogView.findViewById(R.id.etLocation);

        etPhone.setVisibility(View.VISIBLE);
        etAddress.setVisibility(View.VISIBLE);
        etLocation.setVisibility(View.VISIBLE);

        String name = user.get("name") != null ? (String) user.get("name") : "";
        String phone = user.get("phone") != null ? (String) user.get("phone") : (user.get("phoneNumber") != null ? (String) user.get("phoneNumber") : "");
        String address = user.get("address") != null ? (String) user.get("address") : "";
        String location = user.get("location") != null ? (String) user.get("location") : "";

        etName.setText(name);
        etPhone.setText(phone);
        etAddress.setText(address);
        etLocation.setText(location);

        dialogView.findViewById(R.id.btnCancel).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(R.id.btnSave).setOnClickListener(v -> {
            String newName = etName.getText().toString().trim();
            String newPhone = etPhone.getText().toString().trim();
            String newAddress = etAddress.getText().toString().trim();
            String newLocation = etLocation.getText().toString().trim();

            if (newName.isEmpty()) {
                Toast.makeText(this, "Name cannot be empty", Toast.LENGTH_SHORT).show();
                return;
            }

            Map<String, Object> updates = new HashMap<>();
            updates.put("name", newName);
            updates.put("phone", newPhone);
            updates.put("address", newAddress);
            updates.put("location", newLocation);

            db.collection("users").document(userIdStr).update(updates)
                    .addOnSuccessListener(aVoid -> {
                        Toast.makeText(this, "User updated successfully!", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                        // No need to manually update allUsersList - snapshotListener will fire automatically
                    })
                    .addOnFailureListener(e -> Toast.makeText(this, "Update failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        });

        dialog.show();
    }

    private void sendRoleChangeEmail(Map<String, Object> user, String newRole) {
        String email = (String) user.get("email");
        if (email == null || email.isEmpty()) {
            Toast.makeText(this, "User has no email associated.", Toast.LENGTH_SHORT).show();
            return;
        }

        String subject = "Congrats! You are a " + newRole + " now";
        String body = "Hello " + (user.get("name") != null ? user.get("name") : "") + ",\n\n" +
                "Congratulations! Your account has been upgraded to a " + newRole.toUpperCase() + " role.\n\n" +
                "Please log in to the FreshCart app and go to your Profile to edit your details and finish your setup.\n\n" +
                "Thank you,\nFreshCart Admin Team";

        Intent intent = new Intent(Intent.ACTION_SENDTO);
        intent.setData(Uri.parse("mailto:"));
        intent.putExtra(Intent.EXTRA_EMAIL, new String[]{email});
        intent.putExtra(Intent.EXTRA_SUBJECT, subject);
        intent.putExtra(Intent.EXTRA_TEXT, body);

        try {
            startActivity(Intent.createChooser(intent, "Send Email Notification..."));
        } catch (android.content.ActivityNotFoundException ex) {
            Toast.makeText(this, "No email clients installed.", Toast.LENGTH_SHORT).show();
        }
    }

    private class UserAdapter extends RecyclerView.Adapter<UserAdapter.UserViewHolder> {
        private List<Map<String, Object>> list;

        public UserAdapter(List<Map<String, Object>> list) {
            this.list = list;
        }

        @NonNull
        @Override
        public UserViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.list_item, parent, false);
            return new UserViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull UserViewHolder holder, int position) {
            Map<String, Object> user = list.get(position);
            String name = (String) user.get("name");
            String email = (String) user.get("email");
            String role = (String) user.get("role");
            String userIdStr = (String) user.get("userId");
            Boolean isBanned = (Boolean) user.get("isBanned");
            String profileImageUrl = (String) user.get("profileImageUrl");
            if (profileImageUrl == null || profileImageUrl.isEmpty()) {
                profileImageUrl = (String) user.get("profileImageUri");
            }
            if (profileImageUrl == null || profileImageUrl.isEmpty()) {
                profileImageUrl = (String) user.get("photoUrl");
            }
            if (profileImageUrl == null || profileImageUrl.isEmpty()) {
                profileImageUrl = (String) user.get("avatar");
            }
            if (profileImageUrl == null || profileImageUrl.isEmpty()) {
                profileImageUrl = (String) user.get("image");
            }
            // activeStatus is now overlaid from RTDB presenceMap (more accurate)
            String activeStatus = (String) user.get("activeStatus");

            if ("active".equalsIgnoreCase(activeStatus)) {
                holder.tvOnlineStatusDot.setText("● Online");
                holder.tvOnlineStatusDot.setTextColor(0xFF10B981); // Green
                holder.tvActiveTime.setVisibility(View.GONE);
            } else if ("offline".equalsIgnoreCase(activeStatus)) {
                holder.tvOnlineStatusDot.setText("● Offline");
                holder.tvOnlineStatusDot.setTextColor(0xFF9CA3AF); // Gray
                holder.tvActiveTime.setVisibility(View.VISIBLE);
                holder.tvActiveTime.setText("Last seen recently");
            } else {
                holder.tvOnlineStatusDot.setText("● Break");
                holder.tvOnlineStatusDot.setTextColor(0xFFF59E0B); // Yellow
                holder.tvActiveTime.setVisibility(View.GONE);
            }

            ImageUtils.loadProfileImage(holder.itemView.getContext(), profileImageUrl, holder.ivProfilePic);
            
            // Auto-unban logic
            Long suspendedUntil = null;
            Object suspendedUntilObj = user.get("suspendedUntil");
            if (suspendedUntilObj instanceof Long) {
                suspendedUntil = (Long) suspendedUntilObj;
            } else if (suspendedUntilObj instanceof com.google.firebase.Timestamp) {
                suspendedUntil = ((com.google.firebase.Timestamp) suspendedUntilObj).getSeconds() * 1000L;
            }

            if (suspendedUntil != null && System.currentTimeMillis() > suspendedUntil && Boolean.TRUE.equals(isBanned)) {
                isBanned = false;
                user.put("isBanned", false);
                user.put("suspendedUntil", null);
                db.collection("users").document(userIdStr).update("isBanned", false, "suspendedUntil", null);
            }

            boolean isPermanentAdmin = "admin1@freshcart.com".equalsIgnoreCase(email) ||
                    "admin1".equalsIgnoreCase(name) ||
                    "superadmin".equalsIgnoreCase(name);

            String displayRole = (role == null || role.isEmpty() || "guest".equalsIgnoreCase(role)) ? "CUSTOMER" : role.toUpperCase();
            holder.tvTitle.setText(name + " (" + displayRole + ")");
            Boolean isElite = (Boolean) user.get("eliteSubscription");
            boolean isEliteFinal = (isElite != null && isElite);
            holder.tvEliteSubscription.setVisibility(View.VISIBLE);
            holder.tvEliteSubscription.setText("Subscription: " + (isEliteFinal ? "True" : "False"));
            holder.tvEliteSubscription.setTextColor(isEliteFinal ? 0xFF10B981 : 0xFFF59E0B);

            boolean isAdminRole = "admin".equalsIgnoreCase(role) || "superadmin".equalsIgnoreCase(role);
            holder.switchBan.setVisibility(isAdminRole ? View.GONE : View.VISIBLE);
            holder.btnSuspend.setVisibility(isAdminRole ? View.GONE : View.VISIBLE);

            // Delete Button Visibility
            if (isPermanentAdmin || "superadmin".equalsIgnoreCase(role)) {
                holder.btnDeleteItem.setVisibility(View.GONE);
            } else {
                holder.btnDeleteItem.setVisibility(View.VISIBLE);
            }

            // Status dot: read from RTDB presence (overlaid onto activeStatus field above)
            holder.tvOnlineStatusDot.setVisibility(View.VISIBLE);
            if ("offline".equalsIgnoreCase(activeStatus)) {
                holder.tvOnlineStatusDot.setTextColor(0xFFEF4444); // red
            } else if ("break".equalsIgnoreCase(activeStatus)) {
                holder.tvOnlineStatusDot.setTextColor(0xFFF59E0B); // orange
            } else {
                holder.tvOnlineStatusDot.setTextColor(0xFF10B981); // green
            }

            Object createdAtObj = user.get("createdAt");
            if (createdAtObj == null) createdAtObj = user.get("timestamp");
            if (createdAtObj != null) {
                long timeMs = 0;
                if (createdAtObj instanceof Long) {
                    timeMs = (Long) createdAtObj;
                } else if (createdAtObj instanceof com.google.firebase.Timestamp) {
                    timeMs = ((com.google.firebase.Timestamp) createdAtObj).getSeconds() * 1000L;
                }

                if (timeMs > 0) {
                    long diff = System.currentTimeMillis() - timeMs;
                    long days = diff / (1000 * 60 * 60 * 24);
                    if (days == 0) {
                        long hours = diff / (1000 * 60 * 60);
                        if (hours == 0) {
                            long mins = Math.max(1, diff / (1000 * 60));
                            holder.tvActiveTime.setText(mins + "m ago");
                        } else {
                            holder.tvActiveTime.setText(hours + "h ago");
                        }
                    } else {
                        holder.tvActiveTime.setText(days + "d ago");
                    }
                    holder.tvActiveTime.setVisibility(View.VISIBLE);
                }
            } else {
                holder.tvActiveTime.setVisibility(View.GONE);
            }

            holder.switchBan.setOnCheckedChangeListener(null);
            holder.switchBan.setChecked(isBanned != null && isBanned);
            holder.switchBan.setText(isBanned != null && isBanned ? "Banned" : "Unbanned");
            holder.switchBan.setEnabled(!isPermanentAdmin);

            final Boolean finalIsBanned = isBanned;
            holder.switchBan.setOnCheckedChangeListener((buttonView, isChecked) -> {
                if (isPermanentAdmin) {
                    holder.switchBan.setChecked(false);
                    Toast.makeText(AllUsersActivity.this, "Superadmin accounts cannot be banned.", Toast.LENGTH_SHORT).show();
                    return;
                }
                db.collection("users").document(userIdStr)
                        .update("isBanned", isChecked, "suspendedUntil", null)
                        .addOnSuccessListener(aVoid -> {
                            holder.switchBan.setText(isChecked ? "Banned" : "Unbanned");
                            Toast.makeText(AllUsersActivity.this, name + " is now " + (isChecked ? "Banned" : "Unbanned"), Toast.LENGTH_SHORT).show();
                            // Snapshot listener auto-refreshes the list
                        });
            });

            holder.btnSuspend.setOnClickListener(v -> {
                if (isPermanentAdmin) {
                    Toast.makeText(AllUsersActivity.this, "Superadmin accounts cannot be suspended.", Toast.LENGTH_SHORT).show();
                    return;
                }

                Long currentSuspendedUntil = null;
                if (user.get("suspendedUntil") instanceof Long) {
                    currentSuspendedUntil = (Long) user.get("suspendedUntil");
                }

                Boolean currentIsBanned = (Boolean) user.get("isBanned");

                int currentActiveIndex = -1;
                if (currentSuspendedUntil != null && System.currentTimeMillis() < currentSuspendedUntil && Boolean.TRUE.equals(currentIsBanned)) {
                    long diff = currentSuspendedUntil - System.currentTimeMillis();
                    if (diff > 24 * 60 * 60 * 1000L) currentActiveIndex = 3;
                    else if (diff > 12 * 60 * 60 * 1000L) currentActiveIndex = 2;
                    else if (diff > 1 * 60 * 60 * 1000L) currentActiveIndex = 1;
                    else if (diff > 0) currentActiveIndex = 0;
                }

                final int activeIdx = currentActiveIndex;
                String[] options = {
                        (activeIdx == 0 ? "● " : "○ ") + "1 Hour",
                        (activeIdx == 1 ? "● " : "○ ") + "12 Hours",
                        (activeIdx == 2 ? "● " : "○ ") + "1 Day",
                        (activeIdx == 3 ? "● " : "○ ") + "1 Week"
                };

                new androidx.appcompat.app.AlertDialog.Builder(AllUsersActivity.this)
                        .setTitle("Suspend " + name)
                        .setItems(options, (dialog, which) -> {
                            long durationMs = 0;
                            if (which == 0) durationMs = 1000 * 60 * 60L;
                            else if (which == 1) durationMs = 1000 * 60 * 60 * 12L;
                            else if (which == 2) durationMs = 1000 * 60 * 60 * 24L;
                            else if (which == 3) durationMs = 1000 * 60 * 60 * 24 * 7L;

                            long suspendUntilMs = System.currentTimeMillis() + durationMs;
                            db.collection("users").document(userIdStr)
                                    .update("isBanned", true, "suspendedUntil", suspendUntilMs)
                                    .addOnSuccessListener(aVoid ->
                                            Toast.makeText(AllUsersActivity.this, name + " suspended for " + options[which], Toast.LENGTH_SHORT).show());
                            // Snapshot listener auto-refreshes
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });

            holder.ivProfilePic.setOnClickListener(v -> {
                if (isPermanentAdmin) {
                    Toast.makeText(AllUsersActivity.this, "Superadmin role is permanent and cannot be modified.", Toast.LENGTH_SHORT).show();
                    return;
                }

                Boolean currentEliteStatus = (Boolean) user.get("eliteSubscription");
                boolean isEliteStatus = (currentEliteStatus != null && currentEliteStatus);
                String normalizedRole = (role == null || role.isEmpty() || "guest".equalsIgnoreCase(role)) ? "customer" : role.toLowerCase();

                String[] options = {
                        ("admin".equals(normalizedRole) ? "● " : "○ ") + "Admin",
                        ("vendor".equals(normalizedRole) ? "● " : "○ ") + "Vendor",
                        ("delivery".equals(normalizedRole) ? "● " : "○ ") + "Delivery",
                        ("customer".equals(normalizedRole) ? "● " : "○ ") + "Customer",
                        "Subscription: " + (isEliteStatus ? "True" : "False")
                };

                new androidx.appcompat.app.AlertDialog.Builder(AllUsersActivity.this)
                        .setTitle("Manage " + name)
                        .setItems(options, (dialog, which) -> {
                            if (which < 4) {
                                String[] roleIds = {"admin", "vendor", "delivery", "customer"};
                                String selectedRole2 = roleIds[which];
                                db.collection("users").document(userIdStr)
                                        .update("role", selectedRole2)
                                        .addOnSuccessListener(aVoid -> {
                                            Toast.makeText(AllUsersActivity.this, name + " is now " + selectedRole2.toUpperCase(), Toast.LENGTH_SHORT).show();
                                            if ("vendor".equals(selectedRole2) || "delivery".equals(selectedRole2)) {
                                                sendRoleChangeEmail(user, selectedRole2);
                                            }
                                            // Snapshot listener auto-refreshes
                                        });
                            } else if (which == 4) {
                                boolean newEliteStatus = !isEliteStatus;
                                db.collection("users").document(userIdStr)
                                        .update("eliteSubscription", newEliteStatus)
                                        .addOnSuccessListener(aVoid ->
                                                Toast.makeText(AllUsersActivity.this, name + " subscription updated to " + newEliteStatus, Toast.LENGTH_SHORT).show());
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });

            holder.itemView.setOnClickListener(v -> {
                if (isPermanentAdmin || "superadmin".equalsIgnoreCase(role)) return;
                showComprehensiveUserDetailsDialog(user);
            });

            holder.btnDeleteItem.setOnClickListener(v -> {
                if (isPermanentAdmin || "superadmin".equalsIgnoreCase(role)) return;

                new androidx.appcompat.app.AlertDialog.Builder(AllUsersActivity.this)
                        .setTitle("Delete User")
                        .setMessage("Are you sure you want to permanently delete " + name + "? This action cannot be undone.")
                        .setPositiveButton("Delete", (dialog, which) -> {
                            db.collection("users").document(userIdStr)
                                    .delete()
                                    .addOnSuccessListener(aVoid ->
                                            Toast.makeText(AllUsersActivity.this, name + " deleted successfully", Toast.LENGTH_SHORT).show())
                                    .addOnFailureListener(e -> Toast.makeText(AllUsersActivity.this, "Failed to delete: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                            // Snapshot listener auto-removes user from list
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        class UserViewHolder extends RecyclerView.ViewHolder {
            TextView tvTitle;
            TextView tvOnlineStatusDot;
            TextView tvActiveTime;
            TextView tvEliteSubscription;
            ImageView ivRoleCheckmark;
            ImageView btnSuspend;
            ImageView btnDeleteItem;
            SwitchCompat switchBan;
            ImageView ivProfilePic;

            public UserViewHolder(@NonNull View itemView) {
                super(itemView);
                tvTitle = itemView.findViewById(R.id.tvChildTitle);
                tvOnlineStatusDot = itemView.findViewById(R.id.tvOnlineStatusDot);
                tvActiveTime = itemView.findViewById(R.id.tvActiveTime);
                tvEliteSubscription = itemView.findViewById(R.id.tvEliteSubscription);
                ivRoleCheckmark = itemView.findViewById(R.id.ivRoleCheckmark);
                btnSuspend = itemView.findViewById(R.id.btnSuspend);
                btnDeleteItem = itemView.findViewById(R.id.btnDeleteItem);
                switchBan = itemView.findViewById(R.id.switchSetting);
                ivProfilePic = itemView.findViewById(R.id.ivStockImage);

                itemView.setPadding(8, 16, 8, 16);
            }
        }
    }
}
