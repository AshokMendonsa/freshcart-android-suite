package com.example.freshcart.repository

import com.example.freshcart.models.CartItem
import com.example.freshcart.models.Order
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot

object KotlinOrderRepository {

    private const val COLLECTION = "orders"
    private const val INVENTORY_COLLECTION = "products"
    private val db get() = FirebaseFirestore.getInstance()

    fun getAllOrders(onSuccess: (List<Order>) -> Unit, onFailure: (String) -> Unit) {
        db.collection(COLLECTION)
            .get()
            .addOnSuccessListener { snapshot: QuerySnapshot ->
                val list = snapshot.documents.mapNotNull { doc ->
                    val order = doc.toObject(Order::class.java)
                    order?.apply { orderId = doc.id }
                }.sortedByDescending { it.timestampPlaced }
                onSuccess(list)
            }
            .addOnFailureListener { e -> onFailure(e.localizedMessage ?: "Failed to fetch orders") }
    }

    fun getOrdersByCustomer(userId: String, onSuccess: (List<Order>) -> Unit, onFailure: (String) -> Unit) {
        db.collection(COLLECTION)
            .whereEqualTo("userId", userId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    onFailure(error.localizedMessage ?: "Failed to fetch customer orders")
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    val order = doc.toObject(Order::class.java)
                    order?.apply { orderId = doc.id }
                }?.sortedByDescending { it.timestampPlaced } ?: emptyList()
                onSuccess(list)
            }
    }

    fun updateOrderStatus(orderId: String, newStatus: String, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        db.collection(COLLECTION).document(orderId)
            .update("orderStatus", newStatus, "status", newStatus)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e -> onFailure(e.localizedMessage ?: "Failed to update order status") }
    }

    fun deleteOrder(orderId: String, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        db.collection(COLLECTION).document(orderId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e -> onFailure(e.localizedMessage ?: "Failed to delete order") }
    }

    /**
     * Stock-guarded atomic order placement:
     * 1. Reads current stock for all cart items in a Firestore transaction.
     * 2. Dynamically provisions unseeded/meal kit catalog items so checkout never fails on valid cart items.
     * 3. Decrements stock and marks product unavailable if stock reaches 0.
     * 4. Auto-accepts the order immediately (orderStatus: "confirmed", timestampAccepted: now).
     */
    fun placeOrderAtomic(order: Order, cartItems: List<CartItem>, onSuccess: (String) -> Unit, onFailure: (String) -> Unit) {
        val orderRef = db.collection(COLLECTION).document()
        order.orderId = orderRef.id
        
        // Auto-accept by default if stock is available
        order.status = "confirmed"
        order.orderStatus = "confirmed"
        order.timestampAccepted = System.currentTimeMillis()

        db.runTransaction { transaction ->
            // All Reads first (mandatory for Firestore transactions)
            val productSnapshots = mutableListOf<Pair<CartItem, com.google.firebase.firestore.DocumentSnapshot>>()
            val missingProductItems = mutableListOf<CartItem>()

            for (item in cartItems) {
                val productId = item.product.productId?.takeIf { it.isNotEmpty() } ?: item.product.id
                if (!productId.isNullOrEmpty()) {
                    val prodRef = db.collection(INVENTORY_COLLECTION).document(productId)
                    val snapshot = transaction.get(prodRef)
                    
                    if (!snapshot.exists()) {
                        // Check fallback in inventory collection
                        val invRef = db.collection("inventory").document(productId)
                        val invSnap = transaction.get(invRef)
                        if (!invSnap.exists()) {
                            missingProductItems.add(item)
                        } else {
                            productSnapshots.add(Pair(item, invSnap))
                        }
                    } else {
                        productSnapshots.add(Pair(item, snapshot))
                    }
                }
            }

            // Stock validation for existing products
            for ((item, snapshot) in productSnapshots) {
                val stockQty = snapshot.getLong("stockQuantity")
                    ?: snapshot.getLong("stock")
                    ?: (if (snapshot.getBoolean("isActive") == true || snapshot.getBoolean("inStock") == true || snapshot.getBoolean("isAvailable") == true) 100L else 0L)
                val isActive = snapshot.getBoolean("isActive")
                    ?: snapshot.getBoolean("inStock")
                    ?: snapshot.getBoolean("isAvailable")
                    ?: (stockQty > 0)
                val isAvailable = snapshot.getBoolean("isAvailable")
                    ?: snapshot.getBoolean("inStock")
                    ?: snapshot.getBoolean("isActive")
                    ?: (stockQty > 0)

                val itemName = item.product.productName
                    ?: item.product.name
                    ?: snapshot.getString("productName")
                    ?: snapshot.getString("name")
                    ?: "Selected Item"

                if (!isActive || !isAvailable || stockQty <= 0) {
                    throw com.google.firebase.firestore.FirebaseFirestoreException(
                        "'$itemName' is currently OUT OF STOCK. Order cannot be auto-accepted.",
                        com.google.firebase.firestore.FirebaseFirestoreException.Code.ABORTED
                    )
                }

                if (stockQty < item.quantity) {
                    throw com.google.firebase.firestore.FirebaseFirestoreException(
                        "Insufficient stock for '$itemName'. Only $stockQty left in stock (Requested: ${item.quantity}).",
                        com.google.firebase.firestore.FirebaseFirestoreException.Code.ABORTED
                    )
                }
            }

            // All Writes (Deduct stock, update availability, auto-provision missing items, create order)
            val now = System.currentTimeMillis()
            val outOfStockAlerts = mutableListOf<Triple<String, String, String>>()

            for ((item, snapshot) in productSnapshots) {
                val stockQty = snapshot.getLong("stockQuantity")
                    ?: snapshot.getLong("stock")
                    ?: 100L
                val newStock = (stockQty - item.quantity).coerceAtLeast(0L)
                val isStillInStock = newStock > 0

                val updates = hashMapOf<String, Any>(
                    "stockQuantity" to newStock,
                    "stock" to newStock,
                    "isAvailable" to isStillInStock,
                    "isActive" to isStillInStock,
                    "inStock" to isStillInStock,
                    "lastUpdated" to now
                )

                val prodRef = db.collection(INVENTORY_COLLECTION).document(snapshot.id)
                transaction.update(prodRef, updates)

                // Sync to inventory collection for backwards compatibility
                val invRef = db.collection("inventory").document(snapshot.id)
                transaction.set(invRef, updates, com.google.firebase.firestore.SetOptions.merge())

                if (newStock <= 0L) {
                    val vendorId = snapshot.getString("vendorId") ?: snapshot.getString("sellerId") ?: item.product.vendorId ?: ""
                    val itemName = item.product.productName ?: item.product.name ?: snapshot.getString("productName") ?: snapshot.getString("name") ?: "Product"
                    outOfStockAlerts.add(Triple(vendorId, itemName, snapshot.id))
                }
            }

            // Auto-provision unseeded / meal kit items into Firestore catalog with remaining stock
            for (item in missingProductItems) {
                val pId = item.product.productId?.takeIf { it.isNotEmpty() } ?: item.product.id ?: "prod_${System.currentTimeMillis()}"
                val pName = item.product.productName ?: item.product.name ?: "Fresh Organic Item"
                val pPrice = if (item.product.price > 0) item.product.price else item.product.unitPrice
                val pUnit = item.product.unit ?: "1 pc"
                val pCategory = item.product.category ?: "Organic"
                val pImg = item.product.customImageUrl ?: item.product.imageName ?: ""
                val initialStock = 100L
                val remainingStock = (initialStock - item.quantity).coerceAtLeast(0L)
                val isStillInStock = remainingStock > 0

                val productData = hashMapOf<String, Any>(
                    "productId" to pId,
                    "id" to pId,
                    "productName" to pName,
                    "name" to pName,
                    "category" to pCategory,
                    "description" to "FreshCart farm-fresh produce & curated kit ingredient",
                    "unitPrice" to pPrice,
                    "price" to pPrice,
                    "unit" to pUnit,
                    "stockQuantity" to remainingStock,
                    "stock" to remainingStock,
                    "isActive" to isStillInStock,
                    "isAvailable" to isStillInStock,
                    "inStock" to isStillInStock,
                    "lastUpdated" to now,
                    "customImageUrl" to pImg,
                    "imageName" to pImg,
                    "brand" to "FreshCart Organic"
                )

                val prodRef = db.collection(INVENTORY_COLLECTION).document(pId)
                transaction.set(prodRef, productData, com.google.firebase.firestore.SetOptions.merge())

                val invRef = db.collection("inventory").document(pId)
                transaction.set(invRef, productData, com.google.firebase.firestore.SetOptions.merge())

                if (remainingStock <= 0L) {
                    val vendorId = item.product.vendorId ?: ""
                    outOfStockAlerts.add(Triple(vendorId, pName, pId))
                }
            }

            // Create Auto-Accepted Order
            transaction.set(orderRef, order)
            Pair(orderRef.id, outOfStockAlerts)
        }.addOnSuccessListener { (createdOrderId, outOfStockAlerts) ->
            val shortId = if (createdOrderId.length > 8) createdOrderId.take(8).uppercase() else createdOrderId.uppercase()
            val totalStr = String.format(java.util.Locale.getDefault(), "%,.2f", order.totalAmount)

            // 1. Notification for Customer
            val customerId = order.userId
            if (!customerId.isNullOrEmpty()) {
                com.example.freshcart.utils.FreshCartNotificationManager.recordNotification(
                    userId = customerId,
                    title = "Order Confirmed",
                    message = "Your order #$shortId of ₹$totalStr has been confirmed and is being packed fresh.",
                    type = "order",
                    orderId = createdOrderId,
                    showPush = false
                )
            }

            // 2. Notification for Delivery Partner (if assigned)
            val driverId = order.deliveryPartnerId ?: order.deliveryDriverId
            if (!driverId.isNullOrEmpty() && !driverId.equals("Unassigned", ignoreCase = true)) {
                com.example.freshcart.utils.FreshCartNotificationManager.recordNotification(
                    userId = driverId,
                    title = "New Order Assigned",
                    message = "Order #$shortId (₹$totalStr) is assigned to you. Head to pickup hub.",
                    type = "order",
                    orderId = createdOrderId,
                    showPush = false
                )
            }

            // 3. Out of stock notifications to Vendors & Admins
            for ((vendorId, pName, pId) in outOfStockAlerts) {
                val targetVendor = if (vendorId.isNotEmpty()) vendorId else (order.vendorId ?: "vendor_main")
                com.example.freshcart.utils.FreshCartNotificationManager.recordNotification(
                    userId = targetVendor,
                    title = "⚠️ Product Out of Stock!",
                    message = "'$pName' has reached 0 stock and is now OUT OF STOCK. Please restock immediately.",
                    type = "inventory_alert",
                    orderId = createdOrderId,
                    showPush = true
                )
                if (targetVendor != "vendor_main" && targetVendor != "admin") {
                    com.example.freshcart.utils.FreshCartNotificationManager.recordNotification(
                        userId = "vendor_main",
                        title = "⚠️ Product Out of Stock!",
                        message = "'$pName' (Vendor: $targetVendor) is now out of stock.",
                        type = "inventory_alert",
                        orderId = createdOrderId,
                        showPush = false
                    )
                }
            }

            onSuccess(createdOrderId)
        }.addOnFailureListener { e ->
            val errorMsg = e.message ?: e.localizedMessage ?: "Order failed due to stock unavailability"
            onFailure(errorMsg)
        }
    }
}
