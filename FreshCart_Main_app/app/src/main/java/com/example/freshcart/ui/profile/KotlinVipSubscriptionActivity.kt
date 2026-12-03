package com.example.freshcart.ui.profile

import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult
import com.example.freshcart.utils.StripePaymentManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.freshcart.R
import com.example.freshcart.firebase.UserRepository
import com.example.freshcart.utils.SessionManager
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class KotlinVipSubscriptionActivity : AppCompatActivity() {
    private lateinit var paymentSheet: PaymentSheet
    private var pendingPaymentIntentId = ""


    private lateinit var btnBack: ImageView
    private lateinit var cardWeekly: MaterialCardView
    private lateinit var cardMonthly: MaterialCardView
    private lateinit var card3Months: MaterialCardView
    private lateinit var cardYearly: MaterialCardView
    
    private lateinit var radioWeekly: RadioButton
    private lateinit var radioMonthly: RadioButton
    private lateinit var radio3Months: RadioButton
    private lateinit var radioYearly: RadioButton
    
    private lateinit var btnSubscribe: Button
    
    private lateinit var layoutActiveSubscription: LinearLayout
    private lateinit var txtSubscriptionStatus: TextView
    private lateinit var btnCancelSubscription: Button

    private var selectedPlan = ""
    private var selectedPrice = 0.0
    private var durationDays = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_vip_subscription)
        findViewById<android.view.View>(R.id.btnHeaderCart)?.setOnClickListener {
            com.example.freshcart.utils.NavigationUtils.openCartTab(this)
        }
        paymentSheet = PaymentSheet(this, ::onPaymentSheetResult)
        StripePaymentManager.init(this)


        window.statusBarColor = android.graphics.Color.parseColor("#FFFFFF")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        initViews()
        setupListeners()
        loadSubscriptionData()
        
        // Select default
        selectPlan("3 Months", 399.0, 90)
    }

    override fun onResume() {
        super.onResume()
        loadSubscriptionData()
    }

    private fun initViews() {
        btnBack = findViewById(R.id.btnBack)
        
        cardWeekly = findViewById(R.id.cardWeekly)
        cardMonthly = findViewById(R.id.cardMonthly)
        card3Months = findViewById(R.id.card3Months)
        cardYearly = findViewById(R.id.cardYearly)
        
        radioWeekly = findViewById(R.id.radioWeekly)
        radioMonthly = findViewById(R.id.radioMonthly)
        radio3Months = findViewById(R.id.radio3Months)
        radioYearly = findViewById(R.id.radioYearly)
        
        btnSubscribe = findViewById(R.id.btnSubscribe)
        
        layoutActiveSubscription = findViewById(R.id.layoutActiveSubscription)
        txtSubscriptionStatus = findViewById(R.id.txtSubscriptionStatus)
        btnCancelSubscription = findViewById(R.id.btnCancelSubscription)
    }

    private fun setupListeners() {
        btnBack.setOnClickListener { finish() }

        cardWeekly.setOnClickListener { selectPlan("Weekly", 49.0, 7) }
        cardMonthly.setOnClickListener { selectPlan("Monthly", 149.0, 30) }
        card3Months.setOnClickListener { selectPlan("3 Months", 399.0, 90) }
        cardYearly.setOnClickListener { selectPlan("Yearly", 999.0, 365) }

        btnSubscribe.setOnClickListener {
            val uid = getUserId()
            if (uid.isEmpty()) {
                Toast.makeText(this, "Please log in first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val intent = Intent(this, KotlinVipPaymentActivity::class.java).apply {
                putExtra("planName", selectedPlan)
                putExtra("planPrice", selectedPrice)
                putExtra("durationDays", durationDays)
            }
            startActivity(intent)
        }
        
        btnCancelSubscription.setOnClickListener {
            cancelSubscription()
        }
    }

    private fun selectPlan(plan: String, price: Double, days: Int) {
        selectedPlan = plan
        selectedPrice = price
        durationDays = days

        radioWeekly.isChecked = plan == "Weekly"
        radioMonthly.isChecked = plan == "Monthly"
        radio3Months.isChecked = plan == "3 Months"
        radioYearly.isChecked = plan == "Yearly"
        
        cardWeekly.strokeWidth = if (plan == "Weekly") 4 else 0
        cardMonthly.strokeWidth = if (plan == "Monthly") 4 else 0
        card3Months.strokeWidth = if (plan == "3 Months") 4 else 0
        cardYearly.strokeWidth = if (plan == "Yearly") 4 else 0
        
        btnSubscribe.text = "Proceed to Pay ₹$price"
    }

        private fun startStripePayment() {
        val uid = getUserId()
        if (uid.isEmpty()) {
            Toast.makeText(this, "Please log in first", Toast.LENGTH_SHORT).show()
            return
        }
        
        btnSubscribe.isEnabled = false
        btnSubscribe.text = "Connecting to Stripe..."
        
        val amountInPaise = (selectedPrice * 100).toInt()
        val desc = "FreshCart VIP - $selectedPlan"
        
        StripePaymentManager.createPaymentIntent(
            amountInPaise = amountInPaise,
            description = desc,
            onSuccess = { clientSecret, paymentIntentId ->
                pendingPaymentIntentId = paymentIntentId
                runOnUiThread {
                    val session = com.example.freshcart.utils.SessionManager(this@KotlinVipSubscriptionActivity)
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
                    btnSubscribe.isEnabled = true
                    btnSubscribe.text = "Subscribe for ₹$selectedPrice"
                    Toast.makeText(this, "Payment setup failed: $error", Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    private fun onPaymentSheetResult(paymentSheetResult: PaymentSheetResult) {
        when(paymentSheetResult) {
            is PaymentSheetResult.Canceled -> {
                Toast.makeText(this, "Payment Canceled", Toast.LENGTH_SHORT).show()
                btnSubscribe.isEnabled = true
                btnSubscribe.text = "Subscribe for ₹$selectedPrice"
            }
            is PaymentSheetResult.Failed -> {
                Toast.makeText(this, "Payment Failed: ${paymentSheetResult.error.message}", Toast.LENGTH_LONG).show()
                btnSubscribe.isEnabled = true
                btnSubscribe.text = "Subscribe for ₹$selectedPrice"
            }
            is PaymentSheetResult.Completed -> {
                Toast.makeText(this, "Payment Successful!", Toast.LENGTH_SHORT).show()
                activateSubscription()
            }
        }
    }

    private fun activateSubscription() {
        val uid = getUserId()
        if (uid.isEmpty()) {
            Toast.makeText(this, "Please log in first", Toast.LENGTH_SHORT).show()
            return
        }
        
        Toast.makeText(this, "Processing payment via Stripe...", Toast.LENGTH_SHORT).show()
        
        // Simulating successful Stripe payment
        val expiryDate = Calendar.getInstance()
        expiryDate.add(Calendar.DAY_OF_YEAR, durationDays)
        val expiryMillis = expiryDate.timeInMillis
        
        val updates = mapOf(
            "eliteSubscription" to true,
            "isEliteSubscription" to true,
            "isElite" to true,
            "vipMember" to true,
            "subscriptionPlan" to selectedPlan,
            "subscriptionExpiry" to expiryMillis
        )
        
        val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
        
        // Log payment history
        val paymentRecord = hashMapOf(
            "userId" to uid,
            "plan" to selectedPlan,
            "amount" to selectedPrice,
            "timestamp" to System.currentTimeMillis(),
            "type" to "VIP_SUBSCRIPTION",
            "method" to "Stripe"
        )
        db.collection("payments").add(paymentRecord)
        
        db.collection("users").document(uid)
            .update(updates)
            .addOnSuccessListener {
                SessionManager(this).setElite(true)
                Toast.makeText(this, "Subscription Activated! Welcome to VIP", Toast.LENGTH_LONG).show()
                loadSubscriptionData()
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    val intent = Intent(this, com.example.freshcart.activities.HomeActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    startActivity(intent)
                    finish()
                }, 1200)
            }
            .addOnFailureListener {
                Toast.makeText(this, "Activation failed: ${it.message}", Toast.LENGTH_SHORT).show()
            }
    }
    
    private fun cancelSubscription() {
        val uid = getUserId()
        if (uid.isEmpty()) return
        
        val updates = mapOf(
            "eliteSubscription" to false,
            "isEliteSubscription" to false,
            "isElite" to false,
            "vipMember" to false,
            "subscriptionPlan" to null,
            "subscriptionExpiry" to 0L
        )
        
        com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("users").document(uid)
            .update(updates)
            .addOnSuccessListener {
                SessionManager(this).setElite(false)
                Toast.makeText(this, "Subscription Cancelled", Toast.LENGTH_SHORT).show()
                loadSubscriptionData()
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                    val intent = Intent(this, com.example.freshcart.activities.HomeActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    }
                    startActivity(intent)
                    finish()
                }, 1000)
            }
    }

    private fun loadSubscriptionData() {
        val uid = getUserId()
        if (uid.isEmpty()) return

        UserRepository.getUserDocument(uid, { user ->
            if (user != null) {
                val isElite = user.isEliteSubscription
                val expiry = user.subscriptionExpiry
                val plan = user.subscriptionPlan ?: "Unknown"

                if (isElite && expiry > System.currentTimeMillis()) {
                    SessionManager(this).setElite(true)
                    layoutActiveSubscription.visibility = View.VISIBLE
                    val sdf = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                    val dateStr = sdf.format(Date(expiry))
                    txtSubscriptionStatus.text = "Plan: $plan\nExpires on: $dateStr"
                    
                    btnSubscribe.text = "Renew Subscription"
                } else if (isElite && expiry <= System.currentTimeMillis() && expiry > 0) {
                    SessionManager(this).setElite(false)
                    // Expired logic
                    layoutActiveSubscription.visibility = View.VISIBLE
                    txtSubscriptionStatus.text = "Plan: $plan (EXPIRED)\nPlease renew your subscription."
                    btnCancelSubscription.visibility = View.GONE
                } else {
                    SessionManager(this).setElite(false)
                    layoutActiveSubscription.visibility = View.GONE
                    btnSubscribe.text = "Proceed to Pay ₹$selectedPrice"
                    btnCancelSubscription.visibility = View.VISIBLE
                }
            }
        }, null)
    }

    private fun getUserId(): String {
        var uid = SessionManager(this).firebaseUid ?: ""
        if (uid.isEmpty()) {
            uid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
        }
        return uid
    }
}
