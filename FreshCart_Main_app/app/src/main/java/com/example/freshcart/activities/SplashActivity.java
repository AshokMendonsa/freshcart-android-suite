package com.example.freshcart.activities;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.example.freshcart.R;
import com.example.freshcart.database.DatabaseHelper;

public class SplashActivity extends AppCompatActivity {

    private View splashGlowCircleOuter;
    private View splashGlowCircle;
    private View splashBurstRing;
    private View splashHeroWrapper;
    private View chipDelivery;
    private View dotLayout;
    private View dot1, dot2, dot3, dot4;
    private TextView tvSplashFooter;

    // 8 Floating Fresh Produce Items
    private View produceAvocado;
    private View produceStrawberry;
    private View produceCarrot;
    private View produceBroccoli;
    private View produceOrange;
    private View produceApple;
    private View produceTomato;
    private View produceGrapes;

    private View[] produceItems;

    private ObjectAnimator floatAnimator;
    private ObjectAnimator glowPulseOuter;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable dotRunnable;
    private Runnable splashRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Dark status bar matching deep luxury obsidian-emerald background
        getWindow().getDecorView().setSystemUiVisibility(0);
        getWindow().setStatusBarColor(Color.parseColor("#071915"));

        setContentView(R.layout.activity_splash);

        // Pre-warm local SQLite database
        try {
            new DatabaseHelper(this).getReadableDatabase();
        } catch (Exception ignored) {}

        splashGlowCircleOuter = findViewById(R.id.splashGlowCircleOuter);
        splashGlowCircle = findViewById(R.id.splashGlowCircle);
        splashBurstRing = findViewById(R.id.splashBurstRing);
        splashHeroWrapper = findViewById(R.id.splashHeroWrapper);
        chipDelivery = findViewById(R.id.chipDelivery);
        dotLayout = findViewById(R.id.dotLayout);
        tvSplashFooter = findViewById(R.id.tvSplashFooter);

        dot1 = findViewById(R.id.dot1);
        dot2 = findViewById(R.id.dot2);
        dot3 = findViewById(R.id.dot3);
        dot4 = findViewById(R.id.dot4);

        produceAvocado = findViewById(R.id.produceAvocado);
        produceStrawberry = findViewById(R.id.produceStrawberry);
        produceCarrot = findViewById(R.id.produceCarrot);
        produceBroccoli = findViewById(R.id.produceBroccoli);
        produceOrange = findViewById(R.id.produceOrange);
        produceApple = findViewById(R.id.produceApple);
        produceTomato = findViewById(R.id.produceTomato);
        produceGrapes = findViewById(R.id.produceGrapes);

        produceItems = new View[]{
                produceAvocado, produceStrawberry, produceCarrot, produceBroccoli,
                produceOrange, produceApple, produceTomato, produceGrapes
        };

        // Start magical produce coalescing and logo emergence animation
        runProduceFusionAnimation();
        animateDots();

        // Transition to Home/Login after 2.85 seconds
        splashRunnable = this::checkUserSessionAndNavigate;
        handler.postDelayed(splashRunnable, 2850);
    }

    /**
     * Executes the organic produce orbit, spiral, coalescence,
     * and grand hero FreshCart logo spring reveal.
     */
    private void runProduceFusionAnimation() {
        if (splashHeroWrapper == null) return;

        float density = getResources().getDisplayMetrics().density;
        final float initialRadius = 145f * density; // ~145dp orbit

        // 1. Initial positioning of produce around circle
        final double[] baseAngles = new double[produceItems.length];
        for (int i = 0; i < produceItems.length; i++) {
            baseAngles[i] = (i * 2 * Math.PI) / produceItems.length;
            float startX = (float) (initialRadius * Math.cos(baseAngles[i]));
            float startY = (float) (initialRadius * Math.sin(baseAngles[i]));
            View item = produceItems[i];
            if (item != null) {
                item.setTranslationX(startX);
                item.setTranslationY(startY);
                item.setScaleX(0.0f);
                item.setScaleY(0.0f);
                item.setAlpha(0f);
            }
        }

        // 2. Stage 1: Ambient Glow & Produce Bloom (0 - 450ms)
        ObjectAnimator outerGlowAlpha = ObjectAnimator.ofFloat(splashGlowCircleOuter, "alpha", 0f, 0.7f);
        outerGlowAlpha.setDuration(600);
        outerGlowAlpha.start();

        ObjectAnimator innerGlowAlpha = ObjectAnimator.ofFloat(splashGlowCircle, "alpha", 0f, 0.85f);
        innerGlowAlpha.setDuration(600);
        innerGlowAlpha.start();

        // Produce items pop into orbit
        for (int i = 0; i < produceItems.length; i++) {
            View item = produceItems[i];
            if (item == null) continue;
            ObjectAnimator popAlpha = ObjectAnimator.ofFloat(item, "alpha", 0f, 1f);
            ObjectAnimator popScaleX = ObjectAnimator.ofFloat(item, "scaleX", 0f, 1.05f);
            ObjectAnimator popScaleY = ObjectAnimator.ofFloat(item, "scaleY", 0f, 1.05f);
            popAlpha.setDuration(350);
            popScaleX.setDuration(400);
            popScaleY.setDuration(400);
            popScaleX.setInterpolator(new OvershootInterpolator(1.2f));
            popScaleY.setInterpolator(new OvershootInterpolator(1.2f));
            popScaleX.setStartDelay(i * 35L);
            popScaleY.setStartDelay(i * 35L);
            popAlpha.setStartDelay(i * 35L);
            popAlpha.start();
            popScaleX.start();
            popScaleY.start();
        }

        // 3. Stage 2: Spiral Vortex Convergence towards (0,0) (450ms - 1450ms)
        handler.postDelayed(() -> {
            if (isFinishing() || isDestroyed()) return;

            ValueAnimator vortexAnimator = ValueAnimator.ofFloat(0f, 1f);
            vortexAnimator.setDuration(950);
            vortexAnimator.setInterpolator(new AccelerateInterpolator(1.3f));

            vortexAnimator.addUpdateListener(animation -> {
                float progress = (float) animation.getAnimatedValue();
                // Radius decreases non-linearly to 0
                float currentR = initialRadius * (1f - (float) Math.pow(progress, 1.15));
                // Extra angular rotation as they swirl inward (approx 1.25 full turns)
                double extraSpin = progress * Math.PI * 2.2;

                for (int i = 0; i < produceItems.length; i++) {
                    View item = produceItems[i];
                    if (item == null) continue;
                    double angle = baseAngles[i] + extraSpin;
                    float x = (float) (currentR * Math.cos(angle));
                    float y = (float) (currentR * Math.sin(angle));
                    item.setTranslationX(x);
                    item.setTranslationY(y);
                    item.setRotation(progress * 540f);

                    // Shrink and fade slightly near collision point
                    if (progress > 0.7f) {
                        float fade = (1f - progress) / 0.3f;
                        item.setAlpha(Math.max(0f, fade));
                        item.setScaleX(Math.max(0.1f, fade));
                        item.setScaleY(Math.max(0.1f, fade));
                    }
                }
            });

            vortexAnimator.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    triggerFusionFlashAndLogoReveal();
                }
            });

            vortexAnimator.start();
        }, 450);
    }

    /**
     * Stage 3 & 4: Flash Burst Expansion and FreshCart Brand Hero Pop
     */
    private void triggerFusionFlashAndLogoReveal() {
        if (isFinishing() || isDestroyed()) return;

        // Hide produce items completely
        for (View item : produceItems) {
            if (item != null) item.setVisibility(View.GONE);
        }

        // 1. Radiant Fusion Flash Wave
        if (splashBurstRing != null) {
            splashBurstRing.setAlpha(0.95f);
            splashBurstRing.setScaleX(0.2f);
            splashBurstRing.setScaleY(0.2f);

            ObjectAnimator flashScaleX = ObjectAnimator.ofFloat(splashBurstRing, "scaleX", 0.2f, 2.2f);
            ObjectAnimator flashScaleY = ObjectAnimator.ofFloat(splashBurstRing, "scaleY", 0.2f, 2.2f);
            ObjectAnimator flashAlpha = ObjectAnimator.ofFloat(splashBurstRing, "alpha", 0.95f, 0f);

            flashScaleX.setDuration(600);
            flashScaleY.setDuration(600);
            flashAlpha.setDuration(600);
            flashScaleX.setInterpolator(new DecelerateInterpolator());
            flashScaleY.setInterpolator(new DecelerateInterpolator());

            flashScaleX.start();
            flashScaleY.start();
            flashAlpha.start();
        }

        // 2. FreshCart Hero Logo Overshoot Pop
        splashHeroWrapper.setAlpha(0f);
        splashHeroWrapper.setScaleX(0.25f);
        splashHeroWrapper.setScaleY(0.25f);

        ObjectAnimator heroAlpha = ObjectAnimator.ofFloat(splashHeroWrapper, "alpha", 0f, 1f);
        ObjectAnimator heroScaleX = ObjectAnimator.ofFloat(splashHeroWrapper, "scaleX", 0.25f, 1.0f);
        ObjectAnimator heroScaleY = ObjectAnimator.ofFloat(splashHeroWrapper, "scaleY", 0.25f, 1.0f);

        heroAlpha.setDuration(650);
        heroScaleX.setDuration(700);
        heroScaleY.setDuration(700);
        heroScaleX.setInterpolator(new OvershootInterpolator(1.4f));
        heroScaleY.setInterpolator(new OvershootInterpolator(1.4f));

        // 3. Delivery Badge & Footer Fade-in
        ObjectAnimator chipDelAlpha = ObjectAnimator.ofFloat(chipDelivery, "alpha", 0f, 1f);
        ObjectAnimator chipDelScaleX = ObjectAnimator.ofFloat(chipDelivery, "scaleX", 0.8f, 1.0f);
        ObjectAnimator chipDelScaleY = ObjectAnimator.ofFloat(chipDelivery, "scaleY", 0.8f, 1.0f);
        chipDelAlpha.setDuration(500);
        chipDelScaleX.setDuration(550);
        chipDelScaleY.setDuration(550);
        chipDelScaleX.setInterpolator(new OvershootInterpolator(1.2f));
        chipDelScaleY.setInterpolator(new OvershootInterpolator(1.2f));

        ObjectAnimator dotsAlpha = ObjectAnimator.ofFloat(dotLayout, "alpha", 0f, 1f);
        dotsAlpha.setDuration(450);

        ObjectAnimator footerAlpha = ObjectAnimator.ofFloat(tvSplashFooter, "alpha", 0f, 0.85f);
        footerAlpha.setDuration(500);

        AnimatorSet heroSet = new AnimatorSet();
        heroSet.playTogether(heroAlpha, heroScaleX, heroScaleY);

        AnimatorSet subSet = new AnimatorSet();
        subSet.setStartDelay(200);
        subSet.playTogether(chipDelAlpha, chipDelScaleX, chipDelScaleY, dotsAlpha, footerAlpha);

        heroSet.start();
        subSet.start();

        // 4. Subtle Floating Ambient Sine Wave after assembly
        handler.postDelayed(() -> {
            if (isFinishing() || isDestroyed()) return;
            floatAnimator = ObjectAnimator.ofFloat(splashHeroWrapper, "translationY", 0f, -8f, 0f);
            floatAnimator.setDuration(2200);
            floatAnimator.setInterpolator(new AccelerateDecelerateInterpolator());
            floatAnimator.setRepeatCount(ValueAnimator.INFINITE);
            floatAnimator.start();
        }, 650);
    }

    private void animateDots() {
        final View[] dots = {dot1, dot2, dot3, dot4};
        final int[] index = {0};

        dotRunnable = new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed()) return;

                for (int i = 0; i < dots.length; i++) {
                    if (dots[i] != null) {
                        dots[i].setAlpha(i == index[0] ? 1.0f : 0.3f);
                        dots[i].setScaleX(i == index[0] ? 1.25f : 1.0f);
                        dots[i].setScaleY(i == index[0] ? 1.25f : 1.0f);
                    }
                }
                index[0] = (index[0] + 1) % dots.length;
                handler.postDelayed(this, 280);
            }
        };
        handler.post(dotRunnable);
    }

    private void checkUserSessionAndNavigate() {
        if (isFinishing() || isDestroyed()) return;

        com.example.freshcart.utils.SessionManager session = new com.example.freshcart.utils.SessionManager(this);
        if (!session.isLoggedIn()) {
            Intent targetIntent = new Intent(this, LoginActivity.class);
            startActivity(targetIntent);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
            return;
        }

        android.content.SharedPreferences prefs = getSharedPreferences("freshcart_prefs", MODE_PRIVATE);
        boolean isBioEnabled = prefs.getBoolean("biometric_enabled", false);
        androidx.biometric.BiometricManager bioManager = androidx.biometric.BiometricManager.from(this);
        int canAuth = bioManager.canAuthenticate(
                androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG |
                androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK |
                androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
        );

        if (isBioEnabled && (canAuth == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS)) {
            promptBiometricUnlock(session);
        } else {
            navigateToHome(session);
        }
    }

    private void promptBiometricUnlock(com.example.freshcart.utils.SessionManager session) {
        java.util.concurrent.Executor executor = androidx.core.content.ContextCompat.getMainExecutor(this);
        androidx.biometric.BiometricPrompt biometricPrompt = new androidx.biometric.BiometricPrompt(
                this,
                executor,
                new androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                    @Override
                    public void onAuthenticationError(int errorCode, @androidx.annotation.NonNull CharSequence errString) {
                        super.onAuthenticationError(errorCode, errString);
                        if (errorCode == androidx.biometric.BiometricPrompt.ERROR_USER_CANCELED ||
                            errorCode == androidx.biometric.BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                            errorCode == androidx.biometric.BiometricPrompt.ERROR_CANCELED) {
                            Intent targetIntent = new Intent(SplashActivity.this, LoginActivity.class);
                            startActivity(targetIntent);
                            finish();
                        } else {
                            navigateToHome(session);
                        }
                    }

                    @Override
                    public void onAuthenticationSucceeded(@androidx.annotation.NonNull androidx.biometric.BiometricPrompt.AuthenticationResult result) {
                        super.onAuthenticationSucceeded(result);
                        navigateToHome(session);
                    }

                    @Override
                    public void onAuthenticationFailed() {
                        super.onAuthenticationFailed();
                    }
                }
        );

        androidx.biometric.BiometricPrompt.PromptInfo promptInfo = new androidx.biometric.BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock FreshCart")
                .setSubtitle("Authenticate to access your account")
                .setAllowedAuthenticators(
                        androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG |
                        androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
                )
                .build();

        biometricPrompt.authenticate(promptInfo);
    }

    private void navigateToHome(com.example.freshcart.utils.SessionManager session) {
        if (isFinishing() || isDestroyed()) return;
        Intent targetIntent = new Intent(this, HomeActivity.class);
        String role = session.getUserRole();
        if ("VENDOR".equalsIgnoreCase(role)) {
            targetIntent.putExtra("open_tab", 10);
        } else if ("DELIVERY".equalsIgnoreCase(role) || "DRIVER".equalsIgnoreCase(role)) {
            targetIntent.putExtra("open_tab", 20);
        } else {
            targetIntent.putExtra("open_tab", 0);
        }
        startActivity(targetIntent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (handler != null) {
            if (dotRunnable != null) handler.removeCallbacks(dotRunnable);
            if (splashRunnable != null) handler.removeCallbacks(splashRunnable);
        }
        if (floatAnimator != null) floatAnimator.cancel();
        if (glowPulseOuter != null) glowPulseOuter.cancel();
    }
}