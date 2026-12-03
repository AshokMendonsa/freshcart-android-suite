package com.freshcart.admin.ui.common;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

import com.freshcart.admin.R;
import com.freshcart.admin.ui.auth.LoginActivity;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

public class MaintenanceNoticeActivity extends AppCompatActivity {

    private TextView tvTimeRemaining;
    private FirebaseFirestore db;
    private ListenerRegistration listener;
    private Handler handler;
    private Runnable timerRunnable;
    private long maintenanceEndTime = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_maintenance_notice);

        tvTimeRemaining = findViewById(R.id.tvTimeRemaining);
        db = FirebaseFirestore.getInstance();
        handler = new Handler(Looper.getMainLooper());

        timerRunnable = new Runnable() {
            @Override
            public void run() {
                updateTimerUI();
                handler.postDelayed(this, 60000); // Update every minute
            }
        };

        listenToMaintenanceStatus();
    }

    private void listenToMaintenanceStatus() {
        listener = db.collection("config").document("app_settings")
                .addSnapshotListener((snapshot, e) -> {
                    if (e != null || snapshot == null || !snapshot.exists()) return;

                    Boolean isMaintenance = snapshot.getBoolean("maintenanceMode");
                    if (isMaintenance == null || !isMaintenance) {
                        // Maintenance ended!
                        Intent intent = new Intent(MaintenanceNoticeActivity.this, LoginActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                        finish();
                        return;
                    }

                    Long endTime = snapshot.getLong("maintenanceEndTime");
                    if (endTime != null) {
                        maintenanceEndTime = endTime;
                        updateTimerUI();
                    } else {
                        tvTimeRemaining.setText("TBD");
                    }
                });
    }

    private void updateTimerUI() {
        if (maintenanceEndTime == 0) {
            tvTimeRemaining.setText("TBD");
            return;
        }

        long currentTime = System.currentTimeMillis();
        long diff = maintenanceEndTime - currentTime;

        if (diff <= 0) {
            tvTimeRemaining.setText("Almost done...");
        } else {
            long hours = diff / 3600000;
            long minutes = (diff % 3600000) / 60000;
            
            if (hours > 24) {
                long days = hours / 24;
                long remHours = hours % 24;
                tvTimeRemaining.setText(days + "d " + remHours + "h");
            } else if (hours > 0) {
                tvTimeRemaining.setText(hours + "h " + minutes + "m");
            } else {
                tvTimeRemaining.setText(minutes + "m");
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(timerRunnable);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(timerRunnable);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (listener != null) {
            listener.remove();
        }
        handler.removeCallbacks(timerRunnable);
    }
}
