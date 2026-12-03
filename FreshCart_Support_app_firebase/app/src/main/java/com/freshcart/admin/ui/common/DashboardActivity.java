package com.freshcart.admin.ui.common;

import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;

import com.freshcart.admin.R;
import com.freshcart.admin.databinding.ActivityDashboardBinding;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.freshcart.admin.ui.common.MapDashboardFragment;
import com.freshcart.admin.ui.vendor.VendorDashboardFragment;
import com.freshcart.admin.ui.vendor.VendorOrderHistoryFragment;
import com.freshcart.admin.ui.common.ProfileSettingsFragment;
import com.freshcart.admin.ui.delivery.DeliveryDashboardFragment;
import com.freshcart.admin.ui.admin.OrderHistoryFragment;
import com.freshcart.admin.ui.admin.SuperadminDashboardFragment;
import com.freshcart.admin.ui.admin.TestLabFragment;
import com.freshcart.admin.ui.delivery.DeliveryActivity;
import com.freshcart.admin.ui.utils.ThemeUtils;
import com.freshcart.admin.ui.auth.LoginActivity;
import com.freshcart.admin.ui.common.ChangelogDialogHelper;

@android.annotation.SuppressLint({"SetTextI18n", "SpellCheckingInspection", "UnprotectedReceiver", "LambdaLast", "ObsoleteSdkInt"})
public class DashboardActivity extends AppCompatActivity {

    private ActivityDashboardBinding binding;
    private FirebaseAuth auth;
    private FirebaseFirestore db;

    private String userId;
    private String userRole = "";
    private String userName = "";
    private String userEmail = "";
    private String targetTab = "";

    // Track current tab to avoid redundant reloads
    private int currentNavItemId = -1;
    private boolean isInitialLoad = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        SharedPreferences themePrefs = getSharedPreferences("freshcart_prefs", MODE_PRIVATE);
        boolean isMaterialTheme = themePrefs.getBoolean("material_theme_enabled", true);
        setTheme(isMaterialTheme ? R.style.Theme_FreshCart : R.style.Theme_FreshCart_Default);

        super.onCreate(savedInstanceState);
        binding = ActivityDashboardBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Get extras from Login routing
        userId = getIntent().getStringExtra("userId");
        userRole = getIntent().getStringExtra("role");
        if (savedInstanceState != null) {
            targetTab = "";
        } else {
            targetTab = getIntent().getStringExtra("targetTab");
            if (targetTab == null) targetTab = "";
        }

        if (userId == null && auth.getCurrentUser() != null) {
            userId = auth.getCurrentUser().getUid();
        }

        // Setup Toolbar
        setSupportActionBar(binding.toolbar);

        // Apply dynamic theme accent colors app-wide
        ThemeUtils.applyTheme(this);
        
        // Auto-check for updates
        // Removed

        // Load profile and setup UI
        fetchUserProfile();

        // Auto-Check for updates
        checkForAutoUpdates();

        // Show changelog popup if there is a new entry the user hasn't seen
        ChangelogDialogHelper.showIfNew(this);

        // Listen for Maintenance Mode
        db.collection("config").document("app_settings")
            .addSnapshotListener((snapshot, e) -> {
                if (e != null || snapshot == null || !snapshot.exists()) return;
                Boolean isMaintenance = snapshot.getBoolean("maintenanceMode");
                if (isMaintenance != null && isMaintenance) {
                    binding.tvMaintenanceBanner.setVisibility(View.VISIBLE);
                    if (userRole != null && !"admin".equalsIgnoreCase(userRole) && !"superadmin".equalsIgnoreCase(userRole)) {
                        Toast.makeText(this, "Store entered Maintenance Mode.", Toast.LENGTH_LONG).show();
                        FirebaseAuth.getInstance().signOut();
                        startActivity(new Intent(this, MaintenanceNoticeActivity.class));
                        finish();
                    }
                } else {
                    binding.tvMaintenanceBanner.setVisibility(View.GONE);
                }
            });
    }

    @Override
    protected void onResume() {
        super.onResume();
        ThemeUtils.applyTheme(this);
        handleIntentData(getIntent());
        
        // Ensure user is marked as active in Firestore and RTDB
        if (userId != null) {
            db.collection("users").document(userId).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (documentSnapshot.exists()) {
                        String currentStatus = documentSnapshot.getString("activeStatus");
                        if (!"break".equalsIgnoreCase(currentStatus)) {
                            db.collection("users").document(userId).update("activeStatus", "active");
                            com.google.firebase.database.DatabaseReference presenceRef = com.google.firebase.database.FirebaseDatabase.getInstance().getReference("presence").child(userId);
                            presenceRef.child("status").setValue("active");
                            presenceRef.child("status").onDisconnect().setValue("offline");
                        }
                    }
                });
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (userId != null && !isChangingConfigurations()) {
            db.collection("users").document(userId).update("activeStatus", "offline");
            com.google.firebase.database.FirebaseDatabase.getInstance().getReference("presence").child(userId).child("status").setValue("offline");
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        targetTab = intent.getStringExtra("targetTab");
        if (targetTab == null) targetTab = "";
        handleIntentData(intent);
        if (userRole != null && !userRole.isEmpty()) {
            if ("maps".equalsIgnoreCase(targetTab)) {
                if ("guest".equalsIgnoreCase(userRole)) {
                    loadProfileFragment();
                } else {
                    loadMapFragment();
                }
                targetTab = "";
            } else {
                loadDashboardFragment();
            }
        }
    }

    /**
     * Configures the BottomNavigationView based on the user's role.
     * The Test Lab tab is only shown to admins.
     */
    private void setupBottomNav() {
        BottomNavigationView nav = binding.bottomNav;

        // Support app is ADMIN-ONLY - all tabs visible to admin/superadmin only
        boolean isAdmin = "admin".equalsIgnoreCase(userRole) || "superadmin".equalsIgnoreCase(userRole);
        nav.getMenu().findItem(R.id.nav_dashboard).setVisible(isAdmin);
        nav.getMenu().findItem(R.id.nav_orders).setVisible(isAdmin);
        nav.getMenu().findItem(R.id.nav_map).setVisible(isAdmin);
        nav.getMenu().findItem(R.id.nav_test).setVisible(isAdmin);

        // Update toolbar subtitle to show role
        if (getSupportActionBar() != null && userRole != null && !userRole.isEmpty()) {
            String roleDisplay = userRole.substring(0, 1).toUpperCase() + userRole.substring(1);
            getSupportActionBar().setTitle("FreshCart");
            getSupportActionBar().setSubtitle(roleDisplay + " Panel");
            binding.toolbar.setTitleTextColor(android.graphics.Color.WHITE);
            binding.toolbar.setSubtitleTextColor(android.graphics.Color.parseColor("#F1F5F9"));
        }

        // Navigation click handler
        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            
            // Save last active tab to memory
            getSharedPreferences("freshcart_prefs", MODE_PRIVATE).edit().putInt("last_active_tab", id).apply();


            if (id == R.id.nav_dashboard) {
                currentNavItemId = id;
                loadDashboardFragment();
                return true;
            } else if (id == R.id.nav_orders) {
                currentNavItemId = id;
                loadOrdersFragment();
                return true;
            } else if (id == R.id.nav_map) {
                currentNavItemId = id;
                loadMapFragment();
                return true;
            } else if (id == R.id.nav_profile) {
                currentNavItemId = id;
                loadProfileFragment();
                return true;
            } else if (id == R.id.nav_test) {
                currentNavItemId = id;
                loadTestLabFragment();
                return true;
            }
            return false;
        });

        // Select default tab based on memory or targetTab
        int targetId = R.id.nav_dashboard;
        if (targetTab != null && !targetTab.isEmpty()) {
            if ("maps".equalsIgnoreCase(targetTab)) targetId = R.id.nav_map;
            else if ("orders".equalsIgnoreCase(targetTab)) targetId = R.id.nav_orders;
            else if ("profile".equalsIgnoreCase(targetTab)) targetId = R.id.nav_profile;
            else if ("test".equalsIgnoreCase(targetTab)) targetId = R.id.nav_test;
        } else {
            int savedTabId = getSharedPreferences("freshcart_prefs", MODE_PRIVATE).getInt("last_active_tab", -1);
            if (!"guest".equalsIgnoreCase(userRole)) {
                if (savedTabId != -1) {
                    targetId = savedTabId;
                }
            } else {
                targetId = R.id.nav_profile;
            }
        }
        
        final int finalTargetId = targetId;
        // Synchronously load the target fragment so the screen isn't blank
        if (nav.getSelectedItemId() == finalTargetId) {
            if (finalTargetId == R.id.nav_dashboard) loadDashboardFragment();
            else if (finalTargetId == R.id.nav_orders) loadOrdersFragment();
            else if (finalTargetId == R.id.nav_map) loadMapFragment();
            else if (finalTargetId == R.id.nav_profile) loadProfileFragment();
            else if (finalTargetId == R.id.nav_test) loadTestLabFragment();
        } else {
            nav.setSelectedItemId(finalTargetId);
        }
    }

    /**
     * Processes intent parameters to support notification deep-linking.
     */
    private void handleIntentData(Intent intent) {
        if (intent == null) return;
        // 1. Direct Intent extra (e.g. from Firebase Cloud Messaging)
        if (intent.hasExtra("orderId")) {
            String orderId = intent.getStringExtra("orderId");
            openOrderDetail(orderId);
        }
        // 2. URL deep link (e.g. freshcart.com/order?id=FC-MOCK-9801)
        else if (intent.getData() != null) {
            Uri data = intent.getData();
            String orderIdParam = data.getQueryParameter("id");
            if (orderIdParam != null) {
                openOrderDetail(orderIdParam);
            }
        }
    }

    private void openOrderDetail(String orderId) {
        binding.bottomNav.setSelectedItemId(R.id.nav_orders);
        loadOrdersFragment();
    }

    private void fetchUserProfile() {
        if (userId == null) return;

        db.collection("users").document(userId).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (isFinishing() || isDestroyed() || binding == null) return;
                    if (documentSnapshot.exists()) {
                        userName = documentSnapshot.getString("name");
                        userEmail = documentSnapshot.getString("email");
                        userRole = documentSnapshot.getString("role");

                        // Check if banned
                        Boolean isBanned = documentSnapshot.getBoolean("isBanned");
                        if (isBanned != null && isBanned) {
                            Toast.makeText(DashboardActivity.this,
                                    "Your account has been suspended.", Toast.LENGTH_LONG).show();
                            signOutUser();
                            return;
                        }

                        if ("pending".equalsIgnoreCase(userRole)) {
                            Toast.makeText(DashboardActivity.this,
                                    "Your account is pending role assignment.", Toast.LENGTH_LONG).show();
                            signOutUser();
                            return;
                        }

                        // Setup nav and load initial fragment
                        setupBottomNav();

                        // Handle deep-link target tab
                        if ("maps".equalsIgnoreCase(targetTab)) {
                            if (!"guest".equalsIgnoreCase(userRole)) {
                                binding.bottomNav.setSelectedItemId(R.id.nav_map);
                            }
                            targetTab = "";
                        }
                    } else {
                        // User profile was deleted by admin
                        Toast.makeText(DashboardActivity.this,
                                "Your account no longer exists. You have been signed out.", Toast.LENGTH_LONG).show();
                        signOutUser();
                    }
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed() || binding == null) return;
                    Toast.makeText(DashboardActivity.this,
                            "Failed to load profile: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void loadDashboardFragment() {
        if (isFinishing() || isDestroyed()) return;
        // Support app is ADMIN-ONLY. Vendor/Delivery roles must use the main FreshCart app.
        if ("vendor".equalsIgnoreCase(userRole) || "delivery".equalsIgnoreCase(userRole)
                || "customer".equalsIgnoreCase(userRole)) {
            Toast.makeText(this, "This panel is for admins only. Please use the FreshCart main app.", Toast.LENGTH_LONG).show();
            auth.signOut();
            Intent intent = new Intent(this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return;
        }
        Fragment fragment;
        if ("guest".equalsIgnoreCase(userRole)) {
            fragment = new ProfileSettingsFragment();
        } else {
            // admin, superadmin, or any other privileged role → admin dashboard
            fragment = new SuperadminDashboardFragment();
        }
        androidx.fragment.app.FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        if (!isInitialLoad) {
            transaction.setCustomAnimations(R.anim.fade_in, R.anim.fade_out, R.anim.slide_in_right, R.anim.slide_out_left);
        }
        transaction.replace(R.id.container_dashboard, fragment).commitAllowingStateLoss();
        isInitialLoad = false;
    }

    private void loadOrdersFragment() {
        if (isFinishing() || isDestroyed()) return;
        // Always admin order view - vendor/delivery are blocked at login
        Fragment fragment = new OrderHistoryFragment();
        androidx.fragment.app.FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        if (!isInitialLoad) {
            transaction.setCustomAnimations(R.anim.fade_in, R.anim.fade_out, R.anim.slide_in_right, R.anim.slide_out_left);
        }
        transaction.replace(R.id.container_dashboard, fragment).commitAllowingStateLoss();
        isInitialLoad = false;
    }

    public void loadOrdersFragmentWithArgs(Bundle args) {
        if (isFinishing() || isDestroyed()) return;
        
        binding.bottomNav.setSelectedItemId(R.id.nav_orders);
        
        Fragment fragment = new OrderHistoryFragment();
        fragment.setArguments(args);
        
        androidx.fragment.app.FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        transaction.setCustomAnimations(R.anim.fade_in, R.anim.fade_out, R.anim.slide_in_right, R.anim.slide_out_left);
        transaction.replace(R.id.container_dashboard, fragment).commitAllowingStateLoss();
        isInitialLoad = false;
    }

    private void loadMapFragment() {
        if (isFinishing() || isDestroyed()) return;
        Fragment fragment = new MapDashboardFragment();
        if (fragment != null) {
            androidx.fragment.app.FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
            if (!isInitialLoad) {
                transaction.setCustomAnimations(R.anim.fade_in, R.anim.fade_out, R.anim.slide_in_right, R.anim.slide_out_left);
            }
            transaction.replace(R.id.container_dashboard, fragment).commitAllowingStateLoss();
            isInitialLoad = false;
        }
    }

    private void loadProfileFragment() {
        if (isFinishing() || isDestroyed()) return;
        Fragment fragment = new ProfileSettingsFragment();
        if (fragment != null) {
            androidx.fragment.app.FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
            if (!isInitialLoad) {
                transaction.setCustomAnimations(R.anim.fade_in, R.anim.fade_out, R.anim.slide_in_right, R.anim.slide_out_left);
            }
            transaction.replace(R.id.container_dashboard, fragment).commitAllowingStateLoss();
            isInitialLoad = false;
        }
    }

    private void loadTestLabFragment() {
        if (isFinishing() || isDestroyed()) return;
        Fragment fragment = new TestLabFragment();
        if (fragment != null) {
            androidx.fragment.app.FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
            if (!isInitialLoad) {
                transaction.setCustomAnimations(R.anim.fade_in, R.anim.fade_out, R.anim.slide_in_right, R.anim.slide_out_left);
            }
            transaction.replace(R.id.container_dashboard, fragment).commitAllowingStateLoss();
            isInitialLoad = false;
        }
    }

    private void signOutUser() {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Sign Out?")
                .setMessage("Are you sure you want to sign out of FreshCart?")
                .setPositiveButton("Sign Out", (dialog, which) -> {
                    auth.signOut();
                    Toast.makeText(this, "Logged out successfully", Toast.LENGTH_SHORT).show();
                    Intent intent = new Intent(DashboardActivity.this, LoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void checkForAutoUpdates() {
        SharedPreferences prefs = getSharedPreferences("freshcart_prefs", MODE_PRIVATE);
        if (!prefs.getBoolean("auto_update_enabled", true)) return;

        db.collection("appConfig").document("updateInfo").get()
            .addOnSuccessListener(documentSnapshot -> {
                if (documentSnapshot.exists() && !isFinishing() && !isDestroyed()) {
                    String latestVersion = documentSnapshot.contains("latestVersion")
                            ? documentSnapshot.getString("latestVersion")
                            : documentSnapshot.getString("latestversion");
                    String downloadUrl = documentSnapshot.getString("downloadUrl");

                    String currentVersion = "1.0";
                    try {
                        currentVersion = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
                    } catch (Exception e) {
                        e.printStackTrace();
                    }

                    if (latestVersion != null && !latestVersion.equals(currentVersion)) {
                        final String finalDownloadUrl = downloadUrl;
                        final String finalLatest = latestVersion;
                        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                            .setTitle("Update Available!")
                            .setMessage("Version " + finalLatest + " is available. Update now?")
                            .setPositiveButton("Update Now", (dialog, which) -> {
                                if (finalDownloadUrl != null && !finalDownloadUrl.isEmpty()) {
                                    downloadAndInstallUpdate(finalDownloadUrl);
                                } else {
                                    Toast.makeText(this, "Download link not configured yet.", Toast.LENGTH_SHORT).show();
                                }
                            })
                            .setNegativeButton("Later", null)
                            .show();
                    }
                }
            });
    }

    private void downloadAndInstallUpdate(String url) {
        try {
            android.content.Context appContext = getApplicationContext();

            android.content.BroadcastReceiver onDownloadComplete = new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(android.content.Context context, Intent intent) {
                    try { appContext.unregisterReceiver(this); } catch (Exception e) {
                          android.util.Log.e("DashboardActivity", "Unregister error", e);
                      }
                    try {
                        java.io.File file = new java.io.File(
                                android.os.Environment.getExternalStoragePublicDirectory(
                                        android.os.Environment.DIRECTORY_DOWNLOADS), "FreshCart_Update.apk");
                        Uri fileUri = androidx.core.content.FileProvider.getUriForFile(
                                context, context.getPackageName() + ".fileprovider", file);
                        Intent installIntent = new Intent(Intent.ACTION_VIEW);
                        installIntent.setDataAndType(fileUri, "application/vnd.android.package-archive");
                        installIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        context.startActivity(installIntent);
                    } catch (Exception e) {
                        android.util.Log.e("DashboardActivity", "Install launch error", e);
                        Toast.makeText(context, "Failed to launch installer", Toast.LENGTH_SHORT).show();
                    }
                }
            };

            androidx.core.content.ContextCompat.registerReceiver(appContext, onDownloadComplete,
                    new android.content.IntentFilter(android.app.DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                    androidx.core.content.ContextCompat.RECEIVER_EXPORTED);

            java.io.File oldFile = new java.io.File(
                    android.os.Environment.getExternalStoragePublicDirectory(
                            android.os.Environment.DIRECTORY_DOWNLOADS), "FreshCart_Update.apk");
            if (oldFile.exists()) {
                boolean ignored = oldFile.delete();
            }

            android.app.DownloadManager.Request request =
                    new android.app.DownloadManager.Request(Uri.parse(url));
            request.setTitle("FreshCart Update");
            request.setDescription("Downloading the latest version...");
            request.setNotificationVisibility(
                    android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(
                    android.os.Environment.DIRECTORY_DOWNLOADS, "FreshCart_Update.apk");

            android.app.DownloadManager manager =
                    (android.app.DownloadManager) appContext.getSystemService(
                            android.content.Context.DOWNLOAD_SERVICE);
            manager.enqueue(request);
            Toast.makeText(appContext, "Downloading update in background...", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            android.util.Log.e("DashboardActivity", "Download start error", e);
            Toast.makeText(this, "Failed to start download.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(android.view.Menu menu) {
        getMenuInflater().inflate(R.menu.menu_dashboard, menu);
        MenuItem item = menu.findItem(R.id.action_dark_mode);
        if (item != null) {
            int currentNightMode = getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            boolean isDarkMode = currentNightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            item.setIcon(androidx.appcompat.content.res.AppCompatResources.getDrawable(
                    this, isDarkMode ? R.drawable.ic_light_mode : R.drawable.ic_dark_mode));
            item.setTitle(isDarkMode ? "Light Mode" : "Dark Mode");
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_dark_mode) {
            int currentNightMode = getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            boolean isDarkMode = currentNightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
            androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                    isDarkMode ? androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
                               : androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES);
            return true;
        } else if (item.getItemId() == R.id.action_sign_out) {
            signOutUser();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
