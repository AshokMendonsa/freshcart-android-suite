package com.example.freshcart.utils

import android.app.Activity
import android.content.Intent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.freshcart.R
import com.example.freshcart.activities.HomeActivity

/**
 * Universal Bottom Navigation Manager with Theme-Aware Concept 2 Styling.
 */
class UniversalBottomNavManager(
    private val activity: Activity,
    private val sessionManager: SessionManager,
    private val listener: OnTabSwitchedListener? = null
) {
    private val colorActive get() = ContextCompat.getColor(activity, R.color.nav_selected)
    private val colorInactive get() = ContextCompat.getColor(activity, R.color.nav_unselected)

    fun setupBottomNav() {
        val userRole = sessionManager.getUserRole()

        // Configure the Role-Extra button based on role
        val btnRoleExtra  = activity.findViewById<LinearLayout>(R.id.homeNavBtnRoleExtra)
        val iconRoleExtra = activity.findViewById<ImageView>(R.id.homeNavIconRoleExtra)
        val textRoleExtra = activity.findViewById<TextView>(R.id.homeNavTextRoleExtra)

        when (userRole?.uppercase()) {
            "VENDOR" -> {
                btnRoleExtra?.visibility = View.VISIBLE
                iconRoleExtra?.setImageResource(R.drawable.ic_store)
                textRoleExtra?.text = "Store"
                btnRoleExtra?.setOnClickListener { navigateToTab(10) }
            }
            "DELIVERY", "DRIVER" -> {
                btnRoleExtra?.visibility = View.VISIBLE
                iconRoleExtra?.setImageResource(R.drawable.ic_orders)
                textRoleExtra?.text = "Deliveries"
                btnRoleExtra?.setOnClickListener { navigateToTab(20) }
            }
            else -> {
                btnRoleExtra?.visibility = View.GONE
            }
        }

        // Common buttons for all roles
        activity.findViewById<View>(R.id.homeNavBtnHome)?.setOnClickListener { navigateToTab(0) }
        activity.findViewById<View>(R.id.homeNavBtnCategories)?.setOnClickListener { navigateToTab(1) }
        activity.findViewById<View>(R.id.homeNavBtnCart)?.setOnClickListener { navigateToTab(2) }
        activity.findViewById<View>(R.id.homeNavBtnProfile)?.setOnClickListener { navigateToTab(4) }
    }

    private fun navigateToTab(tabIndex: Int) {
        if (listener != null) {
            listener.onTabSwitched(tabIndex)
        } else {
            val intent = Intent(activity, HomeActivity::class.java).apply {
                putExtra("open_tab", tabIndex)
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            activity.startActivity(intent)
            activity.finish()
        }
    }

    fun updateActiveTab(tabIndex: Int, role: String? = sessionManager.getUserRole()) {
        val iconHome        = activity.findViewById<ImageView>(R.id.homeNavIconHome)
        val textHome        = activity.findViewById<TextView>(R.id.homeNavTextHome)
        val iconCategories  = activity.findViewById<ImageView>(R.id.homeNavIconCategories)
        val textCategories  = activity.findViewById<TextView>(R.id.homeNavTextCategories)
        val iconCart        = activity.findViewById<ImageView>(R.id.homeNavIconCart)
        val textCart        = activity.findViewById<TextView>(R.id.homeNavTextCart)
        val iconRoleExtra   = activity.findViewById<ImageView>(R.id.homeNavIconRoleExtra)
        val textRoleExtra   = activity.findViewById<TextView>(R.id.homeNavTextRoleExtra)
        val iconProfile     = activity.findViewById<ImageView>(R.id.homeNavIconProfile)
        val textProfile     = activity.findViewById<TextView>(R.id.homeNavTextProfile)

        val active = colorActive
        val inactive = colorInactive

        // Reset all to inactive
        iconHome?.setColorFilter(inactive);        textHome?.setTextColor(inactive)
        iconCategories?.setColorFilter(inactive);  textCategories?.setTextColor(inactive)
        iconCart?.setColorFilter(inactive);        textCart?.setTextColor(inactive)
        iconRoleExtra?.setColorFilter(inactive);   textRoleExtra?.setTextColor(inactive)
        iconProfile?.setColorFilter(inactive);     textProfile?.setTextColor(inactive)

        // Activate the selected tab
        when (tabIndex) {
            0 -> { iconHome?.setColorFilter(active);       textHome?.setTextColor(active) }
            1 -> { iconCategories?.setColorFilter(active); textCategories?.setTextColor(active) }
            2 -> { iconCart?.setColorFilter(active);       textCart?.setTextColor(active) }
            3, 10, 11, 12, 20, 21 -> { iconRoleExtra?.setColorFilter(active); textRoleExtra?.setTextColor(active) }
            4, 13, 22 -> { iconProfile?.setColorFilter(active);    textProfile?.setTextColor(active) }
        }
    }
}

interface OnTabSwitchedListener {
    fun onTabSwitched(tabIndex: Int)
}
