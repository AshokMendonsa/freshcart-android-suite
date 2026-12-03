package com.example.freshcart.utils;

import android.app.Activity;
import android.content.Intent;
import android.view.View;

import com.example.freshcart.R;
import com.example.freshcart.activities.HomeActivity;

public class BottomNavUtils {
    public static void setupUniversalBottomNav(Activity activity, int currentTabIndex) {
        View btnHome = activity.findViewById(R.id.homeNavBtnHome);
        View btnCategories = activity.findViewById(R.id.homeNavBtnCategories);
        View btnCart = activity.findViewById(R.id.homeNavBtnCart);
        View btnRoleExtra = activity.findViewById(R.id.homeNavBtnRoleExtra);
        View btnProfile = activity.findViewById(R.id.homeNavBtnProfile);

        if (btnHome != null) {
            btnHome.setOnClickListener(v -> navigateToTab(activity, currentTabIndex, 0));
        }
        if (btnCategories != null) {
            btnCategories.setOnClickListener(v -> navigateToTab(activity, currentTabIndex, 1));
        }
        if (btnCart != null) {
            btnCart.setOnClickListener(v -> navigateToTab(activity, currentTabIndex, 2));
        }
        if (btnProfile != null) {
            btnProfile.setOnClickListener(v -> navigateToTab(activity, currentTabIndex, 4));
        }

        SessionManager session = new SessionManager(activity);
        String role = session.getUserRole();
        if ("VENDOR".equalsIgnoreCase(role)) {
            if (btnRoleExtra != null) {
                btnRoleExtra.setVisibility(View.VISIBLE);
                android.widget.TextView text = activity.findViewById(R.id.homeNavTextRoleExtra);
                android.widget.ImageView icon = activity.findViewById(R.id.homeNavIconRoleExtra);
                if (text != null) text.setText("Store");
                if (icon != null) icon.setImageResource(R.drawable.ic_store);
                btnRoleExtra.setOnClickListener(v -> navigateToTab(activity, currentTabIndex, 10));
            }
        } else if ("DELIVERY".equalsIgnoreCase(role)) {
            if (btnRoleExtra != null) {
                btnRoleExtra.setVisibility(View.VISIBLE);
                android.widget.TextView text = activity.findViewById(R.id.homeNavTextRoleExtra);
                android.widget.ImageView icon = activity.findViewById(R.id.homeNavIconRoleExtra);
                if (text != null) text.setText("Delivery");
                if (icon != null) icon.setImageResource(R.drawable.ic_orders);
                btnRoleExtra.setOnClickListener(v -> navigateToTab(activity, currentTabIndex, 20));
            }
        } else {
            if (btnRoleExtra != null) btnRoleExtra.setVisibility(View.GONE);
        }

        updateNavUI(activity, currentTabIndex);
    }

    private static void navigateToTab(Activity activity, int currentTabIndex, int targetTabIndex) {
        if (currentTabIndex == targetTabIndex) return; // Already here

        // If target is a HomeActivity tab, launch HomeActivity with that tab
        Intent intent = new Intent(activity, HomeActivity.class);
        intent.putExtra("open_tab", targetTabIndex);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(intent);
        if (!(activity instanceof HomeActivity)) {
            activity.finish();
        }
    }

    public static void updateNavUI(Activity activity, int tabIndex) {
        int colorActive = androidx.core.content.ContextCompat.getColor(activity, R.color.nav_selected);
        int colorInactive = androidx.core.content.ContextCompat.getColor(activity, R.color.nav_unselected);

        android.widget.ImageView iconHome = activity.findViewById(R.id.homeNavIconHome);
        android.widget.TextView textHome = activity.findViewById(R.id.homeNavTextHome);
        android.widget.ImageView iconCategories = activity.findViewById(R.id.homeNavIconCategories);
        android.widget.TextView textCategories = activity.findViewById(R.id.homeNavTextCategories);
        android.widget.ImageView iconCart = activity.findViewById(R.id.homeNavIconCart);
        android.widget.TextView textCart = activity.findViewById(R.id.homeNavTextCart);
        android.widget.ImageView iconRole = activity.findViewById(R.id.homeNavIconRoleExtra);
        android.widget.TextView textRole = activity.findViewById(R.id.homeNavTextRoleExtra);
        android.widget.ImageView iconProfile = activity.findViewById(R.id.homeNavIconProfile);
        android.widget.TextView textProfile = activity.findViewById(R.id.homeNavTextProfile);

        if (iconHome != null) iconHome.setColorFilter(tabIndex == 0 ? colorActive : colorInactive);
        if (textHome != null) textHome.setTextColor(tabIndex == 0 ? colorActive : colorInactive);

        if (iconCategories != null) iconCategories.setColorFilter(tabIndex == 1 ? colorActive : colorInactive);
        if (textCategories != null) textCategories.setTextColor(tabIndex == 1 ? colorActive : colorInactive);

        if (iconCart != null) iconCart.setColorFilter(tabIndex == 2 ? colorActive : colorInactive);
        if (textCart != null) textCart.setTextColor(tabIndex == 2 ? colorActive : colorInactive);

        if (iconRole != null) iconRole.setColorFilter(tabIndex == 10 || tabIndex == 20 ? colorActive : colorInactive);
        if (textRole != null) textRole.setTextColor(tabIndex == 10 || tabIndex == 20 ? colorActive : colorInactive);

        if (iconProfile != null) iconProfile.setColorFilter(tabIndex == 4 ? colorActive : colorInactive);
        if (textProfile != null) textProfile.setTextColor(tabIndex == 4 ? colorActive : colorInactive);
    }
}
