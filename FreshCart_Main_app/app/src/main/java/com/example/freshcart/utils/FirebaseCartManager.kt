package com.example.freshcart.utils

import android.content.Context
import com.example.freshcart.models.Product
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions

/**
 * FirebaseCartManager - replaces SQLite-based CartManager.
 * Cart items are stored in Firestore under: users/{uid}/cart/{productId}
 * This allows real-time sync across devices and visibility to the Support App.
 *
 * Document structure:
 * {
 *   productId: String,
 *   productName: String,
 *   unitPrice: Double,
 *   unit: String,
 *   customImageUrl: String?,
 *   quantity: Int,
 *   isSaved: Boolean,
 *   addedAt: Long
 * }
 */
object FirebaseCartManager {

    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun currentUid(context: Context? = null): String? {
        if (context != null && appContext == null) {
            appContext = context.applicationContext
        }
        val authUid = FirebaseAuth.getInstance().currentUser?.uid
        if (!authUid.isNullOrEmpty()) return authUid

        val ctx = context ?: appContext
        if (ctx != null) {
            val session = SessionManager(ctx)
            val sessionUid = session.firebaseUid
            if (!sessionUid.isNullOrEmpty()) return sessionUid
            val localId = session.userId
            if (localId > 0) return "user-$localId"
        }
        return null
    }

    private fun cartRef(uid: String) =
        db.collection("users").document(uid).collection("cart")

    // Data class for a Firestore cart document

    data class FirebaseCartItem(
        var productId: String = "",
        var productName: String = "",
        var unitPrice: Double = 0.0,
        var unit: String = "unit",
        var customImageUrl: String? = null,
        var category: String = "General",
        var quantity: Int = 1,
        var isSaved: Boolean = false,
        var addedAt: Long = System.currentTimeMillis(),
        var stockQuantity: Int = 100,
        var isActive: Boolean = true
    ) {
        val inStock: Boolean get() = isActive && stockQuantity > 0
    }

    // Write Operations

    @JvmOverloads
    fun addToCart(product: Product, context: Context? = null, onComplete: ((Boolean) -> Unit)? = null) {
        if (context != null && appContext == null) appContext = context.applicationContext
        val uid = currentUid(context) ?: return
        val productId = product.productId ?: product.id ?: return

        val docRef = cartRef(uid).document(productId)
        val productRef = db.collection("products").document(productId)

        productRef.get().addOnSuccessListener { prodSnap ->
            val liveStock = if (prodSnap.exists()) {
                prodSnap.getLong("stockQuantity")?.toInt() ?: prodSnap.getLong("stock")?.toInt() ?: product.stockQuantity
            } else {
                product.stockQuantity
            }
            val liveActive = if (prodSnap.exists()) {
                prodSnap.getBoolean("isActive") ?: prodSnap.getBoolean("inStock") ?: product.isActive
            } else {
                product.isActive
            }

            if (!liveActive || liveStock <= 0) {
                val ctx = context ?: appContext
                if (ctx != null) {
                    android.widget.Toast.makeText(ctx, "Sorry, '${product.name ?: product.productName}' is currently out of stock!", android.widget.Toast.LENGTH_SHORT).show()
                }
                onComplete?.invoke(false)
                return@addOnSuccessListener
            }

            docRef.get().addOnSuccessListener { snap ->
                if (snap.exists()) {
                    val currentQty = snap.getLong("quantity")?.toInt() ?: 1
                    val isSaved = snap.getBoolean("isSaved") ?: false

                    if (currentQty >= liveStock) {
                        val ctx = context ?: appContext
                        if (ctx != null) {
                            android.widget.Toast.makeText(ctx, "Cannot add more. Only $liveStock items available in stock.", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        onComplete?.invoke(false)
                        return@addOnSuccessListener
                    }

                    val updates = hashMapOf<String, Any>(
                        "quantity" to (currentQty + 1).coerceAtMost(liveStock),
                        "stockQuantity" to liveStock,
                        "isActive" to liveActive
                    )
                    if (isSaved) {
                        updates["isSaved"] = false
                    }

                    docRef.update(updates)
                        .addOnSuccessListener { onComplete?.invoke(true) }
                        .addOnFailureListener { onComplete?.invoke(false) }
                } else {
                    val item = hashMapOf(
                        "productId" to productId,
                        "productName" to (product.name ?: product.productName ?: "Product"),
                        "unitPrice" to (product.price.takeIf { it > 0 } ?: product.unitPrice),
                        "unit" to (product.unit ?: "unit"),
                        "customImageUrl" to product.customImageUrl,
                        "category" to (product.category ?: "General"),
                        "quantity" to 1,
                        "isSaved" to false,
                        "addedAt" to System.currentTimeMillis(),
                        "stockQuantity" to liveStock,
                        "isActive" to liveActive
                    )
                    docRef.set(item, SetOptions.merge())
                        .addOnSuccessListener { onComplete?.invoke(true) }
                        .addOnFailureListener { onComplete?.invoke(false) }
                }
            }.addOnFailureListener { onComplete?.invoke(false) }
        }.addOnFailureListener {
            if (!product.isInStock || product.stockQuantity <= 0) {
                val ctx = context ?: appContext
                if (ctx != null) {
                    android.widget.Toast.makeText(ctx, "Sorry, '${product.name}' is out of stock!", android.widget.Toast.LENGTH_SHORT).show()
                }
                onComplete?.invoke(false)
                return@addOnFailureListener
            }
            docRef.get().addOnSuccessListener { snap ->
                val currentQty = snap.getLong("quantity")?.toInt() ?: 1
                if (currentQty >= product.stockQuantity && product.stockQuantity > 0) {
                    val ctx = context ?: appContext
                    if (ctx != null) {
                        android.widget.Toast.makeText(ctx, "Cannot add more. Only ${product.stockQuantity} items in stock.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    onComplete?.invoke(false)
                    return@addOnSuccessListener
                }
                val updates = hashMapOf<String, Any>(
                    "quantity" to (currentQty + 1).coerceAtMost(product.stockQuantity)
                )
                docRef.update(updates).addOnSuccessListener { onComplete?.invoke(true) }.addOnFailureListener { onComplete?.invoke(false) }
            }.addOnFailureListener { onComplete?.invoke(false) }
        }
    }

    @JvmOverloads
    fun removeFromCart(productId: String, context: Context? = null, onComplete: ((Boolean) -> Unit)? = null) {
        if (context != null && appContext == null) appContext = context.applicationContext
        val uid = currentUid(context) ?: return
        cartRef(uid).document(productId).delete()
            .addOnSuccessListener { onComplete?.invoke(true) }
            .addOnFailureListener { onComplete?.invoke(false) }
    }

    @JvmOverloads
    fun updateQuantity(productId: String, newQty: Int, context: Context? = null, onComplete: ((Boolean) -> Unit)? = null) {
        if (context != null && appContext == null) appContext = context.applicationContext
        val uid = currentUid(context) ?: return
        if (newQty <= 0) {
            removeFromCart(productId, context, onComplete)
            return
        }

        val docRef = cartRef(uid).document(productId)
        db.collection("products").document(productId).get().addOnSuccessListener { prodSnap ->
            val maxStock = if (prodSnap.exists()) {
                prodSnap.getLong("stockQuantity")?.toInt() ?: prodSnap.getLong("stock")?.toInt() ?: 100
            } else {
                100
            }
            val isActive = if (prodSnap.exists()) {
                prodSnap.getBoolean("isActive") ?: prodSnap.getBoolean("inStock") ?: true
            } else {
                true
            }

            if (!isActive || maxStock <= 0) {
                toggleSaved(productId, true, context)
                val ctx = context ?: appContext
                if (ctx != null) {
                    android.widget.Toast.makeText(ctx, "Item is out of stock and moved to Saved for Later.", android.widget.Toast.LENGTH_SHORT).show()
                }
                onComplete?.invoke(false)
                return@addOnSuccessListener
            }

            val validQty = if (newQty > maxStock) {
                val ctx = context ?: appContext
                if (ctx != null) {
                    android.widget.Toast.makeText(ctx, "Maximum available stock ($maxStock) reached.", android.widget.Toast.LENGTH_SHORT).show()
                }
                maxStock
            } else {
                newQty
            }

            docRef.update(
                mapOf(
                    "quantity" to validQty,
                    "stockQuantity" to maxStock,
                    "isActive" to isActive
                )
            )
                .addOnSuccessListener { onComplete?.invoke(true) }
                .addOnFailureListener { onComplete?.invoke(false) }
        }.addOnFailureListener {
            docRef.update("quantity", newQty)
                .addOnSuccessListener { onComplete?.invoke(true) }
                .addOnFailureListener { onComplete?.invoke(false) }
        }
    }

    @JvmOverloads
    fun toggleSaved(productId: String, toSaved: Boolean, context: Context? = null, onComplete: ((Boolean) -> Unit)? = null) {
        if (context != null && appContext == null) appContext = context.applicationContext
        val uid = currentUid(context) ?: return
        cartRef(uid).document(productId).update("isSaved", toSaved)
            .addOnSuccessListener { onComplete?.invoke(true) }
            .addOnFailureListener { onComplete?.invoke(false) }
    }

    @JvmOverloads
    fun clearCart(context: Context? = null, onComplete: ((Boolean) -> Unit)? = null) {
        if (context != null && appContext == null) appContext = context.applicationContext
        val uid = currentUid(context) ?: run { onComplete?.invoke(false); return }
        cartRef(uid).whereEqualTo("isSaved", false).get()
            .addOnSuccessListener { snapshot ->
                val batch = db.batch()
                for (doc in snapshot.documents) {
                    batch.delete(doc.reference)
                }
                batch.commit()
                    .addOnSuccessListener { onComplete?.invoke(true) }
                    .addOnFailureListener { onComplete?.invoke(false) }
            }
            .addOnFailureListener { onComplete?.invoke(false) }
    }

    /**
     * Cleanses out-of-stock items from the active cart and moves them to "Saved for Later".
     * Callback is provided the list of product names that were moved.
     */
    @JvmOverloads
    fun cleanseOutOfStockItems(context: Context? = null, onComplete: ((List<String>) -> Unit)? = null) {
        if (context != null && appContext == null) appContext = context.applicationContext
        val uid = currentUid(context) ?: run { onComplete?.invoke(emptyList()); return }

        cartRef(uid).whereEqualTo("isSaved", false).get().addOnSuccessListener { cartSnap ->
            if (cartSnap.isEmpty) {
                onComplete?.invoke(emptyList())
                return@addOnSuccessListener
            }

            db.collection("products").get().addOnSuccessListener { prodSnap ->
                val prodMap = prodSnap.documents.associateBy { it.id }
                val movedItems = mutableListOf<String>()
                val batch = db.batch()

                for (doc in cartSnap.documents) {
                    val pId = doc.getString("productId") ?: doc.id
                    val pDoc = prodMap[pId]
                    val stock = pDoc?.getLong("stockQuantity")?.toInt() ?: pDoc?.getLong("stock")?.toInt() ?: doc.getLong("stockQuantity")?.toInt() ?: 100
                    val isActive = pDoc?.getBoolean("isActive") ?: pDoc?.getBoolean("inStock") ?: doc.getBoolean("isActive") ?: true
                    val pName = doc.getString("productName") ?: pDoc?.getString("productName") ?: "Product"

                    if (!isActive || stock <= 0) {
                        batch.update(doc.reference, mapOf("isSaved" to true, "stockQuantity" to 0, "isActive" to false))
                        movedItems.add(pName)
                    } else {
                        batch.update(doc.reference, mapOf("stockQuantity" to stock, "isActive" to true))
                    }
                }

                batch.commit().addOnCompleteListener {
                    onComplete?.invoke(movedItems)
                }
            }.addOnFailureListener {
                onComplete?.invoke(emptyList())
            }
        }.addOnFailureListener {
            onComplete?.invoke(emptyList())
        }
    }

    // Read / Listen Operations

    /**
     * Attaches a real-time listener to the given badge TextView and updates its text and visibility.
     * Returns the ListenerRegistration so it can be cleaned up on destroy.
     */
    @JvmStatic
    fun setupCartBadge(activity: android.app.Activity, badgeViewId: Int): ListenerRegistration? {
        return listenToCart(savedOnly = false, context = activity) { items ->
            val badge = activity.findViewById<android.widget.TextView>(badgeViewId)
            if (badge != null) {
                val count = items.sumOf { it.quantity }
                if (count > 0) {
                    badge.text = count.toString()
                    badge.visibility = android.view.View.VISIBLE
                } else {
                    badge.visibility = android.view.View.GONE
                }
            }
        }
    }

    /**
     * Attaches a real-time listener for the user's cart.
     * Returns a ListenerRegistration that must be removed on Activity destroy.
     */
    @JvmOverloads
    fun listenToCart(
        savedOnly: Boolean = false,
        context: Context? = null,
        onUpdate: (List<FirebaseCartItem>) -> Unit
    ): ListenerRegistration? {
        if (context != null && appContext == null) appContext = context.applicationContext
        val uid = currentUid(context) ?: run { onUpdate(emptyList()); return null }
        return cartRef(uid)
            .whereEqualTo("isSaved", savedOnly)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) {
                    onUpdate(emptyList())
                    return@addSnapshotListener
                }
                val items = snapshot.documents.mapNotNull { doc ->
                    try {
                        FirebaseCartItem(
                            productId = doc.getString("productId") ?: doc.id,
                            productName = doc.getString("productName") ?: "Product",
                            unitPrice = doc.getDouble("unitPrice") ?: 0.0,
                            unit = doc.getString("unit") ?: "unit",
                            customImageUrl = doc.getString("customImageUrl"),
                            category = doc.getString("category") ?: "General",
                            quantity = doc.getLong("quantity")?.toInt() ?: 1,
                            isSaved = doc.getBoolean("isSaved") ?: false,
                            addedAt = doc.getLong("addedAt") ?: 0L,
                            stockQuantity = doc.getLong("stockQuantity")?.toInt() ?: 100,
                            isActive = doc.getBoolean("isActive") ?: true
                        )
                    } catch (e: Exception) {
                        null
                    }
                }.sortedBy { it.addedAt }
                onUpdate(items)
            }
    }

    /** One-time fetch of cart items (for checkout use) */
    @JvmOverloads
    fun getCartItemsOnce(savedOnly: Boolean = false, context: Context? = null, onResult: (List<FirebaseCartItem>) -> Unit) {
        if (context != null && appContext == null) appContext = context.applicationContext
        val uid = currentUid(context) ?: run { onResult(emptyList()); return }
        cartRef(uid)
            .whereEqualTo("isSaved", savedOnly)
            .get()
            .addOnSuccessListener { snapshot ->
                val items = snapshot.documents.mapNotNull { doc ->
                    try {
                        FirebaseCartItem(
                            productId = doc.getString("productId") ?: doc.id,
                            productName = doc.getString("productName") ?: "Product",
                            unitPrice = doc.getDouble("unitPrice") ?: 0.0,
                            unit = doc.getString("unit") ?: "unit",
                            customImageUrl = doc.getString("customImageUrl"),
                            category = doc.getString("category") ?: "General",
                            quantity = doc.getLong("quantity")?.toInt() ?: 1,
                            isSaved = doc.getBoolean("isSaved") ?: false,
                            addedAt = doc.getLong("addedAt") ?: 0L,
                            stockQuantity = doc.getLong("stockQuantity")?.toInt() ?: 100,
                            isActive = doc.getBoolean("isActive") ?: true
                        )
                    } catch (e: Exception) {
                        null
                    }
                }
                onResult(items)
            }
            .addOnFailureListener { onResult(emptyList()) }
    }

    /** Convenience - also called from legacy Java CartManager add path */
    fun addToCartFromLegacy(context: Context, product: Product) {
        addToCart(product, context)
    }
}
