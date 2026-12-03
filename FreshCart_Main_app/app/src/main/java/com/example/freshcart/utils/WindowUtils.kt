package com.example.freshcart.utils

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.WindowInsetsController

/**
 * WindowUtils - Modern status/navigation bar appearance helpers.
 *
 * Replaces deprecated [View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR] with the
 * correct modern API for each Android version:
 *   - API 30+ (Android 11+): WindowInsetsController
 *   - API 23–29 (Android 6–10): systemUiVisibility flags (still functional)
 *   - Below API 23: no-op (status bar is always dark on old devices)
 */
object WindowUtils {

    /**
     * Sets the status bar icons/text to light mode (dark icons on light background).
     * Call this after [Activity.setContentView].
     */
    @JvmStatic
    fun setLightStatusBar(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.window.insetsController?.setSystemBarsAppearance(
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            @Suppress("DEPRECATION")
            activity.window.decorView.systemUiVisibility =
                activity.window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
    }

    /**
     * Sets the status bar icons/text to dark mode (light icons on dark background).
     */
    @JvmStatic
    fun setDarkStatusBar(activity: Activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            activity.window.insetsController?.setSystemBarsAppearance(
                0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            @Suppress("DEPRECATION")
            activity.window.decorView.systemUiVisibility =
                activity.window.decorView.systemUiVisibility and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
        }
    }
}
