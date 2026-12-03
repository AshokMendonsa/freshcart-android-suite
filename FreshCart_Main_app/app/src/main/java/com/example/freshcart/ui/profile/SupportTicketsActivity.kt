package com.example.freshcart.ui.profile

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.freshcart.ui.customer.MyTicketsActivity

class SupportTicketsActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val intent = Intent(this, MyTicketsActivity::class.java)
        startActivity(intent)
        finish()
    }
}
