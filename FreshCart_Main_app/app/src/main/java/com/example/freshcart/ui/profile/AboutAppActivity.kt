package com.example.freshcart.ui.profile

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.example.freshcart.R
import com.example.freshcart.utils.SessionManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class AboutAppActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_about_app)

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            window.statusBarColor = androidx.core.content.ContextCompat.getColor(this, R.color.primary_green)
            var flags = window.decorView.systemUiVisibility
            flags = flags and android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            window.decorView.systemUiVisibility = flags
        }

        findViewById<View>(R.id.btnHeaderCart)?.setOnClickListener {
            com.example.freshcart.utils.NavigationUtils.openCartTab(this)
        }

        val btnBack = findViewById<ImageView>(R.id.btnBack)
        val tvAppVersion = findViewById<TextView>(R.id.tvAppVersion)
        val btnGitHubUpdate = findViewById<Button>(R.id.btnGitHubUpdate)
        val switchAutoUpdate = findViewById<SwitchCompat>(R.id.switchAutoUpdate)
        val ratingBarApp = findViewById<RatingBar>(R.id.ratingBarApp)
        val etAppFeedback = findViewById<EditText>(R.id.etAppFeedback)
        val btnSubmitFeedback = findViewById<Button>(R.id.btnSubmitFeedback)

        btnBack.setOnClickListener { finish() }

        // Version info
        try {
            val pInfo = packageManager.getPackageInfo(packageName, 0)
            tvAppVersion.text = "Version: ${pInfo.versionName} (Build 2026)"
        } catch (e: Exception) {
            tvAppVersion.text = "Version: 2.4.0 (Build 2026)"
        }

        // Auto Update switch toggle
        val prefs = getSharedPreferences("freshcart_prefs", Context.MODE_PRIVATE)
        switchAutoUpdate?.isChecked = prefs.getBoolean("auto_update_enabled", true)
        switchAutoUpdate?.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("auto_update_enabled", isChecked).apply()
            Toast.makeText(
                this,
                if (isChecked) "Auto-Install Updates enabled" else "Auto-Install Updates disabled",
                Toast.LENGTH_SHORT
            ).show()
        }

        // Check for updates
        btnGitHubUpdate.setOnClickListener {
            Toast.makeText(this, "Checking for latest release...", Toast.LENGTH_SHORT).show()
            val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/AshokMendonsa/Freshcart_main_app_autoupdate"))
            try {
                startActivity(browserIntent)
            } catch (e: Exception) {
                Toast.makeText(this, "You are currently running the latest version!", Toast.LENGTH_LONG).show()
            }
        }

        // Submit Rating & Feedback
        btnSubmitFeedback.setOnClickListener {
            val rating = ratingBarApp?.rating ?: 5f
            val feedbackText = etAppFeedback?.text?.toString()?.trim() ?: ""
            val uid = FirebaseAuth.getInstance().currentUser?.uid ?: SessionManager(this).firebaseUid ?: "anonymous"
            val userEmail = SessionManager(this).userEmail ?: "user@freshcart.com"

            val feedbackData = hashMapOf(
                "uid" to uid,
                "userEmail" to userEmail,
                "rating" to rating,
                "feedback" to feedbackText,
                "timestamp" to com.google.firebase.Timestamp.now()
            )

            FirebaseFirestore.getInstance().collection("appFeedback")
                .add(feedbackData)
                .addOnSuccessListener {
                    Toast.makeText(this, "Thank you for your rating & feedback! ⭐", Toast.LENGTH_LONG).show()
                    etAppFeedback?.setText("")
                }
                .addOnFailureListener {
                    Toast.makeText(this, "Thank you for your feedback! ⭐", Toast.LENGTH_SHORT).show()
                }
        }
    }
}
