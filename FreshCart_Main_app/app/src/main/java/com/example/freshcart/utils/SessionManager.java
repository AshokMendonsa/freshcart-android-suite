package com.example.freshcart.utils;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * SessionManager handles saving and retrieving user session state in SharedPreferences.
 * Supports Firebase Auth UID, user display name, email address, phone, address, role.
 */
public class SessionManager {

    private static final String PREF_NAME = "FreshCartSession";
    private static final String KEY_IS_LOGGED_IN = "isLoggedIn";
    private static final String KEY_USER_ID = "userId"; // Local numeric ID fallback
    private static final String KEY_FIREBASE_UID = "firebaseUid";
    private static final String KEY_USER_NAME = "userName";
    private static final String KEY_USER_EMAIL = "userEmail";
    private static final String KEY_USER_PHONE = "userPhone";
    private static final String KEY_USER_ADDRESS = "userAddress";
    private static final String KEY_USER_ROLE = "userRole";
    private static final String KEY_IS_ELITE = "isElite";
    private static final String KEY_USER_AVATAR = "userAvatar";

    private SharedPreferences prefs;
    private SharedPreferences.Editor editor;

    public SessionManager(Context context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        editor = prefs.edit();
    }

    public void createLoginSession(String uid, String name, String email, String phone, String address, String role) {
        editor.putBoolean(KEY_IS_LOGGED_IN, true);
        editor.putString(KEY_FIREBASE_UID, uid);
        editor.putInt(KEY_USER_ID, uid != null ? Math.abs(uid.hashCode()) : 1);
        editor.putString(KEY_USER_NAME, name != null ? name : "User");
        editor.putString(KEY_USER_EMAIL, email != null ? email : "");
        editor.putString(KEY_USER_PHONE, phone != null ? phone : "");
        editor.putString(KEY_USER_ADDRESS, address != null ? address : "");
        editor.putString(KEY_USER_ROLE, role != null ? role : "CUSTOMER");
        editor.apply();
    }

    public void createLoginSession(String uid, String name, String email, String role) {
        createLoginSession(uid, name, email, "", "", role);
    }

    /** Legacy overload */
    public void createLoginSession(int id, String name, String email, String role) {
        editor.putBoolean(KEY_IS_LOGGED_IN, true);
        editor.putInt(KEY_USER_ID, id);
        editor.putString(KEY_USER_NAME, name);
        editor.putString(KEY_USER_EMAIL, email);
        editor.putString(KEY_USER_ROLE, role);
        editor.apply();
    }

    public boolean isLoggedIn() {
        return prefs.getBoolean(KEY_IS_LOGGED_IN, false);
    }

    public void logoutUser() {
        editor.clear();
        editor.apply();
    }

    public String getFirebaseUid() {
        return prefs.getString(KEY_FIREBASE_UID, "");
    }

    public int getUserId() {
        return prefs.getInt(KEY_USER_ID, 1);
    }

    public boolean isElite() {
        return prefs.getBoolean(KEY_IS_ELITE, false);
    }

    public void setElite(boolean isElite) {
        prefs.edit().putBoolean(KEY_IS_ELITE, isElite).commit();
    }

    public String getUserName() {
        String name = prefs.getString(KEY_USER_NAME, "");
        if (name != null && !name.trim().isEmpty() && !name.equalsIgnoreCase("User") && !name.startsWith("GUEST_")) {
            return name.trim();
        }
        
        // Fallback: derive friendly name from email if available
        String email = getUserEmail();
        if (email != null && !email.trim().isEmpty() && email.contains("@")) {
            String prefix = email.split("@")[0].replace(".", " ").replace("_", " ").replace("-", " ").trim();
            if (!prefix.isEmpty()) {
                String[] words = prefix.split("\\s+");
                StringBuilder sb = new StringBuilder();
                for (String w : words) {
                    if (!w.isEmpty()) {
                        sb.append(Character.toUpperCase(w.charAt(0)));
                        if (w.length() > 1) sb.append(w.substring(1));
                        sb.append(" ");
                    }
                }
                String derived = sb.toString().trim();
                if (!derived.isEmpty()) return derived;
            }
        }
        
        return "FreshCart Shopper";
    }

    public String getUserEmail() {
        return prefs.getString(KEY_USER_EMAIL, "");
    }

    public String getUserPhone() {
        return prefs.getString(KEY_USER_PHONE, "");
    }

    public String getUserAddress() {
        return prefs.getString(KEY_USER_ADDRESS, "");
    }

    public String getUserRole() {
        return prefs.getString(KEY_USER_ROLE, "CUSTOMER");
    }

    public String getUserAvatar() {
        return prefs.getString(KEY_USER_AVATAR, "");
    }

    public void setUserAvatar(String avatar) {
        editor.putString(KEY_USER_AVATAR, avatar != null ? avatar : "").apply();
    }

    public void updateUserProfile(String name, String phone, String email, String address) {
        if (name != null) editor.putString(KEY_USER_NAME, name);
        if (phone != null) editor.putString(KEY_USER_PHONE, phone);
        if (email != null) editor.putString(KEY_USER_EMAIL, email);
        if (address != null) editor.putString(KEY_USER_ADDRESS, address);
        editor.apply();
    }

    public void updateUserRole(String role) {
        if (role != null) {
            editor.putString(KEY_USER_ROLE, role);
            editor.apply();
        }
    }

    // Coupon Persistence
    private static final String KEY_APPLIED_COUPON_CODE = "appliedCouponCode";
    private static final String KEY_APPLIED_COUPON_DISCOUNT = "appliedCouponDiscount";
    private static final String KEY_HAS_APPLIED_COUPON = "hasAppliedCoupon";

    public void saveAppliedCoupon(String code, double discountPercentage) {
        editor.putString(KEY_APPLIED_COUPON_CODE, code != null ? code : "");
        editor.putFloat(KEY_APPLIED_COUPON_DISCOUNT, (float) discountPercentage);
        editor.putBoolean(KEY_HAS_APPLIED_COUPON, code != null && !code.trim().isEmpty());
        editor.apply();
    }

    public String getAppliedCouponCode() {
        return prefs.getString(KEY_APPLIED_COUPON_CODE, "");
    }

    public double getAppliedCouponDiscount() {
        return (double) prefs.getFloat(KEY_APPLIED_COUPON_DISCOUNT, 0.0f);
    }

    public boolean hasAppliedCoupon() {
        return prefs.getBoolean(KEY_HAS_APPLIED_COUPON, false) && !getAppliedCouponCode().isEmpty();
    }

    public void clearAppliedCoupon() {
        editor.remove(KEY_APPLIED_COUPON_CODE);
        editor.remove(KEY_APPLIED_COUPON_DISCOUNT);
        editor.putBoolean(KEY_HAS_APPLIED_COUPON, false);
        editor.apply();
    }
}
