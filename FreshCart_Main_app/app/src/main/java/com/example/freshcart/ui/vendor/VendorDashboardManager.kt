package com.example.freshcart.ui.vendor

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.SwitchCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.models.Order
import com.example.freshcart.utils.SessionManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import java.util.Calendar
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.net.Uri
import android.graphics.Color

class VendorDashboardManager(
    private val container: View,
    private val context: Context
) {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    private val session = SessionManager(context)

    private var currentUid = ""
    private var userRole = ""
    private var productsListener: ListenerRegistration? = null
    private var ordersListener: ListenerRegistration? = null
    private var userListener: ListenerRegistration? = null
    private var isSetup = false

    private var allFetchedOrders: List<Order> = emptyList()
    private val vendorProductIds = mutableSetOf<String>()
    private val vendorProductNames = mutableSetOf<String>()
    private var currentFilter = "7D"
    private var chipFilter7D: TextView? = null
    private var chipFilter1M: TextView? = null
    private var chipFilter6M: TextView? = null
    private var chipFilter1Y: TextView? = null

    // Header
    private var txtStoreStatusBadge: TextView? = null
    private var txtStoreStatusDesc: TextView? = null
    private var switchStoreOpen: SwitchCompat? = null

    // Row 1 stats
    private var txtStatProducts: TextView? = null
    private var txtStatOrders: TextView? = null
    private var txtStatRevenue: TextView? = null

    // Row 2 stats (today)
    private var txtStatTodayOrders: TextView? = null
    private var txtStatPending: TextView? = null
    private var txtStatTodayRevenue: TextView? = null

    // Chart
    private var chartRevenue: VendorRevenueChartView? = null
    private var txtWeeklyTotal: TextView? = null
    private var txtChartTitle: TextView? = null

    // Status breakdown
    private var txtStatusPlaced: TextView? = null
    private var txtStatusConfirmed: TextView? = null
    private var txtStatusOut: TextView? = null
    private var txtStatusDelivered: TextView? = null

    // Earnings
    private var txtMonthRevenue: TextView? = null
    private var txtMonthOrders: TextView? = null
    private var txtAvgOrderValue: TextView? = null

    // Low stock alert
    private var cardLowStockAlert: View? = null
    private var txtLowStockTitle: TextView? = null
    private var txtLowStockDesc: TextView? = null
    private var btnFixStock: TextView? = null

    // Quick actions
    private var btnQuickAddProduct: View? = null
    private var btnQuickManageStock: View? = null
    private var btnQuickViewOrders: View? = null
    private var btnQuickPaymentHistory: View? = null

    // Recent orders
    private var rvRecentOrders: RecyclerView? = null
    private var layoutNoRecentOrders: View? = null
    private var btnViewAllOrders: TextView? = null
    private var recentOrderAdapter: VendorOrderAdapter? = null

    fun setupIfNeeded() {
        if (isSetup) return
        isSetup = true

        userRole = session.userRole
        val user = auth.currentUser
        currentUid = user?.uid ?: session.firebaseUid

        initViews()
        setupListeners()
    }

    private fun initViews() {
        container.findViewById<View>(R.id.btnHeaderCart)?.setOnClickListener {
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

        txtStoreStatusBadge = container.findViewById(R.id.txtStoreStatusBadge)
        txtStoreStatusDesc = container.findViewById(R.id.txtStoreStatusDesc)
        switchStoreOpen = container.findViewById(R.id.switchStoreOpen)

        txtStatProducts = container.findViewById(R.id.txtStatProducts)
        txtStatOrders = container.findViewById(R.id.txtStatOrders)
        txtStatRevenue = container.findViewById(R.id.txtStatRevenue)

        txtStatTodayOrders = container.findViewById(R.id.txtStatTodayOrders)
        txtStatPending = container.findViewById(R.id.txtStatPending)
        txtStatTodayRevenue = container.findViewById(R.id.txtStatTodayRevenue)

        chartRevenue = container.findViewById(R.id.chartRevenue)
        txtWeeklyTotal = container.findViewById(R.id.txtWeeklyTotal)
        txtChartTitle = container.findViewById(R.id.txtChartTitle)
        
        val btnHeaderExport = container.findViewById<View>(R.id.btnHeaderExport)
        btnHeaderExport?.setOnClickListener { exportToCsv() }
        
        chipFilter7D = container.findViewById(R.id.chipFilter7D)
        chipFilter1M = container.findViewById(R.id.chipFilter1M)
        chipFilter6M = container.findViewById(R.id.chipFilter6M)
        chipFilter1Y = container.findViewById(R.id.chipFilter1Y)

        val chips = listOf(chipFilter7D, chipFilter1M, chipFilter6M, chipFilter1Y)
        val filterMap = mapOf(
            chipFilter7D to "7D",
            chipFilter1M to "1M",
            chipFilter6M to "6M",
            chipFilter1Y to "1Y"
        )

        for (chip in chips) {
            chip?.setOnClickListener { v ->
                currentFilter = filterMap[v] ?: "7D"
                updateChipSelection(chips, v as TextView)
                recalculateChart()
            }
        }

        txtStatusPlaced = container.findViewById(R.id.txtStatusPlaced)
        txtStatusConfirmed = container.findViewById(R.id.txtStatusConfirmed)
        txtStatusOut = container.findViewById(R.id.txtStatusOut)
        txtStatusDelivered = container.findViewById(R.id.txtStatusDelivered)

        txtMonthRevenue = container.findViewById(R.id.txtMonthRevenue)
        txtMonthOrders = container.findViewById(R.id.txtMonthOrders)
        txtAvgOrderValue = container.findViewById(R.id.txtAvgOrderValue)

        cardLowStockAlert = container.findViewById(R.id.cardLowStockAlert)
        txtLowStockTitle = container.findViewById(R.id.txtLowStockTitle)
        txtLowStockDesc = container.findViewById(R.id.txtLowStockDesc)
        btnFixStock = container.findViewById(R.id.btnFixStock)

        btnQuickAddProduct = container.findViewById(R.id.btnQuickAddProduct)
        btnQuickManageStock = container.findViewById(R.id.btnQuickManageStock)
        btnQuickViewOrders = container.findViewById(R.id.btnQuickViewOrders)
        btnQuickPaymentHistory = container.findViewById(R.id.btnQuickPaymentHistory)

        rvRecentOrders = container.findViewById(R.id.rvRecentOrders)
        layoutNoRecentOrders = container.findViewById(R.id.layoutNoRecentOrders)
        btnViewAllOrders = container.findViewById(R.id.btnViewAllOrders)

        // Recent orders recycler - view-only, no actions on dashboard
        recentOrderAdapter = VendorOrderAdapter(object : VendorOrderAdapter.OnOrderActionListener {
            override fun onAdvanceStatus(order: Order, nextStatus: String) { /* no-op on dashboard preview */ }
            override fun onTrackDriver(order: Order) { navigateToOrdersTab() }
            override fun onOrderClick(order: Order) { navigateToOrdersTab() }
        })
        rvRecentOrders?.layoutManager = LinearLayoutManager(context)
        rvRecentOrders?.adapter = recentOrderAdapter
        rvRecentOrders?.isNestedScrollingEnabled = false

        // Quick action clicks - navigate to sibling tabs with instant tactile touch feedback
        val cardVendorEarnings = container.findViewById<View>(R.id.cardVendorEarnings)
        listOfNotNull(btnQuickAddProduct, btnQuickManageStock, btnQuickViewOrders, btnViewAllOrders, cardVendorEarnings, btnFixStock, btnQuickPaymentHistory).forEach { view ->
            view.setOnTouchListener { v, event ->
                when (event.action) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        v.animate().scaleX(0.95f).scaleY(0.95f).setDuration(100).setInterpolator(android.view.animation.OvershootInterpolator()).start()
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(100).setInterpolator(android.view.animation.OvershootInterpolator()).start()
                    }
                }
                false
            }
        }

        btnQuickAddProduct?.setOnClickListener { 
            context.startActivity(Intent(context, AddProductActivity::class.java)) 
        }
        btnQuickManageStock?.setOnClickListener { navigateToInventoryTab(openAdd = false) }
        btnQuickViewOrders?.setOnClickListener { navigateToOrdersTab() }
        btnViewAllOrders?.setOnClickListener { navigateToOrdersTab() }
        cardVendorEarnings?.setOnClickListener {
            context.startActivity(Intent(context, VendorPaymentHistoryActivity::class.java))
        }
        btnFixStock?.setOnClickListener { navigateToInventoryTab(openAdd = false) }
        btnQuickPaymentHistory?.setOnClickListener {
            context.startActivity(Intent(context, VendorPaymentHistoryActivity::class.java))
        }
    }

    private fun setupListeners() {
        if (currentUid.isEmpty()) return

        // 1. Store open/closed toggle
        userListener = db.collection("users").document(currentUid)
            .addSnapshotListener { doc, error ->
                if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                val storeOpen = doc.getBoolean("storeOpen") ?: true
                switchStoreOpen?.apply {
                    setOnCheckedChangeListener(null)
                    isChecked = storeOpen
                    updateStatusBadge(storeOpen)
                    setOnCheckedChangeListener { _, checked -> updateStoreOpenInFirestore(checked) }
                }
            }

        // 2. Products - count, low-stock detection & vendor catalog tracking
        productsListener = db.collection("products")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val isAdmin = isAdminRole()
                var count = 0
                var outOfStock = 0
                var lowStock = 0

                vendorProductIds.clear()
                vendorProductNames.clear()

                for (doc in snapshot) {
                    val vId = doc.getString("vendorId")
                    val pId = doc.getString("productId") ?: doc.id
                    val pName = doc.getString("productName") ?: doc.getString("name") ?: ""
                    val belongs = isAdmin || (currentUid.isNotEmpty() && currentUid == vId)
                    if (belongs) {
                        vendorProductIds.add(pId)
                        if (pName.isNotEmpty()) vendorProductNames.add(pName.lowercase())
                    }
                    if (!belongs) continue
                    count++

                    val stockQty = doc.getLong("stockQuantity")?.toInt() ?: 0
                    val inStockFlag = doc.getBoolean("inStock") ?: doc.getBoolean("isActive") ?: true
                    if (!inStockFlag || stockQty == 0) outOfStock++
                    else if (stockQty in 1..5) lowStock++
                }
                txtStatProducts?.text = count.toString()
                updateLowStockAlert(outOfStock, lowStock)
            }

        // 3. Orders - all stats + chart
        ordersListener = db.collection("orders")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val isAdmin = isAdminRole()

                val recentOrders = mutableListOf<Order>()

                for (doc in snapshot) {
                    val vId = doc.getString("vendorId")
                    val o = doc.toObject(Order::class.java) ?: Order()
                    if (o.orderId.isNullOrEmpty()) o.orderId = doc.id

                    var belongsToVendor = isAdmin || (currentUid.isNotEmpty() && (currentUid == vId || (o.vendorId != null && o.vendorId == currentUid)))

                    if (!belongsToVendor && (vendorProductIds.isNotEmpty() || vendorProductNames.isNotEmpty())) {
                        val itemsList = o.items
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

                    if (!belongsToVendor) continue

                    val amt = (doc.getDouble("totalAmount")
                        ?: doc.getDouble("totalPrice")
                        ?: doc.getDouble("amount")
                        ?: o.totalAmount
                        ?: o.totalPrice
                        ?: 0.0)
                    o.totalAmount = amt
                    o.totalPrice = amt

                    val ts = doc.getLong("timestampPlaced")
                        ?: doc.getLong("timestampCompleted")
                        ?: doc.getLong("lastUpdated")
                        ?: doc.getLong("createdAt")
                        ?: doc.getLong("timestamp")
                        ?: 0L
                    o.timestampPlaced = ts

                    val status = (doc.getString("status") ?: doc.getString("orderStatus") ?: "placed").lowercase().trim()
                    o.status = status
                    o.orderStatus = status

                    recentOrders.add(o)
                }

                allFetchedOrders = recentOrders
                recalculateAll()
            }
    }

    private fun updateChipSelection(chips: List<TextView?>, selected: TextView) {
        val themePrefs = context.getSharedPreferences("freshcart_theme", android.content.Context.MODE_PRIVATE)
        val isDark = themePrefs.getBoolean("dark_mode", false)
        for (chip in chips) {
            if (chip == selected) {
                chip?.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#10B981"))
                chip?.setTextColor(Color.WHITE)
            } else {
                val unselectedBg = if (isDark) "#1E293B" else "#E5E7EB"
                val unselectedText = if (isDark) "#94A3B8" else "#475569"
                chip?.backgroundTintList = android.content.res.ColorStateList.valueOf(Color.parseColor(unselectedBg))
                chip?.setTextColor(Color.parseColor(unselectedText))
            }
        }
    }
    
    private fun recalculateAll() {
        val todayStart = todayStartMillis()
        val monthStart = monthStartMillis()

        var totalOrders = 0
        var totalRevenue = 0.0
        var todayOrders = 0
        var todayRevenue = 0.0
        var monthRevenue = 0.0
        var monthOrders = 0
        var pendingCount = 0
        var confirmedCount = 0
        var outCount = 0
        var deliveredCount = 0

        for (o in allFetchedOrders) {
            totalOrders++
            totalRevenue += o.totalAmount

            val ts = o.timestampPlaced
            val status = o.status.lowercase()

            when {
                status in listOf("placed", "new", "pending") -> pendingCount++
                status in listOf("confirmed", "preparing", "accepted", "packed", "ready_for_pickup") -> confirmedCount++
                status in listOf("out_for_delivery", "dispatched", "shipped", "picked_up", "on_route", "arrived", "nearby") -> outCount++
                status in listOf("delivered", "completed", "paid") -> deliveredCount++
            }

            if (ts >= todayStart) {
                todayOrders++
                todayRevenue += o.totalAmount
            }
            if (ts >= monthStart) {
                monthRevenue += o.totalAmount
                monthOrders++
            }
        }
        
        val sortedOrders = allFetchedOrders.sortedByDescending { it.timestampPlaced }

        updateStats(totalOrders, totalRevenue, todayOrders, todayRevenue, pendingCount,
            confirmedCount, outCount, deliveredCount, monthRevenue, monthOrders, sortedOrders)
        
        recalculateChart()
    }

    private fun recalculateChart() {
        val labels = mutableListOf<String>()
        val values = mutableListOf<Float>()
        
        var chartTotal = 0.0
        
        // Use calendar start of today (midnight 00:00:00) so today's bucket matches today's stats card 100%
        val calToday = Calendar.getInstance()
        calToday.set(Calendar.HOUR_OF_DAY, 0)
        calToday.set(Calendar.MINUTE, 0)
        calToday.set(Calendar.SECOND, 0)
        calToday.set(Calendar.MILLISECOND, 0)
        val todayMidnight = calToday.timeInMillis
        val oneDayMillis = 24L * 60 * 60 * 1000

        when (currentFilter) {
            "7D" -> {
                txtChartTitle?.text = "7-Day Revenue"
                val weekDayRevenue = FloatArray(7) { 0f }
                for (o in allFetchedOrders) {
                    val ts = o.timestampPlaced
                    val daysAgo = if (ts >= todayMidnight) {
                        0
                    } else {
                        ((todayMidnight - ts) / oneDayMillis + 1).toInt()
                    }
                    if (daysAgo in 0..6) {
                        weekDayRevenue[6 - daysAgo] += o.totalAmount.toFloat()
                        chartTotal += o.totalAmount
                    }
                }
                for (i in 6 downTo 0) {
                    val c = Calendar.getInstance()
                    c.add(Calendar.DAY_OF_YEAR, -i)
                    labels.add(if (i == 0) "Today" else listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")[c.get(Calendar.DAY_OF_WEEK) - 1])
                }
                values.addAll(weekDayRevenue.toList())
                txtWeeklyTotal?.text = "${com.example.freshcart.utils.CurrencyUtils.formatRupee(chartTotal)} this week"
            }
            "1M" -> {
                txtChartTitle?.text = "30-Day Revenue"
                val weekRevenue = FloatArray(4) { 0f }
                for (o in allFetchedOrders) {
                    val ts = o.timestampPlaced
                    val daysAgo = if (ts >= todayMidnight) 0 else ((todayMidnight - ts) / oneDayMillis + 1).toInt()
                    if (daysAgo in 0..29) {
                        val weekIdx = 3 - (daysAgo / 7).coerceAtMost(3)
                        weekRevenue[weekIdx] += o.totalAmount.toFloat()
                        chartTotal += o.totalAmount
                    }
                }
                labels.addAll(listOf("Wk1", "Wk2", "Wk3", "Wk4"))
                values.addAll(weekRevenue.toList())
                txtWeeklyTotal?.text = "${com.example.freshcart.utils.CurrencyUtils.formatRupee(chartTotal)} this month"
            }
            "6M" -> {
                txtChartTitle?.text = "6-Month Revenue"
                val monthRevenue = FloatArray(6) { 0f }
                val cal = Calendar.getInstance()
                for (o in allFetchedOrders) {
                    val oCal = Calendar.getInstance().apply { timeInMillis = o.timestampPlaced }
                    val curYear = cal.get(Calendar.YEAR)
                    val curMonth = cal.get(Calendar.MONTH)
                    val oYear = oCal.get(Calendar.YEAR)
                    val oMonth = oCal.get(Calendar.MONTH)
                    val monthsAgo = (curYear - oYear) * 12 + (curMonth - oMonth)
                    if (monthsAgo in 0..5) {
                        monthRevenue[5 - monthsAgo] += o.totalAmount.toFloat()
                        chartTotal += o.totalAmount
                    }
                }
                val mNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                for (i in 5 downTo 0) {
                    val c = Calendar.getInstance()
                    c.add(Calendar.MONTH, -i)
                    labels.add(mNames[c.get(Calendar.MONTH)])
                }
                values.addAll(monthRevenue.toList())
                txtWeeklyTotal?.text = "${com.example.freshcart.utils.CurrencyUtils.formatRupee(chartTotal)} last 6 months"
            }
            "1Y" -> {
                txtChartTitle?.text = "1-Year Revenue"
                val monthRevenue = FloatArray(12) { 0f }
                val cal = Calendar.getInstance()
                for (o in allFetchedOrders) {
                    val oCal = Calendar.getInstance().apply { timeInMillis = o.timestampPlaced }
                    val curYear = cal.get(Calendar.YEAR)
                    val curMonth = cal.get(Calendar.MONTH)
                    val oYear = oCal.get(Calendar.YEAR)
                    val oMonth = oCal.get(Calendar.MONTH)
                    val monthsAgo = (curYear - oYear) * 12 + (curMonth - oMonth)
                    if (monthsAgo in 0..11) {
                        monthRevenue[11 - monthsAgo] += o.totalAmount.toFloat()
                        chartTotal += o.totalAmount
                    }
                }
                val mNames = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                for (i in 11 downTo 0) {
                    val c = Calendar.getInstance()
                    c.add(Calendar.MONTH, -i)
                    labels.add(mNames[c.get(Calendar.MONTH)])
                }
                values.addAll(monthRevenue.toList())
                txtWeeklyTotal?.text = "${com.example.freshcart.utils.CurrencyUtils.formatRupee(chartTotal)} this year"
            }
        }
        
        chartRevenue?.values = values
        chartRevenue?.labels = labels
        chartRevenue?.todayIndex = values.size - 1
    }

    private fun updateStats(
        totalOrders: Int, totalRevenue: Double,
        todayOrders: Int, todayRevenue: Double,
        pendingCount: Int, confirmedCount: Int, outCount: Int, deliveredCount: Int,
        monthRevenue: Double, monthOrders: Int,
        recentOrders: List<Order>
    ) {
        txtStatOrders?.text = totalOrders.toString()
        txtStatRevenue?.text = com.example.freshcart.utils.CurrencyUtils.formatRupee(totalRevenue)

        txtStatTodayOrders?.text = todayOrders.toString()
        txtStatTodayRevenue?.text = com.example.freshcart.utils.CurrencyUtils.formatRupee(todayRevenue)
        txtStatPending?.text = pendingCount.toString()

        txtStatusPlaced?.text = pendingCount.toString()
        txtStatusConfirmed?.text = confirmedCount.toString()
        txtStatusOut?.text = outCount.toString()
        txtStatusDelivered?.text = deliveredCount.toString()

        txtMonthRevenue?.text = com.example.freshcart.utils.CurrencyUtils.formatRupee(monthRevenue)
        txtMonthOrders?.text = "$monthOrders orders"

        val avg = if (totalOrders > 0) (totalRevenue / totalOrders).toInt() else 0
        txtAvgOrderValue?.text = com.example.freshcart.utils.CurrencyUtils.formatRupee(avg)

        // Weekly chart is now handled by recalculateChart()

        // Recent orders - show top 5
        val top5 = recentOrders.take(5)
        recentOrderAdapter?.setOrderList(top5)
        layoutNoRecentOrders?.visibility = if (top5.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun exportToCsv() {
        if (allFetchedOrders.isEmpty()) {
            Toast.makeText(context, "No data to export", Toast.LENGTH_SHORT).show()
            return
        }
        
        try {
            val file = File(context.cacheDir, "vendor_report_${System.currentTimeMillis()}.csv")
            val writer = FileWriter(file)
            writer.append("Order ID,Date,Status,Total Amount\n")
            
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
            
            for (o in allFetchedOrders) {
                val dateStr = sdf.format(Date(o.timestampPlaced))
                val safeId = o.orderId.replace(",", "")
                val safeStatus = o.status.replace(",", "")
                writer.append("$safeId,$dateStr,$safeStatus,${o.totalAmount}\n")
            }
            writer.flush()
            writer.close()
            
            val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, "Vendor Report")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Export Report"))
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Export failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateLowStockAlert(outOfStock: Int, lowStock: Int) {
        val total = outOfStock + lowStock
        if (total > 0) {
            cardLowStockAlert?.visibility = View.VISIBLE
            val desc = when {
                outOfStock > 0 && lowStock > 0 -> "$outOfStock out of stock, $lowStock low stock"
                outOfStock > 0 -> "$outOfStock product${if (outOfStock > 1) "s" else ""} out of stock"
                else -> "$lowStock product${if (lowStock > 1) "s" else ""} running low"
            }
            txtLowStockDesc?.text = desc
        } else {
            cardLowStockAlert?.visibility = View.GONE
        }
    }

    private fun updateStatusBadge(isOpen: Boolean) {
        if (isOpen) {
            txtStoreStatusBadge?.text = "● Store Active & Accepting Orders"
            txtStoreStatusBadge?.setTextColor(0xFF34D399.toInt())
            txtStoreStatusDesc?.text = "Customers can place orders from your catalog"
        } else {
            txtStoreStatusBadge?.text = "● Temporarily Closed"
            txtStoreStatusBadge?.setTextColor(0xFFF87171.toInt())
            txtStoreStatusDesc?.text = "Store is paused. Customers cannot place new orders"
        }
    }

    private fun updateStoreOpenInFirestore(isOpen: Boolean) {
        updateStatusBadge(isOpen)
        if (currentUid.isEmpty()) return
        db.collection("users").document(currentUid)
            .set(mapOf("storeOpen" to isOpen), SetOptions.merge())
            .addOnSuccessListener {
                Toast.makeText(context, if (isOpen) "Store is now Open" else "Store is now Paused", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener {
                Toast.makeText(context, "Failed to update store status", Toast.LENGTH_SHORT).show()
            }
    }

    private fun isAdminRole(): Boolean =
        "ADMIN".equals(userRole, ignoreCase = true) || "SUPERADMIN".equals(userRole, ignoreCase = true)

    private fun todayStartMillis(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun monthStartMillis(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun navigateToOrdersTab() {
        val activity = context as? com.example.freshcart.activities.HomeActivity ?: return
        activity.switchTab(11) // Tab 11 = Vendor Orders
    }

    private fun navigateToInventoryTab(openAdd: Boolean) {
        val activity = context as? com.example.freshcart.activities.HomeActivity ?: return
        activity.switchTab(12) // Tab 12 = Vendor Inventory
    }

    fun onDestroy() {
        productsListener?.remove()
        ordersListener?.remove()
        userListener?.remove()
    }
}
