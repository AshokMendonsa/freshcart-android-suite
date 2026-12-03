package com.example.freshcart.activities

import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.ImageView
import androidx.appcompat.app.AppCompatActivity
import com.example.freshcart.R

class ReferralActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_referral)
        
        findViewById<ImageView>(R.id.btnBack)?.setOnClickListener { finish() }

        findViewById<Button>(R.id.btnShare)?.setOnClickListener {
            val shareIntent = Intent(Intent.ACTION_SEND)
            shareIntent.type = "text/plain"
            shareIntent.putExtra(Intent.EXTRA_SUBJECT, "FreshCart - Fresh Groceries Delivered")
            val shareMessage = "Use my referral code FRESH50 to get ₹50 off on your first grocery order from FreshCart! Download the app now."
            shareIntent.putExtra(Intent.EXTRA_TEXT, shareMessage)
            startActivity(Intent.createChooser(shareIntent, "Share your Referral Code via"))
        }
    }
}
