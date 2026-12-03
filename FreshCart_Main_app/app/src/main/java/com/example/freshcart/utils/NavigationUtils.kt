package com.example.freshcart.utils

import android.app.Activity
import android.content.Intent
import android.view.View
import com.example.freshcart.activities.HomeActivity

object NavigationUtils {

    @JvmStatic
    fun openCartTab(activity: Activity) {
        val intent = Intent(activity, HomeActivity::class.java).apply {
            putExtra("open_tab", 2)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        activity.startActivity(intent)
        activity.overridePendingTransition(android.R.anim.slide_in_left, android.R.anim.slide_out_right)
    }

    @JvmStatic
    fun bindHeaderCartButton(activity: Activity, cartButton: View?) {
        cartButton?.setOnClickListener {
            openCartTab(activity)
        }
    }
}
