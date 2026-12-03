package com.example.freshcart.ui.customer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.firebase.UserRepository
import com.example.freshcart.models.DeliveryAddress
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.GeoPoint

class AddressBookActivity : AppCompatActivity() {

    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private var currentLocation: GeoPoint? = null
    
    private lateinit var rvAddresses: RecyclerView
    private lateinit var adapter: DeliveryAddressAdapter
    private var isSelectionMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_address_book)
        findViewById<android.view.View>(R.id.btnHeaderCart)?.setOnClickListener {
            com.example.freshcart.utils.NavigationUtils.openCartTab(this)
        }
        
        isSelectionMode = intent.getBooleanExtra("isSelectionMode", false)

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        findViewById<ImageView>(R.id.btnBackAddress).setOnClickListener {
            finish()
        }

        rvAddresses = findViewById(R.id.rvAddresses)
        rvAddresses.layoutManager = LinearLayoutManager(this)
        adapter = DeliveryAddressAdapter(emptyList()) { selectedAddress ->
            if (isSelectionMode) {
                val resultIntent = Intent()
                resultIntent.putExtra("selectedAddressId", selectedAddress.addressId)
                resultIntent.putExtra("selectedAddressLine", selectedAddress.addressLine)
                resultIntent.putExtra("selectedAddressCity", selectedAddress.city)
                resultIntent.putExtra("selectedAddressZip", selectedAddress.zipCode)
                setResult(RESULT_OK, resultIntent)
                finish()
            } else {
                Toast.makeText(this, "Address: ${selectedAddress.title}", Toast.LENGTH_SHORT).show()
            }
        }
        rvAddresses.adapter = adapter

        findViewById<FloatingActionButton>(R.id.fabAddAddress).setOnClickListener {
            fetchLocationAndShowDialog()
        }

        loadAddresses()
    }

    private fun loadAddresses() {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrEmpty()) return

        UserRepository.getUserDocument(uid, { user ->
            if (user != null && user.addresses != null) {
                adapter.updateAddresses(user.addresses)
            }
        }, { err ->
            Toast.makeText(this, "Failed to load addresses: $err", Toast.LENGTH_SHORT).show()
        })
    }

    private fun fetchLocationAndShowDialog() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 100)
            return
        }

        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            if (location != null) {
                currentLocation = GeoPoint(location.latitude, location.longitude)
                Toast.makeText(this, "Location acquired", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Using Udupi store location", Toast.LENGTH_SHORT).show()
                currentLocation = GeoPoint(13.3409, 74.7421)
            }
            showAddAddressDialog()
        }.addOnFailureListener {
            currentLocation = GeoPoint(13.3409, 74.7421)
            showAddAddressDialog()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            fetchLocationAndShowDialog()
        } else {
            Toast.makeText(this, "Location permission denied, using Udupi default", Toast.LENGTH_SHORT).show()
            currentLocation = GeoPoint(13.3409, 74.7421)
            showAddAddressDialog()
        }
    }

    private fun showAddAddressDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle("Add New Delivery Address")

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 20)
        }

        val edtTitle = EditText(this).apply { hint = "Address Label (e.g. Home, Work)" }
        val edtLine = EditText(this).apply { hint = "Street Address / House No." }
        val edtCity = EditText(this).apply { hint = "City (e.g. Udupi)" }
        val edtZip = EditText(this).apply { hint = "Pincode / Zip Code" }

        layout.addView(edtTitle)
        layout.addView(edtLine)
        layout.addView(edtCity)
        layout.addView(edtZip)

        builder.setView(layout)
        builder.setPositiveButton("Save Address") { _, _ ->
            val title = edtTitle.text.toString().trim()
            val line = edtLine.text.toString().trim()
            val city = edtCity.text.toString().trim()
            val zip = edtZip.text.toString().trim()

            if (line.isEmpty()) {
                Toast.makeText(this, "Address line cannot be empty", Toast.LENGTH_SHORT).show()
                return@setPositiveButton
            }

            val uid = FirebaseAuth.getInstance().currentUser?.uid
            if (uid.isNullOrEmpty()) {
                Toast.makeText(this, "Please sign in to save addresses", Toast.LENGTH_SHORT).show()
                return@setPositiveButton
            }

            // Try geocoding the address, fallback to Udupi
            var geoPoint = currentLocation ?: GeoPoint(13.3409, 74.7421)
            try {
                val geocoder = android.location.Geocoder(this, java.util.Locale.getDefault())
                val addressMatches = geocoder.getFromLocationName("$line, $city, Karnataka", 1)
                if (!addressMatches.isNullOrEmpty()) {
                    val match = addressMatches[0]
                    geoPoint = GeoPoint(match.latitude, match.longitude)
                }
            } catch (e: Exception) {
                // Keep default Udupi coordinates
            }

            val address = DeliveryAddress(
                System.currentTimeMillis().toString(),
                if (title.isNotEmpty()) title else "Home",
                line,
                if (city.isNotEmpty()) city else "Udupi",
                "Karnataka",
                zip,
                geoPoint,
                true
            )

            UserRepository.addDeliveryAddress(uid, address,
                {
                    Toast.makeText(this, "Address saved to Address Book!", Toast.LENGTH_SHORT).show()
                    loadAddresses()
                },
                { err ->
                    Toast.makeText(this, "Failed to save: $err", Toast.LENGTH_SHORT).show()
                }
            )
        }
        builder.setNegativeButton("Cancel") { dialog, _ -> dialog.dismiss() }
        builder.show()
    }
}
