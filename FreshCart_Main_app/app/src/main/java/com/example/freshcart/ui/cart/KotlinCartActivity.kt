package com.example.freshcart.ui.cart

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.adapters.FirebaseCartAdapter
import com.example.freshcart.adapters.OrderHistoryAdapter
import com.example.freshcart.models.Order
import com.example.freshcart.models.Product
import com.example.freshcart.repository.KotlinOrderRepository
import com.example.freshcart.ui.catalog.KotlinProductDetailsActivity
import com.example.freshcart.utils.FeeCalculator
import com.example.freshcart.utils.FirebaseCartManager
import com.example.freshcart.utils.FirebaseCartManager.FirebaseCartItem
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.utils.UniversalBottomNavManager
import com.example.freshcart.activities.HomeActivity
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration

class KotlinCartActivity : AppCompatActivity(), FirebaseCartAdapter.CartInteractionListener {

    // Views
    private lateinit var tabCart: LinearLayout
    private lateinit var tabOrders: LinearLayout
    private lateinit var tabCartIndicator: View
    private lateinit var tabOrdersIndicator: View
    private lateinit var txtTabCart: TextView
    private lateinit var txtTabOrders: TextView

    private lateinit var layoutEmptyCart: View
    private lateinit var scrollCartContent: View
    private lateinit var layoutBottomBar: MaterialCardView
    private lateinit var layoutSavedForLater: View
    private lateinit var rvCartItems: RecyclerView
    private lateinit var rvSavedItems: RecyclerView
    private lateinit var layoutActiveCartHeader: View
    private lateinit var layoutCoupons: View
    private lateinit var layoutOrderSummary: View

    // Orders tab views
    private lateinit var rvMyOrders: RecyclerView
    private lateinit var layoutEmptyOrders: View
    private lateinit var progressOrders: ProgressBar

    // Summary
    private lateinit var txtItemCountHeader: TextView
    private lateinit var txtSubtotal: TextView
    private lateinit var txtDelivery: TextView
    private lateinit var txtDiscount: TextView
    private lateinit var txtOrderTotal: TextView
    private lateinit var txtBottomTotal: TextView
    private lateinit var txtCouponStatus: TextView
    private lateinit var txtFreeDeliveryBar: TextView
    private lateinit var tvSavingsLabel: TextView
    private lateinit var etCoupon: EditText

    private val cartList = mutableListOf<FirebaseCartItem>()
    private val savedList = mutableListOf<FirebaseCartItem>()
    private lateinit var cartAdapter: FirebaseCartAdapter
    private lateinit var savedAdapter: FirebaseCartAdapter

    private val orderList = mutableListOf<Order>()
    private lateinit var orderAdapter: OrderHistoryAdapter

    private var cartListener: ListenerRegistration? = null
    private var savedListener: ListenerRegistration? = null

    private var isCouponApplied = false
    private var discountPercentage = 0.0
    private var appliedCouponCode = ""
    private var isCartTabActive = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_cart)

        // Setup universal bottom nav AFTER setContentView so views exist
        val navManager = UniversalBottomNavManager(this, SessionManager(this))
        navManager.setupBottomNav()
        navManager.updateActiveTab(2)

        findViewById<android.view.View>(R.id.btnHeaderCart)?.setOnClickListener {
            com.example.freshcart.utils.NavigationUtils.openCartTab(this)
        }

        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.decorView.systemUiVisibility = android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR

        val header = findViewById<android.view.View>(R.id.layoutHeader)
        if (header != null) {
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(header) { v, insets ->
                val systemBars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                val density = resources.displayMetrics.density
                val ph = (16 * density).toInt()
                val pt = (14 * density).toInt()
                val pb = (16 * density).toInt()
                v.setPadding(ph, systemBars.top + pt, ph, pb)
                insets
            }
        }

        initViews()
        restorePersistedCoupon()
        setupRecyclerViews()
        setupListeners()
        attachCartListeners()
    }

    private fun restorePersistedCoupon() {
        val session = SessionManager(this)
        if (session.hasAppliedCoupon()) {
            val code = session.appliedCouponCode
            val discount = session.appliedCouponDiscount
            if (code.isNotEmpty()) {
                isCouponApplied = true
                discountPercentage = discount
                appliedCouponCode = code
                etCoupon.setText(code)
                txtCouponStatus.text = "$code applied (${(discount * 100).toInt()}% OFF)"
                txtCouponStatus.setTextColor(0xFF16A34A.toInt())
            }
        }
    }

    private fun initViews() {
        // Tabs
        tabCart = findViewById(R.id.tabCart)
        tabOrders = findViewById(R.id.tabOrders)
        tabCartIndicator = findViewById(R.id.tabCartIndicator)
        tabOrdersIndicator = findViewById(R.id.tabOrdersIndicator)
        txtTabCart = findViewById(R.id.txtTabCart)
        txtTabOrders = findViewById(R.id.txtTabOrders)

        // Cart
        layoutEmptyCart = findViewById(R.id.layoutEmptyCart)
        scrollCartContent = findViewById(R.id.scrollCartContent)
        layoutBottomBar = findViewById(R.id.layoutBottomBar)
        layoutSavedForLater = findViewById(R.id.layoutSavedForLater)
        rvCartItems = findViewById(R.id.rvCartItems)
        rvSavedItems = findViewById(R.id.rvSavedItems)
        layoutActiveCartHeader = findViewById(R.id.layoutActiveCartHeader)
        layoutCoupons = findViewById(R.id.layoutCoupons)
        layoutOrderSummary = findViewById(R.id.layoutOrderSummary)

        // Orders
        rvMyOrders = findViewById(R.id.rvMyOrders)
        layoutEmptyOrders = findViewById(R.id.layoutEmptyOrders)
        progressOrders = findViewById(R.id.progressOrders)

        // Summary
        txtItemCountHeader = findViewById(R.id.txtItemCountHeader)
        txtSubtotal = findViewById(R.id.txtSubtotal)
        txtDelivery = findViewById(R.id.txtDelivery)
        txtDiscount = findViewById(R.id.txtDiscount)
        txtOrderTotal = findViewById(R.id.txtOrderTotal)
        txtBottomTotal = findViewById(R.id.txtBottomTotal)
        txtCouponStatus = findViewById(R.id.txtCouponStatus)
        txtFreeDeliveryBar = findViewById(R.id.txtFreeDeliveryBar)
        tvSavingsLabel = findViewById(R.id.tvSavingsLabel)
        etCoupon = findViewById(R.id.etCoupon)
    }

    private fun setupRecyclerViews() {
        rvCartItems.layoutManager = LinearLayoutManager(this)
        cartAdapter = FirebaseCartAdapter(cartList, this, false)
        rvCartItems.adapter = cartAdapter

        rvSavedItems.layoutManager = LinearLayoutManager(this)
        savedAdapter = FirebaseCartAdapter(savedList, this, true)
        rvSavedItems.adapter = savedAdapter

        rvMyOrders.layoutManager = LinearLayoutManager(this)
        orderAdapter = OrderHistoryAdapter(orderList, null)
        rvMyOrders.adapter = orderAdapter
    }

    private fun setupListeners() {
        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<View>(R.id.btnShopNow).setOnClickListener { finish() }

        // Tab switching
        tabCart.setOnClickListener { switchToCartTab() }
        tabOrders.setOnClickListener { switchToOrdersTab() }

        // Coupon
        findViewById<View>(R.id.btnApplyCoupon).setOnClickListener {
            val code = etCoupon.text.toString().trim().uppercase()
            if (code.isEmpty()) {
                Toast.makeText(this, "Please enter a coupon code", Toast.LENGTH_SHORT).show()
            } else {
                applyCoupon(code)
            }
        }

        // Checkout
        findViewById<View>(R.id.btnCheckout).setOnClickListener {
            if (cartList.isEmpty()) {
                Toast.makeText(this, "Your cart is empty", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            FirebaseCartManager.cleanseOutOfStockItems(this) { movedList ->
                if (movedList.isNotEmpty()) {
                    Toast.makeText(this, "${movedList.joinToString(", ")} moved to Saved for Later (Out of Stock)", Toast.LENGTH_LONG).show()
                }

                val activeInStockItems = cartList.filter { it.inStock && it.stockQuantity > 0 && !movedList.contains(it.productName) }
                if (activeInStockItems.isEmpty()) {
                    Toast.makeText(this, "All items in your cart are currently out of stock and were moved to Saved for Later.", Toast.LENGTH_LONG).show()
                    return@cleanseOutOfStockItems
                }

                val subtotal = activeInStockItems.sumOf { it.unitPrice * it.quantity }
                val isElite = SessionManager(this).isElite
                val delivery = FeeCalculator.calculateDeliveryFee(subtotal, isElite)
                val discount = subtotal * discountPercentage
                val total = subtotal + delivery - discount

                val intent = Intent(this, KotlinCheckoutActivity::class.java).apply {
                    putExtra("subtotal", subtotal)
                    putExtra("delivery", delivery)
                    putExtra("discount", discount)
                    putExtra("total", total)
                    putExtra("appliedCoupon", appliedCouponCode)
                    putExtra("couponDiscountPercent", discountPercentage)
                }
                startActivity(intent)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        restorePersistedCoupon()
    }

    // Tab Switching

    private fun switchToCartTab() {
        isCartTabActive = true

        // Update tab UI
        tabCartIndicator.visibility = View.VISIBLE
        tabOrdersIndicator.visibility = View.INVISIBLE
        txtTabCart.setTextColor(ContextCompat.getColor(this, R.color.primary_green))
        txtTabOrders.setTextColor(ContextCompat.getColor(this, R.color.text_gray))

        // Show/hide content
        rvMyOrders.visibility = View.GONE
        layoutEmptyOrders.visibility = View.GONE
        layoutBottomBar.visibility = if (cartList.isNotEmpty()) View.VISIBLE else View.GONE

        updateCartVisibility()
    }

    private fun switchToOrdersTab() {
        isCartTabActive = false

        // Update tab UI
        tabOrdersIndicator.visibility = View.VISIBLE
        tabCartIndicator.visibility = View.INVISIBLE
        txtTabOrders.setTextColor(ContextCompat.getColor(this, R.color.primary_green))
        txtTabCart.setTextColor(ContextCompat.getColor(this, R.color.text_gray))

        // Hide cart content
        scrollCartContent.visibility = View.GONE
        layoutEmptyCart.visibility = View.GONE
        layoutBottomBar.visibility = View.GONE

        // Show orders
        rvMyOrders.visibility = View.VISIBLE
        loadOrders()
    }

    private fun loadOrders() {
        progressOrders.visibility = View.VISIBLE
        layoutEmptyOrders.visibility = View.GONE

        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: SessionManager(this).firebaseUid

        if (uid.isNullOrEmpty()) {
            progressOrders.visibility = View.GONE
            layoutEmptyOrders.visibility = View.VISIBLE
            return
        }

        KotlinOrderRepository.getOrdersByCustomer(uid,
            { orders ->
                progressOrders.visibility = View.GONE
                orderList.clear()
                if (orders.isNotEmpty()) {
                    orderList.addAll(orders)
                    rvMyOrders.visibility = View.VISIBLE
                    layoutEmptyOrders.visibility = View.GONE
                } else {
                    rvMyOrders.visibility = View.GONE
                    layoutEmptyOrders.visibility = View.VISIBLE
                }
                orderAdapter.notifyDataSetChanged()
            },
            { _ ->
                progressOrders.visibility = View.GONE
                layoutEmptyOrders.visibility = View.VISIBLE
            }
        )
    }

    // Firebase Cart Listeners

    private fun attachCartListeners() {
        FirebaseCartManager.cleanseOutOfStockItems(this)
        cartListener = FirebaseCartManager.listenToCart(savedOnly = false, context = this) { items ->
            cartList.clear()
            cartList.addAll(items)
            cartAdapter.notifyDataSetChanged()
            if (isCartTabActive) updateBillingSummary()
        }
        savedListener = FirebaseCartManager.listenToCart(savedOnly = true, context = this) { items ->
            savedList.clear()
            savedList.addAll(items)
            savedAdapter.notifyDataSetChanged()
            if (isCartTabActive) {
                updateCartVisibility()
                updateBillingSummary()
            }
        }
    }

    // Cart UI Updates

    private fun updateCartVisibility() {
        if (!isCartTabActive) return
        if (cartList.isEmpty() && savedList.isEmpty()) {
            layoutEmptyCart.visibility = View.VISIBLE
            scrollCartContent.visibility = View.GONE
            layoutBottomBar.visibility = View.GONE
        } else {
            layoutEmptyCart.visibility = View.GONE
            scrollCartContent.visibility = View.VISIBLE
            layoutBottomBar.visibility = if (cartList.isEmpty()) View.GONE else View.VISIBLE

            val hasActiveItems = cartList.isNotEmpty()
            layoutActiveCartHeader.visibility = if (hasActiveItems) View.VISIBLE else View.GONE
            layoutCoupons.visibility = if (hasActiveItems) View.VISIBLE else View.GONE
            layoutOrderSummary.visibility = if (hasActiveItems) View.VISIBLE else View.GONE
            rvCartItems.visibility = if (hasActiveItems) View.VISIBLE else View.GONE

            layoutSavedForLater.visibility = if (savedList.isNotEmpty()) View.VISIBLE else View.GONE
        }
    }

    private fun updateBillingSummary() {
        updateCartVisibility()
        if (cartList.isEmpty()) {
            txtItemCountHeader.text = if (savedList.isNotEmpty()) "${savedList.size} Saved" else "0 Items"
            txtFreeDeliveryBar.visibility = View.GONE
            return
        }

        val itemCount = cartList.sumOf { it.quantity }
        txtItemCountHeader.text = "$itemCount ${if (itemCount == 1) "Item" else "Items"}"
        layoutSavedForLater.visibility = if (savedList.isEmpty()) View.GONE else View.VISIBLE

        val subtotal = calculateBasketValue()
        val isElite = SessionManager(this).isElite
        val delivery = FeeCalculator.calculateDeliveryFee(subtotal, isElite)
        val discount = subtotal * discountPercentage
        val total = subtotal + delivery - discount

        txtSubtotal.text = "₹${subtotal.toInt()}"
        txtDelivery.text = if (delivery == 0.0) "FREE" else "₹${delivery.toInt()}"
        txtDiscount.text = "-₹${discount.toInt()}"
        txtOrderTotal.text = "₹${total.toInt()}"
        txtBottomTotal.text = "₹${total.toInt()}"

        // Free delivery bar
        if (subtotal < FeeCalculator.FREE_DELIVERY_THRESHOLD && !isElite) {
            val remaining = (FeeCalculator.FREE_DELIVERY_THRESHOLD - subtotal).toInt()
            txtFreeDeliveryBar.text = "Add ₹$remaining more for FREE delivery!"
            txtFreeDeliveryBar.visibility = View.VISIBLE
        } else {
            txtFreeDeliveryBar.text = "You've got FREE delivery!"
            txtFreeDeliveryBar.visibility = View.VISIBLE
        }

        // Savings label
        if (discount > 0) {
            tvSavingsLabel.text = "You're saving ₹${discount.toInt()}!"
            tvSavingsLabel.visibility = View.VISIBLE
        } else {
            tvSavingsLabel.visibility = View.GONE
        }
    }

    private fun calculateBasketValue(): Double = cartList.sumOf { it.unitPrice * it.quantity }

    // Coupon

    private fun applyCoupon(code: String) {
        val uppercaseCode = code.trim().uppercase()
        val session = SessionManager(this)
        val subtotal = calculateBasketValue()

        com.google.firebase.firestore.FirebaseFirestore.getInstance()
            .collection("coupons")
            .whereEqualTo("code", uppercaseCode)
            .get()
            .addOnSuccessListener { snapshots ->
                val coupon = snapshots?.documents?.firstOrNull()?.toObject(com.example.freshcart.models.Coupon::class.java)
                if (coupon != null) {
                    processCouponValidation(coupon, uppercaseCode, subtotal, session)
                } else {
                    // Fallback to checking document ID
                    com.google.firebase.firestore.FirebaseFirestore.getInstance()
                        .collection("coupons")
                        .document(uppercaseCode)
                        .get()
                        .addOnSuccessListener { doc ->
                            val docCoupon = if (doc.exists()) doc.toObject(com.example.freshcart.models.Coupon::class.java) else null
                            if (docCoupon != null) {
                                processCouponValidation(docCoupon, uppercaseCode, subtotal, session)
                            } else {
                                handleInvalidCoupon(session, "Invalid coupon code")
                            }
                        }
                        .addOnFailureListener {
                            handleInvalidCoupon(session, "Invalid coupon code")
                        }
                }
            }
            .addOnFailureListener {
                handleInvalidCoupon(session, "Could not verify coupon. Check connection.")
            }
    }

    private fun processCouponValidation(coupon: com.example.freshcart.models.Coupon, code: String, subtotal: Double, session: SessionManager) {
        if (!coupon.active) {
            handleInvalidCoupon(session, "Coupon '$code' is currently inactive or disabled")
            return
        }

        if (coupon.minOrderValue > 0 && subtotal < coupon.minOrderValue) {
            handleInvalidCoupon(session, "Coupon '$code' requires minimum order of ₹${coupon.minOrderValue.toInt()}")
            return
        }

        val (_, discountFraction) = coupon.calculateDiscount(subtotal)
        isCouponApplied = true
        discountPercentage = discountFraction
        appliedCouponCode = code
        session.saveAppliedCoupon(code, discountPercentage)

        val discountMsg = if ("FLAT".equals(coupon.discountType, ignoreCase = true)) {
            "₹${coupon.discountValue.toInt()} OFF"
        } else {
            "${coupon.discountValue.toInt()}% OFF"
        }
        txtCouponStatus.text = "$code applied — $discountMsg!"
        txtCouponStatus.setTextColor(0xFF16A34A.toInt())
        Toast.makeText(this, "Coupon Applied: $discountMsg", Toast.LENGTH_SHORT).show()
        updateBillingSummary()
    }

    private fun handleInvalidCoupon(session: SessionManager, message: String) {
        isCouponApplied = false
        discountPercentage = 0.0
        appliedCouponCode = ""
        session.clearAppliedCoupon()
        txtCouponStatus.text = message
        txtCouponStatus.setTextColor(0xFFEF4444.toInt())
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        updateBillingSummary()
    }

    // FirebaseCartAdapter.CartInteractionListener

    override fun onProductClicked(item: FirebaseCartItem) {
        val product = Product().apply {
            productId = item.productId
            id = item.productId
            setProductName(item.productName)
            setName(item.productName)
            setUnitPrice(item.unitPrice)
            setPrice(item.unitPrice)
            setUnit(item.unit)
            setCustomImageUrl(item.customImageUrl)
            setCategory(item.category)
        }
        val intent = Intent(this, KotlinProductDetailsActivity::class.java).apply {
            putExtra("product", product)
            putExtra("productId", item.productId)
        }
        startActivity(intent)
    }

    override fun onQuantityChanged(item: FirebaseCartItem, newQuantity: Int) {
        if (newQuantity <= 0) {
            showRemoveConfirmationDialog(item, isSaved = false)
            return
        }
        FirebaseCartManager.updateQuantity(item.productId, newQuantity, context = this)
    }

    override fun onSaveForLater(item: FirebaseCartItem) {
        FirebaseCartManager.toggleSaved(item.productId, true, context = this) {
            Toast.makeText(this, "${item.productName} saved for later", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onRemoveItem(item: FirebaseCartItem) {
        showRemoveConfirmationDialog(item, isSaved = false)
    }

    override fun onMoveToCart(item: FirebaseCartItem) {
        com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("products").document(item.productId).get()
            .addOnSuccessListener { doc ->
                val liveStock = if (doc.exists()) {
                    doc.getLong("stockQuantity")?.toInt() ?: doc.getLong("stock")?.toInt() ?: 0
                } else {
                    item.stockQuantity
                }
                val isActive = if (doc.exists()) {
                    doc.getBoolean("isActive") ?: doc.getBoolean("inStock") ?: true
                } else {
                    item.isActive
                }
                if (!isActive || liveStock <= 0) {
                    Toast.makeText(this, "Cannot move to cart: '${item.productName}' is currently out of stock. It will be available once restocked.", Toast.LENGTH_LONG).show()
                } else {
                    FirebaseCartManager.toggleSaved(item.productId, false, context = this) {
                        Toast.makeText(this, "${item.productName} moved to cart", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .addOnFailureListener {
                if (!item.inStock || item.stockQuantity <= 0) {
                    Toast.makeText(this, "Cannot move to cart: '${item.productName}' is out of stock.", Toast.LENGTH_SHORT).show()
                } else {
                    FirebaseCartManager.toggleSaved(item.productId, false, context = this) {
                        Toast.makeText(this, "${item.productName} moved to cart", Toast.LENGTH_SHORT).show()
                    }
                }
            }
    }

    override fun onRemoveSaved(item: FirebaseCartItem) {
        showRemoveConfirmationDialog(item, isSaved = true)
    }

    private fun showRemoveConfirmationDialog(item: FirebaseCartItem, isSaved: Boolean) {
        val target = if (isSaved) "Saved for Later" else "Cart"
        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("Remove Product")
            .setMessage("Are you sure you want to remove \"${item.productName}\" from your $target?")
            .setPositiveButton("Remove") { _, _ ->
                FirebaseCartManager.removeFromCart(item.productId, context = this) {
                    Toast.makeText(this, "${item.productName} removed from $target", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        cartListener?.remove()
        savedListener?.remove()
    }
}

