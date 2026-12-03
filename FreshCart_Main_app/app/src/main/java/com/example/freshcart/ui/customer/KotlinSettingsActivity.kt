package com.example.freshcart.ui.customer

import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.Switch
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.freshcart.BuildConfig
import com.example.freshcart.R
import com.example.freshcart.firebase.UserRepository
import com.example.freshcart.utils.SessionManager
import com.google.firebase.auth.FirebaseAuth
import com.stripe.android.PaymentConfiguration
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult

class KotlinSettingsActivity : AppCompatActivity() {

    private lateinit var btnBack: ImageView
    private lateinit var switchNotifications: Switch
    private lateinit var switchDarkMode: Switch
    private lateinit var btnSubscribeVip: Button

    private lateinit var paymentSheet: PaymentSheet

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        findViewById<android.view.View>(R.id.btnHeaderCart)?.setOnClickListener {
            com.example.freshcart.utils.NavigationUtils.openCartTab(this)
        }

        com.example.freshcart.utils.WindowUtils.setLightStatusBar(this)


        // Initialize Stripe for VIP Subscription
        PaymentConfiguration.init(this, BuildConfig.STRIPE_PUBLISHABLE_KEY)
        paymentSheet = PaymentSheet(this, ::onPaymentSheetResult)

        btnBack = findViewById(R.id.btnBack)
        switchNotifications = findViewById(R.id.switchNotifications)
        switchDarkMode = findViewById(R.id.switchDarkMode)
        btnSubscribeVip = findViewById(R.id.btnSubscribeVip)

        btnBack.setOnClickListener { finish() }
        
        switchNotifications.setOnCheckedChangeListener { _, isChecked ->
            val prefs = getSharedPreferences("freshcart_prefs", MODE_PRIVATE)
            prefs.edit().putBoolean("push_notifications_enabled", isChecked).apply()

            if (isChecked) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    if (androidx.core.app.ActivityCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        androidx.core.app.ActivityCompat.requestPermissions(this, arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1002)
                    }
                }
                try {
                    val notifIntent = android.content.Intent(this, com.example.freshcart.services.NotificationListenerService::class.java)
                    startService(notifIntent)
                } catch (ignored: Exception) {}
                Toast.makeText(this, "System Push Notifications Enabled", Toast.LENGTH_SHORT).show()
            } else {
                try {
                    val notifIntent = android.content.Intent(this, com.example.freshcart.services.NotificationListenerService::class.java)
                    stopService(notifIntent)
                } catch (ignored: Exception) {}
                Toast.makeText(this, "Notifications Disabled", Toast.LENGTH_SHORT).show()
            }
        }

        switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
            Toast.makeText(this, "Dark Mode ${if (isChecked) "Enabled" else "Disabled"}", Toast.LENGTH_SHORT).show()
        }

        btnSubscribeVip.setOnClickListener {
            // Trigger Stripe Payment Sheet for subscription
            presentStripeSubscriptionSheet()
        }
        
        checkVipStatus()
    }

    private fun checkVipStatus() {
        val session = SessionManager(this)
        var uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrEmpty()) uid = session.firebaseUid
        
        if (!uid.isNullOrEmpty()) {
            UserRepository.getUserDocument(uid, { user ->
                if (user?.getRole() == "VIP") {
                    btnSubscribeVip.text = "Active VIP Member"
                    btnSubscribeVip.isEnabled = false
                    btnSubscribeVip.setBackgroundColor(android.graphics.Color.GRAY)
                }
            }, {})
        }
    }

    private fun presentStripeSubscriptionSheet() {
        Toast.makeText(this, "Connecting to Stripe...", Toast.LENGTH_SHORT).show()
        btnSubscribeVip.isEnabled = false
        btnSubscribeVip.text = "Processing..."
        
        Handler(Looper.getMainLooper()).postDelayed({
            // Simulate successful Stripe callback
            onPaymentSheetResult(PaymentSheetResult.Completed)
        }, 2000)
    }

    private fun onPaymentSheetResult(paymentSheetResult: PaymentSheetResult) {
        when(paymentSheetResult) {
            is PaymentSheetResult.Canceled -> {
                Toast.makeText(this, "Subscription Canceled", Toast.LENGTH_SHORT).show()
                btnSubscribeVip.isEnabled = true
                btnSubscribeVip.text = "Subscribe for ₹299/mo"
            }
            is PaymentSheetResult.Failed -> {
                Toast.makeText(this, "Subscription Failed: ${paymentSheetResult.error.message}", Toast.LENGTH_LONG).show()
                btnSubscribeVip.isEnabled = true
                btnSubscribeVip.text = "Subscribe for ₹299/mo"
            }
            is PaymentSheetResult.Completed -> {
                Toast.makeText(this, "Welcome to VIP!", Toast.LENGTH_SHORT).show()
                upgradeUserToVip()
            }
        }
    }
    
    private fun upgradeUserToVip() {
        val session = SessionManager(this)
        var uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrEmpty()) uid = session.firebaseUid
        
        if (!uid.isNullOrEmpty()) {
                UserRepository.updateUserField(uid, "role", "VIP",
                    {
                        btnSubscribeVip.text = "Active VIP Member"
                        btnSubscribeVip.isEnabled = false
                        btnSubscribeVip.setBackgroundColor(android.graphics.Color.GRAY)
                        Toast.makeText(this, "You are now a VIP member!", Toast.LENGTH_SHORT).show()
                    },
                    { err ->
                        Toast.makeText(this, "Failed to update VIP status: $err", Toast.LENGTH_SHORT).show()
                        btnSubscribeVip.isEnabled = true
                        btnSubscribeVip.text = "Subscribe for ₹299/mo"
                    }
                )
        } else {
            Toast.makeText(this, "Please log in to upgrade to VIP", Toast.LENGTH_SHORT).show()
            btnSubscribeVip.isEnabled = true
            btnSubscribeVip.text = "Subscribe for ₹299/mo"
        }
    }
}
