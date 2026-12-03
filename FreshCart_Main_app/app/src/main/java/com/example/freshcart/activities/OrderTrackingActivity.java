package com.example.freshcart.activities;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

import com.example.freshcart.R;
import com.example.freshcart.firebase.OrderRepository;
import com.example.freshcart.models.Order;
import com.google.firebase.firestore.ListenerRegistration;

public class OrderTrackingActivity extends AppCompatActivity {

    private TextView txtStatus, txtEta, txtOrderId, txtDriverName;
    private ProgressBar progressTrack;
    private ImageView btnBack;

    private ListenerRegistration orderListener;
    private String orderId;

    // Fallback simulation parameters
    private int currentStage = 0;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private static final String[] STAGES     = {"Order Confirmed", "Being Packed", "On the Way", "Delivered!"};
    private static final String[] ETAS       = {"ETA: 35 mins",   "ETA: 25 mins", "ETA: 15 mins", "Delivered"};
    private static final int[]    PROGRESSES = {15,               40,              75,             100};

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            org.osmdroid.config.Configuration.getInstance().setUserAgentValue("FreshCart-App-CustomerDelivery/2.1 (contact: support@freshcart.com; Android OS)");
        } catch (Exception ignored) {}
        setContentView(R.layout.activity_order_tracking);
        // Header cart button - navigate to unified cart tab
        View btnHeaderCart = findViewById(R.id.btnHeaderCart);
        if (btnHeaderCart != null) {
            btnHeaderCart.setOnClickListener(v -> com.example.freshcart.utils.NavigationUtils.openCartTab(this));
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        txtStatus    = findViewById(R.id.txtTrackStatus);
        txtEta       = findViewById(R.id.txtTrackEta);
        txtOrderId   = findViewById(R.id.txtTrackOrderId);
        txtDriverName= findViewById(R.id.txtDriverName);
        if(txtDriverName != null) txtDriverName.setText("Tracking information available.");
        progressTrack= findViewById(R.id.progressTrack);
        btnBack      = findViewById(R.id.btnTrackBack);

        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        orderId = getIntent().getStringExtra("orderId");

        if (orderId != null && !orderId.isEmpty()) {
            txtOrderId.setText("Order #" + orderId);
            txtDriverName.setText("Rahul Kumar  |  Rating: 4.8");
            listenToRealtimeOrderUpdates();
        } else {
            txtOrderId.setText("Order #FC-" + (10000 + (int)(Math.random() * 89999)));
            txtDriverName.setText("Rahul Kumar  |  Rating: 4.8");
            updateStageUI();
            scheduleNextStage();
        }
    }

    private void listenToRealtimeOrderUpdates() {
        orderListener = OrderRepository.listenToOrder(orderId, order -> {
            if (order != null) {
                bindOrderState(order);
            }
        });
    }

    private void bindOrderState(Order order) {
        String status = order.getOrderStatus() != null ? order.getOrderStatus().toLowerCase() : "placed";

        switch (status) {
            case "placed":
            case "ordered":
                txtStatus.setText("Order Placed");
                txtEta.setText("ETA: 35 mins");
                progressTrack.setProgress(20);
                break;

            case "preparing":
            case "accepted":
                txtStatus.setText("Being Packed & Prepared");
                txtEta.setText("ETA: 20 mins");
                progressTrack.setProgress(50);
                break;

            case "out_for_delivery":
            case "picked_up":
                txtStatus.setText("Out for Delivery");
                txtEta.setText("ETA: 10 mins");
                progressTrack.setProgress(80);
                break;

            case "delivered":
            case "completed":
                txtStatus.setText("Delivered!");
                txtEta.setText("Order Delivered");
                progressTrack.setProgress(100);
                break;

            default:
                txtStatus.setText("Status: " + status);
                txtEta.setText("Updating...");
                progressTrack.setProgress(50);
                break;
        }
    }

    private void updateStageUI() {
        if (txtStatus  != null) txtStatus.setText(STAGES[currentStage]);
        if (txtEta     != null) txtEta.setText(ETAS[currentStage]);
        if (progressTrack != null) progressTrack.setProgress(PROGRESSES[currentStage]);
    }

    private void scheduleNextStage() {
        if (currentStage < STAGES.length - 1) {
            handler.postDelayed(() -> {
                currentStage++;
                updateStageUI();
                scheduleNextStage();
            }, 3000);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (orderListener != null) {
            orderListener.remove();
        }
        handler.removeCallbacksAndMessages(null);
    }
}
