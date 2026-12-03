package com.freshcart.admin.ui.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import androidx.appcompat.widget.Toolbar;
import com.freshcart.admin.R;

public class ThemeUtils {

    public static String getAccentColorHex(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("freshcart_prefs", Context.MODE_PRIVATE);
        return prefs.getString("theme_accent_color", "#10B981"); // Default Emerald Green
    }

    public static int getAccentColor(Context context) {
        return Color.parseColor(getAccentColorHex(context));
    }

    public static void applyTheme(Activity activity) {
        if (activity == null) return;
        int color = getAccentColor(activity);

        // 1. Dynamic Status Bar Color Setup
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            activity.getWindow().setStatusBarColor(color);
            
            // Adjust status bar text light/dark status dynamically
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                View decor = activity.getWindow().getDecorView();
                boolean isLight = isColorLight(color);
                if (isLight) {
                    decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
                } else {
                    decor.setSystemUiVisibility(0);
                }
            }
        }

        // 2. Tint Toolbars
        View toolbarView = activity.findViewById(R.id.toolbar);
        if (toolbarView instanceof Toolbar) {
            Toolbar tb = (Toolbar) toolbarView;
            tb.setBackgroundColor(color);
            tb.setTitleTextColor(Color.WHITE);
            tb.setSubtitleTextColor(Color.parseColor("#F1F5F9"));
        }


        // 3. Tint Buttons recursively
        ViewGroup viewGroup = (ViewGroup) activity.getWindow().getDecorView().findViewById(android.R.id.content);
        if (viewGroup != null) {
            tintButtons(viewGroup, color);
        }
    }

    public static void applyThemeToView(View view, Context context) {
        if (view instanceof ViewGroup) {
            tintButtons((ViewGroup) view, getAccentColor(context));
        }
    }

    private static void tintButtons(ViewGroup viewGroup, int color) {
        for (int i = 0; i < viewGroup.getChildCount(); i++) {
            View child = viewGroup.getChildAt(i);
            
            // Check for specific views first to avoid generic ViewGroup match overshadowing them if they extend ViewGroup (like ChipGroup or CardView)
            if (child instanceof com.google.android.material.chip.Chip) {
                com.google.android.material.chip.Chip chip = (com.google.android.material.chip.Chip) child;
                int[][] states = new int[][] {
                    new int[] { android.R.attr.state_checked},
                    new int[] {-android.R.attr.state_checked}
                };
                int[] bgColors = new int[] { color, Color.parseColor("#E5E7EB") };
                chip.setChipBackgroundColor(new ColorStateList(states, bgColors));
                
                int[] textColors = new int[] { Color.WHITE, Color.parseColor("#4B5563") };
                chip.setTextColor(new ColorStateList(states, textColors));
            } else if (child instanceof androidx.cardview.widget.CardView) {
                androidx.cardview.widget.CardView card = (androidx.cardview.widget.CardView) child;
                int defaultCardColor = card.getCardBackgroundColor().getDefaultColor();
                if (defaultCardColor == Color.parseColor("#10B981") || defaultCardColor == Color.parseColor("#059669")) {
                    card.setCardBackgroundColor(color);
                }
                tintButtons(card, color); // Recursively check children
            } else if (child instanceof ViewGroup) {
                tintButtons((ViewGroup) child, color);
            }
            
            // Text Color & Background Tints
            if (child instanceof Button && !(child instanceof com.google.android.material.chip.Chip)) {
                Button button = (Button) child;
                int textColor = button.getCurrentTextColor();
                if (textColor == Color.RED || textColor == Color.parseColor("#EF4444") || textColor == Color.parseColor("#3B82F6")) {
                    // Skip tinting destructive/fixed-color outlined buttons
                } else {
                    android.graphics.drawable.Drawable bg = button.getBackground();
                    boolean isTransparent = false;
                    if (bg instanceof android.graphics.drawable.ColorDrawable) {
                        isTransparent = ((android.graphics.drawable.ColorDrawable) bg).getColor() == Color.TRANSPARENT;
                    }
                    if (isTransparent || bg == null) {
                        button.setTextColor(color);
                    } else {
                        boolean shouldTint = true;
                        if (button.getBackgroundTintList() != null) {
                            int defaultColor = button.getBackgroundTintList().getDefaultColor();
                            if (defaultColor == Color.RED || 
                                defaultColor == Color.parseColor("#EF4444") || 
                                defaultColor == Color.parseColor("#3B82F6")) {
                                shouldTint = false;
                            }
                        }
                        if (shouldTint) {
                            button.setBackgroundTintList(ColorStateList.valueOf(color));
                        }
                    }
                }
            } else if (child instanceof android.widget.TextView && !(child instanceof Button)) {
                android.widget.TextView tv = (android.widget.TextView) child;
                int currentTextColor = tv.getCurrentTextColor();
                if (currentTextColor == Color.parseColor("#10B981") || currentTextColor == Color.parseColor("#059669")) {
                    tv.setTextColor(color);
                }
            } else if (child instanceof com.google.android.material.floatingactionbutton.FloatingActionButton) {
                ((com.google.android.material.floatingactionbutton.FloatingActionButton) child).setBackgroundTintList(ColorStateList.valueOf(color));
            } else if (child instanceof android.widget.ImageView) {
                // If it's an ImageView tinted with primary green, update its tint
                android.widget.ImageView iv = (android.widget.ImageView) child;
                ColorStateList tintList = null;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    tintList = iv.getImageTintList();
                }
                if (tintList != null && (tintList.getDefaultColor() == Color.parseColor("#10B981") || tintList.getDefaultColor() == Color.parseColor("#059669"))) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        iv.setImageTintList(ColorStateList.valueOf(color));
                    }
                }
            }
        }
    }

    private static boolean isColorLight(int color) {
        double darkness = 1 - (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255;
        return darkness < 0.5;
    }
}
