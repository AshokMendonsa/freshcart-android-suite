package com.freshcart.admin.ui.common;

import android.os.Bundle;
import androidx.core.content.ContextCompat;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.freshcart.admin.R;
import com.freshcart.admin.data.DeliveryAddress;
import com.freshcart.admin.data.Order;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * CreateOrderActivity - Admin tool to compose and dispatch a demo order.
 *
 * Lets the admin:
 *  1. Pick an existing guest account
 *  2. Pick one or more inventory products
 *  3. Pick a delivery driver
 *  4. Enter source and destination addresses
 *  5. Submit → writes the order to Firestore under the "orders" collection
 *
 * Also exposes a "Delete Mock Orders" button that batch-deletes all
 * Firestore orders whose ID starts with "FC-ORD-" (the seeder prefix).
 */
public class CreateOrderActivity extends AppCompatActivity {

    private FirebaseFirestore db;

    // UI references
    private androidx.swiperefreshlayout.widget.SwipeRefreshLayout swipeRefresh;
    private TextView tvSelectedGuest;
    private TextView tvSelectedDriver;
    private TextView tvSelectedProducts;
    private TextView tvOrderTotal;
    private EditText etSourceAddress;
    private EditText etDestinationAddress;
    private EditText etOrderNotes;
    private Button  btnAddProduct;
    private Button  btnSubmit;
    private Button  btnDeleteMock;

    // Data lists loaded from Firestore
    private final List<Map<String, Object>> guests       = new ArrayList<>();
    private final List<Map<String, Object>> drivers         = new ArrayList<>();
    private final List<Map<String, Object>> inventoryItems  = new ArrayList<>();

    // Currently selected state
    private String selectedGuestId   = null;
    private String selectedGuestName = null;
    private String selectedDriverId     = null;
    private String selectedDriverName   = null;

    // Selected products: {name, price, inventoryId}
    private final List<Map<String, Object>> selectedProducts = new ArrayList<>();

    // Multi-select state for product dialog
    private boolean[] productChecked;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_create_order);

        db = FirebaseFirestore.getInstance();

        swipeRefresh       = findViewById(R.id.swipeRefreshCreateOrder);
        tvSelectedGuest = findViewById(R.id.tvSelectedGuest);
        tvSelectedDriver   = findViewById(R.id.tvSelectedDriver);
        tvSelectedProducts = findViewById(R.id.tvSelectedProducts);
        tvOrderTotal       = findViewById(R.id.tvOrderTotal);
        etSourceAddress    = findViewById(R.id.etSourceAddress);
        etDestinationAddress = findViewById(R.id.etDestinationAddress);
        etOrderNotes       = findViewById(R.id.etOrderNotes);
        btnAddProduct      = findViewById(R.id.btnAddProduct);
        btnSubmit          = findViewById(R.id.btnCreateOrderSubmit);
        btnDeleteMock      = findViewById(R.id.btnDeleteMockOrders);

        findViewById(R.id.btnCreateOrderBack).setOnClickListener(v -> finish());

        swipeRefresh.setOnRefreshListener(this::loadAllData);

        tvSelectedGuest.setOnClickListener(v -> showGuestPicker());
        tvSelectedDriver.setOnClickListener(v -> showDriverPicker());
        btnAddProduct.setOnClickListener(v -> showProductPicker());
        btnSubmit.setOnClickListener(v -> submitOrder());
        btnDeleteMock.setOnClickListener(v -> confirmDeleteMockOrders());

        loadAllData();
    }

    // Data Loading

    private void loadAllData() {
        swipeRefresh.setRefreshing(true);
        guests.clear();
        drivers.clear();
        inventoryItems.clear();

        // Load users
        db.collection("users").limit(200).get().addOnSuccessListener(userDocs -> {
            for (QueryDocumentSnapshot doc : userDocs) {
                String role = doc.getString("role");
                String name = doc.getString("name");
                if (name == null) continue;
                Map<String, Object> u = new HashMap<>(doc.getData());
                u.put("userId", doc.getId());
                if ("guest".equalsIgnoreCase(role)) guests.add(u);
                else if ("delivery".equalsIgnoreCase(role)) drivers.add(u);
            }

            // Load inventory
            db.collection("products").get().addOnSuccessListener(invDocs -> {
                for (QueryDocumentSnapshot doc : invDocs) {
                    String itemName = doc.getString("itemName");
                    if (itemName == null) itemName = doc.getString("productName");
                    if (itemName == null) continue;
                    Map<String, Object> item = new HashMap<>();
                    item.put("inventoryId", doc.getId());
                    item.put("name", itemName);
                    Double price = doc.getDouble("unitPrice");
                    item.put("price", price != null ? price : 0.0);
                    inventoryItems.add(item);
                }
                productChecked = new boolean[inventoryItems.size()];
                swipeRefresh.setRefreshing(false);
                Toast.makeText(this,
                        guests.size() + " guests, " + drivers.size() + " drivers, " +
                        inventoryItems.size() + " products loaded.", Toast.LENGTH_SHORT).show();
            }).addOnFailureListener(e -> {
                swipeRefresh.setRefreshing(false);
                Toast.makeText(this, "Failed to load inventory: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });

        }).addOnFailureListener(e -> {
            swipeRefresh.setRefreshing(false);
            Toast.makeText(this, "Failed to load users: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        });
    }

    // Pickers

    private void showGuestPicker() {
        if (guests.isEmpty()) {
            Toast.makeText(this, "No guest accounts found. Pull down to refresh.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[guests.size()];
        for (int i = 0; i < guests.size(); i++) {
            String name  = (String) guests.get(i).get("name");
            String email = (String) guests.get(i).get("email");
            names[i] = name + (email != null ? "\n" + email : "");
        }
        new AlertDialog.Builder(this)
                .setTitle("Select Guest")
                .setItems(names, (dialog, which) -> {
                    selectedGuestId   = (String) guests.get(which).get("userId");
                    selectedGuestName = (String) guests.get(which).get("name");
                    tvSelectedGuest.setText("👤  " + selectedGuestName);
                    tvSelectedGuest.setTextColor(ContextCompat.getColor(this, R.color.text_primary));

                    // Pre-fill destination address with the guest's stored address if available
                    Object addr = guests.get(which).get("address");
                    if (addr != null && etDestinationAddress.getText().toString().isEmpty()) {
                        etDestinationAddress.setText(addr.toString());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showDriverPicker() {
        if (drivers.isEmpty()) {
            Toast.makeText(this, "No delivery drivers found. Pull down to refresh.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[drivers.size()];
        for (int i = 0; i < drivers.size(); i++) {
            String name  = (String) drivers.get(i).get("name");
            String email = (String) drivers.get(i).get("email");
            names[i] = name + (email != null ? "\n" + email : "");
        }
        new AlertDialog.Builder(this)
                .setTitle("Select Delivery Driver")
                .setItems(names, (dialog, which) -> {
                    selectedDriverId   = (String) drivers.get(which).get("userId");
                    selectedDriverName = (String) drivers.get(which).get("name");
                    tvSelectedDriver.setText("🚗  " + selectedDriverName);
                    tvSelectedDriver.setTextColor(ContextCompat.getColor(this, R.color.text_primary));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showProductPicker() {
        if (inventoryItems.isEmpty()) {
            Toast.makeText(this, "No products in inventory. Pull down to refresh.", Toast.LENGTH_SHORT).show();
            return;
        }

        // Rebuild check array preserving previous selections
        if (productChecked == null || productChecked.length != inventoryItems.size()) {
            productChecked = new boolean[inventoryItems.size()];
        }
        // Mark items already in selectedProducts
        for (int i = 0; i < inventoryItems.size(); i++) {
            String id = (String) inventoryItems.get(i).get("inventoryId");
            productChecked[i] = false;
            for (Map<String, Object> sel : selectedProducts) {
                if (id.equals(sel.get("inventoryId"))) { productChecked[i] = true; break; }
            }
        }

        String[] labels = new String[inventoryItems.size()];
        for (int i = 0; i < inventoryItems.size(); i++) {
            String name  = (String) inventoryItems.get(i).get("name");
            double price = (double) inventoryItems.get(i).get("price");
            labels[i] = name + "  —  ₹" + String.format("%.2f", price);
        }

        boolean[] tempCheck = productChecked.clone();

        new AlertDialog.Builder(this)
                .setTitle("Select Products")
                .setMultiChoiceItems(labels, tempCheck, (dialog, which, isChecked) -> tempCheck[which] = isChecked)
                .setPositiveButton("Done", (dialog, w) -> {
                    productChecked = tempCheck;
                    selectedProducts.clear();
                    for (int i = 0; i < inventoryItems.size(); i++) {
                        if (productChecked[i]) selectedProducts.add(inventoryItems.get(i));
                    }
                    refreshProductSummary();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void refreshProductSummary() {
        if (selectedProducts.isEmpty()) {
            tvSelectedProducts.setText("No products selected yet.");
            tvOrderTotal.setText("₹0.00");
            return;
        }
        StringBuilder sb = new StringBuilder();
        double total = 0;
        for (Map<String, Object> p : selectedProducts) {
            double price = (double) p.get("price");
            sb.append("• ").append(p.get("name")).append("  ₹").append(String.format("%.2f", price)).append("\n");
            total += price;
        }
        tvSelectedProducts.setText(sb.toString().trim());
        tvOrderTotal.setText(String.format("₹%.2f", total));
    }

    // Submit

    private void submitOrder() {
        // Validate
        if (selectedGuestId == null) {
            Toast.makeText(this, "Please select a guest.", Toast.LENGTH_SHORT).show(); return;
        }
        if (selectedProducts.isEmpty()) {
            Toast.makeText(this, "Please add at least one product.", Toast.LENGTH_SHORT).show(); return;
        }
        if (etSourceAddress.getText().toString().trim().isEmpty()) {
            Toast.makeText(this, "Please enter a source address.", Toast.LENGTH_SHORT).show(); return;
        }
        if (etDestinationAddress.getText().toString().trim().isEmpty()) {
            Toast.makeText(this, "Please enter a destination address.", Toast.LENGTH_SHORT).show(); return;
        }

        btnSubmit.setEnabled(false);
        btnSubmit.setText("Creating…");

        // Build order data
        String orderId = "FC-DEMO-" + (int)(Math.random() * 900000 + 100000);
        String deliveryOtp = String.valueOf((int)(Math.random() * 9000 + 1000));
        double total = 0;
        List<String> itemNames = new ArrayList<>();
        for (Map<String, Object> p : selectedProducts) {
            itemNames.add((String) p.get("name"));
            total += (double) p.get("price");
        }

        DeliveryAddress destAddr = new DeliveryAddress();
        destAddr.setAddressLine(etDestinationAddress.getText().toString().trim());

        Map<String, Object> orderData = new HashMap<>();
        orderData.put("orderId",          orderId);
        orderData.put("deliveryOtp",      deliveryOtp);
        orderData.put("guestId",       selectedGuestId);
        orderData.put("userId",           selectedGuestId);
        orderData.put("guestName",     selectedGuestName);
        orderData.put("deliveryDriverId", selectedDriverId != null ? selectedDriverId : "");
        orderData.put("deliveryPartnerId",selectedDriverId != null ? selectedDriverId : "");
        orderData.put("items",            itemNames);
        orderData.put("status",           "confirmed");
        orderData.put("orderStatus",      "confirmed");
        orderData.put("paymentStatus",    "demo");
        orderData.put("totalPrice",       total);
        orderData.put("totalAmount",      total);
        orderData.put("sourceAddress",    etSourceAddress.getText().toString().trim());
        orderData.put("deliveryAddress",  Map.of("addressLine", etDestinationAddress.getText().toString().trim()));
        orderData.put("notes",            etOrderNotes.getText().toString().trim());
        orderData.put("timestampPlaced",  System.currentTimeMillis());
        orderData.put("timestampAccepted",System.currentTimeMillis());
        orderData.put("isDemo",           true);

        db.collection("orders").document(orderId)
                .set(orderData)
                .addOnSuccessListener(aVoid -> {
                    btnSubmit.setEnabled(true);
                    btnSubmit.setText("✓  Create Order");
                    Toast.makeText(this,
                            "Order " + orderId + " created successfully!", Toast.LENGTH_LONG).show();

                    // Reset form
                    selectedGuestId = null; selectedGuestName = null;
                    selectedDriverId   = null; selectedDriverName   = null;
                    selectedProducts.clear();
                    if (productChecked != null) productChecked = new boolean[inventoryItems.size()];
                    tvSelectedGuest.setText("Tap to select guest…");
                    tvSelectedDriver.setText("Tap to select delivery driver…");
                    tvSelectedProducts.setText("No products selected yet.");
                    tvOrderTotal.setText("₹0.00");
                    etSourceAddress.setText("");
                    etDestinationAddress.setText("");
                    etOrderNotes.setText("");
                })
                .addOnFailureListener(e -> {
                    btnSubmit.setEnabled(true);
                    btnSubmit.setText("✓  Create Order");
                    Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
    }

    // Delete Mock Orders

    private void confirmDeleteMockOrders() {
        new AlertDialog.Builder(this)
                .setTitle("⚠️ Delete Mock Orders")
                .setMessage("This will permanently delete all orders whose ID starts with \"FC-ORD-\" (the seeder prefix). " +
                        "Demo orders (FC-DEMO-) and manually created orders will NOT be affected.\n\nProceed?")
                .setPositiveButton("Yes, Delete", (d, w) -> deleteMockOrders())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteMockOrders() {
        btnDeleteMock.setEnabled(false);
        btnDeleteMock.setText("Deleting…");

        db.collection("orders").limit(500).get().addOnSuccessListener(queryDocs -> {
            List<QueryDocumentSnapshot> toDelete = new ArrayList<>();
            for (QueryDocumentSnapshot doc : queryDocs) {
                String docId = doc.getId();
                // Also check orderId field in case it differs from doc ID
                String orderId = doc.getString("orderId");
                boolean isMock = docId.startsWith("FC-ORD-") ||
                        (orderId != null && orderId.startsWith("FC-ORD-"));
                if (isMock) toDelete.add(doc);
            }

            if (toDelete.isEmpty()) {
                btnDeleteMock.setEnabled(true);
                btnDeleteMock.setText("🗑️  Delete All Mock Orders (FC-ORD-*)");
                Toast.makeText(this, "No mock orders found to delete.", Toast.LENGTH_SHORT).show();
                return;
            }

            // Batch delete in chunks of 450 (Firestore limit is 500/batch)
            final int CHUNK = 450;
            int deleted = 0;
            WriteBatch batch = db.batch();
            int opCount = 0;

            for (QueryDocumentSnapshot doc : toDelete) {
                batch.delete(doc.getReference());
                opCount++;
                deleted++;
                if (opCount >= CHUNK) {
                    batch.commit();
                    batch = db.batch();
                    opCount = 0;
                }
            }

            final int finalDeleted = deleted;
            final WriteBatch finalBatch = batch;

            finalBatch.commit().addOnSuccessListener(aVoid -> {
                btnDeleteMock.setEnabled(true);
                btnDeleteMock.setText("Delete All Mock Orders (FC-ORD-*)");
                Toast.makeText(this,
                        "Deleted " + finalDeleted + " mock orders.", Toast.LENGTH_LONG).show();
            }).addOnFailureListener(e -> {
                btnDeleteMock.setEnabled(true);
                btnDeleteMock.setText("Delete All Mock Orders (FC-ORD-*)");
                Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });

        }).addOnFailureListener(e -> {
            btnDeleteMock.setEnabled(true);
            btnDeleteMock.setText("Delete All Mock Orders (FC-ORD-*)");
            Toast.makeText(this, "Failed to fetch orders: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        });
    }
}
