package com.example.freshcart.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import com.example.freshcart.services.NotificationListenerService;

/**
 * BootReceiver ensures that the notification listener service is automatically
 * started when the device boots up or when the app package is updated.
 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) ||
            Intent.ACTION_MY_PACKAGE_REPLACED.equals(action) ||
            "android.intent.action.QUICKBOOT_POWERON".equals(action) ||
            "com.htc.intent.action.QUICKBOOT_POWERON".equals(action)) {
            
            try {
                com.example.freshcart.utils.FreshCartNotificationManager.INSTANCE.init(context.getApplicationContext());
            } catch (Exception ignored) {}
        }
    }
}