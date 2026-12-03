package com.example.freshcart.ui.catalog

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.example.freshcart.R
import com.example.freshcart.adapters.RecommendedAdapter
import com.example.freshcart.ui.catalog.ReviewAdapter
import com.example.freshcart.ui.catalog.ReviewBottomSheet
import com.example.freshcart.firebase.ProductRepository
import com.example.freshcart.firebase.UserRepository
import com.example.freshcart.models.Product
import com.example.freshcart.models.Review
import com.example.freshcart.utils.CartManager
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.utils.WishlistManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query

class KotlinProductDetailsActivity : AppCompatActivity() {

    private lateinit var imgProduct: ImageView
    private lateinit var txtTitle: TextView
    private lateinit var txtPrice: TextView
    private lateinit var txtBottomPrice: TextView
    private lateinit var txtUnit: TextView
    private lateinit var txtDescription: TextView
    private var txtAvailableQty: TextView? = null
    private lateinit var btnAddToCart: com.google.android.material.button.MaterialButton
    private lateinit var btnBuyNow: com.google.android.material.button.MaterialButton
    private lateinit var rvProductReviews: RecyclerView
    private lateinit var btnWriteReview: TextView
    
    private lateinit var btnDetailsWishlist: ImageView
    
    private val reviewList = mutableListOf<Review>()
    private lateinit var reviewAdapter: ReviewAdapter
    private lateinit var recyclerRecommended: RecyclerView
    private lateinit var recommendedAdapter: RecommendedAdapter

    private var currentProduct: Product? = null
    private var listenerRegistration: ListenerRegistration? = null
    private var cartBadgeListener: ListenerRegistration? = null
    private var isWishlisted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_product_details)
        findViewById<android.view.View>(R.id.btnHeaderCart)?.setOnClickListener {
            com.example.freshcart.utils.NavigationUtils.openCartTab(this)
        }
        com.example.freshcart.utils.FirebaseCartManager.init(this)

        com.example.freshcart.utils.WindowUtils.setLightStatusBar(this)

        val root = findViewById<android.view.View>(android.R.id.content)
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val systemBars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            val btnBack = findViewById<android.view.View>(R.id.btnDetailsBack)
            val actions = findViewById<android.view.View>(R.id.llTopRightActions)
            btnBack?.let {
                val lp = it.layoutParams as android.view.ViewGroup.MarginLayoutParams
                lp.topMargin = systemBars.top + (16 * resources.displayMetrics.density).toInt()
                it.layoutParams = lp
            }
            actions?.let {
                val lp = it.layoutParams as android.view.ViewGroup.MarginLayoutParams
                lp.topMargin = systemBars.top + (16 * resources.displayMetrics.density).toInt()
                it.layoutParams = lp
            }
            insets
        }

        initializeViews()

        val productFromIntent: Product? = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            intent.getSerializableExtra("product", Product::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getSerializableExtra("product") as? Product
        }
        var productId = intent.getStringExtra("productId")
            ?: intent.getStringExtra("product_id")
            ?: intent.getStringExtra("PRODUCT_ID")
            ?: intent.getStringExtra("id")
            ?: productFromIntent?.productId

        if (Intent.ACTION_VIEW == intent.action && intent.data != null) {
            val uri = intent.data
            if (uri?.scheme == "freshcart" && uri.host == "product") {
                productId = uri.lastPathSegment
            }
        }

        if (productFromIntent != null) {
            updateUI(productFromIntent)
            loadReviews(productFromIntent.productId ?: "")
        }

        if (!productId.isNullOrEmpty()) {
            subscribeToLiveStockUpdates(productId)
            trackRecentlyViewed(productId)
        } else {
            Toast.makeText(this, "Product details loading...", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (cartBadgeListener == null) {
            cartBadgeListener = com.example.freshcart.utils.FirebaseCartManager.setupCartBadge(this, R.id.tvDetailsCartBadge)
        }
    }

    private fun initializeViews() {
        imgProduct = findViewById(R.id.imgDetailsProduct)
        txtTitle = findViewById(R.id.txtDetailsProductName)
        txtPrice = findViewById(R.id.txtDetailsPrice)
        txtBottomPrice = findViewById(R.id.txtBottomDetailsPrice)
        txtUnit = findViewById(R.id.txtDetailsUnit)
        txtDescription = findViewById(R.id.txtDetailsDescription)
        txtAvailableQty = findViewById(R.id.txtDetailsAvailableQty)
        btnAddToCart = findViewById(R.id.btnDetailsAddToCart)
        btnBuyNow = findViewById(R.id.btnDetailsBuyNow)
        rvProductReviews = findViewById(R.id.rvProductReviews)
        btnWriteReview = findViewById(R.id.btnWriteReview)
        recyclerRecommended = findViewById(R.id.rvRecommendedProducts)
        btnDetailsWishlist = findViewById(R.id.btnDetailsWishlist)

        findViewById<View>(R.id.btnDetailsTopCart)?.setOnClickListener {
            com.example.freshcart.utils.NavigationUtils.openCartTab(this)
        }

        btnDetailsWishlist.setOnClickListener {
            val prod = currentProduct
            if (prod != null) {
                val pId = prod.productId ?: prod.id ?: ""
                if (pId.isNotEmpty()) {
                    isWishlisted = !isWishlisted
                    updateWishlistUI()
                    WishlistManager.toggleWishlist(this, pId)
                    Toast.makeText(this, if (isWishlisted) "${prod.name} added to wishlist!" else "${prod.name} removed from wishlist", Toast.LENGTH_SHORT).show()
                }
            }
        }

        reviewAdapter = ReviewAdapter(reviewList) { review ->
            deleteReview(review)
        }
        rvProductReviews.layoutManager = LinearLayoutManager(this)
        rvProductReviews.adapter = reviewAdapter

        findViewById<View>(R.id.btnDetailsBack)?.setOnClickListener { finish() }

        recyclerRecommended.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        recommendedAdapter = RecommendedAdapter(mutableListOf(), object : RecommendedAdapter.RecommendedInteractionListener {
            override fun onProductClick(recProduct: Product) {
                val intent = Intent(this@KotlinProductDetailsActivity, KotlinProductDetailsActivity::class.java)
                intent.putExtra("productId", recProduct.productId)
                intent.putExtra("product", recProduct)
                startActivity(intent)
            }

            override fun onAddClick(recProduct: Product) {
                CartManager.addToCart(this@KotlinProductDetailsActivity, recProduct)
                Toast.makeText(this@KotlinProductDetailsActivity, "${recProduct.name} added to cart!", Toast.LENGTH_SHORT).show()
            }
            
            override fun onWishlistClick(recProduct: Product) {
                val pId = recProduct.productId ?: recProduct.id ?: ""
                if (pId.isEmpty()) return
                WishlistManager.addToWishlist(this@KotlinProductDetailsActivity, pId)
                Toast.makeText(this@KotlinProductDetailsActivity, "${recProduct.name} added to wishlist!", Toast.LENGTH_SHORT).show()
            }
        })
        recyclerRecommended.adapter = recommendedAdapter

        btnAddToCart.setOnClickListener {
            val product = currentProduct
            if (product != null) {
                if (product.stockQuantity <= 0 || !product.isActive) {
                    Toast.makeText(this, "Sorry, this item is currently out of stock!", Toast.LENGTH_SHORT).show()
                } else {
                    CartManager.addToCart(this, product)
                    Toast.makeText(this, "${product.name} added to cart!", Toast.LENGTH_SHORT).show()
                }
            }
        }

        btnBuyNow.setOnClickListener {
            val product = currentProduct
            if (product != null) {
                if (product.stockQuantity <= 0 || !product.isActive) {
                    Toast.makeText(this, "Sorry, this item is currently out of stock!", Toast.LENGTH_SHORT).show()
                } else {
                    val price = if (product.price > 0) product.price else product.unitPrice
                    val deliveryFee = if (price >= 299.0) 0.0 else 30.0
                    val intent = Intent(this, com.example.freshcart.ui.cart.KotlinCheckoutActivity::class.java).apply {
                        putExtra("isDirectBuy", true)
                        putExtra("directProduct", product)
                        putExtra("directProductId", product.productId ?: product.id)
                        putExtra("directProductName", product.name ?: product.productName)
                        putExtra("directUnitPrice", price)
                        putExtra("directUnit", product.unit ?: "unit")
                        putExtra("directImageUrl", product.customImageUrl ?: product.imageUrl)
                        putExtra("directVendorId", product.vendorId ?: "")
                        putExtra("directQuantity", 1)
                        putExtra("subtotal", price)
                        putExtra("delivery", deliveryFee)
                        putExtra("discount", 0.0)
                        putExtra("total", price + deliveryFee)
                    }
                    startActivity(intent)
                }
            }
        }
    }

    private fun subscribeToLiveStockUpdates(productId: String) {
        listenerRegistration?.remove()
        listenerRegistration = ProductRepository.listenToProductDetails(productId) { liveProduct ->
            if (liveProduct != null) {
                updateUI(liveProduct)
                loadRecommendations(liveProduct.category ?: "Vegetables", liveProduct.productId ?: "")
            }
        }
        
        checkWishlistStatus(productId)
        loadReviews(productId)
    }

    private fun checkWishlistStatus(productId: String) {
        WishlistManager.init(this)
        isWishlisted = WishlistManager.isWishlisted(this, productId)
        updateWishlistUI()
    }

    private fun updateWishlistUI() {
        if (isWishlisted) {
            btnDetailsWishlist.setImageResource(R.drawable.ic_favorite_filled)
            btnDetailsWishlist.setColorFilter(0xFFEF4444.toInt()) // Red
        } else {
            btnDetailsWishlist.setImageResource(R.drawable.ic_favorite_border)
            btnDetailsWishlist.setColorFilter(0xFFD1D5DB.toInt()) // Gray
        }
    }

    private fun updateUI(product: Product) {
        currentProduct = product
        txtTitle.text = product.name ?: ""
        txtPrice.text = com.example.freshcart.utils.CurrencyUtils.formatRupee(product.price)
        txtBottomPrice.text = com.example.freshcart.utils.CurrencyUtils.formatRupee(product.price)
        txtUnit.text = "/ ${product.unit ?: "unit"}"
        txtDescription.text = if (!product.description.isNullOrEmpty()) product.description else "Fresh grocery product delivered straight to your door."

        val stock = product.stockQuantity
        if (stock > 0 && product.isActive) {
            if (stock <= 5) {
                txtAvailableQty?.text = "⚠️ Hurry! Only $stock units left in stock"
                txtAvailableQty?.setTextColor(0xFFD97706.toInt())
            } else {
                txtAvailableQty?.text = "✓ $stock units available in stock"
                txtAvailableQty?.setTextColor(getColor(R.color.primary_green))
            }
            txtAvailableQty?.visibility = View.VISIBLE
            btnAddToCart.isEnabled = true
            btnAddToCart.alpha = 1.0f
            btnAddToCart.text = "Add to Cart"
            btnBuyNow.isEnabled = true
            btnBuyNow.alpha = 1.0f
            btnBuyNow.text = "Buy Now"
        } else {
            txtAvailableQty?.text = "✕ Currently out of stock (0 available)"
            txtAvailableQty?.setTextColor(0xFFEF4444.toInt())
            txtAvailableQty?.visibility = View.VISIBLE
            btnAddToCart.isEnabled = false
            btnAddToCart.alpha = 0.4f
            btnAddToCart.text = "Out of Stock"
            btnBuyNow.isEnabled = false
            btnBuyNow.alpha = 0.4f
            btnBuyNow.text = "Unavailable"
        }

        val txtBrandName = findViewById<TextView>(R.id.txtBrandName)
        if (txtBrandName != null) {
            val brand = product.brand
            if (brand != null && brand.isNotEmpty()) {
                txtBrandName.text = "Visit the " + brand + " Store"
                txtBrandName.visibility = View.VISIBLE
            } else {
                txtBrandName.visibility = View.GONE
            }
        }

        val imageUrl = product.imageUrl
        val fallback = when {
            product.category?.lowercase()?.contains("fruit") == true -> R.drawable.fruit_category
            product.category?.lowercase()?.contains("vegetable") == true -> R.drawable.vegetable_category
            product.category?.lowercase()?.contains("dairy") == true -> R.drawable.dairy_category
            else -> R.drawable.apple
        }
        if (!imageUrl.isNullOrEmpty()) {
            Glide.with(this).load(imageUrl)
                .placeholder(fallback)
                .error(fallback)
                .fitCenter()
                .into(imgProduct)
        } else {
            imgProduct.setImageResource(fallback)
        }

        btnWriteReview.setOnClickListener {
            val bottomSheet = ReviewBottomSheet.newInstance(
                product.productId ?: "",
                product.name ?: "Unknown Product"
            )
            bottomSheet.show(supportFragmentManager, "ReviewBottomSheet")
        }
        
        supportFragmentManager.setFragmentResultListener("requestKey", this) { _, _ ->
            loadReviews(product.productId ?: "")
        }
        
        btnDetailsWishlist.setOnClickListener {
            toggleWishlist(product.productId)
        }

        loadReviews(product.productId ?: "")
    }

    private fun toggleWishlist(productId: String?) {
        if (productId == null) return
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) {
            Toast.makeText(this, "Please login to use wishlist", Toast.LENGTH_SHORT).show()
            return
        }

        if (isWishlisted) {
            UserRepository.removeFromWishlist(uid, productId, {
                isWishlisted = false
                updateWishlistUI()
                Toast.makeText(this, "Removed from wishlist", Toast.LENGTH_SHORT).show()
            }, null)
        } else {
            UserRepository.addToWishlist(uid, productId, {
                isWishlisted = true
                updateWishlistUI()
                Toast.makeText(this, "Added to wishlist", Toast.LENGTH_SHORT).show()
            }, null)
        }
    }

    private fun loadReviews(productId: String) {
        val db = FirebaseFirestore.getInstance()
        db.collection("reviews")
            .whereEqualTo("productId", productId)
            .get()
            .addOnSuccessListener { result ->
                reviewList.clear()
                val currentUserId = FirebaseAuth.getInstance().currentUser?.uid
                var hasReviewed = false
                for (doc in result) {
                    val review = doc.toObject(Review::class.java)
                    reviewList.add(review)
                    if (currentUserId != null && review.userId == currentUserId) {
                        hasReviewed = true
                    }
                }
                
                if (hasReviewed) {
                    btnWriteReview.visibility = View.GONE
                } else {
                    btnWriteReview.visibility = View.VISIBLE
                }
                
                // Sort by timestamp descending to avoid requiring a composite index in Firestore
                reviewList.sortByDescending { it.timestamp }
                reviewAdapter.notifyDataSetChanged()
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to load reviews", Toast.LENGTH_SHORT).show()
            }
    }

    private fun loadRecommendations(category: String, currentProductId: String) {
        ProductRepository.fetchRecommendations(category, currentProductId) { recs ->
            recommendedAdapter.updateList(recs)
        }
    }

    private fun trackRecentlyViewed(productId: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (!uid.isNullOrEmpty()) {
            UserRepository.addRecentlyViewedProduct(uid, productId, null)
        }
    }

    private fun deleteReview(review: Review) {
        if (review.reviewId.isEmpty()) {
            Toast.makeText(this, "Cannot delete review without ID", Toast.LENGTH_SHORT).show()
            return
        }
        val db = FirebaseFirestore.getInstance()
        db.collection("reviews").document(review.reviewId).delete()
            .addOnSuccessListener {
                Toast.makeText(this, "Review deleted successfully", Toast.LENGTH_SHORT).show()
                // Refresh reviews list
                currentProduct?.productId?.let { pid -> loadReviews(pid) }
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed to delete review", Toast.LENGTH_SHORT).show()
            }
    }

    override fun onDestroy() {
        super.onDestroy()
        listenerRegistration?.remove()
        cartBadgeListener?.remove()
    }
}

