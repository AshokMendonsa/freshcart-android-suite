package com.example.freshcart.ui.order

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.adapters.OrderHistoryAdapter
import com.example.freshcart.models.Order
import com.example.freshcart.repository.KotlinOrderRepository
import com.example.freshcart.ui.customer.KotlinHelpSupportActivity
import com.example.freshcart.utils.InvoicePdfGenerator
import com.example.freshcart.utils.NavigationUtils
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.utils.WindowUtils
import com.google.firebase.auth.FirebaseAuth
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class KotlinOrderHistoryActivity : AppCompatActivity(), OrderHistoryAdapter.OrderInteractionListener {

    private lateinit var rvOrderHistory: RecyclerView
    private lateinit var progressOrderHistory: ProgressBar
    private lateinit var layoutOrderHistoryEmpty: View
    private lateinit var adapter: OrderHistoryAdapter
    private val orderList = mutableListOf<Order>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_order_history)
        
        findViewById<View>(R.id.btnHeaderCart)?.setOnClickListener {
            NavigationUtils.openCartTab(this)
        }

        WindowUtils.setLightStatusBar(this)
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }

        val header = findViewById<View>(R.id.layoutHeader)
        if (header != null) {
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(header) { v, insets ->
                val systemBars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                val density = resources.displayMetrics.density
                val ph = (16 * density).toInt()
                val pt = (14 * density).toInt()
                val pb = (16 * density).toInt()
                v.setPadding(ph, systemBars.top + pt, ph, pb)
                insets
            }
        }

        findViewById<View>(R.id.btnOrderHistoryBack)?.setOnClickListener { finish() }
        rvOrderHistory = findViewById(R.id.rvOrderHistory)
        progressOrderHistory = findViewById(R.id.progressOrderHistory)
        layoutOrderHistoryEmpty = findViewById(R.id.txtOrderHistoryEmpty)

        rvOrderHistory.layoutManager = LinearLayoutManager(this)
        adapter = OrderHistoryAdapter(orderList, this)
        rvOrderHistory.adapter = adapter

        loadOrders()
    }

    private fun loadOrders() {
        var uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrEmpty()) {
            uid = SessionManager(this).firebaseUid
        }

        if (uid.isNullOrEmpty()) {
            layoutOrderHistoryEmpty.visibility = View.VISIBLE
            return
        }

        progressOrderHistory.visibility = View.VISIBLE

        KotlinOrderRepository.getOrdersByCustomer(uid,
            { orders ->
                progressOrderHistory.visibility = View.GONE
                orderList.clear()
                if (orders.isNotEmpty()) {
                    orderList.addAll(orders)
                    layoutOrderHistoryEmpty.visibility = View.GONE
                    rvOrderHistory.visibility = View.VISIBLE
                } else {
                    layoutOrderHistoryEmpty.visibility = View.VISIBLE
                    rvOrderHistory.visibility = View.GONE
                }
                adapter.notifyDataSetChanged()
            },
            { _ ->
                progressOrderHistory.visibility = View.GONE
                layoutOrderHistoryEmpty.visibility = View.VISIBLE
            }
        )
    }

    override fun onTrackClick(order: Order) {
        val intent = Intent(this, KotlinOrderTrackingActivity::class.java).apply {
            putExtra("orderId", order.orderId)
        }
        startActivity(intent)
    }

    override fun onInvoiceClick(order: Order) {
        Toast.makeText(this, "Generating Tax Invoice for Order #${order.orderId}...", Toast.LENGTH_SHORT).show()
        
        val itemsList = mutableListOf<InvoicePdfGenerator.InvoiceItem>()
        order.items?.forEach { itemObj ->
            if (itemObj is Map<*, *>) {
                val name = itemObj["name"]?.toString() ?: itemObj["productName"]?.toString() ?: "Fresh Item"
                val qty = itemObj["quantity"]?.toString()?.toIntOrNull() ?: 1
                val price = itemObj["price"]?.toString()?.toDoubleOrNull() ?: (order.totalAmount / (order.items?.size ?: 1))
                itemsList.add(InvoicePdfGenerator.InvoiceItem(name, qty, price, price * qty))
            } else if (itemObj is String) {
                val parts = itemObj.split(":")
                val name = if (parts.size >= 3) parts[2] else "Fresh Item"
                val qty = if (parts.size >= 2) parts[1].toIntOrNull() ?: 1 else 1
                val price = if (parts.size >= 4) parts[3].toDoubleOrNull() ?: (order.totalAmount / (order.items?.size ?: 1)) else (order.totalAmount / (order.items?.size ?: 1))
                itemsList.add(InvoicePdfGenerator.InvoiceItem(name, qty, price, price * qty))
            }
        }
        
        if (itemsList.isEmpty()) {
            itemsList.add(InvoicePdfGenerator.InvoiceItem("FreshCart Grocery Basket", 1, order.totalAmount, order.totalAmount))
        }

        val addressStr = order.deliveryAddress?.let {
            "${it.addressLine}, ${it.city} - ${it.postalCode}"
        } ?: "Default Customer Delivery Address, Udupi"

        val session = SessionManager(this)
        val invoiceData = InvoicePdfGenerator.InvoiceData(
            orderId = order.orderId ?: "FC-${System.currentTimeMillis() % 100000}",
            customerName = order.guestName ?: session.userName ?: "Customer",
            customerPhone = session.userPhone ?: "9876543210",
            deliveryAddress = addressStr,
            deliverySlot = "Standard Delivery",
            paymentMethod = order.paymentStatus ?: "PAID",
            paymentStatus = order.paymentStatus ?: "PAID",
            deliveryOtp = order.deliveryOtp ?: "4921",
            subtotal = order.totalAmount,
            deliveryFee = 0.0,
            discount = 0.0,
            tip = 0.0,
            total = order.totalAmount,
            items = itemsList
        )

        val pdfFile = InvoicePdfGenerator.createInvoicePdf(this, invoiceData)
        if (pdfFile != null && pdfFile.exists()) {
            InvoicePdfGenerator.openPdfViewer(this, pdfFile)
        } else {
            Toast.makeText(this, "Unable to generate invoice at this time", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSupportClick(order: Order) {
        val intent = Intent(this, KotlinHelpSupportActivity::class.java).apply {
            putExtra("orderId", order.orderId)
            putExtra("issueType", "Refund Request")
            putExtra("description", "Inquiry regarding Order #${order.orderId} (Total ₹${order.totalAmount.toInt()})")
        }
        startActivity(intent)
    }
}