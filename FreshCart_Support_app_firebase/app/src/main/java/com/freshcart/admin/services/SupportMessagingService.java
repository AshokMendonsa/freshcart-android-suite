package com.freshcart.admin.services;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.freshcart.admin.R;
import com.freshcart.admin.ui.common.DashboardActivity;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/**
 * SupportMessagingService - handles incoming FCM push notifications for Admin/Vendor/Delivery staff.
 *
 * Notification types:
 * - new_order:        New order placed - alert vendor/admin
 * - order_assigned:   Order assigned to delivery partner - alert driver
 * - low_stock:        Inventory low stock alert - alert vendor/admin
 * - support_ticket:   New customer support ticket - alert admin
 * - general:          General notification
 */
public class SupportMessagingService extends FirebaseMessagingService {

    private static final String CHANNEL_ID_ORDERS   = "support_orders";
    private static final String CHANNEL_ID_DELIVERY = "support_delivery";
    private static final String CHANNEL_ID_STOCK    = "support_stock";
    private static final String CHANNEL_ID_GENERAL  = "support_general";

    @Override
    public void onNewToken(String token) {
        super.onNewToken(token);
        saveFcmToken(token);
    }

    @Override
    public void onMessageReceived(RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);

        String title   = "FreshCart Admin";
        String body    = "New notification";
        String type    = "general";
        String orderId = null;

        // Extract data payload
        if (remoteMessage.getData().size() > 0) {
            title   = remoteMessage.getData().getOrDefault("title", title);
            body    = remoteMessage.getData().getOrDefault("body", body);
            type    = remoteMessage.getData().getOrDefault("type", type);
            orderId = remoteMessage.getData().get("orderId");
        }

        if (remoteMessage.getNotification() != null) {
            if (remoteMessage.getNotification().getTitle() != null) {
                title = remoteMessage.getNotification().getTitle();
            }
            if (remoteMessage.getNotification().getBody() != null) {
                body = remoteMessage.getNotification().getBody();
            }
        }

        showNotification(title, body, type, orderId);
    }

    private void showNotification(String title, String body, String type, String orderId) {
        String channelId;
        Intent intent = new Intent(this, DashboardActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        switch (type) {
            case "new_order":
            case "order_status":
                channelId = CHANNEL_ID_ORDERS;
                intent.putExtra("open_section", "orders");
                if (orderId != null) intent.putExtra("orderId", orderId);
                break;
            case "order_assigned":
                channelId = CHANNEL_ID_DELIVERY;
                intent.putExtra("open_section", "delivery");
                if (orderId != null) intent.putExtra("orderId", orderId);
                break;
            case "low_stock":
                channelId = CHANNEL_ID_STOCK;
                intent.putExtra("open_section", "inventory");
                break;
            default:
                channelId = CHANNEL_ID_GENERAL;
                break;
        }

        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE
        );

        Uri soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, channelId)
                .setSmallIcon(R.drawable.app_icon)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setSound(soundUri)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body));

        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID_ORDERS, "Order Alerts", NotificationManager.IMPORTANCE_HIGH));
            manager.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID_DELIVERY, "Delivery Alerts", NotificationManager.IMPORTANCE_HIGH));
            manager.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID_STOCK, "Stock Alerts", NotificationManager.IMPORTANCE_DEFAULT));
            manager.createNotificationChannel(new NotificationChannel(
                    CHANNEL_ID_GENERAL, "General", NotificationManager.IMPORTANCE_DEFAULT));
        }

        manager.notify((int) System.currentTimeMillis(), builder.build());
    }

    private void saveFcmToken(String token) {
        com.google.firebase.auth.FirebaseUser user =
                com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            java.util.Map<String, Object> data = new java.util.HashMap<>();
            data.put("fcmToken", token);
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(user.getUid())
                    .set(data, com.google.firebase.firestore.SetOptions.merge());
        }
    }
}
