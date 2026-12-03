package com.example.freshcart.ui.customer

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.firebase.UserRepository
import com.example.freshcart.models.Order
import com.example.freshcart.models.Product
import com.example.freshcart.ui.order.KotlinOrderTrackingActivity
import com.example.freshcart.ui.vendor.VendorPaymentHistoryActivity
import com.example.freshcart.utils.NavigationUtils
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.utils.StripePaymentManager
import com.example.freshcart.utils.WindowUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult
import java.text.SimpleDateFormat
import java.util.*

class WalletActivity : AppCompatActivity() {

    private lateinit var txtWalletTitle: TextView
    private lateinit var txtBalanceLabel: TextView
    private lateinit var txtBalanceSubtext: TextView
    private lateinit var txtHistoryHeader: TextView
    private lateinit var txtWalletBalance: TextView
    private lateinit var txtEarnedCashBalance: TextView
    private lateinit var txtEarnedCashLabel: TextView
    private lateinit var txtEarnedCashSub: TextView
    private lateinit var txtFreshCoinsLabel: TextView
    private lateinit var layoutEarnedCashContainer: View
    private lateinit var viewCardDivider: View
    private lateinit var layoutVendorPayoutShortcut: View
    private lateinit var btnAddMoney: Button
    private lateinit var rvTransactions: RecyclerView
    private lateinit var txtNoTransactions: TextView
    private lateinit var progressBar: ProgressBar

    private var isDriverEarningsMode = false
    private var isVendorEarningsMode = false
    private var currentBalance = 0
    private var pendingTopUpAmount = 0
    private lateinit var paymentSheet: PaymentSheet
    private val db = FirebaseFirestore.getInstance()
    private var uid: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_wallet)

        findViewById<View>(R.id.btnHeaderCart)?.setOnClickListener {
            NavigationUtils.openCartTab(this)
        }

        WindowUtils.setLightStatusBar(this)

        val rootLayout = findViewById<View>(android.R.id.content)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(rootLayout) { view, windowInsets ->
            val insets = windowInsets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            view.setPadding(0, insets.top, 0, 0)
            windowInsets
        }

        uid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
        if (uid.isEmpty()) {
            uid = SessionManager(this).firebaseUid
        }
        if (uid.isEmpty()) {
            Toast.makeText(this, "Please log in to see wallet", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val session = SessionManager(this)
        val userRole = session.userRole?.uppercase(Locale.ROOT) ?: "CUSTOMER"
        val isExplicitDriverIntent = intent.getBooleanExtra("is_driver_earnings", false)
        val isExplicitVendorIntent = intent.getBooleanExtra("is_vendor_earnings", false)

        isDriverEarningsMode = isExplicitDriverIntent || (userRole == "DELIVERY")
        isVendorEarningsMode = isExplicitVendorIntent || (userRole == "VENDOR")

        txtWalletTitle = findViewById(R.id.txtWalletTitle)
        txtBalanceLabel = findViewById(R.id.txtBalanceLabel)
        txtBalanceSubtext = findViewById(R.id.txtBalanceSubtext)
        txtHistoryHeader = findViewById(R.id.txtHistoryHeader)
        txtWalletBalance = findViewById(R.id.txtWalletBalance)
        txtEarnedCashBalance = findViewById(R.id.txtEarnedCashBalance)
        txtEarnedCashLabel = findViewById(R.id.txtEarnedCashLabel)
        txtEarnedCashSub = findViewById(R.id.txtEarnedCashSub)
        txtFreshCoinsLabel = findViewById(R.id.txtFreshCoinsLabel)
        layoutEarnedCashContainer = findViewById(R.id.layoutEarnedCashContainer)
        viewCardDivider = findViewById(R.id.viewCardDivider)
        layoutVendorPayoutShortcut = findViewById(R.id.layoutVendorPayoutShortcut)
        btnAddMoney = findViewById(R.id.btnAddMoney)
        rvTransactions = findViewById(R.id.rvWalletTransactions)
        txtNoTransactions = findViewById(R.id.txtNoTransactions)
        progressBar = findViewById(R.id.walletProgressBar)

        rvTransactions.layoutManager = LinearLayoutManager(this)
        findViewById<View>(R.id.btnWalletBack).setOnClickListener { finish() }

        StripePaymentManager.init(this)
        paymentSheet = PaymentSheet(this, ::onPaymentSheetResult)
        btnAddMoney.setOnClickListener { showAddMoneyDialog() }

        loadWalletBalance()

        when {
            isDriverEarningsMode -> setupDriverEarningsUI()
            isVendorEarningsMode -> setupVendorEarningsUI()
            else -> setupCustomerWalletUI()
        }
    }

    private fun setupCustomerWalletUI() {
        // Customer role: Do NOT show Earned Cash box at all
        layoutEarnedCashContainer.visibility = View.GONE
        viewCardDivider.visibility = View.GONE
        layoutVendorPayoutShortcut.visibility = View.GONE

        txtWalletTitle.text = "My Wallet & FreshCash"
        txtBalanceLabel.text = "FreshCash Wallet Balance"
        txtFreshCoinsLabel.text = "FreshCash"
        txtBalanceSubtext.text = "Usable on Orders & Instant Checkout"
        btnAddMoney.text = "+ Top-Up FreshCash"
        txtHistoryHeader.text = "Transaction History"

        loadCustomerTransactionHistory()
    }

    private fun setupDriverEarningsUI() {
        layoutEarnedCashContainer.visibility = View.VISIBLE
        viewCardDivider.visibility = View.VISIBLE
        layoutVendorPayoutShortcut.visibility = View.GONE

        txtWalletTitle.text = "Delivery Earnings & FreshCash"
        txtBalanceLabel.text = "Driver Earnings & FreshCoins"
        txtEarnedCashLabel.text = "Earned Cash"
        txtEarnedCashSub.text = "Delivery Trips"
        txtFreshCoinsLabel.text = "FreshCoins"
        txtBalanceSubtext.text = "Usable on Orders"
        btnAddMoney.text = "+ Add FreshCoins (Top-Up)"
        txtHistoryHeader.text = "Earned Amount & Trips History"

        loadDriverEarnings()
    }

    private fun setupVendorEarningsUI() {
        layoutEarnedCashContainer.visibility = View.VISIBLE
        viewCardDivider.visibility = View.VISIBLE
        layoutVendorPayoutShortcut.visibility = View.VISIBLE

        txtWalletTitle.text = "Vendor Earnings & FreshCash"
        txtBalanceLabel.text = "Store Earnings & FreshCash"
        txtEarnedCashLabel.text = "Earned Cash"
        txtEarnedCashSub.text = "Store Sales & Orders"
        txtFreshCoinsLabel.text = "FreshCash"
        txtBalanceSubtext.text = "Usable on Orders"
        btnAddMoney.text = "+ Add FreshCash (Top-Up)"
        txtHistoryHeader.text = "Store Earnings & Transaction History"

        layoutVendorPayoutShortcut.setOnClickListener {
            startActivity(Intent(this, VendorPaymentHistoryActivity::class.java))
        }

        loadVendorEarnings()
    }

    private fun loadCustomerTransactionHistory() {
        progressBar.visibility = View.VISIBLE
        val customerTxList = mutableListOf<WalletTxItem>()

        // 1. Fetch wallet transactions (credits, debits, cashbacks, top-ups)
        db.collection("walletTransactions")
            .whereEqualTo("userId", uid)
            .get()
            .addOnSuccessListener { txSnap ->
                for (doc in txSnap.documents) {
                    val amount = doc.getLong("amount")?.toInt() ?: continue
                    val type = doc.getString("type") ?: "CREDIT"
                    val description = doc.getString("description") ?: "Wallet Transaction"
                    val timestamp = doc.getLong("timestamp") ?: 0L
                    val orderId = doc.getString("orderId")
                    customerTxList.add(
                        WalletTxItem(
                            type = type,
                            amount = amount,
                            description = description,
                            timestamp = if (timestamp > 0) timestamp else System.currentTimeMillis(),
                            orderId = orderId
                        )
                    )
                }

                // 2. Also cross-reference user orders for any wallet payments / cashbacks
                db.collection("orders")
                    .whereEqualTo("userId", uid)
                    .get()
                    .addOnSuccessListener { orderSnap ->
                        progressBar.visibility = View.GONE
                        for (doc in orderSnap.documents) {
                            val orderId = doc.getString("orderId") ?: doc.id
                            val shortId = if (orderId.length > 8) orderId.takeLast(8).uppercase() else orderId.uppercase()
                            val coinsUsed = doc.getLong("coinsUsed")?.toInt() ?: 0
                            val cashback = doc.getLong("cashbackEarned")?.toInt() ?: 0
                            val payMethod = doc.getString("paymentMethod") ?: ""
                            val payStatus = doc.getString("paymentStatus") ?: ""
                            val time = doc.getLong("timestampPlaced") ?: doc.getLong("timestampCompleted") ?: 0L

                            if (coinsUsed > 0 && customerTxList.none { it.orderId == orderId && it.type == "DEBIT" }) {
                                customerTxList.add(
                                    WalletTxItem(
                                        type = "DEBIT",
                                        amount = coinsUsed,
                                        description = "Paid with FreshCash for Order #$shortId",
                                        timestamp = if (time > 0) time else System.currentTimeMillis(),
                                        orderId = orderId
                                    )
                                )
                            }
                            if (cashback > 0 && customerTxList.none { it.orderId == orderId && it.description.contains("Cashback", ignoreCase = true) }) {
                                customerTxList.add(
                                    WalletTxItem(
                                        type = "CREDIT",
                                        amount = cashback,
                                        description = "Cashback on Order #$shortId",
                                        timestamp = if (time > 0) time else System.currentTimeMillis(),
                                        orderId = orderId
                                    )
                                )
                            }
                        }

                        renderTransactionList(customerTxList, "No transactions yet.\nTop up FreshCash to get started!")
                    }
                    .addOnFailureListener {
                        progressBar.visibility = View.GONE
                        renderTransactionList(customerTxList, "No transactions yet.\nTop up FreshCash to get started!")
                    }
            }
            .addOnFailureListener {
                progressBar.visibility = View.GONE
                txtNoTransactions.visibility = View.VISIBLE
                txtNoTransactions.text = "Failed to load transactions."
            }
    }

    private fun loadDriverEarnings() {
        progressBar.visibility = View.VISIBLE
        var storedEarnings = 0

        // 1. Fetch total earnings from deliveryPartners collection
        db.collection("deliveryPartners").document(uid).get()
            .addOnSuccessListener { doc ->
                val earnings = doc.getDouble("earningsToday") ?: doc.getDouble("earnings") ?: 0.0
                storedEarnings = earnings.toInt()
                if (storedEarnings > 0) {
                    txtEarnedCashBalance.text = "₹$storedEarnings"
                }
            }
            .addOnFailureListener {
                txtEarnedCashBalance.text = "₹0"
            }

        // 2. Fetch all completed deliveries & earning transactions matching any driver ID field
        db.collection("orders")
            .get()
            .addOnSuccessListener { orderSnap ->
                var totalEarnedSum = 0
                val driverEarningsList = mutableListOf<WalletTxItem>()

                for (doc in orderSnap.documents) {
                    val pId = doc.getString("deliveryPartnerId") ?: ""
                    val dId = doc.getString("deliveryDriverId") ?: ""
                    val drvId = doc.getString("driverId") ?: ""
                    val aId = doc.getString("assignedDriverId") ?: ""

                    val isDriverOrder = pId == uid || dId == uid || drvId == uid || aId == uid
                    if (!isDriverOrder) continue

                    val orderId = doc.getString("orderId") ?: doc.id
                    val status = doc.getString("orderStatus") ?: doc.getString("status") ?: ""
                    val time = doc.getLong("timestampCompleted")
                        ?: doc.getLong("timestampPlaced")
                        ?: doc.getLong("lastUpdated")
                        ?: 0L

                    val shortId = if (orderId.length > 8) orderId.takeLast(8).uppercase() else orderId.uppercase()
                    val earningAmount = 75 // Flat ₹75 payout per completed delivery
                    totalEarnedSum += earningAmount

                    val statusFormatted = status.replace("_", " ").split(" ")
                        .joinToString(" ") { word -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() } }

                    driverEarningsList.add(
                        WalletTxItem(
                            type = "EARNING",
                            amount = earningAmount,
                            description = "Delivery Earning - Order #$shortId ($statusFormatted)",
                            timestamp = if (time > 0) time else System.currentTimeMillis(),
                            orderId = orderId
                        )
                    )
                }

                val finalEarnings = Math.max(totalEarnedSum, storedEarnings)
                txtEarnedCashBalance.text = "₹$finalEarnings"

                // 3. Also check walletTransactions for any driver bonuses or entries
                db.collection("walletTransactions")
                    .whereEqualTo("userId", uid)
                    .get()
                    .addOnSuccessListener { txSnap ->
                        progressBar.visibility = View.GONE
                        for (doc in txSnap.documents) {
                            val type = doc.getString("type") ?: ""
                            val amount = doc.getLong("amount")?.toInt() ?: 0
                            val desc = doc.getString("description") ?: "Earnings Payout"
                            val time = doc.getLong("timestamp") ?: 0L
                            val oid = doc.getString("orderId")

                            if (driverEarningsList.none { it.orderId == oid && !oid.isNullOrEmpty() }) {
                                driverEarningsList.add(
                                    WalletTxItem(
                                        type = type.ifEmpty { "EARNING" },
                                        amount = amount,
                                        description = desc,
                                        timestamp = if (time > 0) time else System.currentTimeMillis(),
                                        orderId = oid
                                    )
                                )
                            }
                        }

                        renderTransactionList(driverEarningsList, "No delivery earnings yet.\nComplete delivery orders to earn ₹75 per trip!")
                    }
                    .addOnFailureListener {
                        progressBar.visibility = View.GONE
                        renderTransactionList(driverEarningsList, "No delivery earnings yet.\nComplete delivery orders to earn ₹75 per trip!")
                    }
            }
            .addOnFailureListener {
                progressBar.visibility = View.GONE
                txtNoTransactions.visibility = View.VISIBLE
                txtNoTransactions.text = "No delivery earnings yet."
            }
    }

    private fun loadVendorEarnings() {
        progressBar.visibility = View.VISIBLE
        val vendorProductIds = mutableSetOf<String>()
        val vendorProductNames = mutableSetOf<String>()

        // 1. Fetch vendor catalog to attribute orders to this vendor
        db.collection("products")
            .get()
            .addOnSuccessListener { prodSnap ->
                for (doc in prodSnap.documents) {
                    val p = doc.toObject(Product::class.java) ?: continue
                    val vId = doc.getString("vendorId") ?: p.vendorId
                    if (uid.isNotEmpty() && vId == uid) {
                        if (!p.productId.isNullOrEmpty()) vendorProductIds.add(p.productId)
                        if (!p.name.isNullOrEmpty()) vendorProductNames.add(p.name.lowercase().trim())
                    }
                }

                // 2. Fetch all orders matching this vendor
                db.collection("orders")
                    .get()
                    .addOnSuccessListener { orderSnap ->
                        var totalEarnedSum = 0.0
                        val vendorEarningsList = mutableListOf<WalletTxItem>()

                        for (doc in orderSnap.documents) {
                            val order = doc.toObject(Order::class.java) ?: Order()
                            if (order.orderId.isNullOrEmpty()) order.orderId = doc.id

                            val vId = doc.getString("vendorId")
                            var belongsToVendor = uid.isNotEmpty() && (vId == uid || order.vendorId == uid)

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

                            val status = doc.getString("orderStatus") ?: doc.getString("status") ?: "completed"
                            val time = doc.getLong("timestampPlaced")
                                ?: doc.getLong("timestampCompleted")
                                ?: doc.getLong("lastUpdated")
                                ?: doc.getLong("createdAt")
                                ?: 0L

                            val orderId = order.orderId ?: doc.id
                            val shortId = if (orderId.length > 8) orderId.takeLast(8).uppercase() else orderId.uppercase()

                            totalEarnedSum += amt

                            val statusFormatted = status.replace("_", " ").split(" ")
                                .joinToString(" ") { word -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() } }

                            vendorEarningsList.add(
                                WalletTxItem(
                                    type = "EARNING",
                                    amount = amt.toInt(),
                                    description = "Store Sale - Order #$shortId ($statusFormatted)",
                                    timestamp = if (time > 0) time else System.currentTimeMillis(),
                                    orderId = orderId
                                )
                            )
                        }

                        txtEarnedCashBalance.text = "₹${totalEarnedSum.toInt()}"

                        // 3. Merge with wallet transactions
                        db.collection("walletTransactions")
                            .whereEqualTo("userId", uid)
                            .get()
                            .addOnSuccessListener { txSnap ->
                                progressBar.visibility = View.GONE
                                for (doc in txSnap.documents) {
                                    val type = doc.getString("type") ?: ""
                                    val amount = doc.getLong("amount")?.toInt() ?: 0
                                    val desc = doc.getString("description") ?: "Wallet Transaction"
                                    val time = doc.getLong("timestamp") ?: 0L
                                    val oid = doc.getString("orderId")

                                    if (vendorEarningsList.none { it.orderId == oid && !oid.isNullOrEmpty() }) {
                                        vendorEarningsList.add(
                                            WalletTxItem(
                                                type = type.ifEmpty { "CREDIT" },
                                                amount = amount,
                                                description = desc,
                                                timestamp = if (time > 0) time else System.currentTimeMillis(),
                                                orderId = oid
                                            )
                                        )
                                    }
                                }

                                renderTransactionList(vendorEarningsList, "No store sales yet.\nReceive customer orders to generate earnings!")
                            }
                            .addOnFailureListener {
                                progressBar.visibility = View.GONE
                                renderTransactionList(vendorEarningsList, "No store sales yet.\nReceive customer orders to generate earnings!")
                            }
                    }
                    .addOnFailureListener {
                        progressBar.visibility = View.GONE
                        txtNoTransactions.visibility = View.VISIBLE
                        txtNoTransactions.text = "No store earnings yet."
                    }
            }
            .addOnFailureListener {
                progressBar.visibility = View.GONE
                txtNoTransactions.visibility = View.VISIBLE
                txtNoTransactions.text = "No store earnings yet."
            }
    }

    private fun renderTransactionList(list: List<WalletTxItem>, emptyMessage: String) {
        val sortedList = list.sortedByDescending { it.timestamp }
        if (sortedList.isEmpty()) {
            txtNoTransactions.visibility = View.VISIBLE
            txtNoTransactions.text = emptyMessage
            rvTransactions.visibility = View.GONE
        } else {
            txtNoTransactions.visibility = View.GONE
            rvTransactions.visibility = View.VISIBLE
            rvTransactions.adapter = WalletTransactionAdapter(sortedList) { item ->
                item.orderId?.let { oid ->
                    if (oid.isNotEmpty()) {
                        val intent = Intent(this, KotlinOrderTrackingActivity::class.java).apply {
                            putExtra("orderId", oid)
                        }
                        startActivity(intent)
                    }
                }
            }
        }
    }

    private fun showAddMoneyDialog() {
        val dialog = android.app.Dialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_wallet_money, null)
        dialog.setContentView(dialogView)
        dialog.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val txtBalance = dialogView.findViewById<TextView>(R.id.txtDialogCurrentBalance)
        val etCustomAmount = dialogView.findViewById<EditText>(R.id.etTopUpCustomAmount)
        val btnProceed = dialogView.findViewById<Button>(R.id.btnProceedAddMoney)
        val btnClose = dialogView.findViewById<ImageView>(R.id.btnCloseAddMoneyDialog)

        val chip100 = dialogView.findViewById<TextView>(R.id.chipAmount100)
        val chip250 = dialogView.findViewById<TextView>(R.id.chipAmount250)
        val chip500 = dialogView.findViewById<TextView>(R.id.chipAmount500)
        val chip1000 = dialogView.findViewById<TextView>(R.id.chipAmount1000)
        val chip2000 = dialogView.findViewById<TextView>(R.id.chipAmount2000)

        val allChips = listOf(chip100, chip250, chip500, chip1000, chip2000)

        txtBalance?.text = "Current Balance: ₹$currentBalance"

        fun updateSelectedChip(selectedAmount: Int) {
            allChips.forEach { chip ->
                chip.setBackgroundResource(R.drawable.bg_tip_chip_unselected)
                chip.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.text_primary))
            }
            val matchingChip = when (selectedAmount) {
                100 -> chip100
                250 -> chip250
                500 -> chip500
                1000 -> chip1000
                2000 -> chip2000
                else -> null
            }
            matchingChip?.apply {
                setBackgroundResource(R.drawable.bg_tip_chip_selected)
                setTextColor(Color.parseColor("#16A34A"))
            }
        }

        fun updateButtonText(amount: Int) {
            when {
                amount <= 0 -> {
                    btnProceed.text = "Enter Valid Amount"
                    btnProceed.isEnabled = false
                }
                amount > 50000 -> {
                    btnProceed.text = "Limit Exceeded (Max ₹50,000)"
                    btnProceed.isEnabled = false
                }
                else -> {
                    btnProceed.text = "🔒 Proceed to Top-Up ₹$amount"
                    btnProceed.isEnabled = true
                }
            }
        }

        chip100.setOnClickListener {
            etCustomAmount.setText("100")
            etCustomAmount.setSelection(etCustomAmount.text.length)
            updateSelectedChip(100)
            updateButtonText(100)
        }
        chip250.setOnClickListener {
            etCustomAmount.setText("250")
            etCustomAmount.setSelection(etCustomAmount.text.length)
            updateSelectedChip(250)
            updateButtonText(250)
        }
        chip500.setOnClickListener {
            etCustomAmount.setText("500")
            etCustomAmount.setSelection(etCustomAmount.text.length)
            updateSelectedChip(500)
            updateButtonText(500)
        }
        chip1000.setOnClickListener {
            etCustomAmount.setText("1000")
            etCustomAmount.setSelection(etCustomAmount.text.length)
            updateSelectedChip(1000)
            updateButtonText(1000)
        }
        chip2000.setOnClickListener {
            etCustomAmount.setText("2000")
            etCustomAmount.setSelection(etCustomAmount.text.length)
            updateSelectedChip(2000)
            updateButtonText(2000)
        }

        etCustomAmount.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val inputVal = s?.toString()?.toIntOrNull() ?: 0
                if (inputVal > 50000) {
                    etCustomAmount.error = "Max ₹50,000 per transaction"
                }
                updateSelectedChip(inputVal)
                updateButtonText(inputVal)
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        btnClose.setOnClickListener { dialog.dismiss() }

        btnProceed.setOnClickListener {
            val amount = etCustomAmount.text.toString().toIntOrNull() ?: 0
            if (amount < 10) {
                etCustomAmount.error = "Minimum top-up is ₹10"
                return@setOnClickListener
            }
            if (amount > 50000) {
                etCustomAmount.error = "Maximum top-up is ₹50,000 per transaction"
                return@setOnClickListener
            }

            dialog.dismiss()
            pendingTopUpAmount = amount
            initiateStripeTopUp(amount)
        }

        dialog.show()
    }

    private fun initiateStripeTopUp(amount: Int) {
        btnAddMoney.isEnabled = false
        btnAddMoney.text = "Connecting..."

        val amountInPaise = amount * 100
        StripePaymentManager.createPaymentIntent(
            amountInPaise = amountInPaise,
            description = "FreshCart Wallet Top-Up",
            onSuccess = { clientSecret, _ ->
                runOnUiThread {
                    btnAddMoney.text = if (isDriverEarningsMode) "+ Add FreshCoins (Top-Up)" else "+ Add FreshCash (Top-Up)"
                    btnAddMoney.isEnabled = true
                    paymentSheet.presentWithPaymentIntent(
                        clientSecret,
                        StripePaymentManager.buildPaymentSheetConfig()
                    )
                }
            },
            onFailure = { error ->
                runOnUiThread {
                    btnAddMoney.isEnabled = true
                    btnAddMoney.text = if (isDriverEarningsMode) "+ Add FreshCoins (Top-Up)" else "+ Add FreshCash (Top-Up)"
                    Toast.makeText(this, "Error: $error", Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    private fun onPaymentSheetResult(result: PaymentSheetResult) {
        when (result) {
            is PaymentSheetResult.Completed -> {
                addToWallet(pendingTopUpAmount)
            }
            is PaymentSheetResult.Canceled -> {
                Toast.makeText(this, "Payment cancelled", Toast.LENGTH_SHORT).show()
            }
            is PaymentSheetResult.Failed -> {
                Toast.makeText(this, "Payment failed: ${result.error.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun addToWallet(amount: Int) {
        val newBalance = currentBalance + amount
        UserRepository.updateWalletBalance(uid, newBalance, {
            currentBalance = newBalance
            txtWalletBalance.text = "₹$currentBalance"
            Toast.makeText(this, "₹$amount added to wallet!", Toast.LENGTH_SHORT).show()

            val txData = hashMapOf(
                "userId" to uid,
                "amount" to amount,
                "type" to "CREDIT",
                "description" to "Wallet Top-Up via Stripe",
                "timestamp" to System.currentTimeMillis()
            )
            db.collection("walletTransactions").add(txData)
                .addOnSuccessListener {
                    when {
                        isDriverEarningsMode -> loadDriverEarnings()
                        isVendorEarningsMode -> loadVendorEarnings()
                        else -> loadCustomerTransactionHistory()
                    }
                }
        }, {
            Toast.makeText(this, "Failed to update wallet", Toast.LENGTH_SHORT).show()
        })
    }

    private fun loadWalletBalance() {
        UserRepository.getUserDocument(uid, { user ->
            if (user != null) {
                currentBalance = user.walletBalance
                txtWalletBalance.text = "₹$currentBalance"
            }
        }, null)
    }

    data class WalletTxItem(
        val type: String,
        val amount: Int,
        val description: String,
        val timestamp: Long,
        val orderId: String? = null
    )

    inner class WalletTransactionAdapter(
        private val items: List<WalletTxItem>,
        private val onItemClick: ((WalletTxItem) -> Unit)? = null
    ) : RecyclerView.Adapter<WalletTransactionAdapter.VH>() {

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val txtDesc: TextView = view.findViewById(R.id.txtTxDescription)
            val txtAmount: TextView = view.findViewById(R.id.txtTxAmount)
            val txtDate: TextView = view.findViewById(R.id.txtTxDate)
            val txtType: TextView = view.findViewById(R.id.txtTxType)
            val viewDot: View = view.findViewById(R.id.viewTxDot)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_wallet_transaction, parent, false)
            return VH(v)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]
            holder.txtDesc.text = item.description

            val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
            holder.txtDate.text = sdf.format(Date(if (item.timestamp > 0) item.timestamp else System.currentTimeMillis()))

            when (item.type) {
                "CREDIT", "EARNING", "BONUS" -> {
                    holder.txtAmount.text = "+₹${item.amount}"
                    holder.txtAmount.setTextColor(Color.parseColor("#16A34A"))
                    holder.txtType.text = if (item.type == "EARNING") "EARNED" else "CREDITED"
                    holder.txtType.setTextColor(Color.parseColor("#16A34A"))
                    holder.viewDot.setBackgroundResource(R.drawable.bg_circle_green)
                }
                "DEBIT" -> {
                    holder.txtAmount.text = "-₹${item.amount}"
                    holder.txtAmount.setTextColor(Color.parseColor("#DC2626"))
                    holder.txtType.text = "DEBITED"
                    holder.txtType.setTextColor(Color.parseColor("#DC2626"))
                    holder.viewDot.setBackgroundResource(R.drawable.bg_circle_red)
                }
                "REFUND" -> {
                    holder.txtAmount.text = "+₹${item.amount}"
                    holder.txtAmount.setTextColor(Color.parseColor("#D97706"))
                    holder.txtType.text = "REFUNDED"
                    holder.txtType.setTextColor(Color.parseColor("#D97706"))
                    holder.viewDot.setBackgroundResource(R.drawable.bg_circle_gold_vip)
                }
                else -> {
                    holder.txtAmount.text = "₹${item.amount}"
                    holder.txtAmount.setTextColor(Color.DKGRAY)
                    holder.txtType.text = item.type
                    holder.txtType.setTextColor(Color.DKGRAY)
                    holder.viewDot.setBackgroundResource(R.drawable.bg_circle_green)
                }
            }

            holder.itemView.setOnClickListener {
                onItemClick?.invoke(item)
            }
        }

        override fun getItemCount(): Int = items.size
    }
}

