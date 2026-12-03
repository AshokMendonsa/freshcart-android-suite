package com.example.freshcart.ui.profile

import android.app.Dialog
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
import androidx.core.content.ContextCompat
import com.example.freshcart.R
import com.example.freshcart.activities.HomeActivity
import com.example.freshcart.firebase.UserRepository
import com.example.freshcart.ui.customer.KotlinHelpSupportActivity
import com.example.freshcart.utils.InvoicePdfGenerator
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.utils.StripePaymentManager
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult
import java.text.SimpleDateFormat
import java.util.*

class KotlinVipPaymentActivity : AppCompatActivity() {

    private lateinit var txtVipPlanName: TextView
    private lateinit var txtVipPlanDuration: TextView
    private lateinit var txtVipPlanPriceBadge: TextView

    private lateinit var txtVipWalletAvailable: TextView
    private lateinit var switchVipWallet: SwitchMaterial

    private lateinit var etVipPromoCode: EditText
    private lateinit var btnVipApplyPromo: Button
    private lateinit var txtVipPromoStatus: TextView

    private lateinit var rgVipPaymentMethods: RadioGroup
    private lateinit var rbVipUPI: RadioButton
    private lateinit var rbVipCard: RadioButton
    private lateinit var rbVipNetBanking: RadioButton
    private lateinit var rbVipWallet: RadioButton
    private lateinit var rbVipStripe: RadioButton

    private lateinit var txtVipBasePrice: TextView
    private lateinit var layoutVipDiscount: View
    private lateinit var txtVipDiscount: TextView
    private lateinit var layoutVipWalletDeduction: View
    private lateinit var txtVipWalletDeduction: TextView
    private lateinit var txtVipTotalPayable: TextView
    private lateinit var txtVipBottomPayAmount: TextView
    private lateinit var btnVipPayNow: Button

    private var planName = "3 Months"
    private var basePrice = 399.0
    private var durationDays = 90

    private var availableWalletBalance = 0
    private var discountAmount = 0.0
    private var walletDeduction = 0.0
    private var finalPayable = 399.0
    private var appliedPromoCode = ""

    private lateinit var paymentSheet: PaymentSheet
    private var pendingPaymentIntentId = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_vip_payment)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }

        paymentSheet = PaymentSheet(this, ::onPaymentSheetResult)
        StripePaymentManager.init(this)

        retrieveIntentData()
        initializeViews()
        loadWalletBalance()
        recomputeTotal()
        setupListeners()
    }

    private fun retrieveIntentData() {
        planName = intent.getStringExtra("planName") ?: "3 Months"
        basePrice = intent.getDoubleExtra("planPrice", 399.0)
        durationDays = intent.getIntExtra("durationDays", 90)
    }

    private fun initializeViews() {
        findViewById<View>(R.id.btnVipPaymentBack).setOnClickListener { finish() }
        findViewById<View>(R.id.btnVipPaymentHelp).setOnClickListener {
            startActivity(Intent(this, KotlinHelpSupportActivity::class.java))
        }

        txtVipPlanName = findViewById(R.id.txtVipPlanName)
        txtVipPlanDuration = findViewById(R.id.txtVipPlanDuration)
        txtVipPlanPriceBadge = findViewById(R.id.txtVipPlanPriceBadge)

        txtVipPlanName.text = "VIP $planName Membership"
        txtVipPlanDuration.text = "Valid for $durationDays days from activation"
        txtVipPlanPriceBadge.text = String.format("₹%.0f", basePrice)

        txtVipWalletAvailable = findViewById(R.id.txtVipWalletAvailable)
        switchVipWallet = findViewById(R.id.switchVipWallet)

        etVipPromoCode = findViewById(R.id.etVipPromoCode)
        btnVipApplyPromo = findViewById(R.id.btnVipApplyPromo)
        txtVipPromoStatus = findViewById(R.id.txtVipPromoStatus)

        rgVipPaymentMethods = findViewById(R.id.rgVipPaymentMethods)
        rbVipUPI = findViewById(R.id.rbVipUPI)
        rbVipCard = findViewById(R.id.rbVipCard)
        rbVipNetBanking = findViewById(R.id.rbVipNetBanking)
        rbVipWallet = findViewById(R.id.rbVipWallet)
        rbVipStripe = findViewById(R.id.rbVipStripe)

        txtVipBasePrice = findViewById(R.id.txtVipBasePrice)
        layoutVipDiscount = findViewById(R.id.layoutVipDiscount)
        txtVipDiscount = findViewById(R.id.txtVipDiscount)
        layoutVipWalletDeduction = findViewById(R.id.layoutVipWalletDeduction)
        txtVipWalletDeduction = findViewById(R.id.txtVipWalletDeduction)
        txtVipTotalPayable = findViewById(R.id.txtVipTotalPayable)
        txtVipBottomPayAmount = findViewById(R.id.txtVipBottomPayAmount)
        btnVipPayNow = findViewById(R.id.btnVipPayNow)

        txtVipBasePrice.text = String.format("₹%.2f", basePrice)
    }

    private fun loadWalletBalance() {
        val uid = getUserId()
        if (uid.isEmpty()) return

        UserRepository.getUserDocument(uid, { user ->
            if (user != null) {
                availableWalletBalance = user.walletBalance
                txtVipWalletAvailable.text = "Available: ₹$availableWalletBalance"
                recomputeTotal()
            }
        }, null)
    }

    private fun recomputeTotal() {
        var runningAmount = Math.max(0.0, basePrice - discountAmount)

        if (switchVipWallet.isChecked && availableWalletBalance > 0) {
            walletDeduction = Math.min(runningAmount, availableWalletBalance.toDouble())
            runningAmount = Math.max(0.0, runningAmount - walletDeduction)
            layoutVipWalletDeduction.visibility = View.VISIBLE
            txtVipWalletDeduction.text = String.format("-₹%.2f", walletDeduction)
        } else {
            walletDeduction = 0.0
            layoutVipWalletDeduction.visibility = View.GONE
        }

        finalPayable = runningAmount

        if (discountAmount > 0) {
            layoutVipDiscount.visibility = View.VISIBLE
            txtVipDiscount.text = String.format("-₹%.2f", discountAmount)
        } else {
            layoutVipDiscount.visibility = View.GONE
        }

        txtVipTotalPayable.text = String.format("₹%.2f", finalPayable)
        txtVipBottomPayAmount.text = String.format("₹%.2f", finalPayable)

        if (finalPayable == 0.0) {
            btnVipPayNow.text = "Activate VIP Free ⚡"
        } else {
            btnVipPayNow.text = String.format("Pay ₹%.0f & Activate", finalPayable)
        }
    }

    private fun setupListeners() {
        switchVipWallet.setOnCheckedChangeListener { _, _ ->
            recomputeTotal()
        }

        btnVipApplyPromo.setOnClickListener {
            val code = etVipPromoCode.text.toString().trim().uppercase(Locale.ROOT)
            if (code.isEmpty()) {
                Toast.makeText(this, "Enter a promo code", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            when (code) {
                "VIP50" -> {
                    discountAmount = Math.min(50.0, basePrice)
                    appliedPromoCode = code
                    txtVipPromoStatus.text = "🎉 'VIP50' applied: ₹50 OFF"
                    txtVipPromoStatus.setTextColor(0xFF16A34A.toInt())
                    recomputeTotal()
                    Toast.makeText(this, "Coupon VIP50 applied successfully!", Toast.LENGTH_SHORT).show()
                }
                "FRESHVIP", "VIP10" -> {
                    discountAmount = basePrice * 0.10
                    appliedPromoCode = code
                    txtVipPromoStatus.text = "🎉 '$code' applied: 10% OFF"
                    txtVipPromoStatus.setTextColor(0xFF16A34A.toInt())
                    recomputeTotal()
                    Toast.makeText(this, "Coupon $code applied successfully!", Toast.LENGTH_SHORT).show()
                }
                "WELCOMEVIP" -> {
                    if (basePrice >= 149.0) {
                        discountAmount = 100.0
                        appliedPromoCode = code
                        txtVipPromoStatus.text = "🎉 'WELCOMEVIP' applied: ₹100 OFF"
                        txtVipPromoStatus.setTextColor(0xFF16A34A.toInt())
                        recomputeTotal()
                        Toast.makeText(this, "Coupon WELCOMEVIP applied!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "WELCOMEVIP requires plan price ₹149 or higher", Toast.LENGTH_SHORT).show()
                    }
                }
                else -> {
                    Toast.makeText(this, "Invalid promo code", Toast.LENGTH_SHORT).show()
                }
            }
        }

        btnVipPayNow.setOnClickListener {
            handleProceedToPay()
        }
    }

    private fun handleProceedToPay() {
        val uid = getUserId()
        if (uid.isEmpty()) {
            Toast.makeText(this, "Please log in first", Toast.LENGTH_SHORT).show()
            return
        }

        if (finalPayable == 0.0) {
            // Fully covered by wallet / promo
            activateVipMembership("FreshCash / Promo")
            return
        }

        when {
            rbVipUPI.isChecked -> showUpiPaymentDialog()
            rbVipCard.isChecked -> showCardPaymentDialog()
            rbVipNetBanking.isChecked -> showNetBankingPaymentDialog()
            rbVipWallet.isChecked -> showWalletPaymentDialog()
            rbVipStripe.isChecked -> startStripePayment()
            else -> showUpiPaymentDialog()
        }
    }

    // 1. UPI Payment Dialog
    private fun showUpiPaymentDialog() {
        val dialog = Dialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_payment_upi, null)
        dialog.setContentView(dialogView)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        val txtUpiPayAmount = dialogView.findViewById<TextView>(R.id.txtUpiPayAmount)
        val rbUpiApps = dialogView.findViewById<RadioButton>(R.id.rbUpiApps)
        val rbUpiId = dialogView.findViewById<RadioButton>(R.id.rbUpiId)
        val rbUpiQr = dialogView.findViewById<RadioButton>(R.id.rbUpiQr)

        val layoutUpiApps = dialogView.findViewById<View>(R.id.layoutUpiApps)
        val layoutUpiId = dialogView.findViewById<View>(R.id.layoutUpiId)
        val layoutUpiQr = dialogView.findViewById<View>(R.id.layoutUpiQr)
        val progressUpi = dialogView.findViewById<ProgressBar>(R.id.progressUpi)
        val txtUpiStatus = dialogView.findViewById<TextView>(R.id.txtUpiStatus)

        txtUpiPayAmount.text = "₹${finalPayable.toInt()}"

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
                "upi://pay?pa=freshcart.vip@icici&pn=FreshCart_VIP&am=${finalPayable.toInt()}&cu=INR&tn=VIP_Membership",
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
                    Toast.makeText(this, "VIP UPI Authorized via $appName!", Toast.LENGTH_SHORT).show()
                    activateVipMembership("UPI ($appName)")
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
            Toast.makeText(this, "VIP UPI Payment Approved from $vpa!", Toast.LENGTH_SHORT).show()
            activateVipMembership("UPI ($vpa)")
        }

        dialogView.findViewById<View>(R.id.btnSimulateUpiFail)?.setOnClickListener {
            layoutUpiWaiting.visibility = View.GONE
            btnVerifyUpiVpa.isEnabled = true
            txtUpiStatus.text = "UPI Request Cancelled (Test Mode)"
            txtUpiStatus.visibility = View.VISIBLE
        }

        dialogView.findViewById<View>(R.id.btnSimulateQrScanPay)?.setOnClickListener {
            dialog.dismiss()
            Toast.makeText(this, "QR Code Scan Verified!", Toast.LENGTH_SHORT).show()
            activateVipMembership("UPI (QR Code)")
        }

        dialogView.findViewById<View>(R.id.btnUpiCancel)?.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // 2. Card Payment Dialog
    private fun showCardPaymentDialog() {
        val dialog = Dialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_payment_card, null)
        dialog.setContentView(dialogView)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        dialogView.findViewById<TextView>(R.id.txtCardPayAmount)?.text = "₹${finalPayable.toInt()}"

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
        val uid = getUserId()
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

        val session = SessionManager(this)
        if (hasSavedCard && savedCardNum.isNotEmpty()) {
            val masked = if (savedCardNum.length >= 4) "•••• •••• •••• " + savedCardNum.takeLast(4) else savedCardNum
            etCardNumber.setText(masked)
            etCardExpiry.setText(savedExpiry.ifEmpty { "12/28" })
            etCardHolder.setText(savedCardHolder.ifEmpty { session.userName })
            badgeSaved.text = "SAVED CARD DETECTED"
            badgeSaved.visibility = View.VISIBLE
            btnConfirm.text = "🔒 Pay ₹${finalPayable.toInt()} via Saved Card"
        } else {
            etCardHolder.setText(session.userName)
            badgeSaved.text = "NEW CARD"
            badgeSaved.visibility = View.VISIBLE
            btnConfirm.text = "🔒 Pay ₹${finalPayable.toInt()} via Card"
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
                    Toast.makeText(this, "VIP Card Payment Verified (ending in $last4)!", Toast.LENGTH_SHORT).show()
                    activateVipMembership("Credit/Debit Card (•••• $last4)")
                }
            }, 1200)
        }

        btnUseStripe.setOnClickListener {
            dialog.dismiss()
            startStripePayment()
        }

        btnCancel.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // 3. Net Banking Dialog
    private fun showNetBankingPaymentDialog() {
        val dialog = Dialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_payment_netbanking, null)
        dialog.setContentView(dialogView)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        dialogView.findViewById<TextView>(R.id.txtNetBankingPayAmount)?.text = "₹${finalPayable.toInt()}"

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
                it.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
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
                        it.setTextColor(ContextCompat.getColor(this@KotlinVipPaymentActivity, R.color.text_primary))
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
            txtBankGatewayTitle.text = "$selectedBank NetBanking Gateway (VIP)"
        }

        dialogView.findViewById<View>(R.id.btnApproveBankAuth)?.setOnClickListener {
            dialog.dismiss()
            Toast.makeText(this, "Net Banking Payment Authenticated via $selectedBank!", Toast.LENGTH_SHORT).show()
            activateVipMembership("Net Banking ($selectedBank)")
        }

        dialogView.findViewById<View>(R.id.btnDeclineBankAuth)?.setOnClickListener {
            txtNetBankingStatus.text = "Bank Gateway Authentication Cancelled"
            txtNetBankingStatus.visibility = View.VISIBLE
            layoutBankGateway.visibility = View.GONE
            layoutBankSelection.visibility = View.VISIBLE
        }

        dialogView.findViewById<View>(R.id.btnNetBankingCancel)?.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // 4. Digital Wallets Dialog
    private fun showWalletPaymentDialog() {
        val dialog = Dialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_payment_wallet, null)
        dialog.setContentView(dialogView)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }

        dialogView.findViewById<TextView>(R.id.txtWalletPayAmount)?.text = "₹${finalPayable.toInt()}"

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
                    activateVipMembership("Wallet ($selectedWallet)")
                }
            }, 1000)
        }

        dialogView.findViewById<View>(R.id.btnWalletCancel)?.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // 5. Stripe One-Touch Payment
    private fun startStripePayment() {
        btnVipPayNow.isEnabled = false
        btnVipPayNow.text = "Connecting to Stripe..."

        val amountInPaise = (finalPayable * 100).toInt()
        val desc = "FreshCart VIP Membership - $planName"

        StripePaymentManager.createPaymentIntent(
            amountInPaise = amountInPaise,
            description = desc,
            onSuccess = { clientSecret, paymentIntentId ->
                pendingPaymentIntentId = paymentIntentId
                runOnUiThread {
                    val session = SessionManager(this)
                    paymentSheet.presentWithPaymentIntent(
                        paymentIntentClientSecret = clientSecret,
                        configuration = StripePaymentManager.buildPaymentSheetConfig(
                            name = session.userName,
                            email = session.userEmail,
                            phone = session.userPhone
                        )
                    )
                }
            },
            onFailure = { error ->
                runOnUiThread {
                    btnVipPayNow.isEnabled = true
                    btnVipPayNow.text = String.format("Pay ₹%.0f & Activate", finalPayable)
                    Toast.makeText(this, "Stripe setup failed: $error", Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    private fun onPaymentSheetResult(paymentSheetResult: PaymentSheetResult) {
        when (paymentSheetResult) {
            is PaymentSheetResult.Canceled -> {
                Toast.makeText(this, "Payment Canceled", Toast.LENGTH_SHORT).show()
                btnVipPayNow.isEnabled = true
                btnVipPayNow.text = String.format("Pay ₹%.0f & Activate", finalPayable)
            }
            is PaymentSheetResult.Failed -> {
                Toast.makeText(this, "Payment Failed: ${paymentSheetResult.error.message}", Toast.LENGTH_LONG).show()
                btnVipPayNow.isEnabled = true
                btnVipPayNow.text = String.format("Pay ₹%.0f & Activate", finalPayable)
            }
            is PaymentSheetResult.Completed -> {
                Toast.makeText(this, "Payment Successful via Stripe!", Toast.LENGTH_SHORT).show()
                activateVipMembership("Stripe Card")
            }
        }
    }

    // VIP Activation Engine
    private fun activateVipMembership(paymentMethod: String) {
        val uid = getUserId()
        if (uid.isEmpty()) {
            Toast.makeText(this, "Please log in first", Toast.LENGTH_SHORT).show()
            return
        }

        btnVipPayNow.isEnabled = false
        btnVipPayNow.text = "Activating VIP..."

        val expiryCalendar = Calendar.getInstance()
        expiryCalendar.add(Calendar.DAY_OF_YEAR, durationDays)
        val expiryMillis = expiryCalendar.timeInMillis

        val updates = hashMapOf<String, Any>(
            "eliteSubscription" to true,
            "isEliteSubscription" to true,
            "isElite" to true,
            "vipMember" to true,
            "subscriptionPlan" to planName,
            "subscriptionExpiry" to expiryMillis
        )

        val db = FirebaseFirestore.getInstance()

        // 1. Deduct wallet balance if used
        if (walletDeduction > 0) {
            val coinsToDeduct = walletDeduction.toInt()
            updates["walletBalance"] = FieldValue.increment(-coinsToDeduct.toLong())
        }

        // 2. Log in payments collection
        val orderId = "VIP-" + System.currentTimeMillis()
        val paymentRecord = hashMapOf<String, Any>(
            "userId" to uid,
            "orderId" to orderId,
            "plan" to planName,
            "amount" to finalPayable,
            "timestamp" to System.currentTimeMillis(),
            "type" to "VIP_SUBSCRIPTION",
            "method" to paymentMethod,
            "status" to "PAID"
        )
        db.collection("payments").add(paymentRecord)

        // 3. Update user document safely with merge
        db.collection("users").document(uid)
            .set(updates, SetOptions.merge())
            .addOnSuccessListener {
                val session = SessionManager(this)
                session.setElite(true)

                showCelebrationDialog(planName, expiryMillis)
            }
            .addOnFailureListener { e ->
                btnVipPayNow.isEnabled = true
                btnVipPayNow.text = String.format("Pay ₹%.0f & Activate", finalPayable)
                Toast.makeText(this, "VIP Activation failed: ${e.message}", Toast.LENGTH_SHORT).show()
            }
    }

    private fun showCelebrationDialog(planName: String, expiryMillis: Long) {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_vip_celebration, null)
        dialog.setContentView(dialogView)
        dialog.setCancelable(false)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

        val txtCelebrationSub = dialogView.findViewById<TextView>(R.id.txtCelebrationSub)
        val txtCelebrationExpiry = dialogView.findViewById<TextView>(R.id.txtCelebrationExpiry)
        val btnDone = dialogView.findViewById<Button>(R.id.btnVipCelebrationDone)

        val sdf = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
        val expiryStr = sdf.format(Date(expiryMillis))

        txtCelebrationSub?.text = "Your $planName VIP Membership is now fully active."
        txtCelebrationExpiry?.text = "Valid till $expiryStr"

        btnDone?.setOnClickListener {
            dialog.dismiss()
            val intent = Intent(this, HomeActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            startActivity(intent)
            finish()
        }

        dialog.show()
    }

    private fun getUserId(): String {
        var uid = SessionManager(this).firebaseUid
        if (uid.isNullOrEmpty()) {
            uid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
        }
        return uid
    }
}
