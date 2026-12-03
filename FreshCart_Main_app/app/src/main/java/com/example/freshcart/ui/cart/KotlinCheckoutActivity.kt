package com.example.freshcart.ui.cart

import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.example.freshcart.R
import com.example.freshcart.activities.HomeActivity
import com.example.freshcart.models.DeliveryAddress
import com.example.freshcart.models.Order
import com.example.freshcart.repository.KotlinOrderRepository
import com.example.freshcart.ui.customer.KotlinHelpSupportActivity
import com.example.freshcart.ui.order.KotlinOrderTrackingActivity
import com.example.freshcart.utils.FeeCalculator
import com.example.freshcart.utils.FirebaseCartManager
import com.example.freshcart.utils.InvoicePdfGenerator
import com.example.freshcart.utils.NavigationUtils
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.utils.StripePaymentManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import java.text.SimpleDateFormat
import java.util.*
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult

class KotlinCheckoutActivity : AppCompatActivity() {

    private lateinit var etFullName: EditText
    private lateinit var etAddress: EditText
    private lateinit var etPhone: EditText
    private lateinit var rgPaymentMethods: RadioGroup
    private lateinit var btnPayNow: Button
    private lateinit var btnBack: View
    private lateinit var btnCheckoutHelp: ImageView

    private lateinit var txtSubtotal: TextView
    private lateinit var txtDelivery: TextView
    private lateinit var txtDiscount: TextView
    private lateinit var txtCheckoutTip: TextView
    private lateinit var layoutTipSummary: View
    private lateinit var txtTotal: TextView
    private lateinit var txtBottomPayAmount: TextView

    private var subtotal = 0.0
    private var delivery = 0.0
    private var discount = 0.0
    private var tip = 0.0
    private var total = 0.0

    private lateinit var switchWallet: com.google.android.material.switchmaterial.SwitchMaterial
    private lateinit var spinnerDeliverySlot: Spinner
    private lateinit var etPromoCode: EditText
    private lateinit var btnApplyPromo: Button

    private var selectedTip = 0.0
    private var selectedInstructions = mutableSetOf<String>()

    private var availableWalletBalance = 0
    private var isWalletApplied = false
    private var selectedDeliverySlot = "Standard Delivery (2-3 days)"
    private var appliedPromoCode = ""

    private var isDirectBuy = false
    private var directProduct: com.example.freshcart.models.Product? = null
    private var directProductId = ""
    private var directProductName = ""
    private var directUnitPrice = 0.0
    private var directUnit = "unit"
    private var directImageUrl = ""
    private var directVendorId = ""
    private var directQuantity = 1

    private lateinit var paymentSheet: PaymentSheet
    private var pendingPaymentIntentId = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_checkout)

        findViewById<View>(R.id.btnHeaderCart)?.setOnClickListener {
            NavigationUtils.openCartTab(this)
        }
        FirebaseCartManager.init(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }

        // Initialise Stripe
        StripePaymentManager.init(this)
        paymentSheet = PaymentSheet(this, ::onPaymentSheetResult)

        retrieveIntentData()
        initializeViews()
        setupTippingAndInstructions()
        bindBillingSummary()
        setupListeners()
    }

    private fun retrieveIntentData() {
        isDirectBuy = intent.getBooleanExtra("isDirectBuy", false)
        if (isDirectBuy) {
            directProduct = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getSerializableExtra("directProduct", com.example.freshcart.models.Product::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getSerializableExtra("directProduct") as? com.example.freshcart.models.Product
            }
            directProductId = intent.getStringExtra("directProductId") ?: directProduct?.productId ?: directProduct?.id ?: ""
            directProductName = intent.getStringExtra("directProductName") ?: directProduct?.name ?: directProduct?.productName ?: "Product"
            directUnitPrice = intent.getDoubleExtra("directUnitPrice", directProduct?.price ?: directProduct?.unitPrice ?: 0.0)
            directUnit = intent.getStringExtra("directUnit") ?: directProduct?.unit ?: "unit"
            directImageUrl = intent.getStringExtra("directImageUrl") ?: directProduct?.imageUrl ?: directProduct?.customImageUrl ?: ""
            directVendorId = intent.getStringExtra("directVendorId") ?: directProduct?.vendorId ?: ""
            directQuantity = intent.getIntExtra("directQuantity", 1).coerceAtLeast(1)

            subtotal = directUnitPrice * directQuantity
        } else {
            subtotal = intent.getDoubleExtra("subtotal", 0.0)
        }

        val isElite = SessionManager(this).isElite
        val fallbackDelivery = FeeCalculator.calculateDeliveryFee(subtotal, isElite)
        delivery = intent.getDoubleExtra("delivery", fallbackDelivery)

        val session = SessionManager(this)
        val intentCoupon = intent.getStringExtra("appliedCoupon") ?: session.appliedCouponCode
        val intentDiscountPct = intent.getDoubleExtra("couponDiscountPercent", session.appliedCouponDiscount)

        if (!intentCoupon.isNullOrEmpty() && intentDiscountPct > 0) {
            appliedPromoCode = intentCoupon
            discount = subtotal * intentDiscountPct
        } else {
            discount = intent.getDoubleExtra("discount", 0.0)
        }

        recomputeTotal()
    }

    private fun recomputeTotal() {
        total = Math.max(0.0, subtotal + delivery + tip - discount)
    }

    private fun initializeViews() {
        etFullName = findViewById(R.id.etFullName)
        etAddress = findViewById(R.id.etAddress)
        etPhone = findViewById(R.id.etPhone)
        rgPaymentMethods = findViewById(R.id.rgPaymentMethods)
        btnPayNow = findViewById(R.id.btnPayNow)
        btnBack = findViewById(R.id.btnCheckoutBack)
        btnCheckoutHelp = findViewById(R.id.btnCheckoutHelp)

        txtSubtotal = findViewById(R.id.txtCheckoutSubtotal)
        txtDelivery = findViewById(R.id.txtCheckoutDelivery)
        txtDiscount = findViewById(R.id.txtCheckoutDiscount)
        txtCheckoutTip = findViewById(R.id.txtCheckoutTip)
        layoutTipSummary = findViewById(R.id.layoutTipSummary)
        txtTotal = findViewById(R.id.txtCheckoutTotal)
        txtBottomPayAmount = findViewById(R.id.txtBottomPayAmount)

        switchWallet = findViewById(R.id.switchWallet)
        spinnerDeliverySlot = findViewById(R.id.spinnerDeliverySlot)
        etPromoCode = findViewById(R.id.etPromoCode)
        btnApplyPromo = findViewById(R.id.btnApplyPromo)

        val session = SessionManager(this)

        val slots = if (session.isElite) {
            arrayOf("VIP Express (Within 2 hours)", "VIP Same Day Evening (4 PM - 8 PM)", "Tomorrow Morning (8 AM - 12 PM)")
        } else {
            arrayOf("Standard Delivery (2-3 days)", "Tomorrow Morning (8 AM - 12 PM)", "Tomorrow Evening (4 PM - 8 PM)", "Express (Within 2 hours)")
        }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, slots)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerDeliverySlot.adapter = adapter

        if (session.isLoggedIn) {
            etFullName.setText(session.userName ?: "")
            etPhone.setText(session.userPhone ?: "")
            etAddress.setText(session.userAddress ?: "")
        }

        if (appliedPromoCode.isNotEmpty()) {
            etPromoCode.setText(appliedPromoCode)
            etPromoCode.isEnabled = false
            btnApplyPromo.text = "Applied"
            btnApplyPromo.isEnabled = false
        }

        loadWalletBalance()
    }

    private fun setupTippingAndInstructions() {
        val chipTip0 = findViewById<TextView>(R.id.chipTip0)
        val chipTip10 = findViewById<TextView>(R.id.chipTip10)
        val chipTip20 = findViewById<TextView>(R.id.chipTip20)
        val chipTip30 = findViewById<TextView>(R.id.chipTip30)
        val tipChips = listOf(chipTip0, chipTip10, chipTip20, chipTip30)

        fun updateTipSelection(selectedChip: TextView, tipVal: Double) {
            tipChips.forEach { chip ->
                chip.setBackgroundResource(R.drawable.bg_tip_chip_unselected)
                chip.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.text_primary))
            }
            selectedChip.setBackgroundResource(R.drawable.bg_tip_chip_selected)
            selectedChip.setTextColor(Color.parseColor("#16A34A"))
            tip = tipVal
            recomputeTotal()
            bindBillingSummary()
        }

        chipTip0?.setOnClickListener { updateTipSelection(chipTip0, 0.0) }
        chipTip10?.setOnClickListener { updateTipSelection(chipTip10, 10.0) }
        chipTip20?.setOnClickListener { updateTipSelection(chipTip20, 20.0) }
        chipTip30?.setOnClickListener { updateTipSelection(chipTip30, 30.0) }

        val chipInstDoor = findViewById<TextView>(R.id.chipInstDoor)
        val chipInstCall = findViewById<TextView>(R.id.chipInstCall)
        val chipInstBell = findViewById<TextView>(R.id.chipInstBell)
        val chipInstGuard = findViewById<TextView>(R.id.chipInstGuard)

        fun toggleInstruction(chip: TextView, label: String) {
            if (selectedInstructions.contains(label)) {
                selectedInstructions.remove(label)
                chip.setBackgroundResource(R.drawable.bg_tip_chip_unselected)
                chip.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.text_primary))
            } else {
                selectedInstructions.add(label)
                chip.setBackgroundResource(R.drawable.bg_tip_chip_selected)
                chip.setTextColor(Color.parseColor("#16A34A"))
            }
        }

        chipInstDoor?.setOnClickListener { toggleInstruction(chipInstDoor, "Leave at door") }
        chipInstCall?.setOnClickListener { toggleInstruction(chipInstCall, "Call before arriving") }
        chipInstBell?.setOnClickListener { toggleInstruction(chipInstBell, "Do not ring bell") }
        chipInstGuard?.setOnClickListener { toggleInstruction(chipInstGuard, "Leave with security") }
    }

    private fun bindBillingSummary() {
        var finalPay = total
        if (isWalletApplied) {
            if (availableWalletBalance >= finalPay) {
                finalPay = 0.0
            } else {
                finalPay -= availableWalletBalance
            }
        }

        txtSubtotal.text = "₹${subtotal.toInt()}"
        txtDelivery.text = if (delivery == 0.0) "FREE" else "₹${delivery.toInt()}"
        txtDiscount.text = "-₹${discount.toInt()}"

        if (tip > 0) {
            layoutTipSummary.visibility = View.VISIBLE
            txtCheckoutTip.text = "+₹${tip.toInt()}"
        } else {
            layoutTipSummary.visibility = View.GONE
        }

        txtTotal.text = "₹${finalPay.toInt()}"
        txtBottomPayAmount.text = "₹${finalPay.toInt()}"
    }

    private fun loadWalletBalance() {
        var uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrEmpty()) uid = SessionManager(this).firebaseUid
        if (!uid.isNullOrEmpty()) {
            com.example.freshcart.firebase.UserRepository.getUserDocument(uid, { user ->
                if (user != null) {
                    availableWalletBalance = user.walletBalance
                    switchWallet.text = "Pay with FreshCoins (₹$availableWalletBalance available)"
                    if (availableWalletBalance == 0) {
                        switchWallet.isEnabled = false
                    }
                }
            }, null)
        } else {
            switchWallet.isEnabled = false
        }
    }

    private fun setupListeners() {
        btnBack.setOnClickListener { finish() }

        btnCheckoutHelp.setOnClickListener {
            val intent = Intent(this, KotlinHelpSupportActivity::class.java).apply {
                putExtra("issueType", "General Feedback")
                putExtra("description", "Inquiry regarding Checkout of ₹${total.toInt()}")
            }
            startActivity(intent)
        }

        switchWallet.setOnCheckedChangeListener { _, isChecked ->
            isWalletApplied = isChecked
            bindBillingSummary()
        }

        btnApplyPromo.setOnClickListener {
            val code = etPromoCode.text.toString().trim().uppercase()
            if (code.isEmpty()) {
                etPromoCode.error = "Enter a code"
                return@setOnClickListener
            }
            val session = SessionManager(this)
            btnApplyPromo.isEnabled = false

            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("coupons")
                .whereEqualTo("code", code)
                .get()
                .addOnSuccessListener { snapshots ->
                    val coupon = snapshots?.documents?.firstOrNull()?.toObject(com.example.freshcart.models.Coupon::class.java)
                    if (coupon != null) {
                        processCheckoutCoupon(coupon, code, session)
                    } else {
                        // Fallback check on document ID
                        com.google.firebase.firestore.FirebaseFirestore.getInstance()
                            .collection("coupons")
                            .document(code)
                            .get()
                            .addOnSuccessListener { doc ->
                                val docCoupon = if (doc.exists()) doc.toObject(com.example.freshcart.models.Coupon::class.java) else null
                                if (docCoupon != null) {
                                    processCheckoutCoupon(docCoupon, code, session)
                                } else {
                                    btnApplyPromo.isEnabled = true
                                    Toast.makeText(this, "Invalid coupon code", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .addOnFailureListener {
                                btnApplyPromo.isEnabled = true
                                Toast.makeText(this, "Invalid coupon code", Toast.LENGTH_SHORT).show()
                            }
                    }
                }
                .addOnFailureListener {
                    btnApplyPromo.isEnabled = true
                    Toast.makeText(this, "Could not verify coupon. Check connection.", Toast.LENGTH_SHORT).show()
                }
        }

        spinnerDeliverySlot.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                selectedDeliverySlot = spinnerDeliverySlot.selectedItem.toString()
                (view as? TextView)?.setTextColor(androidx.core.content.ContextCompat.getColor(this@KotlinCheckoutActivity, R.color.text_primary))
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        btnPayNow.setOnClickListener {
            if (validateInputs()) {
                val finalPay = getFinalPayableAmount()
                if (finalPay <= 0.0) {
                    processOrder("FreshCoins Wallet")
                    return@setOnClickListener
                }

                val selectedId = rgPaymentMethods.checkedRadioButtonId
                when (selectedId) {
                    R.id.rbUPI -> showUpiPaymentDialog()
                    R.id.rbCard -> showCardPaymentDialog()
                    R.id.rbNetBanking -> showNetBankingPaymentDialog()
                    R.id.rbWallet -> showWalletPaymentDialog()
                    R.id.rbPayLater -> showPayLaterPaymentDialog()
                    R.id.rbCOD -> showCodPaymentDialog()
                    else -> showUpiPaymentDialog()
                }
            }
        }

        findViewById<Button>(R.id.btnSelectAddress).setOnClickListener {
            val intent = Intent(this, com.example.freshcart.ui.customer.AddressBookActivity::class.java)
            intent.putExtra("isSelectionMode", true)
            startActivityForResult(intent, 1001)
        }
    }

    private fun processCheckoutCoupon(coupon: com.example.freshcart.models.Coupon, code: String, session: SessionManager) {
        if (!coupon.active) {
            btnApplyPromo.isEnabled = true
            Toast.makeText(this, "Coupon '$code' is currently inactive or disabled", Toast.LENGTH_SHORT).show()
            return
        }

        if (coupon.minOrderValue > 0 && subtotal < coupon.minOrderValue) {
            btnApplyPromo.isEnabled = true
            Toast.makeText(this, "Coupon '$code' requires min order value ₹${coupon.minOrderValue.toInt()}", Toast.LENGTH_SHORT).show()
            return
        }

        val (calculatedDiscount, discountFraction) = coupon.calculateDiscount(subtotal)
        appliedPromoCode = code
        discount = calculatedDiscount
        recomputeTotal()
        session.saveAppliedCoupon(code, discountFraction)
        bindBillingSummary()

        val discountMsg = if ("FLAT".equals(coupon.discountType, ignoreCase = true)) {
            "₹${coupon.discountValue.toInt()} OFF"
        } else {
            "${coupon.discountValue.toInt()}% OFF"
        }
        Toast.makeText(this, "$code applied — $discountMsg!", Toast.LENGTH_SHORT).show()
        etPromoCode.isEnabled = false
        btnApplyPromo.text = "Applied"
        btnApplyPromo.isEnabled = false
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1001 && resultCode == RESULT_OK && data != null) {
            val addressLine = data.getStringExtra("selectedAddressLine")
            val city = data.getStringExtra("selectedAddressCity")
            val zip = data.getStringExtra("selectedAddressZip")

            if (addressLine != null) {
                var fullAddress = addressLine
                if (city != null) fullAddress += ", $city"
                if (zip != null) fullAddress += " - $zip"
                etAddress.setText(fullAddress)
            }
        }
    }

    private fun getFinalPayableAmount(): Double {
        var finalPay = total
        if (isWalletApplied) {
            finalPay = if (availableWalletBalance >= total) 0.0 else total - availableWalletBalance
        }
        return finalPay
    }

    private fun validateInputs(): Boolean {
        val name = etFullName.text.toString().trim()
        val address = etAddress.text.toString().trim()
        val phone = etPhone.text.toString().trim()

        if (name.isEmpty()) { etFullName.error = "Enter your full name"; etFullName.requestFocus(); return false }
        if (address.isEmpty()) { etAddress.error = "Enter delivery address"; etAddress.requestFocus(); return false }
        if (phone.length != 10) { etPhone.error = "Enter valid 10 digit phone"; etPhone.requestFocus(); return false }

        return true
    }

    // INTERACTIVE PAYMENT DIALOGS

    private fun showUpiPaymentDialog() {
        val dialog = Dialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_payment_upi, null)
        dialog.setContentView(dialogView)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val finalAmount = getFinalPayableAmount()
        val txtUpiPayAmount = dialogView.findViewById<TextView>(R.id.txtUpiPayAmount)
        val rbUpiApps = dialogView.findViewById<RadioButton>(R.id.rbUpiApps)
        val rbUpiId = dialogView.findViewById<RadioButton>(R.id.rbUpiId)
        val rbUpiQr = dialogView.findViewById<RadioButton>(R.id.rbUpiQr)

        val layoutUpiApps = dialogView.findViewById<View>(R.id.layoutUpiApps)
        val layoutUpiId = dialogView.findViewById<View>(R.id.layoutUpiId)
        val layoutUpiQr = dialogView.findViewById<View>(R.id.layoutUpiQr)
        val progressUpi = dialogView.findViewById<ProgressBar>(R.id.progressUpi)
        val txtUpiStatus = dialogView.findViewById<TextView>(R.id.txtUpiStatus)

        txtUpiPayAmount.text = "₹${finalAmount.toInt()}"

        rbUpiApps.setOnClickListener {
            layoutUpiApps.visibility = View.VISIBLE
            layoutUpiId.visibility = View.GONE
            layoutUpiQr.visibility = View.GONE
        }
        rbUpiId.setOnClickListener {
            layoutUpiApps.visibility = View.GONE
            layoutUpiId.visibility = View.VISIBLE
            layoutUpiQr.visibility = View.GONE
        }
        rbUpiQr.setOnClickListener {
            layoutUpiApps.visibility = View.GONE
            layoutUpiId.visibility = View.GONE
            layoutUpiQr.visibility = View.VISIBLE

            val qrBitmap = InvoicePdfGenerator.generateQrBitmap(
                "upi://pay?pa=freshcart.pay@icici&pn=FreshCart&am=${finalAmount.toInt()}&cu=INR&tn=Order_Payment",
                300, 300
            )
            dialogView.findViewById<ImageView>(R.id.ivDynamicUpiQr)?.setImageBitmap(qrBitmap)
        }

        fun triggerAppAuth(appName: String) {
            progressUpi.visibility = View.VISIBLE
            layoutUpiApps.visibility = View.GONE
            txtUpiStatus.visibility = View.GONE
            Handler(Looper.getMainLooper()).postDelayed({
                if (dialog.isShowing) {
                    dialog.dismiss()
                    Toast.makeText(this, "UPI Authorized via $appName!", Toast.LENGTH_SHORT).show()
                    processOrder("UPI ($appName)")
                }
            }, 1200)
        }

        dialogView.findViewById<View>(R.id.btnAppGPay)?.setOnClickListener { triggerAppAuth("Google Pay") }
        dialogView.findViewById<View>(R.id.btnAppPhonePe)?.setOnClickListener { triggerAppAuth("PhonePe") }
        dialogView.findViewById<View>(R.id.btnAppPaytm)?.setOnClickListener { triggerAppAuth("Paytm UPI") }
        dialogView.findViewById<View>(R.id.btnAppBhim)?.setOnClickListener { triggerAppAuth("BHIM UPI") }

        val etUpiVpa = dialogView.findViewById<EditText>(R.id.etUpiVpa)
        val btnVerifyUpiVpa = dialogView.findViewById<Button>(R.id.btnVerifyUpiVpa)
        val layoutUpiWaiting = dialogView.findViewById<View>(R.id.layoutUpiWaiting)

        dialogView.findViewById<View>(R.id.chipVpa1)?.setOnClickListener { etUpiVpa.setText("shopper@okhdfcbank") }
        dialogView.findViewById<View>(R.id.chipVpa2)?.setOnClickListener { etUpiVpa.setText("shopper@okaxis") }
        dialogView.findViewById<View>(R.id.chipVpa3)?.setOnClickListener { etUpiVpa.setText("shopper@ybl") }
        dialogView.findViewById<View>(R.id.chipVpa4)?.setOnClickListener { etUpiVpa.setText("shopper@paytm") }

        btnVerifyUpiVpa.setOnClickListener {
            val vpa = etUpiVpa.text.toString().trim()
            if (!vpa.contains("@") || vpa.length < 5) {
                etUpiVpa.error = "Please enter valid UPI ID"
                return@setOnClickListener
            }
            btnVerifyUpiVpa.isEnabled = false
            layoutUpiWaiting.visibility = View.VISIBLE
        }

        dialogView.findViewById<View>(R.id.btnSimulateUpiSuccess)?.setOnClickListener {
            dialog.dismiss()
            val vpa = etUpiVpa.text.toString().trim()
            Toast.makeText(this, "UPI Payment Approved from $vpa!", Toast.LENGTH_SHORT).show()
            processOrder("UPI ($vpa)")
        }

        dialogView.findViewById<View>(R.id.btnSimulateUpiFail)?.setOnClickListener {
            layoutUpiWaiting.visibility = View.GONE
            btnVerifyUpiVpa.isEnabled = true
            txtUpiStatus.text = "UPI Request Rejected by User (Test Mode Simulation)"
            txtUpiStatus.visibility = View.VISIBLE
        }

        dialogView.findViewById<View>(R.id.btnSimulateQrScanPay)?.setOnClickListener {
            dialog.dismiss()
            Toast.makeText(this, "QR Code Scan Verified!", Toast.LENGTH_SHORT).show()
            processOrder("UPI (QR Code)")
        }

        dialogView.findViewById<View>(R.id.btnUpiCancel)?.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun showCardPaymentDialog() {
        val dialog = Dialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_payment_card, null)
        dialog.setContentView(dialogView)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val finalAmount = getFinalPayableAmount()
        dialogView.findViewById<TextView>(R.id.txtCardPayAmount)?.text = "₹${finalAmount.toInt()}"

        val etCardNumber = dialogView.findViewById<EditText>(R.id.etCheckoutCardNumber)
        val etCardExpiry = dialogView.findViewById<EditText>(R.id.etCheckoutCardExpiry)
        val etCardCvv = dialogView.findViewById<EditText>(R.id.etCheckoutCardCvv)
        val etCardHolder = dialogView.findViewById<EditText>(R.id.etCheckoutCardHolder)
        val badgeSaved = dialogView.findViewById<TextView>(R.id.badgeSavedCardStatus)
        val progress = dialogView.findViewById<ProgressBar>(R.id.progressCardPay)
        val btnConfirm = dialogView.findViewById<Button>(R.id.btnConfirmCardPay)
        val btnUseStripe = dialogView.findViewById<Button>(R.id.btnUseStripeGateway)
        val btnCancel = dialogView.findViewById<Button>(R.id.btnCardCancel)

        // Read saved card if available from freshcart_payment_prefs
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: SessionManager(this).firebaseUid
        val prefs = getSharedPreferences("freshcart_payment_prefs", Context.MODE_PRIVATE)
        val jsonStr = prefs.getString("saved_methods_$uid", "[]") ?: "[]"
        var hasSavedCard = false
        var savedCardNum = ""
        var savedCardHolder = ""
        var savedExpiry = ""

        try {
            val arr = org.json.JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                if (obj.optString("type") == "CARD") {
                    hasSavedCard = true
                    savedCardHolder = obj.optString("detail1")
                    savedCardNum = obj.optString("detail2")
                    savedExpiry = obj.optString("detail3")
                    break
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        if (hasSavedCard && savedCardNum.isNotEmpty()) {
            val masked = if (savedCardNum.length >= 4) "•••• •••• •••• " + savedCardNum.takeLast(4) else savedCardNum
            etCardNumber.setText(masked)
            etCardExpiry.setText(savedExpiry.ifEmpty { "12/28" })
            etCardHolder.setText(savedCardHolder.ifEmpty { etFullName.text.toString().trim() })
            badgeSaved.text = "SAVED CARD DETECTED"
            badgeSaved.visibility = View.VISIBLE
            btnConfirm.text = "🔒 Pay ₹${finalAmount.toInt()} via Saved Card"
        } else {
            val defaultName = etFullName.text.toString().trim()
            etCardHolder.setText(defaultName)
            badgeSaved.text = "NEW CARD"
            badgeSaved.visibility = View.VISIBLE
            btnConfirm.text = "🔒 Pay ₹${finalAmount.toInt()} via Card"
        }

        btnConfirm.setOnClickListener {
            val cardNum = etCardNumber.text.toString().trim()
            val cvv = etCardCvv.text.toString().trim()

            if (cardNum.isEmpty() || cardNum.length < 4) {
                etCardNumber.error = "Please enter valid card number"
                return@setOnClickListener
            }
            if (cvv.length < 3) {
                etCardCvv.error = "Enter 3-digit CVV"
                return@setOnClickListener
            }

            progress.visibility = View.VISIBLE
            btnConfirm.isEnabled = false
            btnUseStripe.isEnabled = false

            Handler(Looper.getMainLooper()).postDelayed({
                if (dialog.isShowing) {
                    dialog.dismiss()
                    val last4 = if (cardNum.length >= 4) cardNum.takeLast(4) else "1234"
                    Toast.makeText(this, "Card Payment Verified (ending in $last4)!", Toast.LENGTH_SHORT).show()
                    processOrder("Credit/Debit Card (•••• $last4)")
                }
            }, 1200)
        }

        btnUseStripe.setOnClickListener {
            dialog.dismiss()
            presentStripePaymentSheet()
        }

        btnCancel.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun showNetBankingPaymentDialog() {
        val dialog = Dialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_payment_netbanking, null)
        dialog.setContentView(dialogView)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val finalAmount = getFinalPayableAmount()
        dialogView.findViewById<TextView>(R.id.txtNetBankingPayAmount)?.text = "₹${finalAmount.toInt()}"

        var selectedBank = "HDFC Bank"
        val btnBankHdfc = dialogView.findViewById<TextView>(R.id.btnBankHdfc)
        val btnBankSbi = dialogView.findViewById<TextView>(R.id.btnBankSbi)
        val btnBankIcici = dialogView.findViewById<TextView>(R.id.btnBankIcici)
        val btnBankAxis = dialogView.findViewById<TextView>(R.id.btnBankAxis)
        val btnBankKotak = dialogView.findViewById<TextView>(R.id.btnBankKotak)
        val btnBankPnb = dialogView.findViewById<TextView>(R.id.btnBankPnb)
        val bankButtons = listOf(btnBankHdfc, btnBankSbi, btnBankIcici, btnBankAxis, btnBankKotak, btnBankPnb)

        fun selectBank(btn: TextView, name: String) {
            selectedBank = name
            bankButtons.forEach {
                it.setBackgroundResource(R.drawable.bg_tip_chip_unselected)
                it.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.text_primary))
            }
            btn.setBackgroundResource(R.drawable.bg_tip_chip_selected)
            btn.setTextColor(Color.parseColor("#16A34A"))
            dialogView.findViewById<Button>(R.id.btnProceedToBankGateway)?.text = "Pay via $selectedBank"
        }

        btnBankHdfc.setOnClickListener { selectBank(btnBankHdfc, "HDFC Bank") }
        btnBankSbi.setOnClickListener { selectBank(btnBankSbi, "State Bank of India") }
        btnBankIcici.setOnClickListener { selectBank(btnBankIcici, "ICICI Bank") }
        btnBankAxis.setOnClickListener { selectBank(btnBankAxis, "Axis Bank") }
        btnBankKotak.setOnClickListener { selectBank(btnBankKotak, "Kotak Mahindra") }
        btnBankPnb.setOnClickListener { selectBank(btnBankPnb, "Punjab National Bank") }

        val spinnerAllBanks = dialogView.findViewById<Spinner>(R.id.spinnerAllBanks)
        val allBanks = arrayOf("Other Bank...", "Bank of Baroda", "Canara Bank", "Union Bank of India", "IndusInd Bank", "IDFC FIRST Bank", "Yes Bank", "Federal Bank")
        val spinnerAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, allBanks)
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerAllBanks.adapter = spinnerAdapter
        spinnerAllBanks.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position > 0) {
                    selectedBank = allBanks[position]
                    bankButtons.forEach {
                        it.setBackgroundResource(R.drawable.bg_tip_chip_unselected)
                        it.setTextColor(androidx.core.content.ContextCompat.getColor(this@KotlinCheckoutActivity, R.color.text_primary))
                    }
                    dialogView.findViewById<Button>(R.id.btnProceedToBankGateway)?.text = "Pay via $selectedBank"
                }
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val layoutBankSelection = dialogView.findViewById<View>(R.id.layoutBankSelection)
        val layoutBankGateway = dialogView.findViewById<View>(R.id.layoutBankGateway)
        val txtBankGatewayTitle = dialogView.findViewById<TextView>(R.id.txtBankGatewayTitle)
        val txtNetBankingStatus = dialogView.findViewById<TextView>(R.id.txtNetBankingStatus)

        dialogView.findViewById<Button>(R.id.btnProceedToBankGateway)?.setOnClickListener {
            layoutBankSelection.visibility = View.GONE
            layoutBankGateway.visibility = View.VISIBLE
            txtBankGatewayTitle.text = "$selectedBank NetBanking Gateway (Simulation)"
        }

        dialogView.findViewById<View>(R.id.btnApproveBankAuth)?.setOnClickListener {
            dialog.dismiss()
            Toast.makeText(this, "Net Banking Payment Authenticated via $selectedBank!", Toast.LENGTH_SHORT).show()
            processOrder("Net Banking ($selectedBank)")
        }

        dialogView.findViewById<View>(R.id.btnDeclineBankAuth)?.setOnClickListener {
            txtNetBankingStatus.text = "Bank Gateway Authentication Cancelled / Timed Out"
            txtNetBankingStatus.visibility = View.VISIBLE
            layoutBankGateway.visibility = View.GONE
            layoutBankSelection.visibility = View.VISIBLE
        }

        dialogView.findViewById<View>(R.id.btnNetBankingCancel)?.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun showWalletPaymentDialog() {
        val dialog = Dialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_payment_wallet, null)
        dialog.setContentView(dialogView)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val finalAmount = getFinalPayableAmount()
        dialogView.findViewById<TextView>(R.id.txtWalletPayAmount)?.text = "₹${finalAmount.toInt()}"

        var selectedWallet = "Paytm Wallet"
        val btnWalletPaytm = dialogView.findViewById<View>(R.id.btnWalletPaytm)
        val btnWalletAmazon = dialogView.findViewById<View>(R.id.btnWalletAmazon)
        val btnWalletPhonePe = dialogView.findViewById<View>(R.id.btnWalletPhonePe)
        val btnWalletMobikwik = dialogView.findViewById<View>(R.id.btnWalletMobikwik)
        val walletViews = listOf(btnWalletPaytm, btnWalletAmazon, btnWalletPhonePe, btnWalletMobikwik)
        val btnConfirm = dialogView.findViewById<Button>(R.id.btnConfirmWalletPay)

        fun selectWallet(view: View, name: String) {
            selectedWallet = name
            walletViews.forEach { it.setBackgroundResource(R.drawable.bg_tip_chip_unselected) }
            view.setBackgroundResource(R.drawable.bg_tip_chip_selected)
            btnConfirm.text = "Pay via $selectedWallet"
        }

        btnWalletPaytm.setOnClickListener { selectWallet(btnWalletPaytm, "Paytm Wallet") }
        btnWalletAmazon.setOnClickListener { selectWallet(btnWalletAmazon, "Amazon Pay") }
        btnWalletPhonePe.setOnClickListener { selectWallet(btnWalletPhonePe, "PhonePe Wallet") }
        btnWalletMobikwik.setOnClickListener { selectWallet(btnWalletMobikwik, "MobiKwik") }

        btnConfirm.setOnClickListener {
            val progressWallet = dialogView.findViewById<ProgressBar>(R.id.progressWallet)
            progressWallet.visibility = View.VISIBLE
            btnConfirm.isEnabled = false
            Handler(Looper.getMainLooper()).postDelayed({
                if (dialog.isShowing) {
                    dialog.dismiss()
                    Toast.makeText(this, "Wallet Payment Deducted from $selectedWallet!", Toast.LENGTH_SHORT).show()
                    processOrder("Wallet ($selectedWallet)")
                }
            }, 1000)
        }

        dialogView.findViewById<View>(R.id.btnWalletCancel)?.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun showPayLaterPaymentDialog() {
        val dialog = Dialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_payment_paylater, null)
        dialog.setContentView(dialogView)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val finalAmount = getFinalPayableAmount()
        dialogView.findViewById<TextView>(R.id.txtPayLaterPayAmount)?.text = "₹${finalAmount.toInt()}"

        var selectedProvider = "Simpl"
        val btnSimpl = dialogView.findViewById<View>(R.id.btnPayLaterSimpl)
        val btnLazy = dialogView.findViewById<View>(R.id.btnPayLaterLazyPay)
        val btnConfirm = dialogView.findViewById<Button>(R.id.btnConfirmPayLater)

        btnSimpl.setOnClickListener {
            selectedProvider = "Simpl"
            btnSimpl.setBackgroundResource(R.drawable.bg_tip_chip_selected)
            btnLazy.setBackgroundResource(R.drawable.bg_tip_chip_unselected)
            btnConfirm.text = "Confirm 1-Tap Pay via Simpl"
        }

        btnLazy.setOnClickListener {
            selectedProvider = "LazyPay"
            btnLazy.setBackgroundResource(R.drawable.bg_tip_chip_selected)
            btnSimpl.setBackgroundResource(R.drawable.bg_tip_chip_unselected)
            btnConfirm.text = "Confirm 1-Tap Pay via LazyPay"
        }

        btnConfirm.setOnClickListener {
            val progressPayLater = dialogView.findViewById<ProgressBar>(R.id.progressPayLater)
            progressPayLater.visibility = View.VISIBLE
            btnConfirm.isEnabled = false
            Handler(Looper.getMainLooper()).postDelayed({
                if (dialog.isShowing) {
                    dialog.dismiss()
                    Toast.makeText(this, "Approved on $selectedProvider! Pay next billing cycle.", Toast.LENGTH_SHORT).show()
                    processOrder("Pay Later ($selectedProvider)")
                }
            }, 1000)
        }

        dialogView.findViewById<View>(R.id.btnPayLaterCancel)?.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun showCodPaymentDialog() {
        val dialog = Dialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_payment_cod, null)
        dialog.setContentView(dialogView)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val finalAmount = getFinalPayableAmount()
        dialogView.findViewById<TextView>(R.id.txtCodPayAmount)?.text = "₹${finalAmount.toInt()}"

        val txtCaptcha = dialogView.findViewById<TextView>(R.id.txtCodCaptchaCode)
        val etCaptchaInput = dialogView.findViewById<EditText>(R.id.etCodCaptchaInput)
        val txtCodStatus = dialogView.findViewById<TextView>(R.id.txtCodStatus)

        fun generateRandomCaptcha() {
            val c = (1000..9999).random().toString()
            txtCaptcha.text = c
            etCaptchaInput.setText(c)
        }
        generateRandomCaptcha()

        dialogView.findViewById<View>(R.id.btnRefreshCaptcha)?.setOnClickListener {
            generateRandomCaptcha()
        }

        val chipExact = dialogView.findViewById<TextView>(R.id.chipCodExact)
        val chip500 = dialogView.findViewById<TextView>(R.id.chipCodChange500)
        val chip2000 = dialogView.findViewById<TextView>(R.id.chipCodChange2000)
        val changeChips = listOf(chipExact, chip500, chip2000)

        fun selectChangeNote(selected: TextView) {
            changeChips.forEach {
                it.setBackgroundResource(R.drawable.bg_tip_chip_unselected)
                it.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.text_primary))
            }
            selected.setBackgroundResource(R.drawable.bg_tip_chip_selected)
            selected.setTextColor(Color.parseColor("#16A34A"))
        }

        chipExact?.setOnClickListener { selectChangeNote(chipExact) }
        chip500?.setOnClickListener { selectChangeNote(chip500) }
        chip2000?.setOnClickListener { selectChangeNote(chip2000) }

        dialogView.findViewById<Button>(R.id.btnConfirmCodOrder)?.setOnClickListener {
            val input = etCaptchaInput.text.toString().trim()
            val expected = txtCaptcha.text.toString().trim()
            if (input != expected) {
                txtCodStatus.text = "Incorrect verification code. Please check and re-enter."
                txtCodStatus.visibility = View.VISIBLE
                return@setOnClickListener
            }
            dialog.dismiss()
            Toast.makeText(this, "COD Order Confirmed! Keep ₹${finalAmount.toInt()} ready upon arrival.", Toast.LENGTH_LONG).show()
            processOrder("Cash on Delivery (COD)")
        }

        dialogView.findViewById<View>(R.id.btnCodCancel)?.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun presentStripePaymentSheet() {
        val finalAmount = getFinalPayableAmount()

        if (finalAmount <= 0.0) {
            processOrder("FreshCoins Wallet")
            return
        }

        btnPayNow.isEnabled = false
        btnPayNow.text = "Connecting to Stripe..."

        val amountInPaise = (finalAmount * 100).toInt().coerceAtLeast(50)
        val desc = "FreshCart Order - ${etFullName.text.toString().trim()}"

        StripePaymentManager.createPaymentIntent(
            amountInPaise = amountInPaise,
            description = desc,
            onSuccess = { clientSecret, paymentIntentId ->
                pendingPaymentIntentId = paymentIntentId
                runOnUiThread {
                    btnPayNow.text = "Complete Payment"
                    paymentSheet.presentWithPaymentIntent(
                        paymentIntentClientSecret = clientSecret,
                        configuration = StripePaymentManager.buildPaymentSheetConfig(
                            name = etFullName.text.toString().trim(),
                            phone = etPhone.text.toString().trim()
                        )
                    )
                }
            },
            onFailure = { error ->
                runOnUiThread {
                    btnPayNow.isEnabled = true
                    btnPayNow.text = "Pay Now"
                    Toast.makeText(this, "Stripe Network Notice: $error. Falling back to test card simulation.", Toast.LENGTH_SHORT).show()
                    processOrder("Credit / Debit Card (Stripe Test)")
                }
            }
        )
    }

    private fun onPaymentSheetResult(paymentSheetResult: PaymentSheetResult) {
        when(paymentSheetResult) {
            is PaymentSheetResult.Canceled -> {
                Toast.makeText(this, "Payment Canceled", Toast.LENGTH_SHORT).show()
                btnPayNow.isEnabled = true
                btnPayNow.text = "Pay Now"
            }
            is PaymentSheetResult.Failed -> {
                Toast.makeText(this, "Payment Failed: ${paymentSheetResult.error.message}", Toast.LENGTH_LONG).show()
                btnPayNow.isEnabled = true
                btnPayNow.text = "Pay Now"
            }
            is PaymentSheetResult.Completed -> {
                Toast.makeText(this, "Payment Successful!", Toast.LENGTH_SHORT).show()
                processOrder("Credit / Debit Card (Stripe)")
            }
        }
    }

    // ORDER CREATION & FIRESTORE ATOMIC COMMIT

    private fun processOrder(paymentMethodStr: String) {
        btnPayNow.isEnabled = false
        btnPayNow.text = "Placing Order..."

        var uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrEmpty()) uid = SessionManager(this).firebaseUid
        if (uid.isNullOrEmpty()) uid = "GUEST_${System.currentTimeMillis()}"

        val name = etFullName.text.toString().trim()
        val addressText = etAddress.text.toString().trim()
        var geoPoint = GeoPoint(13.3409, 74.7421)
        try {
            val geocoder = android.location.Geocoder(this, java.util.Locale.getDefault())
            val addressMatches = geocoder.getFromLocationName("$addressText, Karnataka", 1)
            if (!addressMatches.isNullOrEmpty()) {
                val match = addressMatches[0]
                geoPoint = GeoPoint(match.latitude, match.longitude)
            }
        } catch (e: Exception) {
            // Keep default coordinates
        }

        val deliveryAddress = DeliveryAddress(null, "Delivery", addressText, "Udupi", "Karnataka", "", geoPoint, true)

        var coinsSpent = 0
        var finalPaymentMethod = paymentMethodStr
        if (isWalletApplied) {
            coinsSpent = Math.min(availableWalletBalance, total.toInt())
            if (availableWalletBalance >= total) {
                finalPaymentMethod = "FreshCoins Wallet"
            } else {
                finalPaymentMethod += " + FreshCoins (₹$coinsSpent)"
            }
            var newBalance = availableWalletBalance - coinsSpent
            if (newBalance < 0) newBalance = 0
            com.example.freshcart.firebase.UserRepository.updateWalletBalance(uid, newBalance, null, null)
        }

        val paymentStatus = if (finalPaymentMethod.contains("Cash") && !finalPaymentMethod.contains("Wallet")) "COD" else "PAID"

        var finalTotal = total
        if (isWalletApplied) {
            finalTotal = if (availableWalletBalance >= total) 0.0 else total - availableWalletBalance
        }

        val handleOrderPlacement: (List<FirebaseCartManager.FirebaseCartItem>) -> Unit = { firebaseCartItems ->
            if (firebaseCartItems.isEmpty()) {
                btnPayNow.isEnabled = true
                btnPayNow.text = "Pay Now"
                androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("No Available Items")
                    .setMessage("There are no available items in stock to complete this order.")
                    .setPositiveButton("OK") { _, _ -> finish() }
                    .show()
            } else {
                val orderItemStrings = firebaseCartItems.map {
                    "${it.productId}:${it.quantity}:${it.productName}:${it.unitPrice}"
                }

                val deliveryOtp = "${(1000..9999).random()}"
                val cashback = (total * 0.02).toInt()

                val legacyCartItems = firebaseCartItems.map { fci ->
                    val p = com.example.freshcart.models.Product().apply {
                        productId = fci.productId
                        setProductName(fci.productName)
                        setUnitPrice(fci.unitPrice)
                        setUnit(fci.unit)
                        setCustomImageUrl(fci.customImageUrl)
                        vendorId = if (isDirectBuy && directVendorId.isNotEmpty()) directVendorId else ""
                    }
                    com.example.freshcart.models.CartItem(p, fci.quantity, false)
                }

                val db = FirebaseFirestore.getInstance()
                db.collection("deliveryPartners")
                    .whereEqualTo("isOnline", true)
                    .limit(1)
                    .get()
                    .addOnSuccessListener { driverSnap ->
                        var driverId = ""
                        var driverName = "Unassigned"
                        if (!driverSnap.isEmpty) {
                            val doc = driverSnap.documents[0]
                            driverId = doc.id
                            driverName = doc.getString("name") ?: "Delivery Partner"
                        }

                        val instructionsCombined = selectedInstructions.joinToString(", ")
                        var orderVendorId = if (isDirectBuy && directVendorId.isNotEmpty()) directVendorId else "vendor_main"
                        for (ci in legacyCartItems) {
                            val vid = ci.product?.vendorId
                            if (!vid.isNullOrEmpty()) {
                                orderVendorId = vid
                                break
                            }
                        }

                        val order = Order(
                            "", uid, name, orderItemStrings, finalTotal, paymentStatus, "confirmed", deliveryAddress
                        ).apply {
                            this.deliveryPartnerId = driverId
                            this.deliveryDriverId = driverId
                            this.deliveryPartnerName = driverName
                            this.deliveryOtp = deliveryOtp
                            this.timestampPlaced = System.currentTimeMillis()
                            this.timestampAccepted = System.currentTimeMillis()
                            this.deliveryInstructions = instructionsCombined
                            this.vendorId = orderVendorId
                            this.paymentMethod = finalPaymentMethod
                            this.coinsUsed = coinsSpent
                            this.cashbackEarned = cashback
                        }

                        KotlinOrderRepository.placeOrderAtomic(order, legacyCartItems,
                            { orderId ->
                                savePaymentRecord(uid, orderId, finalTotal, finalPaymentMethod, paymentStatus)

                                val shortId = if (orderId.length > 8) orderId.takeLast(8).uppercase() else orderId.uppercase()

                                if (coinsSpent > 0) {
                                    val debitTx = hashMapOf(
                                        "userId" to uid,
                                        "orderId" to orderId,
                                        "amount" to coinsSpent,
                                        "type" to "DEBIT",
                                        "description" to "Paid for Order #$shortId",
                                        "timestamp" to System.currentTimeMillis()
                                    )
                                    db.collection("walletTransactions").add(debitTx)
                                }

                                if (cashback > 0) {
                                    com.example.freshcart.firebase.UserRepository.getUserDocument(uid, { user ->
                                        if (user != null) {
                                            val updatedBalance = user.walletBalance + cashback
                                            com.example.freshcart.firebase.UserRepository.updateWalletBalance(uid, updatedBalance, null, null)
                                            Toast.makeText(this, "₹$cashback FreshCoins Cashback added!", Toast.LENGTH_SHORT).show()

                                            val creditTx = hashMapOf(
                                                "userId" to uid,
                                                "orderId" to orderId,
                                                "amount" to cashback,
                                                "type" to "CREDIT",
                                                "description" to "Cashback on Order #$shortId",
                                                "timestamp" to System.currentTimeMillis()
                                            )
                                            db.collection("walletTransactions").add(creditTx)
                                        }
                                    }, null)
                                }

                                if (isDirectBuy) {
                                    if (directProductId.isNotEmpty()) {
                                        FirebaseCartManager.removeFromCart(directProductId, context = this)
                                    }
                                } else {
                                    FirebaseCartManager.clearCart(context = this)
                                }
                                SessionManager(this).clearAppliedCoupon()

                                val totalFormatted = String.format(Locale.getDefault(), "%.2f", finalTotal)

                                com.example.freshcart.utils.FreshCartNotificationManager.recordNotification(
                                    userId = uid,
                                    title = "Order Confirmed",
                                    message = "Your order #$shortId of ₹$totalFormatted has been placed and confirmed! We are packing your fresh groceries.",
                                    type = "order",
                                    orderId = orderId,
                                    context = this,
                                    showPush = true
                                )

                                val customerEmail = FirebaseAuth.getInstance().currentUser?.email
                                    ?: SessionManager(this).userEmail ?: ""
                                if (customerEmail.isNotEmpty()) {
                                    val invoiceItems = firebaseCartItems.map {
                                        com.example.freshcart.services.EmailNotificationService.EmailInvoiceItem(
                                            name = it.productName,
                                            quantity = it.quantity,
                                            unitPrice = it.unitPrice,
                                            unit = it.unit,
                                            imageUrl = it.customImageUrl
                                        )
                                    }
                                    com.example.freshcart.services.EmailNotificationService.sendRichOrderInvoiceEmail(
                                        toEmail = customerEmail,
                                        customerName = name,
                                        orderId = orderId,
                                        items = invoiceItems,
                                        subtotal = subtotal,
                                        deliveryFee = delivery,
                                        discount = discount,
                                        grandTotal = finalTotal,
                                        paymentMethod = finalPaymentMethod,
                                        paymentStatus = paymentStatus,
                                        deliveryAddress = addressText,
                                        deliverySlot = selectedDeliverySlot,
                                        deliveryOtp = deliveryOtp
                                    )
                                }

                                showInvoiceDialog(orderId, name, addressText, finalPaymentMethod, paymentStatus, deliveryOtp, firebaseCartItems)
                            },
                            { err ->
                                btnPayNow.isEnabled = true
                                btnPayNow.text = "Pay Now"
                                androidx.appcompat.app.AlertDialog.Builder(this)
                                    .setTitle("Order Notice")
                                    .setMessage(err)
                                    .setPositiveButton("OK", null)
                                    .show()
                            }
                        )
                    }
                    .addOnFailureListener {
                        val order = Order(
                            "", uid, name, orderItemStrings, finalTotal, paymentStatus, "confirmed", deliveryAddress
                        ).apply {
                            this.deliveryPartnerId = ""
                            this.deliveryDriverId = ""
                            this.deliveryPartnerName = "Unassigned"
                            this.deliveryOtp = deliveryOtp
                            this.timestampPlaced = System.currentTimeMillis()
                            this.timestampAccepted = System.currentTimeMillis()
                            this.paymentMethod = finalPaymentMethod
                            this.coinsUsed = coinsSpent
                            this.cashbackEarned = cashback
                        }

                        KotlinOrderRepository.placeOrderAtomic(order, legacyCartItems,
                            { orderId ->
                                savePaymentRecord(uid, orderId, finalTotal, finalPaymentMethod, paymentStatus)
                                val shortId = if (orderId.length > 8) orderId.takeLast(8).uppercase() else orderId.uppercase()

                                if (coinsSpent > 0) {
                                    val debitTx = hashMapOf(
                                        "userId" to uid,
                                        "orderId" to orderId,
                                        "amount" to coinsSpent,
                                        "type" to "DEBIT",
                                        "description" to "Paid for Order #$shortId",
                                        "timestamp" to System.currentTimeMillis()
                                    )
                                    db.collection("walletTransactions").add(debitTx)
                                }
                                if (cashback > 0) {
                                    val creditTx = hashMapOf(
                                        "userId" to uid,
                                        "orderId" to orderId,
                                        "amount" to cashback,
                                        "type" to "CREDIT",
                                        "description" to "Cashback on Order #$shortId",
                                        "timestamp" to System.currentTimeMillis()
                                    )
                                    db.collection("walletTransactions").add(creditTx)
                                }
                                if (isDirectBuy) {
                                    if (directProductId.isNotEmpty()) {
                                        FirebaseCartManager.removeFromCart(directProductId, context = this)
                                    }
                                } else {
                                    FirebaseCartManager.clearCart(context = this)
                                }
                                SessionManager(this).clearAppliedCoupon()

                                val totalFormatted = String.format(Locale.getDefault(), "%.2f", finalTotal)

                                com.example.freshcart.utils.FreshCartNotificationManager.recordNotification(
                                    userId = uid,
                                    title = "Order Confirmed",
                                    message = "Your order #$shortId of ₹$totalFormatted has been placed and confirmed! We are packing your fresh groceries.",
                                    type = "order",
                                    orderId = orderId,
                                    context = this,
                                    showPush = true
                                )

                                val customerEmail = FirebaseAuth.getInstance().currentUser?.email
                                    ?: SessionManager(this).userEmail ?: ""
                                if (customerEmail.isNotEmpty()) {
                                    val invoiceItems = firebaseCartItems.map {
                                        com.example.freshcart.services.EmailNotificationService.EmailInvoiceItem(
                                            name = it.productName,
                                            quantity = it.quantity,
                                            unitPrice = it.unitPrice,
                                            unit = it.unit,
                                            imageUrl = it.customImageUrl
                                        )
                                    }
                                    com.example.freshcart.services.EmailNotificationService.sendRichOrderInvoiceEmail(
                                        toEmail = customerEmail,
                                        customerName = name,
                                        orderId = orderId,
                                        items = invoiceItems,
                                        subtotal = subtotal,
                                        deliveryFee = delivery,
                                        discount = discount,
                                        grandTotal = finalTotal,
                                        paymentMethod = finalPaymentMethod,
                                        paymentStatus = paymentStatus,
                                        deliveryAddress = addressText,
                                        deliverySlot = selectedDeliverySlot,
                                        deliveryOtp = deliveryOtp
                                    )
                                }

                                showInvoiceDialog(orderId, name, addressText, finalPaymentMethod, paymentStatus, deliveryOtp, firebaseCartItems)
                            },
                            { err ->
                                btnPayNow.isEnabled = true
                                btnPayNow.text = "Pay Now"
                                Toast.makeText(this, "Order placement error: $err", Toast.LENGTH_LONG).show()
                            }
                        )
                    }
            }
        }

        if (isDirectBuy) {
            val directItem = FirebaseCartManager.FirebaseCartItem(
                productId = directProductId,
                productName = directProductName,
                unitPrice = directUnitPrice,
                unit = directUnit,
                customImageUrl = directImageUrl,
                quantity = directQuantity,
                stockQuantity = 100,
                isActive = true
            )
            handleOrderPlacement(listOf(directItem))
        } else {
            FirebaseCartManager.cleanseOutOfStockItems(context = this) { movedItems ->
                if (movedItems.isNotEmpty()) {
                    Toast.makeText(this, "${movedItems.joinToString(", ")} moved to Saved for Later (Out of Stock)", Toast.LENGTH_LONG).show()
                }
                FirebaseCartManager.getCartItemsOnce(savedOnly = false, context = this) { firebaseCartItems ->
                    val inStockItems = firebaseCartItems.filter { it.inStock && it.stockQuantity > 0 }
                    handleOrderPlacement(inStockItems)
                }
            }
        }
    }

    private fun savePaymentRecord(uid: String, orderId: String, amount: Double, method: String, status: String) {
        val db = FirebaseFirestore.getInstance()
        val paymentData = hashMapOf(
            "userId" to uid,
            "orderId" to orderId,
            "amount" to amount,
            "currency" to "INR",
            "method" to method,
            "status" to status,
            "stripePaymentIntentId" to pendingPaymentIntentId,
            "timestamp" to System.currentTimeMillis()
        )
        db.collection("payments").add(paymentData)
    }

    // OVERHAULED FUNCTIONAL TAX INVOICE DIALOG

    private fun showInvoiceDialog(
        orderId: String,
        name: String,
        addressText: String,
        paymentMethodStr: String,
        paymentStatus: String,
        deliveryOtp: String,
        cartItems: List<FirebaseCartManager.FirebaseCartItem>
    ) {
        val dialog = Dialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_invoice, null)
        dialog.setContentView(dialogView)

        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val txtInvoiceId = dialogView.findViewById<TextView>(R.id.txtInvoiceId)
        val txtInvoiceDate = dialogView.findViewById<TextView>(R.id.txtInvoiceDate)
        val txtInvoiceDeliverySlot = dialogView.findViewById<TextView>(R.id.txtInvoiceDeliverySlot)
        val txtInvoiceUser = dialogView.findViewById<TextView>(R.id.txtInvoiceUser)
        val txtInvoiceAddress = dialogView.findViewById<TextView>(R.id.txtInvoiceAddress)
        val txtInvoiceOtpCode = dialogView.findViewById<TextView>(R.id.txtInvoiceOtpCode)
        val txtInvoiceSubtotal = dialogView.findViewById<TextView>(R.id.txtInvoiceSubtotal)
        val txtInvoiceDelivery = dialogView.findViewById<TextView>(R.id.txtInvoiceDelivery)
        val txtInvoiceDiscount = dialogView.findViewById<TextView>(R.id.txtInvoiceDiscount)
        val layoutInvoiceDiscount = dialogView.findViewById<View>(R.id.layoutInvoiceDiscount)
        val layoutInvoiceTip = dialogView.findViewById<View>(R.id.layoutInvoiceTip)
        val txtInvoiceTip = dialogView.findViewById<TextView>(R.id.txtInvoiceTip)
        val txtInvoiceGstInfo = dialogView.findViewById<TextView>(R.id.txtInvoiceGstInfo)
        val txtInvoiceTotal = dialogView.findViewById<TextView>(R.id.txtInvoiceTotal)
        val txtInvoicePaymentMethod = dialogView.findViewById<TextView>(R.id.txtInvoicePaymentMethod)
        val layoutInvoiceItems = dialogView.findViewById<LinearLayout>(R.id.layoutInvoiceItems)
        val ivInvoiceQr = dialogView.findViewById<ImageView>(R.id.ivInvoiceQr)

        txtInvoiceId.text = "Order ID: #$orderId"
        txtInvoiceDate.text = "Date: ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())}"
        txtInvoiceDeliverySlot.text = selectedDeliverySlot
        txtInvoiceUser.text = name
        txtInvoiceAddress.text = addressText
        txtInvoiceOtpCode.text = deliveryOtp

        // Copy Order ID
        dialogView.findViewById<View>(R.id.btnCopyOrderId)?.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Order ID", orderId))
            Toast.makeText(this, "Order ID copied to clipboard!", Toast.LENGTH_SHORT).show()
        }

        // Copy OTP
        dialogView.findViewById<View>(R.id.btnCopyInvoiceOtp)?.setOnClickListener {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Delivery OTP", deliveryOtp))
            Toast.makeText(this, "Delivery OTP $deliveryOtp copied!", Toast.LENGTH_SHORT).show()
        }

        val invoiceItems = cartItems.map {
            InvoicePdfGenerator.InvoiceItem(
                name = it.productName,
                quantity = it.quantity,
                unitPrice = it.unitPrice,
                total = it.unitPrice * it.quantity
            )
        }

        val invoiceData = InvoicePdfGenerator.InvoiceData(
            orderId = orderId,
            customerName = name,
            customerPhone = etPhone.text.toString().trim(),
            deliveryAddress = addressText,
            deliverySlot = selectedDeliverySlot,
            paymentMethod = paymentMethodStr,
            paymentStatus = paymentStatus,
            deliveryOtp = deliveryOtp,
            subtotal = subtotal,
            deliveryFee = delivery,
            discount = discount,
            tip = tip,
            total = total,
            items = invoiceItems
        )

        layoutInvoiceItems.removeAllViews()
        for (item in cartItems) {
            val rowView = LayoutInflater.from(this).inflate(R.layout.item_invoice_product_row, layoutInvoiceItems, false)
            rowView.findViewById<TextView>(R.id.txtInvoiceItemName).text = item.productName
            rowView.findViewById<TextView>(R.id.txtInvoiceItemQty).text = "x ${item.quantity}"
            rowView.findViewById<TextView>(R.id.txtInvoiceItemPrice).text = "₹${(item.unitPrice * item.quantity).toInt()}"
            layoutInvoiceItems.addView(rowView)
        }

        txtInvoiceSubtotal.text = "₹${subtotal.toInt()}"
        txtInvoiceDelivery.text = if (delivery == 0.0) "FREE" else "₹${delivery.toInt()}"
        if (discount > 0) {
            layoutInvoiceDiscount.visibility = View.VISIBLE
            txtInvoiceDiscount.text = "-₹${discount.toInt()}"
        } else {
            layoutInvoiceDiscount.visibility = View.GONE
        }
        if (tip > 0) {
            layoutInvoiceTip.visibility = View.VISIBLE
            txtInvoiceTip.text = "+₹${tip.toInt()}"
        } else {
            layoutInvoiceTip.visibility = View.GONE
        }

        val cgst = (total * 0.025)
        val sgst = (total * 0.025)
        txtInvoiceGstInfo.text = "*Includes ₹${String.format(Locale.getDefault(), "%.2f", cgst)} CGST (2.5%) + ₹${String.format(Locale.getDefault(), "%.2f", sgst)} SGST (2.5%)"

        txtInvoiceTotal.text = "₹${total.toInt()}"
        txtInvoicePaymentMethod.text = if (paymentStatus == "COD") "Cash on Delivery (Pay on Arrival)" else "Paid via $paymentMethodStr"
        if (paymentStatus == "COD") {
            txtInvoicePaymentMethod.setTextColor(Color.parseColor("#D97706"))
        } else {
            txtInvoicePaymentMethod.setTextColor(Color.parseColor("#16A34A"))
        }

        val qrBitmap = InvoicePdfGenerator.generateQrBitmap("freshcart://verify?order=$orderId&amt=${total.toInt()}", 200, 200)
        if (qrBitmap != null) {
            ivInvoiceQr.setImageBitmap(qrBitmap)
        }

        val pdfFile = InvoicePdfGenerator.createInvoicePdf(this, invoiceData)

        dialogView.findViewById<Button>(R.id.btnDownloadInvoice)?.setOnClickListener {
            if (pdfFile != null && pdfFile.exists()) {
                Toast.makeText(this, "Invoice PDF ready! Opening viewer...", Toast.LENGTH_SHORT).show()
                InvoicePdfGenerator.openPdfViewer(this, pdfFile)
            } else {
                Toast.makeText(this, "Generating invoice PDF...", Toast.LENGTH_SHORT).show()
                val newPdf = InvoicePdfGenerator.createInvoicePdf(this, invoiceData)
                if (newPdf != null) InvoicePdfGenerator.openPdfViewer(this, newPdf)
            }
        }

        dialogView.findViewById<Button>(R.id.btnPrintInvoice)?.setOnClickListener {
            if (pdfFile != null && pdfFile.exists()) {
                InvoicePdfGenerator.printInvoicePdf(this, pdfFile, "FreshCart_Invoice_$orderId")
            } else {
                val newPdf = InvoicePdfGenerator.createInvoicePdf(this, invoiceData)
                if (newPdf != null) InvoicePdfGenerator.printInvoicePdf(this, newPdf, "FreshCart_Invoice_$orderId")
            }
        }

        dialogView.findViewById<Button>(R.id.btnEmailInvoice)?.setOnClickListener {
            val customerEmail = FirebaseAuth.getInstance().currentUser?.email
                ?: SessionManager(this).userEmail ?: ""

            val inputLayout = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(50, 20, 50, 10)
            }
            val emailInput = EditText(this).apply {
                hint = "Enter email address"
                setText(customerEmail)
                inputType = android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            }
            inputLayout.addView(emailInput)

            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Email Tax Invoice")
                .setMessage("Send official PDF & HTML invoice to your email:")
                .setView(inputLayout)
                .setPositiveButton("Send Invoice") { _, _ ->
                    val targetEmail = emailInput.text.toString().trim()
                    if (targetEmail.isNotEmpty() && targetEmail.contains("@")) {
                        val emailItems = cartItems.map {
                            com.example.freshcart.services.EmailNotificationService.EmailInvoiceItem(
                                name = it.productName,
                                quantity = it.quantity,
                                unitPrice = it.unitPrice,
                                unit = it.unit,
                                imageUrl = it.customImageUrl
                            )
                        }
                        com.example.freshcart.services.EmailNotificationService.sendRichOrderInvoiceEmail(
                            toEmail = targetEmail,
                            customerName = name,
                            orderId = orderId,
                            items = emailItems,
                            subtotal = subtotal,
                            deliveryFee = delivery,
                            discount = discount,
                            grandTotal = total,
                            paymentMethod = paymentMethodStr,
                            paymentStatus = paymentStatus,
                            deliveryAddress = addressText,
                            deliverySlot = selectedDeliverySlot,
                            deliveryOtp = deliveryOtp
                        )
                        Toast.makeText(this, "Invoice dispatched to $targetEmail!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Please enter a valid email address", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNeutralButton("Open in Gmail / App") { _, _ ->
                    val targetEmail = emailInput.text.toString().trim()
                    InvoicePdfGenerator.sendReceiptViaEmail(this, invoiceData, pdfFile, if (targetEmail.isNotEmpty()) targetEmail else null)
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        dialogView.findViewById<Button>(R.id.btnShareInvoice)?.setOnClickListener {
            InvoicePdfGenerator.shareReceipt(this, invoiceData, pdfFile)
        }

        dialogView.findViewById<View>(R.id.btnInvoiceSupport)?.setOnClickListener {
            val intent = Intent(this, KotlinHelpSupportActivity::class.java).apply {
                putExtra("orderId", orderId)
                putExtra("issueType", "Refund Request")
                putExtra("description", "Inquiry regarding Order #$orderId (Total ₹${total.toInt()})")
            }
            startActivity(intent)
        }

        dialogView.findViewById<Button>(R.id.btnTrackLiveOrder)?.setOnClickListener {
            dialog.dismiss()
            val intent = Intent(this, KotlinOrderTrackingActivity::class.java).apply {
                putExtra("orderId", orderId)
            }
            startActivity(intent)
            finish()
        }

        dialogView.findViewById<Button>(R.id.btnContinueShopping)?.setOnClickListener {
            dialog.dismiss()
            val intent = Intent(this, HomeActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(intent)
            finish()
        }

        dialog.setCancelable(false)
        dialog.show()
    }
}