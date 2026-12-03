package com.freshcart.admin.ui.customer;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.freshcart.admin.R;
import com.freshcart.admin.data.FirebaseOperations;
import com.freshcart.admin.data.Order;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.List;
import com.freshcart.admin.ui.utils.ThemeUtils;

public class UserOrderHistoryActivity extends AppCompatActivity {

    private FirebaseFirestore db;
    private List<Order> userOrders = new ArrayList<>();
    private OrdersAdapter adapter;

    private SwipeRefreshLayout swipeRefresh;
    private RecyclerView rvOrders;
    private TextView tvCount;
    private TextView tvEmpty;

    private String targetUserId;
    private String targetUserName;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_user_order_history);
        ThemeUtils.applyTheme(this);

        db = FirebaseFirestore.getInstance();

        targetUserId = getIntent().getStringExtra("USER_ID");
        targetUserName = getIntent().getStringExtra("USER_NAME");

        swipeRefresh = findViewById(R.id.swipeRefreshUserOrders);
        rvOrders = findViewById(R.id.rvUserOrders);
        tvCount = findViewById(R.id.tvUserOrdersCount);
        tvEmpty = findViewById(R.id.tvUserOrdersEmpty);
        
        TextView tvTitle = findViewById(R.id.tvUserOrdersTitle);
        tvTitle.setText("History: " + (targetUserName != null ? targetUserName : "User"));

        findViewById(R.id.btnUserOrdersBack).setOnClickListener(v -> finish());

        rvOrders.setLayoutManager(new LinearLayoutManager(this));
        rvOrders.setHasFixedSize(false);
        adapter = new OrdersAdapter(userOrders);
        rvOrders.setAdapter(adapter);

        swipeRefresh.setOnRefreshListener(this::loadOrders);

        loadOrders();
    }

    private void loadOrders() {
        if (targetUserId == null) return;
        swipeRefresh.setRefreshing(true);
        tvCount.setText("Loading...");

        db.collection("orders")
                .whereEqualTo("guestId", targetUserId)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    userOrders.clear();
                    for (QueryDocumentSnapshot doc : querySnapshot) {
                        Order order = doc.toObject(Order.class);
                        if (order.getOrderId() == null) order.setOrderId(doc.getId());
                        userOrders.add(order);
                    }
                    
                    // Sort descending by date locally
                    userOrders.sort((o1, o2) -> Long.compare(o2.getTimestampPlaced(), o1.getTimestampPlaced()));

                    adapter.notifyDataSetChanged();
                    swipeRefresh.setRefreshing(false);
                    
                    tvCount.setText(userOrders.size() + " orders");

                    if (userOrders.isEmpty()) {
                        tvEmpty.setVisibility(View.VISIBLE);
                        rvOrders.setVisibility(View.GONE);
                    } else {
                        tvEmpty.setVisibility(View.GONE);
                        rvOrders.setVisibility(View.VISIBLE);
                    }
                })
                .addOnFailureListener(e -> {
                    swipeRefresh.setRefreshing(false);
                    tvCount.setText("Error");
                    Toast.makeText(this, "Failed to load: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private class OrdersAdapter extends RecyclerView.Adapter<OrdersAdapter.OrderViewHolder> {
        private final List<Order> list;

        OrdersAdapter(List<Order> list) {
            this.list = list;
        }

        @NonNull
        @Override
        public OrderViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.list_item_admin_order_row, parent, false);
            return new OrderViewHolder(v);
        }

        @Override
        public void onBindViewHolder(@NonNull OrderViewHolder holder, int position) {
            Order order = list.get(position);
            holder.tvOrderId.setText("#" + order.getOrderId());
            holder.tvAmount.setText(com.freshcart.admin.utils.CurrencyUtils.formatRupee(order.getTotalPrice()));
            holder.tvGuest.setText("Guest: " + (order.getGuestName() != null ? order.getGuestName() : order.getGuestId()));
            
            holder.btnAssignDriver.setVisibility(View.GONE);
            holder.btnAdvance.setVisibility(View.GONE);
            holder.btnCancel.setVisibility(View.GONE);
            holder.btnReorder.setVisibility(View.GONE);

            String status = order.getStatus() != null ? order.getStatus().toLowerCase() : "ordered";
            holder.tvStatus.setText(status.replace("_", " ").toUpperCase());

            int statusColor;
            switch (status) {
                case "ordered":          statusColor = 0xFF6366F1; break;
                case "preparing":        statusColor = 0xFFF59E0B; break;
                case "ready_for_pickup": statusColor = 0xFF3B82F6; break;
                case "out_for_delivery": statusColor = 0xFF8B5CF6; break;
                case "delivered":        statusColor = 0xFF10B981; break;
                case "cancelled":        statusColor = 0xFFEF4444; break;
                default:                 statusColor = 0xFF6B7280; break;
            }
            holder.tvStatus.setBackgroundTintList(android.content.res.ColorStateList.valueOf(statusColor));
            holder.tvStatus.setTextColor(0xFFFFFFFF);
        }

        @Override
        public int getItemCount() {
            return list.size();
        }

        class OrderViewHolder extends RecyclerView.ViewHolder {
            TextView tvOrderId, tvAmount, tvStatus, tvGuest, tvDriver, btnAssignDriver;
            Button btnCancel, btnAdvance, btnReorder;

            OrderViewHolder(@NonNull View itemView) {
                super(itemView);
                tvOrderId       = itemView.findViewById(R.id.tvRowOrderId);
                tvAmount        = itemView.findViewById(R.id.tvRowAmount);
                tvStatus        = itemView.findViewById(R.id.tvRowStatus);
                tvGuest      = itemView.findViewById(R.id.tvRowGuest);
                tvDriver        = itemView.findViewById(R.id.tvRowDriver);
                btnAssignDriver = itemView.findViewById(R.id.btnRowAssignDriver);
                btnCancel       = itemView.findViewById(R.id.btnRowCancel);
                btnAdvance      = itemView.findViewById(R.id.btnRowForceStatus);
                btnReorder      = itemView.findViewById(R.id.btnRowReorder);
            }
        }
    }
}
