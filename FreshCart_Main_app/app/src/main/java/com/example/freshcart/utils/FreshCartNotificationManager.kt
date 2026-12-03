package com.example.freshcart.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.freshcart.R
import com.example.freshcart.activities.CatalogActivity
import com.example.freshcart.activities.HomeActivity
import com.example.freshcart.models.AppNotification
import com.example.freshcart.models.Order
import com.example.freshcart.ui.notifications.KotlinNotificationsActivity
import com.example.freshcart.ui.order.KotlinOrderTrackingActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.Locale

object FreshCartNotificationManager {

    private const val TAG = "FreshCartNotification"
    const val CHANNEL_ORDERS = "freshcart_orders_channel"
    const val CHANNEL_PROMOS = "freshcart_promos_channel"
    private const val PREFS_NOTIF = "freshcart_notif_prefs"
    private const val KEY_LAST_STATUS_PREFIX = "last_status_order_"
    private const val KEY_READ_IDS = "read_notification_ids"

    private var orderListenerRegistration: ListenerRegistration? = null
    private var isInitialized = false
    private val recentPushes = HashMap<String, Long>()

    fun init(context: Context) {
        if (isInitialized) return
        createNotificationChannels(context)
        isInitialized = true
    }

    /**
     * Prevents duplicate push notifications within a 10-second window.
     */
    @Synchronized
    fun shouldThrottlePush(key: String, throttleMs: Long = 10000L): Boolean {
        val now = System.currentTimeMillis()
        val lastTime = recentPushes[key] ?: 0L
        if (now - lastTime < throttleMs) {
            return true
        }
        recentPushes[key] = now
        return false
    }

    /**
     * Cleans up all listeners, session preferences, and throttling state on logout.
     */
    fun clearUserSession(context: Context) {
        stopRealtimeOrderListener()
        synchronized(this) {
            recentPushes.clear()
        }
        try {
            context.getSharedPreferences(PREFS_NOTIF, Context.MODE_PRIVATE).edit().clear().apply()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to clear notif prefs: ${e.message}")
        }
    }

    private fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return

            // Orders Channel (High priority, sound, vibration)
            val ordersChannel = NotificationChannel(
                CHANNEL_ORDERS,
                "Order Status & Delivery Updates",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Live notifications for order placement, store packing, driver assignment, and delivery arrival"
                enableLights(true)
                lightColor = 0xFF16A34A.toInt()
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 250, 150, 250)
                setShowBadge(true)
            }

            // Promos Channel (Normal priority)
            val promosChannel = NotificationChannel(
                CHANNEL_PROMOS,
                "Offers & Store Announcements",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Coupons, flash sales, seasonal discounts, and FreshCart news"
                enableLights(true)
                lightColor = 0xFFF59E0B.toInt()
                setShowBadge(true)
            }

            notificationManager.createNotificationChannel(ordersChannel)
            notificationManager.createNotificationChannel(promosChannel)
        }
    }

    /**
     * Shows a real Android system tray push notification.
     */
    fun showPushNotification(
        context: Context,
        title: String,
        message: String,
        type: String = "order",
        orderId: String? = null,
        notifId: String = "notif_${System.currentTimeMillis()}"
    ) {
        init(context)

        val dedupKey = "${orderId ?: ""}_${title.trim().lowercase()}"
        if (shouldThrottlePush(dedupKey)) {
            Log.d(TAG, "Throttled duplicate push notification: $title | orderId=$orderId")
            return
        }

        try {
            val channelId = if (type.contains("promo", ignoreCase = true) || type.contains("offer", ignoreCase = true)) {
                CHANNEL_PROMOS
            } else {
                CHANNEL_ORDERS
            }

            // Target Intent
            val contentIntent = if (!orderId.isNullOrEmpty()) {
                Intent(context, KotlinOrderTrackingActivity::class.java).apply {
                    putExtra("orderId", orderId)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            } else if (type.contains("order", ignoreCase = true)) {
                Intent(context, KotlinNotificationsActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            } else if (type.contains("promo", ignoreCase = true)) {
                Intent(context, CatalogActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            } else {
                Intent(context, KotlinNotificationsActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
            }

            val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                notifId.hashCode(),
                contentIntent,
                pendingFlags
            )

            // Large App Icon Bitmap
            val largeIcon = try {
                BitmapFactory.decodeResource(context.resources, R.drawable.logo)
            } catch (e: Exception) {
                null
            }

            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_check_circle)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_ALL)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            if (largeIcon != null) {
                builder.setLargeIcon(largeIcon)
            }

            val notificationManager = NotificationManagerCompat.from(context)
            val notificationNumericId = if (!orderId.isNullOrEmpty()) {
                Math.abs(orderId.trim().uppercase().hashCode())
            } else {
                Math.abs(notifId.hashCode())
            }
            notificationManager.notify(notificationNumericId, builder.build())
            Log.d(TAG, "Push notification posted: $title | orderId=$orderId")
        } catch (e: SecurityException) {
            Log.w(TAG, "POST_NOTIFICATIONS permission not granted on Android 13+: ${e.message}")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show push notification: ${e.message}", e)
        }
    }

    /**
     * Records an in-app notification in Firestore & Realtime DB, and shows a system push notification.
     */
    fun recordNotification(
        userId: String,
        title: String,
        message: String,
        type: String = "order",
        orderId: String? = null,
        context: Context? = null,
        showPush: Boolean = true
    ) {
        if (userId.isEmpty()) return

        val now = System.currentTimeMillis()
        val notifId = "notif_${now}_${orderId ?: (Math.random() * 1000).toInt()}"

        val notif = AppNotification(
            id = notifId,
            userId = userId,
            title = title,
            message = message,
            timestamp = now,
            type = type,
            read = false,
            orderId = orderId,
            actionUrl = if (orderId != null) "order" else "notifications"
        )

        val notifMap = hashMapOf<String, Any>(
            "id" to notifId,
            "userId" to userId,
            "title" to title,
            "message" to message,
            "timestamp" to now,
            "type" to type,
            "read" to false
        )
        if (orderId != null) {
            notifMap["orderId"] = orderId
            notifMap["actionUrl"] = "order"
        }

        // 1. Write to Firestore
        FirebaseFirestore.getInstance().collection("notifications").document(notifId)
            .set(notifMap)
            .addOnSuccessListener {
                Log.d(TAG, "Notification stored in Firestore: $notifId")
            }
            .addOnFailureListener { e ->
                Log.w(TAG, "Firestore notification store failed: ${e.message}")
            }

        // 2. Write to Realtime Database
        try {
            FirebaseDatabase.getInstance().reference.child("notifications").child(userId).child(notifId)
                .setValue(notifMap)
        } catch (e: Exception) {
            Log.w(TAG, "RTDB notification store failed: ${e.message}")
        }

        // 3. Show System Push Notification if context provided
        if (showPush && context != null) {
            showPushNotification(context, title, message, type, orderId, notifId)
        }
    }

    /**
     * Starts real-time listening to user's orders.
     * Triggers push notifications and saves notification records whenever order status changes.
     */
    /**
     * Starts real-time listening to user's orders.
     * Role-aware: Triggers Customer notifications for customers, and Delivery Partner notifications for drivers.
     */
    fun startRealtimeOrderListener(context: Context) {
        init(context)
        val appContext = context.applicationContext
        val auth = FirebaseAuth.getInstance()
        val session = SessionManager(appContext)
        val userId = auth.currentUser?.uid ?: session.firebaseUid

        if (userId.isEmpty()) return

        // Stop existing listener if any
        orderListenerRegistration?.remove()

        val db = FirebaseFirestore.getInstance()
        val prefs = appContext.getSharedPreferences(PREFS_NOTIF, Context.MODE_PRIVATE)
        val userRole = session.userRole.uppercase()
        val isDeliveryRole = (userRole == "DELIVERY" || userRole == "DRIVER")

        val query = if (isDeliveryRole) {
            db.collection("orders").whereEqualTo("deliveryPartnerId", userId)
        } else {
            db.collection("orders").whereEqualTo("userId", userId)
        }

        orderListenerRegistration = query.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "Order listener error: ${error.message}")
                return@addSnapshotListener
            }
            if (snapshot == null) return@addSnapshotListener

            for (doc in snapshot.documents) {
                val orderId = doc.id
                val status = (doc.getString("orderStatus") ?: doc.getString("status") ?: "placed").lowercase().trim()
                val key = "${KEY_LAST_STATUS_PREFIX}_${userRole}_$orderId"
                val previousStatus = prefs.getString(key, null)

                if (previousStatus == null) {
                    // First observation of this order: save status quietly without spamming
                    prefs.edit().putString(key, status).apply()
                } else if (previousStatus != status) {
                    // Status transitioned!
                    prefs.edit().putString(key, status).apply()

                    val notifPayload = if (isDeliveryRole) {
                        getDriverNotificationContentForStatus(orderId, status)
                    } else {
                        val driverName = doc.getString("deliveryPartnerName") ?: "Delivery Partner"
                        val rawOtp = doc.get("deliveryOtp") ?: doc.get("otp") ?: ""
                        val otpStr = rawOtp.toString().trim()
                        getNotificationContentForStatus(orderId, status, driverName, otpStr)
                    }

                    if (notifPayload != null) {
                        recordNotification(
                            context = appContext,
                            userId = userId,
                            title = notifPayload.first,
                            message = notifPayload.second,
                            type = "order",
                            orderId = orderId,
                            showPush = true
                        )
                    }
                }
            }
        }
    }

    fun stopRealtimeOrderListener() {
        orderListenerRegistration?.remove()
        orderListenerRegistration = null
    }

    /**
     * Synthesizes clean title & message for Customer order status updates.
     */
    fun getNotificationContentForStatus(
        orderId: String,
        status: String,
        driverName: String = "",
        otp: String = ""
    ): Pair<String, String>? {
        val shortId = if (orderId.length > 8) orderId.take(8).uppercase() else orderId.uppercase()
        return when (status) {
            "placed", "confirmed" -> {
                Pair(
                    "Order Confirmed",
                    "Your order #$shortId has been placed and received by the store for fresh packing."
                )
            }
            "preparing", "packed", "ready_for_pickup" -> {
                Pair(
                    "Order Packed & Ready",
                    "Your grocery basket for #$shortId is freshly packed and awaiting delivery pickup."
                )
            }
            "picked_up" -> {
                val driverPart = if (driverName.isNotEmpty() && driverName != "Unassigned") " by $driverName" else ""
                Pair(
                    "Order Picked Up",
                    "Your order #$shortId has been picked up$driverPart and is on its way."
                )
            }
            "out_for_delivery", "dispatched", "on_route" -> {
                val driverPart = if (driverName.isNotEmpty() && driverName != "Unassigned") " with $driverName" else ""
                val otpPart = if (otp.isNotEmpty()) " • OTP: $otp" else ""
                Pair(
                    "Out for Delivery",
                    "Order #$shortId is out for delivery$driverPart$otpPart. Please keep your OTP ready."
                )
            }
            "arrived", "nearby" -> {
                val driverPart = if (driverName.isNotEmpty() && driverName != "Unassigned") "$driverName" else "Your delivery partner"
                val otpPart = if (otp.isNotEmpty()) " Share OTP: $otp to receive." else ""
                Pair(
                    "Delivery Partner Arrived",
                    "$driverPart has arrived at your location with order #$shortId.$otpPart"
                )
            }
            "delivered", "completed" -> {
                Pair(
                    "Order Delivered",
                    "Your order #$shortId has been successfully delivered. Enjoy your fresh items!"
                )
            }
            "cancelled" -> {
                Pair(
                    "Order Cancelled",
                    "Order #$shortId was cancelled. Any prepaid amount will be refunded to your FreshCoins wallet."
                )
            }
            else -> null
        }
    }

    /**
     * Synthesizes clean title & message for Delivery Partner updates.
     */
    fun getDriverNotificationContentForStatus(
        orderId: String,
        status: String
    ): Pair<String, String>? {
        val shortId = if (orderId.length > 8) orderId.take(8).uppercase() else orderId.uppercase()
        return when (status) {
            "placed", "confirmed", "preparing", "ready_for_pickup", "assigned" -> {
                Pair(
                    "New Order Assigned",
                    "Order #$shortId is assigned to you. Head to pickup hub."
                )
            }
            "picked_up" -> {
                Pair(
                    "Order Picked Up",
                    "You have picked up order #$shortId. Navigate to customer address."
                )
            }
            "out_for_delivery", "on_route" -> {
                Pair(
                    "On Route to Customer",
                    "En route to customer for order #$shortId. Collect OTP upon arrival."
                )
            }
            "arrived", "nearby" -> {
                Pair(
                    "Arrived at Destination",
                    "You have arrived for order #$shortId. Ask customer for 4-digit OTP to complete delivery."
                )
            }
            "delivered", "completed" -> {
                Pair(
                    "Delivery Completed",
                    "Order #$shortId delivered successfully! ₹75.00 has been credited to your earnings."
                )
            }
            else -> null
        }
    }

    // PERSISTENT READ STATUS HELPERS

    fun isNotificationReadLocally(context: Context, notifId: String): Boolean {
        if (notifId.isEmpty()) return false
        val prefs = context.getSharedPreferences(PREFS_NOTIF, Context.MODE_PRIVATE)
        val readSet = prefs.getStringSet(KEY_READ_IDS, emptySet()) ?: emptySet()
        return readSet.contains(notifId)
    }

    fun markNotificationReadLocally(context: Context, notifId: String) {
        if (notifId.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NOTIF, Context.MODE_PRIVATE)
        val readSet = HashSet(prefs.getStringSet(KEY_READ_IDS, emptySet()) ?: emptySet())
        readSet.add(notifId)
        prefs.edit().putStringSet(KEY_READ_IDS, readSet).apply()
    }

    fun markAllNotificationsReadLocally(context: Context, notifIds: Collection<String>) {
        if (notifIds.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NOTIF, Context.MODE_PRIVATE)
        val readSet = HashSet(prefs.getStringSet(KEY_READ_IDS, emptySet()) ?: emptySet())
        readSet.addAll(notifIds.filter { it.isNotEmpty() })
        prefs.edit().putStringSet(KEY_READ_IDS, readSet).apply()
    }

    fun clearLocalReadCache(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NOTIF, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_READ_IDS).apply()
    }
}
