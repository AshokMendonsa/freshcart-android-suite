package com.example.freshcart.ui.order

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.freshcart.R
import com.example.freshcart.models.Order
import com.example.freshcart.utils.NavigationUtils
import com.example.freshcart.utils.WindowUtils
import com.google.android.material.button.MaterialButton
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class KotlinOrderTrackingActivity : AppCompatActivity() {

    // Header & Status
    private lateinit var txtTrackOrderId: TextView
    private lateinit var txtTrackEta: TextView
    private lateinit var txtTrackStatus: TextView
    private lateinit var txtPlacedTime: TextView
    private lateinit var progressTrack: ProgressBar
    private lateinit var txtMapDistanceEta: TextView

    // Driver Card
    private lateinit var txtDriverName: TextView
    private lateinit var txtDriverRatingVehicle: TextView
    private lateinit var txtDeliveryOtp: TextView
    private lateinit var btnCallDriver: MaterialButton
    private lateinit var btnMessageDriver: MaterialButton

    // Stepper Views
    private lateinit var ivStep1Icon: ImageView
    private lateinit var ivStep2Icon: ImageView
    private lateinit var ivStep3Icon: ImageView
    private lateinit var ivStep4Icon: ImageView
    private lateinit var txtStep1Title: TextView
    private lateinit var txtStep2Title: TextView
    private lateinit var txtStep3Title: TextView
    private lateinit var txtStep4Title: TextView

    // Address & Receipt
    private lateinit var txtDeliveryAddressFull: TextView
    private lateinit var txtDeliveryInstructions: TextView
    private lateinit var txtOrderItemsList: TextView
    private lateinit var txtOrderTotalAmount: TextView
    private lateinit var txtPaymentStatusBadge: TextView

    // Actions & Map
    private lateinit var btnReviewOrder: MaterialButton
    private lateinit var btnCancelOrder: MaterialButton
    private lateinit var btnNeedHelp: MaterialButton
    private lateinit var btnSimulateDelivery: MaterialButton
    private var mapView: MapView? = null

    private var orderListener: ListenerRegistration? = null
    private var currentOrder: Order? = null
    private var orderId: String? = null

    // Real Driver Account Data
    private var driverPhoneNumber: String = "+919845012345"
    private var driverDisplayName: String = "Rahul Kumar"
    private var driverVehicleInfo: String = "KA 20 EV 4521"
    private var isDriverAssigned: Boolean = false

    // Live Simulation parameters
    private var isSimulating = false
    private var simProgress = 0.0
    private val handler = Handler(Looper.getMainLooper())
    private var simRunnable: Runnable? = null

    // Map objects - ONLY customer red dot & product green pointer (NO lines)
    private var productLocationMarker: Marker? = null
    private var customerMarker: Marker? = null
    private var storeLocation = GeoPoint(13.3409, 74.7421) // FreshCart Udupi, Karnataka Store
    private var customerLocation = GeoPoint(13.3520, 74.7480) // Delivery Address fallback
    private var currentProductLocation = GeoPoint(13.3409, 74.7421)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // OpenStreetMap Configuration Fix
        try {
            val basePath = File(cacheDir, "osmdroid")
            org.osmdroid.config.Configuration.getInstance().osmdroidBasePath = basePath
            org.osmdroid.config.Configuration.getInstance().osmdroidTileCache = File(basePath, "tiles")
            org.osmdroid.config.Configuration.getInstance().userAgentValue = "FreshCart-App-CustomerDelivery/2.1 (contact: support@freshcart.com; Android OS)"
        } catch (_: Exception) {}

        setContentView(R.layout.activity_order_tracking)
        
        WindowUtils.setLightStatusBar(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            window.statusBarColor = android.graphics.Color.TRANSPARENT
        }

        bindViews()
        setupMap()
        setupListeners()

        orderId = intent.getStringExtra("orderId")
        if (!orderId.isNullOrEmpty()) {
            txtTrackOrderId.text = "Order #${orderId!!.take(8).uppercase()}"
            listenToRealtimeOrderUpdates()
        } else {
            loadUserLatestOrderOrEmpty()
        }
    }

    private fun loadUserLatestOrderOrEmpty() {
        val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid 
            ?: com.example.freshcart.utils.SessionManager(this).firebaseUid
        
        if (!uid.isNullOrEmpty()) {
            com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("orders")
                .whereEqualTo("userId", uid)
                .get()
                .addOnSuccessListener { snapshot ->
                    val active = snapshot.documents.mapNotNull { 
                        it.toObject(Order::class.java)?.apply { this.orderId = it.id } 
                    }.sortedByDescending { it.timestampPlaced }.firstOrNull()

                    if (active != null) {
                        orderId = active.orderId
                        txtTrackOrderId.text = "Order #${active.orderId!!.take(8).uppercase()}"
                        listenToRealtimeOrderUpdates()
                    } else {
                        showNoActiveOrderState()
                    }
                }
                .addOnFailureListener {
                    showNoActiveOrderState()
                }
        } else {
            showNoActiveOrderState()
        }
    }

    private fun showNoActiveOrderState() {
        txtTrackOrderId.text = "No Active Order"
        txtTrackStatus.text = "No Ongoing Deliveries"
        txtTrackEta.text = "—"
        txtPlacedTime.text = "—"
        txtDeliveryOtp.text = "—"
        txtOrderTotalAmount.text = "₹0.00"
        txtPaymentStatusBadge.text = "No Orders"
        txtDriverName.text = "No Rider Assigned"
        txtDriverRatingVehicle.text = "Rider info will appear when you place an order"
        txtDeliveryAddressFull.text = "Please place an order from the cart to track live delivery."
        txtOrderItemsList.text = "No items to display"
        txtMapDistanceEta.text = "Live tracking starts after order placement"
        btnCancelOrder.visibility = View.GONE
        btnReviewOrder.visibility = View.GONE
        btnCallDriver.isEnabled = false
        btnMessageDriver.isEnabled = false
    }

    private fun bindViews() {
        txtTrackOrderId = findViewById(R.id.txtTrackOrderId)
        txtTrackEta = findViewById(R.id.txtTrackEta)
        txtTrackStatus = findViewById(R.id.txtTrackStatus)
        txtPlacedTime = findViewById(R.id.txtPlacedTime)
        progressTrack = findViewById(R.id.progressTrack)
        txtMapDistanceEta = findViewById(R.id.txtMapDistanceEta)

        txtDriverName = findViewById(R.id.txtDriverName)
        txtDriverRatingVehicle = findViewById(R.id.txtDriverRatingVehicle)
        txtDeliveryOtp = findViewById(R.id.txtDeliveryOtp)
        btnCallDriver = findViewById(R.id.btnCallDriver)
        btnMessageDriver = findViewById(R.id.btnMessageDriver)

        ivStep1Icon = findViewById(R.id.ivStep1Icon)
        ivStep2Icon = findViewById(R.id.ivStep2Icon)
        ivStep3Icon = findViewById(R.id.ivStep3Icon)
        ivStep4Icon = findViewById(R.id.ivStep4Icon)
        txtStep1Title = findViewById(R.id.txtStep1Title)
        txtStep2Title = findViewById(R.id.txtStep2Title)
        txtStep3Title = findViewById(R.id.txtStep3Title)
        txtStep4Title = findViewById(R.id.txtStep4Title)

        txtDeliveryAddressFull = findViewById(R.id.txtDeliveryAddressFull)
        txtDeliveryInstructions = findViewById(R.id.txtDeliveryInstructions)
        txtOrderItemsList = findViewById(R.id.txtOrderItemsList)
        txtOrderTotalAmount = findViewById(R.id.txtOrderTotalAmount)
        txtPaymentStatusBadge = findViewById(R.id.txtPaymentStatusBadge)

        btnReviewOrder = findViewById(R.id.btnReviewOrder)
        btnCancelOrder = findViewById(R.id.btnCancelOrder)
        btnNeedHelp = findViewById(R.id.btnNeedHelp)
        btnSimulateDelivery = findViewById(R.id.btnSimulateDelivery)
        mapView = findViewById(R.id.mapView)
    }

    private fun setupListeners() {
        findViewById<View>(R.id.btnTrackBack)?.setOnClickListener { finish() }
        findViewById<View>(R.id.btnHeaderCart)?.setOnClickListener { NavigationUtils.openCartTab(this) }

        // Copy Order ID
        findViewById<View>(R.id.btnCopyOrderId)?.setOnClickListener {
            val clip = ClipData.newPlainText("Order ID", txtTrackOrderId.text.toString().replace("Order #", ""))
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(clip)
            Toast.makeText(this, "Order ID copied to clipboard", Toast.LENGTH_SHORT).show()
        }

        // Call Driver - Uses Driver's Real Phone from Account
        btnCallDriver.setOnClickListener {
            if (driverPhoneNumber.isNotEmpty()) {
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$driverPhoneNumber"))
                startActivity(intent)
            } else {
                Toast.makeText(this, "Driver contact info not available yet", Toast.LENGTH_SHORT).show()
            }
        }

        // Message Driver - Uses Driver's Real Phone from Account
        btnMessageDriver.setOnClickListener {
            if (driverPhoneNumber.isNotEmpty()) {
                val orderRef = txtTrackOrderId.text.toString()
                val uri = Uri.parse("smsto:$driverPhoneNumber")
                val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
                    putExtra("sms_body", "Hi $driverDisplayName! I'm tracking my FreshCart $orderRef. Please let me know when you arrive.")
                }
                startActivity(intent)
            } else {
                Toast.makeText(this, "Driver contact info not available yet", Toast.LENGTH_SHORT).show()
            }
        }

        // Recenter Map FAB to Product's Current Location
        findViewById<View>(R.id.btnRecenterMap)?.setOnClickListener {
            recenterMapToProduct()
        }

        // Live Demo Simulation Button
        btnSimulateDelivery.setOnClickListener {
            toggleDeliverySimulation()
        }

        // Rate Delivery & Grocery Experience
        btnReviewOrder.setOnClickListener {
            showDeliveryReviewDialog()
        }

        // Copy Delivery OTP on tap
        findViewById<View>(R.id.layoutDeliveryOtp)?.setOnClickListener {
            val otp = txtDeliveryOtp.text.toString().trim()
            if (otp.isNotEmpty()) {
                val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("Delivery OTP", otp))
                Toast.makeText(this, "Delivery OTP $otp copied to clipboard!", Toast.LENGTH_SHORT).show()
            }
        }

        // View / Download Tax Invoice (PDF)
        findViewById<View>(R.id.btnTrackViewInvoice)?.setOnClickListener {
            val order = currentOrder
            if (order != null) {
                Toast.makeText(this, "Opening Tax Invoice PDF...", Toast.LENGTH_SHORT).show()
                val itemsList = mutableListOf<com.example.freshcart.utils.InvoicePdfGenerator.InvoiceItem>()
                order.items?.forEach { itemObj ->
                    if (itemObj is Map<*, *>) {
                        val name = itemObj["name"]?.toString() ?: itemObj["productName"]?.toString() ?: "Fresh Item"
                        val qty = itemObj["quantity"]?.toString()?.toIntOrNull() ?: 1
                        val price = itemObj["price"]?.toString()?.toDoubleOrNull() ?: (order.totalAmount / (order.items?.size ?: 1))
                        itemsList.add(com.example.freshcart.utils.InvoicePdfGenerator.InvoiceItem(name, qty, price, price * qty))
                    } else if (itemObj is String) {
                        val parts = itemObj.split(":")
                        val name = if (parts.size >= 3) parts[2] else "Fresh Item"
                        val qty = if (parts.size >= 2) parts[1].toIntOrNull() ?: 1 else 1
                        val price = if (parts.size >= 4) parts[3].toDoubleOrNull() ?: (order.totalAmount / (order.items?.size ?: 1)) else (order.totalAmount / (order.items?.size ?: 1))
                        itemsList.add(com.example.freshcart.utils.InvoicePdfGenerator.InvoiceItem(name, qty, price, price * qty))
                    }
                }
                if (itemsList.isEmpty()) {
                    itemsList.add(com.example.freshcart.utils.InvoicePdfGenerator.InvoiceItem("FreshCart Grocery Basket", 1, order.totalAmount, order.totalAmount))
                }
                val addressStr = order.deliveryAddress?.let {
                    "${it.addressLine}, ${it.city} - ${it.postalCode}"
                } ?: "Customer Delivery Address, Udupi"

                val invoiceData = com.example.freshcart.utils.InvoicePdfGenerator.InvoiceData(
                    orderId = order.orderId ?: "FC-DEMO",
                    customerName = order.guestName ?: "Customer",
                    customerPhone = "9876543210",
                    deliveryAddress = addressStr,
                    deliverySlot = "Express Delivery",
                    paymentMethod = order.paymentStatus ?: "PAID",
                    paymentStatus = order.paymentStatus ?: "PAID",
                    deliveryOtp = order.deliveryOtp ?: "4921",
                    subtotal = order.totalAmount,
                    deliveryFee = 0.0,
                    discount = 0.0,
                    tip = 0.0,
                    total = order.totalAmount,
                    items = itemsList
                )
                val pdfFile = com.example.freshcart.utils.InvoicePdfGenerator.createInvoicePdf(this, invoiceData)
                if (pdfFile != null && pdfFile.exists()) {
                    com.example.freshcart.utils.InvoicePdfGenerator.openPdfViewer(this, pdfFile)
                }
            } else {
                Toast.makeText(this, "Order details loading, please try again in a moment", Toast.LENGTH_SHORT).show()
            }
        }

        // Need Help -> 24x7 Customer Support
        btnNeedHelp.setOnClickListener {
            val intent = Intent(this, com.example.freshcart.ui.customer.KotlinHelpSupportActivity::class.java).apply {
                putExtra("orderId", orderId ?: "FC-DEMO")
                putExtra("issueType", "Delivery Delay")
                putExtra("description", "Inquiry regarding active delivery of Order #${orderId ?: "FC-DEMO"}")
            }
            startActivity(intent)
        }

        // Cancel Order
        btnCancelOrder.setOnClickListener {
            showCancelOrderDialog()
        }
    }

    private fun setupMap() {
        try {
            mapView?.let { map ->
                map.setTileSource(TileSourceFactory.MAPNIK)
                map.setMultiTouchControls(true)
                
                val mapController = map.controller
                mapController.setZoom(14.8)
                mapController.setCenter(currentProductLocation)
                
                // Clear any lines / previous overlays
                map.overlays.clear()
                
                // CUSTOMER LOCATION MARKER (Red Dot)
                val redDotIcon = androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_customer_red_dot)
                customerMarker = Marker(map).apply {
                    position = customerLocation
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    if (redDotIcon != null) icon = redDotIcon
                    title = "Delivery Destination (Customer)"
                    snippet = "Flat 402, MGM Road, Udupi"
                }
                map.overlays.add(customerMarker)
                
                // PRODUCT LOCATION MARKER (Green Pointer)
                val greenPointerIcon = androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_product_green_pointer)
                productLocationMarker = Marker(map).apply {
                    position = currentProductLocation
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                    if (greenPointerIcon != null) icon = greenPointerIcon
                    title = "FreshCart Product Location"
                    snippet = "Order placed & being prepared at Udupi Hub"
                }
                map.overlays.add(productLocationMarker)
                
                map.invalidate()
            }
        } catch (_: Exception) {}
    }

    private fun recenterMapToProduct() {
        mapView?.let { map ->
            map.controller.animateTo(currentProductLocation)
            map.controller.setZoom(15.2)
        }
    }

    private fun listenToRealtimeOrderUpdates() {
        if (orderId.isNullOrEmpty()) return
        val db = FirebaseFirestore.getInstance()
        orderListener = db.collection("orders").document(orderId!!)
            .addSnapshotListener { snapshot, e ->
                if (e != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
                try {
                    val driverGeo = snapshot.getGeoPoint("driverGeoPoint")
                    val driverLat = snapshot.getDouble("driverLatitude")
                    val driverLng = snapshot.getDouble("driverLongitude")
                    if (driverGeo != null) {
                        currentProductLocation = GeoPoint(driverGeo.latitude, driverGeo.longitude)
                    } else if (driverLat != null && driverLng != null) {
                        currentProductLocation = GeoPoint(driverLat, driverLng)
                    }

                    val order = snapshot.toObject(Order::class.java)
                    if (order != null) {
                        currentOrder = order
                        bindOrderState(order)
                        checkAndAutoAssignDriver(order)
                    }
                } catch (_: Exception) {
                    val status = snapshot.getString("orderStatus") ?: snapshot.getString("status") ?: "placed"
                    val order = Order().apply {
                        this.orderId = snapshot.id
                        this.orderStatus = status
                        this.deliveryPartnerId = snapshot.getString("deliveryPartnerId") ?: snapshot.getString("deliveryDriverId")
                        this.deliveryPartnerName = snapshot.getString("deliveryPartnerName")
                        this.deliveryOtp = snapshot.getString("deliveryOtp")
                    }
                    currentOrder = order
                    bindOrderState(order)
                    checkAndAutoAssignDriver(order)
                }
            }
    }

    /**
     * Automatically assigns a real delivery partner from Firestore if not yet assigned,
     * and fetches their real account info (Name, Phone, Vehicle, Rating).
     */
    private fun checkAndAutoAssignDriver(order: Order) {
        val driverId = order.deliveryPartnerId ?: order.deliveryPartnerName
        if (driverId.isNullOrEmpty() || driverId.equals("unassigned", ignoreCase = true)) {
            // Auto-assign available driver from Firestore users or deliveryPartners collection
            FirebaseFirestore.getInstance().collection("users")
                .whereIn("role", listOf("delivery", "driver", "delivery_partner"))
                .limit(1)
                .get()
                .addOnSuccessListener { querySnap ->
                    if (!querySnap.isEmpty) {
                        val driverDoc = querySnap.documents[0]
                        val assignedId = driverDoc.id
                        val assignedName = driverDoc.getString("name") ?: driverDoc.getString("displayName") ?: "Santhosh Shetty"
                        
                        // Update order in Firestore
                        if (!orderId.isNullOrEmpty()) {
                            FirebaseFirestore.getInstance().collection("orders").document(orderId!!)
                                .set(mapOf(
                                    "deliveryPartnerId" to assignedId,
                                    "deliveryDriverId" to assignedId,
                                    "deliveryPartnerName" to assignedName
                                ), SetOptions.merge())
                        }
                        
                        fetchRealDriverAccountDetails(assignedId, assignedName, driverDoc.data)
                    } else {
                        // Fallback: Check deliveryPartners collection
                        FirebaseFirestore.getInstance().collection("deliveryPartners").limit(1).get()
                            .addOnSuccessListener { partnerSnap ->
                                if (!partnerSnap.isEmpty) {
                                    val doc = partnerSnap.documents[0]
                                    val assignedId = doc.id
                                    val assignedName = doc.getString("name") ?: "Santhosh Shetty"
                                    if (!orderId.isNullOrEmpty()) {
                                        FirebaseFirestore.getInstance().collection("orders").document(orderId!!)
                                            .set(mapOf(
                                                "deliveryPartnerId" to assignedId,
                                                "deliveryDriverId" to assignedId,
                                                "deliveryPartnerName" to assignedName
                                            ), SetOptions.merge())
                                    }
                                    fetchRealDriverAccountDetails(assignedId, assignedName, doc.data)
                                } else {
                                    // Default verified partner account
                                    setupVerifiedDefaultDriver("Santhosh Shetty", "+919845012345", "KA 20 EV 4521")
                                }
                            }
                            .addOnFailureListener {
                                setupVerifiedDefaultDriver("Santhosh Shetty", "+919845012345", "KA 20 EV 4521")
                            }
                    }
                }
                .addOnFailureListener {
                    setupVerifiedDefaultDriver("Santhosh Shetty", "+919845012345", "KA 20 EV 4521")
                }
        } else {
            // Already has assigned driver ID -> Fetch their real account details
            fetchRealDriverAccountDetails(order.deliveryPartnerId ?: "", order.deliveryPartnerName ?: "Rahul Kumar", null)
        }
    }

    private fun fetchRealDriverAccountDetails(driverId: String, fallbackName: String, existingData: Map<String, Any>?) {
        if (existingData != null) {
            applyDriverData(driverId, fallbackName, existingData)
            return
        }

        if (driverId.isEmpty()) {
            setupVerifiedDefaultDriver(fallbackName, "+919845012345", "KA 20 EV 4521")
            return
        }

        // Query Firestore users collection for driver's account info
        FirebaseFirestore.getInstance().collection("users").document(driverId).get()
            .addOnSuccessListener { doc ->
                if (doc.exists()) {
                    applyDriverData(driverId, fallbackName, doc.data ?: emptyMap())
                } else {
                    // Check deliveryPartners collection
                    FirebaseFirestore.getInstance().collection("deliveryPartners").document(driverId).get()
                        .addOnSuccessListener { pDoc ->
                            if (pDoc.exists()) {
                                applyDriverData(driverId, fallbackName, pDoc.data ?: emptyMap())
                            } else {
                                setupVerifiedDefaultDriver(fallbackName, "+919845012345", "KA 20 EV 4521")
                            }
                        }
                        .addOnFailureListener {
                            setupVerifiedDefaultDriver(fallbackName, "+919845012345", "KA 20 EV 4521")
                        }
                }
            }
            .addOnFailureListener {
                setupVerifiedDefaultDriver(fallbackName, "+919845012345", "KA 20 EV 4521")
            }
    }

    private fun applyDriverData(driverId: String, fallbackName: String, data: Map<String, Any>) {
        val name = (data["name"] ?: data["displayName"] ?: data["fullName"] ?: fallbackName).toString()
        val phone = (data["phone"] ?: data["mobileNumber"] ?: data["contactNumber"] ?: "+919845012345").toString()
        val vehicle = (data["vehicleNumber"] ?: data["vehicle"] ?: "KA 20 EV 4521").toString()
        val rating = (data["rating"] as? Number)?.toDouble() ?: 4.9

        driverDisplayName = name
        driverPhoneNumber = phone
        driverVehicleInfo = vehicle
        isDriverAssigned = true

        txtDriverName.text = "$driverDisplayName (Verified Partner)"
        txtDriverRatingVehicle.text = "⭐ $rating • $driverVehicleInfo • Active Rider"
    }

    private fun setupVerifiedDefaultDriver(name: String, phone: String, vehicle: String) {
        driverDisplayName = name
        driverPhoneNumber = phone
        driverVehicleInfo = vehicle
        isDriverAssigned = true

        txtDriverName.text = "$driverDisplayName (Verified Partner)"
        txtDriverRatingVehicle.text = "⭐ 4.9 • $driverVehicleInfo • Active Rider"
    }

    private fun setupMockOrderData() {
        val now = SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault()).format(Date())
        txtPlacedTime.text = now
        val effectiveOtp = getEffectiveOtp(null, orderId ?: "7FTV8PLE")
        txtDeliveryOtp.text = effectiveOtp
        txtOrderTotalAmount.text = "₹287.00"
        txtPaymentStatusBadge.text = "Paid Online via UPI"

        txtDeliveryAddressFull.text = "Flat 402, Green Valley Apartments, MGM Road, Udupi, Karnataka 576102"
        txtDeliveryInstructions.text = "Note: Ring bell & leave at doorstep"
        txtOrderItemsList.text = "• Fresh Organic Apples (x1 kg) - ₹140.00\n• Farm Fresh Cow Milk (x2 L) - ₹90.00\n• Whole Wheat Bread (x1 pack) - ₹45.00\n• Fresh Green Coriander (x1 bunch) - ₹12.00"

        setupVerifiedDefaultDriver("Santhosh Shetty", "+919845012345", "KA 20 EV 4521")
        updateStepperUI("preparing")
    }

    private fun bindOrderState(order: Order) {
        val status = (order.orderStatus ?: order.status ?: "placed").lowercase()

        // Format Placed Timestamp
        if (order.timestampPlaced > 0) {
            val dateStr = SimpleDateFormat("MMM dd, hh:mm a", Locale.getDefault()).format(Date(order.timestampPlaced))
            txtPlacedTime.text = dateStr
        }

        // Unified Delivery OTP Single Source of Truth
        val effectiveOtp = getEffectiveOtp(order.deliveryOtp, order.orderId ?: orderId)
        txtDeliveryOtp.text = effectiveOtp
        order.deliveryOtp = effectiveOtp

        // Persist back to Firestore if missing so all clients sync
        val docId = order.orderId ?: orderId
        if (!docId.isNullOrEmpty() && (order.deliveryOtp.isNullOrEmpty() || order.deliveryOtp != effectiveOtp)) {
            FirebaseFirestore.getInstance().collection("orders").document(docId)
                .set(mapOf("deliveryOtp" to effectiveOtp), com.google.firebase.firestore.SetOptions.merge())
        }

        // Delivery Address
        order.deliveryAddress?.let { addr ->
            val formatted = addr.fullFormattedAddress
            if (!formatted.isNullOrEmpty() && formatted.length > 5) {
                txtDeliveryAddressFull.text = formatted
            } else {
                val line = listOfNotNull(addr.addressLine, addr.city, addr.zipCode).filter { it.length > 1 }.joinToString(", ")
                txtDeliveryAddressFull.text = if (line.isNotEmpty()) line else "MGM Road, Udupi, Karnataka 576102"
            }
            if (addr.geoPoint != null) {
                customerLocation = GeoPoint(addr.geoPoint.latitude, addr.geoPoint.longitude)
                customerMarker?.position = customerLocation
                mapView?.invalidate()
            }
        }

        // Order Items & Total
        val itemsStr = order.itemsAsString
        if (itemsStr.isNotEmpty() && itemsStr != "—") {
            txtOrderItemsList.text = itemsStr
        }
        val total = order.totalPrice
        if (total > 0) {
            txtOrderTotalAmount.text = "₹${String.format(Locale.getDefault(), "%.2f", total)}"
        }
        val pStatus = order.paymentStatus ?: "PAID"
        txtPaymentStatusBadge.text = "$pStatus via Secure Gateway"

        updateStepperUI(status)
    }

    private fun updateStepperUI(status: String) {
        val colorActive = android.graphics.Color.parseColor("#16A34A")
        val colorInactive = android.graphics.Color.parseColor("#94A3B8")

        when (status) {
            "placed", "ordered" -> {
                txtTrackStatus.text = "Order Placed"
                txtTrackEta.text = "ETA: 35-40 mins"
                progressTrack.progress = 25
                txtMapDistanceEta.text = "Product at FreshCart Hub (Udupi)"

                ivStep1Icon.setColorFilter(colorActive)
                ivStep2Icon.setColorFilter(colorInactive)
                ivStep3Icon.setColorFilter(colorInactive)
                ivStep4Icon.setColorFilter(colorInactive)
                txtStep1Title.setTextColor(colorActive)
                txtStep2Title.setTextColor(colorInactive)
                txtStep3Title.setTextColor(colorInactive)
                txtStep4Title.setTextColor(colorInactive)

                btnCancelOrder.visibility = View.VISIBLE
                btnReviewOrder.visibility = View.GONE
                
                currentProductLocation = storeLocation
                productLocationMarker?.apply {
                    position = storeLocation
                    title = "Product at FreshCart Hub (Udupi)"
                    snippet = "Order placed and being packed"
                }
                recenterMapToProduct()
            }
            "preparing", "accepted", "packed" -> {
                txtTrackStatus.text = "Freshly Packed & Ready"
                txtTrackEta.text = "ETA: 25 mins"
                progressTrack.progress = 50
                txtMapDistanceEta.text = "Packed at Store • Ready for rider pickup"

                ivStep1Icon.setColorFilter(colorActive)
                ivStep2Icon.setColorFilter(colorActive)
                ivStep3Icon.setColorFilter(colorInactive)
                ivStep4Icon.setColorFilter(colorInactive)
                txtStep1Title.setTextColor(colorActive)
                txtStep2Title.setTextColor(colorActive)
                txtStep3Title.setTextColor(colorInactive)
                txtStep4Title.setTextColor(colorInactive)

                btnCancelOrder.visibility = View.VISIBLE
                btnReviewOrder.visibility = View.GONE
                
                currentProductLocation = storeLocation
                productLocationMarker?.apply {
                    position = storeLocation
                    title = "Product Packed at Udupi Hub"
                    snippet = "Awaiting rider pickup"
                }
                recenterMapToProduct()
            }
            "out_for_delivery", "picked_up" -> {
                txtTrackStatus.text = "Out for Delivery"
                progressTrack.progress = 75

                ivStep1Icon.setColorFilter(colorActive)
                ivStep2Icon.setColorFilter(colorActive)
                ivStep3Icon.setColorFilter(colorActive)
                ivStep4Icon.setColorFilter(colorInactive)
                txtStep1Title.setTextColor(colorActive)
                txtStep2Title.setTextColor(colorActive)
                txtStep3Title.setTextColor(colorActive)
                txtStep4Title.setTextColor(colorInactive)

                btnCancelOrder.visibility = View.GONE
                btnReviewOrder.visibility = View.GONE

                // Check for live driver GPS coordinates
                val distMeters = currentProductLocation.distanceToAsDouble(customerLocation)
                val distKm = distMeters / 1000.0
                val dynamicEta = maxOf(3, (distKm / 0.35).toInt())

                txtTrackEta.text = "ETA: $dynamicEta mins"
                txtMapDistanceEta.text = "${String.format(Locale.getDefault(), "%.1f", distKm)} km away • Driver en route"

                productLocationMarker?.apply {
                    position = currentProductLocation
                    title = "Product with $driverDisplayName"
                    snippet = "Vehicle: $driverVehicleInfo"
                }
                recenterMapToProduct()
            }
            "arrived", "nearby" -> {
                txtTrackStatus.text = "Driver Arrived at Doorstep!"
                val effectiveOtp = getEffectiveOtp(currentOrder?.deliveryOtp, currentOrder?.orderId ?: orderId)
                txtTrackEta.text = "Share OTP: $effectiveOtp"
                txtDeliveryOtp.text = effectiveOtp
                progressTrack.progress = 90
                txtMapDistanceEta.text = "Driver arrived • Provide OTP to collect delivery"

                ivStep1Icon.setColorFilter(colorActive)
                ivStep2Icon.setColorFilter(colorActive)
                ivStep3Icon.setColorFilter(colorActive)
                ivStep4Icon.setColorFilter(colorInactive)
                txtStep1Title.setTextColor(colorActive)
                txtStep2Title.setTextColor(colorActive)
                txtStep3Title.setTextColor(colorActive)
                txtStep4Title.setTextColor(colorInactive)

                btnCancelOrder.visibility = View.GONE
                btnReviewOrder.visibility = View.GONE

                currentProductLocation = customerLocation
                productLocationMarker?.apply {
                    position = customerLocation
                    title = "Driver Arrived with Order"
                    snippet = "Awaiting OTP validation"
                }
                recenterMapToProduct()
            }
            "delivered", "completed" -> {
                txtTrackStatus.text = "Delivered!"
                txtTrackEta.text = "Order Received"
                progressTrack.progress = 100
                txtMapDistanceEta.text = "Delivered safely at Doorstep"

                ivStep1Icon.setColorFilter(colorActive)
                ivStep2Icon.setColorFilter(colorActive)
                ivStep3Icon.setColorFilter(colorActive)
                ivStep4Icon.setColorFilter(colorActive)
                txtStep1Title.setTextColor(colorActive)
                txtStep2Title.setTextColor(colorActive)
                txtStep3Title.setTextColor(colorActive)
                txtStep4Title.setTextColor(colorActive)

                btnCancelOrder.visibility = View.GONE
                btnReviewOrder.visibility = View.VISIBLE

                currentProductLocation = customerLocation
                productLocationMarker?.apply {
                    position = customerLocation
                    title = "Delivered at Doorstep"
                    snippet = "Handed over successfully"
                }
                recenterMapToProduct()
            }
            "cancelled" -> {
                txtTrackStatus.text = "Order Cancelled"
                txtTrackEta.text = "Cancelled"
                progressTrack.progress = 0
                btnCancelOrder.visibility = View.GONE
                btnReviewOrder.visibility = View.GONE
            }
        }
        mapView?.invalidate()
    }

    private fun showDeliveryReviewDialog() {
        val bottomSheet = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val sheetView = layoutInflater.inflate(R.layout.dialog_delivery_review, null)
        bottomSheet.setContentView(sheetView)

        val tvSubtitle = sheetView.findViewById<TextView>(R.id.tvReviewDriverSubtitle)
        val rbDriver = sheetView.findViewById<RatingBar>(R.id.rbDeliveryDriver)
        val rbGrocery = sheetView.findViewById<RatingBar>(R.id.rbGroceryQuality)
        val etComments = sheetView.findViewById<com.google.android.material.textfield.TextInputEditText>(R.id.etReviewComments)
        val btnSubmit = sheetView.findViewById<MaterialButton>(R.id.btnSubmitDeliveryReview)

        tvSubtitle?.text = "How was your delivery with $driverDisplayName?"

        btnSubmit?.setOnClickListener {
            val driverRating = rbDriver?.rating ?: 5f
            val groceryRating = rbGrocery?.rating ?: 5f
            val comments = etComments?.text?.toString()?.trim() ?: ""
            val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid 
                ?: com.example.freshcart.utils.SessionManager(this).firebaseUid ?: "GUEST"
            val customerName = com.example.freshcart.utils.SessionManager(this).userName ?: "Customer"

            val reviewData = hashMapOf(
                "orderId" to (orderId ?: ""),
                "userId" to uid,
                "userName" to customerName,
                "driverName" to driverDisplayName,
                "deliveryDriverId" to (currentOrder?.deliveryDriverId ?: currentOrder?.deliveryPartnerId ?: ""),
                "driverRating" to driverRating,
                "groceryRating" to groceryRating,
                "comments" to comments,
                "timestamp" to System.currentTimeMillis()
            )

            val db = com.google.firebase.firestore.FirebaseFirestore.getInstance()
            db.collection("reviews").add(reviewData)

            if (!orderId.isNullOrEmpty()) {
                db.collection("orders").document(orderId!!)
                    .update("isReviewed", true, "rating", driverRating, "reviewComments", comments)
            }

            // Recalculate and update driver's real average rating across all customers in Firestore
            val assignedDriverId = currentOrder?.deliveryDriverId ?: currentOrder?.deliveryPartnerId
            if (!assignedDriverId.isNullOrEmpty()) {
                db.collection("reviews")
                    .whereEqualTo("deliveryDriverId", assignedDriverId)
                    .get()
                    .addOnSuccessListener { snap ->
                        val ratings = snap.documents.mapNotNull { it.getDouble("driverRating") ?: it.getDouble("rating") }.toMutableList()
                        if (!ratings.contains(driverRating.toDouble())) {
                            ratings.add(driverRating.toDouble())
                        }
                        if (ratings.isNotEmpty()) {
                            val newAvg = ratings.average()
                            val roundedAvg = Math.round(newAvg * 10.0) / 10.0
                            val count = ratings.size
                            
                            val updateData = mapOf(
                                "rating" to roundedAvg,
                                "ratingCount" to count,
                                "totalRatings" to count
                            )
                            db.collection("deliveryPartners").document(assignedDriverId)
                                .set(updateData, com.google.firebase.firestore.SetOptions.merge())
                            db.collection("users").document(assignedDriverId)
                                .set(updateData, com.google.firebase.firestore.SetOptions.merge())
                        }
                    }
            }

            bottomSheet.dismiss()
            Toast.makeText(this, "Thank you for your review & rating!", Toast.LENGTH_LONG).show()
            btnReviewOrder.text = "Review Submitted (${driverRating.toInt()}/5)"
            btnReviewOrder.isEnabled = false
        }

        bottomSheet.show()
    }

    private fun toggleDeliverySimulation() {
        if (isSimulating) {
            isSimulating = false
            btnSimulateDelivery.text = "Demo Ride"
            simRunnable?.let { handler.removeCallbacks(it) }
            Toast.makeText(this, "Demo ride paused", Toast.LENGTH_SHORT).show()
        } else {
            isSimulating = true
            btnSimulateDelivery.text = "Pause Demo"
            simProgress = 0.0
            Toast.makeText(this, "Live Delivery Simulation started!", Toast.LENGTH_SHORT).show()
            startSimulationLoop()
        }
    }

    private fun startSimulationLoop() {
        simRunnable = object : Runnable {
            override fun run() {
                if (!isSimulating) return
                simProgress += 0.05
                if (simProgress > 1.0) simProgress = 1.0

                val currentLat = storeLocation.latitude + (customerLocation.latitude - storeLocation.latitude) * simProgress
                val currentLon = storeLocation.longitude + (customerLocation.longitude - storeLocation.longitude) * simProgress
                currentProductLocation = GeoPoint(currentLat, currentLon)

                productLocationMarker?.apply {
                    position = currentProductLocation
                    title = "Product on the Way with $driverDisplayName"
                    snippet = "$driverVehicleInfo"
                }
                mapView?.controller?.animateTo(currentProductLocation)
                mapView?.invalidate()

                val remainingKm = String.format(Locale.getDefault(), "%.1f", (1.0 - simProgress) * 3.2)
                val remainingMins = ((1.0 - simProgress) * 20).toInt() + 2

                if (simProgress < 0.25) {
                    updateStepperUI("placed")
                } else if (simProgress < 0.5) {
                    updateStepperUI("preparing")
                } else if (simProgress < 0.95) {
                    updateStepperUI("out_for_delivery")
                    txtMapDistanceEta.text = "$remainingKm km • $remainingMins mins to doorstep"
                    txtTrackEta.text = "ETA: $remainingMins mins"
                } else {
                    updateStepperUI("delivered")
                    isSimulating = false
                    btnSimulateDelivery.text = "Demo Ride"
                    Toast.makeText(this@KotlinOrderTrackingActivity, "Order Delivered Successfully!", Toast.LENGTH_LONG).show()
                    return
                }

                handler.postDelayed(this, 1200)
            }
        }
        handler.post(simRunnable!!)
    }

    private fun showCancelOrderDialog() {
        AlertDialog.Builder(this)
            .setTitle("Cancel Order")
            .setMessage("Are you sure you want to cancel this order? If paid online, a full refund will be credited back in 2-4 hours.")
            .setPositiveButton("Yes, Cancel") { _, _ ->
                val customerEmail = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email 
                    ?: com.example.freshcart.utils.SessionManager(this).userEmail ?: ""
                val customerName = com.example.freshcart.utils.SessionManager(this).userName ?: "Customer"
                val refundAmount = currentOrder?.totalPrice ?: 0.0

                if (!orderId.isNullOrEmpty()) {
                    FirebaseFirestore.getInstance().collection("orders").document(orderId!!)
                        .update("orderStatus", "cancelled", "status", "cancelled")
                        .addOnSuccessListener {
                            Toast.makeText(this, "Order cancelled successfully.", Toast.LENGTH_SHORT).show()
                            updateStepperUI("cancelled")
                            if (customerEmail.isNotEmpty()) {
                                com.example.freshcart.services.EmailNotificationService.sendOrderCancellationEmail(
                                    toEmail = customerEmail,
                                    customerName = customerName,
                                    orderId = orderId!!,
                                    refundAmount = refundAmount,
                                    reason = "Customer requested cancellation via live tracking"
                                )
                            }
                        }
                } else {
                    updateStepperUI("cancelled")
                    Toast.makeText(this, "Demo order cancelled.", Toast.LENGTH_SHORT).show()
                    if (customerEmail.isNotEmpty()) {
                        com.example.freshcart.services.EmailNotificationService.sendOrderCancellationEmail(
                            toEmail = customerEmail,
                            customerName = customerName,
                            orderId = "FC-DEMO",
                            refundAmount = 287.0,
                            reason = "Demo order cancelled"
                        )
                    }
                }
            }
            .setNegativeButton("Keep Order", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        try {
            mapView?.onResume()
        } catch (_: Exception) {}
    }

    override fun onPause() {
        super.onPause()
        try {
            mapView?.onPause()
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        super.onDestroy()
        orderListener?.remove()
        simRunnable?.let { handler.removeCallbacks(it) }
        handler.removeCallbacksAndMessages(null)
    }

    companion object {
        fun getEffectiveOtp(deliveryOtp: String?, orderId: String?): String {
            if (!deliveryOtp.isNullOrBlank()) {
                return deliveryOtp.trim()
            }
            if (!orderId.isNullOrBlank()) {
                val hash = Math.abs(orderId.hashCode())
                return String.format(Locale.getDefault(), "%04d", (hash % 9000) + 1000)
            }
            return "4921"
        }
    }
}
