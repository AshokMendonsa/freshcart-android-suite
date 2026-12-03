package com.example.freshcart.ui.profile

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.SwitchCompat
import com.example.freshcart.R
import com.example.freshcart.activities.LoginActivity
import com.example.freshcart.activities.RatingsActivity
import com.example.freshcart.activities.SignupActivity
import com.example.freshcart.firebase.FirebaseManager
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.firebase.UserRepository
import com.example.freshcart.ui.customer.CustomerProfileActivity
import com.example.freshcart.ui.customer.WalletActivity
import com.example.freshcart.ui.customer.WishlistActivity
import com.example.freshcart.ui.customer.PaymentHistoryActivity
import com.example.freshcart.ui.customer.KotlinHelpSupportActivity
import com.example.freshcart.ui.home.HomeUIManager
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth

interface TabSwitchCallback {
    fun onSwitch(tabIndex: Int)
}

class ProfileTabManager(private val container: View, private val activity: Activity) {

    fun setupIfNeeded(switchTabCallback: TabSwitchCallback) {
        val session = SessionManager(activity)
        val currentUser = FirebaseAuth.getInstance().currentUser
        
        var name = session.userName ?: ""
        var email = session.userEmail ?: ""
        val role = session.userRole ?: "CUSTOMER"

        if (email.isEmpty() && currentUser != null) {
            email = currentUser.email ?: ""
        }
        if ((name.isEmpty() || name == "User" || name.startsWith("GUEST_")) && currentUser != null) {
            name = currentUser.displayName ?: session.userName ?: "FreshCart Shopper"
        }

        val btnProfileSignIn = container.findViewById<View>(R.id.btnProfileSignIn)
        if (btnProfileSignIn != null) {
            val isLoggedIn = FirebaseManager.getInstance().isLoggedIn
            btnProfileSignIn.visibility = if (isLoggedIn) View.GONE else View.VISIBLE
            val signInText = container.findViewById<TextView>(R.id.btnProfileSignInText)
            signInText?.text = "Log In / Sign Up"
            btnProfileSignIn.setOnClickListener {
                activity.startActivity(Intent(activity, LoginActivity::class.java))
            }
        }

        val txtHeaderTitle = container.findViewById<TextView>(R.id.txtHeaderTitle)
        val txtTabHeaderName = container.findViewById<TextView>(R.id.txtTabHeaderName)
        val txtTabHeaderEmail = container.findViewById<TextView>(R.id.txtTabHeaderEmail)
        val badgeElite = container.findViewById<View>(R.id.layoutStatRole)
        val layoutEliteBadge = container.findViewById<View>(R.id.layoutEliteBadge)
        val tvVipPassStatusBadge = container.findViewById<TextView>(R.id.tvVipPassStatusBadge)
        val llProfileHeader = container.findViewById<View>(R.id.llProfileHeader)
        val txtStatRole = container.findViewById<TextView>(R.id.txtStatRole)
        val ivStatRoleIcon = container.findViewById<ImageView>(R.id.ivStatRoleIcon)
        val imgTabAvatar = container.findViewById<ImageView>(R.id.imgTabAvatar)
        val tvLogoutText = container.findViewById<TextView>(R.id.txtStatRoleSub) // Just a dummy view to prevent compile errors


        // Buttons
        val btnEditAvatar = container.findViewById<View>(R.id.btnEditAvatar)
        val btnActionEditProfile = container.findViewById<View>(R.id.btnActionEditProfile)
        val btnActionWishlist = container.findViewById<View>(R.id.btnActionWishlist)
        val btnActionWallet = container.findViewById<View>(R.id.btnActionWallet)
        val btnActionVipSubscription = container.findViewById<View>(R.id.btnActionSettings)
        val btnActionMyReviews = container.findViewById<View>(R.id.btnActionMyReviews)
        val btnActionPaymentHistory = container.findViewById<View>(R.id.btnActionPaymentHistory)
        val btnActionHelpSupport = container.findViewById<View>(R.id.btnActionHelpSupport)
        val btnActionAboutApp = container.findViewById<View>(R.id.btnActionAboutApp)
        val btnActionLogoutCard = container.findViewById<View>(R.id.btnActionLogout)
        val btnActionLogout = container.findViewById<View>(R.id.btnActionLogout)
        val btnActionOrders = container.findViewById<View>(R.id.btnActionOrders)

        val btnActionAdminHub = container.findViewById<View>(R.id.btnActionAdminHub)

        val authOnlyViews = listOf(
            btnActionEditProfile, btnActionWishlist, btnActionWallet, btnActionOrders,
            btnActionVipSubscription, btnActionPaymentHistory, btnActionHelpSupport,
            btnActionMyReviews
        )
        val isLoggedIn = FirebaseManager.getInstance().isLoggedIn
        authOnlyViews.forEach { it?.setAuthVisibility(isLoggedIn) }

        txtTabHeaderName?.text = name
        txtTabHeaderEmail?.text = email

        val lowerRole = role.lowercase()
        val isAdmin = lowerRole == "admin" || lowerRole == "superadmin"

        btnActionAdminHub?.visibility = if (isAdmin) View.VISIBLE else View.GONE

        // Add animations to interactive elements
        val interactiveElements = listOf(
            btnActionAdminHub,
            btnActionEditProfile, btnActionWishlist, btnActionWallet, btnActionVipSubscription,
            btnActionOrders, btnActionMyReviews, btnActionPaymentHistory,
            btnActionHelpSupport, btnActionAboutApp, btnActionLogoutCard
        )
        
        interactiveElements.forEach { view ->
            view?.let { applyClickAnimation(it) }
        }

        var uid = session.firebaseUid ?: ""
        if (uid.isEmpty() && currentUser != null) {
            uid = currentUser.uid
        }

        if (currentUser == null) {
            txtTabHeaderName?.text = "Guest"
            txtTabHeaderEmail?.text = "Welcome to FreshCart"
            tvLogoutText?.text = "Sign In"
            tvLogoutText?.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_profile, 0, 0, 0)
            btnActionLogoutCard?.setBackgroundColor(android.graphics.Color.parseColor("#E0F2FE"))
            tvLogoutText?.setTextColor(android.graphics.Color.parseColor("#0284C7"))
            btnEditAvatar?.visibility = View.GONE
            tvVipPassStatusBadge?.visibility = View.GONE
            btnActionLogout?.visibility = View.GONE
        } else {
            tvLogoutText?.text = "Log Out"
            btnActionLogout?.setOnClickListener { logoutUser() }
            
            // Initial check from session
            if (session.isElite) {
                tvVipPassStatusBadge?.visibility = View.VISIBLE
                tvVipPassStatusBadge?.text = "ACTIVE"
            } else {
                tvVipPassStatusBadge?.visibility = View.GONE
            }

            val cachedAvatar = session.userAvatar
            if (imgTabAvatar != null && !cachedAvatar.isNullOrEmpty()) {
                UserRepository.loadProfileImage(activity, cachedAvatar, imgTabAvatar)
            }
        }

        if (uid.isNotEmpty()) {
            UserRepository.getUserDocument(uid, { user ->
                if (user != null) {
                    val fName = user.name ?: ""
                    val fEmail = user.email ?: ""
                    val fRole = user.role ?: "CUSTOMER"
                    val isElite = user.isEliteSubscription

                    if (fName.isNotEmpty()) txtTabHeaderName?.text = fName
                    if (fEmail.isNotEmpty()) txtTabHeaderEmail?.text = fEmail
                    
                    // Role Logic
                    val uRole = fRole.lowercase()
                    if (uRole == "admin" || uRole == "superadmin") {
                        badgeElite?.visibility = View.VISIBLE
                        txtStatRole?.text = "Admin"
                        ivStatRoleIcon?.setImageResource(R.drawable.ic_admin_shield)
                        txtStatRole?.setTextColor(android.graphics.Color.parseColor("#EAB308"))
                        ivStatRoleIcon?.setColorFilter(android.graphics.Color.parseColor("#EAB308"))
                    } else if (uRole == "vendor") {
                        badgeElite?.visibility = View.VISIBLE
                        txtStatRole?.text = "Vendor"
                        ivStatRoleIcon?.setImageResource(R.drawable.ic_store)
                        txtStatRole?.setTextColor(android.graphics.Color.parseColor("#10B981"))
                        ivStatRoleIcon?.setColorFilter(android.graphics.Color.parseColor("#10B981"))
                    } else if (uRole == "delivery") {
                        badgeElite?.visibility = View.VISIBLE
                        txtStatRole?.text = "Delivery"
                        ivStatRoleIcon?.setImageResource(R.drawable.ic_box)
                        txtStatRole?.setTextColor(android.graphics.Color.parseColor("#8B5CF6"))
                        ivStatRoleIcon?.setColorFilter(android.graphics.Color.parseColor("#8B5CF6"))
                    } else {
                        badgeElite?.visibility = View.GONE
                    }

                    // Elite Badge Logic
                    val expiry = user.subscriptionExpiry
                    val activeElite = isElite && (expiry == 0L || expiry > System.currentTimeMillis())
                    if (activeElite) {
                        layoutEliteBadge?.visibility = View.VISIBLE
                        tvVipPassStatusBadge?.visibility = View.VISIBLE
                        tvVipPassStatusBadge?.text = "ACTIVE"
                        session.setElite(true)
                        llProfileHeader?.setBackgroundResource(R.drawable.bg_gold_gradient_header)
                        imgTabAvatar?.setBackgroundResource(R.drawable.bg_circle_gold_vip)
                    } else {
                        layoutEliteBadge?.visibility = View.GONE
                        tvVipPassStatusBadge?.visibility = View.GONE
                        session.setElite(false)
                        llProfileHeader?.setBackgroundResource(R.drawable.bg_green_gradient_header)
                        imgTabAvatar?.setBackgroundResource(R.drawable.bg_circle_white)
                    }

                    if (imgTabAvatar != null && !user.profileImageUrl.isNullOrEmpty()) {
                        UserRepository.loadProfileImage(activity, user.profileImageUrl, imgTabAvatar)
                        session.setUserAvatar(user.profileImageUrl)
                    }

                    btnActionAdminHub?.visibility = if (uRole == "admin" || uRole == "superadmin") View.VISIBLE else View.GONE
                    
                    session.updateUserProfile(fName, user.phone, fEmail, user.address)
                    session.updateUserRole(fRole)
                }
            }, null)
        }

        // Set Click Listeners for Role Hubs
        btnActionAdminHub?.setOnClickListener {
            try {
                val launchIntent = activity.packageManager.getLaunchIntentForPackage("com.freshcart.admin")
                if (launchIntent != null) {
                    activity.startActivity(launchIntent)
                } else {
                    androidx.appcompat.app.AlertDialog.Builder(activity)
                        .setTitle("Support & Admin App")
                        .setMessage("The FreshCart Support & Admin App is configured for administrative management. Please install or open FreshCart Support App on this device.")
                        .setPositiveButton("OK", null)
                        .show()
                }
            } catch (e: Exception) {
                Toast.makeText(activity, "Opening Admin Console...", Toast.LENGTH_SHORT).show()
            }
        }
        val openProfileEditor = {
            if (currentUser == null) {
                activity.startActivity(Intent(activity, LoginActivity::class.java))
            } else {
                activity.startActivity(Intent(activity, CustomerProfileActivity::class.java))
            }
        }
        btnEditAvatar?.setOnClickListener { openProfileEditor() }
        imgTabAvatar?.setOnClickListener { openProfileEditor() }

        btnActionEditProfile?.setOnClickListener {
            openProfileEditor()
        }
        btnActionWishlist?.setOnClickListener {
            activity.startActivity(Intent(activity, WishlistActivity::class.java))
        }
        btnActionWallet?.setOnClickListener {
            activity.startActivity(Intent(activity, WalletActivity::class.java))
        }
        btnActionMyReviews?.setOnClickListener {
            activity.startActivity(Intent(activity, MyReviewsActivity::class.java))
        }
        btnActionVipSubscription?.setOnClickListener {
            activity.startActivity(Intent(activity, KotlinVipSubscriptionActivity::class.java))
        }
        
        btnActionOrders?.setOnClickListener {
            activity.startActivity(Intent(activity, com.example.freshcart.ui.order.KotlinOrderHistoryActivity::class.java))
        }
        btnActionPaymentHistory?.setOnClickListener {
            activity.startActivity(android.content.Intent(activity, PaymentHistoryActivity::class.java))
        }
        btnActionHelpSupport?.setOnClickListener {
            activity.startActivity(android.content.Intent(activity, KotlinHelpSupportActivity::class.java))
        }
        btnActionAboutApp?.setOnClickListener {
            activity.startActivity(Intent(activity, AboutAppActivity::class.java))
        }

        val switchBiometrics = container.findViewById<androidx.appcompat.widget.SwitchCompat>(R.id.switchBiometrics)
        if (switchBiometrics != null) {
            val prefs = activity.getSharedPreferences("freshcart_prefs", android.content.Context.MODE_PRIVATE)
            val isBioEnabled = prefs.getBoolean("biometric_enabled", false)
            switchBiometrics.isChecked = isBioEnabled

            switchBiometrics.setOnCheckedChangeListener { _, isChecked ->
                if (isChecked) {
                    val biometricManager = androidx.biometric.BiometricManager.from(activity)
                    val canAuth = biometricManager.canAuthenticate(
                        androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
                    )
                    if (canAuth == androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS) {
                        prefs.edit().putBoolean("biometric_enabled", true).apply()
                        Toast.makeText(activity, "Biometric login enabled", Toast.LENGTH_SHORT).show()
                    } else {
                        switchBiometrics.isChecked = false
                        prefs.edit().putBoolean("biometric_enabled", false).apply()
                        Toast.makeText(activity, "Biometrics not available or not configured on device", Toast.LENGTH_LONG).show()
                    }
                } else {
                    prefs.edit().putBoolean("biometric_enabled", false).apply()
                    Toast.makeText(activity, "Biometric login disabled", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun applyClickAnimation(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    v.animate()
                        .scaleX(0.92f)
                        .scaleY(0.92f)
                        .setDuration(150)
                        .setInterpolator(android.view.animation.OvershootInterpolator())
                        .start()
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(150)
                        .setInterpolator(android.view.animation.OvershootInterpolator())
                        .start()
                }
            }
            false
        }
    }

    private fun logoutUser() {
        com.example.freshcart.utils.FreshCartNotificationManager.clearUserSession(activity)
        try {
            val stopIntent = Intent(activity, com.example.freshcart.services.NotificationListenerService::class.java).apply {
                putExtra("stop_service", true)
            }
            activity.stopService(stopIntent)
        } catch (e: Exception) {}
        com.example.freshcart.firebase.FirebaseManager.getInstance().logoutUser()
        SessionManager(activity).logoutUser()
        val intent = Intent(activity, LoginActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        activity.startActivity(intent)
        activity.finish()
    }
}

private fun View.setAuthVisibility(isVisible: Boolean) {
    this.visibility = if (isVisible) android.view.View.VISIBLE else android.view.View.GONE
    val parentGroup = this.parent as? android.view.ViewGroup
    if (parentGroup != null) {
        val index = parentGroup.indexOfChild(this)
        if (index != -1 && index + 1 < parentGroup.childCount) {
            val nextView = parentGroup.getChildAt(index + 1)
            if (nextView !is android.widget.LinearLayout && nextView.layoutParams.height <= 5) {
                nextView.visibility = if (isVisible) android.view.View.VISIBLE else android.view.View.GONE
            }
        }
    }
}
