package com.freshcart.admin.ui.admin;

public class TransactionModel {
    public String id;
    public String title; // "Order #12345" or "VIP Subscription (3 Months)"
    public String date;
    public double amount;
    public String userName;
    public String userRole; // "Customer", "VIP", "Vendor", "Delivery", "Admin"
    public String paymentMethod; // "UPI", "Stripe", "COD", "Pay Later", "Wallet"
    public String paymentStatus; // "PAID", "REFUNDED", "PENDING", "FAILED"
    public String category; // "ORDER", "VIP", "PAYOUT"
    public String details; // Expandable extra details
    public String referenceId; // Gateway reference / transaction ID

    public TransactionModel(String id, String title, String date, double amount, String userName, String userRole, String paymentMethod, String paymentStatus, String category, String details, String referenceId) {
        this.id = id;
        this.title = title;
        this.date = date;
        this.amount = amount;
        this.userName = userName;
        this.userRole = userRole;
        this.paymentMethod = paymentMethod;
        this.paymentStatus = paymentStatus;
        this.category = category;
        this.details = details;
        this.referenceId = referenceId;
    }

    // Backward-compatible constructor
    public TransactionModel(String id, String date, double amount, String userName, String userRole, String paymentMethod) {
        this(id, "Order #" + (id != null && id.length() > 6 ? id.substring(id.length() - 6) : id), date, amount, userName, userRole, paymentMethod, "PAID", "ORDER", "", id);
    }
}
