package com.example.freshcart.ui.notifications

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.example.freshcart.R
import com.example.freshcart.activities.CatalogActivity
import com.example.freshcart.models.AppNotification
import com.example.freshcart.ui.home.FlashSaleActivity
import com.example.freshcart.ui.order.KotlinOrderHistoryActivity
import com.example.freshcart.ui.order.KotlinOrderTrackingActivity
import com.example.freshcart.ui.profile.KotlinVipSubscriptionActivity
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.utils.WindowUtils
import com.google.android.material.chip.ChipGroup
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query

class KotlinNotificationsActivity : AppCompatActivity() {

    private lateinit var rvNotifications: RecyclerView
    private lateinit var adapter: NotificationAdapter
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var chipGroup: ChipGroup
    private lateinit var layoutEmpty: View
    private lateinit var progressBar: ProgressBar
    private lateinit var tvUnreadSummary: TextView

    private val allNotifications = mutableListOf<AppNotification>()
    private val displayedNotifications = mutableListOf<AppNotification>()

    private var currentFilter = "all" // "all", "orders", "offers", "updates"
    private lateinit var database: DatabaseReference
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private lateinit var sessionManager: SessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_notifications)

        sessionManager = SessionManager(this)
        database = FirebaseDatabase.getInstance().reference

        WindowUtils.setLightStatusBar(this)

        setupHeader()
        setupViews()
        setupFilterChips()
        fetchNotifications()
    }

    private fun setupHeader() {
        val header = findViewById<View>(R.id.layoutHeader)
        if (header != null) {
            ViewCompat.setOnApplyWindowInsetsListener(header) { v, insets ->
                val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                val density = resources.displayMetrics.density
                val ph = (16 * density).toInt()
                val pt = (14 * density).toInt()
                val pb = (16 * density).toInt()
                v.setPadding(ph, systemBars.top + pt, ph, pb)
                insets
            }
        }

        findViewById<ImageView>(R.id.btnNotificationsBack)?.setOnClickListener {
            finish()
        }

        findViewById<View>(R.id.btnMarkAllRead)?.setOnClickListener {
            markAllAsRead()
        }

        findViewById<View>(R.id.btnClearAllNotifications)?.setOnClickListener {
            showClearAllDialog()
        }

        tvUnreadSummary = findViewById(R.id.tvUnreadSummary)
    }

    private fun setupViews() {
        rvNotifications = findViewById(R.id.rvNotifications)
        rvNotifications.layoutManager = LinearLayoutManager(this)
        adapter = NotificationAdapter(displayedNotifications) { notification ->
            handleNotificationClick(notification)
        }
        rvNotifications.adapter = adapter

        swipeRefresh = findViewById(R.id.swipeRefreshNotifications)
        swipeRefresh.setColorSchemeResources(R.color.primary_green)
        swipeRefresh.setOnRefreshListener {
            fetchNotifications()
        }

        layoutEmpty = findViewById(R.id.layoutEmptyNotifications)
        progressBar = findViewById(R.id.progressBarNotifications)

        findViewById<Button>(R.id.btnExploreCatalog)?.setOnClickListener {
            startActivity(Intent(this, CatalogActivity::class.java))
            finish()
        }
    }

    private fun setupFilterChips() {
        chipGroup = findViewById(R.id.chipGroupFilters)
        chipGroup.setOnCheckedChangeListener { _, checkedId ->
            currentFilter = when (checkedId) {
                R.id.chipFilterOrders -> "orders"
                R.id.chipFilterOffers -> "offers"
                R.id.chipFilterUpdates -> "updates"
                else -> "all"
            }
            applyCurrentFilter()
        }
    }

    private fun fetchNotifications() {
        progressBar.visibility = if (allNotifications.isEmpty()) View.VISIBLE else View.GONE
        swipeRefresh.isRefreshing = true

        val userId = auth.currentUser?.uid ?: sessionManager.firebaseUid

        val loadedUserNotifs = mutableListOf<AppNotification>()
        val loadedGlobalNotifs = mutableListOf<AppNotification>()

        if (!userId.isNullOrEmpty()) {
            database.child("notifications").child(userId)
                .addListenerForSingleValueEvent(object : ValueEventListener {
                    override fun onDataChange(snapshot: DataSnapshot) {
                        for (child in snapshot.children) {
                            val notif = child.getValue(AppNotification::class.java)
                            if (notif != null) {
                                if (notif.id.isEmpty()) notif.id = child.key ?: ""
                                loadedUserNotifs.add(notif)
                            }
                        }
                        loadGlobalAndFirestore(userId, loadedUserNotifs, loadedGlobalNotifs)
                    }

                    override fun onCancelled(error: DatabaseError) {
                        loadGlobalAndFirestore(userId, loadedUserNotifs, loadedGlobalNotifs)
                    }
                })
        } else {
            loadGlobalAndFirestore(null, loadedUserNotifs, loadedGlobalNotifs)
        }
    }

    private fun loadGlobalAndFirestore(
        userId: String?,
        userNotifs: MutableList<AppNotification>,
        globalNotifs: MutableList<AppNotification>
    ) {
        database.child("notifications").child("global")
            .addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    for (child in snapshot.children) {
                        val notif = child.getValue(AppNotification::class.java)
                        if (notif != null) {
                            if (notif.id.isEmpty()) notif.id = child.key ?: ""
                            globalNotifs.add(notif)
                        }
                    }
                    loadFirestoreNotifications(userId, userNotifs, globalNotifs)
                }

                override fun onCancelled(error: DatabaseError) {
                    loadFirestoreNotifications(userId, userNotifs, globalNotifs)
                }
            })
    }

    private fun loadFirestoreNotifications(
        userId: String?,
        userNotifs: List<AppNotification>,
        globalNotifs: List<AppNotification>
    ) {
        val firestoreNotifs = mutableListOf<AppNotification>()

        val query = if (!userId.isNullOrEmpty()) {
            firestore.collection("notifications")
                .whereIn("userId", listOf(userId, "global", "all"))
        } else {
            firestore.collection("notifications")
                .whereIn("userId", listOf("global", "all"))
        }

        query.get()
            .addOnSuccessListener { querySnap ->
                for (doc in querySnap.documents) {
                    val notif = doc.toObject(AppNotification::class.java)
                    if (notif != null) {
                        if (notif.id.isEmpty()) notif.id = doc.id
                        firestoreNotifs.add(notif)
                    }
                }
                // Also fetch recent orders for the user so order notifications ALWAYS show up!
                loadUserOrdersAsNotifications(userId, userNotifs, globalNotifs, firestoreNotifs)
            }
            .addOnFailureListener {
                loadUserOrdersAsNotifications(userId, userNotifs, globalNotifs, firestoreNotifs)
            }
    }

    private fun loadUserOrdersAsNotifications(
        userId: String?,
        userNotifs: List<AppNotification>,
        globalNotifs: List<AppNotification>,
        firestoreNotifs: List<AppNotification>
    ) {
        if (userId.isNullOrEmpty()) {
            combineAndDisplayNotifications(userNotifs, globalNotifs, firestoreNotifs, emptyList())
            return
        }

        val userRole = sessionManager.userRole.uppercase()
        val isDeliveryRole = (userRole == "DELIVERY" || userRole == "DRIVER")

        val query = if (isDeliveryRole) {
            firestore.collection("orders")
                .whereEqualTo("deliveryPartnerId", userId)
                .limit(20)
        } else {
            firestore.collection("orders")
                .whereEqualTo("userId", userId)
                .limit(20)
        }

        query.get()
            .addOnSuccessListener { orderSnaps ->
                val orderNotifs = mutableListOf<AppNotification>()
                for (doc in orderSnaps.documents) {
                    val orderId = doc.id
                    val status = (doc.getString("orderStatus") ?: doc.getString("status") ?: "placed").lowercase().trim()
                    val timestamp = doc.getLong("timestampCompleted")
                        ?: doc.getLong("lastUpdated")
                        ?: doc.getLong("timestamp")
                        ?: System.currentTimeMillis()

                    val payload = if (isDeliveryRole) {
                        com.example.freshcart.utils.FreshCartNotificationManager.getDriverNotificationContentForStatus(
                            orderId, status
                        )
                    } else {
                        val driverName = doc.getString("deliveryPartnerName") ?: ""
                        val rawOtp = doc.get("deliveryOtp") ?: doc.get("otp") ?: ""
                        val otpStr = rawOtp.toString().trim()
                        com.example.freshcart.utils.FreshCartNotificationManager.getNotificationContentForStatus(
                            orderId, status, driverName, otpStr
                        )
                    }

                    if (payload != null) {
                        val notifId = "order_status_${userRole}_${orderId}_$status"
                        orderNotifs.add(
                            AppNotification(
                                id = notifId,
                                userId = userId,
                                title = payload.first,
                                message = payload.second,
                                timestamp = timestamp,
                                type = "order",
                                read = false,
                                orderId = orderId,
                                actionUrl = if (isDeliveryRole) "delivery" else "order"
                            )
                        )
                    }
                }
                combineAndDisplayNotifications(userNotifs, globalNotifs, firestoreNotifs, orderNotifs)
            }
            .addOnFailureListener {
                combineAndDisplayNotifications(userNotifs, globalNotifs, firestoreNotifs, emptyList())
            }
    }

    private fun combineAndDisplayNotifications(
        userNotifs: List<AppNotification>,
        globalNotifs: List<AppNotification>,
        firestoreNotifs: List<AppNotification>,
        orderNotifs: List<AppNotification>
    ) {
        progressBar.visibility = View.GONE
        swipeRefresh.isRefreshing = false

        // Add from all sources, prioritizing newest updates
        val allSources = mutableListOf<AppNotification>()
        allSources.addAll(orderNotifs)
        allSources.addAll(userNotifs)
        allSources.addAll(globalNotifs)
        allSources.addAll(firestoreNotifs)

        // Sort all entries by timestamp descending first
        allSources.sortByDescending { it.timestamp }

        val deduplicatedMap = linkedMapOf<String, AppNotification>()

        for (item in allSources) {
            val cleanTitle = item.title
                .replace(Regex("[\\p{So}\\p{Cn}\\p{Cs}\\p{Sk}\\p{Sm}\\uD83C-\\uDBFF\\uDC00-\\uDFFF\\u2600-\\u26FF\\u2700-\\u27BF\\u200D\\uFE0F]+"), "")
                .replace(Regex("\\s+"), " ")
                .lowercase()
                .trim()
            val orderKey = item.orderId?.trim()?.uppercase() ?: ""

            val dedupKey = if (orderKey.isNotEmpty()) {
                "${orderKey}_${cleanTitle}"
            } else {
                "${cleanTitle}_${item.type.lowercase().trim()}"
            }

            val isRead = item.read ||
                com.example.freshcart.utils.FreshCartNotificationManager.isNotificationReadLocally(this, dedupKey) ||
                com.example.freshcart.utils.FreshCartNotificationManager.isNotificationReadLocally(this, item.id)

            item.read = isRead

            val existing = deduplicatedMap[dedupKey]
            if (existing == null) {
                deduplicatedMap[dedupKey] = item
            } else {
                if (item.read) existing.read = true
            }
        }

        // If list is completely empty, supply helpful default starter notifications
        if (deduplicatedMap.isEmpty()) {
            val starterNotifs = getStarterNotifications()
            for (item in starterNotifs) {
                if (com.example.freshcart.utils.FreshCartNotificationManager.isNotificationReadLocally(this, item.id)) {
                    item.read = true
                }
                deduplicatedMap[item.id] = item
            }
        }

        allNotifications.clear()
        allNotifications.addAll(deduplicatedMap.values)
        allNotifications.sortByDescending { it.timestamp }

        applyCurrentFilter()
        updateUnreadCountHeader()
    }

    private fun getStarterNotifications(): List<AppNotification> {
        val now = System.currentTimeMillis()
        return listOf(
            AppNotification(
                id = "welcome_offer",
                title = "Welcome to FreshCart!",
                message = "Enjoy ₹50 flat discount on your first order. Use coupon code WELCOME50 at checkout.",
                timestamp = now - (15 * 60 * 1000L),
                type = "promo",
                read = false,
                actionUrl = "catalog"
            ),
            AppNotification(
                id = "flash_sale_notice",
                title = "Flash Sale is Live!",
                message = "Grab farm-fresh fruits & organic veggies at up to 50% discount for a limited time.",
                timestamp = now - (2 * 3600 * 1000L),
                type = "promo",
                read = false,
                actionUrl = "flash_sale"
            ),
            AppNotification(
                id = "express_delivery_info",
                title = "Instant 15-Min Delivery",
                message = "Superfast doorstep delivery is active in your area. Place your order today!",
                timestamp = now - (24 * 3600 * 1000L),
                type = "info",
                read = true
            )
        )
    }

    private fun applyCurrentFilter() {
        displayedNotifications.clear()

        val filtered = when (currentFilter) {
            "orders" -> allNotifications.filter { it.type.contains("order", ignoreCase = true) }
            "offers" -> allNotifications.filter { 
                it.type.contains("promo", ignoreCase = true) || 
                it.type.contains("offer", ignoreCase = true) ||
                it.type.contains("sale", ignoreCase = true) 
            }
            "updates" -> allNotifications.filter { 
                !it.type.contains("order", ignoreCase = true) && 
                !it.type.contains("promo", ignoreCase = true) && 
                !it.type.contains("offer", ignoreCase = true) && 
                !it.type.contains("sale", ignoreCase = true) 
            }
            else -> allNotifications
        }

        displayedNotifications.addAll(filtered)
        adapter.updateList(displayedNotifications)

        if (displayedNotifications.isEmpty()) {
            layoutEmpty.visibility = View.VISIBLE
            rvNotifications.visibility = View.GONE
            val tvEmptyTitle = findViewById<TextView>(R.id.tvEmptyTitle)
            val tvEmptySub = findViewById<TextView>(R.id.tvEmptySubtitle)
            
            when (currentFilter) {
                "orders" -> {
                    tvEmptyTitle?.text = "No Order Notifications"
                    tvEmptySub?.text = "Order status updates and delivery tracking info will appear here."
                }
                "offers" -> {
                    tvEmptyTitle?.text = "No Active Offers"
                    tvEmptySub?.text = "Check back soon for new flash sales, coupon vouchers, and cashback deals."
                }
                "updates" -> {
                    tvEmptyTitle?.text = "No System Updates"
                    tvEmptySub?.text = "You are up to date with all FreshCart service announcements."
                }
                else -> {
                    tvEmptyTitle?.text = "No Notifications Yet"
                    tvEmptySub?.text = "We'll keep you posted with live updates on your orders and fresh grocery deals."
                }
            }
        } else {
            layoutEmpty.visibility = View.GONE
            rvNotifications.visibility = View.VISIBLE
        }
    }

    private fun updateUnreadCountHeader() {
        val unreadCount = allNotifications.count { !it.read }
        if (unreadCount > 0) {
            tvUnreadSummary.text = "$unreadCount unread notification${if (unreadCount > 1) "s" else ""}"
            tvUnreadSummary.setTextColor(android.graphics.Color.parseColor("#FEF08A")) // Soft yellow
        } else {
            tvUnreadSummary.text = "All caught up"
            tvUnreadSummary.setTextColor(android.graphics.Color.parseColor("#D1FAE5")) // Mint green
        }
    }

    private fun handleNotificationClick(notification: AppNotification) {
        // Mark as read locally and in Firebase
        if (!notification.read) {
            notification.read = true
            adapter.notifyDataSetChanged()
            updateUnreadCountHeader()
            syncNotificationReadState(notification)
        }

        val type = notification.type.lowercase()
        val orderId = notification.orderId
        val action = notification.actionUrl?.lowercase() ?: ""

        when {
            type.contains("order") || orderId != null -> {
                if (!orderId.isNullOrEmpty()) {
                    val intent = Intent(this, KotlinOrderTrackingActivity::class.java)
                    intent.putExtra("orderId", orderId)
                    startActivity(intent)
                } else {
                    val intent = Intent(this, KotlinOrderHistoryActivity::class.java)
                    startActivity(intent)
                }
            }
            action == "flash_sale" || type.contains("sale") -> {
                startActivity(Intent(this, FlashSaleActivity::class.java))
            }
            action == "catalog" || type.contains("promo") || type.contains("offer") -> {
                startActivity(Intent(this, CatalogActivity::class.java))
            }
            type.contains("vip") || type.contains("loyalty") -> {
                startActivity(Intent(this, KotlinVipSubscriptionActivity::class.java))
            }
            else -> {
                AlertDialog.Builder(this)
                    .setTitle(notification.title)
                    .setMessage(notification.message)
                    .setPositiveButton("Close", null)
                    .show()
            }
        }
    }

    private fun syncNotificationReadState(notification: AppNotification) {
        val notifId = notification.id
        if (notifId.isNotEmpty()) {
            com.example.freshcart.utils.FreshCartNotificationManager.markNotificationReadLocally(this, notifId)
        }

        val userId = auth.currentUser?.uid ?: sessionManager.firebaseUid
        if (userId.isNotEmpty() && notifId.isNotEmpty()) {
            // Update Realtime DB
            database.child("notifications").child(userId).child(notifId).child("read").setValue(true)
            
            // Update Firestore if exists
            firestore.collection("notifications").document(notifId)
                .update("read", true)
                .addOnFailureListener { /* Ignore if doc does not exist */ }
        }
    }

    private fun markAllAsRead() {
        if (allNotifications.all { it.read }) {
            Toast.makeText(this, "All notifications are already read", Toast.LENGTH_SHORT).show()
            return
        }

        allNotifications.forEach { it.read = true }
        adapter.notifyDataSetChanged()
        updateUnreadCountHeader()

        // Persist read state locally immediately
        val ids = allNotifications.map { it.id }.filter { it.isNotEmpty() }
        com.example.freshcart.utils.FreshCartNotificationManager.markAllNotificationsReadLocally(this, ids)

        val userId = auth.currentUser?.uid ?: sessionManager.firebaseUid
        if (userId.isNotEmpty()) {
            allNotifications.forEach { notif ->
                if (notif.id.isNotEmpty()) {
                    database.child("notifications").child(userId).child(notif.id).child("read").setValue(true)
                    firestore.collection("notifications").document(notif.id).update("read", true)
                }
            }
        }
        Toast.makeText(this, "Marked all as read", Toast.LENGTH_SHORT).show()
    }

    private fun showClearAllDialog() {
        if (allNotifications.isEmpty()) {
            Toast.makeText(this, "No notifications to clear", Toast.LENGTH_SHORT).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Clear Notifications")
            .setMessage("Are you sure you want to remove all notifications?")
            .setPositiveButton("Clear All") { _, _ ->
                val allIds = allNotifications.map { it.id }.filter { it.isNotEmpty() }
                com.example.freshcart.utils.FreshCartNotificationManager.markAllNotificationsReadLocally(this, allIds)

                val userId = auth.currentUser?.uid ?: sessionManager.firebaseUid
                if (userId.isNotEmpty()) {
                    database.child("notifications").child(userId).removeValue()
                }
                allNotifications.clear()
                applyCurrentFilter()
                updateUnreadCountHeader()
                Toast.makeText(this, "Notifications cleared", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
