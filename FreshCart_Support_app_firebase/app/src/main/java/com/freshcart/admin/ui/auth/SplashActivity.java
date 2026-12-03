package com.freshcart.admin.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.viewpager2.widget.ViewPager2;
import com.freshcart.admin.R;
import java.util.ArrayList;
import java.util.List;
import com.freshcart.admin.ui.utils.ThemeUtils;
import com.freshcart.admin.ui.auth.OnboardingItem;
import com.freshcart.admin.ui.auth.OnboardingAdapter;
import com.freshcart.admin.ui.auth.LoginActivity;

public class SplashActivity extends AppCompatActivity {

    private OnboardingAdapter onboardingAdapter;
    private LinearLayout layoutOnboardingIndicators;
    private Button btnNext;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        android.content.SharedPreferences themePrefs = getSharedPreferences("freshcart_prefs", MODE_PRIVATE);
        boolean isMaterialTheme = themePrefs.getBoolean("material_theme_enabled", true);
        setTheme(isMaterialTheme ? R.style.Theme_FreshCart : R.style.Theme_FreshCart_Default);
        super.onCreate(savedInstanceState);
        
        // If already logged in, navigate straight to DashboardActivity
        com.google.firebase.auth.FirebaseUser currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            Intent intent = new Intent(getApplicationContext(), com.freshcart.admin.ui.common.DashboardActivity.class);
            intent.putExtra("userId", currentUser.getUid());
            startActivity(intent);
            finish();
            return;
        }

        // Check if onboarding is already completed
        if (themePrefs.getBoolean("onboarding_completed", false)) {
            startActivity(new Intent(getApplicationContext(), LoginActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_splash);
        ThemeUtils.applyTheme(this);

        layoutOnboardingIndicators = findViewById(R.id.dotsIndicator);
        btnNext = findViewById(R.id.btnNext);

        setupOnboardingItems();
        ViewPager2 onboardingViewPager = findViewById(R.id.viewPager);
        onboardingViewPager.setAdapter(onboardingAdapter);
        setupOnboardingIndicators();
        setCurrentOnboardingIndicator(0);

        onboardingViewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                setCurrentOnboardingIndicator(position);
                if (position == onboardingAdapter.getItemCount() - 1) {
                    btnNext.setText("Get Started");
                } else {
                    btnNext.setText("Next");
                }
            }
        });

        btnNext.setOnClickListener(v -> {
            if (onboardingViewPager.getCurrentItem() + 1 < onboardingAdapter.getItemCount()) {
                onboardingViewPager.setCurrentItem(onboardingViewPager.getCurrentItem() + 1);
            } else {
                // Save onboarding completed state
                themePrefs.edit().putBoolean("onboarding_completed", true).apply();
                
                com.google.firebase.auth.FirebaseUser user = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
                if (user != null) {
                    Intent intent = new Intent(getApplicationContext(), com.freshcart.admin.ui.common.DashboardActivity.class);
                    intent.putExtra("userId", user.getUid());
                    startActivity(intent);
                } else {
                    startActivity(new Intent(getApplicationContext(), LoginActivity.class));
                }
                finish();
            }
        });
    }

    private void setupOnboardingItems() {
        List<OnboardingItem> onboardingItems = new ArrayList<>();
        onboardingItems.add(new OnboardingItem("FreshCart Admin", "Seamlessly manage orders, dispatch deliveries, and track real-time analytics."));
        onboardingItems.add(new OnboardingItem("Delivery Ecosystem", "Assign delivery partners and monitor live delivery status on the map."));
        onboardingItems.add(new OnboardingItem("Vendor Dashboard", "Analyze sales, manage product inventory, and optimize your overall business operations."));
        onboardingAdapter = new OnboardingAdapter(onboardingItems);
    }

    private void setupOnboardingIndicators() {
        ImageView[] indicators = new ImageView[onboardingAdapter.getItemCount()];
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        layoutParams.setMargins(8, 0, 8, 0);
        for (int i = 0; i < indicators.length; i++) {
            indicators[i] = new ImageView(getApplicationContext());
            indicators[i].setImageDrawable(ContextCompat.getDrawable(getApplicationContext(), R.drawable.indicator_inactive));
            indicators[i].setLayoutParams(layoutParams);
            layoutOnboardingIndicators.addView(indicators[i]);
        }
    }

    private void setCurrentOnboardingIndicator(int index) {
        int childCount = layoutOnboardingIndicators.getChildCount();
        for (int i = 0; i < childCount; i++) {
            ImageView imageView = (ImageView) layoutOnboardingIndicators.getChildAt(i);
            if (i == index) {
                imageView.setImageDrawable(ContextCompat.getDrawable(getApplicationContext(), R.drawable.indicator_active));
            } else {
                imageView.setImageDrawable(ContextCompat.getDrawable(getApplicationContext(), R.drawable.indicator_inactive));
            }
        }
    }
}
