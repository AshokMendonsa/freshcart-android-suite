package com.example.freshcart.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.freshcart.R;
import com.example.freshcart.adapters.CartAdapter;
import com.example.freshcart.adapters.SavedForLaterAdapter;
import com.example.freshcart.models.CartItem;
import com.example.freshcart.utils.SessionManager;

import com.google.android.material.tabs.TabLayout;

import com.example.freshcart.adapters.RecommendedAdapter;

import com.example.freshcart.adapters.OrderHistoryAdapter;
import com.example.freshcart.models.Order;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;


import com.example.freshcart.ui.order.KotlinOrderTrackingActivity;

import com.example.freshcart.models.Product;

import java.util.ArrayList;
import java.util.List;

/**
 * CartActivity handles the shopping cart UI: displays items in the active cart,
 * displays saved for later items, calculates totals, validates discount coupons,
 * and handles navigation to the checkout screen.
 */
public class CartActivity extends AppCompatActivity implements 
        CartAdapter.CartInteractionListener, 
        SavedForLaterAdapter.SavedInteractionListener {

    // UI Elements
    private View btnBack, btnShopNow, btnCheckout, btnApplyCoupon;
    private View layoutEmptyCart, scrollCartContent, layoutSavedForLater, layoutBottomBar;
    private TextView txtItemCountHeader, txtSubtotal, txtDelivery, txtDiscount, txtOrderTotal, txtBottomTotal, txtCouponStatus;
    private EditText etCoupon;

    private TabLayout tabLayoutCart;
    private RecyclerView rvMyOrders;
    private OrderHistoryAdapter orderAdapter;
    private List<Order> ordersList = new ArrayList<>();

    private RecyclerView rvRecommendations;
    private RecommendedAdapter recommendedAdapter;
    private List<Product> recommendedList = new ArrayList<>();


    
    // Lists & Adapters
    private List<CartItem> cartList = new ArrayList<>();
    private List<CartItem> savedList = new ArrayList<>();
    private CartAdapter cartAdapter;
    private SavedForLaterAdapter savedAdapter;

    // Coupon calculation
    private boolean isCouponApplied = false;
    private double discountPercentage = 0.0;
    private String appliedCouponCode = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cart);

        // Make Status Bar Icons Dark
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            );
        }

        initializeViews();
        setupCartData();
        setupRecyclerViews();
        setupOrdersRecyclerView();
        setupRecommendations();
        updateBillingSummary();
        setupListeners();
    }

    /**
     * Finds and initializes layout views.
     */
    private void initializeViews() {
        btnBack = findViewById(R.id.btnBack);
        btnShopNow = findViewById(R.id.btnShopNow);
        btnCheckout = findViewById(R.id.btnCheckout);
        btnApplyCoupon = findViewById(R.id.btnApplyCoupon);

        layoutEmptyCart = findViewById(R.id.layoutEmptyCart);
        scrollCartContent = findViewById(R.id.scrollCartContent);
        layoutSavedForLater = findViewById(R.id.layoutSavedForLater);
        layoutBottomBar = findViewById(R.id.layoutBottomBar);

        txtItemCountHeader = findViewById(R.id.txtItemCountHeader);
        txtSubtotal = findViewById(R.id.txtSubtotal);
        txtDelivery = findViewById(R.id.txtDelivery);
        txtDiscount = findViewById(R.id.txtDiscount);
        txtOrderTotal = findViewById(R.id.txtOrderTotal);
        txtBottomTotal = findViewById(R.id.txtBottomTotal);
        txtCouponStatus = findViewById(R.id.txtCouponStatus);

        
        etCoupon = findViewById(R.id.etCoupon);
        // tabLayoutCart = findViewById(R.id.tabLayoutCart);
        
        rvMyOrders = findViewById(R.id.rvMyOrders);
        // rvRecommendations = findViewById(R.id.rvRecommendations);


    }

    private void setupCartData() {
        cartList.clear();
        savedList.clear();
        
        cartList.addAll(com.example.freshcart.utils.CartManager.getCartItems(this, false));
        savedList.addAll(com.example.freshcart.utils.CartManager.getCartItems(this, true));
    }

    /**
     * Configures the layout managers and adapters for the RecyclerViews.
     */
    
    
    private void setupRecommendations() {
        /*
        rvRecommendations.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        recommendedAdapter = new RecommendedAdapter(recommendedList, product -> {
            Intent intent = new Intent(CartActivity.this, com.example.freshcart.ui.catalog.KotlinProductDetailsActivity.class);
            intent.putExtra("product", product);
            startActivity(intent);
        });
        rvRecommendations.setAdapter(recommendedAdapter);
        */
        
        // Fetch recommendations
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("products").limit(5).get().addOnSuccessListener(queryDocumentSnapshots -> {
            recommendedList.clear();
            for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                Product p = doc.toObject(Product.class);
                p.setId(doc.getId());
                recommendedList.add(p);
            }
            if (recommendedAdapter != null) {
                recommendedAdapter.notifyDataSetChanged();
            }
        });
    }

    private void setupOrdersRecyclerView() {
        rvMyOrders.setLayoutManager(new LinearLayoutManager(this));
                orderAdapter = new OrderHistoryAdapter(ordersList, order -> {
            Intent intent = new Intent(CartActivity.this, KotlinOrderTrackingActivity.class);
            intent.putExtra("ORDER_ID", order.getOrderId());
            startActivity(intent);
        });
        rvMyOrders.setAdapter(orderAdapter);
    }

    private void fetchOrders() {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("orders").orderBy("timestampPlaced", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(50)
            .get().addOnSuccessListener(queryDocumentSnapshots -> {
                ordersList.clear();
                for (QueryDocumentSnapshot doc : queryDocumentSnapshots) {
                    Order order = doc.toObject(Order.class);
                    order.setOrderId(doc.getId());
                    ordersList.add(order);
                }
                orderAdapter.notifyDataSetChanged();
            });
    }

    private void setupRecyclerViews() {
        // Active Cart Recycler
        RecyclerView rvCartItems = findViewById(R.id.rvCartItems);
        rvCartItems.setLayoutManager(new LinearLayoutManager(this));
        cartAdapter = new CartAdapter(cartList, this);
        rvCartItems.setAdapter(cartAdapter);

        // Saved for Later Recycler
        RecyclerView rvSavedItems = findViewById(R.id.rvSavedItems);
        rvSavedItems.setLayoutManager(new LinearLayoutManager(this));
        savedAdapter = new SavedForLaterAdapter(savedList, this);
        rvSavedItems.setAdapter(savedAdapter);
    }

    /**
     * Binds click events to the views.
     */
    
    private void setupListeners() {
        /*
        tabLayoutCart.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (tab.getPosition() == 0) {
                    // Show cart
                    scrollCartContent.setVisibility(View.VISIBLE);
                    layoutBottomBar.setVisibility(View.VISIBLE);
                    rvMyOrders.setVisibility(View.GONE);
                    if (cartList.isEmpty()) {
                        layoutEmptyCart.setVisibility(View.VISIBLE);
                        scrollCartContent.setVisibility(View.GONE);
                        layoutBottomBar.setVisibility(View.GONE);
                    }
                } else {
                    // Show orders
                    scrollCartContent.setVisibility(View.GONE);
                    layoutBottomBar.setVisibility(View.GONE);
                    layoutEmptyCart.setVisibility(View.GONE);
                    rvMyOrders.setVisibility(View.VISIBLE);
                    loadOrders();
                }
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });
        */

        // Header back navigation
        btnBack.setOnClickListener(v -> finish());

        // Empty state redirect button
        btnShopNow.setOnClickListener(v -> finish());

        // Coupon code application button
        btnApplyCoupon.setOnClickListener(v -> {
            String code = etCoupon.getText().toString().trim().toUpperCase();
            if (code.isEmpty()) {
                Toast.makeText(this, "Please enter a coupon code", Toast.LENGTH_SHORT).show();
                return;
            }
            applyCoupon(code);
        });

        // Checkout button: proceeds to the checkout page
        btnCheckout.setOnClickListener(v -> {
            if (cartList.isEmpty()) {
                Toast.makeText(this, "Your cart is empty", Toast.LENGTH_SHORT).show();
                return;
            }

            // Navigate to CheckoutActivity passing the pricing parameters
            double subtotal = calculateBasketValue();
            boolean isElite = new SessionManager(this).isElite();
            double delivery = com.example.freshcart.utils.FeeCalculator.calculateDeliveryFee(subtotal, isElite);
            double discount = subtotal * discountPercentage;
            double total = subtotal + delivery - discount;

            Intent intent = new Intent(CartActivity.this, CheckoutActivity.class);
            intent.putExtra("subtotal", subtotal);
            intent.putExtra("delivery", delivery);
            intent.putExtra("discount", discount);
            intent.putExtra("total", total);
            intent.putExtra("appliedCoupon", appliedCouponCode);
            intent.putExtra("couponDiscountPercent", discountPercentage);
            startActivity(intent);
        });
    }

    /**
     * Checks coupon validity and recalculates discounts.
     */
    private void applyCoupon(String code) {
        String uppercaseCode = code != null ? code.trim().toUpperCase() : "";
        SessionManager session = new SessionManager(this);
        double subtotal = calculateBasketValue();

        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("coupons")
                .whereEqualTo("code", uppercaseCode)
                .get()
                .addOnSuccessListener(snapshots -> {
                    com.example.freshcart.models.Coupon coupon = null;
                    if (snapshots != null && !snapshots.isEmpty()) {
                        coupon = snapshots.getDocuments().get(0).toObject(com.example.freshcart.models.Coupon.class);
                    }
                    if (coupon != null) {
                        processCouponValidation(coupon, uppercaseCode, subtotal, session);
                    } else {
                        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                                .collection("coupons")
                                .document(uppercaseCode)
                                .get()
                                .addOnSuccessListener(doc -> {
                                    com.example.freshcart.models.Coupon docCoupon = (doc != null && doc.exists())
                                            ? doc.toObject(com.example.freshcart.models.Coupon.class) : null;
                                    if (docCoupon != null) {
                                        processCouponValidation(docCoupon, uppercaseCode, subtotal, session);
                                    } else {
                                        handleInvalidCoupon(session, "Invalid coupon code");
                                    }
                                })
                                .addOnFailureListener(e -> handleInvalidCoupon(session, "Invalid coupon code"));
                    }
                })
                .addOnFailureListener(e -> handleInvalidCoupon(session, "Could not verify coupon. Check connection."));
    }

    private void processCouponValidation(com.example.freshcart.models.Coupon coupon, String code, double subtotal, SessionManager session) {
        if (!coupon.getActive()) {
            handleInvalidCoupon(session, "Coupon '" + code + "' is currently inactive or disabled");
            return;
        }

        if (coupon.getMinOrderValue() > 0 && subtotal < coupon.getMinOrderValue()) {
            handleInvalidCoupon(session, "Coupon '" + code + "' requires minimum order of ₹" + (int) coupon.getMinOrderValue());
            return;
        }

        kotlin.Pair<Double, Double> discountPair = coupon.calculateDiscount(subtotal);
        double discountFraction = discountPair.getSecond();
        isCouponApplied = true;
        discountPercentage = discountFraction;
        appliedCouponCode = code;
        session.saveAppliedCoupon(code, discountPercentage);

        String discountMsg = "FLAT".equalsIgnoreCase(coupon.getDiscountType())
                ? "₹" + (int) coupon.getDiscountValue() + " OFF"
                : (int) coupon.getDiscountValue() + "% OFF";
        txtCouponStatus.setText(code + " applied — " + discountMsg + "!");
        txtCouponStatus.setTextColor(0xFF16A34A);
        Toast.makeText(this, "Coupon Applied: " + discountMsg, Toast.LENGTH_SHORT).show();
        updateBillingSummary();
    }

    private void handleInvalidCoupon(SessionManager session, String message) {
        isCouponApplied = false;
        discountPercentage = 0.0;
        appliedCouponCode = "";
        session.clearAppliedCoupon();
        txtCouponStatus.setText(message);
        txtCouponStatus.setTextColor(0xFFEF4444);
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        updateBillingSummary();
    }

    /**
     * Helper to compute total cart item cost.
     */
    private double calculateBasketValue() {
        double total = 0.0;
        for (CartItem item : cartList) {
            total += item.getProduct().getPrice() * item.getQuantity();
        }
        return total;
    }

    /**
     * Refreshes totals, sets delivery charge eligibility, and handles visibility logic.
     */
    private void updateBillingSummary() {
        // Toggle view states based on list sizes
        if (cartList.isEmpty()) {
            layoutEmptyCart.setVisibility(savedList.isEmpty() ? View.VISIBLE : View.GONE);
            scrollCartContent.setVisibility(savedList.isEmpty() ? View.GONE : View.VISIBLE);
            layoutBottomBar.setVisibility(View.GONE);
            txtItemCountHeader.setText(savedList.isEmpty() ? "0 Items" : savedList.size() + " Saved");
            return;
        }

        layoutEmptyCart.setVisibility(View.GONE);
        // if (tabLayoutCart != null && tabLayoutCart.getSelectedTabPosition() == 0) {
            scrollCartContent.setVisibility(View.VISIBLE);
            layoutBottomBar.setVisibility(View.VISIBLE);
        // }

        int itemCount = 0;
        for (CartItem item : cartList) {
            itemCount += item.getQuantity();
        }
        txtItemCountHeader.setText(itemCount + " " + (itemCount == 1 ? "Item" : "Items"));

        // Toggle Saved For Later container
        if (savedList.isEmpty()) {
            layoutSavedForLater.setVisibility(View.GONE);
        } else {
            layoutSavedForLater.setVisibility(View.VISIBLE);
        }

        // Calculations
        double subtotal = calculateBasketValue();
        boolean isElite = new SessionManager(this).isElite();
        double delivery = com.example.freshcart.utils.FeeCalculator.calculateDeliveryFee(subtotal, isElite);
        double discount = subtotal * discountPercentage;
        double total = subtotal + delivery - discount;

        // Bind values
        txtSubtotal.setText("₹" + (int)subtotal);
        txtDelivery.setText(delivery == 0.0 ? "FREE" : "₹" + (int)delivery);
        txtDiscount.setText("-₹" + (int)discount);
        txtOrderTotal.setText("₹" + (int)total);
        txtBottomTotal.setText("₹" + (int)total);
    }

    // Callbacks from adapters

    @Override
    public void onProductClicked(CartItem item) {
        if (item != null && item.getProduct() != null) {
            Intent intent = new Intent(this, com.example.freshcart.ui.catalog.KotlinProductDetailsActivity.class);
            intent.putExtra("product", item.getProduct());
            intent.putExtra("productId", item.getProduct().getId());
            startActivity(intent);
        }
    }

    @Override
    public void onQuantityChanged(CartItem item, int newQuantity) {
        com.example.freshcart.utils.CartManager.updateQuantity(this, item.getProduct().getId(), newQuantity);
        updateBillingSummary();
    }

    @Override
    public void onSaveForLater(CartItem item) {
        com.example.freshcart.utils.CartManager.toggleSaved(this, item.getProduct().getId(), true);
        cartList.remove(item);
        cartAdapter.notifyDataSetChanged();

        item.setSaved(true);
        savedList.add(item);
        savedAdapter.notifyDataSetChanged();

        Toast.makeText(this, item.getProduct().getName() + " saved for later", Toast.LENGTH_SHORT).show();
        updateBillingSummary();
    }

    @Override
    public void onRemoveItem(CartItem item) {
        com.example.freshcart.utils.CartManager.removeFromCart(this, item.getProduct().getId(), false);
        cartList.remove(item);
        cartAdapter.notifyDataSetChanged();
        Toast.makeText(this, item.getProduct().getName() + " removed from cart", Toast.LENGTH_SHORT).show();
        updateBillingSummary();
    }

    @Override
    public void onMoveToCart(CartItem item) {
        com.example.freshcart.utils.CartManager.toggleSaved(this, item.getProduct().getId(), false);
        savedList.remove(item);
        savedAdapter.notifyDataSetChanged();

        item.setSaved(false);
        cartList.add(item);
        cartAdapter.notifyDataSetChanged();

        Toast.makeText(this, item.getProduct().getName() + " moved to cart", Toast.LENGTH_SHORT).show();
        updateBillingSummary();
    }

    @Override
    public void onRemoveSaved(CartItem item) {
        com.example.freshcart.utils.CartManager.removeFromCart(this, item.getProduct().getId(), true);
        savedList.remove(item);
        savedAdapter.notifyDataSetChanged();
        Toast.makeText(this, item.getProduct().getName() + " deleted", Toast.LENGTH_SHORT).show();
        updateBillingSummary();
    }
}
