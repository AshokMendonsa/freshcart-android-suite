package com.example.freshcart.models;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Clean Object-Oriented Java Data Model for User Profile in FreshCart.
 * Maps directly to Firestore documents under the "users" collection.
 * Fully synchronized with Support App admin and customer management.
 */
public class User implements Serializable {
    private String uid;       // Firebase Auth UID
    private String name;
    private String email;
    private String phone;
    private String address;
    private String profileImageUrl;
    private String profileImageUri; // Synchronized with Support App
    private String role = "CUSTOMER"; // "CUSTOMER" or "ADMIN"
    private long createdAt;
    private String password;
    
    // Preferences & Customer Features
    private boolean eliteSubscription = false;
    private String subscriptionPlan; // e.g. "WEEKLY", "MONTHLY", "3MONTHS", "YEARLY"
    private long subscriptionExpiry = 0; // Timestamp in millis
    private boolean pushNotificationsEnabled = true;
    private boolean promoAlertsEnabled = true;
    private List<String> recentlyViewedProductIds = new ArrayList<>();
    private List<String> wishlistProductIds = new ArrayList<>();
    private List<DeliveryAddress> addresses = new ArrayList<>();
    private int walletBalance = 0;

    /** Required by Firestore for automatic deserialization */
    public User() {}

    public User(String uid, String name, String email, String phone, String address, String role, long createdAt) {
        this.uid = uid;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.address = address;
        this.role = role != null ? role : "CUSTOMER";
        this.createdAt = createdAt;
    }

    public User(String uid, String name, String email, String phone, String role, long createdAt) {
        this(uid, name, email, phone, "", role, createdAt);
    }

    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    @com.google.firebase.firestore.PropertyName("profileImageUrl")
    public String getProfileImageUrl() { 
        if (profileImageUrl != null && !profileImageUrl.isEmpty()) return profileImageUrl;
        return profileImageUri; 
    }
    @com.google.firebase.firestore.PropertyName("profileImageUrl")
    public void setProfileImageUrl(String profileImageUrl) { this.profileImageUrl = profileImageUrl; }

    @com.google.firebase.firestore.PropertyName("profileImageUri")
    public String getProfileImageUri() { 
        if (profileImageUri != null && !profileImageUri.isEmpty()) return profileImageUri;
        return profileImageUrl;
    }
    @com.google.firebase.firestore.PropertyName("profileImageUri")
    public void setProfileImageUri(String profileImageUri) { this.profileImageUri = profileImageUri; }

    @com.google.firebase.firestore.PropertyName("photoUrl")
    public void setPhotoUrl(String photoUrl) {
        if (photoUrl != null && !photoUrl.isEmpty()) {
            if (this.profileImageUrl == null || this.profileImageUrl.isEmpty()) this.profileImageUrl = photoUrl;
            if (this.profileImageUri == null || this.profileImageUri.isEmpty()) this.profileImageUri = photoUrl;
        }
    }

    @com.google.firebase.firestore.PropertyName("avatar")
    public void setAvatar(String avatar) {
        if (avatar != null && !avatar.isEmpty()) {
            if (this.profileImageUrl == null || this.profileImageUrl.isEmpty()) this.profileImageUrl = avatar;
            if (this.profileImageUri == null || this.profileImageUri.isEmpty()) this.profileImageUri = avatar;
        }
    }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    @com.google.firebase.firestore.PropertyName("eliteSubscription")
    public boolean isEliteSubscription() { return eliteSubscription; }

    @com.google.firebase.firestore.PropertyName("eliteSubscription")
    public void setEliteSubscription(boolean eliteSubscription) { this.eliteSubscription = eliteSubscription; }

    @com.google.firebase.firestore.PropertyName("isEliteSubscription")
    public void setIsEliteSubscription(boolean elite) { this.eliteSubscription = elite; }

    @com.google.firebase.firestore.PropertyName("isElite")
    public void setIsElite(boolean elite) { this.eliteSubscription = elite; }

    @com.google.firebase.firestore.PropertyName("vipMember")
    public void setVipMember(boolean elite) { this.eliteSubscription = elite; }

    @com.google.firebase.firestore.PropertyName("subscriptionPlan")
    public String getSubscriptionPlan() { return subscriptionPlan; }

    @com.google.firebase.firestore.PropertyName("subscriptionPlan")
    public void setSubscriptionPlan(String subscriptionPlan) { this.subscriptionPlan = subscriptionPlan; }

    @com.google.firebase.firestore.PropertyName("subscriptionExpiry")
    public long getSubscriptionExpiry() { return subscriptionExpiry; }

    @com.google.firebase.firestore.PropertyName("subscriptionExpiry")
    public void setSubscriptionExpiry(long subscriptionExpiry) { this.subscriptionExpiry = subscriptionExpiry; }

    public boolean isPushNotificationsEnabled() { return pushNotificationsEnabled; }
    public void setPushNotificationsEnabled(boolean pushNotificationsEnabled) { this.pushNotificationsEnabled = pushNotificationsEnabled; }

    public boolean isPromoAlertsEnabled() { return promoAlertsEnabled; }
    public void setPromoAlertsEnabled(boolean promoAlertsEnabled) { this.promoAlertsEnabled = promoAlertsEnabled; }

    public List<String> getRecentlyViewedProductIds() { return recentlyViewedProductIds; }
    public void setRecentlyViewedProductIds(List<String> recentlyViewedProductIds) { this.recentlyViewedProductIds = recentlyViewedProductIds; }

    public List<DeliveryAddress> getAddresses() { return addresses; }
    public void setAddresses(List<DeliveryAddress> addresses) { this.addresses = addresses; }

    public List<String> getWishlistProductIds() { return wishlistProductIds; }
    public void setWishlistProductIds(List<String> wishlistProductIds) { this.wishlistProductIds = wishlistProductIds; }

    public int getWalletBalance() { return walletBalance; }
    public void setWalletBalance(int walletBalance) { this.walletBalance = walletBalance; }

    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
}
