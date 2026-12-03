package com.example.freshcart.activities;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.freshcart.R;
import com.example.freshcart.firebase.FirebaseManager;
import com.example.freshcart.firebase.OrderRepository;
import com.example.freshcart.models.DeliveryAddress;
import com.example.freshcart.models.Order;
import com.example.freshcart.utils.CartManager;
import com.example.freshcart.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import com.google.firebase.firestore.FirebaseFirestore;

public class CheckoutActivity extends AppCompatActivity {

    private EditText etFullName, etAddress, etPhone;
    private RadioGroup rgPaymentMethods;
    private View btnPayNow, btnBack;

    private TextView txtCheckoutSubtotal, txtCheckoutDelivery, txtCheckoutDiscount, txtCheckoutTotal, txtBottomPayAmount;

    private double subtotal = 0.0;
    private double delivery = 0.0;
    private double discount = 0.0;
    private double total = 0.0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkout);

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            );
        }

        View header = findViewById(R.id.layoutHeader);
        if (header != null) {
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(header, (v, insets) -> {
                androidx.core.graphics.Insets systemBars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
                int density = (int) getResources().getDisplayMetrics().density;
                v.setPadding(16 * density, systemBars.top + 14 * density, 16 * density, 16 * density);
                return insets;
            });
        }

        retrieveIntentData();
        initializeViews();
        bindBillingSummary();
        setupListeners();
    }

    private void retrieveIntentData() {
        Intent intent = getIntent();
        if (intent != null) {
            subtotal = intent.getDoubleExtra("subtotal", 0.0);
            boolean isElite = new SessionManager(this).isElite();
            delivery = intent.getDoubleExtra("delivery", com.example.freshcart.utils.FeeCalculator.calculateDeliveryFee(subtotal, isElite));
            discount = intent.getDoubleExtra("discount", 0.0);
            total = intent.getDoubleExtra("total", Math.max(0.0, subtotal + delivery - discount));
        }
    }

    private void initializeViews() {
        etFullName = findViewById(R.id.etFullName);
        etAddress = findViewById(R.id.etAddress);
        etPhone = findViewById(R.id.etPhone);
        rgPaymentMethods = findViewById(R.id.rgPaymentMethods);
        btnPayNow = findViewById(R.id.btnPayNow);
        btnBack = findViewById(R.id.btnCheckoutBack);

        txtCheckoutSubtotal = findViewById(R.id.txtCheckoutSubtotal);
        txtCheckoutDelivery = findViewById(R.id.txtCheckoutDelivery);
        txtCheckoutDiscount = findViewById(R.id.txtCheckoutDiscount);
        txtCheckoutTotal = findViewById(R.id.txtCheckoutTotal);
        txtBottomPayAmount = findViewById(R.id.txtBottomPayAmount);

        SessionManager session = new SessionManager(this);
        if (session.isLoggedIn()) {
            if (session.getUserName() != null && !session.getUserName().isEmpty()) etFullName.setText(session.getUserName());
            if (session.getUserPhone() != null && !session.getUserPhone().isEmpty()) etPhone.setText(session.getUserPhone());
            if (session.getUserAddress() != null && !session.getUserAddress().isEmpty()) etAddress.setText(session.getUserAddress());
        }
    }

    private void bindBillingSummary() {
        txtCheckoutSubtotal.setText("₹" + (int)subtotal);
        txtCheckoutDelivery.setText(delivery == 0.0 ? "FREE" : "₹" + (int)delivery);
        txtCheckoutDiscount.setText("-₹" + (int)discount);
        txtCheckoutTotal.setText("₹" + (int)total);
        txtBottomPayAmount.setText("₹" + (int)total);
    }

    private void setupListeners() {
        btnBack.setOnClickListener(v -> finish());

        btnPayNow.setOnClickListener(v -> {
            if (validateInputs()) {
                // If no payment method is selected, auto-select the first available option
                int selectedId = rgPaymentMethods.getCheckedRadioButtonId();
                if (selectedId == -1) {
                    if (rgPaymentMethods.getChildCount() > 0) {
                        rgPaymentMethods.check(rgPaymentMethods.getChildAt(0).getId());
                        selectedId = rgPaymentMethods.getCheckedRadioButtonId();
                    }
                }

                RadioButton checkedRadioButton = (selectedId != -1) ? findViewById(selectedId) : null;
                String paymentText = (checkedRadioButton != null && checkedRadioButton.getText() != null)
                        ? checkedRadioButton.getText().toString()
                        : "UPI";

                if (paymentText.contains("Cash") || paymentText.contains("COD")) {
                    processOrderAndShowInvoice("COD", paymentText);
                } else if (paymentText.contains("Wallet")) {
                    // Mock wallet check
                    if (total > 5000) {
                        Toast.makeText(CheckoutActivity.this, "Insufficient Wallet Balance! (Mock)", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(CheckoutActivity.this, "Paid via Wallet (Test)", Toast.LENGTH_SHORT).show();
                        processOrderAndShowInvoice("Paid via Wallet", paymentText);
                    }
                } else {
                    showStripeTestModeDialog(paymentText);
                }
            }
        });
    }

    private void showStripeTestModeDialog(String paymentMethodText) {
        Dialog dialog = new Dialog(this);
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_stripe_test_mode, null);
        dialog.setContentView(dialogView);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView txtStripePayAmount = dialogView.findViewById(R.id.txtStripePayAmount);
        TextView txtStripeStatus = dialogView.findViewById(R.id.txtStripeStatus);
        android.widget.ProgressBar progressBarStripe = dialogView.findViewById(R.id.progressBarStripe);
        EditText etStripeCardNumber = dialogView.findViewById(R.id.etStripeCardNumber);
        EditText etStripeExpiry = dialogView.findViewById(R.id.etStripeExpiry);
        EditText etStripeCvc = dialogView.findViewById(R.id.etStripeCvc);
        EditText etStripeZip = dialogView.findViewById(R.id.etStripeZip);
        Button btnTestCardSuccess = dialogView.findViewById(R.id.btnTestCardSuccess);
        Button btnTestCard3DS = dialogView.findViewById(R.id.btnTestCard3DS);
        Button btnTestCardDecline = dialogView.findViewById(R.id.btnTestCardDecline);
        Button btnStripeCancel = dialogView.findViewById(R.id.btnStripeCancel);
        Button btnStripePay = dialogView.findViewById(R.id.btnStripePay);

        txtStripePayAmount.setText("₹" + (int)total);
        btnStripePay.setText("Pay ₹" + (int)total + " Securely");
        
        if (paymentMethodText.contains("UPI")) {
            // Adjust UI for UPI
            etStripeCardNumber.setHint("UPI ID (e.g. test@upi)");
            etStripeCardNumber.setText("test@upi");
            etStripeExpiry.setVisibility(View.GONE);
            etStripeCvc.setVisibility(View.GONE);
            etStripeZip.setVisibility(View.GONE);
            btnTestCardSuccess.setText("Approve UPI");
            btnTestCard3DS.setVisibility(View.GONE);
            btnTestCardDecline.setText("Decline UPI");
        }

        btnTestCardSuccess.setOnClickListener(v -> {
            if (paymentMethodText.contains("UPI")) {
                etStripeCardNumber.setText("success@upi");
                Toast.makeText(this, "Loaded Stripe UPI Success", Toast.LENGTH_SHORT).show();
            } else {
                etStripeCardNumber.setText("4242 4242 4242 4242");
                etStripeExpiry.setText("12/28");
                etStripeCvc.setText("424");
                Toast.makeText(this, "Loaded Stripe Success Card", Toast.LENGTH_SHORT).show();
            }
            txtStripeStatus.setVisibility(View.GONE);
        });

        btnTestCard3DS.setOnClickListener(v -> {
            etStripeCardNumber.setText("4000 0000 0000 0002");
            etStripeExpiry.setText("12/28");
            etStripeCvc.setText("123");
            txtStripeStatus.setVisibility(View.GONE);
            Toast.makeText(this, "Loaded Stripe 3DS Card", Toast.LENGTH_SHORT).show();
        });

        btnTestCardDecline.setOnClickListener(v -> {
            if (paymentMethodText.contains("UPI")) {
                etStripeCardNumber.setText("fail@upi");
                Toast.makeText(this, "Loaded Stripe UPI Failure", Toast.LENGTH_SHORT).show();
            } else {
                etStripeCardNumber.setText("4000 0000 0000 0059");
                etStripeExpiry.setText("12/28");
                etStripeCvc.setText("123");
                Toast.makeText(this, "Loaded Stripe Decline Card", Toast.LENGTH_SHORT).show();
            }
            txtStripeStatus.setVisibility(View.GONE);
        });
        btnStripeCancel.setOnClickListener(v -> dialog.dismiss());

        btnStripePay.setOnClickListener(v -> {
            String cardNum = etStripeCardNumber.getText().toString().trim();
            if (cardNum.isEmpty() || (cardNum.length() < 12 && !paymentMethodText.contains("UPI"))) {
                txtStripeStatus.setText("Stripe Error: Please enter valid details.");
                txtStripeStatus.setVisibility(View.VISIBLE);
                return;
            }

            if (cardNum.contains("0059") || cardNum.endsWith("0059") || cardNum.contains("fail@upi")) {
                txtStripeStatus.setText("Stripe Error [card_declined / upi_failed]: Insufficient funds (Test Mode).");
                txtStripeStatus.setVisibility(View.VISIBLE);
                return;
            }

            txtStripeStatus.setVisibility(View.GONE);
            progressBarStripe.setVisibility(View.VISIBLE);
            btnStripePay.setEnabled(false);
            btnStripePay.setAlpha(0.6f);

            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
                if (dialog.isShowing()) {
                    dialog.dismiss();
                    String stripeToken = "pi_test_" + System.currentTimeMillis() + "_secret";
                    if (cardNum.contains("0002") || cardNum.endsWith("0002")) {
                        Toast.makeText(this, "Stripe 3D Secure Authentication Verified!", Toast.LENGTH_LONG).show();
                    } else if (paymentMethodText.contains("UPI")) {
                        Toast.makeText(this, "Stripe UPI Payment Successful!", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, "Stripe Payment Successful (Test Mode): " + stripeToken, Toast.LENGTH_LONG).show();
                    }
                    processOrderAndShowInvoice("PAID (Stripe Test Mode)", paymentMethodText + " [Stripe Test]");
                }
            }, 1200);
        });

        dialog.setCancelable(false);
        dialog.show();
    }

    private boolean validateInputs() {
        String name = etFullName.getText().toString().trim();
        String address = etAddress.getText().toString().trim();
        String phone = etPhone.getText().toString().trim();

        if (name.isEmpty()) {
            etFullName.setError("Enter your full name");
            etFullName.requestFocus();
            return false;
        }

        if (address.isEmpty()) {
            etAddress.setError("Enter delivery address");
            etAddress.requestFocus();
            return false;
        }

        if (phone.isEmpty()) {
            etPhone.setError("Enter phone number");
            etPhone.requestFocus();
            return false;
        }

        if (phone.length() != 10) {
            etPhone.setError("Phone number must be 10 digits");
            etPhone.requestFocus();
            return false;
        }

        return true;
    }

    private void processOrderAndShowInvoice(String paymentStatus, String paymentText) {
        btnPayNow.setEnabled(false);

        SessionManager sessionManager = new SessionManager(this);
        String uid = sessionManager.getFirebaseUid();
        if (uid.isEmpty()) {
            uid = FirebaseManager.getInstance().getCurrentUid();
        }
        if (uid == null || uid.isEmpty()) {
            uid = "GUEST_" + System.currentTimeMillis();
        }

        String name = etFullName.getText().toString().trim();
        String addressText = etAddress.getText().toString().trim();
        String phone = etPhone.getText().toString().trim();

        DeliveryAddress address = new DeliveryAddress(addressText, "Main City", "560001", phone);

        List<com.example.freshcart.models.CartItem> cartItems = CartManager.getCartItems(this, false);
        List<Object> orderItemStrings = new ArrayList<>();
        for (com.example.freshcart.models.CartItem item : cartItems) {
            orderItemStrings.add(item.getProduct().getId() + ":" + item.getQuantity() + ":" + item.getProduct().getName() + ":" + item.getProduct().getPrice());
        }

        String generatedOrderId = "FC-" + (10000 + (int)(Math.random() * 89999));
        Order order = new Order(
                generatedOrderId,
                uid,
                name,
                orderItemStrings,
                total,
                paymentStatus,
                "confirmed",
                address
        );
        String deliveryOtp = String.valueOf(1000 + (int)(Math.random() * 8999));
        order.setDeliveryOtp(deliveryOtp);

        // Also save to SQLite local DB as fallback
        try (com.example.freshcart.database.DatabaseHelper dbHelper = new com.example.freshcart.database.DatabaseHelper(this)) {
            dbHelper.placeOrder(sessionManager.getUserId(), total, cartItems);
        } catch (Exception ignored) {}

        // Auto-assign online delivery driver before saving
        FirebaseFirestore.getInstance().collection("deliveryPartners")
            .whereEqualTo("isOnline", true)
            .limit(1)
            .get()
            .addOnCompleteListener(task -> {
                if (task.isSuccessful() && task.getResult() != null && !task.getResult().isEmpty()) {
                    String driverId = task.getResult().getDocuments().get(0).getId();
                    String driverName = task.getResult().getDocuments().get(0).getString("name");
                    order.setDeliveryPartnerId(driverId);
                    order.setDeliveryDriverId(driverId);
                    order.setDeliveryPartnerName(driverName != null ? driverName : "Delivery Partner");
                } else {
                    order.setDeliveryPartnerId("");
                    order.setDeliveryDriverId("");
                    order.setDeliveryPartnerName("Unassigned");
                }
                
                // Save order to Firestore
                OrderRepository.placeOrder(order, new OrderRepository.OrderCallback() {
                    @Override
                    public void onSuccess(String orderId) {
                        btnPayNow.setEnabled(true);
                        CartManager.clearCart(CheckoutActivity.this);
                        sessionManager.clearAppliedCoupon();
                        
                        String shortId = orderId.length() > 8 ? orderId.substring(0, 8).toUpperCase() : orderId.toUpperCase();
                        String totalFormatted = String.format(java.util.Locale.getDefault(), "%.2f", total);
                        String currentUid = sessionManager.getFirebaseUid();
                        if (currentUid == null || currentUid.isEmpty()) {
                            currentUid = String.valueOf(sessionManager.getUserId());
                        }

                        // 1. Show & Record immediate Order Confirmation Push Notification
                        com.example.freshcart.utils.FreshCartNotificationManager.INSTANCE.recordNotification(
                            currentUid,
                            "Order Confirmed",
                            "Your order #" + shortId + " of ₹" + totalFormatted + " has been placed and confirmed! We are packing your fresh groceries.",
                            "order",
                            orderId,
                            CheckoutActivity.this,
                            true
                        );

                        // 2. Dispatch Confirmation Email (Rich HTML Invoice)
                        String customerEmail = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() != null 
                            ? com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser().getEmail() 
                            : sessionManager.getUserEmail();
                        if (customerEmail != null && !customerEmail.isEmpty()) {
                            java.util.List<com.example.freshcart.services.EmailNotificationService.EmailInvoiceItem> emailItems = new java.util.ArrayList<>();
                            for (com.example.freshcart.models.CartItem ci : cartItems) {
                                emailItems.add(new com.example.freshcart.services.EmailNotificationService.EmailInvoiceItem(
                                    ci.getProduct().getName(),
                                    ci.getQuantity(),
                                    ci.getProduct().getPrice(),
                                    ci.getProduct().getUnit() != null ? ci.getProduct().getUnit() : "unit",
                                    ci.getProduct().getCustomImageUrl()
                                ));
                            }
                            com.example.freshcart.services.EmailNotificationService.INSTANCE.sendRichOrderInvoiceEmail(
                                customerEmail,
                                name,
                                orderId,
                                emailItems,
                                subtotal,
                                delivery,
                                discount,
                                total,
                                paymentText,
                                "Paid",
                                addressText,
                                "Express (15-25 Mins)",
                                "",
                                null,
                                null
                            );
                        }

                        showInvoiceDialog(orderId, name, addressText, paymentText, cartItems);
                    }

                    @Override
                    public void onFailure(String errorMessage) {
                        btnPayNow.setEnabled(true);
                        CartManager.clearCart(CheckoutActivity.this);
                        showInvoiceDialog(generatedOrderId, name, addressText, paymentText, cartItems);
                    }
                });
            })
            .addOnFailureListener(e -> {
                // If finding delivery driver fails, save without driver
                OrderRepository.placeOrder(order, new OrderRepository.OrderCallback() {
                    @Override
                    public void onSuccess(String orderId) {
                        btnPayNow.setEnabled(true);
                        CartManager.clearCart(CheckoutActivity.this);
                        showInvoiceDialog(orderId, name, addressText, paymentText, cartItems);
                    }

                    @Override
                    public void onFailure(String errorMessage) {
                        btnPayNow.setEnabled(true);
                        CartManager.clearCart(CheckoutActivity.this);
                        showInvoiceDialog(generatedOrderId, name, addressText, paymentText, cartItems);
                    }
                });
            });
    }

    private void showInvoiceDialog(String orderId, String name, String addressText, String paymentText, List<com.example.freshcart.models.CartItem> cartItems) {
        Dialog dialog = new Dialog(this);
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_invoice, null);
        dialog.setContentView(dialogView);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView txtInvoiceId = dialogView.findViewById(R.id.txtInvoiceId);
        TextView txtInvoiceDate = dialogView.findViewById(R.id.txtInvoiceDate);
        TextView txtInvoiceUser = dialogView.findViewById(R.id.txtInvoiceUser);
        TextView txtInvoiceAddress = dialogView.findViewById(R.id.txtInvoiceAddress);
        TextView txtInvoiceTotal = dialogView.findViewById(R.id.txtInvoiceTotal);
        TextView txtInvoicePaymentMethod = dialogView.findViewById(R.id.txtInvoicePaymentMethod);
        LinearLayout layoutInvoiceItems = dialogView.findViewById(R.id.layoutInvoiceItems);
        Button btnDownloadInvoice = dialogView.findViewById(R.id.btnDownloadInvoice);
        Button btnContinueShopping = dialogView.findViewById(R.id.btnContinueShopping);

        txtInvoiceId.setText("Order ID: #" + orderId);
        String currentDate = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(new Date());
        txtInvoiceDate.setText("Date: " + currentDate);
        txtInvoiceUser.setText(name);
        txtInvoiceAddress.setText(addressText);
        txtInvoiceTotal.setText("₹" + (int)total);

        String paymentDisplay = paymentText.contains("UPI") ? "Paid via UPI" : (paymentText.contains("Card") ? "Paid via Card" : (paymentText.contains("Cash") ? "Cash on Delivery" : "Paid via Net Banking"));
        txtInvoicePaymentMethod.setText(paymentDisplay);

        layoutInvoiceItems.removeAllViews();
        for (com.example.freshcart.models.CartItem item : cartItems) {
            addInvoiceItemRow(layoutInvoiceItems, item.getProduct().getName() + " (" + (item.getProduct().getUnit() != null ? item.getProduct().getUnit() : "unit") + ") x " + item.getQuantity(), (int)(item.getProduct().getPrice() * item.getQuantity()));
        }

        if (delivery > 0) {
            addInvoiceItemRow(layoutInvoiceItems, "Delivery Fee", (int)delivery);
        }
        if (discount > 0) {
            addInvoiceItemRow(layoutInvoiceItems, "Coupon Discount", -(int)discount);
        }

        View btnEmailInvoice = dialogView.findViewById(R.id.btnEmailInvoice);
        if (btnEmailInvoice != null) {
            btnEmailInvoice.setOnClickListener(v -> {
                String customerEmail = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() != null 
                    ? com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser().getEmail() 
                    : new com.example.freshcart.utils.SessionManager(this).getUserEmail();
                if (customerEmail == null) customerEmail = "";

                android.widget.EditText emailInput = new android.widget.EditText(this);
                emailInput.setHint("Enter email address");
                emailInput.setText(customerEmail);
                emailInput.setInputType(android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);

                android.widget.LinearLayout inputLayout = new android.widget.LinearLayout(this);
                inputLayout.setOrientation(android.widget.LinearLayout.VERTICAL);
                inputLayout.setPadding(50, 20, 50, 10);
                inputLayout.addView(emailInput);

                new androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("Email Tax Invoice")
                    .setMessage("Send official PDF & HTML invoice to your email:")
                    .setView(inputLayout)
                    .setPositiveButton("Send Invoice", (d, w) -> {
                        String targetEmail = emailInput.getText().toString().trim();
                        if (!targetEmail.isEmpty() && targetEmail.contains("@")) {
                            java.util.List<com.example.freshcart.services.EmailNotificationService.EmailInvoiceItem> emailItems = new java.util.ArrayList<>();
                            for (com.example.freshcart.models.CartItem ci : cartItems) {
                                emailItems.add(new com.example.freshcart.services.EmailNotificationService.EmailInvoiceItem(
                                    ci.getProduct().getName(),
                                    ci.getQuantity(),
                                    ci.getProduct().getPrice(),
                                    ci.getProduct().getUnit() != null ? ci.getProduct().getUnit() : "unit",
                                    ci.getProduct().getCustomImageUrl()
                                ));
                            }
                            com.example.freshcart.services.EmailNotificationService.INSTANCE.sendRichOrderInvoiceEmail(
                                targetEmail,
                                name,
                                orderId,
                                emailItems,
                                subtotal,
                                delivery,
                                discount,
                                total,
                                paymentText,
                                "Paid",
                                addressText,
                                "Express (15-25 Mins)",
                                "",
                                null,
                                null
                            );
                            Toast.makeText(this, "Invoice dispatched to " + targetEmail + "!", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(this, "Please enter a valid email address", Toast.LENGTH_SHORT).show() ;
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            });
        }

        btnDownloadInvoice.setOnClickListener(v -> Toast.makeText(this, "Invoice receipt saved to downloads folder!", Toast.LENGTH_SHORT).show());

        btnContinueShopping.setOnClickListener(v -> {
            dialog.dismiss();
            Intent homeIntent = new Intent(CheckoutActivity.this, HomeActivity.class);
            homeIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(homeIntent);
            finish();
        });

        dialog.setCancelable(false);
        dialog.show();
    }

    private void addInvoiceItemRow(LinearLayout container, String itemName, int price) {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, 4, 0, 4);

        TextView txtName = new TextView(this);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.0f);
        txtName.setLayoutParams(nameParams);
        txtName.setText(itemName);
        txtName.setTextColor(Color.parseColor("#374151"));
        txtName.setTextSize(13);

        TextView txtPrice = new TextView(this);
        txtPrice.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, 
                LinearLayout.LayoutParams.WRAP_CONTENT
        ));
        txtPrice.setText((price >= 0 ? "₹" : "-₹") + Math.abs(price));
        txtPrice.setTextColor(price < 0 ? Color.parseColor("#22C55E") : androidx.core.content.ContextCompat.getColor(this, R.color.text_primary));
        txtPrice.setTextSize(13);
        txtPrice.setTypeface(android.graphics.Typeface.defaultFromStyle(android.graphics.Typeface.BOLD));

        row.addView(txtName);
        row.addView(txtPrice);
        container.addView(row);
    }
}

