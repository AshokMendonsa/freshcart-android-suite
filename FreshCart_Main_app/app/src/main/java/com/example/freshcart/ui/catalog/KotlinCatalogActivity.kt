package com.example.freshcart.ui.catalog

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.activities.ProductDetailsActivity
import com.example.freshcart.adapters.CatalogAdapter
import com.example.freshcart.firebase.ProductRepository
import com.example.freshcart.firebase.UserRepository
import com.example.freshcart.models.Product
import com.example.freshcart.utils.CartManager
import com.example.freshcart.utils.FirebaseCartManager
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.utils.UniversalBottomNavManager
import com.example.freshcart.utils.WishlistManager
import android.widget.HorizontalScrollView
import androidx.core.content.ContextCompat
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.ListenerRegistration
import java.util.regex.Pattern

class KotlinCatalogActivity : AppCompatActivity(), CatalogAdapter.CatalogInteractionListener {

    private lateinit var rvCatalogGrid: RecyclerView
    private lateinit var etCatalogSearch: EditText
    private lateinit var chipGroupCategories: ChipGroup
    private lateinit var layoutCatalogEmpty: View
    private lateinit var adapter: CatalogAdapter

    private val masterList = mutableListOf<Product>()
    private val filteredList = mutableListOf<Product>()
    private var selectedCategory = "All"
    private var searchQuery = ""
    private var listenerRegistration: ListenerRegistration? = null

    // Wishlist state
    private val currentWishlist = mutableListOf<String>()

    private var cartBadgeListener: ListenerRegistration? = null

    private val standardCategories = listOf(
        "All",
        "Fruits",
        "Vegetables",
        "Dairy & Eggs",
        "Bakery & Bread",
        "Meat & Seafood",
        "Beverages",
        "Organic Finds",
        "Snacks & Munchies",
        "Grains & Rice",
        "Frozen Foods",
        "Canned & Jarred",
        "Fresh Herbs"
    )

    private val voiceSearchLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenText = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.get(0)
            if (!spokenText.isNullOrBlank()) {
                etCatalogSearch.setText(spokenText)
                Toast.makeText(this, "Voice recognized: $spokenText", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_catalog)

        FirebaseCartManager.init(this)

        // Setup universal bottom nav AFTER setContentView
        val navManager = UniversalBottomNavManager(this, SessionManager(this))
        navManager.setupBottomNav()
        navManager.updateActiveTab(1)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }

        initializeViews()
        handleIntentData()
        setupBottomNav()
        setupRecyclerView()
        setupListeners()
        loadWishlist()
        subscribeToLiveFirestoreCatalog()
    }

    private fun handleIntentData() {
        val cat = intent.getStringExtra("category")
        if (!cat.isNullOrBlank()) {
            selectedCategory = cat.trim()
        }
        val search = intent.getStringExtra("search")
        if (!search.isNullOrBlank()) {
            searchQuery = search.trim()
            etCatalogSearch.setText(searchQuery)
        }
    }

    override fun onResume() {
        super.onResume()
        updateCartBadge()
        loadWishlist()
    }

    override fun onDestroy() {
        super.onDestroy()
        listenerRegistration?.remove()
        cartBadgeListener?.remove()
    }

    private fun initializeViews() {
        rvCatalogGrid = findViewById(R.id.rvCatalogGrid)
        etCatalogSearch = findViewById(R.id.etCatalogSearch)
        chipGroupCategories = findViewById(R.id.chipGroupCategories)
        layoutCatalogEmpty = findViewById(R.id.layoutCatalogEmpty)
    }

    private fun setupBottomNav() {
        // Cart badge updates handled via updateCartBadge()
    }

    private fun loadWishlist() {
        WishlistManager.init(this)
        currentWishlist.clear()
        currentWishlist.addAll(WishlistManager.getWishlistIds(this))
        adapter.setWishlistProductIds(currentWishlist)
    }

    private fun updateCartBadge() {
        if (cartBadgeListener == null) {
            cartBadgeListener = FirebaseCartManager.setupCartBadge(this, R.id.tvBottomCartBadge)
        }
    }

    private fun setupRecyclerView() {
        rvCatalogGrid.layoutManager = GridLayoutManager(this, 2)
        adapter = CatalogAdapter(filteredList, this)
        rvCatalogGrid.adapter = adapter
    }

    private fun setupListeners() {
        findViewById<View>(R.id.btnCatalogBack)?.setOnClickListener { finish() }
        findViewById<View>(R.id.btnVoiceSearch)?.setOnClickListener { startVoiceSearch() }

        etCatalogSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                searchQuery = s.toString().trim()
                applyFiltering()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        populateCategoryChips()
    }

    private fun populateCategoryChips() {
        chipGroupCategories.setOnCheckedChangeListener(null)
        chipGroupCategories.removeAllViews()

        val categories = linkedSetOf<String>()
        categories.addAll(standardCategories)
        for (prod in masterList) {
            val cat = prod.category?.trim()
            if (!cat.isNullOrEmpty()) {
                categories.add(cat)
            }
        }
        if (selectedCategory.isNotEmpty() && !selectedCategory.equals("All", ignoreCase = true)) {
            categories.add(selectedCategory)
        }

        var chipToSelect: Chip? = null
        for (catName in categories) {
            val chip = Chip(this).apply {
                text = catName
                isCheckable = true
                isClickable = true
                isFocusable = true
                setChipBackgroundColor(ContextCompat.getColorStateList(this@KotlinCatalogActivity, R.color.selector_chip_bg))
                setTextColor(ContextCompat.getColorStateList(this@KotlinCatalogActivity, R.color.selector_chip_text))
                setChipStrokeWidth(resources.displayMetrics.density * 1.0f)
                setEnsureMinTouchTargetSize(false)
                setOnClickListener {
                    selectedCategory = catName
                    applyFiltering()
                }
            }
            chipGroupCategories.addView(chip)

            if (isCategoryAliasMatch(selectedCategory, catName)) {
                chipToSelect = chip
            }
        }

        if (chipToSelect != null) {
            chipToSelect.isChecked = true
            val finalChip = chipToSelect
            chipGroupCategories.post {
                val scroll = findViewById<HorizontalScrollView>(R.id.horizontalChips)
                scroll?.smoothScrollTo(finalChip.left - 40, 0)
            }
        } else if (chipGroupCategories.childCount > 0) {
            (chipGroupCategories.getChildAt(0) as? Chip)?.isChecked = true
        }

        chipGroupCategories.setOnCheckedChangeListener { group, checkedId ->
            val selectedChip = group.findViewById<Chip>(checkedId)
            if (selectedChip != null && selectedChip.isChecked) {
                selectedCategory = selectedChip.text.toString()
                applyFiltering()
            }
        }
    }

    private fun subscribeToLiveFirestoreCatalog() {
        listenerRegistration = ProductRepository.listenToLiveProducts { products ->
            masterList.clear()
            if (products != null) {
                masterList.addAll(products)
            }
            populateCategoryChips()
            applyFiltering()
        }
    }

    private fun applyFiltering() {
        filteredList.clear()
        for (product in masterList) {
            if (!product.isActive) continue
            val matchesCategory = isCategoryMatch(selectedCategory, product)
            val matchesSearch = searchQuery.isEmpty() || (product.name ?: "").contains(searchQuery, ignoreCase = true)

            if (matchesCategory && matchesSearch) {
                filteredList.add(product)
            }
        }

        adapter.notifyDataSetChanged()

        if (filteredList.isEmpty()) {
            layoutCatalogEmpty.visibility = View.VISIBLE
            rvCatalogGrid.visibility = View.GONE
        } else {
            layoutCatalogEmpty.visibility = View.GONE
            rvCatalogGrid.visibility = View.VISIBLE
        }
    }

    private fun isCategoryAliasMatch(selected: String?, candidate: String?): Boolean {
        if (selected == null || candidate == null) return false
        if (selected.equals(candidate, ignoreCase = true)) return true
        val s = selected.lowercase().trim()
        val c = candidate.lowercase().trim()
        if (s.contains("fruit") && c.contains("fruit")) return true
        if (s.contains("veg") && c.contains("veg")) return true
        if (s.contains("dairy") && c.contains("dairy")) return true
        if ((s.contains("baker") || s.contains("bread")) && (c.contains("baker") || c.contains("bread"))) return true
        if ((s.contains("meat") || s.contains("seafood")) && (c.contains("meat") || c.contains("seafood"))) return true
        if ((s.contains("beverage") || s.contains("drink")) && (c.contains("beverage") || c.contains("drink"))) return true
        if (s.contains("organic") && c.contains("organic")) return true
        if (s.contains("snack") && c.contains("snack")) return true
        if ((s.contains("grain") || s.contains("rice") || s.contains("staple")) && (c.contains("grain") || c.contains("rice") || c.contains("staple"))) return true
        if (s.contains("frozen") && c.contains("frozen")) return true
        if ((s.contains("canned") || s.contains("jar")) && (c.contains("canned") || c.contains("jar"))) return true
        if ((s.contains("herb") || s.contains("spice")) && (c.contains("herb") || c.contains("spice"))) return true
        return false
    }

    private fun isCategoryMatch(selectedCat: String, product: Product): Boolean {
        if (selectedCat.isBlank() || selectedCat.equals("All", ignoreCase = true)) return true
        val pCat = (product.category ?: "").lowercase().trim()
        val pName = (product.name ?: "").lowercase().trim()
        val pDesc = (product.description ?: "").lowercase().trim()
        val combined = "$pCat $pName $pDesc"
        val sel = selectedCat.lowercase().trim()

        if (pCat.equals(sel, ignoreCase = true) || isCategoryAliasMatch(sel, pCat)) return true

        if (sel.contains("fruit")) {
            return containsWord(combined, "fruit", "fruits", "apple", "apples", "banana", "bananas", "orange", "oranges", "mango", "mangoes", "grape", "grapes", "berry", "berries", "strawberry", "blueberry", "lemon", "lemons", "lime", "watermelon", "papaya", "guava", "pomegranate", "kiwi", "pineapple", "avocado", "pear", "peach", "plum", "cherry")
        }
        if (sel.contains("veg")) {
            return containsWord(combined, "vegetable", "vegetables", "veggie", "veggies", "potato", "potatoes", "aloo", "tomato", "tomatoes", "tamatar", "onion", "onions", "pyaz", "carrot", "carrots", "gajar", "cabbage", "broccoli", "spinach", "palak", "garlic", "lahsun", "ginger", "adrak", "capsicum", "cucumber", "kheera", "brinjal", "baingan", "cauliflower", "beetroot", "gourd", "lauki", "karela", "radish", "mooli", "pea", "peas", "matar", "mushroom", "mushrooms", "bhindi", "okra", "lady finger", "chilli", "mirch")
        }
        if (sel.contains("dairy")) {
            return containsWord(combined, "dairy", "milk", "doodh", "egg", "eggs", "anda", "cheese", "butter", "makhan", "paneer", "curd", "dahi", "ghee", "yogurt", "yoghurt", "cream", "malai")
        }
        if (sel.contains("baker") || sel.contains("bread")) {
            return containsWord(combined, "bakery", "baked", "bread", "breads", "bun", "buns", "cake", "cakes", "biscuit", "biscuits", "cookie", "cookies", "croissant", "croissants", "toast", "rusk", "rusks", "muffin", "muffins", "pastry", "pastries", "bagel", "bagels", "pav", "donut", "donuts")
        }
        if (sel.contains("meat") || sel.contains("seafood")) {
            return containsWord(combined, "meat", "seafood", "chicken", "mutton", "fish", "prawn", "prawns", "shrimp", "crab", "pork", "beef", "lamb", "salmon", "tuna")
        }
        if (sel.contains("beverage") || sel.contains("drink")) {
            return containsWord(combined, "beverage", "beverages", "drink", "drinks", "juice", "juices", "tea", "chai", "coffee", "soda", "cola", "smoothie", "syrup")
        }
        if (sel.contains("organic")) {
            return product.isOrganic() || containsWord(combined, "organic")
        }
        if (sel.contains("snack") || sel.contains("munch")) {
            return containsWord(combined, "snack", "snacks", "munchies", "chip", "chips", "crisps", "popcorn", "namkeen", "chocolate", "chocolates", "candy", "candies", "wafer", "wafers", "bhel", "nacho", "nachos", "kurkure", "sev", "bhujia")
        }
        if (sel.contains("grain") || sel.contains("rice") || sel.contains("staple") || sel.contains("pantry")) {
            return containsWord(combined, "grain", "grains", "rice", "chawal", "wheat", "gehu", "atta", "flour", "maida", "sooji", "rava", "dal", "daal", "pulse", "pulses", "oil", "tel", "sugar", "cheeni", "salt", "namak", "pantry", "staple", "staples", "lentil", "lentils")
        }
        if (sel.contains("frozen")) {
            return containsWord(combined, "frozen", "ice cream", "icecream", "nugget", "nuggets", "green peas", "french fry", "french fries")
        }
        if (sel.contains("canned") || sel.contains("jar")) {
            return containsWord(combined, "canned", "jar", "jarred", "sauce", "ketchup", "jam", "pickle", "achaar", "honey", "shehad", "mayo", "mayonnaise", "spread", "spreads", "pasta")
        }
        if (sel.contains("herb") || sel.contains("spice")) {
            return containsWord(combined, "herb", "herbs", "spice", "spices", "mint", "pudina", "coriander", "dhaniya", "cilantro", "basil", "tulsi", "curry leaf", "curry leaves", "turmeric", "haldi", "cardamom", "elaichi", "clove", "laung", "cinnamon", "dalchini", "cumin", "jeera", "mustard", "sarson", "garam masala", "fenugreek", "methi", "bay leaf", "oregano", "thyme", "rosemary", "parsley")
        }

        return pCat.contains(sel) || sel.contains(pCat)
    }

    private fun containsWord(text: String, vararg words: String): Boolean {
        for (w in words) {
            if (Pattern.compile("\\b" + Pattern.quote(w) + "\\b", Pattern.CASE_INSENSITIVE).matcher(text).find()) {
                return true
            }
        }
        return false
    }

    private fun startVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say product name (e.g. Tomato, Milk, Apple)")
        }
        try {
            voiceSearchLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Voice search unavailable on this device", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onProductClick(product: Product) {
        val intent = Intent(this, KotlinProductDetailsActivity::class.java).apply {
            putExtra("product", product)
            putExtra("productId", product.productId)
        }
        startActivity(intent)
    }

    override fun onAddClick(product: Product) {
        if (product.stockQuantity <= 0 || !product.isActive) {
            Toast.makeText(this, "Sorry, ${product.name} is currently out of stock!", Toast.LENGTH_SHORT).show()
            return
        }
        CartManager.addToCart(this, product)
        Toast.makeText(this, "${product.name} added to cart!", Toast.LENGTH_SHORT).show()
    }

    override fun onWishlistClick(product: Product) {
        val productId = product.productId ?: product.id ?: return
        val willBeWishlisted = !WishlistManager.isWishlisted(this, productId)
        WishlistManager.toggleWishlist(this, productId)

        if (willBeWishlisted) {
            if (!currentWishlist.contains(productId)) currentWishlist.add(productId)
            Toast.makeText(this, "${product.name} added to wishlist!", Toast.LENGTH_SHORT).show()
        } else {
            currentWishlist.remove(productId)
            Toast.makeText(this, "Removed from wishlist", Toast.LENGTH_SHORT).show()
        }
        adapter.setWishlistProductIds(currentWishlist)
    }
}
