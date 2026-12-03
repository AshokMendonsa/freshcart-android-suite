package com.example.freshcart.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.freshcart.R;
import com.example.freshcart.adapters.OrderHistoryAdapter;
import com.example.freshcart.firebase.FirebaseManager;
import com.example.freshcart.firebase.OrderRepository;
import com.example.freshcart.models.Order;
import com.example.freshcart.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;

public class OrderHistoryActivity extends AppCompatActivity implements OrderHistoryAdapter.OrderInteractionListener {

    private ImageView btnBack;
    private RecyclerView rvOrderHistory;
    private ProgressBar progressOrderHistory;
    private View txtOrderHistoryEmpty;

    private List<Order> orderList = new ArrayList<>();
    private OrderHistoryAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_order_history);
        // Header cart button - navigate to unified cart tab
        View btnHeaderCart = findViewById(R.id.btnHeaderCart);
        if (btnHeaderCart != null) {
            btnHeaderCart.setOnClickListener(v -> com.example.freshcart.utils.NavigationUtils.openCartTab(this));
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        btnBack = findViewById(R.id.btnOrderHistoryBack);
        rvOrderHistory = findViewById(R.id.rvOrderHistory);
        progressOrderHistory = findViewById(R.id.progressOrderHistory);
        txtOrderHistoryEmpty = findViewById(R.id.txtOrderHistoryEmpty);

        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        rvOrderHistory.setLayoutManager(new LinearLayoutManager(this));
        adapter = new OrderHistoryAdapter(orderList, this);
        rvOrderHistory.setAdapter(adapter);

        loadOrders();
    }

    private void loadOrders() {
        SessionManager session = new SessionManager(this);
        String uid = session.getFirebaseUid();
        if (uid.isEmpty()) {
            uid = FirebaseManager.getInstance().getCurrentUid();
        }

        if (uid == null || uid.isEmpty()) {
            txtOrderHistoryEmpty.setVisibility(View.VISIBLE);
            return;
        }

        progressOrderHistory.setVisibility(View.VISIBLE);

        OrderRepository.getUserOrders(uid, orders -> {
            progressOrderHistory.setVisibility(View.GONE);
            orderList.clear();
            if (orders != null && !orders.isEmpty()) {
                orderList.addAll(orders);
                txtOrderHistoryEmpty.setVisibility(View.GONE);
                rvOrderHistory.setVisibility(View.VISIBLE);
            } else {
                txtOrderHistoryEmpty.setVisibility(View.VISIBLE);
                rvOrderHistory.setVisibility(View.GONE);
            }
            adapter.notifyDataSetChanged();
        });
    }

    @Override
    public void onTrackClick(Order order) {
        Intent intent = new Intent(this, OrderTrackingActivity.class);
        intent.putExtra("orderId", order.getOrderId());
        startActivity(intent);
    }
}
