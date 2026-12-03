package com.freshcart.admin.ui.common;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;

import com.freshcart.admin.R;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.freshcart.admin.ui.utils.ImageUtils;
import com.freshcart.admin.ui.auth.LoginActivity;

public class ProfileDialogFragment extends DialogFragment {

    private FirebaseAuth auth;
    private FirebaseFirestore db;

    public ProfileDialogFragment() {
        // Required empty public constructor
    }

    public static ProfileDialogFragment newInstance() {
        return new ProfileDialogFragment();
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        // Inflate layout for this fragment
        View view = inflater.inflate(R.layout.dialog_profile, container, false);

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        TextView tvAvatar = view.findViewById(R.id.tvProfileAvatar);
        TextView tvName = view.findViewById(R.id.tvProfileName);
        TextView tvEmail = view.findViewById(R.id.tvProfileEmail);
        TextView tvRole = view.findViewById(R.id.tvProfileRole);
        android.widget.ImageView ivProfileImage = view.findViewById(R.id.ivProfileImage);
        View viewProfileStatusDot = view.findViewById(R.id.viewProfileStatusDot);
        Button btnClose = view.findViewById(R.id.btnProfileClose);
        Button btnLogout = view.findViewById(R.id.btnProfileLogout);

        // Load current auth details
        FirebaseUser currentUser = auth.getCurrentUser();
        if (currentUser != null) {
            String email = currentUser.getEmail();
            tvEmail.setText(email);
            
            // Set initial avatar to email letter temporarily
            if (email != null && email.length() > 0) {
                tvAvatar.setText(email.substring(0, 1).toUpperCase());
            }

            // Fetch extra profile details from Firestore
            db.collection("users").document(currentUser.getUid()).get()
                    .addOnSuccessListener(documentSnapshot -> {
                        if (documentSnapshot.exists()) {
                            String name = documentSnapshot.getString("name");
                            String role = documentSnapshot.getString("role");

                            if (name != null && !name.isEmpty()) {
                                tvName.setText(name);
                                tvAvatar.setText(name.substring(0, 1).toUpperCase());
                            }
                            if (role != null && !role.isEmpty()) {
                                tvRole.setText("ROLE: " + role.toUpperCase());
                            }

                            // Fetch and set status color dot
                            String activeStatus = documentSnapshot.getString("activeStatus");
                            if (activeStatus == null) activeStatus = "active";
                            if ("active".equalsIgnoreCase(activeStatus)) {
                                updateStatusDotColor(viewProfileStatusDot, "#10B981");
                            } else if ("offline".equalsIgnoreCase(activeStatus)) {
                                updateStatusDotColor(viewProfileStatusDot, "#EF4444");
                            } else if ("break".equalsIgnoreCase(activeStatus)) {
                                updateStatusDotColor(viewProfileStatusDot, "#F59E0B");
                            }

                            // Fetch and set profile image URI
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
                            if (profileImageUriStr != null && !profileImageUriStr.isEmpty()) {
                                ImageUtils.loadProfileImage(getContext(), profileImageUriStr, ivProfileImage);
                                ivProfileImage.setVisibility(View.VISIBLE);
                                tvAvatar.setVisibility(View.GONE);
                            }
                        } else {
                            tvName.setText("Developer Test Account");
                            tvRole.setText("ROLE: UNASSIGNED");
                        }
                    })
                    .addOnFailureListener(e -> {
                        tvName.setText("Offline Test User");
                        tvRole.setText("ROLE: OFFLINE");
                    });
        } else {
            tvName.setText("Not Authenticated");
            tvEmail.setText("No User Session");
            tvRole.setText("ROLE: NONE");
        }

        // Setup Buttons click actions
        btnClose.setOnClickListener(v -> dismiss());

        btnLogout.setOnClickListener(v -> performSignOut());

        return view;
    }

    @Override
    public void onStart() {
        super.onStart();
        // Make the dialog background transparent so the rounded corners of dialog_profile render beautifully
        if (getDialog() != null && getDialog().getWindow() != null) {
            getDialog().getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            
            // Set width to match parent with some margins
            getDialog().getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    /**
     * Operation: Signs out of Firebase Auth, clears activity stack, and redirects to LoginActivity
     */
    private void performSignOut() {
        if (getActivity() == null) return;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(getActivity())
                .setTitle("Sign Out?")
                .setMessage("Are you sure you want to sign out of FreshCart?")
                .setPositiveButton("Sign Out", (dialog, which) -> {
                    auth.signOut();
                    dismiss();
                    Toast.makeText(getActivity(), "Signed out successfully", Toast.LENGTH_SHORT).show();
                    Intent intent = new Intent(getActivity(), LoginActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);
                    if (getActivity() != null) {
                        getActivity().finish();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateStatusDotColor(View view, String colorHex) {
        if (view != null && view.getBackground() instanceof android.graphics.drawable.GradientDrawable) {
            android.graphics.drawable.GradientDrawable background = (android.graphics.drawable.GradientDrawable) view.getBackground();
            background.setColor(android.graphics.Color.parseColor(colorHex));
        }
    }
}
