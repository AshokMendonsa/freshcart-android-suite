package com.freshcart.admin.data;

import com.google.android.gms.tasks.OnFailureListener;
import com.google.android.gms.tasks.OnSuccessListener;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.WriteBatch;

/**
 * Utility class containing centralized CRUD operations for Firestore.
 * Strictly adheres to the database schema and performs operations asynchronously
 * with callbacks for success and failure handling.
 */
public class FirebaseOperations {

    private FirebaseOperations() {} // Prevent instantiation

    /**
     * Operation: Update or insert inventory stock levels.
     */
    public static void updateInventoryStock(String productId, String productName, String category, int stockQuantity, double unitPrice,
                                            OnSuccessListener<Void> successListener, OnFailureListener failureListener) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        Inventory item = new Inventory(productId, productName, category, unitPrice, stockQuantity, System.currentTimeMillis());
        
        db.collection("inventory").document(productId)
                .set(item)
                .addOnSuccessListener(successListener)
                .addOnFailureListener(failureListener);
    }

    /**
     * Operation: Assign a delivery partner to an order.
     * Uses a transaction/WriteBatch to atomicly update the order's deliveryPartnerId
     * and the partner's status.
     */
    public static void assignDeliveryPartner(String orderId, String partnerId,
                                             OnSuccessListener<Void> successListener, OnFailureListener failureListener) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        WriteBatch batch = db.batch();

        // Update Order's assigned partner
        batch.update(db.collection("orders").document(orderId), 
                "deliveryPartnerId", partnerId);

        // Update Partner status to on_delivery and associate with the current order ID
        batch.update(db.collection("deliveryPartners").document(partnerId),
                "currentStatus", "on_delivery",
                "currentOrderId", orderId);

        batch.commit()
                .addOnSuccessListener(successListener)
                .addOnFailureListener(failureListener);
    }

    /**
     * Operation: Update the status of an order (e.g. placed, preparing, ready_for_pickup, out_for_delivery, delivered).
     */
    public static void updateOrderStatus(String orderId, String newStatus,
                                         OnSuccessListener<Void> successListener, OnFailureListener failureListener) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("orders").document(orderId)
                .update("orderStatus", newStatus)
                .addOnSuccessListener(successListener)
                .addOnFailureListener(failureListener);
    }

    /**
     * Operation: Finalize a delivery, marking the order as delivered and releasing the partner.
     */
    public static void completeDelivery(String orderId, String partnerId,
                                        OnSuccessListener<Void> successListener, OnFailureListener failureListener) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        WriteBatch batch = db.batch();

        // Update Order status to delivered
        batch.update(db.collection("orders").document(orderId), 
                "orderStatus", "delivered");

        // Release the partner back to available
        if (partnerId != null && !partnerId.isEmpty()) {
            batch.update(db.collection("deliveryPartners").document(partnerId),
                    "currentStatus", "available",
                    "currentOrderId", "");
        }

        batch.commit()
                .addOnSuccessListener(successListener)
                .addOnFailureListener(failureListener);
    }

    /**
     * Operation: Save a generated daily Sales Report to Firestore.
     */
    public static void saveSalesReport(SalesReport report,
                                       OnSuccessListener<Void> successListener, OnFailureListener failureListener) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("salesReports").document(report.getReportId())
                .set(report)
                .addOnSuccessListener(successListener)
                .addOnFailureListener(failureListener);
    }

    /**
     * Admin Inventory Sync: Firestore transaction that decrements stockQuantity and updates isAvailable.
     */
    public static void runInventorySyncTransaction(String orderId,
                                                   com.google.android.gms.tasks.OnSuccessListener<Void> successListener,
                                                   com.google.android.gms.tasks.OnFailureListener failureListener) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        com.google.firebase.firestore.DocumentReference orderRef = db.collection("orders").document(orderId);

        db.runTransaction(transaction -> {
            com.google.firebase.firestore.DocumentSnapshot orderSnapshot = transaction.get(orderRef);
            if (!orderSnapshot.exists()) {
                throw new com.google.firebase.firestore.FirebaseFirestoreException(
                        "Order not found",
                        com.google.firebase.firestore.FirebaseFirestoreException.Code.NOT_FOUND
                );
            }

            String currentStatus = orderSnapshot.getString("status");
            if (currentStatus == null) {
                currentStatus = orderSnapshot.getString("orderStatus");
            }

            if (!"ordered".equals(currentStatus)) {
                // Fetch items
                Object itemsObj = orderSnapshot.get("items");
                java.util.Map<String, Long> productQuantities = new java.util.HashMap<>();

                if (itemsObj instanceof java.util.Map) {
                    java.util.Map<?, ?> map = (java.util.Map<?, ?>) itemsObj;
                    for (java.util.Map.Entry<?, ?> entry : map.entrySet()) {
                        if (entry.getKey() instanceof String && entry.getValue() instanceof Number) {
                            productQuantities.put((String) entry.getKey(), ((Number) entry.getValue()).longValue());
                        }
                    }
                } else if (itemsObj instanceof java.util.List) {
                    java.util.List<?> list = (java.util.List<?>) itemsObj;
                    for (Object item : list) {
                        if (item instanceof String) {
                            String prodId = (String) item;
                            productQuantities.put(prodId, productQuantities.getOrDefault(prodId, 0L) + 1L);
                        }
                    }
                }

                // Decrement stock in transaction
                for (java.util.Map.Entry<String, Long> entry : productQuantities.entrySet()) {
                    String productId = entry.getKey();
                    long quantity = entry.getValue();

                    com.google.firebase.firestore.DocumentReference productRef = db.collection("products").document(productId);
                    com.google.firebase.firestore.DocumentSnapshot productSnapshot = transaction.get(productRef);

                    long currentStock = 0;
                    if (productSnapshot.exists()) {
                        Long stockVal = productSnapshot.getLong("stockQuantity");
                        if (stockVal != null) {
                            currentStock = stockVal;
                        }
                    } else {
                        // Fallback check in "inventory" collection
                        com.google.firebase.firestore.DocumentReference invRef = db.collection("inventory").document(productId);
                        com.google.firebase.firestore.DocumentSnapshot invSnapshot = transaction.get(invRef);
                        if (invSnapshot.exists()) {
                            Long stockVal = invSnapshot.getLong("stockQuantity");
                            if (stockVal != null) {
                                currentStock = stockVal;
                            }
                        }
                    }

                    long newStock = Math.max(0, currentStock - quantity);
                    boolean isAvailable = newStock > 0;

                    java.util.Map<String, Object> productUpdates = new java.util.HashMap<>();
                    productUpdates.put("stockQuantity", (int) newStock);
                    productUpdates.put("isAvailable", isAvailable);

                    if (productSnapshot.exists()) {
                        transaction.update(productRef, productUpdates);
                    } else {
                        productUpdates.put("productId", productId);
                        transaction.set(productRef, productUpdates);
                        // Also sync to inventory collection for backward compatibility with existing vendor screens
                        transaction.set(db.collection("inventory").document(productId), productUpdates, com.google.firebase.firestore.SetOptions.merge());
                    }
                }

                // Transition status
                transaction.update(orderRef, "status", "ordered");
                transaction.update(orderRef, "orderStatus", "ordered");
            }
            return null;
        }).addOnSuccessListener(aVoid -> successListener.onSuccess(null))
          .addOnFailureListener(failureListener);
    }

    /**
     * Admin Order Control Panel: Mutate order status
     */
    public static void updateOrderControlStatus(String orderId, String newStatus,
                                                com.google.android.gms.tasks.OnSuccessListener<Void> successListener,
                                                com.google.android.gms.tasks.OnFailureListener failureListener) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        java.util.Map<String, Object> updates = new java.util.HashMap<>();
        updates.put("status", newStatus);
        updates.put("orderStatus", newStatus);

        db.collection("orders").document(orderId)
                .update(updates)
                .addOnSuccessListener(successListener)
                .addOnFailureListener(failureListener);
    }

    /**
     * Admin Order Control Panel: Assign available deliveryDriverId
     */
    public static void assignOrderDriver(String orderId, String driverId,
                                         com.google.android.gms.tasks.OnSuccessListener<Void> successListener,
                                         com.google.android.gms.tasks.OnFailureListener failureListener) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        java.util.Map<String, Object> updates = new java.util.HashMap<>();
        updates.put("deliveryDriverId", driverId);
        updates.put("deliveryPartnerId", driverId);

        db.collection("orders").document(orderId)
                .update(updates)
                .addOnSuccessListener(successListener)
                .addOnFailureListener(failureListener);
    }
}
