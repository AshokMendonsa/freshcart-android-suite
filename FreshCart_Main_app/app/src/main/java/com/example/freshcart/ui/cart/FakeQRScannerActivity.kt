package com.example.freshcart.ui.cart

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.example.freshcart.R

class FakeQRScannerActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_fake_qr_scanner)
        findViewById<android.view.View>(R.id.btnHeaderCart)?.setOnClickListener {
            com.example.freshcart.utils.NavigationUtils.openCartTab(this)
        }

        val amount = intent.getDoubleExtra("amount", 0.0)
        val txtAmount = findViewById<TextView>(R.id.txtAmount)
        txtAmount.text = "Amount: ₹${String.format("%.2f", amount)}"

        val scanLine = findViewById<View>(R.id.scanLine)
        
        // Animate the scan line up and down
        val animator = ObjectAnimator.ofFloat(scanLine, "translationY", 0f, 600f) // roughly 230dp down
        animator.duration = 1000
        animator.repeatCount = ValueAnimator.INFINITE
        animator.repeatMode = ValueAnimator.REVERSE
        animator.interpolator = AccelerateDecelerateInterpolator()
        animator.start()

        // Simulate a successful scan after 2.5 seconds
        Handler(Looper.getMainLooper()).postDelayed({
            animator.cancel()
            setResult(Activity.RESULT_OK)
            finish()
        }, 2500)
    }
}
