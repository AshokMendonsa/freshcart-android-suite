package com.freshcart.admin.data;

import java.util.ArrayList;
import java.util.List;

/**
 * Model class representing an Order in FreshCart.
 * Maps directly to Firestore documents under the "orders" collection.
 */
public class Order {
    private String orderId;
    private String userId;
    private String vendorId;
    private String deliveryPartnerId;
    private String deliveryPartnerName;
    private List<Object> items = new ArrayList<>();
    private String paymentStatus;
    private String orderStatus; // "placed", "preparing", "ready_for_pickup", "out_for_delivery", "delivered"
    private DeliveryAddress deliveryAddress;
    private String guestName; // retained for UI/KPI ease
    private double totalAmount; // retained for UI/KPI ease
    
    // Compatibility fields for the new Firestore schema
    private String status;
    private double totalPrice;
    private String deliveryDriverId;
    private String guestId;
    
    // Delivery Verification
    private String deliveryOtp;
    
    // Timeline timestamps
    private long timestampPlaced;
    private long timestampAccepted;
    private long timestampPickedUp;
    private long timestampCompleted;

    private boolean isMock;

    // Required by Firestore for deserialization
    public Order() {}

    public Order(String orderId, String userId, String vendorId, String deliveryPartnerId, List<Object> items,
                 String paymentStatus, String orderStatus, DeliveryAddress deliveryAddress, String guestName, double totalAmount,
                 long timestampPlaced, long timestampAccepted, long timestampPickedUp, long timestampCompleted) {
        this.orderId = orderId;
        this.userId = userId;
        this.vendorId = vendorId;
        this.deliveryPartnerId = deliveryPartnerId;
        this.items = items;
        this.paymentStatus = paymentStatus;
        this.orderStatus = orderStatus;
        this.deliveryAddress = deliveryAddress;
        this.guestName = guestName;
        this.totalAmount = totalAmount;
        this.timestampPlaced = timestampPlaced;
        this.timestampAccepted = timestampAccepted;
        this.timestampPickedUp = timestampPickedUp;
        this.timestampCompleted = timestampCompleted;
    }

    public Order(String orderId, String userId, String vendorId, String deliveryPartnerId, List<Object> items,
                 String paymentStatus, String orderStatus, DeliveryAddress deliveryAddress, String guestName, double totalAmount) {
        this(orderId, userId, vendorId, deliveryPartnerId, items, paymentStatus, orderStatus, deliveryAddress, guestName, totalAmount,
                System.currentTimeMillis(), 0, 0, 0);
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getVendorId() {
        return vendorId;
    }

    public void setVendorId(String vendorId) {
        this.vendorId = vendorId;
    }

    public String getDeliveryPartnerId() {
        return deliveryPartnerId;
    }

    public void setDeliveryPartnerId(String deliveryPartnerId) {
        this.deliveryPartnerId = deliveryPartnerId;
    }

    public String getDeliveryPartnerName() {
        if (deliveryPartnerName != null && !deliveryPartnerName.trim().isEmpty()) {
            return deliveryPartnerName.trim();
        }
        if (deliveryDriverId != null && !deliveryDriverId.trim().isEmpty()) {
            return deliveryDriverId.trim();
        }
        return "Unassigned";
    }

    public void setDeliveryPartnerName(String deliveryPartnerName) {
        this.deliveryPartnerName = deliveryPartnerName;
    }

    public List<Object> getItems() {
        return items;
    }

    public void setItems(List<Object> items) {
        this.items = items;
    }

    public String getPaymentStatus() {
        return paymentStatus;
    }

    public void setPaymentStatus(String paymentStatus) {
        this.paymentStatus = paymentStatus;
    }

    public String getOrderStatus() {
        if (orderStatus != null && !orderStatus.trim().isEmpty()) {
            return orderStatus.trim();
        }
        if (status != null && !status.trim().isEmpty()) {
            return status.trim();
        }
        return "placed";
    }

    public void setOrderStatus(String orderStatus) {
        this.orderStatus = orderStatus;
    }

    public DeliveryAddress getDeliveryAddress() {
        return deliveryAddress;
    }

    public void setDeliveryAddress(DeliveryAddress deliveryAddress) {
        this.deliveryAddress = deliveryAddress;
    }

    public String getGuestName() {
        if (guestName != null && !guestName.trim().isEmpty()) {
            return guestName.trim();
        }
        if (guestId != null && !guestId.trim().isEmpty()) {
            return "Customer (" + guestId + ")";
        }
        return "Valued Customer";
    }

    public void setGuestName(String guestName) {
        this.guestName = guestName;
    }

    public double getTotalAmount() {
        if (totalAmount > 0) return totalAmount;
        if (totalPrice > 0) return totalPrice;
        return 0.0;
    }

    public void setTotalAmount(double totalAmount) {
        this.totalAmount = totalAmount;
    }

    public long getTimestampPlaced() {
        return timestampPlaced;
    }

    public void setTimestampPlaced(long timestampPlaced) {
        this.timestampPlaced = timestampPlaced;
    }

    public long getTimestampAccepted() {
        return timestampAccepted;
    }

    public void setTimestampAccepted(long timestampAccepted) {
        this.timestampAccepted = timestampAccepted;
    }

    public long getTimestampPickedUp() {
        return timestampPickedUp;
    }

    public void setTimestampPickedUp(long timestampPickedUp) {
        this.timestampPickedUp = timestampPickedUp;
    }

    public long getTimestampCompleted() {
        return timestampCompleted;
    }

    public void setTimestampCompleted(long timestampCompleted) {
        this.timestampCompleted = timestampCompleted;
    }

    // Fallback getters/setters for new schema compatibility
    public String getStatus() {
        return status != null ? status : orderStatus;
    }

    public void setStatus(String status) {
        this.status = status;
        this.orderStatus = status;
    }

    public double getTotalPrice() {
        return totalPrice > 0 ? totalPrice : totalAmount;
    }

    public void setTotalPrice(double totalPrice) {
        this.totalPrice = totalPrice;
        this.totalAmount = totalPrice;
    }

    public String getDeliveryDriverId() {
        return deliveryDriverId != null ? deliveryDriverId : deliveryPartnerId;
    }

    public void setDeliveryDriverId(String deliveryDriverId) {
        this.deliveryDriverId = deliveryDriverId;
        this.deliveryPartnerId = deliveryDriverId;
    }

    public String getGuestId() {
        return guestId != null ? guestId : userId;
    }

    public void setGuestId(String guestId) {
        this.guestId = guestId;
        this.userId = guestId;
    }

    public String getDeliveryOtp() {
        return deliveryOtp;
    }

    public void setDeliveryOtp(String deliveryOtp) {
        this.deliveryOtp = deliveryOtp;
    }

    // Helper to get items formatted as a multiline bulleted string for the UI
    public String getItemsAsString() {
        if (items == null || items.isEmpty()) return "";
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

    public static class OrderItemDetail {
        public String name;
        public int quantity;
        public double unitPrice;
        public double subtotal;

        public OrderItemDetail(String name, int quantity, double unitPrice, double subtotal) {
            this.name = name;
            this.quantity = quantity;
            this.unitPrice = unitPrice;
            this.subtotal = subtotal;
        }
    }

    public List<OrderItemDetail> getItemDetails() {
        List<OrderItemDetail> list = new ArrayList<>();
        if (items == null || items.isEmpty()) return list;
        for (Object item : items) {
            if (item instanceof java.util.Map) {
                java.util.Map<?, ?> map = (java.util.Map<?, ?>) item;
                String name = map.containsKey("name") ? String.valueOf(map.get("name")) : (map.containsKey("productName") ? String.valueOf(map.get("productName")) : "Fresh Item");
                int qty = 1;
                try { qty = Integer.parseInt(String.valueOf(map.get("quantity"))); } catch (Exception ignored) {}
                double price = 0.0;
                if (map.containsKey("price")) {
                    try { price = Double.parseDouble(String.valueOf(map.get("price"))); } catch (Exception ignored) {}
                }
                list.add(new OrderItemDetail(name, qty, price, price * qty));
            } else if (item != null) {
                String str = item.toString().trim();
                if (str.contains(":")) {
                    String[] parts = str.split(":");
                    if (parts.length >= 4) {
                        String qtyStr = parts[1].trim();
                        String name = parts[2].trim();
                        int qty = 1;
                        double price = 0.0;
                        try { qty = Integer.parseInt(qtyStr); } catch (Exception ignored) {}
                        try { price = Double.parseDouble(parts[3].trim()); } catch (Exception ignored) {}
                        list.add(new OrderItemDetail(name, qty, price, price * qty));
                    } else if (parts.length == 3) {
                        String qtyStr = parts[0].trim();
                        String name = parts[1].trim();
                        int qty = 1;
                        double price = 0.0;
                        try { qty = Integer.parseInt(qtyStr); } catch (Exception ignored) {}
                        try { price = Double.parseDouble(parts[2].trim()); } catch (Exception ignored) {}
                        list.add(new OrderItemDetail(name, qty, price, price * qty));
                    } else if (parts.length == 2) {
                        String name = parts[0].trim();
                        int qty = 1;
                        try { qty = Integer.parseInt(parts[1].trim()); } catch (Exception ignored) {}
                        list.add(new OrderItemDetail(name, qty, 0.0, 0.0));
                    } else {
                        list.add(new OrderItemDetail(str, 1, 0.0, 0.0));
                    }
                } else {
                    list.add(new OrderItemDetail(str, 1, 0.0, 0.0));
                }
            }
        }
        return list;
    }

    public boolean isMock() {
        return isMock;
    }

    public void setMock(boolean mock) {
        isMock = mock;
    }
}
