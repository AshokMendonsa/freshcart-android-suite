package com.example.freshcart.ui.search

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.adapters.CatalogAdapter
import com.example.freshcart.firebase.ProductRepository
import com.example.freshcart.models.Product
import com.example.freshcart.ui.catalog.KotlinProductDetailsActivity
import com.example.freshcart.utils.CartManager
import com.example.freshcart.utils.NavigationUtils
import java.util.*

class SearchActivity : AppCompatActivity() {

    private lateinit var etSearchQuery: EditText
    private lateinit var rvSearchResults: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var layoutNoResults: View
    private lateinit var tvNoResults: TextView
    private lateinit var tvSearchCartBadge: TextView
    private lateinit var adapter: CatalogAdapter

    private var allProducts: List<Product> = listOf()
    private var cartBadgeListener: com.google.firebase.firestore.ListenerRegistration? = null

    private val voiceSearchLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            if (!matches.isNullOrEmpty()) {
                val query = matches[0]
                etSearchQuery.setText(query)
                etSearchQuery.setSelection(query.length)
                filterProducts(query)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)
        com.example.freshcart.utils.FirebaseCartManager.init(this)

        // Edge-to-edge system bar insets handling
        val root = findViewById<View>(android.R.id.content)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val header = findViewById<View>(R.id.layoutSearchHeader)
            header?.setPadding(
                header.paddingLeft,
                systemBars.top + (10 * resources.displayMetrics.density).toInt(),
                header.paddingRight,
                (12 * resources.displayMetrics.density).toInt()
            )
            insets
        }

        etSearchQuery = findViewById(R.id.etSearchQuery)
        rvSearchResults = findViewById(R.id.rvSearchResults)
        progressBar = findViewById(R.id.progressBarSearch)
        layoutNoResults = findViewById(R.id.layoutNoResults)
        tvNoResults = findViewById(R.id.tvNoResults)
        tvSearchCartBadge = findViewById(R.id.tvSearchCartBadge)

        findViewById<View>(R.id.btnBackSearch).setOnClickListener { finish() }

        findViewById<View>(R.id.btnHeaderCart)?.setOnClickListener {
            NavigationUtils.openCartTab(this)
        }

        findViewById<View>(R.id.btnVoiceSearch)?.setOnClickListener {
            startVoiceSearch()
        }

        rvSearchResults.layoutManager = GridLayoutManager(this, 2)
        adapter = CatalogAdapter(mutableListOf(), object : CatalogAdapter.CatalogInteractionListener {
            override fun onProductClick(product: Product) {
                val intent = Intent(this@SearchActivity, KotlinProductDetailsActivity::class.java)
                intent.putExtra("product", product)
                startActivity(intent)
            }

            override fun onAddClick(product: Product) {
                CartManager.addToCart(this@SearchActivity, product)
                Toast.makeText(this@SearchActivity, "${product.name} added to cart!", Toast.LENGTH_SHORT).show()
            }

            override fun onWishlistClick(product: Product) {}
        })
        rvSearchResults.adapter = adapter

        loadAllProducts()

        if (intent.getBooleanExtra("triggerVoice", false)) {
            etSearchQuery.postDelayed({ startVoiceSearch() }, 300)
        }

        etSearchQuery.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterProducts(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })
    }

    override fun onResume() {
        super.onResume()
        if (cartBadgeListener == null) {
            cartBadgeListener = com.example.freshcart.utils.FirebaseCartManager.setupCartBadge(this, R.id.tvSearchCartBadge)
        }
    }

    private fun startVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say product name to search...")
        }
        try {
            voiceSearchLauncher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(this, "Voice search is not supported on this device", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadAllProducts() {
        progressBar.visibility = View.VISIBLE
        layoutNoResults.visibility = View.GONE

        ProductRepository.fetchAllProducts { products ->
            progressBar.visibility = View.GONE
            if (products != null) {
                allProducts = products
                val initialQuery = intent.getStringExtra("query") ?: ""
                if (initialQuery.isNotEmpty()) {
                    etSearchQuery.setText(initialQuery)
                    etSearchQuery.setSelection(initialQuery.length)
                    filterProducts(initialQuery)
                } else {
                    filterProducts("")
                }
            } else {
                layoutNoResults.visibility = View.VISIBLE
                tvNoResults.text = "Failed to load products"
            }
        }
    }

    private fun filterProducts(query: String) {
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            allProducts
        } else {
            allProducts.filter {
                it.name?.contains(trimmed, ignoreCase = true) == true ||
                it.description?.contains(trimmed, ignoreCase = true) == true ||
                it.category?.contains(trimmed, ignoreCase = true) == true
            }
        }

        adapter.updateProducts(filtered)

        if (filtered.isEmpty()) {
            layoutNoResults.visibility = View.VISIBLE
            rvSearchResults.visibility = View.GONE
            tvNoResults.text = if (trimmed.isNotEmpty()) "No results for \"$trimmed\"" else "No products found"
        } else {
            layoutNoResults.visibility = View.GONE
            rvSearchResults.visibility = View.VISIBLE
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cartBadgeListener?.remove()
    }
}
