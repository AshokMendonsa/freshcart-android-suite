package com.example.freshcart.services;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.example.freshcart.R;
import com.example.freshcart.activities.SplashActivity;
import com.example.freshcart.ui.order.KotlinOrderTrackingActivity;
import com.example.freshcart.utils.SessionManager;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.firestore.DocumentChange;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;

public class NotificationListenerService extends Service {
    private static final String CHANNEL_ID_ORDERS = "freshcart_orders";
    private static final String CHANNEL_ID_PROMOS = "freshcart_promos";
    private static final String CHANNEL_ID_GENERAL = "freshcart_general";

    private DatabaseReference userNotifRef;
    private DatabaseReference globalNotifRef;
    private ValueEventListener userListener;
    private ValueEventListener globalListener;
    private ListenerRegistration orderListener;
    private ListenerRegistration promoListener;
    private ListenerRegistration configListener;
    
    private SessionManager sessionManager;
    private long lastStartTime = 0;
    private boolean pushPromosEnabled = true;
    private final Map<String, String> lastKnownOrderStatuses = new HashMap<>();

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannels();
        sessionManager = new SessionManager(this);
        lastStartTime = System.currentTimeMillis();
        
        setupListeners();
    }

    private void setupListeners() {
        String userId = sessionManager.getFirebaseUid();
        if (userId == null || userId.isEmpty()) {
            userId = String.valueOf(sessionManager.getUserId());
        }
        
        FirebaseDatabase db = FirebaseDatabase.getInstance();
        
        // 1. Listen to Realtime Database User Notification Node
        if (userId != null && !userId.isEmpty()) {
            userNotifRef = db.getReference("notifications/" + userId);
            userListener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    processNewNotifications(snapshot);
                }
                @Override
                public void onCancelled(@NonNull DatabaseError error) {}
            };
            userNotifRef.limitToLast(3).addValueEventListener(userListener);
        }

        // 2. Listen to Global Broadcast Notifications
        globalNotifRef = db.getReference("notifications/global");
        globalListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                processNewNotifications(snapshot);
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        };
        globalNotifRef.limitToLast(2).addValueEventListener(globalListener);

        // 3. Listen to Realtime Order Status Updates from Cloud Firestore
        FirebaseFirestore firestore = FirebaseFirestore.getInstance();
        if (userId != null && !userId.isEmpty()) {
            String role = sessionManager.getUserRole();
            boolean isDriver = "DELIVERY".equalsIgnoreCase(role) || "DRIVER".equalsIgnoreCase(role);

            com.google.firebase.firestore.Query orderQuery = isDriver
                    ? firestore.collection("orders").whereEqualTo("deliveryPartnerId", userId)
                    : firestore.collection("orders").whereEqualTo("userId", userId);

            orderListener = orderQuery.addSnapshotListener((snapshots, e) -> {
                if (e != null || snapshots == null) return;
                for (DocumentChange dc : snapshots.getDocumentChanges()) {
                    String orderId = dc.getDocument().getId();
                    String currentStatus = dc.getDocument().getString("orderStatus");
                    if (currentStatus == null) currentStatus = dc.getDocument().getString("status");
                    if (currentStatus == null) continue;

                    String prevStatus = lastKnownOrderStatuses.get(orderId);
                    lastKnownOrderStatuses.put(orderId, currentStatus.toLowerCase());

                    // Only trigger notification on real status change after service init
                    if (prevStatus != null && !prevStatus.equalsIgnoreCase(currentStatus)) {
                        String driverName = dc.getDocument().getString("deliveryPartnerName");
                        if (isDriver) {
                            sendDriverOrderStatusNotification(orderId, currentStatus);
                        } else {
                            sendOrderStatusSystemNotification(orderId, currentStatus, driverName);
                        }
                    }
                }
            });
        }

        // 4. Remote Push Promo Configuration
        configListener = firestore.document("app_config/promotions")
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || snapshot == null) return;
                    Boolean enabled = snapshot.getBoolean("enabled");
                    pushPromosEnabled = enabled == null || enabled;
                });

        // 5. Real-Time Promo Broadcasts
        promoListener = firestore.collection("promotions")
                .whereGreaterThan("timestamp", lastStartTime)
                .addSnapshotListener((value, error) -> {
                    if (error != null || value == null || !pushPromosEnabled) return;
                    for (DocumentChange dc : value.getDocumentChanges()) {
                        if (dc.getType() == DocumentChange.Type.ADDED) {
                            Boolean active = dc.getDocument().getBoolean("active");
                            if (active != null && !active) continue;
                            
                            String title = dc.getDocument().getString("title");
                            String message = dc.getDocument().getString("message");
                            String imageUrl = dc.getDocument().getString("imageUrl");
                            if (title != null && message != null) {
                                showNotification(title, message, imageUrl, CHANNEL_ID_PROMOS, null);
                            }
                        }
                    }
                });
    }

    private void processNewNotifications(DataSnapshot snapshot) {
        for (DataSnapshot child : snapshot.getChildren()) {
            Long timestamp = child.child("timestamp").getValue(Long.class);
            if (timestamp != null && timestamp > lastStartTime) {
                String title = child.child("title").getValue(String.class);
                String message = child.child("message").getValue(String.class);
                String imageUrl = child.child("imageUrl").getValue(String.class);
                String orderId = child.child("orderId").getValue(String.class);
                if (title != null && message != null) {
                    showNotification(title, message, imageUrl, CHANNEL_ID_GENERAL, orderId);
                }
            }
        }
    }

    private void sendDriverOrderStatusNotification(String orderId, String status) {
        String shortId = orderId.length() > 8 ? orderId.substring(0, 8).toUpperCase() : orderId;
        String title;
        String message;

        switch (status.toLowerCase()) {
            case "confirmed":
            case "placed":
            case "preparing":
            case "ready_for_pickup":
            case "assigned":
                title = "New Order Assigned";
                message = "Order #" + shortId + " is assigned to you. Head to pickup hub.";
                break;
            case "picked_up":
                title = "Order Picked Up";
                message = "You have picked up order #" + shortId + ". Navigate to customer address.";
                break;
            case "out_for_delivery":
            case "on_route":
                title = "On Route to Customer";
                message = "En route to customer for order #" + shortId + ". Collect OTP upon arrival.";
                break;
            case "arrived":
            case "nearby":
                title = "Arrived at Destination";
                message = "You have arrived for order #" + shortId + ". Ask customer for 4-digit OTP to complete delivery.";
                break;
            case "delivered":
            case "completed":
                title = "Delivery Completed";
                message = "Order #" + shortId + " delivered successfully! ₹75.00 has been credited to your earnings.";
                break;
            default:
                title = "Delivery Update • Order #" + shortId;
                message = "Order status updated to " + status.toUpperCase();
                break;
        }

        showNotification(title, message, null, CHANNEL_ID_ORDERS, orderId);
    }

    private void sendOrderStatusSystemNotification(String orderId, String status, String driverName) {
        String shortId = orderId.length() > 8 ? orderId.substring(0, 8).toUpperCase() : orderId;
        String title = "FreshCart • Order #" + shortId;
        String message;

        switch (status.toLowerCase()) {
            case "confirmed":
            case "placed":
                message = "Order placed successfully! Store is preparing your fresh items.";
                break;
            case "preparing":
                message = "Your grocery basket is being packed with fresh items.";
                break;
            case "ready_for_pickup":
                message = "Packed & ready! Assigning the nearest delivery partner.";
                break;
            case "picked_up":
            case "out_for_delivery":
                String rider = (driverName != null && !driverName.isEmpty()) ? driverName : "Your delivery partner";
                message = "Out for Delivery! " + rider + " is heading to your doorstep.";
                break;
            case "arrived":
            case "nearby":
                message = "Rider Arrived! Please have your 4-digit Delivery OTP ready.";
                break;
            case "delivered":
                message = "Order Delivered! Thank you for shopping with FreshCart";
                break;
            case "cancelled":
                message = "Order #" + shortId + " was cancelled. Refund processed if prepaid.";
                break;
            default:
                message = "Order status updated to " + status.toUpperCase();
                break;
        }

        showNotification(title, message, null, CHANNEL_ID_ORDERS, orderId);
    }

    private static final Map<String, Long> shownPushes = new HashMap<>();

    private synchronized boolean shouldThrottlePush(String key) {
        long now = System.currentTimeMillis();
        Long lastTime = shownPushes.get(key);
        if (lastTime != null && (now - lastTime) < 10000L) {
            return true;
        }
        shownPushes.put(key, now);
        return false;
    }

    private void showNotification(String title, String message, String imageUrl, String channelId, String orderId) {
        String dedupKey = (orderId != null ? orderId : "") + "_" + (title != null ? title.trim().toLowerCase() : "");
        if (shouldThrottlePush(dedupKey)) {
            return;
        }

        Intent intent;
        if (orderId != null && !orderId.isEmpty()) {
            intent = new Intent(this, KotlinOrderTrackingActivity.class);
            intent.putExtra("orderId", orderId);
        } else {
            intent = new Intent(this, SplashActivity.class);
        }
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 
                (int) System.currentTimeMillis(), 
                intent, 
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Uri defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setSound(defaultSoundUri)
                .setVibrate(new long[]{0, 250, 150, 250})
                .setContentIntent(pendingIntent)
                .setAutoCancel(true);

        int notificationId = (orderId != null && !orderId.trim().isEmpty())
                ? Math.abs(orderId.trim().toUpperCase().hashCode())
                : (int) (System.currentTimeMillis() % 100000);

        if (imageUrl != null && !imageUrl.isEmpty()) {
            new Thread(() -> {
                try {
                    URL url = new URL(imageUrl);
                    HttpURLConnection connection = (HttpURLConnection) url.openConnection();
                    connection.setDoInput(true);
                    connection.connect();
                    InputStream input = connection.getInputStream();
                    Bitmap bitmap = BitmapFactory.decodeStream(input);
                    if (bitmap != null) {
                        builder.setLargeIcon(bitmap)
                               .setStyle(new NotificationCompat.BigPictureStyle()
                                       .bigPicture(bitmap)
                                       .bigLargeIcon((Bitmap) null)
                                       .setSummaryText(message));
                    }
                } catch (Exception ignored) {}

                NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                if (manager != null) {
                    manager.notify(notificationId, builder.build());
                }
            }).start();
        } else {
            NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.notify(notificationId, builder.build());
            }
        }
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager == null) return;

            // Orders Channel (High Importance Heads-Up)
            NotificationChannel ordersChannel = new NotificationChannel(
                    CHANNEL_ID_ORDERS,
                    "Order Updates",
                    NotificationManager.IMPORTANCE_HIGH
            );
            ordersChannel.setDescription("Live tracking & delivery status updates");
            ordersChannel.enableVibration(true);
            ordersChannel.setVibrationPattern(new long[]{0, 250, 150, 250});
            manager.createNotificationChannel(ordersChannel);

            // Promos Channel
            NotificationChannel promosChannel = new NotificationChannel(
                    CHANNEL_ID_PROMOS,
                    "Offers & Flash Sales",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            promosChannel.setDescription("Special discounts, flash sales, and coupons");
            manager.createNotificationChannel(promosChannel);

            // General Channel
            NotificationChannel generalChannel = new NotificationChannel(
                    CHANNEL_ID_GENERAL,
                    "General Notifications",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            generalChannel.setDescription("Account and general service updates");
            manager.createNotificationChannel(generalChannel);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getBooleanExtra("stop_service", false)) {
            teardownListeners();
            stopSelf();
            return START_NOT_STICKY;
        }
        teardownListeners();
        setupListeners();
        return START_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void teardownListeners() {
        if (userNotifRef != null && userListener != null) {
            userNotifRef.removeEventListener(userListener);
            userNotifRef = null;
            userListener = null;
        }
        if (globalNotifRef != null && globalListener != null) {
            globalNotifRef.removeEventListener(globalListener);
            globalNotifRef = null;
            globalListener = null;
        }
        if (orderListener != null) {
            orderListener.remove();
            orderListener = null;
        }
        if (promoListener != null) {
            promoListener.remove();
            promoListener = null;
        }
        if (configListener != null) {
            configListener.remove();
            configListener = null;
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        teardownListeners();
        synchronized (shownPushes) {
            shownPushes.clear();
        }
    }
}