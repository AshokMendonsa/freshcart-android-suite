package com.example.freshcart.ui.profile

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

class PaymentHistoryActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val intent = Intent(this, com.example.freshcart.ui.customer.PaymentHistoryActivity::class.java)
        startActivity(intent)
        finish()
    }
}
