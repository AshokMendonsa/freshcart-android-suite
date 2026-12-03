package com.example.freshcart.ui.delivery

import android.app.Activity
import android.content.Intent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.adapters.OrderHistoryAdapter
import com.example.freshcart.models.Order
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import java.util.Collections

class DeliveryOrdersTabManager(
    private val containerView: View,
    private val activity: Activity
) {

    private val rvOrders: RecyclerView = containerView.findViewById(R.id.rvVendorOrders)
    private val layoutEmpty: LinearLayout = containerView.findViewById(R.id.layoutEmptyOrders)
    private val btnSortOrders: View = containerView.findViewById(R.id.btnSortOrders)
    private val btnBack: ImageView = containerView.findViewById(R.id.btnOrdersBack)
    
    // Chips for filtering
    private val chipAll: TextView? = containerView.findViewById(R.id.chipOrderAll)
    private val chipPlaced: TextView? = containerView.findViewById(R.id.chipOrderPlaced)
    private val chipConfirmed: TextView? = containerView.findViewById(R.id.chipOrderConfirmed)
    private val chipOut: TextView? = containerView.findViewById(R.id.chipOrderOut)
    private val chipDelivered: TextView? = containerView.findViewById(R.id.chipOrderDelivered)

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private var currentFilter = "all"

    private var allOrdersList = mutableListOf<Order>()
    private var filteredOrdersList = mutableListOf<Order>()
    private var adapter: OrderHistoryAdapter? = null

    init {
        rvOrders.layoutManager = LinearLayoutManager(activity)
        adapter = OrderHistoryAdapter(filteredOrdersList) { order ->
            val intent = Intent(activity, DeliveryMapActivity::class.java)
            intent.putExtra("orderId", order.orderId)
            activity.startActivity(intent)
        }
        rvOrders.adapter = adapter
    }

    fun setupIfNeeded(onBackClicked: () -> Unit) {
        btnBack.setOnClickListener { onBackClicked() }
        setupSorting()
        setupFilters()
        fetchDeliveryOrders()
    }

    private fun setupFilters() {
        chipAll?.setOnClickListener { applyFilter("all") }
        chipPlaced?.setOnClickListener { applyFilter("placed") }
        chipConfirmed?.setOnClickListener { applyFilter("confirmed") }
        chipOut?.setOnClickListener { applyFilter("out_for_delivery") }
        chipDelivered?.setOnClickListener { applyFilter("delivered") }
    }

    private fun applyFilter(status: String) {
        currentFilter = status
        filteredOrdersList.clear()

        if (status == "all") {
            filteredOrdersList.addAll(allOrdersList)
        } else {
            for (o in allOrdersList) {
                val s = o.orderStatus?.lowercase() ?: o.status?.lowercase() ?: ""
                if (s == status) {
                    filteredOrdersList.add(o)
                }
            }
        }

        updateUI()
    }

    private fun fetchDeliveryOrders() {
        val uid = auth.currentUser?.uid ?: return

        db.collection("orders")
            .whereEqualTo("deliveryPartnerId", uid)
            .orderBy("timestampPlaced", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    allOrdersList.clear()
                    for (doc in snapshot.documents) {
                        val order = doc.toObject(Order::class.java)
                        if (order != null) {
                            if (order.orderId == null) {
                                order.orderId = doc.id
                            }
                            allOrdersList.add(order)
                        }
                    }
                    applyFilter(currentFilter)
                }
            }
    }

    private fun updateUI() {
        if (filteredOrdersList.isEmpty()) {
            layoutEmpty.visibility = View.VISIBLE
            rvOrders.visibility = View.GONE
        } else {
            layoutEmpty.visibility = View.GONE
            rvOrders.visibility = View.VISIBLE
            adapter?.setOrderList(filteredOrdersList)
        }
    }

    private fun setupSorting() {
        btnSortOrders.setOnClickListener { view ->
            val popup = PopupMenu(activity, view)
            popup.menu.add(0, 1, 0, "Date: Newest First")
            popup.menu.add(0, 2, 0, "Date: Oldest First")
            popup.menu.add(0, 3, 0, "Price: High to Low")
            popup.menu.add(0, 4, 0, "Price: Low to High")
            
            popup.setOnMenuItemClickListener { item ->
                if (filteredOrdersList.isEmpty()) return@setOnMenuItemClickListener true
                
                when (item.itemId) {
                    1 -> Collections.sort(filteredOrdersList) { o1, o2 -> 
                        java.lang.Long.compare(o2.timestampPlaced, o1.timestampPlaced)
                    }
                    2 -> Collections.sort(filteredOrdersList) { o1, o2 -> 
                        java.lang.Long.compare(o1.timestampPlaced, o2.timestampPlaced)
                    }
                    3 -> Collections.sort(filteredOrdersList) { o1, o2 -> 
                        java.lang.Double.compare(o2.totalAmount, o1.totalAmount)
                    }
                    4 -> Collections.sort(filteredOrdersList) { o1, o2 -> 
                        java.lang.Double.compare(o1.totalAmount, o2.totalAmount)
                    }
                }
                adapter?.setOrderList(filteredOrdersList)
                true
            }
            popup.show()
        }
    }
}
