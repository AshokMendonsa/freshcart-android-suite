package com.example.freshcart.ui.vendor

import android.content.Context
import android.content.res.ColorStateList
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import android.content.Intent
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.models.Product
import com.example.freshcart.utils.SessionManager
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import java.util.UUID

class VendorInventoryTabManager(
    private val container: View,
    private val context: Context
) : VendorProductAdapter.OnProductActionListener {

    private val db = FirebaseFirestore.getInstance()
    private val session = SessionManager(context)

    private var adapter: VendorProductAdapter? = null
    private val allProducts = mutableListOf<Product>()
    private var currentFilter = "ALL" // ALL, INSTOCK, OUTSTOCK
    private var currentUid = ""
    private var userRole = ""
    private var productsListener: ListenerRegistration? = null
    private var isSetup = false

    private var chipFilterAll: TextView? = null
    private var chipFilterInStock: TextView? = null
    private var chipFilterOutStock: TextView? = null
    private var rvVendorInventory: RecyclerView? = null
    private var layoutEmptyInv: View? = null
    private var fabAddProduct: ExtendedFloatingActionButton? = null

    fun setupIfNeeded() {
        if (isSetup) return
        isSetup = true

        userRole = session.userRole
        val user = FirebaseAuth.getInstance().currentUser
        currentUid = user?.uid ?: session.firebaseUid

        initViews()
        setupListeners()
    }

    private fun initViews() {
        val btnHeaderCart = container.findViewById<View>(R.id.btnHeaderCart)
        btnHeaderCart?.setOnClickListener {
            if (context is android.app.Activity) {
                com.example.freshcart.utils.NavigationUtils.openCartTab(context)
            } else {
                val intent = Intent(context, com.example.freshcart.activities.HomeActivity::class.java).apply {
                    putExtra("open_tab", 2)
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
                context.startActivity(intent)
            }
        }

        val btnInvBack = container.findViewById<View>(R.id.btnInvBack)
        btnInvBack?.visibility = View.GONE // Hide in tab

        chipFilterAll = container.findViewById(R.id.chipFilterAll)
        chipFilterInStock = container.findViewById(R.id.chipFilterInStock)
        chipFilterOutStock = container.findViewById(R.id.chipFilterOutStock)
        rvVendorInventory = container.findViewById(R.id.rvVendorInventory)
        layoutEmptyInv = container.findViewById(R.id.layoutEmptyInv)
        fabAddProduct = container.findViewById(R.id.fabAddProduct)

        rvVendorInventory?.layoutManager = LinearLayoutManager(context)
        adapter = VendorProductAdapter(this)
        rvVendorInventory?.adapter = adapter

        fabAddProduct?.setOnClickListener { 
            context.startActivity(Intent(context, AddProductActivity::class.java)) 
        }

        chipFilterAll?.setOnClickListener { selectFilter("ALL") }
        chipFilterInStock?.setOnClickListener { selectFilter("INSTOCK") }
        chipFilterOutStock?.setOnClickListener { selectFilter("OUTSTOCK") }
    }

    private fun selectFilter(filter: String) {
        currentFilter = filter
        updateChipStyle(chipFilterAll, filter == "ALL")
        updateChipStyle(chipFilterInStock, filter == "INSTOCK")
        updateChipStyle(chipFilterOutStock, filter == "OUTSTOCK")
        applyFilterAndDisplay()
    }

    private fun updateChipStyle(chip: TextView?, selected: Boolean) {
        if (chip == null) return
        chip.backgroundTintList = ColorStateList.valueOf(if (selected) 0xFF059669.toInt() else 0xFFE5E7EB.toInt())
        chip.setTextColor(if (selected) 0xFFFFFFFF.toInt() else 0xFF374151.toInt())
    }

    private fun setupListeners() {
        productsListener = db.collection("products")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                allProducts.clear()
                val isAdmin = "ADMIN".equals(userRole, ignoreCase = true) || "SUPERADMIN".equals(userRole, ignoreCase = true)
                for (doc in snapshot) {
                    val p = doc.toObject(Product::class.java) ?: Product()
                    p.productId = doc.id
                    val vId = doc.getString("vendorId")
                    val belongs = isAdmin || (currentUid.isNotEmpty() && currentUid == vId)
                    if (belongs) {
                        allProducts.add(p)
                    }
                }
                applyFilterAndDisplay()
            }
    }

    private fun applyFilterAndDisplay() {
        val filtered = mutableListOf<Product>()
        for (p in allProducts) {
            val inStock = p.isInStock
            if (currentFilter == "ALL") {
                filtered.add(p)
            } else if (currentFilter == "INSTOCK" && inStock) {
                filtered.add(p)
            } else if (currentFilter == "OUTSTOCK" && !inStock) {
                filtered.add(p)
            }
        }
        adapter?.setProductList(filtered)
        layoutEmptyInv?.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onStockToggle(product: Product, inStock: Boolean) {
        if (product.productId.isNullOrEmpty()) return

        val updates = mutableMapOf<String, Any>(
            "isActive" to inStock,
            "inStock" to inStock,
            "stockQuantity" to if (inStock) 50 else 0,
            "lastUpdated" to System.currentTimeMillis()
        )

        db.collection("products").document(product.productId)
            .set(updates, SetOptions.merge())
            .addOnSuccessListener {
                Toast.makeText(context, if (inStock) "Marked In Stock" else "Marked Out of Stock", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener {
                Toast.makeText(context, "Failed to update stock", Toast.LENGTH_SHORT).show()
            }

        db.collection("inventory").document(product.productId).set(updates, SetOptions.merge())
    }

    override fun onEditClick(product: Product) {
        val intent = Intent(context, AddProductActivity::class.java).apply {
            putExtra("productId", product.productId)
            putExtra("product", product)
        }
        context.startActivity(intent)
    }

    override fun onDeleteClick(product: Product) {
        if (product.productId.isNullOrEmpty()) return
        AlertDialog.Builder(context)
            .setTitle("Delete Product")
            .setMessage("Are you sure you want to delete '${product.name}' from catalog?")
            .setPositiveButton("Delete") { _, _ ->
                db.collection("products").document(product.productId).delete()
                db.collection("inventory").document(product.productId).delete()
                Toast.makeText(context, "Product deleted", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddEditDialog(existingProduct: Product?) {
        val builder = AlertDialog.Builder(context)
        builder.setTitle(if (existingProduct == null) "Add New Product" else "Edit Product")

        val layout = LinearLayout(context)
        layout.orientation = LinearLayout.VERTICAL
        val padding = (16 * context.resources.displayMetrics.density).toInt()
        layout.setPadding(padding, padding, padding, padding)

        val etName = EditText(context).apply {
            hint = "Product Name (e.g. Fresh Apples)"
            if (existingProduct != null && existingProduct.name != null) setText(existingProduct.name)
        }
        layout.addView(etName)

        val etPrice = EditText(context).apply {
            hint = "Price (₹)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            if (existingProduct != null) setText(existingProduct.price.toInt().toString())
        }
        layout.addView(etPrice)

        val etUnit = EditText(context).apply {
            hint = "Unit (e.g. 1 kg, 500g, 1 piece)"
            if (existingProduct != null && existingProduct.unit != null) setText(existingProduct.unit)
        }
        layout.addView(etUnit)

        val etStock = EditText(context).apply {
            hint = "Initial Stock Quantity (e.g. 50)"
            inputType = InputType.TYPE_CLASS_NUMBER
            if (existingProduct != null) setText(existingProduct.stockQuantity.toString())
        }
        layout.addView(etStock)

        val etCat = EditText(context).apply {
            hint = "Category (Fruits, Vegetables, Dairy, Bakery)"
            if (existingProduct != null && existingProduct.category != null) setText(existingProduct.category)
        }
        layout.addView(etCat)

        val etDesc = EditText(context).apply {
            hint = "Description"
            if (existingProduct != null && existingProduct.description != null) setText(existingProduct.description)
        }
        layout.addView(etDesc)

        val etImgUrl = EditText(context).apply {
            hint = "Image URL (optional https://...)"
            if (existingProduct != null && existingProduct.imageUrl != null) setText(existingProduct.imageUrl)
        }
        layout.addView(etImgUrl)

        builder.setView(layout)

        builder.setPositiveButton("Save") { _, _ ->
            val name = etName.text.toString().trim()
            val priceStr = etPrice.text.toString().trim()
            val unit = etUnit.text.toString().trim()
            val stockStr = etStock.text.toString().trim()
            val cat = etCat.text.toString().trim()
            val desc = etDesc.text.toString().trim()
            val imgUrl = etImgUrl.text.toString().trim()

            if (name.isEmpty() || priceStr.isEmpty()) {
                Toast.makeText(context, "Name and Price are required", Toast.LENGTH_SHORT).show()
                return@setPositiveButton
            }

            val price = priceStr.toDoubleOrNull() ?: 0.0
            val stock = if (stockStr.isEmpty()) 50 else stockStr.toIntOrNull() ?: 0
            val inStock = stock > 0

            val docId = if (existingProduct != null && !existingProduct.productId.isNullOrEmpty()) {
                existingProduct.productId
            } else {
                UUID.randomUUID().toString()
            }

            val data = mutableMapOf<String, Any>()
            data["name"] = name
            data["productName"] = name
            data["price"] = price
            data["unitPrice"] = price
            data["unit"] = if (unit.isEmpty()) "unit" else unit
            data["stock"] = stock
            data["stockQuantity"] = stock
            data["category"] = if (cat.isEmpty()) "General" else cat
            data["description"] = desc
            data["imageUrl"] = imgUrl
            data["customImageUrl"] = imgUrl
            data["isActive"] = inStock
            data["inStock"] = inStock
            data["vendorId"] = currentUid
            data["lastUpdated"] = System.currentTimeMillis()

            db.collection("products").document(docId).set(data, SetOptions.merge())
                .addOnSuccessListener { Toast.makeText(context, "Product saved successfully", Toast.LENGTH_SHORT).show() }
                .addOnFailureListener { Toast.makeText(context, "Failed to save product", Toast.LENGTH_SHORT).show() }

            db.collection("inventory").document(docId).set(data, SetOptions.merge())
        }

        builder.setNegativeButton("Cancel", null)
        builder.show()
    }

    fun onDestroy() {
        productsListener?.remove()
    }
}
