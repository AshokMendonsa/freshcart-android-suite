package com.example.freshcart.ui.home

import android.content.Context
import android.view.View
import android.widget.TextView
import com.example.freshcart.R
import com.example.freshcart.utils.SessionManager
import com.google.firebase.firestore.ListenerRegistration

/**
 * HomeHeaderManager - Kotlin class to drive the modern header UI.
 *
 * Responsibilities:
 *  - Show user's first-name initial in the avatar circle
 *  - Update username label
 *  - Update greeting text (cycling, no emoji)
 *  - Update delivery location from SharedPreferences
 *  - Apply circular clipping to icon containers
 *  - Manage persistent real-time notification badge listener cleanly
 */
class HomeHeaderManager(private val root: View) {

    private val ctx: Context get() = root.context
    private var notifListener: ListenerRegistration? = null
    private var lastBoundUid: String = ""

    fun bindAll() {
        bindUserAvatar()
        bindGreeting()
        bindDeliveryLocation()
        bindEliteStatus()
        bindNotificationButton()
        makeCircular()
    }

    // Notification Button & Dynamic Badge

    fun bindNotificationButton() {
        val btnNotif = root.findViewById<View>(R.id.btnHeaderNotification)
        val tvBadge = root.findViewById<TextView>(R.id.tvNotificationBadge)
        btnNotif?.apply {
            visibility = View.VISIBLE
            setOnClickListener {
                ctx.startActivity(android.content.Intent(ctx, com.example.freshcart.ui.notifications.KotlinNotificationsActivity::class.java))
            }
        }

        val currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser
        val session = SessionManager(ctx)
        val uid = currentUser?.uid ?: session.getFirebaseUid()
        if (uid.isNullOrEmpty()) {
            tvBadge?.visibility = View.GONE
            notifListener?.remove()
            notifListener = null
            lastBoundUid = ""
            return
        }

        if (notifListener != null && lastBoundUid == uid) {
            // Already actively listening to this UID
            return
        }

        notifListener?.remove()
        lastBoundUid = uid

        notifListener = com.google.firebase.firestore.FirebaseFirestore.getInstance()
            .collection("notifications")
            .whereEqualTo("userId", uid)
            .whereEqualTo("read", false)
            .addSnapshotListener { snapshot, _ ->
                val firestoreUnread = snapshot?.size() ?: 0
                com.google.firebase.database.FirebaseDatabase.getInstance()
                    .getReference("notifications").child(uid)
                    .addListenerForSingleValueEvent(object : com.google.firebase.database.ValueEventListener {
                        override fun onDataChange(rtdbSnap: com.google.firebase.database.DataSnapshot) {
                            var rtdbUnread = 0
                            for (child in rtdbSnap.children) {
                                val read = child.child("read").getValue(Boolean::class.java)
                                if (read == null || !read) rtdbUnread++
                            }
                            val total = firestoreUnread + rtdbUnread
                            if (total > 0) {
                                tvBadge?.visibility = View.VISIBLE
                                tvBadge?.text = if (total > 9) "9+" else total.toString()
                            } else {
                                tvBadge?.visibility = View.GONE
                            }
                        }
                        override fun onCancelled(error: com.google.firebase.database.DatabaseError) {
                            if (firestoreUnread > 0) {
                                tvBadge?.visibility = View.VISIBLE
                                tvBadge?.text = if (firestoreUnread > 9) "9+" else firestoreUnread.toString()
                            } else {
                                tvBadge?.visibility = View.GONE
                            }
                        }
                    })
            }
    }

    // Elite Pass Button Visibility

    fun bindEliteStatus() {
        val session = SessionManager(ctx)
        val isElite = session.isElite
        val resId = root.resources.getIdentifier("llLoyaltyPointsPill", "id", ctx.packageName)
        if (resId != 0) {
            val pill = root.findViewById<View>(resId)
            pill?.apply {
                visibility = if (isElite) View.GONE else View.VISIBLE
                setOnClickListener {
                    ctx.startActivity(android.content.Intent(ctx, com.example.freshcart.ui.profile.KotlinVipSubscriptionActivity::class.java))
                }
            }
        }
    }

    // User avatar initial + username

    private fun bindUserAvatar() {
        val session = SessionManager(ctx)
        val name = session.userName?.trim() ?: ""
        val isLoggedIn = com.example.freshcart.firebase.FirebaseManager.getInstance().isLoggedIn

        val tvTopUserName = root.findViewById<TextView>(R.id.tvTopUserName)
        tvTopUserName?.apply {
            text = if (isLoggedIn && name.isNotEmpty()) name else "Guest"
        }

        // Sign In button
        root.findViewById<View>(R.id.btnHeaderSignIn)?.apply {
            visibility = if (isLoggedIn) View.GONE else View.VISIBLE
            setOnClickListener {
                ctx.startActivity(android.content.Intent(ctx, com.example.freshcart.activities.LoginActivity::class.java))
            }
        }
    }

    // Greeting cycle (time appropriate)

    private fun bindGreeting() {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val greeting = when {
            hour in 4..11 -> "Good morning,"
            hour in 12..16 -> "Good afternoon,"
            hour in 17..21 -> "Good evening,"
            else -> "Welcome back,"
        }
        root.findViewById<TextView>(R.id.tvGreetingDynamic)?.text = greeting
    }

    // Delivery location from prefs

    private fun bindDeliveryLocation() {
        val prefs = ctx.getSharedPreferences("freshcart_prefs", Context.MODE_PRIVATE)
        val city = prefs.getString("delivery_city", "Mangalore") ?: "Mangalore"
        root.findViewById<TextView>(R.id.tvDeliveryLocation)?.text = "Home \u00b7 $city"
    }

    // Make icon buttons perfectly circular

    private fun makeCircular() {
        listOf(R.id.btnHeaderNotification, R.id.btnHeaderCart).forEach { id ->
            root.findViewById<View>(id)?.apply {
                post {
                    clipToOutline = true
                    outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
                }
            }
        }
    }

    // Update delivery city (called from HomeActivity location picker)

    fun updateCity(city: String) {
        root.findViewById<TextView>(R.id.tvDeliveryLocation)?.text = "Home \u00b7 $city"
        ctx.getSharedPreferences("freshcart_prefs", Context.MODE_PRIVATE)
            .edit().putString("delivery_city", city).apply()
    }

    fun destroy() {
        notifListener?.remove()
        notifListener = null
        lastBoundUid = ""
    }
}
