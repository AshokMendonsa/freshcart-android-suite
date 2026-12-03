package com.example.freshcart.firebase;

import com.example.freshcart.models.Order;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.List;

/**
 * Repository for order-related Firestore CRUD operations under the "orders" collection.
 */
public class OrderRepository {

    private static final String COLLECTION = "orders";

    private OrderRepository() {}

    /**
     * Places a new order in Firestore.
     */
    public static void placeOrder(Order order, OrderCallback callback) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        
        // Auto-generate document ID if empty
        String docId = (order.getOrderId() != null && !order.getOrderId().isEmpty()) 
                ? order.getOrderId() 
                : db.collection(COLLECTION).document().getId();

        order.setOrderId(docId);

        db.collection(COLLECTION).document(docId)
                .set(order)
                .addOnSuccessListener(aVoid -> {
                    if (callback != null) callback.onSuccess(docId);
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onFailure(e.getMessage());
                });
    }

    /**
     * Fetches order history for a given user UID, sorted by timestamp placed descending.
     */
    public static void getUserOrders(String uid, OrderListCallback callback) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .whereEqualTo("userId", uid)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<Order> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : snapshot) {
                        Order o = doc.toObject(Order.class);
                        if (o != null) {
                            o.setOrderId(doc.getId());
                            list.add(o);
                        }
                    }
                    // Sort descending by timestampPlaced
                    list.sort((o1, o2) -> Long.compare(o2.getTimestampPlaced(), o1.getTimestampPlaced()));
                    if (callback != null) callback.onResult(list);
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onResult(new ArrayList<>());
                });
    }

    /**
     * Listens for real-time updates to a specific order (for OrderTrackingActivity).
     */
    public static com.google.firebase.firestore.ListenerRegistration listenToOrder(
            String orderId, SingleOrderCallback callback) {
        return FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(orderId)
                .addSnapshotListener((doc, error) -> {
                    if (error != null || doc == null || !doc.exists()) {
                        if (callback != null) callback.onResult(null);
                        return;
                    }
                    Order o = doc.toObject(Order.class);
                    if (o != null) o.setOrderId(doc.getId());
                    if (callback != null) callback.onResult(o);
                });
    }

    /**
     * Fetches all orders for Admin view.
     */
    public static void getAllOrders(OrderListCallback callback) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .get()
                .addOnSuccessListener(snapshot -> {
                    List<Order> list = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : snapshot) {
                        Order o = doc.toObject(Order.class);
                        if (o != null) {
                            o.setOrderId(doc.getId());
                            list.add(o);
                        }
                    }
                    list.sort((o1, o2) -> Long.compare(o2.getTimestampPlaced(), o1.getTimestampPlaced()));
                    if (callback != null) callback.onResult(list);
                })
                .addOnFailureListener(e -> {
                    if (callback != null) callback.onResult(new ArrayList<>());
                });
    }

    /**
     * Updates an order's status in Firestore.
     */
    public static void updateOrderStatus(String orderId, String newStatus, Runnable onSuccess, FailureCallback onFailure) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION)
                .document(orderId)
                .update("orderStatus", newStatus, "status", newStatus)
                .addOnSuccessListener(aVoid -> { if (onSuccess != null) onSuccess.run(); })
                .addOnFailureListener(e -> { if (onFailure != null) onFailure.onError(e.getMessage()); });
    }

    // Callbacks

    public interface OrderCallback {
        void onSuccess(String orderId);
        void onFailure(String errorMessage);
    }

    public interface OrderListCallback {
        void onResult(List<Order> orders);
    }

    public interface SingleOrderCallback {
        void onResult(Order order);
    }

    public interface FailureCallback {
        void onError(String message);
    }
}
