package com.example.freshcart.ui.vendor

import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.AutoCompleteTextView
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import com.bumptech.glide.Glide
import com.example.freshcart.R
import com.example.freshcart.models.Product
import com.example.freshcart.utils.ImageUtils
import com.example.freshcart.utils.LinkResolver
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.switchmaterial.SwitchMaterial
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.UUID

class AddProductActivity : AppCompatActivity() {

    private val db = FirebaseFirestore.getInstance()

    private lateinit var etProductName: TextInputEditText
    private lateinit var etProductPrice: TextInputEditText
    private lateinit var etProductDiscount: TextInputEditText
    private lateinit var etProductUnit: TextInputEditText
    private lateinit var etProductStock: TextInputEditText
    private lateinit var etProductCategory: AutoCompleteTextView
    private lateinit var etProductDesc: TextInputEditText
    private lateinit var etProductBrand: TextInputEditText
    private lateinit var etProductImageUrl: TextInputEditText
    private lateinit var switchProductActive: SwitchMaterial
    private lateinit var btnPickImageFromDevice: MaterialButton
    private lateinit var btnRemoveImage: MaterialButton
    private lateinit var btnDeleteProduct: MaterialButton
    private lateinit var btnSaveProduct: MaterialButton
    private lateinit var cardImagePreview: MaterialCardView
    private lateinit var ivProductPreview: ImageView
    private lateinit var tvImageBadge: TextView

    private var selectedBase64Image: String? = null
    private var editingProductId: String? = null

    private val imagePickerLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val base64 = ImageUtils.uriToBase64(this, uri)
                if (base64 != null) {
                    selectedBase64Image = base64
                    etProductImageUrl.setText("") // Clear URL to avoid confusion
                    cardImagePreview.visibility = View.VISIBLE
                    btnRemoveImage.visibility = View.VISIBLE
                    tvImageBadge.text = "Device Image Selected"
                    ImageUtils.loadProductImage(this, base64, ivProductPreview)
                    Toast.makeText(this, "Device image uploaded & compressed", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Could not process selected image", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Error processing image: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_product)

        val toolbar = findViewById<Toolbar>(R.id.toolbarAddProduct)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        toolbar.setNavigationOnClickListener { finish() }

        initViews()
        setupCategoryDropdown()
        setupImageHandlers()

        // Check if editing an existing product
        editingProductId = intent.getStringExtra("productId") ?: intent.getStringExtra("product_id")
        val productFromIntent = intent.getSerializableExtra("product") as? Product

        if (productFromIntent != null) {
            editingProductId = productFromIntent.productId
            populateFields(productFromIntent)
        } else if (!editingProductId.isNullOrEmpty()) {
            loadProductFromFirestore(editingProductId!!)
        }

        if (!editingProductId.isNullOrEmpty()) {
            toolbar.title = "Edit Product Details"
            btnSaveProduct.text = "Save & Sync to App"
            btnDeleteProduct.visibility = View.VISIBLE
            btnDeleteProduct.setOnClickListener { confirmDeleteProduct() }
        } else {
            toolbar.title = "Add Product"
            btnDeleteProduct.visibility = View.GONE
        }

        btnSaveProduct.setOnClickListener {
            saveProduct()
        }
    }

    private fun initViews() {
        etProductName = findViewById(R.id.etProductName)
        etProductPrice = findViewById(R.id.etProductPrice)
        etProductDiscount = findViewById(R.id.etProductDiscount)
        etProductUnit = findViewById(R.id.etProductUnit)
        etProductStock = findViewById(R.id.etProductStock)
        etProductCategory = findViewById(R.id.etProductCategory)
        etProductDesc = findViewById(R.id.etProductDesc)
        etProductBrand = findViewById(R.id.etProductBrand)
        etProductImageUrl = findViewById(R.id.etProductImageUrl)
        switchProductActive = findViewById(R.id.switchProductActive)
        btnPickImageFromDevice = findViewById(R.id.btnPickImageFromDevice)
        btnRemoveImage = findViewById(R.id.btnRemoveImage)
        btnDeleteProduct = findViewById(R.id.btnDeleteProduct)
        btnSaveProduct = findViewById(R.id.btnSaveProduct)
        cardImagePreview = findViewById(R.id.cardImagePreview)
        ivProductPreview = findViewById(R.id.ivProductPreview)
        tvImageBadge = findViewById(R.id.tvImageBadge)
    }

    private fun setupCategoryDropdown() {
        val categories = arrayOf(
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
            "Fresh Herbs",
            "Personal Care",
            "Home & Cleaning",
            "Fruits & Vegetables",
            "Dairy & Bakery"
        )
        val adapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, categories)
        etProductCategory.setAdapter(adapter)
    }

    private fun setupImageHandlers() {
        btnPickImageFromDevice.setOnClickListener {
            imagePickerLauncher.launch("image/*")
        }

        btnRemoveImage.setOnClickListener {
            selectedBase64Image = null
            etProductImageUrl.setText("")
            cardImagePreview.visibility = View.GONE
            btnRemoveImage.visibility = View.GONE
        }

        etProductImageUrl.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                val url = s?.toString()?.trim() ?: ""
                if (url.isNotEmpty() && selectedBase64Image == null) {
                    cardImagePreview.visibility = View.VISIBLE
                    btnRemoveImage.visibility = View.VISIBLE
                    tvImageBadge.text = "URL Image Preview"
                    LinkResolver.resolveIfNecessary(url, LinkResolver.ResolveCallback { resolvedUrl ->
                        runOnUiThread {
                            Glide.with(this@AddProductActivity)
                                .load(resolvedUrl)
                                .placeholder(R.drawable.ic_box)
                                .error(R.drawable.ic_box)
                                .into(ivProductPreview)
                        }
                    })
                } else if (url.isEmpty() && selectedBase64Image == null) {
                    cardImagePreview.visibility = View.GONE
                    btnRemoveImage.visibility = View.GONE
                }
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    private fun populateFields(product: Product) {
        val displayName = product.productName ?: product.name ?: ""
        etProductName.setText(displayName)
        val priceVal = if (product.unitPrice > 0) product.unitPrice else product.price
        etProductPrice.setText(if (priceVal > 0) priceVal.toString() else "")
        etProductUnit.setText(product.unit ?: "1 kg")
        etProductStock.setText(product.stockQuantity.toString())
        etProductCategory.setText(product.category ?: "Fruits", false)
        etProductDesc.setText(product.description ?: "")
        etProductBrand.setText(product.brand ?: "Local Vendor")
        switchProductActive.isChecked = product.isActive

        val imageSource = product.customImageUrl ?: product.imageUrl ?: ""
        if (imageSource.isNotEmpty()) {
            cardImagePreview.visibility = View.VISIBLE
            btnRemoveImage.visibility = View.VISIBLE
            if (!imageSource.startsWith("http://") && !imageSource.startsWith("https://")) {
                selectedBase64Image = imageSource
                tvImageBadge.text = "Device Image Loaded"
            } else {
                etProductImageUrl.setText(imageSource)
                tvImageBadge.text = "URL Image Loaded"
            }
            ImageUtils.loadProductImage(this, imageSource, ivProductPreview)
        }
    }

    private fun loadProductFromFirestore(productId: String) {
        db.collection("products").document(productId).get()
            .addOnSuccessListener { doc ->
                if (doc.exists()) {
                    val product = doc.toObject(Product::class.java)
                    if (product != null) {
                        populateFields(product)
                    }
                }
            }
    }

    private fun confirmDeleteProduct() {
        val id = editingProductId ?: return
        AlertDialog.Builder(this)
            .setTitle("Delete Product")
            .setMessage("Are you sure you want to remove this product from the catalog?")
            .setPositiveButton("Delete") { _, _ ->
                db.collection("products").document(id).delete()
                db.collection("inventory").document(id).delete()
                Toast.makeText(this, "Product deleted", Toast.LENGTH_SHORT).show()
                finish()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun saveProduct() {
        val name = etProductName.text.toString().trim()
        val priceStr = etProductPrice.text.toString().trim()
        val discountStr = etProductDiscount.text.toString().trim()
        val unit = etProductUnit.text.toString().trim()
        val stockStr = etProductStock.text.toString().trim()
        val category = etProductCategory.text.toString().trim()
        val desc = etProductDesc.text.toString().trim()
        val brand = etProductBrand.text.toString().trim()
        val imageUrlInput = etProductImageUrl.text.toString().trim()
        val isActive = switchProductActive.isChecked

        if (name.isEmpty() || priceStr.isEmpty()) {
            Toast.makeText(this, "Product Name and Price are required", Toast.LENGTH_SHORT).show()
            return
        }

        val price = priceStr.toDoubleOrNull() ?: 0.0
        val discount = discountStr.toDoubleOrNull() ?: 0.0
        val finalPrice = if (discount > 0) price - (price * discount / 100) else price
        val stock = stockStr.toIntOrNull() ?: 50

        val currentUid = FirebaseAuth.getInstance().currentUser?.uid ?: "vendor_user"
        val docId = editingProductId ?: UUID.randomUUID().toString()

        // Choose image source: base64 device upload takes precedence over text URL
        val finalImageSource = if (!selectedBase64Image.isNullOrEmpty()) {
            selectedBase64Image!!
        } else {
            imageUrlInput
        }

        val productMap = mutableMapOf<String, Any>(
            "productId" to docId,
            "id" to docId,
            "name" to name,
            "productName" to name,
            "category" to if (category.isEmpty()) "General" else category,
            "description" to desc,
            "price" to finalPrice,
            "unitPrice" to finalPrice,
            "stockQuantity" to stock,
            "stock" to stock,
            "unit" to if (unit.isEmpty()) "1 kg" else unit,
            "isActive" to isActive,
            "inStock" to (isActive && stock > 0),
            "lastUpdated" to System.currentTimeMillis(),
            "imageUrl" to finalImageSource,
            "customImageUrl" to finalImageSource,
            "brand" to if (brand.isEmpty()) "Local Vendor" else brand,
            "vendorId" to currentUid
        )

        btnSaveProduct.isEnabled = false
        btnSaveProduct.text = "Saving & Syncing..."

        db.collection("products").document(docId).set(productMap, SetOptions.merge())
            .addOnSuccessListener {
                db.collection("inventory").document(docId).set(productMap, SetOptions.merge())
                Toast.makeText(this, "Product Saved & Synced Successfully!", Toast.LENGTH_SHORT).show()
                finish()
            }
            .addOnFailureListener { e ->
                btnSaveProduct.isEnabled = true
                btnSaveProduct.text = "Save & Sync to App"
                Toast.makeText(this, "Error saving product: ${e.message}", Toast.LENGTH_LONG).show()
            }
    }
}
