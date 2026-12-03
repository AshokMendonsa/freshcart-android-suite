package com.freshcart.admin.utils;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Data;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.google.firebase.firestore.FirebaseFirestore;

public class StatusSyncWorker extends Worker {

    private static final String TAG = "StatusSyncWorker";
    public static final String KEY_DRIVER_ID = "driver_id";
    public static final String KEY_STATUS = "driver_status";

    public StatusSyncWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        String driverId = getInputData().getString(KEY_DRIVER_ID);
        if (driverId == null) {
            driverId = "DP01";
        }
        String status = getInputData().getString(KEY_STATUS);
        if (status == null) {
            status = "available";
        }

        Log.d(TAG, "Executing periodic status sync for driver: " + driverId + " status: " + status);

        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            db.collection("deliveryPartners")
                    .document(driverId)
                    .update("currentStatus", status)
                    .addOnSuccessListener(aVoid -> Log.d(TAG, "Status synced successfully in background"))
                    .addOnFailureListener(e -> Log.e(TAG, "Failed to sync status in background: " + e.getMessage()));
            
            return Result.success();
        } catch (Exception e) {
            Log.e(TAG, "Error syncing driver status in background", e);
            return Result.retry();
        }
    }
}
