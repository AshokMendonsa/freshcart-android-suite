package com.example.freshcart.ui.customer

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.freshcart.R
import com.example.freshcart.firebase.FirebaseManager
import com.example.freshcart.firebase.UserRepository
import com.example.freshcart.utils.NavigationUtils
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.utils.WindowUtils
import com.google.firebase.auth.FirebaseAuth
import android.content.Context
import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import org.json.JSONArray
import org.json.JSONObject
import java.util.*

class CustomerProfileActivity : AppCompatActivity() {

    private lateinit var etName: EditText
    private lateinit var etPhone: EditText
    private lateinit var etEmail: EditText
    private lateinit var etAddress: EditText
    private lateinit var ivProfileAvatar: ImageView
    private lateinit var btnEditAvatarPhoto: ImageView

    // Saved Bank & Payment Views
    private lateinit var layoutNoProfilePaymentMethods: View
    private lateinit var layoutPopulatedProfilePaymentMethods: LinearLayout
    private lateinit var btnAddProfilePaymentBtn: Button
    private lateinit var btnAddProfilePaymentHeader: TextView

    private var currentAvatarUrl: String? = null
    private val db = FirebaseFirestore.getInstance()
    private var uid: String = ""

    // Gallery Picker
    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val inputStream = contentResolver.openInputStream(uri)
                val originalBitmap = android.graphics.BitmapFactory.decodeStream(inputStream)
                inputStream?.close()

                if (originalBitmap != null) {
                    val maxDim = 400
                    val width = originalBitmap.width
                    val height = originalBitmap.height
                    val scale = Math.min(maxDim.toFloat() / width, maxDim.toFloat() / height).coerceAtMost(1.0f)
                    val scaledBitmap = if (scale < 1.0f) {
                        android.graphics.Bitmap.createScaledBitmap(
                            originalBitmap,
                            (width * scale).toInt(),
                            (height * scale).toInt(),
                            true
                        )
                    } else {
                        originalBitmap
                    }

                    val baos = java.io.ByteArrayOutputStream()
                    scaledBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, baos)
                    val bytes = baos.toByteArray()
                    val base64String = "data:image/jpeg;base64," + android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)

                    currentAvatarUrl = base64String
                    com.bumptech.glide.Glide.with(this)
                        .load(scaledBitmap)
                        .circleCrop()
                        .into(ivProfileAvatar)

                    saveAvatarUrl(base64String)
                    SessionManager(this).setUserAvatar(base64String)
                    Toast.makeText(this, "Profile photo updated!", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(this, "Failed to process photo: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_customer_profile_edit)
        
        uid = FirebaseAuth.getInstance().currentUser?.uid ?: ""
        if (uid.isEmpty()) {
            uid = SessionManager(this).firebaseUid
        }

        findViewById<View>(R.id.btnHeaderCart)?.setOnClickListener {
            NavigationUtils.openCartTab(this)
        }

        WindowUtils.setLightStatusBar(this)
        findViewById<ImageView>(R.id.btnBack).setOnClickListener { finish() }

        initializeViews()
        loadSavedProfile()
        loadSavedPaymentDetails()
        setupListeners()
    }

    private fun initializeViews() {
        etName = findViewById(R.id.etTabProfileName)
        etPhone = findViewById(R.id.etTabProfilePhone)
        etEmail = findViewById(R.id.etTabProfileEmail)
        etAddress = findViewById(R.id.etTabProfileAddress)
        ivProfileAvatar = findViewById(R.id.ivProfileAvatar)
        btnEditAvatarPhoto = findViewById(R.id.btnEditAvatarPhoto)

        layoutNoProfilePaymentMethods = findViewById(R.id.layoutNoProfilePaymentMethods)
        layoutPopulatedProfilePaymentMethods = findViewById(R.id.layoutPopulatedProfilePaymentMethods)
        btnAddProfilePaymentBtn = findViewById(R.id.btnAddProfilePaymentBtn)
        btnAddProfilePaymentHeader = findViewById(R.id.btnAddProfilePaymentHeader)
    }

    private fun loadSavedProfile() {
        val session = SessionManager(this)
        val currentUser = FirebaseAuth.getInstance().currentUser

        var name = session.userName
        var email = session.userEmail
        val phone = session.userPhone
        val address = session.userAddress
        val localAvatar = session.userAvatar

        if (email.isNullOrEmpty() && currentUser != null) {
            email = currentUser.email ?: ""
        }

        etName.setText(name ?: "")
        etEmail.setText(email ?: "")
        etPhone.setText(phone ?: "")
        etAddress.setText(address ?: "")

        // 1. Instantly load local cached avatar
        if (!localAvatar.isNullOrEmpty()) {
            currentAvatarUrl = localAvatar
            UserRepository.loadProfileImage(this, localAvatar, ivProfileAvatar)
        }

        val uid = currentUser?.uid ?: session.firebaseUid
        if (!uid.isNullOrEmpty()) {
            UserRepository.getUserDocument(uid, { user ->
                if (user != null) {
                    val fetchedName = user.name ?: ""
                    val fetchedEmail = user.email ?: ""
                    val fetchedPhone = user.phone ?: ""
                    val fetchedAddress = user.address ?: ""
                    val fetchedAvatar = user.profileImageUrl

                    if (fetchedName.isNotEmpty()) etName.setText(fetchedName)
                    if (fetchedEmail.isNotEmpty()) etEmail.setText(fetchedEmail)
                    if (fetchedPhone.isNotEmpty()) etPhone.setText(fetchedPhone)
                    if (fetchedAddress.isNotEmpty()) etAddress.setText(fetchedAddress)

                    if (!fetchedAvatar.isNullOrEmpty()) {
                        currentAvatarUrl = fetchedAvatar
                        UserRepository.loadProfileImage(this, fetchedAvatar, ivProfileAvatar)
                        session.setUserAvatar(fetchedAvatar)
                    }

                    session.updateUserProfile(fetchedName, fetchedPhone, fetchedEmail, fetchedAddress)
                }
            }, null)
        }
    }

    private fun setupListeners() {
        findViewById<Button>(R.id.btnTabSaveProfile)?.setOnClickListener { saveProfile() }

        val openPaymentDialog = View.OnClickListener {
            showAddPaymentDetailsBottomSheet(null)
        }
        btnAddProfilePaymentBtn.setOnClickListener(openPaymentDialog)
        btnAddProfilePaymentHeader.setOnClickListener(openPaymentDialog)

        val openPhotoOptions = View.OnClickListener {
            showAvatarOptionsDialog()
        }
        ivProfileAvatar.setOnClickListener(openPhotoOptions)
        btnEditAvatarPhoto.setOnClickListener(openPhotoOptions)
    }

    private fun showAvatarOptionsDialog() {
        val bottomSheet = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val sheetView = layoutInflater.inflate(R.layout.layout_bottom_sheet_avatar_picker, null)
        bottomSheet.setContentView(sheetView)

        sheetView.findViewById<View>(R.id.btnOptionGallery)?.setOnClickListener {
            bottomSheet.dismiss()
            pickImageLauncher.launch("image/*")
        }

        sheetView.findViewById<View>(R.id.btnOptionFarmer)?.setOnClickListener {
            bottomSheet.dismiss()
            applyPresetAvatar("https://api.dicebear.com/7.x/avataaars/png?seed=Farmer")
        }

        sheetView.findViewById<View>(R.id.btnOptionChef)?.setOnClickListener {
            bottomSheet.dismiss()
            applyPresetAvatar("https://api.dicebear.com/7.x/avataaars/png?seed=Chef")
        }

        sheetView.findViewById<View>(R.id.btnOptionVip)?.setOnClickListener {
            bottomSheet.dismiss()
            val isElite = com.example.freshcart.utils.SessionManager(this).isElite
            if (!isElite) {
                androidx.appcompat.app.AlertDialog.Builder(this)
                    .setTitle("VIP Gold Exclusive")
                    .setMessage("The VIP Gold Avatar is an exclusive perk reserved for FreshCart VIP Elite members.\n\nWould you like to upgrade your membership?")
                    .setPositiveButton("Upgrade to VIP") { _, _ ->
                        startActivity(Intent(this, com.example.freshcart.ui.profile.KotlinVipSubscriptionActivity::class.java))
                    }
                    .setNegativeButton("Maybe Later", null)
                    .show()
            } else {
                applyPresetAvatar("https://api.dicebear.com/7.x/avataaars/png?seed=VIPGold")
            }
        }

        sheetView.findViewById<View>(R.id.btnOptionEco)?.setOnClickListener {
            bottomSheet.dismiss()
            applyPresetAvatar("https://api.dicebear.com/7.x/avataaars/png?seed=EcoShopper")
        }

        sheetView.findViewById<View>(R.id.btnOptionRemove)?.setOnClickListener {
            bottomSheet.dismiss()
            ivProfileAvatar.setImageResource(R.drawable.ic_profile)
            currentAvatarUrl = ""
            saveAvatarUrl("")
            SessionManager(this).setUserAvatar("")
            Toast.makeText(this, "Profile photo removed", Toast.LENGTH_SHORT).show()
        }

        bottomSheet.show()
    }

    private fun applyPresetAvatar(url: String) {
        currentAvatarUrl = url
        UserRepository.loadProfileImage(this, url, ivProfileAvatar)
        saveAvatarUrl(url)
        SessionManager(this).setUserAvatar(url)
        Toast.makeText(this, "Avatar updated!", Toast.LENGTH_SHORT).show()
    }

    private fun saveAvatarUrl(url: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: SessionManager(this).firebaseUid
        if (!uid.isNullOrEmpty()) {
            UserRepository.updateProfileImage(uid, url, null, null)
        }
    }

    private fun saveProfile() {
        val name = etName.text.toString().trim()
        val phone = etPhone.text.toString().trim()
        val email = etEmail.text.toString().trim()
        val address = etAddress.text.toString().trim()

        if (name.isEmpty()) {
            etName.error = "Name is required"
            etName.requestFocus()
            return
        }

        val session = SessionManager(this)
        val currentUser = FirebaseAuth.getInstance().currentUser
        val originalEmail = currentUser?.email ?: session.userEmail ?: ""
        val isEmailChanged = email.isNotEmpty() && !email.equals(originalEmail, ignoreCase = true)

        session.updateUserProfile(name, phone, email, address)
        if (currentAvatarUrl != null) {
            session.setUserAvatar(currentAvatarUrl)
        }

        val uid = currentUser?.uid ?: session.firebaseUid
        if (!uid.isNullOrEmpty()) {
            UserRepository.updateUserField(uid, "email", email, null, null)
            UserRepository.updateUserField(uid, "address", address, null, null)
            UserRepository.updateProfile(uid, name, phone, currentAvatarUrl,
                { 
                    if (isEmailChanged && currentUser != null) {
                        // Send Firebase Auth email verification link before updating
                        try {
                            currentUser.verifyBeforeUpdateEmail(email)
                                .addOnSuccessListener {
                                    AlertDialog.Builder(this)
                                        .setTitle("Verification Link Sent")
                                        .setMessage("A verification link has been sent to $email.\n\nPlease check your inbox and click the verification link to confirm your new login email. Once confirmed, you can log in directly using $email.")
                                        .setPositiveButton("OK") { _, _ -> finish() }
                                        .setCancelable(false)
                                        .show()
                                }
                                .addOnFailureListener { e ->
                                    if (e is com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException) {
                                        Toast.makeText(this, "Recent login required to update email. Please sign in again.", Toast.LENGTH_LONG).show()
                                        finish()
                                    } else {
                                        currentUser.updateEmail(email)
                                            .addOnSuccessListener {
                                                currentUser.sendEmailVerification()
                                                Toast.makeText(this, "Verification link sent to $email!", Toast.LENGTH_LONG).show()
                                                finish()
                                            }
                                            .addOnFailureListener {
                                                Toast.makeText(this, "Profile saved. Note: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                                finish()
                                            }
                                    }
                                }
                        } catch (e: Exception) {
                            Toast.makeText(this, "Profile updated successfully!", Toast.LENGTH_SHORT).show()
                            finish()
                        }
                    } else {
                        Toast.makeText(this, "Profile updated successfully!", Toast.LENGTH_SHORT).show() 
                        finish()
                    }
                },
                { err -> Toast.makeText(this, "Save failed: $err", Toast.LENGTH_SHORT).show() }
            )
        } else {
             Toast.makeText(this, "Profile updated locally!", Toast.LENGTH_SHORT).show() 
             finish()
        }
    }

    // SAVED BANK & PAYMENT DETAILS (PROFILE SETTINGS)

    private fun getSavedPaymentMethodsPref(): MutableList<SavedPaymentMethod> {
        val prefs = getSharedPreferences("freshcart_payment_prefs", Context.MODE_PRIVATE)
        val jsonStr = prefs.getString("saved_methods_$uid", "[]") ?: "[]"
        val list = mutableListOf<SavedPaymentMethod>()
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    SavedPaymentMethod(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        type = obj.optString("type", "BANK"),
                        title = obj.optString("title"),
                        subtitle = obj.optString("subtitle"),
                        detail1 = obj.optString("detail1"),
                        detail2 = obj.optString("detail2"),
                        detail3 = obj.optString("detail3")
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    private fun savePaymentMethodsPref(list: List<SavedPaymentMethod>) {
        val prefs = getSharedPreferences("freshcart_payment_prefs", Context.MODE_PRIVATE)
        val arr = JSONArray()
        for (item in list) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("type", item.type)
                put("title", item.title)
                put("subtitle", item.subtitle)
                put("detail1", item.detail1)
                put("detail2", item.detail2)
                put("detail3", item.detail3)
            }
            arr.put(obj)
        }
        prefs.edit().putString("saved_methods_$uid", arr.toString()).apply()

        // Sync with Firestore profile
        if (uid.isNotEmpty()) {
            val syncMap = hashMapOf<String, Any>(
                "savedPaymentDetails" to arr.toString()
            )
            db.collection("users").document(uid).set(syncMap, SetOptions.merge())
        }
    }

    private fun loadSavedPaymentDetails() {
        if (uid.isEmpty()) return
        val methods = getSavedPaymentMethodsPref()
        if (methods.isEmpty()) {
            db.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    val remoteJson = doc.getString("savedPaymentDetails")
                    if (!remoteJson.isNullOrEmpty()) {
                        val prefs = getSharedPreferences("freshcart_payment_prefs", Context.MODE_PRIVATE)
                        prefs.edit().putString("saved_methods_$uid", remoteJson).apply()
                        displayPaymentMethods(getSavedPaymentMethodsPref())
                    } else {
                        displayPaymentMethods(emptyList())
                    }
                }
                .addOnFailureListener {
                    displayPaymentMethods(emptyList())
                }
        } else {
            displayPaymentMethods(methods)
        }
    }

    private fun displayPaymentMethods(methods: List<SavedPaymentMethod>) {
        if (methods.isEmpty()) {
            layoutNoProfilePaymentMethods.visibility = View.VISIBLE
            layoutPopulatedProfilePaymentMethods.visibility = View.GONE
            layoutPopulatedProfilePaymentMethods.removeAllViews()
        } else {
            layoutNoProfilePaymentMethods.visibility = View.GONE
            layoutPopulatedProfilePaymentMethods.visibility = View.VISIBLE
            layoutPopulatedProfilePaymentMethods.removeAllViews()

            for (m in methods) {
                val cardView = LayoutInflater.from(this).inflate(R.layout.item_saved_payment_method, layoutPopulatedProfilePaymentMethods, false)
                val txtTitle = cardView.findViewById<TextView>(R.id.txtSavedMethodTitle)
                val txtSub = cardView.findViewById<TextView>(R.id.txtSavedMethodSubtitle)
                val txtDetail = cardView.findViewById<TextView>(R.id.txtSavedMethodDetail)
                val ivIcon = cardView.findViewById<ImageView>(R.id.ivSavedMethodIcon)
                val layoutIconCircle = cardView.findViewById<FrameLayout>(R.id.layoutSavedIconCircle)

                txtTitle.text = m.title
                txtSub.text = m.subtitle
                txtDetail.text = if (m.detail1.isNotEmpty()) m.detail1 else "Saved Payment Detail"

                when (m.type) {
                    "BANK" -> {
                        ivIcon.setImageResource(R.drawable.ic_bank_generic)
                        ivIcon.setColorFilter(Color.parseColor("#2563EB"))
                        layoutIconCircle.setBackgroundResource(R.drawable.bg_circle_blue_light)
                    }
                    "UPI" -> {
                        ivIcon.setImageResource(R.drawable.ic_bhim)
                        ivIcon.setColorFilter(Color.parseColor("#16A34A"))
                        layoutIconCircle.setBackgroundResource(R.drawable.bg_circle_green_light)
                    }
                    "CARD" -> {
                        ivIcon.setImageResource(R.drawable.ic_cred)
                        ivIcon.setColorFilter(Color.parseColor("#7C3AED"))
                        layoutIconCircle.setBackgroundResource(R.drawable.bg_circle_purple_light)
                    }
                }

                // Edit or Delete options
                cardView.setOnClickListener {
                    val options = arrayOf("Edit Details", "Delete Method", "Cancel")
                    AlertDialog.Builder(this)
                        .setTitle(m.title)
                        .setItems(options) { _, which ->
                            when (which) {
                                0 -> showAddPaymentDetailsBottomSheet(m)
                                1 -> deletePaymentMethod(m)
                            }
                        }
                        .show()
                }

                layoutPopulatedProfilePaymentMethods.addView(cardView)
            }
        }
    }

    private fun deletePaymentMethod(method: SavedPaymentMethod) {
        val list = getSavedPaymentMethodsPref()
        list.removeAll { it.id == method.id }
        savePaymentMethodsPref(list)
        displayPaymentMethods(list)
        Toast.makeText(this, "Payment detail removed", Toast.LENGTH_SHORT).show()
    }

    private fun showAddPaymentDetailsBottomSheet(existingItem: SavedPaymentMethod?) {
        val dialog = BottomSheetDialog(this)
        val dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_add_bank_payment_details, null)
        dialog.setContentView(dialogView)

        val tvTitle = dialogView.findViewById<TextView>(R.id.tvDialogTitle)
        val btnClose = dialogView.findViewById<ImageView>(R.id.btnDialogClose)
        val rgType = dialogView.findViewById<RadioGroup>(R.id.rgPaymentType)
        val rbBank = dialogView.findViewById<RadioButton>(R.id.rbBank)
        val rbUpi = dialogView.findViewById<RadioButton>(R.id.rbUpi)
        val rbCard = dialogView.findViewById<RadioButton>(R.id.rbCard)

        val layoutBankForm = dialogView.findViewById<View>(R.id.layoutBankForm)
        val layoutUpiForm = dialogView.findViewById<View>(R.id.layoutUpiForm)
        val layoutCardForm = dialogView.findViewById<View>(R.id.layoutCardForm)

        val etHolderName = dialogView.findViewById<TextInputEditText>(R.id.etAccountHolderName)
        val etBankName = dialogView.findViewById<TextInputEditText>(R.id.etBankName)
        val etAccNumber = dialogView.findViewById<TextInputEditText>(R.id.etAccountNumber)
        val etIfsc = dialogView.findViewById<TextInputEditText>(R.id.etIfscCode)

        val etUpiId = dialogView.findViewById<TextInputEditText>(R.id.etUpiId)
        val etUpiName = dialogView.findViewById<TextInputEditText>(R.id.etUpiName)

        val etCardHolder = dialogView.findViewById<TextInputEditText>(R.id.etCardHolderName)
        val etCardNum = dialogView.findViewById<TextInputEditText>(R.id.etCardNumber)
        val etCardExpiry = dialogView.findViewById<TextInputEditText>(R.id.etCardExpiry)

        val btnCancel = dialogView.findViewById<Button>(R.id.btnDialogCancel)
        val btnSave = dialogView.findViewById<Button>(R.id.btnDialogSave)

        if (existingItem != null) {
            tvTitle.text = "Edit Payment Details"
            when (existingItem.type) {
                "BANK" -> {
                    rbBank.isChecked = true
                    etHolderName.setText(existingItem.detail1)
                    etBankName.setText(existingItem.title)
                    etAccNumber.setText(existingItem.detail2)
                    etIfsc.setText(existingItem.detail3)
                    layoutBankForm.visibility = View.VISIBLE
                    layoutUpiForm.visibility = View.GONE
                    layoutCardForm.visibility = View.GONE
                }
                "UPI" -> {
                    rbUpi.isChecked = true
                    etUpiId.setText(existingItem.detail1)
                    etUpiName.setText(existingItem.title)
                    layoutBankForm.visibility = View.GONE
                    layoutUpiForm.visibility = View.VISIBLE
                    layoutCardForm.visibility = View.GONE
                }
                "CARD" -> {
                    rbCard.isChecked = true
                    etCardHolder.setText(existingItem.detail1)
                    etCardNum.setText(existingItem.detail2)
                    etCardExpiry.setText(existingItem.detail3)
                    layoutBankForm.visibility = View.GONE
                    layoutUpiForm.visibility = View.GONE
                    layoutCardForm.visibility = View.VISIBLE
                }
            }
        }

        rgType.setOnCheckedChangeListener { _, checkedId ->
            when (checkedId) {
                R.id.rbBank -> {
                    layoutBankForm.visibility = View.VISIBLE
                    layoutUpiForm.visibility = View.GONE
                    layoutCardForm.visibility = View.GONE
                }
                R.id.rbUpi -> {
                    layoutBankForm.visibility = View.GONE
                    layoutUpiForm.visibility = View.VISIBLE
                    layoutCardForm.visibility = View.GONE
                }
                R.id.rbCard -> {
                    layoutBankForm.visibility = View.GONE
                    layoutUpiForm.visibility = View.GONE
                    layoutCardForm.visibility = View.VISIBLE
                }
            }
        }

        btnClose.setOnClickListener { dialog.dismiss() }
        btnCancel.setOnClickListener { dialog.dismiss() }

        btnSave.setOnClickListener {
            val selectedType = when (rgType.checkedRadioButtonId) {
                R.id.rbBank -> "BANK"
                R.id.rbUpi -> "UPI"
                R.id.rbCard -> "CARD"
                else -> "BANK"
            }

            val savedMethod: SavedPaymentMethod

            when (selectedType) {
                "BANK" -> {
                    val holder = etHolderName.text?.toString()?.trim() ?: ""
                    val bank = etBankName.text?.toString()?.trim() ?: "Bank Account"
                    val acc = etAccNumber.text?.toString()?.trim() ?: ""
                    val ifsc = etIfsc.text?.toString()?.trim() ?: ""

                    if (acc.isEmpty()) {
                        etAccNumber.error = "Account Number is required"
                        return@setOnClickListener
                    }

                    val maskedAcc = if (acc.length > 4) "•••• •••• " + acc.takeLast(4) else acc
                    savedMethod = SavedPaymentMethod(
                        id = existingItem?.id ?: UUID.randomUUID().toString(),
                        type = "BANK",
                        title = bank,
                        subtitle = "$maskedAcc | IFSC: ${ifsc.ifEmpty { "N/A" }}",
                        detail1 = "Holder: ${holder.ifEmpty { "User" }}",
                        detail2 = acc,
                        detail3 = ifsc
                    )
                }
                "UPI" -> {
                    val upiId = etUpiId.text?.toString()?.trim() ?: ""
                    val name = etUpiName.text?.toString()?.trim() ?: "UPI Account"

                    if (upiId.isEmpty() || !upiId.contains("@")) {
                        etUpiId.error = "Enter a valid UPI ID (e.g. name@bank)"
                        return@setOnClickListener
                    }

                    savedMethod = SavedPaymentMethod(
                        id = existingItem?.id ?: UUID.randomUUID().toString(),
                        type = "UPI",
                        title = name,
                        subtitle = upiId,
                        detail1 = upiId,
                        detail2 = name,
                        detail3 = ""
                    )
                }
                "CARD" -> {
                    val cardHolder = etCardHolder.text?.toString()?.trim() ?: "Cardholder"
                    val cardNum = etCardNum.text?.toString()?.trim() ?: ""
                    val expiry = etCardExpiry.text?.toString()?.trim() ?: "MM/YY"

                    if (cardNum.length < 4) {
                        etCardNum.error = "Enter card number"
                        return@setOnClickListener
                    }

                    val maskedNum = if (cardNum.length >= 4) "•••• •••• •••• " + cardNum.takeLast(4) else cardNum
                    savedMethod = SavedPaymentMethod(
                        id = existingItem?.id ?: UUID.randomUUID().toString(),
                        type = "CARD",
                        title = "Saved Card ($maskedNum)",
                        subtitle = "Expires $expiry | $cardHolder",
                        detail1 = cardHolder,
                        detail2 = cardNum,
                        detail3 = expiry
                    )
                }
                else -> return@setOnClickListener
            }

            val list = getSavedPaymentMethodsPref()
            val existingIndex = list.indexOfFirst { it.id == savedMethod.id }
            if (existingIndex >= 0) {
                list[existingIndex] = savedMethod
            } else {
                list.add(savedMethod)
            }

            savePaymentMethodsPref(list)
            displayPaymentMethods(list)
            dialog.dismiss()
            Toast.makeText(this, "Payment details saved successfully!", Toast.LENGTH_SHORT).show()
        }

        dialog.show()
    }

    data class SavedPaymentMethod(
        val id: String = UUID.randomUUID().toString(),
        val type: String = "BANK", // BANK, UPI, CARD
        val title: String = "",
        val subtitle: String = "",
        val detail1: String = "",
        val detail2: String = "",
        val detail3: String = ""
    )
}
