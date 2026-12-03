package com.example.freshcart.repository

import com.example.freshcart.models.Product
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.QuerySnapshot

object KotlinProductRepository {

    private const val COLLECTION = "products"
    private val db get() = FirebaseFirestore.getInstance()

    fun getAllProducts(onSuccess: (List<Product>) -> Unit, onFailure: (String) -> Unit) {
        db.collection(COLLECTION)
            .get()
            .addOnSuccessListener { snapshot: QuerySnapshot ->
                val list = snapshot.documents.mapNotNull { doc ->
                    val product = doc.toObject(Product::class.java)
                    product?.apply { productId = doc.id }
                }
                onSuccess(list)
            }
            .addOnFailureListener { e ->
                onFailure(e.localizedMessage ?: "Failed to fetch products")
            }
    }

    fun addProduct(product: Product, onSuccess: (String) -> Unit, onFailure: (String) -> Unit) {
        val docRef = db.collection(COLLECTION).document()
        product.productId = docRef.id
        docRef.set(product)
            .addOnSuccessListener { onSuccess(docRef.id) }
            .addOnFailureListener { e -> onFailure(e.localizedMessage ?: "Failed to add product") }
    }

    fun updateProduct(product: Product, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        if (product.productId.isNullOrEmpty()) {
            onFailure("Invalid Product ID")
            return
        }
        db.collection(COLLECTION).document(product.productId)
            .set(product)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e -> onFailure(e.localizedMessage ?: "Failed to update product") }
    }

    fun deleteProduct(productId: String, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        if (productId.isEmpty()) {
            onFailure("Invalid Product ID")
            return
        }
        db.collection(COLLECTION).document(productId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e -> onFailure(e.localizedMessage ?: "Failed to delete product") }
    }

    fun toggleProductStatus(productId: String, isActive: Boolean, onSuccess: () -> Unit, onFailure: (String) -> Unit) {
        db.collection(COLLECTION).document(productId)
            .update("isActive", isActive, "lastUpdated", System.currentTimeMillis())
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e -> onFailure(e.localizedMessage ?: "Failed to update product status") }
    }
}
