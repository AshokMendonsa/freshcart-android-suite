package com.example.freshcart.ui.vendor

import android.content.Context
import android.content.res.ColorStateList
import android.view.View
import android.widget.TextView
import android.widget.Toast
import android.content.Intent
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.models.Order
import com.example.freshcart.utils.SessionManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions

class VendorOrdersTabManager(
    private val container: View,
    private val context: Context
) : VendorOrderAdapter.OnOrderActionListener {

    private val db = FirebaseFirestore.getInstance()
    private val session = SessionManager(context)
    
    private var adapter: VendorOrderAdapter? = null
    private val allOrders = mutableListOf<Order>()
    private var currentFilter = "ALL"
    private var currentUid = ""
    private var userRole = ""
    private var ordersListener: ListenerRegistration? = null
    private var isSetup = false
    private var isSortAscending = false // Default sort is descending by placed date

    private var chipOrderAll: TextView? = null
    private var chipOrderPlaced: TextView? = null
    private var chipOrderConfirmed: TextView? = null
    private var chipOrderOut: TextView? = null
    private var chipOrderDelivered: TextView? = null
    private var rvVendorOrders: RecyclerView? = null
    private var layoutEmptyOrders: View? = null
    private var btnSortOrders: View? = null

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
        
        val btnOrdersBack = container.findViewById<View>(R.id.btnOrdersBack)
        btnOrdersBack?.visibility = View.GONE // Hidden in tab

        chipOrderAll = container.findViewById(R.id.chipOrderAll)
        chipOrderPlaced = container.findViewById(R.id.chipOrderPlaced)
        chipOrderConfirmed = container.findViewById(R.id.chipOrderConfirmed)
        chipOrderOut = container.findViewById(R.id.chipOrderOut)
        chipOrderDelivered = container.findViewById(R.id.chipOrderDelivered)
        rvVendorOrders = container.findViewById(R.id.rvVendorOrders)
        layoutEmptyOrders = container.findViewById(R.id.layoutEmptyOrders)
        
        // We might not have a sort button in the XML yet, but we will add it.
        btnSortOrders = container.findViewById(R.id.btnSortOrders) 

        rvVendorOrders?.layoutManager = LinearLayoutManager(context)
        adapter = VendorOrderAdapter(this)
        rvVendorOrders?.adapter = adapter

        chipOrderAll?.setOnClickListener { selectFilter("ALL") }
        chipOrderPlaced?.setOnClickListener { selectFilter("PLACED") }
        chipOrderConfirmed?.setOnClickListener { selectFilter("CONFIRMED") }
        chipOrderOut?.setOnClickListener { selectFilter("OUT") }
        chipOrderDelivered?.setOnClickListener { selectFilter("DELIVERED") }
        
        btnSortOrders?.setOnClickListener {
            showSortDialog()
        }
    }

    private fun selectFilter(filter: String) {
        currentFilter = filter
        updateChipStyle(chipOrderAll, filter == "ALL")
        updateChipStyle(chipOrderPlaced, filter == "PLACED")
        updateChipStyle(chipOrderConfirmed, filter == "CONFIRMED")
        updateChipStyle(chipOrderOut, filter == "OUT")
        updateChipStyle(chipOrderDelivered, filter == "DELIVERED")
        applyFilterAndDisplay()
    }

    private fun updateChipStyle(chip: TextView?, selected: Boolean) {
        if (chip == null) return
        chip.backgroundTintList = ColorStateList.valueOf(if (selected) 0xFF059669.toInt() else 0xFFE5E7EB.toInt())
        chip.setTextColor(if (selected) 0xFFFFFFFF.toInt() else 0xFF374151.toInt())
    }

    private fun setupListeners() {
        ordersListener = db.collection("orders")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                allOrders.clear()
                val isAdmin = "ADMIN".equals(userRole, ignoreCase = true) || "SUPERADMIN".equals(userRole, ignoreCase = true)
                for (doc in snapshot) {
                    val o = doc.toObject(Order::class.java)
                    if (o.orderId.isNullOrEmpty()) {
                        o.orderId = doc.id
                    }
                    val vId = doc.getString("vendorId")
                    val belongs = isAdmin || (currentUid.isNotEmpty() && (vId == currentUid || o.vendorId == currentUid))
                    if (belongs) {
                        allOrders.add(o)
                    }
                }
                sortOrdersList()
                applyFilterAndDisplay()
            }
    }
    
    private fun sortOrdersList() {
        if (isSortAscending) {
            allOrders.sortBy { it.timestampPlaced }
        } else {
            allOrders.sortByDescending { it.timestampPlaced }
        }
    }
    
    private fun showSortDialog() {
        val options = arrayOf(
            "Newest First",
            "Oldest First",
            "Amount: High to Low",
            "Amount: Low to High",
            "Status: A-Z"
        )
        AlertDialog.Builder(context)
            .setTitle("Sort Orders")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> allOrders.sortByDescending { it.timestampPlaced }
                    1 -> allOrders.sortBy { it.timestampPlaced }
                    2 -> allOrders.sortByDescending { Math.max(it.totalPrice, it.totalAmount) }
                    3 -> allOrders.sortBy { Math.max(it.totalPrice, it.totalAmount) }
                    4 -> allOrders.sortBy { it.status ?: "" }
                }
                applyFilterAndDisplay()
            }
            .show()
    }

    private fun applyFilterAndDisplay() {
        val filtered = mutableListOf<Order>()
        for (o in allOrders) {
            var s = o.status?.lowercase() ?: "placed"
            if (s.isEmpty() && o.orderStatus != null) s = o.orderStatus.lowercase()

            if (currentFilter == "ALL") {
                filtered.add(o)
            } else if (currentFilter == "PLACED" && (s == "placed" || s == "new" || s == "pending")) {
                filtered.add(o)
            } else if (currentFilter == "CONFIRMED" && (s == "confirmed" || s == "preparing" || s == "accepted")) {
                filtered.add(o)
            } else if (currentFilter == "OUT" && (s == "out_for_delivery" || s == "dispatched" || s == "shipped")) {
                filtered.add(o)
            } else if (currentFilter == "DELIVERED" && (s == "delivered" || s == "completed")) {
                filtered.add(o)
            }
        }
        adapter?.setOrderList(filtered)
        layoutEmptyOrders?.visibility = if (filtered.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onAdvanceStatus(order: Order, nextStatus: String) {
        if (order.orderId.isNullOrEmpty()) return

        val updates = mutableMapOf<String, Any>(
            "status" to nextStatus,
            "orderStatus" to nextStatus,
            "lastUpdated" to System.currentTimeMillis()
        )

        if (nextStatus == "confirmed") {
            updates["timestampAccepted"] = System.currentTimeMillis()
        } else if (nextStatus == "delivered") {
            updates["timestampCompleted"] = System.currentTimeMillis()
        }

        db.collection("orders").document(order.orderId)
            .set(updates, SetOptions.merge())
            .addOnSuccessListener {
                Toast.makeText(context, "Order status updated to ${nextStatus.uppercase()}", Toast.LENGTH_SHORT).show()

                val userId = order.userId
                if (!userId.isNullOrEmpty()) {
                    val title = when (nextStatus) {
                        "confirmed" -> "Order Confirmed & Preparing"
                        "out_for_delivery" -> "Order Out for Delivery"
                        "delivered" -> "Order Delivered"
                        else -> "Order Updated: ${nextStatus.uppercase()}"
                    }
                    val msg = "Your order #${if (order.orderId.length > 8) order.orderId.take(8).uppercase() else order.orderId.uppercase()} is now ${nextStatus.replace('_', ' ')}."
                    com.example.freshcart.utils.FreshCartNotificationManager.recordNotification(
                        userId = userId,
                        title = title,
                        message = msg,
                        type = "order",
                        orderId = order.orderId,
                        showPush = false
                    )
                }
            }
            .addOnFailureListener {
                Toast.makeText(context, "Failed to update order status", Toast.LENGTH_SHORT).show()
            }
    }
    
    override fun onTrackDriver(order: Order) {
        val mapIntent = Intent()
        mapIntent.setClassName(context, "com.example.freshcart.ui.delivery.DeliveryMapActivity")
        mapIntent.putExtra("orderId", order.orderId)
        mapIntent.putExtra("isVendorView", true)
        try {
            context.startActivity(mapIntent)
        } catch (e: Exception) {
            Toast.makeText(context, "Delivery module not available", Toast.LENGTH_SHORT).show()
        }
    }
    
    override fun onOrderClick(order: Order) {
        val intent = Intent(context, com.example.freshcart.ui.order.KotlinOrderTrackingActivity::class.java)
        intent.putExtra("orderId", order.orderId)
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "Cannot open order details", Toast.LENGTH_SHORT).show()
        }
    }

    fun onDestroy() {
        ordersListener?.remove()
    }
}
