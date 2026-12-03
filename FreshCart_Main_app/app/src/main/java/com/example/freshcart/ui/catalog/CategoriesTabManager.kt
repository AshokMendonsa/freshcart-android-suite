package com.example.freshcart.ui.catalog

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.AnimationUtils
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.activities.CatalogActivity
import com.example.freshcart.activities.HomeActivity
import com.example.freshcart.models.Product
import com.example.freshcart.utils.CartManager
import com.example.freshcart.utils.FirebaseCartManager
import com.example.freshcart.utils.SessionManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.Locale

/**
 * Kotlin Manager for the embedded Categories tab in HomeActivity.
 * Features: Real-time dynamic Firestore product counters per category,
 * Light mode dark active sort chips with white text, and shoppable meal kits.
 */
class CategoriesTabManager(private val root: View, private val context: Context) {

    private var cachedProductDocs: List<DocumentSnapshot> = emptyList()

    data class CategoryItem(
        val name: String,
        val iconRes: Int,
        val hexBg: String,
        val hexAccent: String,
        var itemCount: String,
        val tag: String = "",
        val filterGroup: String = ""
    )

    private var allCategories = listOf(
        CategoryItem("Fruits",           R.drawable.fruit_category,        "#E8F5E9", "#16A34A", "0 items", "FRESH",   "Fruits & Veg"),
        CategoryItem("Vegetables",       R.drawable.vegetable_category,    "#F1F8E9", "#4CAF50", "0 items", "ORGANIC", "Fruits & Veg"),
        CategoryItem("Dairy & Eggs",     R.drawable.dairy_category,        "#E3F2FD", "#1976D2", "0 items", "",        "Dairy & Eggs"),
        CategoryItem("Bakery & Bread",   R.drawable.bakery_category,       "#FFF3E0", "#F57C00", "0 items", "NEW",     "Bakery"),
        CategoryItem("Meat & Seafood",   R.drawable.ic_flash,              "#FFEBEB", "#E11D48", "0 items", "HOT",     "Meat & Seafood"),
        CategoryItem("Beverages",        R.drawable.ic_store,              "#F3E5F5", "#8E24AA", "0 items", "",        "Beverages"),
        CategoryItem("Organic Finds",    R.drawable.ic_star_rate,          "#F9FBE7", "#558B2F", "0 items", "ORGANIC", "Organic Finds"),
        CategoryItem("Snacks & Munchies",R.drawable.ic_gift,               "#FCE4EC", "#C2185B", "0 items", "",        "Snacks"),
        CategoryItem("Grains & Rice",    R.drawable.grains_category,       "#FFFDE7", "#F9A825", "0 items", "",        "Pantry"),
        CategoryItem("Frozen Foods",     R.drawable.ic_box,                "#E0F7FA", "#0097A7", "0 items", "",        "Frozen"),
        CategoryItem("Canned & Jarred",  R.drawable.ic_box,                "#FBE9E7", "#BF360C", "0 items", "",        "Pantry"),
        CategoryItem("Fresh Herbs",      R.drawable.ic_star_rate,          "#E8F5E9", "#388E3C", "0 items", "FRESH",   "Fruits & Veg")
    )

    private val popularChips = listOf(
        "All",
        "Fruits & Veg",
        "Dairy & Eggs",
        "Bakery",
        "Meat & Seafood",
        "Beverages",
        "Organic Finds"
    )

    private val rvCategories: RecyclerView? = root.findViewById(R.id.rvCategoriesGrid)
    private val etSearch: EditText?         = root.findViewById(R.id.etCategorySearch)
    private val tvTotalCount: TextView?     = root.findViewById(R.id.tvCategoryTotalCount)
    private val tvHeaderBadge: TextView?    = root.findViewById(R.id.tvHeaderCategoryBadge)
    private var adapter: CategoryGridAdapter? = null
    private var filteredList = allCategories.toMutableList()
    private var activeChipSelection = "All"
    private var isInitialized = false
    private var productsListener: ListenerRegistration? = null

    fun setupIfNeeded() {
        if (isInitialized) return
        isInitialized = true

        setupGrid()
        setupSearch()
        setupChips()
        setupMealKitFeature()
        setupBrowseAllBanner()
        listenToDynamicProductCounts()

        val isLoggedIn = com.example.freshcart.firebase.FirebaseManager.getInstance().isLoggedIn
        root.findViewById<View>(R.id.btnCategoriesSignIn)?.apply {
            visibility = if (isLoggedIn) View.GONE else View.VISIBLE
            setOnClickListener {
                context.startActivity(Intent(context, com.example.freshcart.activities.LoginActivity::class.java))
            }
        }
    }

    private fun listenToDynamicProductCounts() {
        productsListener = FirebaseFirestore.getInstance()
            .collection("products")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener

                cachedProductDocs = snapshot.documents
                val countMap = mutableMapOf<String, Int>()
                for (doc in snapshot.documents) {
                    val isActive = doc.getBoolean("isActive") ?: (doc.getBoolean("inStock") ?: true)
                    if (!isActive) continue

                    val cat = doc.getString("category")?.trim() ?: ""
                    val pName = doc.getString("productName") ?: doc.getString("name") ?: ""
                    val desc = doc.getString("description") ?: ""
                    val isOrganic = doc.getBoolean("isOrganic") ?: false

                    val matchedCategoryName = classifyProductToCategory(cat, pName, desc, isOrganic)
                    if (matchedCategoryName.isNotEmpty()) {
                        countMap[matchedCategoryName] = (countMap[matchedCategoryName] ?: 0) + 1
                    }
                }

                // Update items with dynamic count text
                allCategories = allCategories.map { item ->
                    val count = countMap[item.name] ?: 0
                    val formatted = when (count) {
                        0 -> "0 items"
                        1 -> "1 item"
                        else -> "$count items"
                    }
                    item.copy(itemCount = formatted)
                }

                applyCombinedFilter()
                tvHeaderBadge?.text = "${allCategories.size} Categories"
            }
    }

    private fun classifyProductToCategory(categoryField: String, productName: String, desc: String, isOrganic: Boolean): String {
        val cat = categoryField.trim().lowercase()
        val name = productName.trim().lowercase()
        val d = desc.trim().lowercase()
        val combined = "$cat $name $d"

        // 1. Direct explicit category field match
        if (cat.isNotEmpty()) {
            when {
                cat.equals("fruits", true) || cat.equals("fruit", true) || cat.equals("fresh fruits", true) -> return "Fruits"
                cat.equals("vegetables", true) || cat.equals("vegetable", true) || cat.equals("fresh vegetables", true) -> return "Vegetables"
                cat.equals("dairy & eggs", true) || cat.equals("dairy", true) || cat.equals("eggs", true) || cat.equals("dairy and eggs", true) -> return "Dairy & Eggs"
                cat.equals("bakery & bread", true) || cat.equals("bakery", true) || cat.equals("bread", true) || cat.equals("bakery and bread", true) || cat.equals("bakes", true) -> return "Bakery & Bread"
                cat.equals("meat & seafood", true) || cat.equals("meat", true) || cat.equals("seafood", true) || cat.equals("fish & meat", true) -> return "Meat & Seafood"
                cat.equals("beverages", true) || cat.equals("drinks", true) || cat.equals("beverage", true) || cat.equals("cold drinks", true) -> return "Beverages"
                cat.equals("organic finds", true) || cat.equals("organic", true) || cat.equals("organic products", true) -> return "Organic Finds"
                cat.equals("snacks & munchies", true) || cat.equals("snacks", true) || cat.equals("munchies", true) || cat.equals("snack", true) -> return "Snacks & Munchies"
                cat.equals("grains & rice", true) || cat.equals("grains", true) || cat.equals("rice", true) || cat.equals("pantry", true) || cat.equals("staples", true) -> return "Grains & Rice"
                cat.equals("frozen foods", true) || cat.equals("frozen", true) || cat.equals("ice cream", true) -> return "Frozen Foods"
                cat.equals("canned & jarred", true) || cat.equals("canned", true) || cat.equals("jarred", true) || cat.equals("sauces & spreads", true) -> return "Canned & Jarred"
                cat.equals("fresh herbs", true) || cat.equals("herbs", true) || cat.equals("spices", true) || cat.equals("spices & herbs", true) -> return "Fresh Herbs"

                cat.contains("fruit") && cat.contains("veg") -> {
                    return if (containsAnyWord(combined, "potato", "potatoes", "aloo", "tomato", "tomatoes", "tamatar",
                        "onion", "onions", "pyaz", "carrot", "carrots", "gajar", "cabbage", "broccoli",
                        "spinach", "palak", "garlic", "lahsun", "ginger", "adrak", "capsicum", "cucumber",
                        "kheera", "brinjal", "baingan", "cauliflower", "beetroot", "chilli", "mirch",
                        "pepper", "gourd", "radish", "pea", "peas", "matar", "mushroom", "mushrooms",
                        "bhindi", "okra", "vegetable", "vegetables", "veggie", "veggies", "coriander", "mint", "herb")) {
                        "Vegetables"
                    } else {
                        "Fruits"
                    }
                }
                cat.contains("dairy") && cat.contains("baker") -> {
                    return if (containsAnyWord(combined, "bread", "breads", "bun", "buns", "cake", "cakes",
                        "biscuit", "biscuits", "cookie", "cookies", "toast", "croissant", "croissants",
                        "rusk", "rusks", "muffin", "muffins", "pastry", "pastries", "donut", "donuts",
                        "bagel", "bagels", "pav", "roti", "paratha")) {
                        "Bakery & Bread"
                    } else {
                        "Dairy & Eggs"
                    }
                }
                cat.contains("fruit") -> return "Fruits"
                cat.contains("veg") -> return "Vegetables"
                cat.contains("dairy") || cat.contains("egg") || cat.contains("milk") || cat.contains("cheese") || cat.contains("butter") || cat.contains("paneer") || cat.contains("curd") || cat.contains("ghee") || cat.contains("yogurt") -> return "Dairy & Eggs"
                cat.contains("baker") || cat.contains("bread") || cat.contains("pastry") || cat.contains("croissant") -> return "Bakery & Bread"
                cat.contains("meat") || cat.contains("seafood") || cat.contains("fish") || cat.contains("chicken") || cat.contains("mutton") || cat.contains("prawn") || cat.contains("crab") || cat.contains("poultry") -> return "Meat & Seafood"
                cat.contains("beverage") || cat.contains("drink") || cat.contains("juice") || cat.contains("tea") || cat.contains("coffee") || cat.contains("soda") || cat.contains("cola") -> return "Beverages"
                cat.contains("organic") -> return "Organic Finds"
                cat.contains("snack") || cat.contains("munch") || cat.contains("namkeen") || cat.contains("popcorn") || cat.contains("candy") -> return "Snacks & Munchies"
                cat.contains("grain") || cat.contains("rice") || cat.contains("flour") || cat.contains("atta") || cat.contains("dal") || cat.contains("pulse") || cat.contains("pantry") || cat.contains("staple") -> return "Grains & Rice"
                cat.contains("frozen") || cat.contains("ice cream") -> return "Frozen Foods"
                cat.contains("canned") || cat.contains("jar") || cat.contains("pickle") || cat.contains("sauce") || cat.contains("jam") || cat.contains("honey") || cat.contains("mayo") -> return "Canned & Jarred"
                cat.contains("herb") || cat.contains("spice") || cat.contains("coriander") || cat.contains("mint") || cat.contains("masala") -> return "Fresh Herbs"
            }
        }

        // 2. Name & Description keywords with word-boundary checks
        if (isOrganic || containsAnyWord(combined, "organic")) return "Organic Finds"

        return when {
            containsAnyWord(combined, "mint", "pudina", "coriander", "dhaniya", "cilantro", "basil", "tulsi", "curry leaf", "curry leaves", "turmeric", "haldi", "cardamom", "elaichi", "clove", "laung", "cinnamon", "dalchini", "cumin", "jeera", "mustard", "sarson", "garam masala", "fenugreek", "methi", "bay leaf", "oregano", "thyme", "rosemary", "parsley", "herb", "herbs", "spice", "spices") -> "Fresh Herbs"
            containsAnyWord(combined, "apple", "apples", "banana", "bananas", "orange", "oranges", "mango", "mangoes", "grape", "grapes", "berry", "berries", "strawberry", "blueberry", "lemon", "lemons", "lime", "watermelon", "papaya", "guava", "pomegranate", "anar", "kiwi", "pineapple", "avocado", "pear", "peach", "plum", "cherry", "fruit", "fruits") -> "Fruits"
            containsAnyWord(combined, "potato", "potatoes", "aloo", "tomato", "tomatoes", "tamatar", "onion", "onions", "pyaz", "carrot", "carrots", "gajar", "cabbage", "broccoli", "spinach", "palak", "garlic", "lahsun", "ginger", "adrak", "capsicum", "cucumber", "kheera", "brinjal", "baingan", "cauliflower", "beetroot", "gourd", "lauki", "karela", "radish", "mooli", "pea", "peas", "matar", "mushroom", "mushrooms", "bhindi", "okra", "lady finger", "vegetable", "vegetables", "veggie", "veggies", "chilli", "mirch") -> "Vegetables"
            containsAnyWord(combined, "milk", "doodh", "egg", "eggs", "anda", "cheese", "butter", "makhan", "paneer", "curd", "dahi", "ghee", "yogurt", "yoghurt", "cream", "malai", "dairy") -> "Dairy & Eggs"
            containsAnyWord(combined, "bread", "breads", "bun", "buns", "cake", "cakes", "biscuit", "biscuits", "cookie", "cookies", "croissant", "croissants", "toast", "rusk", "rusks", "muffin", "muffins", "pastry", "pastries", "bagel", "bagels", "pav", "donut", "donuts", "bakery", "baked") -> "Bakery & Bread"
            containsAnyWord(combined, "chicken", "mutton", "fish", "prawn", "prawns", "shrimp", "meat", "seafood", "crab", "pork", "beef", "lamb", "salmon", "tuna") -> "Meat & Seafood"
            containsAnyWord(combined, "juice", "juices", "tea", "chai", "coffee", "drink", "drinks", "soda", "cola", "beverage", "beverages", "smoothie", "syrup") -> "Beverages"
            containsAnyWord(combined, "chip", "chips", "crisps", "snack", "snacks", "popcorn", "namkeen", "chocolate", "chocolates", "candy", "candies", "wafer", "wafers", "bhel", "nacho", "nachos", "kurkure", "sev", "bhujia") -> "Snacks & Munchies"
            containsAnyWord(combined, "rice", "chawal", "wheat", "gehu", "atta", "flour", "maida", "sooji", "rava", "dal", "daal", "pulse", "pulses", "grain", "grains", "oil", "tel", "sugar", "cheeni", "salt", "namak", "pantry", "staple", "staples", "lentil", "lentils") -> "Grains & Rice"
            containsAnyWord(combined, "frozen", "ice cream", "icecream", "nugget", "nuggets", "green peas", "french fry", "french fries") -> "Frozen Foods"
            containsAnyWord(combined, "canned", "sauce", "ketchup", "jam", "pickle", "achaar", "honey", "shehad", "mayo", "mayonnaise", "spread", "spreads", "pasta", "jar", "jarred") -> "Canned & Jarred"
            else -> ""
        }
    }

    private fun containsAnyWord(text: String, vararg words: String): Boolean {
        for (w in words) {
            if ("\\b${Regex.escape(w)}\\b".toRegex(RegexOption.IGNORE_CASE).containsMatchIn(text)) {
                return true
            }
        }
        return false
    }

    private fun setupGrid() {
        rvCategories?.let { rv ->
            adapter = CategoryGridAdapter(filteredList) { item ->
                openCatalog(item.name)
            }
            rv.layoutManager = GridLayoutManager(context, 2)
            rv.adapter = adapter
            updateCountLabel()
        }
    }

    private fun setupSearch() {
        etSearch?.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                applyCombinedFilter()
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    private fun setupChips() {
        val rvChips = root.findViewById<RecyclerView>(R.id.rvPopularChips) ?: return
        rvChips.layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
        rvChips.adapter = ChipAdapter(popularChips) { selected ->
            activeChipSelection = selected
            applyCombinedFilter()
        }
    }

    private fun applyCombinedFilter() {
        val query = etSearch?.text?.toString()?.trim()?.lowercase() ?: ""

        filteredList = allCategories.filter { item ->
            val matchesChip = when (activeChipSelection) {
                "All" -> true
                else  -> item.filterGroup.equals(activeChipSelection, ignoreCase = true) ||
                         item.name.equals(activeChipSelection, ignoreCase = true)
            }
            val matchesSearch = query.isEmpty() ||
                item.name.lowercase().contains(query) ||
                item.tag.lowercase().contains(query)

            matchesChip && matchesSearch
        }.toMutableList()

        adapter?.updateList(filteredList)
        updateCountLabel()
    }

    private fun updateCountLabel() {
        tvTotalCount?.text = "${filteredList.size} categories"
    }

    /**
     * Set up 1-Tap Shoppable Meal Kit Card ("FreshDish")
     */
    private fun setupMealKitFeature() {
        val btnAddMealKit = root.findViewById<View>(R.id.btnAddToCartMealKit) ?: return
        val cardMealKit = root.findViewById<View>(R.id.cardMealKit)

        cardMealKit?.setOnClickListener {
            openCatalog("Organic")
        }

        btnAddMealKit.setOnClickListener { view ->
            view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).withEndAction {
                view.animate().scaleX(1.0f).scaleY(1.0f).setDuration(80).start()
            }.start()

            addMealKitToCart()
        }
    }

    private fun addMealKitToCart() {
        // Fallback default ingredient list
        val defaultIngredients = listOf(
            Product("mk_avocado", "Fresh Hass Avocado", "Fruits", "Fresh Hass Avocado for salad", 80.0, 100, "1 pc", true, System.currentTimeMillis(), "avocado", "FreshCart Organic"),
            Product("mk_salmon", "Wild Salmon Fillet", "Meat & Seafood", "Wild Caught Salmon Fillet rich in omega-3", 180.0, 100, "200g", true, System.currentTimeMillis(), "salmon", "FreshCart Catch"),
            Product("mk_spinach", "Organic Baby Spinach", "Vegetables", "Tender organic baby spinach leaves", 35.0, 100, "150g", true, System.currentTimeMillis(), "spinach", "FreshCart Organic"),
            Product("mk_lemon", "Fresh Organic Lemon", "Fruits", "Juicy farm-fresh organic lemon", 15.0, 100, "2 pcs", true, System.currentTimeMillis(), "lemon", "FreshCart Organic"),
            Product("mk_tomatoes", "Heirloom Vine Tomatoes", "Vegetables", "Ripe sweet heirloom vine tomatoes", 25.0, 100, "3 pcs", true, System.currentTimeMillis(), "tomatoes", "FreshCart Organic"),
            Product("mk_olive_oil", "Extra Virgin Olive Oil", "Staples", "Cold-pressed extra virgin olive oil", 15.0, 100, "50ml", true, System.currentTimeMillis(), "olive_oil", "FreshCart Pantry")
        )

        val ingredientKeywords = listOf(
            listOf("avocado"),
            listOf("salmon", "fish"),
            listOf("spinach", "palak"),
            listOf("lemon", "nimbu"),
            listOf("tomato", "tomatoes"),
            listOf("olive oil", "oil")
        )

        // 1. Resolve each ingredient against real active catalog products if available in store
        val resolvedIngredients = mutableListOf<Product>()
        for (i in defaultIngredients.indices) {
            val fallback = defaultIngredients[i]
            val keywords = ingredientKeywords[i]

            val matchedDoc = cachedProductDocs.firstOrNull { doc ->
                val name = (doc.getString("productName") ?: doc.getString("name") ?: "").lowercase()
                val desc = (doc.getString("description") ?: "").lowercase()
                val isAct = doc.getBoolean("isActive") ?: doc.getBoolean("inStock") ?: true
                val stock = doc.getLong("stockQuantity") ?: doc.getLong("stock") ?: 50L
                isAct && stock > 0 && keywords.any { kw -> name.contains(kw) || desc.contains(kw) }
            }

            if (matchedDoc != null) {
                val pId = matchedDoc.id
                val pName = matchedDoc.getString("productName") ?: matchedDoc.getString("name") ?: fallback.name
                val pPrice = matchedDoc.getDouble("price") ?: matchedDoc.getDouble("unitPrice") ?: fallback.price
                val pUnit = matchedDoc.getString("unit") ?: fallback.unit
                val pImg = matchedDoc.getString("imageUrl") ?: matchedDoc.getString("customImageUrl") ?: fallback.imageName
                val prod = Product(pId, pName, pPrice, pUnit, pImg, true)
                prod.customImageUrl = matchedDoc.getString("customImageUrl") ?: matchedDoc.getString("imageUrl")
                prod.category = matchedDoc.getString("category") ?: fallback.category ?: "Organic"
                resolvedIngredients.add(prod)
            } else {
                resolvedIngredients.add(fallback)
            }
        }

        // Asynchronously sync fallback products to Firestore so they are registered in catalog
        val db = FirebaseFirestore.getInstance()
        for (prod in resolvedIngredients) {
            val pId = prod.id ?: prod.productId ?: ""
            if (pId.startsWith("mk_")) {
                val pMap = hashMapOf<String, Any>(
                    "productId" to pId,
                    "id" to pId,
                    "productName" to (prod.name ?: prod.productName ?: "Ingredient"),
                    "name" to (prod.name ?: prod.productName ?: "Ingredient"),
                    "category" to (prod.category ?: "Organic"),
                    "description" to "FreshCart farm-fresh produce & curated kit ingredient",
                    "unitPrice" to prod.price,
                    "price" to prod.price,
                    "unit" to (prod.unit ?: "1 pc"),
                    "stockQuantity" to 100L,
                    "stock" to 100L,
                    "isActive" to true,
                    "isAvailable" to true,
                    "inStock" to true,
                    "lastUpdated" to System.currentTimeMillis(),
                    "customImageUrl" to (prod.customImageUrl ?: prod.imageName ?: ""),
                    "imageName" to (prod.imageName ?: ""),
                    "brand" to "FreshCart Organic"
                )
                db.collection("products").document(pId).set(pMap, com.google.firebase.firestore.SetOptions.merge())
                db.collection("inventory").document(pId).set(pMap, com.google.firebase.firestore.SetOptions.merge())
            }
        }

        // 2. Check current cart items in Firestore to see if any items already exist
        val session = SessionManager(context)
        val uid = FirebaseAuth.getInstance().currentUser?.uid
            ?: session.firebaseUid.takeIf { !it.isNullOrEmpty() }
            ?: if (session.userId > 0) "user-${session.userId}" else "guest_user"

        FirebaseFirestore.getInstance()
            .collection("users").document(uid)
            .collection("cart")
            .whereEqualTo("isSaved", false)
            .get()
            .addOnSuccessListener { cartSnap ->
                val existingProductIds = cartSnap.documents.mapNotNull { it.getString("productId") ?: it.id }.toSet()
                val existingNames = cartSnap.documents.mapNotNull { it.getString("productName")?.lowercase() }.toSet()

                var existingCount = 0
                var newCount = 0

                for (prod in resolvedIngredients) {
                    val pId = prod.id ?: prod.productId ?: ""
                    val pName = (prod.name ?: prod.productName ?: "").lowercase()
                    if (existingProductIds.contains(pId) || existingNames.contains(pName)) {
                        existingCount++
                    } else {
                        newCount++
                    }
                    CartManager.addToCart(context, prod)
                }

                (context as? HomeActivity)?.updateCartBadge()

                val totalPrice = resolvedIngredients.sumOf { it.price }
                val msg = when {
                    existingCount > 0 && newCount > 0 ->
                        "Meal Kit added! $newCount new items added, $existingCount item quantities increased in Cart (₹${String.format("%.2f", totalPrice)} total)"
                    existingCount > 0 && newCount == 0 ->
                        "Meal Kit quantities updated (+1 for all 6 ingredients in Cart)"
                    else ->
                        "Added all 6 Fresh Ingredients (₹${String.format("%.2f", totalPrice)}) to your Cart!"
                }

                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
            .addOnFailureListener {
                // Fallback direct add if network query fails
                for (prod in resolvedIngredients) {
                    CartManager.addToCart(context, prod)
                }
                (context as? HomeActivity)?.updateCartBadge()
                Toast.makeText(context, "Added 6 Fresh Ingredients to your Cart!", Toast.LENGTH_SHORT).show()
            }
    }

    private fun setupBrowseAllBanner() {
        root.findViewById<View>(R.id.btnBrowseAll)?.setOnClickListener { openCatalog("All") }
    }

    private fun openCatalog(category: String) {
        val intent = Intent(context, CatalogActivity::class.java)
        intent.putExtra("category", category)
        context.startActivity(intent)
    }

    fun onDestroy() {
        productsListener?.remove()
    }

    // Category Grid Adapter

    inner class CategoryGridAdapter(
        private var items: List<CategoryItem>,
        private val onClick: (CategoryItem) -> Unit
    ) : RecyclerView.Adapter<CategoryGridAdapter.VH>() {

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val card      = view.findViewById<com.google.android.material.card.MaterialCardView>(R.id.cardCategoryItem)
            val ivIcon    = view.findViewById<ImageView>(R.id.ivCategoryIcon)
            val tvName    = view.findViewById<TextView>(R.id.txtCategoryName)
            val tvCount   = view.findViewById<TextView>(R.id.tvCategoryCount)
            val tvTag     = view.findViewById<TextView>(R.id.tvCategoryTag)
            val bg        = view.findViewById<View>(R.id.layoutCategoryBg)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val v = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_category_modern, parent, false)
            return VH(v)
        }

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val item = items[position]

            val isFullColor = item.iconRes == R.drawable.fruit_category ||
                              item.iconRes == R.drawable.vegetable_category ||
                              item.iconRes == R.drawable.dairy_category ||
                              item.iconRes == R.drawable.bakery_category ||
                              item.iconRes == R.drawable.grains_category

            holder.ivIcon?.setImageResource(item.iconRes)
            if (isFullColor) {
                holder.ivIcon?.colorFilter = null
            } else {
                holder.ivIcon?.setColorFilter(android.graphics.Color.parseColor(item.hexAccent))
            }
            holder.tvName.text   = item.name
            holder.tvCount.text  = item.itemCount

            if (item.tag.isNotEmpty()) {
                holder.tvTag.visibility = View.VISIBLE
                holder.tvTag.text = item.tag
                when (item.tag) {
                    "NEW", "FRESH", "ORGANIC" -> {
                        holder.tvTag.setBackgroundResource(R.drawable.bg_stock_badge)
                        holder.tvTag.setTextColor(android.graphics.Color.parseColor("#16A34A"))
                    }
                    "HOT", "SALE" -> {
                        holder.tvTag.setBackgroundColor(android.graphics.Color.parseColor("#FECACA"))
                        holder.tvTag.setTextColor(android.graphics.Color.parseColor("#DC2626"))
                    }
                    else -> holder.tvTag.visibility = View.GONE
                }
            } else {
                holder.tvTag.visibility = View.GONE
            }

            val anim = AnimationUtils.loadAnimation(holder.itemView.context, android.R.anim.fade_in)
            anim.startOffset = (position * 25L).coerceAtMost(200L)
            holder.itemView.startAnimation(anim)

            holder.itemView.setOnClickListener { onClick(item) }
        }

        fun updateList(newList: List<CategoryItem>) {
            items = newList
            notifyDataSetChanged()
        }
    }

    // Chip Adapter

    inner class ChipAdapter(
        private val chips: List<String>,
        private val onSelect: (String) -> Unit
    ) : RecyclerView.Adapter<ChipAdapter.VH>() {

        private var selectedPos = 0

        inner class VH(view: View) : RecyclerView.ViewHolder(view) {
            val tvChip = view as TextView
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val tv = TextView(parent.context).apply {
                setPadding(42, 20, 42, 20)
                textSize = 13f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                val lp = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.marginEnd = 8
                layoutParams = lp
            }
            return VH(tv)
        }

        override fun getItemCount() = chips.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            holder.tvChip.text = chips[position]
            val isActive = position == selectedPos
            if (isActive) {
                // Active / Pressed: Solid Emerald background with pure White text
                holder.tvChip.setBackgroundResource(R.drawable.bg_category_chip_active)
                holder.tvChip.setTextColor(0xFFFFFFFF.toInt())
            } else {
                // Inactive / Unpressed: Clean theme-aware pill with secondary text
                holder.tvChip.setBackgroundResource(R.drawable.bg_category_chip)
                holder.tvChip.setTextColor(androidx.core.content.ContextCompat.getColor(holder.itemView.context, R.color.text_secondary))
            }
            holder.tvChip.setOnClickListener {
                val prev = selectedPos
                selectedPos = position
                notifyItemChanged(prev)
                notifyItemChanged(position)
                onSelect(chips[position])
            }
        }
    }
}
