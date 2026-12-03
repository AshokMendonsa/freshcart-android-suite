package com.example.freshcart.ui.cart

import android.content.Intent
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.adapters.FirebaseCartAdapter
import com.example.freshcart.models.Product
import com.example.freshcart.ui.catalog.KotlinProductDetailsActivity
import com.example.freshcart.utils.FeeCalculator
import com.example.freshcart.utils.FirebaseCartManager
import com.example.freshcart.utils.FirebaseCartManager.FirebaseCartItem
import com.example.freshcart.utils.SessionManager
import com.google.android.material.card.MaterialCardView
import com.google.firebase.firestore.ListenerRegistration

/**
 * Concept 1 Glassmorphism Bento Cart Tab Manager.
 * Manages active cart items, saved for later, coupon applications,
 * live subtotal calculations, and checkout routing.
 */
class CartTabManager(
    private val rootView: View,
    private val activity: AppCompatActivity
) : FirebaseCartAdapter.CartInteractionListener {

    private var isSetup = false

    // Cart Layout Views
    private lateinit var layoutEmptyCart: View
    private lateinit var scrollCartContent: View
    private lateinit var layoutBottomBar: MaterialCardView
    private lateinit var layoutSavedForLater: View
    private lateinit var rvCartItems: RecyclerView
    private lateinit var rvSavedItems: RecyclerView

    // Summary Views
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

    private var cartListener: ListenerRegistration? = null
    private var savedListener: ListenerRegistration? = null

    private var isCouponApplied = false
    private var discountPercentage = 0.0
    private var appliedCouponCode = ""

    fun setupIfNeeded() {
        if (isSetup) return
        isSetup = true

        initViews()
        restorePersistedCoupon()
        setupRecyclerViews()
        setupListeners()
        attachCartListeners()
    }

    private fun restorePersistedCoupon() {
        val session = SessionManager(activity)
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
        val isLoggedIn = com.example.freshcart.firebase.FirebaseManager.getInstance().isLoggedIn
        rootView.findViewById<View>(R.id.btnCartSignIn)?.apply {
            visibility = if (isLoggedIn) View.GONE else View.VISIBLE
            setOnClickListener {
                activity.startActivity(Intent(activity, com.example.freshcart.activities.LoginActivity::class.java))
            }
        }

        // Cart Containers
        layoutEmptyCart = rootView.findViewById(R.id.layoutEmptyCart)
        scrollCartContent = rootView.findViewById(R.id.scrollCartContent)
        layoutBottomBar = rootView.findViewById(R.id.layoutBottomBar)
        layoutSavedForLater = rootView.findViewById(R.id.layoutSavedForLater)
        rvCartItems = rootView.findViewById(R.id.rvCartItems)
        rvSavedItems = rootView.findViewById(R.id.rvSavedItems)

        // Summary
        txtItemCountHeader = rootView.findViewById(R.id.txtItemCountHeader)
        txtSubtotal = rootView.findViewById(R.id.txtSubtotal)
        txtDelivery = rootView.findViewById(R.id.txtDelivery)
        txtDiscount = rootView.findViewById(R.id.txtDiscount)
        txtOrderTotal = rootView.findViewById(R.id.txtOrderTotal)
        txtBottomTotal = rootView.findViewById(R.id.txtBottomTotal)
        txtCouponStatus = rootView.findViewById(R.id.txtCouponStatus)
        txtFreeDeliveryBar = rootView.findViewById(R.id.txtFreeDeliveryBar)
        tvSavingsLabel = rootView.findViewById(R.id.tvSavingsLabel)
        etCoupon = rootView.findViewById(R.id.etCoupon)
    }

    private fun setupRecyclerViews() {
        rvCartItems.layoutManager = LinearLayoutManager(activity)
        cartAdapter = FirebaseCartAdapter(cartList, this, false)
        rvCartItems.adapter = cartAdapter

        rvSavedItems.layoutManager = LinearLayoutManager(activity)
        savedAdapter = FirebaseCartAdapter(savedList, this, true)
        rvSavedItems.adapter = savedAdapter
    }

    private fun setupListeners() {
        rootView.findViewById<ImageView>(R.id.btnBack)?.visibility = View.GONE

        // Coupon Apply
        rootView.findViewById<View>(R.id.btnApplyCoupon).setOnClickListener {
            val code = etCoupon.text.toString().trim().uppercase()
            if (code.isEmpty()) {
                Toast.makeText(activity, "Please enter a coupon code", Toast.LENGTH_SHORT).show()
            } else {
                applyCoupon(code)
            }
        }

        // Clear all
        rootView.findViewById<View>(R.id.btnClearAll)?.setOnClickListener {
            if (cartList.isEmpty()) return@setOnClickListener
            AlertDialog.Builder(activity)
                .setTitle("Clear Cart")
                .setMessage("Are you sure you want to remove all items from your cart?")
                .setPositiveButton("Clear") { _, _ ->
                    FirebaseCartManager.clearCart(activity) { success ->
                        if (success) {
                            Toast.makeText(activity, "Cart cleared", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        // Shop Now
        rootView.findViewById<View>(R.id.btnShopNow)?.setOnClickListener {
            if (activity is com.example.freshcart.activities.HomeActivity) {
                (activity as? com.example.freshcart.activities.HomeActivity)?.switchTab(0)
            }
        }

        // Checkout
        rootView.findViewById<View>(R.id.btnCheckout).setOnClickListener {
            if (cartList.isEmpty()) {
                Toast.makeText(activity, "Your cart is empty", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            FirebaseCartManager.cleanseOutOfStockItems(activity) { movedList ->
                if (movedList.isNotEmpty()) {
                    Toast.makeText(activity, "${movedList.joinToString(", ")} moved to Saved for Later (Out of Stock)", Toast.LENGTH_LONG).show()
                }

                val activeInStockItems = cartList.filter { it.inStock && it.stockQuantity > 0 && !movedList.contains(it.productName) }
                if (activeInStockItems.isEmpty()) {
                    Toast.makeText(activity, "All items in your cart are currently out of stock and were moved to Saved for Later.", Toast.LENGTH_LONG).show()
                    return@cleanseOutOfStockItems
                }

                val subtotal = activeInStockItems.sumOf { it.unitPrice * it.quantity }
                val isElite = SessionManager(activity).isElite
                val delivery = FeeCalculator.calculateDeliveryFee(subtotal, isElite)
                val discount = subtotal * discountPercentage
                val total = subtotal + delivery - discount

                val intent = Intent(activity, KotlinCheckoutActivity::class.java).apply {
                    putExtra("subtotal", subtotal)
                    putExtra("delivery", delivery)
                    putExtra("discount", discount)
                    putExtra("total", total)
                    putExtra("appliedCoupon", appliedCouponCode)
                    putExtra("couponDiscountPercent", discountPercentage)
                }
                activity.startActivity(intent)
            }
        }
    }

    // Firebase Cart Listeners

    private fun attachCartListeners() {
        FirebaseCartManager.cleanseOutOfStockItems(activity)
        cartListener = FirebaseCartManager.listenToCart(savedOnly = false, context = activity) { items ->
            cartList.clear()
            cartList.addAll(items)
            cartAdapter.notifyDataSetChanged()
            updateBillingSummary()
        }
        savedListener = FirebaseCartManager.listenToCart(savedOnly = true, context = activity) { items ->
            savedList.clear()
            savedList.addAll(items)
            savedAdapter.notifyDataSetChanged()
            updateCartVisibility()
            updateBillingSummary()
        }
    }

    // Cart UI & Billing Updates

    private fun updateCartVisibility() {
        if (cartList.isEmpty() && savedList.isEmpty()) {
            layoutEmptyCart.visibility = View.VISIBLE
            scrollCartContent.visibility = View.GONE
            layoutBottomBar.visibility = View.GONE
        } else {
            layoutEmptyCart.visibility = View.GONE
            scrollCartContent.visibility = View.VISIBLE
            layoutBottomBar.visibility = if (cartList.isEmpty()) View.GONE else View.VISIBLE

            val hasActiveItems = cartList.isNotEmpty()
            rvCartItems.visibility = if (hasActiveItems) View.VISIBLE else View.GONE
            rootView.findViewById<View>(R.id.layoutCartHeader)?.visibility = if (hasActiveItems) View.VISIBLE else View.GONE
            rootView.findViewById<View>(R.id.layoutCouponsCard)?.visibility = if (hasActiveItems) View.VISIBLE else View.GONE
            rootView.findViewById<View>(R.id.layoutOrderSummaryCard)?.visibility = if (hasActiveItems) View.VISIBLE else View.GONE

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
        val isElite = SessionManager(activity).isElite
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
            txtFreeDeliveryBar.text = "You've unlocked FREE delivery!"
            txtFreeDeliveryBar.visibility = View.VISIBLE
        }

        // Savings label
        if (discount > 0) {
            tvSavingsLabel.text = "You're saving ₹${discount.toInt()} on this order!"
            tvSavingsLabel.visibility = View.VISIBLE
        } else {
            tvSavingsLabel.visibility = View.GONE
        }
    }

    private fun calculateBasketValue(): Double = cartList.sumOf { it.unitPrice * it.quantity }

    // Coupon Management

    private fun applyCoupon(code: String) {
        val uppercaseCode = code.trim().uppercase()
        val session = SessionManager(activity)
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
        Toast.makeText(activity, "Coupon Applied: $discountMsg", Toast.LENGTH_SHORT).show()
        updateBillingSummary()
    }

    private fun handleInvalidCoupon(session: SessionManager, message: String) {
        isCouponApplied = false
        discountPercentage = 0.0
        appliedCouponCode = ""
        session.clearAppliedCoupon()
        txtCouponStatus.text = message
        txtCouponStatus.setTextColor(0xFFEF4444.toInt())
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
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
        val intent = Intent(activity, KotlinProductDetailsActivity::class.java).apply {
            putExtra("product", product)
            putExtra("productId", item.productId)
        }
        activity.startActivity(intent)
    }

    override fun onQuantityChanged(item: FirebaseCartItem, newQuantity: Int) {
        if (newQuantity <= 0) {
            showRemoveConfirmationDialog(item, isSaved = false)
            return
        }
        FirebaseCartManager.updateQuantity(item.productId, newQuantity, context = activity)
    }

    override fun onSaveForLater(item: FirebaseCartItem) {
        FirebaseCartManager.toggleSaved(item.productId, true, context = activity) {
            Toast.makeText(activity, "${item.productName} saved for later", Toast.LENGTH_SHORT).show()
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
                    Toast.makeText(activity, "Cannot move to cart: '${item.productName}' is currently out of stock. It will be available once restocked.", Toast.LENGTH_LONG).show()
                } else {
                    FirebaseCartManager.toggleSaved(item.productId, false, context = activity) {
                        Toast.makeText(activity, "${item.productName} moved to cart", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .addOnFailureListener {
                if (!item.inStock || item.stockQuantity <= 0) {
                    Toast.makeText(activity, "Cannot move to cart: '${item.productName}' is out of stock.", Toast.LENGTH_SHORT).show()
                } else {
                    FirebaseCartManager.toggleSaved(item.productId, false, context = activity) {
                        Toast.makeText(activity, "${item.productName} moved to cart", Toast.LENGTH_SHORT).show()
                    }
                }
            }
    }

    override fun onRemoveSaved(item: FirebaseCartItem) {
        showRemoveConfirmationDialog(item, isSaved = true)
    }

    private fun showRemoveConfirmationDialog(item: FirebaseCartItem, isSaved: Boolean) {
        val target = if (isSaved) "Saved for Later" else "Cart"
        com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
            .setTitle("Remove Product")
            .setMessage("Are you sure you want to remove \"${item.productName}\" from your $target?")
            .setPositiveButton("Remove") { _, _ ->
                FirebaseCartManager.removeFromCart(item.productId, context = activity) {
                    Toast.makeText(activity, "${item.productName} removed from $target", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun destroy() {
        cartListener?.remove()
        savedListener?.remove()
    }
}

