package com.example.freshcart.ui.profile

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.freshcart.ui.customer.KotlinHelpSupportActivity

class HelpSupportActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val intent = Intent(this, KotlinHelpSupportActivity::class.java)
        startActivity(intent)
        finish()
    }
}
