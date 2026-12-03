package com.example.freshcart.firebase;

import com.example.freshcart.models.DeliveryAddress;
import com.example.freshcart.models.User;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Java Repository for user profile, authentication metadata, address book,
 * notification settings, and recently viewed products in Firestore.
 * Strictly maps to the "users" collection used across both Main & Support Apps.
 */
public class UserRepository {

    private static final String COLLECTION = "users";

    private UserRepository() {}

    public static void createUserDocument(User user, Runnable onSuccess, FailureCallback onFailure) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(user.getUid())
                .set(user, SetOptions.merge())
                .addOnSuccessListener(aVoid -> { if (onSuccess != null) onSuccess.run(); })
                .addOnFailureListener(e -> { if (onFailure != null) onFailure.onError(e.getMessage()); });
    }

    public static void getUserDocument(String uid, UserCallback onSuccess, FailureCallback onFailure) {
        if (uid == null || uid.isEmpty()) {
            if (onFailure != null) onFailure.onError("Invalid UID");
            return;
        }
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(uid)
                .get()
                .addOnSuccessListener((DocumentSnapshot doc) -> {
                    if (doc.exists()) {
                        User user = doc.toObject(User.class);
                        if (user != null) {
                            user.setUid(doc.getId());
                            // Fallback checks for various field naming styles in Firestore
                            Boolean isEliteSub = doc.getBoolean("isEliteSubscription");
                            Boolean isElite = doc.getBoolean("isElite");
                            Boolean eliteSub = doc.getBoolean("eliteSubscription");
                            Boolean vipMem = doc.getBoolean("vipMember");
                            if (Boolean.TRUE.equals(isEliteSub) || Boolean.TRUE.equals(isElite) || Boolean.TRUE.equals(eliteSub) || Boolean.TRUE.equals(vipMem)) {
                                user.setEliteSubscription(true);
                            }
                            Long exp = doc.getLong("subscriptionExpiry");
                            if (exp != null && exp > 0) {
                                user.setSubscriptionExpiry(exp);
                            }
                            String plan = doc.getString("subscriptionPlan");
                            if (plan != null && !plan.isEmpty()) {
                                user.setSubscriptionPlan(plan);
                            }
                            String avatarField = doc.getString("profileImageUrl");
                            if (avatarField == null || avatarField.isEmpty()) avatarField = doc.getString("profileImageUri");
                            if (avatarField == null || avatarField.isEmpty()) avatarField = doc.getString("photoUrl");
                            if (avatarField == null || avatarField.isEmpty()) avatarField = doc.getString("avatar");
                            if (avatarField != null && !avatarField.isEmpty()) {
                                user.setProfileImageUrl(avatarField);
                                user.setProfileImageUri(avatarField);
                            }
                        }
                        if (onSuccess != null) onSuccess.onResult(user);
                    } else {
                        if (onSuccess != null) onSuccess.onResult(null);
                    }
                })
                .addOnFailureListener(e -> {
                    if (onFailure != null) onFailure.onError(e.getMessage());
                });
    }

    public static void updateUserField(String uid, String field, Object value, Runnable onSuccess, FailureCallback onFailure) {
        if (uid == null || uid.isEmpty()) return;
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(uid)
                .update(field, value)
                .addOnSuccessListener(v -> { if (onSuccess != null) onSuccess.run(); })
                .addOnFailureListener(e -> { if (onFailure != null) onFailure.onError(e.getMessage()); });
    }

    public static void updateProfile(String uid, String name, String phone, String photoUrl, Runnable onSuccess, FailureCallback onFailure) {
        Map<String, Object> updates = new HashMap<>();
        if (name != null) updates.put("name", name);
        if (phone != null) updates.put("phone", phone);
        if (photoUrl != null) {
            updates.put("profileImageUrl", photoUrl);
            updates.put("profileImageUri", photoUrl);
        }

        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(uid)
                .update(updates)
                .addOnSuccessListener(v -> { if (onSuccess != null) onSuccess.run(); })
                .addOnFailureListener(e -> { if (onFailure != null) onFailure.onError(e.getMessage()); });
    }

    public static void updateProfileImage(String uid, String photoUrl, Runnable onSuccess, FailureCallback onFailure) {
        if (uid == null || uid.isEmpty()) return;
        Map<String, Object> updates = new HashMap<>();
        updates.put("profileImageUrl", photoUrl);
        updates.put("profileImageUri", photoUrl);

        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(uid)
                .update(updates)
                .addOnSuccessListener(v -> { if (onSuccess != null) onSuccess.run(); })
                .addOnFailureListener(e -> { if (onFailure != null) onFailure.onError(e.getMessage()); });
    }

    public static void loadProfileImage(android.content.Context context, String imageSource, android.widget.ImageView imageView) {
        if (imageView == null || context == null) return;
        if (context instanceof android.app.Activity) {
            android.app.Activity act = (android.app.Activity) context;
            if (act.isFinishing() || act.isDestroyed()) return;
        }
        if (imageSource == null || imageSource.trim().isEmpty()) {
            imageView.setImageResource(com.example.freshcart.R.drawable.ic_profile);
            return;
        }

        try {
            if (imageSource.startsWith("data:image/") || (!imageSource.startsWith("http://") && !imageSource.startsWith("https://") && !imageSource.startsWith("content://") && !imageSource.startsWith("file://"))) {
                String cleanBase64 = imageSource.trim();
                if (cleanBase64.contains(",")) {
                    cleanBase64 = cleanBase64.substring(cleanBase64.indexOf(",") + 1).trim();
                }
                byte[] decodedString = android.util.Base64.decode(cleanBase64, android.util.Base64.DEFAULT);
                android.graphics.Bitmap decodedByte = android.graphics.BitmapFactory.decodeByteArray(decodedString, 0, decodedString.length);
                if (decodedByte != null) {
                    com.bumptech.glide.Glide.with(context)
                            .load(decodedByte)
                            .placeholder(com.example.freshcart.R.drawable.ic_profile)
                            .circleCrop()
                            .into(imageView);
                    return;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        try {
            com.bumptech.glide.Glide.with(context)
                    .load(imageSource)
                    .placeholder(com.example.freshcart.R.drawable.ic_profile)
                    .error(com.example.freshcart.R.drawable.ic_profile)
                    .circleCrop()
                    .into(imageView);
        } catch (Exception e) {
            e.printStackTrace();
            imageView.setImageResource(com.example.freshcart.R.drawable.ic_profile);
        }
    }

    public static void addDeliveryAddress(String uid, DeliveryAddress address, Runnable onSuccess, FailureCallback onFailure) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(uid)
                .update("addresses", FieldValue.arrayUnion(address))
                .addOnSuccessListener(v -> { if (onSuccess != null) onSuccess.run(); })
                .addOnFailureListener(e -> { if (onFailure != null) onFailure.onError(e.getMessage()); });
    }

    public static void updateNotificationSettings(String uid, boolean pushEnabled, boolean promoEnabled, Runnable onSuccess, FailureCallback onFailure) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("pushNotificationsEnabled", pushEnabled);
        updates.put("promoAlertsEnabled", promoEnabled);

        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(uid)
                .update(updates)
                .addOnSuccessListener(v -> { if (onSuccess != null) onSuccess.run(); })
                .addOnFailureListener(e -> { if (onFailure != null) onFailure.onError(e.getMessage()); });
    }

    public static void addRecentlyViewedProduct(String uid, String productId, Runnable onSuccess) {
        if (uid == null || productId == null) return;
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(uid)
                .update("recentlyViewedProductIds", FieldValue.arrayUnion(productId))
                .addOnSuccessListener(v -> { if (onSuccess != null) onSuccess.run(); });
    }

    public static void addToWishlist(String uid, String productId, Runnable onSuccess, FailureCallback onFailure) {
        if (uid == null || productId == null) return;
        Map<String, Object> data = new HashMap<>();
        data.put("wishlistProductIds", FieldValue.arrayUnion(productId));
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(uid)
                .set(data, SetOptions.merge())
                .addOnSuccessListener(v -> { if (onSuccess != null) onSuccess.run(); })
                .addOnFailureListener(e -> { if (onFailure != null) onFailure.onError(e.getMessage()); });
    }

    public static void removeFromWishlist(String uid, String productId, Runnable onSuccess, FailureCallback onFailure) {
        if (uid == null || productId == null) return;
        Map<String, Object> data = new HashMap<>();
        data.put("wishlistProductIds", FieldValue.arrayRemove(productId));
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(uid)
                .set(data, SetOptions.merge())
                .addOnSuccessListener(v -> { if (onSuccess != null) onSuccess.run(); })
                .addOnFailureListener(e -> { if (onFailure != null) onFailure.onError(e.getMessage()); });
    }

    public static void updateWalletBalance(String uid, int newBalance, Runnable onSuccess, FailureCallback onFailure) {
        if (uid == null) return;
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(uid)
                .update("walletBalance", newBalance)
                .addOnSuccessListener(v -> { if (onSuccess != null) onSuccess.run(); })
                .addOnFailureListener(e -> { if (onFailure != null) onFailure.onError(e.getMessage()); });
    }

    public interface UserCallback {
        void onResult(User user);
    }

    public interface FailureCallback {
        void onError(String errorMessage);
    }
}
