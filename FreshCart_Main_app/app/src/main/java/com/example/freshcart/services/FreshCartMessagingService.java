package com.example.freshcart.services;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import com.example.freshcart.R;
import com.example.freshcart.activities.HomeActivity;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/**
 * FreshCartMessagingService - handles incoming Firebase Cloud Messaging (FCM) push notifications.
 *
 * Notification types handled:
 * - order_status: Order status updated (e.g., Preparing, Dispatched, Delivered)
 * - flash_sale:   Flash sale started - opens Home tab
 * - promo_code:   New promo code available - opens Home tab
 * - general:      Generic app notification
 *
 * All notifications are shown in the "FreshCart" notification channel (Android 8+).
 */
public class FreshCartMessagingService extends FirebaseMessagingService {

    private static final String CHANNEL_ID_ORDERS  = "freshcart_orders";
    private static final String CHANNEL_ID_PROMOS  = "freshcart_promos";
    private static final String CHANNEL_ID_GENERAL = "freshcart_general";

    @Override
    public void onNewToken(String token) {
        super.onNewToken(token);
        // Save the new FCM token to Firestore for this user
        saveFcmTokenToFirestore(token);
    }

    @Override
    public void onMessageReceived(RemoteMessage remoteMessage) {
        super.onMessageReceived(remoteMessage);

        String title   = "FreshCart";
        String body    = "You have a new notification";
        String type    = "general";
        String orderId = null;

        // Extract data payload (preferred over notification payload for background delivery)
        if (remoteMessage.getData().size() > 0) {
            title   = remoteMessage.getData().getOrDefault("title", title);
            body    = remoteMessage.getData().getOrDefault("body", body);
            type    = remoteMessage.getData().getOrDefault("type", type);
            orderId = remoteMessage.getData().get("orderId");
        }

        // Also check notification payload (shown when app is in foreground)
        if (remoteMessage.getNotification() != null) {
            if (title.equals("FreshCart") && remoteMessage.getNotification().getTitle() != null) {
                title = remoteMessage.getNotification().getTitle();
            }
            if (remoteMessage.getNotification().getBody() != null) {
                body = remoteMessage.getNotification().getBody();
            }
        }

        // Build and show notification
        showNotification(title, body, type, orderId);
    }

    /**
     * Shows a styled notification with the appropriate channel and intent.
     */
    private void showNotification(String title, String body, String type, String orderId) {
        // Determine channel and tap action based on notification type
        String channelId;
        Intent intent;

        if ("order_status".equals(type) && orderId != null && !orderId.trim().isEmpty()) {
            channelId = CHANNEL_ID_ORDERS;
            intent = new Intent(this, com.example.freshcart.ui.order.KotlinOrderTrackingActivity.class);
            intent.putExtra("orderId", orderId.trim());
        } else {
            intent = new Intent(this, HomeActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            switch (type) {
                case "flash_sale":
                case "promo_code":
                    channelId = CHANNEL_ID_PROMOS;
                    intent.putExtra("open_tab", 0);
                    break;
                case "order_status":
                    channelId = CHANNEL_ID_ORDERS;
                    intent.putExtra("open_tab", 2);
                    break;
                default:
                    channelId = CHANNEL_ID_GENERAL;
                    intent.putExtra("open_tab", 0);
                    break;
            }
        }

        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                (int) System.currentTimeMillis(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        Uri defaultSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);

        NotificationCompat.Builder notificationBuilder = new NotificationCompat.Builder(this, channelId)
                .setSmallIcon(R.drawable.ic_grocery_logo)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .setSound(defaultSoundUri)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body));

        NotificationManager notificationManager =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);

        // Create notification channels for Android 8+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            createChannelIfNeeded(notificationManager, CHANNEL_ID_ORDERS, "Order Updates",
                    "Notifications for order status changes", NotificationManager.IMPORTANCE_HIGH);
            createChannelIfNeeded(notificationManager, CHANNEL_ID_PROMOS, "Promotions",
                    "Flash sales and promo code notifications", NotificationManager.IMPORTANCE_DEFAULT);
            createChannelIfNeeded(notificationManager, CHANNEL_ID_GENERAL, "General",
                    "General app notifications", NotificationManager.IMPORTANCE_DEFAULT);
        }

        int notificationId = (int) System.currentTimeMillis();
        notificationManager.notify(notificationId, notificationBuilder.build());
    }

    /**
     * Creates a notification channel if it doesn't already exist (Android 8+).
     */
    private void createChannelIfNeeded(NotificationManager manager, String id,
                                        String name, String description, int importance) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(id, name, importance);
            channel.setDescription(description);
            channel.enableLights(true);
            channel.enableVibration(true);
            manager.createNotificationChannel(channel);
        }
    }

    /**
     * Saves the FCM registration token to the current user's Firestore document.
     * Called when the token is refreshed or first generated.
     */
    private void saveFcmTokenToFirestore(String token) {
        com.google.firebase.auth.FirebaseUser user =
                com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if (user != null) {
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(user.getUid())
                    .update("fcmToken", token)
                    .addOnFailureListener(e -> {
                        // User document may not exist yet - use set with merge
                        java.util.Map<String, Object> tokenData = new java.util.HashMap<>();
                        tokenData.put("fcmToken", token);
                        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                                .collection("users")
                                .document(user.getUid())
                                .set(tokenData, com.google.firebase.firestore.SetOptions.merge());
                    });
        }
    }
}
