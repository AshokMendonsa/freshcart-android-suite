package com.freshcart.admin.ui.vendor

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import android.view.Gravity
import android.view.Window
import android.view.WindowManager
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDialog
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.freshcart.admin.R
import com.freshcart.admin.data.Inventory
import com.freshcart.admin.databinding.FragmentInventoryManagerBinding
import com.freshcart.admin.ui.utils.ImageUtils
import com.freshcart.admin.ui.utils.LinkResolver
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import java.util.*
import kotlin.collections.ArrayList
import kotlin.collections.HashMap

class KotlinInventoryManagerFragment : Fragment() {

    private var _binding: FragmentInventoryManagerBinding? = null
    private val binding get() = _binding!!

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()
    // Changed source of truth from "inventory" to "products"
    private val productsRef = db.collection("products")

    private var vendorId: String = "vendor-6Va4jyl4LgaovWg8auplIhN8fGN2"
    private var isAdmin: Boolean = false

    private val allProducts = mutableListOf<Inventory>()
    private val filteredProducts = mutableListOf<Inventory>()
    private lateinit var adapter: ProductAdapter

    private var inventoryListener: ListenerRegistration? = null

    private val PICK_PRODUCT_IMAGE_REQUEST = 1002
    private var selectedProductImageUri: Uri? = null
    private var editProductPreviewImageView: ImageView? = null

    private var currentFilter = "All"
    private var currentSortPosition = 0
    private var currentVendorFilter = "All Vendors"

    // To cache vendor names mapping: userId -> name
    private val vendorNameCache = HashMap<String, String>()

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentInventoryManagerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        vendorId = auth.currentUser?.uid ?: "vendor-6Va4jyl4LgaovWg8auplIhN8fGN2"
        isAdmin = arguments?.getBoolean("isAdmin", false) ?: false

        if (isAdmin) {
            binding.fabAddProduct.visibility = View.GONE
        } else {
            binding.fabAddProduct.visibility = View.VISIBLE
        }

        setupRecyclerView()
        setupListeners()
        fetchVendorsIfAdmin()
        attachLiveInventoryListener()

        if (!isAdmin && arguments?.getBoolean("auto_open_add_product", false) == true) {
            arguments?.putBoolean("auto_open_add_product", false)
            showEditProductBottomSheet(null)
        }
    }

    private fun setupRecyclerView() {
        adapter = ProductAdapter()
        binding.rvInventoryList.apply {
            layoutManager = LinearLayoutManager(context)
            setHasFixedSize(true)
            setItemViewCacheSize(20)
            this.adapter = this@KotlinInventoryManagerFragment.adapter
        }
    }

    private fun setupListeners() {
        binding.swipeRefreshInventory.setOnRefreshListener {
            applyFilters()
            binding.swipeRefreshInventory.isRefreshing = false
        }

        binding.chipGroupFilters.setOnCheckedChangeListener { _, checkedId ->
            currentFilter = when (checkedId) {
                R.id.chipAll -> "All"
                R.id.chipAvailable -> "Available"
                R.id.chipOutOfStock -> "OutOfStock"
                R.id.chipInactive -> "Inactive"
                else -> "All"
            }
            applyFilters()
        }

        binding.etSearchInventory.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { applyFilters() }
            override fun afterTextChanged(s: Editable?) {}
        })

        val sortOptions = arrayOf("Default", "Name: A-Z", "Name: Z-A", "Price: Low-High", "Price: High-Low", "Stock: Low-High")
        binding.btnSortInventory.setOnClickListener { v ->
            val popup = PopupMenu(requireContext(), v)
            sortOptions.forEachIndexed { index, option -> popup.menu.add(0, index, index, option) }
            popup.setOnMenuItemClickListener { item ->
                currentSortPosition = item.itemId
                applyFilters()
                true
            }
            popup.show()
        }

        binding.fabAddProduct.setOnClickListener { showEditProductBottomSheet(null) }

        binding.btnShowAllProducts.setOnClickListener {
            binding.etSearchInventory.setText("")
            binding.chipAll.isChecked = true
            currentFilter = "All"
            currentSortPosition = 0
            if (isAdmin) {
                binding.spinnerVendorFilter.setSelection(0)
                currentVendorFilter = "All Vendors"
            }
            applyFilters()
        }

        binding.btnBack.setOnClickListener {
            if (parentFragmentManager.backStackEntryCount > 0) {
                parentFragmentManager.popBackStack()
            }
        }
    }

    private fun fetchVendorsIfAdmin() {
        if (!isAdmin) return
        
        binding.vendorFilterLayout.visibility = View.VISIBLE
        
        db.collection("users").get().addOnSuccessListener { snapshot ->
            val vendorList = mutableListOf("All Vendors")
            for (doc in snapshot.documents) {
                val role = doc.getString("role")
                if (role == "vendor" || role == "admin") {
                    val id = doc.id
                    val name = doc.getString("name") ?: "Vendor $id"
                    vendorNameCache[id] = name
                    vendorList.add(name)
                }
            }
            
            if (_binding == null) return@addOnSuccessListener
            val spinnerAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_spinner_dropdown_item, vendorList)
            binding.spinnerVendorFilter.adapter = spinnerAdapter
            
            binding.spinnerVendorFilter.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    currentVendorFilter = vendorList[position]
                    applyFilters()
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }
        }
    }

    private fun attachLiveInventoryListener() {
        inventoryListener?.remove()
        binding.swipeRefreshInventory.isRefreshing = true
        
        inventoryListener = productsRef.addSnapshotListener { snapshots, error ->
            if (_binding == null) return@addSnapshotListener
            binding.swipeRefreshInventory.isRefreshing = false

            if (error != null) {
                Toast.makeText(context, "Error: ${error.message}", Toast.LENGTH_SHORT).show()
                return@addSnapshotListener
            }

            allProducts.clear()
            snapshots?.forEach { doc ->
                val item = doc.toObject(Inventory::class.java)
                if (item.productId == null) item.productId = doc.id
                
                if (item.productName == null || item.productName.isEmpty() || item.unitPrice == 0.0) {
                    productsRef.document(doc.id).delete()
                    return@forEach
                }

                if (item.vendorId == null || item.vendorId.isEmpty() || item.vendorId == "vendor-6Va4jyl4LgaovWg8auplIhN8fGN2") {
                    auth.currentUser?.uid?.let { uid ->
                        item.vendorId = uid
                        productsRef.document(doc.id).update("vendorId", uid)
                    }
                }

                if (isAdmin || vendorId == item.vendorId) {
                    allProducts.add(item)
                }
            }
            applyFilters()
        }
    }

    private fun applyFilters() {
        if (_binding == null) return
        
        val query = binding.etSearchInventory.text.toString().trim().lowercase(Locale.getDefault())
        filteredProducts.clear()

        for (item in allProducts) {
            var matchesFilter = when (currentFilter) {
                "Available" -> item.isActive() && item.stockQuantity > 0
                "OutOfStock" -> item.isActive() && item.stockQuantity <= 0
                "Inactive" -> !item.isActive()
                else -> item.isActive()
            }

            val nameMatches = item.productName?.lowercase(Locale.getDefault())?.contains(query) == true
            val catMatches = item.category?.lowercase(Locale.getDefault())?.contains(query) == true
            val matchesSearch = query.isEmpty() || nameMatches || catMatches
            
            // Check vendor filter
            var matchesVendor = true
            if (isAdmin && currentVendorFilter != "All Vendors") {
                val itemVendorName = vendorNameCache[item.vendorId] ?: "Vendor ${item.vendorId}"
                if (itemVendorName != currentVendorFilter) {
                    matchesVendor = false
                }
            }

            if (matchesFilter && matchesSearch && matchesVendor) {
                filteredProducts.add(item)
            }
        }

        when (currentSortPosition) {
            1 -> filteredProducts.sortBy { it.productName?.lowercase(Locale.getDefault()) }
            2 -> filteredProducts.sortByDescending { it.productName?.lowercase(Locale.getDefault()) }
            3 -> filteredProducts.sortBy { it.unitPrice }
            4 -> filteredProducts.sortByDescending { it.unitPrice }
            5 -> filteredProducts.sortBy { it.stockQuantity }
        }

        adapter.notifyDataSetChanged()
    }


    private fun showEditProductBottomSheet(product: Inventory?) {
        try {
            val safeContext = context ?: return
            val activity = activity ?: return

            // Use AppCompatDialog - zero Material theme dependency
            val dialog = AppCompatDialog(activity)
            dialog.supportRequestWindowFeature(Window.FEATURE_NO_TITLE)

            val sheetView = LayoutInflater.from(activity).inflate(R.layout.dialog_edit_product_bottom_sheet, null)
            dialog.setContentView(sheetView)

            // Make it slide up from bottom like a bottom sheet
            dialog.window?.apply {
                setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT)
                setGravity(Gravity.BOTTOM)
                setBackgroundDrawableResource(android.R.color.transparent)
            }

            val tvTitle = sheetView.findViewById<TextView>(R.id.tvBottomSheetTitle)
            val tvSubtitle = sheetView.findViewById<TextView>(R.id.tvBottomSheetSubtitle)
            val btnDismiss = sheetView.findViewById<ImageView>(R.id.btnDismissDialog)
            btnDismiss?.setOnClickListener { dialog.dismiss() }

            val etImageUrl = sheetView.findViewById<EditText>(R.id.etProductImageUrl)
            val etName = sheetView.findViewById<EditText>(R.id.etProductName)
            val etDesc = sheetView.findViewById<EditText>(R.id.etProductDesc)
            val etBrand = sheetView.findViewById<EditText>(R.id.etProductBrand)
            val etUnit = sheetView.findViewById<EditText>(R.id.etProductUnit)
            val spinnerCategory = sheetView.findViewById<Spinner>(R.id.spinnerProductCategory)
            val etCustomCategory = sheetView.findViewById<EditText>(R.id.etCustomProductCategory)
            val etPrice = sheetView.findViewById<EditText>(R.id.etProductPrice)
            val etStock = sheetView.findViewById<EditText>(R.id.etProductStock)
            val switchInStock = sheetView.findViewById<SwitchCompat>(R.id.switchProductInStock)
            val switchActive = sheetView.findViewById<SwitchCompat>(R.id.switchProductActive)
            val btnDelete = sheetView.findViewById<View>(R.id.btnDeleteProduct)
            val btnSave = sheetView.findViewById<View>(R.id.btnSaveProduct)

            val ivEditProductPreview = sheetView.findViewById<ImageView>(R.id.ivEditProductPreview)
            val btnChangeProductImage = sheetView.findViewById<Button>(R.id.btnChangeProductImage)

            etImageUrl.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val url = s?.toString()?.trim()
                    if (!url.isNullOrEmpty() && selectedProductImageUri == null) {
                        LinkResolver.resolveIfNecessary(url, LinkResolver.ResolveCallback { resolvedUrl ->
                            if (url != resolvedUrl && etImageUrl.text.toString().trim() == url) {
                                etImageUrl.setText(resolvedUrl)
                            }
                            if (isAdded && context != null) {
                                ImageUtils.loadProductImage(safeContext, resolvedUrl, ivEditProductPreview)
                            }
                        })
                    }
                }
            })

            selectedProductImageUri = null
            editProductPreviewImageView = ivEditProductPreview

            val isEdit = product != null
            val categories = listOf(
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
                "Other (Custom)"
            )
            spinnerCategory.adapter = ArrayAdapter(safeContext, android.R.layout.simple_spinner_dropdown_item, categories)

            spinnerCategory.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    etCustomCategory.visibility = if (position == categories.size - 1) View.VISIBLE else View.GONE
                }
                override fun onNothingSelected(parent: AdapterView<*>?) {}
            }

            if (isEdit) {
                tvTitle?.text = "Edit Product Details"
                tvSubtitle?.text = "Editing '${product?.productName ?: "Item"}' • Syncs live to Customer App"

                etImageUrl.setText(product?.customImageUrl ?: "")
                etName.setText(product?.productName ?: "")
                etDesc.setText(product?.description ?: "")
                etBrand.setText(product?.brand ?: "")
                etUnit.setText(if (!product?.unit.isNullOrEmpty()) product?.unit else "1 kg")

                val cat = product?.category ?: ""
                var catIndex = categories.indexOf(cat)
                if (catIndex < 0) {
                    catIndex = categories.indexOfFirst { it.equals(cat, ignoreCase = true) }
                }
                if (catIndex < 0 && (cat.contains("dairy", ignoreCase = true) || cat.contains("egg", ignoreCase = true))) {
                    catIndex = categories.indexOf("Dairy & Eggs")
                }
                if (catIndex < 0 && (cat.contains("baker", ignoreCase = true) || cat.contains("bread", ignoreCase = true))) {
                    catIndex = categories.indexOf("Bakery & Bread")
                }
                if (catIndex < 0 && (cat.contains("meat", ignoreCase = true) || cat.contains("seafood", ignoreCase = true))) {
                    catIndex = categories.indexOf("Meat & Seafood")
                }
                if (catIndex < 0 && (cat.contains("snack", ignoreCase = true) || cat.contains("munch", ignoreCase = true))) {
                    catIndex = categories.indexOf("Snacks & Munchies")
                }
                if (catIndex < 0 && (cat.contains("grain", ignoreCase = true) || cat.contains("rice", ignoreCase = true))) {
                    catIndex = categories.indexOf("Grains & Rice")
                }
                if (catIndex < 0 && cat.contains("frozen", ignoreCase = true)) {
                    catIndex = categories.indexOf("Frozen Foods")
                }
                if (catIndex < 0 && (cat.contains("canned", ignoreCase = true) || cat.contains("jar", ignoreCase = true))) {
                    catIndex = categories.indexOf("Canned & Jarred")
                }
                if (catIndex < 0 && (cat.contains("herb", ignoreCase = true) || cat.contains("spice", ignoreCase = true))) {
                    catIndex = categories.indexOf("Fresh Herbs")
                }

                if (catIndex >= 0) {
                    spinnerCategory.setSelection(catIndex)
                } else {
                    spinnerCategory.setSelection(categories.size - 1)
                    etCustomCategory.setText(cat)
                    etCustomCategory.visibility = View.VISIBLE
                }

                etPrice.setText(product?.unitPrice.toString())
                etStock.setText(product?.stockQuantity.toString())
                switchInStock.isChecked = (product?.stockQuantity ?: 0) > 0
                switchActive.isChecked = product?.isActive() ?: true
                btnDelete.visibility = View.VISIBLE

                var imageUrl = product?.customImageUrl
                if (imageUrl.isNullOrEmpty()) imageUrl = getProductImageUrl(product?.category, product?.productName)
                ImageUtils.loadProductImage(safeContext, imageUrl, ivEditProductPreview)
            } else {
                tvTitle?.text = "Add New Product"
                tvSubtitle?.text = "Create new catalog item • Syncs live to Customer App"

                btnDelete.visibility = View.GONE
                switchInStock.isChecked = true
                switchActive.isChecked = true
                etUnit.setText("1 kg")
                etBrand.setText("Local Vendor")
                ivEditProductPreview.setImageResource(R.drawable.ic_box_minimal)
            }

            btnChangeProductImage.setOnClickListener {
                try {
                    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "image/*"
                    }
                    startActivityForResult(Intent.createChooser(intent, "Select Product Image"), PICK_PRODUCT_IMAGE_REQUEST)
                } catch (e: Exception) {
                    try {
                        val fallbackIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                            type = "image/*"
                        }
                        startActivityForResult(Intent.createChooser(fallbackIntent, "Select Product Image"), PICK_PRODUCT_IMAGE_REQUEST)
                    } catch (ex: Exception) {
                        Toast.makeText(safeContext, "Unable to open image picker", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            switchInStock.setOnCheckedChangeListener { _, isChecked ->
                if (!isChecked) etStock.setText("0")
                else if (etStock.text.isNullOrEmpty() || etStock.text.toString() == "0") etStock.setText("15")
            }

            btnDelete.setOnClickListener {
                AlertDialog.Builder(activity)
                    .setTitle("Delete Product?")
                    .setMessage("Are you sure you want to delete this product? It will be deactivated from both the Customer App and Support App.")
                    .setPositiveButton("Delete") { _, _ ->
                        product?.productId?.let { pid ->
                            productsRef.document(pid).update("isActive", false).addOnSuccessListener {
                                db.collection("inventory").document(pid).set(
                                    hashMapOf("isActive" to false, "lastUpdated" to System.currentTimeMillis()), SetOptions.merge()
                                )
                                if (_binding != null && isAdded) {
                                    Toast.makeText(safeContext, "Product deleted successfully", Toast.LENGTH_SHORT).show()
                                    dialog.dismiss()
                                }
                            }
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }

            btnSave.setOnClickListener {
                val name = etName.text.toString().trim()
                val desc = etDesc.text.toString().trim()
                val category = if (spinnerCategory.selectedItemPosition == categories.size - 1) {
                    etCustomCategory.text.toString().trim()
                } else {
                    spinnerCategory.selectedItem.toString()
                }
                val priceStr = etPrice.text.toString().trim()
                val stockStr = etStock.text.toString().trim()

                if (name.isEmpty() || category.isEmpty() || priceStr.isEmpty() || stockStr.isEmpty()) {
                    Toast.makeText(safeContext, "Please fill in all required fields (Name, Category, Price, Stock)", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }

                val price = priceStr.toDoubleOrNull() ?: 0.0
                var stock = stockStr.toIntOrNull() ?: 0
                val inStock = switchInStock.isChecked

                if (inStock && stock <= 0) stock = 15
                else if (!inStock) stock = 0

                val docId = if (isEdit) product!!.productId else productsRef.document().id

                var customImgUrl = etImageUrl.text.toString().trim()
                if (customImgUrl.isEmpty()) customImgUrl = product?.customImageUrl ?: ""
                if (selectedProductImageUri != null) {
                    val base64 = ImageUtils.uriToBase64(safeContext, selectedProductImageUri)
                    if (base64 != null) customImgUrl = base64
                }

                var brand = etBrand.text.toString().trim()
                if (brand.isEmpty()) brand = "Local Vendor"

                var unit = etUnit.text.toString().trim()
                if (unit.isEmpty()) unit = "1 kg"

                val pVendorId = if (isEdit) product!!.vendorId else vendorId

                val newProduct = Inventory(
                    docId, name, category, desc, price, stock, pVendorId,
                    switchActive.isChecked, System.currentTimeMillis(), customImgUrl, unit, brand
                )

                productsRef.document(docId).set(newProduct).addOnSuccessListener {
                    db.collection("inventory").document(docId).set(newProduct, SetOptions.merge())
                    if (_binding != null && isAdded) {
                        Toast.makeText(safeContext, if (isEdit) "Product updated & synced to app!" else "Product added to catalog!", Toast.LENGTH_SHORT).show()
                        dialog.dismiss()
                    }
                }.addOnFailureListener { e ->
                    if (_binding != null && isAdded) Toast.makeText(safeContext, "Save failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }

            dialog.show()
        } catch (e: Exception) {
            e.printStackTrace()
            android.util.Log.e("EditDialog", "CRASH opening edit dialog", e)
            if (_binding != null && context != null) {
                Toast.makeText(requireContext(), "Error opening edit dialog: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == PICK_PRODUCT_IMAGE_REQUEST && resultCode == Activity.RESULT_OK && data?.data != null) {
            selectedProductImageUri = data.data
            editProductPreviewImageView?.setImageURI(selectedProductImageUri)
        }
    }

    override fun onResume() {
        super.onResume()
        (activity as? AppCompatActivity)?.supportActionBar?.hide()
    }

    override fun onStop() {
        super.onStop()
        (activity as? AppCompatActivity)?.supportActionBar?.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        inventoryListener?.remove()
        inventoryListener = null
        _binding = null
    }

    companion object {
        @JvmStatic
        fun getProductImageUrl(category: String?, name: String?): String {
            val cat = category?.lowercase(Locale.getDefault()) ?: ""
            val nm = name?.lowercase(Locale.getDefault()) ?: ""
            
            return when {
                cat.contains("fruit") || nm.contains("apple") || nm.contains("banana") || nm.contains("mango") || nm.contains("berry") -> 
                    "https://images.unsplash.com/photo-1619546813926-a78fa6372cd2?auto=format&fit=crop&w=200&q=80"
                cat.contains("veg") || nm.contains("tomato") || nm.contains("potato") || nm.contains("onion") || nm.contains("carrot") -> 
                    "https://images.unsplash.com/photo-1566385101042-1a0aa0c1268c?auto=format&fit=crop&w=200&q=80"
                cat.contains("bread") || cat.contains("bakery") || nm.contains("bun") -> 
                    "https://images.unsplash.com/photo-1509440159596-0249088772ff?auto=format&fit=crop&w=200&q=80"
                cat.contains("dairy") || cat.contains("milk") || nm.contains("cheese") || nm.contains("yogurt") -> 
                    "https://images.unsplash.com/photo-1550583724-b2692b85b150?auto=format&fit=crop&w=200&q=80"
                cat.contains("bev") || nm.contains("cola") || nm.contains("soda") || nm.contains("juice") -> 
                    "https://images.unsplash.com/photo-1622483767028-3f66f32aef97?auto=format&fit=crop&w=200&q=80"
                cat.contains("snack") || nm.contains("chips") || nm.contains("cookie") -> 
                    "https://images.unsplash.com/photo-1599490659273-1d519d742857?auto=format&fit=crop&w=200&q=80"
                cat.contains("meat") || nm.contains("chicken") || nm.contains("beef") -> 
                    "https://images.unsplash.com/photo-1607623814075-e51df1bdc82f?auto=format&fit=crop&w=200&q=80"
                else -> "https://images.unsplash.com/photo-1542838132-92c53300491e?auto=format&fit=crop&w=200&q=80"
            }
        }
    }

    inner class ProductAdapter : RecyclerView.Adapter<ProductAdapter.ProductViewHolder>() {

        inner class ProductViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val tvName: TextView = itemView.findViewById(R.id.tvProductName)
            val tvCategory: TextView = itemView.findViewById(R.id.tvProductCategory)
            val tvVendorName: TextView = itemView.findViewById(R.id.tvVendorName)
            val tvDesc: TextView = itemView.findViewById(R.id.tvProductDesc)
            val tvPrice: TextView = itemView.findViewById(R.id.tvProductPrice)
            val tvStock: TextView = itemView.findViewById(R.id.tvProductStock)
            val switchStatus: SwitchCompat = itemView.findViewById(R.id.switchProductStatus)
            val switchActive: SwitchCompat = itemView.findViewById(R.id.switchProductActive)
            val ivProductImage: ImageView = itemView.findViewById(R.id.ivProductImage)
            val btnEdit: ImageView = itemView.findViewById(R.id.btnEdit)
            val btnDelete: ImageView = itemView.findViewById(R.id.btnDelete)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProductViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.list_item_product, parent, false)
            return ProductViewHolder(view)
        }

        override fun onBindViewHolder(holder: ProductViewHolder, position: Int) {
            val item = filteredProducts[position]

            holder.tvName.text = item.productName
            holder.tvCategory.text = "Category: ${item.category}"
            
            val vName = vendorNameCache[item.vendorId] ?: "Unknown"
            holder.tvVendorName.text = "Vendor: $vName"
            
            holder.tvDesc.text = if (TextUtils.isEmpty(item.description)) "No description" else item.description
            holder.tvPrice.text = com.freshcart.admin.utils.CurrencyUtils.formatRupee(item.unitPrice)
            
            val qty = item.stockQuantity
            holder.tvStock.text = if (qty > 0) "Stock: $qty units" else "OUT OF STOCK"
            holder.tvStock.setTextColor(ContextCompat.getColor(holder.itemView.context, if (qty > 0) R.color.text_secondary else android.R.color.holo_red_dark))

            holder.switchStatus.setOnCheckedChangeListener(null)
            holder.switchStatus.isChecked = qty > 0
            holder.switchStatus.setOnCheckedChangeListener { _, isChecked ->
                val newQty = if (isChecked) 15 else 0
                productsRef.document(item.productId).update("stockQuantity", newQty).addOnSuccessListener {
                    db.collection("inventory").document(item.productId).set(
                        hashMapOf("stockQuantity" to newQty, "lastUpdated" to System.currentTimeMillis()), SetOptions.merge()
                    )
                    if (_binding != null) {
                        item.stockQuantity = newQty
                        holder.tvStock.text = if (newQty > 0) "Stock: $newQty units" else "OUT OF STOCK"
                        holder.tvStock.setTextColor(ContextCompat.getColor(holder.itemView.context, if (newQty > 0) R.color.text_secondary else android.R.color.holo_red_dark))
                        val statusStr = if (isChecked) "in stock!" else "out of stock."
                        Toast.makeText(context, "${item.productName} $statusStr", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            holder.switchActive.setOnCheckedChangeListener(null)
            holder.switchActive.isChecked = item.isActive()
            holder.switchActive.setOnCheckedChangeListener { _, isChecked ->
                productsRef.document(item.productId).update("isActive", isChecked).addOnSuccessListener {
                    db.collection("inventory").document(item.productId).set(
                        hashMapOf("isActive" to isChecked, "lastUpdated" to System.currentTimeMillis()), SetOptions.merge()
                    )
                    if (_binding != null) {
                        item.setIsActive(isChecked)
                        val activeStr = if (isChecked) "is now Visible" else "is now Hidden"
                        Toast.makeText(context, "${item.productName} $activeStr", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            var imageUrl = item.customImageUrl
            if (imageUrl.isNullOrEmpty()) imageUrl = getProductImageUrl(item.category, item.productName)
            ImageUtils.loadProductImage(holder.itemView.context, imageUrl, holder.ivProductImage)

            holder.btnEdit.setOnClickListener { showEditProductBottomSheet(item) }
            holder.btnDelete.setOnClickListener {
                AlertDialog.Builder(holder.itemView.context)
                    .setTitle("Delete Product")
                    .setMessage("Are you sure you want to delete this product?")
                    .setPositiveButton("Delete") { _, _ ->
                        productsRef.document(item.productId).delete().addOnSuccessListener {
                            db.collection("inventory").document(item.productId).delete()
                            Toast.makeText(holder.itemView.context, "Deleted", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }

        override fun getItemCount() = filteredProducts.size
    }
}
