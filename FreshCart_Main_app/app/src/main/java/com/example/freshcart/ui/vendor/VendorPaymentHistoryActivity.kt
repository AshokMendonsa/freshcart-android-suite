package com.example.freshcart.ui.vendor

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.models.DeliveryAddress
import com.example.freshcart.models.Order
import com.example.freshcart.models.Product
import com.example.freshcart.ui.order.KotlinOrderTrackingActivity
import com.example.freshcart.utils.InvoicePdfGenerator
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.utils.WindowUtils
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.QuerySnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VendorPaymentHistoryActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private lateinit var sessionManager: SessionManager

    private lateinit var rvPaymentHistory: RecyclerView
    private lateinit var layoutEmptyPayments: LinearLayout
    private lateinit var progressPaymentLoading: ProgressBar
    private lateinit var tvTotalEarnings: TextView
    private lateinit var tvTotalTransactionsCount: TextView
    private lateinit var tvSettledEarnings: TextView
    private lateinit var tvPendingEarnings: TextView

    private lateinit var chipPayAll: TextView
    private lateinit var chipPaySettled: TextView
    private lateinit var chipPayConfirmed: TextView
    private lateinit var chipPayCod: TextView

    private lateinit var adapter: VendorPaymentAdapter
    private val allOrdersList = mutableListOf<Order>()
    private val filteredOrdersList = mutableListOf<Order>()
    private var currentFilter = "ALL"

    private val vendorProductIds = mutableSetOf<String>()
    private val vendorProductNames = mutableSetOf<String>()
    private var ordersListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_vendor_payment_history)
        WindowUtils.setLightStatusBar(this)
        sessionManager = SessionManager(this)

        val toolbar = findViewById<Toolbar>(R.id.toolbarPaymentHistory)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        rvPaymentHistory = findViewById(R.id.rvPaymentHistory)
        layoutEmptyPayments = findViewById(R.id.layoutEmptyPayments)
        progressPaymentLoading = findViewById(R.id.progressPaymentLoading)
        tvTotalEarnings = findViewById(R.id.tvTotalEarnings)
        tvTotalTransactionsCount = findViewById(R.id.tvTotalTransactionsCount)
        tvSettledEarnings = findViewById(R.id.tvSettledEarnings)
        tvPendingEarnings = findViewById(R.id.tvPendingEarnings)

        chipPayAll = findViewById(R.id.chipPayAll)
        chipPaySettled = findViewById(R.id.chipPaySettled)
        chipPayConfirmed = findViewById(R.id.chipPayConfirmed)
        chipPayCod = findViewById(R.id.chipPayCod)

        rvPaymentHistory.layoutManager = LinearLayoutManager(this)
        adapter = VendorPaymentAdapter(filteredOrdersList) { order ->
            showOrderDetailBottomSheet(order)
        }
        rvPaymentHistory.adapter = adapter

        setupFilterChips()
        loadVendorCatalogAndOrders()
    }

    override fun onDestroy() {
        super.onDestroy()
        ordersListener?.remove()
    }

    private fun setupFilterChips() {
        val chips = listOf(chipPayAll, chipPaySettled, chipPayConfirmed, chipPayCod)
        val filterMap = mapOf(
            chipPayAll to "ALL",
            chipPaySettled to "SETTLED",
            chipPayConfirmed to "CONFIRMED",
            chipPayCod to "COD"
        )

        for (chip in chips) {
            applyBouncyTouch(chip)
            chip.setOnClickListener { v ->
                currentFilter = filterMap[v] ?: "ALL"
                updateChipSelection(chips, v as TextView)
                applyFilter()
            }
        }
    }

    private fun applyBouncyTouch(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().scaleX(0.94f).scaleY(0.94f).setDuration(100).setInterpolator(OvershootInterpolator()).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().scaleX(1f).scaleY(1f).setDuration(100).setInterpolator(OvershootInterpolator()).start()
                }
            }
            false
        }
    }

    private fun updateChipSelection(chips: List<TextView>, selected: TextView) {
        val themePrefs = getSharedPreferences("freshcart_theme", Context.MODE_PRIVATE)
        val isDark = themePrefs.getBoolean("dark_mode", false)

        for (chip in chips) {
            if (chip == selected) {
                chip.setBackgroundResource(R.drawable.bg_chip_glowing_selected)
                chip.setTextColor(Color.parseColor("#121212"))
            } else {
                chip.setBackgroundResource(R.drawable.bg_chip_glowing)
                chip.setTextColor(Color.parseColor(if (isDark) "#E2E8F0" else "#334155"))
            }
        }
    }

    private fun isAdminRole(): Boolean {
        val r = sessionManager.getUserRole() ?: ""
        return r.equals("ADMIN", ignoreCase = true)
    }

    private fun loadVendorCatalogAndOrders() {
        progressPaymentLoading.visibility = View.VISIBLE
        val uid = auth.currentUser?.uid ?: sessionManager.getFirebaseUid() ?: ""

        // Fetch vendor products first to match orders with exact same catalog attribution as VendorDashboardManager
        db.collection("products")
            .get()
            .addOnSuccessListener { prodSnap ->
                vendorProductIds.clear()
                vendorProductNames.clear()
                for (doc in prodSnap.documents) {
                    val p = doc.toObject(Product::class.java) ?: continue
                    val vId = doc.getString("vendorId") ?: p.vendorId
                    if (isAdminRole() || (uid.isNotEmpty() && vId == uid)) {
                        if (!p.productId.isNullOrEmpty()) vendorProductIds.add(p.productId)
                        if (!p.name.isNullOrEmpty()) vendorProductNames.add(p.name.lowercase().trim())
                    }
                }
                attachOrdersRealtimeListener(uid)
            }
            .addOnFailureListener {
                attachOrdersRealtimeListener(uid)
            }
    }

    private fun attachOrdersRealtimeListener(uid: String) {
        ordersListener?.remove()
        ordersListener = db.collection("orders")
            .addSnapshotListener { snapshot, error ->
                progressPaymentLoading.visibility = View.GONE
                if (error != null || snapshot == null) {
                    if (allOrdersList.isEmpty()) {
                        layoutEmptyPayments.visibility = View.VISIBLE
                        rvPaymentHistory.visibility = View.GONE
                    }
                    return@addSnapshotListener
                }

                processOrdersSnapshot(snapshot, uid)
            }
    }

    private fun processOrdersSnapshot(snapshot: QuerySnapshot, uid: String) {
        val isAdmin = isAdminRole()
        var totalEarnings = 0.0
        var settledEarnings = 0.0
        var pendingEarnings = 0.0

        allOrdersList.clear()

        for (doc in snapshot.documents) {
            val order = doc.toObject(Order::class.java) ?: Order()
            if (order.orderId.isNullOrEmpty()) {
                order.orderId = doc.id
            }

            val vId = doc.getString("vendorId")
            var belongsToVendor = isAdmin || (uid.isNotEmpty() && (vId == uid || order.vendorId == uid))

            if (!belongsToVendor && (vendorProductIds.isNotEmpty() || vendorProductNames.isNotEmpty())) {
                val itemsList = order.items
                if (itemsList != null) {
                    for (itemObj in itemsList) {
                        val itemStr = itemObj.toString().lowercase()
                        for (pId in vendorProductIds) {
                            if (itemStr.contains(pId.lowercase())) {
                                belongsToVendor = true
                                break
                            }
                        }
                        if (belongsToVendor) break
                        for (pName in vendorProductNames) {
                            if (itemStr.contains(pName)) {
                                belongsToVendor = true
                                break
                            }
                        }
                        if (belongsToVendor) break
                    }
                }
            }

            if (!belongsToVendor) continue

            val amt = doc.getDouble("totalAmount")
                ?: doc.getDouble("totalPrice")
                ?: doc.getDouble("amount")
                ?: order.totalPrice
                ?: order.totalAmount
                ?: 0.0

            order.totalAmount = amt
            order.totalPrice = amt

            val ts = doc.getLong("timestampPlaced")
                ?: doc.getLong("timestampCompleted")
                ?: doc.getLong("lastUpdated")
                ?: doc.getLong("createdAt")
                ?: doc.getLong("timestamp")
                ?: 0L
            order.timestampPlaced = ts

            val status = (doc.getString("status") ?: doc.getString("orderStatus") ?: "placed").lowercase().trim()
            order.status = status
            order.orderStatus = status

            val payMethod = doc.getString("paymentStatus") ?: doc.getString("paymentMethod") ?: "Online Payment"
            order.paymentStatus = payMethod

            totalEarnings += amt
            if (status in listOf("delivered", "completed", "paid")) {
                settledEarnings += amt
            } else {
                pendingEarnings += amt
            }

            allOrdersList.add(order)
        }

        allOrdersList.sortByDescending { it.timestampPlaced }

        tvTotalEarnings.text = com.example.freshcart.utils.CurrencyUtils.formatRupee(totalEarnings)
        tvTotalTransactionsCount.text = "${allOrdersList.size} Orders"
        tvSettledEarnings.text = com.example.freshcart.utils.CurrencyUtils.formatRupee(settledEarnings)
        tvPendingEarnings.text = com.example.freshcart.utils.CurrencyUtils.formatRupee(pendingEarnings)

        applyFilter()
    }

    private fun applyFilter() {
        filteredOrdersList.clear()

        for (o in allOrdersList) {
            val status = (o.status ?: o.orderStatus ?: "").lowercase().trim()
            val method = (o.paymentStatus ?: "").lowercase().trim()

            when (currentFilter) {
                "ALL" -> filteredOrdersList.add(o)
                "SETTLED" -> if (status in listOf("delivered", "completed", "paid")) filteredOrdersList.add(o)
                "CONFIRMED" -> if (status in listOf("confirmed", "preparing", "out_for_delivery", "placed")) filteredOrdersList.add(o)
                "COD" -> if (method.contains("cod") || method.contains("cash")) filteredOrdersList.add(o)
            }
        }

        if (filteredOrdersList.isEmpty()) {
            layoutEmptyPayments.visibility = View.VISIBLE
            rvPaymentHistory.visibility = View.GONE
        } else {
            layoutEmptyPayments.visibility = View.GONE
            rvPaymentHistory.visibility = View.VISIBLE
            adapter.notifyDataSetChanged()
        }
    }

    private fun showOrderDetailBottomSheet(order: Order) {
        val sheet = BottomSheetDialog(this)
        val sheetView = layoutInflater.inflate(R.layout.dialog_vendor_order_detail_sheet, null)
        sheet.setContentView(sheetView)

        val themePrefs = getSharedPreferences("freshcart_theme", Context.MODE_PRIVATE)
        val isDark = themePrefs.getBoolean("dark_mode", false)

        val tvOrderId = sheetView.findViewById<TextView>(R.id.tvSheetOrderId)
        val tvDate = sheetView.findViewById<TextView>(R.id.tvSheetOrderDate)
        val tvStatus = sheetView.findViewById<TextView>(R.id.tvSheetStatusBadge)
        val tvCustName = sheetView.findViewById<TextView>(R.id.tvSheetCustomerName)
        val tvCustAddr = sheetView.findViewById<TextView>(R.id.tvSheetCustomerAddress)
        val itemsContainer = sheetView.findViewById<LinearLayout>(R.id.layoutSheetItemsContainer)
        val tvPayMethod = sheetView.findViewById<TextView>(R.id.tvSheetPaymentMethod)
        val tvTotal = sheetView.findViewById<TextView>(R.id.tvSheetTotalAmount)
        val btnInvoice = sheetView.findViewById<MaterialButton>(R.id.btnSheetInvoice)
        val btnTrack = sheetView.findViewById<MaterialButton>(R.id.btnSheetTrackOrder)

        applyBouncyTouch(btnInvoice)
        applyBouncyTouch(btnTrack)

        val idDisplay = if (order.orderId != null && order.orderId.length > 8) order.orderId.take(8).uppercase() else (order.orderId ?: "ORDER")
        tvOrderId.text = "Order #$idDisplay"

        val time = if (order.timestampPlaced > 0) order.timestampPlaced else System.currentTimeMillis()
        tvDate.text = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(time))

        val status = (order.status ?: order.orderStatus ?: "PLACED").uppercase()
        tvStatus.text = status

        if (status in listOf("DELIVERED", "COMPLETED", "PAID")) {
            tvStatus.backgroundTintList = ColorStateList.valueOf(0xFFDCFCE7.toInt())
            tvStatus.setTextColor(0xFF15803D.toInt())
        } else {
            tvStatus.backgroundTintList = ColorStateList.valueOf(0xFFFEF3C7.toInt())
            tvStatus.setTextColor(0xFF92400E.toInt())
        }

        val cName = if (!order.guestName.isNullOrEmpty()) order.guestName else "Customer"
        tvCustName.text = "Customer: $cName"

        val addr = order.deliveryAddress
        if (addr != null && !addr.addressLine.isNullOrEmpty()) {
            tvCustAddr.text = "Delivery: ${addr.addressLine}${if (!addr.city.isNullOrEmpty()) ", ${addr.city}" else ""}"
        } else {
            tvCustAddr.text = "Delivery: Standard Delivery Address"
        }

        // Populate Items list accurately
        itemsContainer.removeAllViews()
        val items = order.items
        val invoiceItemList = mutableListOf<InvoicePdfGenerator.InvoiceItem>()

        val primaryTextColor = if (isDark) Color.parseColor("#F1F5F9") else Color.parseColor("#0F172A")
        val secondaryTextColor = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")

        if (items != null && items.isNotEmpty()) {
            for (itemObj in items) {
                var itemName = "Fresh Item"
                var itemQty = 1
                var itemPrice = 0.0

                if (itemObj is Map<*, *>) {
                    itemName = (itemObj["name"] ?: itemObj["productName"] ?: "Fresh Item").toString()
                    itemQty = (itemObj["quantity"]?.toString()?.toIntOrNull()) ?: 1
                    itemPrice = (itemObj["price"]?.toString()?.toDoubleOrNull()) ?: (order.totalAmount / items.size)
                } else if (itemObj != null) {
                    val str = itemObj.toString().trim()
                    if (str.contains(":")) {
                        val parts = str.split(":")
                        if (parts.size >= 4) {
                            // format: productId:qty:name:price
                            itemQty = parts[1].trim().toIntOrNull() ?: 1
                            itemName = parts[2].trim()
                            itemPrice = parts[3].trim().toDoubleOrNull() ?: (order.totalAmount / items.size)
                        } else if (parts.size == 3) {
                            // format: qty:name:price
                            itemQty = parts[0].trim().toIntOrNull() ?: 1
                            itemName = parts[1].trim()
                            itemPrice = parts[2].trim().toDoubleOrNull() ?: (order.totalAmount / items.size)
                        } else if (parts.size == 2) {
                            // format: name:qty
                            itemName = parts[0].trim()
                            itemQty = parts[1].trim().toIntOrNull() ?: 1
                            itemPrice = order.totalAmount / items.size
                        } else {
                            itemName = str
                            itemPrice = order.totalAmount / items.size
                        }
                    } else {
                        itemName = str
                        itemPrice = order.totalAmount / items.size
                    }
                }

                invoiceItemList.add(InvoicePdfGenerator.InvoiceItem(itemName, itemQty, itemPrice, itemPrice * itemQty))

                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(0, 6, 0, 6) }
                }

                val txtName = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    text = "• $itemName  (x$itemQty)"
                    setTextColor(secondaryTextColor)
                    textSize = 13f
                }

                val txtPrice = TextView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    text = com.example.freshcart.utils.CurrencyUtils.formatRupee(itemPrice * itemQty)
                    setTextColor(primaryTextColor)
                    textSize = 13f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                }

                row.addView(txtName)
                row.addView(txtPrice)
                itemsContainer.addView(row)
            }
        } else {
            val emptyTv = TextView(this).apply {
                text = "No detailed item breakdown recorded"
                setTextColor(secondaryTextColor)
                textSize = 12f
            }
            itemsContainer.addView(emptyTv)
            invoiceItemList.add(InvoicePdfGenerator.InvoiceItem("FreshCart Store Order", 1, order.totalAmount, order.totalAmount))
        }

        val payText = order.paymentStatus ?: "Online Payment"
        tvPayMethod.text = payText
        tvTotal.text = com.example.freshcart.utils.CurrencyUtils.formatRupee(order.totalAmount)

        btnInvoice.setOnClickListener {
            sheet.dismiss()
            generateAndOpenInvoice(order, invoiceItemList)
        }

        btnTrack.setOnClickListener {
            sheet.dismiss()
            val intent = Intent(this, KotlinOrderTrackingActivity::class.java).apply {
                putExtra("orderId", order.orderId)
            }
            startActivity(intent)
        }

        sheet.show()
    }

    private fun generateAndOpenInvoice(order: Order, invoiceItems: List<InvoicePdfGenerator.InvoiceItem>) {
        Toast.makeText(this, "Generating Tax Invoice PDF...", Toast.LENGTH_SHORT).show()

        val addressStr = order.deliveryAddress?.let {
            "${it.addressLine ?: ""}, ${it.city ?: ""} - ${it.postalCode ?: ""}"
        } ?: "Standard Shipping Address, Mangalore"

        val invoiceData = InvoicePdfGenerator.InvoiceData(
            orderId = order.orderId ?: "FC-TXN",
            customerName = if (!order.guestName.isNullOrEmpty()) order.guestName else "Customer",
            customerPhone = "9876543210",
            deliveryAddress = addressStr,
            deliverySlot = "Express Delivery",
            paymentMethod = order.paymentStatus ?: "PAID ONLINE",
            paymentStatus = order.paymentStatus ?: "PAID",
            deliveryOtp = order.deliveryOtp ?: "4753",
            subtotal = order.totalAmount,
            deliveryFee = 0.0,
            discount = 0.0,
            tip = 0.0,
            total = order.totalAmount,
            items = invoiceItems
        )

        val pdfFile = InvoicePdfGenerator.createInvoicePdf(this, invoiceData)
        if (pdfFile != null && pdfFile.exists()) {
            InvoicePdfGenerator.openPdfViewer(this, pdfFile)
        } else {
            Toast.makeText(this, "Unable to generate invoice at this time", Toast.LENGTH_SHORT).show()
        }
    }

    // Dedicated Vendor Payment Adapter

    class VendorPaymentAdapter(
        private val list: List<Order>,
        private val onItemClick: (Order) -> Unit
    ) : RecyclerView.Adapter<VendorPaymentAdapter.ViewHolder>() {

        class ViewHolder(v: View) : RecyclerView.ViewHolder(v) {
            val cardTransaction: MaterialCardView = v.findViewById(R.id.cardTransaction)
            val layoutMethodIcon: FrameLayout = v.findViewById(R.id.layoutMethodIcon)
            val ivPaymentMethodIcon: ImageView = v.findViewById(R.id.ivPaymentMethodIcon)
            val txtTxnOrderId: TextView = v.findViewById(R.id.txtTxnOrderId)
            val txtTxnDate: TextView = v.findViewById(R.id.txtTxnDate)
            val txtTxnAmount: TextView = v.findViewById(R.id.txtTxnAmount)
            val txtTxnStatus: TextView = v.findViewById(R.id.txtTxnStatus)
            val txtTxnMethod: TextView = v.findViewById(R.id.txtTxnMethod)
            val txtTxnItemsSummary: TextView = v.findViewById(R.id.txtTxnItemsSummary)
            val btnTxnViewOrder: MaterialButton = v.findViewById(R.id.btnTxnViewOrder)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val v = LayoutInflater.from(parent.context).inflate(R.layout.item_vendor_payment_transaction, parent, false)
            return ViewHolder(v)
        }

        override fun getItemCount(): Int = list.size

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val order = list[position]

            val shortId = if (order.orderId != null && order.orderId.length > 8) order.orderId.take(8).uppercase() else (order.orderId ?: "ORDER")
            holder.txtTxnOrderId.text = "Order #$shortId"

            val time = if (order.timestampPlaced > 0) order.timestampPlaced else System.currentTimeMillis()
            holder.txtTxnDate.text = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(time))

            holder.txtTxnAmount.text = com.example.freshcart.utils.CurrencyUtils.formatRupeeWithPlus(order.totalAmount)

            val method = (order.paymentStatus ?: "Online Payment").trim()
            val isCod = method.contains("COD", ignoreCase = true) || method.contains("Cash", ignoreCase = true)

            if (isCod) {
                holder.txtTxnMethod.text = "Cash on Delivery"
                holder.layoutMethodIcon.backgroundTintList = ColorStateList.valueOf(0xFFDBEAFE.toInt())
                holder.ivPaymentMethodIcon.setColorFilter(0xFF2563EB.toInt())
            } else {
                holder.txtTxnMethod.text = if (method.contains("UPI", ignoreCase = true)) "Online • UPI" else "Online Payment"
                holder.layoutMethodIcon.backgroundTintList = ColorStateList.valueOf(0xFFDCFCE7.toInt())
                holder.ivPaymentMethodIcon.setColorFilter(0xFF16A34A.toInt())
            }

            val rawStatus = (order.status ?: order.orderStatus ?: "PAID").uppercase()
            holder.txtTxnStatus.text = rawStatus

            if (rawStatus in listOf("DELIVERED", "COMPLETED", "PAID")) {
                holder.txtTxnStatus.backgroundTintList = ColorStateList.valueOf(0xFFDCFCE7.toInt())
                holder.txtTxnStatus.setTextColor(0xFF15803D.toInt())
            } else if (rawStatus in listOf("CONFIRMED", "PREPARING", "OUT_FOR_DELIVERY")) {
                holder.txtTxnStatus.backgroundTintList = ColorStateList.valueOf(0xFFFEF3C7.toInt())
                holder.txtTxnStatus.setTextColor(0xFF92400E.toInt())
            } else {
                holder.txtTxnStatus.backgroundTintList = ColorStateList.valueOf(0xFFF1F5F9.toInt())
                holder.txtTxnStatus.setTextColor(0xFF475569.toInt())
            }

            val itemCount = order.items?.size ?: 1
            holder.txtTxnItemsSummary.text = "$itemCount item${if (itemCount > 1) "s" else ""} • ${rawStatus.replace('_', ' ')}"

            holder.btnTxnViewOrder.setOnClickListener { onItemClick(order) }
            holder.cardTransaction.setOnClickListener { onItemClick(order) }
        }
    }
}
