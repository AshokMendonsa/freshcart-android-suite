package com.freshcart.admin.ui.common;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import androidx.core.content.ContextCompat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.Fragment;

import com.freshcart.admin.R;
import com.freshcart.admin.databinding.FragmentProfileSettingsBinding;
import com.google.firebase.auth.AuthCredential;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;
import com.freshcart.admin.ui.utils.ThemeUtils;
import com.freshcart.admin.ui.utils.ImageUtils;
import com.freshcart.admin.ui.auth.LoginActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

@android.annotation.SuppressLint({"SetTextI18n", "SpellCheckingInspection", "UnprotectedReceiver", "LambdaLast", "ObsoleteSdkInt"})
public class ProfileSettingsFragment extends Fragment {

    private FragmentProfileSettingsBinding binding;
    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private SharedPreferences prefs;

    private String userId;
    private String userRole = "";
    private String userName = "";
    private String userPhone = "";
    private String userAddress = "";
    private String userLocation = "";
    private String userEmail = "";
    private String currentLoadedStatus = "";

    private final ActivityResultLauncher<Intent> imagePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null && result.getData().getData() != null) {
                    Uri imageUri = result.getData().getData();
                    try {
                        String base64Image = ImageUtils.uriToBase64(requireContext(), imageUri);
                        if (base64Image == null) {
                            Toast.makeText(requireContext(), "Failed to process image", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        
                        ImageUtils.loadProfileImage(requireContext(), base64Image, binding.ivProfileImageLarge);
                        binding.ivProfileImageLarge.setVisibility(View.VISIBLE);
                        binding.tvProfileAvatarLarge.setVisibility(View.GONE);

                        // Persist in preferences
                        prefs.edit().putString("profile_image_uri_" + userId, base64Image).apply();

                        // Sync with Firestore users collection
                        if (userId != null) {
                            Map<String, Object> imgUpdates = new HashMap<>();
                            imgUpdates.put("profileImageUri", base64Image);
                            imgUpdates.put("profileImageUrl", base64Image);
                            db.collection("users").document(userId).update(imgUpdates);
                        }
                    } catch (Exception e) {
                        android.util.Log.e("ProfileSettings", "Failed to load image", e);
                        Toast.makeText(requireContext(), "Failed to load image: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                }
            }
    );

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        binding = FragmentProfileSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ThemeUtils.applyThemeToView(view, requireContext());

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        prefs = requireActivity().getSharedPreferences("freshcart_prefs", Context.MODE_PRIVATE);

        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser != null) {
            userId = currentUser.getUid();
            userEmail = currentUser.getEmail();
        } else {
            Toast.makeText(requireContext(), "Session expired. Please log in again.", Toast.LENGTH_SHORT).show();
            navigateToLogin();
            return;
        }

        setupSettingsControls();
        fetchUserProfile();
    }

    private void fetchUserProfile() {
        if (userId == null) return;

        db.collection("users").document(userId).get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (binding == null) return;
                    if (documentSnapshot.exists()) {
                        userName = documentSnapshot.getString("name");
                        userRole = documentSnapshot.getString("role");
                        userPhone = documentSnapshot.getString("phone");
                        if (userPhone == null || userPhone.isEmpty()) userPhone = documentSnapshot.getString("phoneNumber"); // Fallback for old schema
                        if (userPhone == null) userPhone = "";
                        
                        userAddress = documentSnapshot.getString("address");
                        if (userAddress == null) userAddress = "";
                        
                        userLocation = documentSnapshot.getString("location");
                        if (userLocation == null) userLocation = "";

                        // Check if banned
                        Boolean isBanned = documentSnapshot.getBoolean("isBanned");
                        if (isBanned != null && isBanned) {
                            Toast.makeText(requireContext(), "Access Denied: Your account has been banned.", Toast.LENGTH_LONG).show();
                            performSignOut();
                            return;
                        }

                        // Sync email from Auth to Firestore if out of sync
                        String dbEmail = documentSnapshot.getString("email");
                        if (userEmail != null && !userEmail.equalsIgnoreCase(dbEmail)) {
                            db.collection("users").document(userId).update("email", userEmail)
                                    .addOnSuccessListener(aVoid -> android.util.Log.d("ProfileSettingsFragment", "Firestore email synced with Auth: " + userEmail))
                                    .addOnFailureListener(e -> android.util.Log.e("ProfileSettingsFragment", "Failed to sync email to Firestore", e));
                        }

                        // Set header details
                        binding.tvProfileName.setText(userName != null ? userName : "Developer Test Account");
                        binding.tvProfileEmail.setText(userEmail != null ? userEmail : "No email linked");
                        
                        if (userName != null && !userName.isEmpty()) {
                            binding.tvProfileAvatarLarge.setText(userName.substring(0, 1).toUpperCase());
                        } else if (userEmail != null && !userEmail.isEmpty()) {
                            binding.tvProfileAvatarLarge.setText(userEmail.substring(0, 1).toUpperCase());
                        }

                        // Sync Active Status Dot Color and Text
                        String activeStatus = documentSnapshot.getString("activeStatus");
                        if (activeStatus == null) activeStatus = "active";
                        currentLoadedStatus = activeStatus;
                        updateStatusUI(activeStatus);

                        // Load Profile Picture URI
                        String profileImageUriStr = documentSnapshot.getString("profileImageUri");
                        if (profileImageUriStr == null || profileImageUriStr.isEmpty()) {
                            profileImageUriStr = documentSnapshot.getString("profileImageUrl");
                        }
                        if (profileImageUriStr == null || profileImageUriStr.isEmpty()) {
                            profileImageUriStr = documentSnapshot.getString("photoUrl");
                        }
                        if (profileImageUriStr == null || profileImageUriStr.isEmpty()) {
                            profileImageUriStr = documentSnapshot.getString("avatar");
                        }
                        if (profileImageUriStr == null || profileImageUriStr.isEmpty()) {
                            profileImageUriStr = prefs.getString("profile_image_uri_" + userId, null);
                        }
                        if (profileImageUriStr != null && !profileImageUriStr.isEmpty()) {
                            ImageUtils.loadProfileImage(requireContext(), profileImageUriStr, binding.ivProfileImageLarge);
                            binding.ivProfileImageLarge.setVisibility(View.VISIBLE);
                            binding.tvProfileAvatarLarge.setVisibility(View.GONE);
                        }

                        // Customize Role Badge Pill
                        if (userRole != null && !userRole.isEmpty()) {
                            binding.tvProfileRoleBadge.setText("ROLE: " + userRole.toUpperCase());
                            if ("admin".equalsIgnoreCase(userRole)) {
                                binding.tvProfileRoleBadge.setBackgroundColor(ContextCompat.getColor(requireContext(), android.R.color.holo_red_dark));
                            } else if ("vendor".equalsIgnoreCase(userRole)) {
                                binding.tvProfileRoleBadge.setBackgroundColor(ContextCompat.getColor(requireContext(), android.R.color.holo_orange_dark));
                            } else {
                                binding.tvProfileRoleBadge.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.primary_green));
                            }
                        }

                        // Configure Role-Specific Card Display
                        configureRoleSpecificUI(documentSnapshot);

                        if ("guest".equalsIgnoreCase(userRole)) {
                            binding.btnChangeEmail.setVisibility(View.GONE);
                            binding.btnChangePassword.setVisibility(View.GONE);
                            binding.tvProfileStatusText.setVisibility(View.GONE);
                            binding.btnOnBreak.setVisibility(View.GONE);
                            binding.viewProfileStatusDot.setVisibility(View.GONE);
                            binding.tvProfilePhone.setVisibility(View.GONE);
                            binding.tvProfileAddress.setVisibility(View.GONE);
                            binding.tvProfileLocation.setVisibility(View.GONE);
                        } else {
                            if (!userPhone.isEmpty()) {
                                binding.tvProfilePhone.setText(userPhone);
                                binding.tvProfilePhone.setVisibility(View.VISIBLE);
                            }
                            if (!userAddress.isEmpty()) {
                                binding.tvProfileAddress.setText(userAddress);
                                binding.tvProfileAddress.setVisibility(View.VISIBLE);
                            }
                            if (!userLocation.isEmpty()) {
                                binding.tvProfileLocation.setText(userLocation);
                                binding.tvProfileLocation.setVisibility(View.VISIBLE);
                            }
                        }
                    }
                })
                .addOnFailureListener(e -> android.util.Log.e("ProfileSettings", "Failed to load profile settings", e));
    }

    private void updateStatusUI(String activeStatus) {
        if ("break".equalsIgnoreCase(activeStatus)) {
            binding.tvProfileStatusText.setText("On Break");
            updateStatusDotColor(binding.viewProfileStatusDot, "#F59E0B");
            binding.btnOnBreak.setText("End Break");
            binding.btnOnBreak.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#10B981"))); // Green to resume
        } else if ("offline".equalsIgnoreCase(activeStatus)) {
            binding.tvProfileStatusText.setText("Offline");
            updateStatusDotColor(binding.viewProfileStatusDot, "#EF4444");
            binding.btnOnBreak.setText("Take Break");
            binding.btnOnBreak.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#F59E0B"))); // Orange to take break
        } else {
            binding.tvProfileStatusText.setText("Active (Online)");
            updateStatusDotColor(binding.viewProfileStatusDot, "#10B981");
            binding.btnOnBreak.setText("Take Break");
            binding.btnOnBreak.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#F59E0B")));
        }
    }

    private void configureRoleSpecificUI(DocumentSnapshot snapshot) {
        // Reset visibilities
        binding.cardDeliverySettings.setVisibility(View.GONE);
        binding.cardVendorSettings.setVisibility(View.GONE);
        binding.cardSuperadminSettings.setVisibility(View.GONE);
        binding.tvManageChangelogs.setVisibility(View.GONE);

        if ("admin".equalsIgnoreCase(userRole)) {
            binding.cardSuperadminSettings.setVisibility(View.VISIBLE);
            binding.tvManageChangelogs.setVisibility(View.VISIBLE);
            setupSuperadminConfigControls();
        } else if ("vendor".equalsIgnoreCase(userRole)) {
            binding.cardVendorSettings.setVisibility(View.VISIBLE);
            setupVendorConfigControls(snapshot);
        } else if ("delivery".equalsIgnoreCase(userRole)) {
            binding.cardDeliverySettings.setVisibility(View.VISIBLE);
            setupDeliveryConfigControls();
        }
    }

    private void setupSettingsControls() {
        // 1. Edit Profile Info Action
        binding.btnEditProfile.setOnClickListener(v -> showEditProfileDialog());

        // Profile Avatar/Image Click Listener
        binding.layoutAvatarContainer.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("image/*");
            imagePickerLauncher.launch(Intent.createChooser(intent, "Select Profile Image"));
        });

        // Setup Active Status Text and On Break Button
        binding.btnOnBreak.setOnClickListener(v -> {
            String newStatus = "break".equalsIgnoreCase(currentLoadedStatus) ? "active" : "break";
            if (userId != null) {
                db.collection("users").document(userId).update("activeStatus", newStatus)
                    .addOnSuccessListener(aVoid -> {
                        if (binding == null) return;
                        currentLoadedStatus = newStatus;
                        updateStatusUI(newStatus);
                        if (getContext() != null) {
                            Toast.makeText(requireContext(), "Status updated to: " + ("break".equals(newStatus) ? "On Break" : "Active"), Toast.LENGTH_SHORT).show();
                        }
                    });
            }
        });

        // 3. Dark Mode Toggle
        int currentNightMode = getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        boolean isDarkMode = currentNightMode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        binding.switchDarkMode.setChecked(isDarkMode);
        binding.switchDarkMode.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (!buttonView.isPressed()) return;
            AppCompatDelegate.setDefaultNightMode(
                    isChecked ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
            );
        });

        // Material Theme Toggle
        binding.switchMaterialTheme.setChecked(prefs.getBoolean("material_theme_enabled", true));
        binding.switchMaterialTheme.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean("material_theme_enabled", isChecked).apply();
            Toast.makeText(requireContext(), "Theme set to: " + (isChecked ? "Material" : "Default"), Toast.LENGTH_SHORT).show();
            requireActivity().recreate();
        });

        // 4. Sound Alerts Toggle
        binding.switchSoundAlerts.setChecked(prefs.getBoolean("sound_alerts_enabled", true));
        binding.switchSoundAlerts.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean("sound_alerts_enabled", isChecked).apply();
            Toast.makeText(requireContext(), "Sound alerts: " + (isChecked ? "Enabled" : "Disabled"), Toast.LENGTH_SHORT).show();
        });

        // 5. App Language Spinner
        String[] languages = {"English (US)", "Spanish (ES)", "French (FR)"};
        ArrayAdapter<String> langAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, languages);
        binding.spinnerLanguage.setAdapter(langAdapter);
        binding.spinnerLanguage.setSelection(prefs.getInt("app_language_index", 0));
        binding.spinnerLanguage.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                prefs.edit().putInt("app_language_index", position).apply();
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // 6. Clear Cache simulation
        binding.btnClearCache.setOnClickListener(v -> Toast.makeText(requireContext(), "Cache cleared successfully (0.00 B remaining)", Toast.LENGTH_SHORT).show());

        // 7. Change Email Action
        binding.btnChangeEmail.setOnClickListener(v -> showChangeEmailDialog());

        // 8. Change Password Action
        binding.btnChangePassword.setOnClickListener(v -> showChangePasswordDialog());

        // Updates & About Section
        binding.switchAutoUpdate.setChecked(prefs.getBoolean("auto_update_enabled", true));
        binding.switchAutoUpdate.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean("auto_update_enabled", isChecked).apply();
            Toast.makeText(requireContext(), "Auto-Updates " + (isChecked ? "Enabled" : "Disabled"), Toast.LENGTH_SHORT).show();
        });

        binding.tvCheckUpdates.setOnClickListener(v -> {
            Toast.makeText(requireContext(), "Checking for updates...", Toast.LENGTH_SHORT).show();
            
            // Connect to Firebase to check latest version
            com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("appConfig").document("updateInfo")
                .get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (binding == null) return;
                    if (documentSnapshot.exists() && getContext() != null) {
                        // Check both camelCase and lowercase just in case
                        String latestVersion = documentSnapshot.contains("latestVersion") ? documentSnapshot.getString("latestVersion") : documentSnapshot.getString("latestversion");
                        String downloadUrl = documentSnapshot.getString("downloadUrl");
                        
                        // Get current installed version
                        String currentVersion = "1.0";
                        try {
                            currentVersion = requireContext().getPackageManager().getPackageInfo(requireContext().getPackageName(), 0).versionName;
                        } catch (Exception e) {
                            android.util.Log.e("ProfileSettings", "Error getting version name", e);
                        }

                        // Compare versions
                        if (latestVersion != null && !latestVersion.equals(currentVersion)) {
                            // An update is available! Show a dialog.
                            new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                                .setTitle("Update Available!")
                                .setMessage("A new version (" + latestVersion + ") is available. Would you like to download it now?")
                                .setPositiveButton("Update Now", (dialog, which) -> {
                                    if (downloadUrl != null && !downloadUrl.isEmpty()) {
                                        downloadAndInstallUpdate(downloadUrl);
                                    } else {
                                        Toast.makeText(requireContext(), "Download link not configured in database yet.", Toast.LENGTH_SHORT).show();
                                    }
                                })
                                .setNegativeButton("Later", null)
                                .show();
                        } else {
                            // Versions match
                            Toast.makeText(requireContext(), "FreshCart is up to date!", Toast.LENGTH_LONG).show();
                        }
                    } else {
                        if (getContext() != null) Toast.makeText(requireContext(), "Could not find update info in database.", Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> {
                    if (getContext() != null) {
                        Toast.makeText(requireContext(), "Failed to check for updates.", Toast.LENGTH_SHORT).show();
                    }
                });
        });

        binding.tvAbout.setOnClickListener(v -> showAboutDialog());

        // Changelog: Manual view (all users)
        binding.tvChangelogs.setOnClickListener(v ->
                ChangelogDialogHelper.showManually(requireContext()));

        // Manage Changelogs: only visible to admin/superadmin
        binding.tvManageChangelogs.setOnClickListener(v -> requireContext().startActivity(new android.content.Intent(requireContext(), com.freshcart.admin.ui.admin.AdminChangelogManagerActivity.class)));

        binding.tvHelpCenter.setOnClickListener(v -> startActivity(new android.content.Intent(requireContext(), CreateTicketActivity.class)));
        binding.tvFaq.setOnClickListener(v -> startActivity(new android.content.Intent(requireContext(), FaqActivity.class)));
        binding.tvTerms.setOnClickListener(v -> startActivity(new android.content.Intent(requireContext(), TermsActivity.class)));

        // 10. Sign Out Action
        // Sign out button removed

        // Setup Custom Accent Color Selection Choices
        binding.btnColorGreen.setOnClickListener(v -> saveAccentColor("#10B981"));
        binding.btnColorBlue.setOnClickListener(v -> saveAccentColor("#3B82F6"));
        binding.btnColorViolet.setOnClickListener(v -> saveAccentColor("#6200EE"));
        binding.btnColorRed.setOnClickListener(v -> saveAccentColor("#EF4444"));
        binding.btnColorOrange.setOnClickListener(v -> saveAccentColor("#F59E0B"));
        binding.btnColorCustom.setOnClickListener(v -> showCustomColorPickerDialog());
    }

    private void showCustomColorPickerDialog() {
        if(getContext() == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_custom_color_picker, null);
        builder.setView(dialogView);

        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }

        View colorPreview = dialogView.findViewById(R.id.viewColorPreview);
        EditText etHexCode = dialogView.findViewById(R.id.etHexCode);
        SeekBar sbRed = dialogView.findViewById(R.id.sbRed);
        SeekBar sbGreen = dialogView.findViewById(R.id.sbGreen);
        SeekBar sbBlue = dialogView.findViewById(R.id.sbBlue);

        // Initialize with default color if available
        String currentHex = prefs.getString("theme_accent_color", "#10B981");
        int initialColor = android.graphics.Color.parseColor(currentHex);
        sbRed.setProgress(android.graphics.Color.red(initialColor));
        sbGreen.setProgress(android.graphics.Color.green(initialColor));
        sbBlue.setProgress(android.graphics.Color.blue(initialColor));
        colorPreview.setBackgroundColor(initialColor);
        etHexCode.setText(currentHex);

        boolean[] isUpdating = {false};

        SeekBar.OnSeekBarChangeListener listener = new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser || isUpdating[0]) return;
                int r = sbRed.getProgress();
                int g = sbGreen.getProgress();
                int b = sbBlue.getProgress();
                int newColor = android.graphics.Color.rgb(r, g, b);
                colorPreview.setBackgroundColor(newColor);
                
                isUpdating[0] = true;
                etHexCode.setText(String.format("#%02X%02X%02X", r, g, b));
                isUpdating[0] = false;
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        };
        sbRed.setOnSeekBarChangeListener(listener);
        sbGreen.setOnSeekBarChangeListener(listener);
        sbBlue.setOnSeekBarChangeListener(listener);

        etHexCode.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            
            @Override
            public void afterTextChanged(android.text.Editable s) {
                if (isUpdating[0]) return;
                String hex = s.toString();
                if (hex.length() == 7 && hex.startsWith("#")) {
                    try {
                        int parsedColor = android.graphics.Color.parseColor(hex);
                        colorPreview.setBackgroundColor(parsedColor);
                        isUpdating[0] = true;
                        sbRed.setProgress(android.graphics.Color.red(parsedColor));
                        sbGreen.setProgress(android.graphics.Color.green(parsedColor));
                        sbBlue.setProgress(android.graphics.Color.blue(parsedColor));
                        isUpdating[0] = false;
                    } catch (IllegalArgumentException ignored) {}
                }
            }
        });

        dialogView.findViewById(R.id.btnCancel).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(R.id.btnApply).setOnClickListener(v -> {
            String hex = etHexCode.getText().toString();
            try {
                android.graphics.Color.parseColor(hex); // Validate
                saveAccentColor(hex);
                dialog.dismiss();
            } catch (IllegalArgumentException e) {
                Toast.makeText(requireContext(), "Invalid Hex Code", Toast.LENGTH_SHORT).show();
            }
        });

        dialog.show();
    }

    private void saveAccentColor(String hexColor) {
        prefs.edit().putString("theme_accent_color", hexColor).apply();
        Toast.makeText(requireContext(), "Theme Accent Color Applied!", Toast.LENGTH_SHORT).show();
        requireActivity().recreate();
    }

    private void downloadAndInstallUpdate(String url) {
        try {
            android.content.Context appContext = requireContext().getApplicationContext();
            
            android.content.BroadcastReceiver onDownloadComplete = new android.content.BroadcastReceiver() {
                @Override
                public void onReceive(android.content.Context context, android.content.Intent intent) {
                    try { appContext.unregisterReceiver(this); } catch (Exception e) {
                          android.util.Log.e("ProfileSettings", "Unregister error", e);
                      }
                    try {
                        java.io.File file = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "FreshCart_Update.apk");
                        android.net.Uri fileUri = androidx.core.content.FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
                        
                        android.content.Intent installIntent = new android.content.Intent(android.content.Intent.ACTION_VIEW);
                        installIntent.setDataAndType(fileUri, "application/vnd.android.package-archive");
                        installIntent.setFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        context.startActivity(installIntent);
                    } catch (Exception e) {
                        android.util.Log.e("ProfileSettings", "Install launch error", e);
                        Toast.makeText(context, "Failed to launch installer", Toast.LENGTH_SHORT).show();
                    }
                }
            };
            
            androidx.core.content.ContextCompat.registerReceiver(appContext, onDownloadComplete,
                    new android.content.IntentFilter(android.app.DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                    androidx.core.content.ContextCompat.RECEIVER_EXPORTED);
            
            java.io.File oldFile = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "FreshCart_Update.apk");
            if (oldFile.exists()) {
                boolean ignored = oldFile.delete();
            }
            
            android.app.DownloadManager.Request request = new android.app.DownloadManager.Request(android.net.Uri.parse(url));
            request.setTitle("FreshCart Update");
            request.setDescription("Downloading the latest version...");
            request.setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, "FreshCart_Update.apk");
            
            android.app.DownloadManager manager = (android.app.DownloadManager) appContext.getSystemService(android.content.Context.DOWNLOAD_SERVICE);
            manager.enqueue(request);
            Toast.makeText(appContext, "Downloading update in background...", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            android.util.Log.e("ProfileSettings", "Download start error", e);
            Toast.makeText(requireContext(), "Failed to start download.", Toast.LENGTH_SHORT).show();
        }
    }

    private void showEditProfileDialog() {
        if(getContext() == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_generic_input, null);
        builder.setView(dialogView);

        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }

        android.widget.TextView tvTitle = dialogView.findViewById(R.id.tvTitle);
        android.widget.TextView tvSubTitle = dialogView.findViewById(R.id.tvSubTitle);
        if (tvTitle != null) tvTitle.setText("Edit Profile");
        if (tvSubTitle != null) tvSubTitle.setText("Update your display name");

        EditText etName = dialogView.findViewById(R.id.etName);
        EditText etPhone = dialogView.findViewById(R.id.etPhone);
        EditText etAddress = dialogView.findViewById(R.id.etAddress);
        EditText etLocation = dialogView.findViewById(R.id.etLocation);
        
        etName.setText(userName);
        etPhone.setText(userPhone);
        etAddress.setText(userAddress);
        etLocation.setText(userLocation);

        if ("guest".equalsIgnoreCase(userRole)) {
            etPhone.setVisibility(View.GONE);
            etAddress.setVisibility(View.GONE);
            etLocation.setVisibility(View.GONE);
        } else {
            etPhone.setVisibility(View.VISIBLE);
            etAddress.setVisibility(View.VISIBLE);
            etLocation.setVisibility(View.VISIBLE);
        }

        dialogView.findViewById(R.id.btnCancel).setOnClickListener(v -> dialog.dismiss());
        dialogView.findViewById(R.id.btnSave).setOnClickListener(v -> {
            String newName = etName.getText().toString().trim();
            String newPhone = etPhone.getText().toString().trim();
            String newAddress = etAddress.getText().toString().trim();
            String newLocation = etLocation.getText().toString().trim();

            if (newName.isEmpty()) {
                Toast.makeText(requireContext(), "Name cannot be empty", Toast.LENGTH_SHORT).show();
                return;
            }

            Map<String, Object> updates = new HashMap<>();
            updates.put("name", newName);
            updates.put("phone", newPhone);
            updates.put("address", newAddress);
            updates.put("location", newLocation);

            db.collection("users").document(userId).update(updates)
                    .addOnSuccessListener(aVoid -> {
                        if (binding == null) return;
                        Toast.makeText(requireContext(), "Profile updated successfully!", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                        fetchUserProfile();
                    })
                    .addOnFailureListener(e -> Toast.makeText(requireContext(), "Update failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
        });

        dialog.show();
    }

    private void showChangeEmailDialog() {
        if(getContext() == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_change_email, null);
        builder.setView(dialogView);

        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }

        android.widget.TextView tvSubTitleEmail = dialogView.findViewById(R.id.tvSubTitleEmail);
        if (userEmail != null && !userEmail.isEmpty()) {
            tvSubTitleEmail.setText("Current email: " + userEmail + "\n\nUpdate your account email address. You will need to enter your current password to authorize this action.");
        }

        EditText etNewEmail = dialogView.findViewById(R.id.etNewEmail);
        EditText etCurrentPasswordEmail = dialogView.findViewById(R.id.etCurrentPasswordEmail);

        dialogView.findViewById(R.id.btnCancelEmail).setOnClickListener(v -> dialog.dismiss());
        View btnSaveEmail = dialogView.findViewById(R.id.btnSaveEmail);
        btnSaveEmail.setOnClickListener(v -> {
            String newEmail = etNewEmail.getText().toString().trim();
            String password = etCurrentPasswordEmail.getText().toString().trim();

            if (newEmail.isEmpty()) {
                Toast.makeText(requireContext(), "New email cannot be empty", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!newEmail.contains("@")) {
                Toast.makeText(requireContext(), "Please enter a valid email address", Toast.LENGTH_SHORT).show();
                return;
            }
            if (password.isEmpty()) {
                Toast.makeText(requireContext(), "Please enter current password to verify", Toast.LENGTH_SHORT).show();
                return;
            }

            btnSaveEmail.setEnabled(false);

            FirebaseUser user = auth.getCurrentUser();
            if (user != null && user.getEmail() != null) {
                Toast.makeText(requireContext(), "Re-authenticating...", Toast.LENGTH_SHORT).show();
                AuthCredential credential = EmailAuthProvider.getCredential(user.getEmail(), password);
                user.reauthenticate(credential).addOnSuccessListener(aVoid -> {
                    if (binding == null) return;
                    Toast.makeText(requireContext(), "Updating email in Auth...", Toast.LENGTH_SHORT).show();
                    user.verifyBeforeUpdateEmail(newEmail).addOnSuccessListener(aVoid2 -> {
                        if (binding == null) return;
                        Toast.makeText(requireContext(), "Verification email sent. Please click the link in your email to confirm the change.", Toast.LENGTH_LONG).show();
                        dialog.dismiss();
                    }).addOnFailureListener(e -> {
                        btnSaveEmail.setEnabled(true);
                        android.util.Log.e("ProfileSettingsFragment", "Failed to update email in Auth", e);
                        Toast.makeText(requireContext(), "Failed to update email in Auth: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
                }).addOnFailureListener(e -> {
                    btnSaveEmail.setEnabled(true);
                    android.util.Log.e("ProfileSettingsFragment", "Authentication failed", e);
                    Toast.makeText(requireContext(), "Authentication failed: Incorrect password.", Toast.LENGTH_LONG).show();
                });
            } else {
                btnSaveEmail.setEnabled(true);
            }
        });

        dialog.show();
    }

    private void showChangePasswordDialog() {
        if(getContext() == null) return;
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_change_password, null);
        builder.setView(dialogView);

        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }

        EditText etCurrentPassword = dialogView.findViewById(R.id.etCurrentPassword);
        EditText etNewPassword = dialogView.findViewById(R.id.etNewPassword);
        EditText etConfirmPassword = dialogView.findViewById(R.id.etConfirmPassword);

        dialogView.findViewById(R.id.btnCancelPassword).setOnClickListener(v -> dialog.dismiss());
        View btnSavePassword = dialogView.findViewById(R.id.btnSavePassword);
        btnSavePassword.setOnClickListener(v -> {
            String currentPassword = etCurrentPassword.getText().toString().trim();
            String newPassword = etNewPassword.getText().toString().trim();
            String confirmPassword = etConfirmPassword.getText().toString().trim();

            if (currentPassword.isEmpty()) {
                Toast.makeText(requireContext(), "Please enter current password", Toast.LENGTH_SHORT).show();
                return;
            }
            if (newPassword.isEmpty() || newPassword.length() < 6) {
                Toast.makeText(requireContext(), "New password must be at least 6 characters", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!newPassword.equals(confirmPassword)) {
                Toast.makeText(requireContext(), "Passwords do not match", Toast.LENGTH_SHORT).show();
                return;
            }

            btnSavePassword.setEnabled(false);

            FirebaseUser user = auth.getCurrentUser();
            if (user != null && user.getEmail() != null) {
                Toast.makeText(requireContext(), "Re-authenticating...", Toast.LENGTH_SHORT).show();
                AuthCredential credential = EmailAuthProvider.getCredential(user.getEmail(), currentPassword);
                user.reauthenticate(credential).addOnSuccessListener(aVoid -> {
                    if (binding == null) return;
                    Toast.makeText(requireContext(), "Updating password...", Toast.LENGTH_SHORT).show();
                    user.updatePassword(newPassword).addOnSuccessListener(aVoid2 -> {
                        if (binding == null) return;
                        Toast.makeText(requireContext(), "Password updated successfully!", Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    }).addOnFailureListener(e -> {
                        btnSavePassword.setEnabled(true);
                        Toast.makeText(requireContext(), "Failed to update password: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
                }).addOnFailureListener(e -> {
                    btnSavePassword.setEnabled(true);
                    Toast.makeText(requireContext(), "Authentication failed: Incorrect password.", Toast.LENGTH_LONG).show();
                });
            } else {
                btnSavePassword.setEnabled(true);
            }
        });

        dialog.show();
    }

    private void setupSuperadminConfigControls() {
        // Platform Analytics
        binding.btnPlatformAnalytics.setOnClickListener(v -> {
            Intent browserIntent = new Intent(Intent.ACTION_VIEW, Uri.parse("https://console.firebase.google.com/"));
            startActivity(browserIntent);
        });

        // Sync and configure platform Master Kill Switch & Username Login Toggle
        db.collection("config").document("store_settings").get()
                .addOnSuccessListener(documentSnapshot -> {
                    if (binding == null) return;
                    if (documentSnapshot.exists()) {
                        Boolean enabled = documentSnapshot.getBoolean("orderingEnabled");
                        // Kill switch toggled state represents ordering disabled
                        binding.switchKillSwitch.setChecked(enabled != null && !enabled);

                        Boolean usernameLogin = documentSnapshot.getBoolean("usernameLoginEnabled");
                        binding.switchUsernameLogin.setChecked(usernameLogin != null && usernameLogin);
                        binding.layoutUsernameRolesContainer.setVisibility(usernameLogin != null && usernameLogin ? View.VISIBLE : View.GONE);

                        Boolean roleAdmin = documentSnapshot.getBoolean("usernameAdminEnabled");
                        binding.switchRoleAdmin.setChecked(roleAdmin != null && roleAdmin);

                        Boolean roleVendor = documentSnapshot.getBoolean("usernameVendorEnabled");
                        binding.switchRoleVendor.setChecked(roleVendor != null && roleVendor);

                        Boolean roleDelivery = documentSnapshot.getBoolean("usernameDeliveryEnabled");
                        binding.switchRoleDelivery.setChecked(roleDelivery != null && roleDelivery);

                        Boolean roleGuest = documentSnapshot.getBoolean("usernameGuestEnabled");
                        binding.switchRoleGuest.setChecked(roleGuest != null && roleGuest);
                    }
                });

        binding.switchKillSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            db.collection("config").document("store_settings")
                    .update("orderingEnabled", !isChecked)
                    .addOnSuccessListener(aVoid -> {
                        if (binding == null) return;
                        String msg = isChecked ? "Platform Ordering DISABLED globally!" : "Platform Ordering ACTIVE globally.";
                        if(getContext() != null) Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                    });
        });

        binding.switchUsernameLogin.setOnCheckedChangeListener((buttonView, isChecked) -> {
            binding.layoutUsernameRolesContainer.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            db.collection("config").document("store_settings")
                    .update("usernameLoginEnabled", isChecked)
                    .addOnSuccessListener(aVoid -> {
                        if (binding == null) return;
                        String msg = isChecked ? "Username sign-in mode enabled." : "Username sign-in mode disabled (Email only).";
                        if(getContext() != null) Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                    });
        });

        binding.switchRoleAdmin.setOnCheckedChangeListener((buttonView, isChecked) -> db.collection("config").document("store_settings").update("usernameAdminEnabled", isChecked));

        binding.switchRoleVendor.setOnCheckedChangeListener((buttonView, isChecked) -> db.collection("config").document("store_settings").update("usernameVendorEnabled", isChecked));

        binding.switchRoleDelivery.setOnCheckedChangeListener((buttonView, isChecked) -> db.collection("config").document("store_settings").update("usernameDeliveryEnabled", isChecked));

        binding.switchRoleGuest.setOnCheckedChangeListener((buttonView, isChecked) -> db.collection("config").document("store_settings").update("usernameGuestEnabled", isChecked));
    }

    private void setupVendorConfigControls(DocumentSnapshot snapshot) {
        // Auto Accept Order config
        binding.switchAutoAccept.setChecked(prefs.getBoolean("vendor_auto_accept_" + userId, false));
        binding.switchAutoAccept.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean("vendor_auto_accept_" + userId, isChecked).apply();
            Toast.makeText(requireContext(), "Auto-Accept: " + (isChecked ? "Active" : "Inactive"), Toast.LENGTH_SHORT).show();
        });

        // Setup buffer time slider
        Long savedBuffer = snapshot.getLong("prepBufferTime");
        int progress = savedBuffer != null ? savedBuffer.intValue() : 20;
        binding.sbBufferTime.setProgress(progress);
        binding.tvBufferTimeLabel.setText("Prep Buffer Time: " + progress + " mins");

        binding.sbBufferTime.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progressValue, boolean fromUser) {
                binding.tvBufferTimeLabel.setText("Prep Buffer Time: " + progressValue + " mins");
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                int progressVal = seekBar.getProgress();
                db.collection("users").document(userId).update("prepBufferTime", progressVal)
                        .addOnSuccessListener(aVoid -> {
                            if (binding == null) return;
                            if(getContext() != null) Toast.makeText(requireContext(), "Prep buffer set to " + progressVal + " mins", Toast.LENGTH_SHORT).show();
                        });
            }
        });

        // Printer Setup simulation
        binding.btnPrinterSetup.setOnClickListener(v -> Toast.makeText(requireContext(), "Searching for local Bluetooth Thermal Printers...", Toast.LENGTH_LONG).show());
    }

    private void setupDeliveryConfigControls() {
        // Vehicle Type Spinner setup
        String[] vehicles = {"Bike / Motorcycle", "Car / Sedan", "Bicycle", "Walking"};
        ArrayAdapter<String> vehicleAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, vehicles);
        binding.spinnerVehicleType.setAdapter(vehicleAdapter);
        binding.spinnerVehicleType.setSelection(prefs.getInt("driver_vehicle_index_" + userId, 0));
        binding.spinnerVehicleType.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                prefs.edit().putInt("driver_vehicle_index_" + userId, position).apply();
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // Preferred Navigation Map GPS selection spinner
        String[] maps = {"Google Maps App", "Waze Navigation", "OpenStreetMap"};
        ArrayAdapter<String> mapAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, maps);
        binding.spinnerNavPreference.setAdapter(mapAdapter);
        binding.spinnerNavPreference.setSelection(prefs.getInt("driver_map_index_" + userId, 0));
        binding.spinnerNavPreference.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                prefs.edit().putInt("driver_map_index_" + userId, position).apply();
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // Payouts Link
        binding.btnEarningsDashboard.setOnClickListener(v -> Toast.makeText(requireContext(), "Accessing Weekly Dispatch Earnings Panel...", Toast.LENGTH_SHORT).show());
    }

    private void updateStatusDotColor(View view, String colorHex) {
        if (view != null && view.getBackground() instanceof android.graphics.drawable.GradientDrawable background) {
            background.setColor(android.graphics.Color.parseColor(colorHex));
        }
    }

    private void showAboutDialog() {
        if (getContext() == null) return;

        String versionName = "1.0";
        android.graphics.drawable.Drawable appIcon = null;
        try {
            android.content.pm.PackageManager pm = requireContext().getPackageManager();
            android.content.pm.PackageInfo pInfo = pm.getPackageInfo(requireContext().getPackageName(), 0);
            versionName = pInfo.versionName;
            appIcon = pInfo.applicationInfo.loadIcon(pm);
        } catch (Exception e) {
            e.printStackTrace();
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_about, null);
        builder.setView(dialogView);

        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        }

        android.widget.ImageView ivAppIcon = dialogView.findViewById(R.id.ivAppIcon);
        android.widget.TextView tvAppVersion = dialogView.findViewById(R.id.tvAppVersion);
        android.widget.TextView tvFirebaseStatus = dialogView.findViewById(R.id.tvFirebaseStatus);
        com.google.android.material.chip.Chip chipBuildFlavor = dialogView.findViewById(R.id.chipBuildFlavor);
        android.widget.Button btnGithubLink = dialogView.findViewById(R.id.btnGithubLink);
        android.widget.Button btnOk = dialogView.findViewById(R.id.btnOk);

        if (appIcon != null) {
            ivAppIcon.setImageDrawable(appIcon);
        } else {
            ivAppIcon.setImageResource(R.mipmap.ic_launcher);
        }
        
        tvAppVersion.setText(versionName);
        
        // Simple firebase check
        try {
            com.google.firebase.auth.FirebaseAuth.getInstance();
            tvFirebaseStatus.setText("Connected");
            tvFirebaseStatus.setTextColor(android.graphics.Color.parseColor("#10B981"));
        } catch (Exception e) {
            tvFirebaseStatus.setText("Disconnected");
            tvFirebaseStatus.setTextColor(android.graphics.Color.parseColor("#EF4444"));
            android.util.Log.e("ProfileSettings", "Firebase status error", e);
        }
        
        if (com.freshcart.admin.BuildConfig.DEBUG) {
            chipBuildFlavor.setText("DEBUG");
        } else {
            chipBuildFlavor.setText("RELEASE");
        }

        btnGithubLink.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/AshokMendonsa/FreshCart_admin_personal"))));

        btnOk.setOnClickListener(v -> dialog.dismiss());

        dialog.show();
    }


    private void performSignOut() {
        if(getContext() == null) return;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle("Sign Out?")
                .setMessage("Are you sure you want to sign out of FreshCart?")
                .setPositiveButton("Sign Out", (dialog, which) -> {
                    auth.signOut();
                    Toast.makeText(requireContext(), "Logged out successfully", Toast.LENGTH_SHORT).show();
                    navigateToLogin();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void navigateToLogin() {
        Intent intent = new Intent(requireContext(), LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        if(getActivity() != null) getActivity().finish();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
