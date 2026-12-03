package com.example.freshcart.models;

import java.util.ArrayList;
import java.util.List;

/**
 * Order model that maps directly to Firestore documents under the "orders" collection.
 * Mirrors Order.java from the Support App so orders placed here sync directly
 * with the Admin dashboard.
 *
 * Order status lifecycle: "placed" → "preparing" → "out_for_delivery" → "delivered"
 */
public class Order {
    private String orderId;
    private String userId;           // Firebase Auth UID of the customer
    private String guestName;        // Display name for admin UI
    private List<Object> items;      // Format: List of Maps from Firestore

    private double totalAmount;
    private String paymentStatus;    // "PENDING" | "PAID" | "COD"
    private String orderStatus;      // "placed" | "preparing" | "out_for_delivery" | "delivered"
    private DeliveryAddress deliveryAddress;
    private long timestampPlaced;
    private long timestampAccepted;
    private long timestampCompleted;

    private String vendorId;         // UID of the store / vendor

    // Dual-field aliases for Admin App compatibility
    private String specialInstructions;
    private long lastUpdated;
    private String deliveryPartnerId;
    private String deliveryPartnerName;
    private String deliveryOtp;

    private String status;
    private double totalPrice;
    private String paymentMethod;    // Specific method: "UPI (Google Pay)", "Card", "FreshCoins Wallet", "COD", etc.
    private int coinsUsed;
    private int cashbackEarned;

    /** Required by Firestore for deserialization */
    public Order() {
        items = new ArrayList<>();
    }

    public Order(String orderId, String userId, String guestName, List<Object> items,
                 double totalAmount, String paymentStatus, String orderStatus,
                 DeliveryAddress deliveryAddress) {
        this.orderId = orderId;
        this.userId = userId;
        this.guestName = guestName;
        this.items = items;
        this.totalAmount = totalAmount;
        this.paymentStatus = paymentStatus;
        this.orderStatus = orderStatus;
        this.status = orderStatus;          // keep in sync for Admin App compatibility
        this.totalPrice = totalAmount;      // keep in sync for Admin App compatibility
        this.deliveryAddress = deliveryAddress;
        this.timestampPlaced = System.currentTimeMillis();
    }

    // Getters & Setters

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getGuestName() { return guestName; }
    public void setGuestName(String guestName) { this.guestName = guestName; }

    public String getVendorId() { return vendorId; }
    public void setVendorId(String vendorId) { this.vendorId = vendorId; }

    public List<Object> getItems() { return items; }
    public void setItems(List<Object> items) { this.items = items; }

    public double getTotalAmount() { return totalAmount; }
    public void setTotalAmount(double totalAmount) {
        this.totalAmount = totalAmount;
        this.totalPrice = totalAmount;
    }

    public String getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(String paymentStatus) { this.paymentStatus = paymentStatus; }

    public String getOrderStatus() { return orderStatus; }
    public void setOrderStatus(String orderStatus) {
        this.orderStatus = orderStatus;
        this.status = orderStatus;
    }

    public DeliveryAddress getDeliveryAddress() { return deliveryAddress; }
    public void setDeliveryAddress(DeliveryAddress deliveryAddress) { this.deliveryAddress = deliveryAddress; }

    public String getDeliveryPartnerId() { return deliveryPartnerId; }
    public void setDeliveryPartnerId(String deliveryPartnerId) { this.deliveryPartnerId = deliveryPartnerId; }

    public String getDeliveryDriverId() { return deliveryPartnerId; }
    public void setDeliveryDriverId(String deliveryDriverId) { this.deliveryPartnerId = deliveryDriverId; }

    public String getDeliveryPartnerName() { return deliveryPartnerName; }
    public void setDeliveryPartnerName(String deliveryPartnerName) { this.deliveryPartnerName = deliveryPartnerName; }

    public String getDeliveryOtp() { return deliveryOtp; }
    public void setDeliveryOtp(String deliveryOtp) { this.deliveryOtp = deliveryOtp; }
    public String getSpecialInstructions() { return specialInstructions; }
    public void setSpecialInstructions(String specialInstructions) { this.specialInstructions = specialInstructions; }

    public String getDeliveryInstructions() { return specialInstructions; }
    public void setDeliveryInstructions(String deliveryInstructions) { this.specialInstructions = deliveryInstructions; }

    public long getTimestampPlaced() { return timestampPlaced; }
    public void setTimestampPlaced(long timestampPlaced) { this.timestampPlaced = timestampPlaced; }

    public long getTimestampAccepted() { return timestampAccepted; }
    public void setTimestampAccepted(long timestampAccepted) { this.timestampAccepted = timestampAccepted; }

    public long getTimestampCompleted() { return timestampCompleted; }
    public void setTimestampCompleted(long timestampCompleted) { this.timestampCompleted = timestampCompleted; }

    // Admin App compatibility aliases
    public String getStatus() { return status != null ? status : orderStatus; }
    public void setStatus(String status) { this.status = status; this.orderStatus = status; }

    public double getTotalPrice() { return totalPrice > 0 ? totalPrice : totalAmount; }
    public void setTotalPrice(double totalPrice) { this.totalPrice = totalPrice; this.totalAmount = totalPrice; }

    public String getPaymentMethod() { return paymentMethod; }
    public void setPaymentMethod(String paymentMethod) { this.paymentMethod = paymentMethod; }

    public int getCoinsUsed() { return coinsUsed; }
    public void setCoinsUsed(int coinsUsed) { this.coinsUsed = coinsUsed; }

    public int getCashbackEarned() { return cashbackEarned; }
    public void setCashbackEarned(int cashbackEarned) { this.cashbackEarned = cashbackEarned; }

    /** Returns items as a readable multi-line string for customer and admin display */
    public String getItemsAsString() {
        if (items == null || items.isEmpty()) return "—";
        StringBuilder sb = new StringBuilder();
        for (Object item : items) {
            if (item instanceof java.util.Map) {
                java.util.Map<?, ?> map = (java.util.Map<?, ?>) item;
                String name = map.containsKey("name") ? String.valueOf(map.get("name")) : (map.containsKey("productName") ? String.valueOf(map.get("productName")) : "Item");
                String qty = map.containsKey("quantity") ? String.valueOf(map.get("quantity")) : "1";
                double price = 0.0;
                if (map.containsKey("price")) {
                    try { price = Double.parseDouble(String.valueOf(map.get("price"))); } catch (Exception ignored) {}
                }
                if (price > 0) {
                    try {
                        int q = Integer.parseInt(qty);
                        sb.append("• ").append(name).append(" (x").append(qty).append(") - ₹").append(String.format(java.util.Locale.getDefault(), "%.2f", price * q)).append("\n");
                    } catch (Exception e) {
                        sb.append("• ").append(name).append(" (x").append(qty).append(")\n");
                    }
                } else {
                    sb.append("• ").append(name).append(" (x").append(qty).append(")\n");
                }
            } else if (item != null) {
                String str = item.toString().trim();
                if (str.contains(":")) {
                    String[] parts = str.split(":");
                    if (parts.length >= 4) {
                        // format: productId:qty:name:price (e.g. 3fUNNhK54735VGws6xzy:3:Organic Potatoes:40.0)
                        String qty = parts[1].trim();
                        String name = parts[2].trim();
                        try {
                            int q = Integer.parseInt(qty);
                            double p = Double.parseDouble(parts[3].trim());
                            sb.append("• ").append(name).append(" (x").append(qty).append(") - ₹").append(String.format(java.util.Locale.getDefault(), "%.2f", p * q)).append("\n");
                        } catch (Exception e) {
                            sb.append("• ").append(name).append(" (x").append(qty).append(")\n");
                        }
                    } else if (parts.length == 3) {
                        // format: qty:name:price
                        String qty = parts[0].trim();
                        String name = parts[1].trim();
                        try {
                            int q = Integer.parseInt(qty);
                            double p = Double.parseDouble(parts[2].trim());
                            sb.append("• ").append(name).append(" (x").append(qty).append(") - ₹").append(String.format(java.util.Locale.getDefault(), "%.2f", p * q)).append("\n");
                        } catch (Exception e) {
                            sb.append("• ").append(name).append(" (x").append(qty).append(")\n");
                        }
                    } else if (parts.length == 2) {
                        sb.append("• ").append(parts[0].trim()).append(" (x").append(parts[1].trim()).append(")\n");
                    } else {
                        sb.append("• ").append(str).append("\n");
                    }
                } else {
                    sb.append("• ").append(str).append("\n");
                }
            }
        }
        return sb.toString().trim();
    }
}
