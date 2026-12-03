package com.example.freshcart.ui.customer

import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.example.freshcart.R
import com.example.freshcart.models.SupportTicket
import com.example.freshcart.repository.KotlinSupportRepository
import com.example.freshcart.utils.ImageUtils
import com.example.freshcart.utils.LinkResolver
import com.example.freshcart.utils.SessionManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.firebase.auth.FirebaseAuth

class KotlinHelpSupportActivity : AppCompatActivity() {

    private lateinit var btnBack: ImageView
    private lateinit var spinnerIssueType: Spinner
    private lateinit var etOrderId: EditText
    private lateinit var etDescription: EditText
    private lateinit var btnAttachDeviceImage: MaterialButton
    private lateinit var btnRemoveImage: MaterialButton
    private lateinit var etTicketImageUrl: EditText
    private lateinit var cardImagePreview: MaterialCardView
    private lateinit var ivAttachedImage: ImageView
    private lateinit var tvImageBadge: TextView
    private lateinit var btnSubmitTicket: Button
    private lateinit var btnViewMyTickets: Button

    private var selectedBase64Image: String? = null

    private val getImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            try {
                val base64 = ImageUtils.uriToBase64(this, uri)
                if (base64 != null) {
                    selectedBase64Image = base64
                    etTicketImageUrl.setText("") // Clear URL input to avoid conflict
                    cardImagePreview.visibility = View.VISIBLE
                    btnRemoveImage.visibility = View.VISIBLE
                    tvImageBadge.text = "Device Image Selected"
                    ImageUtils.loadProductImage(this, base64, ivAttachedImage)
                    Toast.makeText(this, "Photo attached from device", Toast.LENGTH_SHORT).show()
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
        setContentView(R.layout.activity_help_support)

        findViewById<View>(R.id.btnHeaderCart)?.setOnClickListener {
            com.example.freshcart.utils.NavigationUtils.openCartTab(this)
        }
        com.example.freshcart.utils.WindowUtils.setLightStatusBar(this)

        btnBack = findViewById(R.id.btnHelpBack)
        spinnerIssueType = findViewById(R.id.spinnerIssueType)
        etOrderId = findViewById(R.id.etOrderId)
        etDescription = findViewById(R.id.etDescription)
        btnAttachDeviceImage = findViewById(R.id.btnAttachDeviceImage)
        btnRemoveImage = findViewById(R.id.btnRemoveImage)
        etTicketImageUrl = findViewById(R.id.etTicketImageUrl)
        cardImagePreview = findViewById(R.id.cardImagePreview)
        ivAttachedImage = findViewById(R.id.ivAttachedImage)
        tvImageBadge = findViewById(R.id.tvImageBadge)
        btnSubmitTicket = findViewById(R.id.btnSubmitTicket)
        btnViewMyTickets = findViewById(R.id.btnViewMyTickets)

        btnBack.setOnClickListener { finish() }

        setupSpinner()
        handleIncomingIntent()
        setupAttachmentHandlers()

        btnSubmitTicket.setOnClickListener { submitTicket() }
        btnViewMyTickets.setOnClickListener {
            startActivity(android.content.Intent(this, MyTicketsActivity::class.java))
        }
    }

    private fun setupSpinner() {
        val issueTypes = arrayOf("Refund Request", "Missing Item", "Quality Issue", "Delivery Delay", "General Feedback", "Other")
        val adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, issueTypes) {
            override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val v = super.getView(position, convertView, parent)
                (v as? TextView)?.apply {
                    setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.text_primary))
                    textSize = 13f
                }
                return v
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent)
                (v as? TextView)?.apply {
                    setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.text_primary))
                    setBackgroundColor(androidx.core.content.ContextCompat.getColor(context, R.color.bg_card))
                    textSize = 14f
                    setPadding(32, 28, 32, 28)
                }
                return v
            }
        }
        spinnerIssueType.adapter = adapter
    }

    private fun handleIncomingIntent() {
        val issueTypes = arrayOf("Refund Request", "Missing Item", "Quality Issue", "Delivery Delay", "General Feedback", "Other")
        val incomingOrderId = intent.getStringExtra("orderId")
        if (!incomingOrderId.isNullOrEmpty()) {
            etOrderId.setText(incomingOrderId)
        }
        val incomingIssue = intent.getStringExtra("issueType")
        if (!incomingIssue.isNullOrEmpty()) {
            val idx = issueTypes.indexOfFirst { it.contains(incomingIssue, ignoreCase = true) }
            if (idx >= 0) spinnerIssueType.setSelection(idx)
        }
        val incomingDesc = intent.getStringExtra("description")
        if (!incomingDesc.isNullOrEmpty()) {
            etDescription.setText(incomingDesc)
        }
    }

    private fun setupAttachmentHandlers() {
        btnAttachDeviceImage.setOnClickListener {
            getImage.launch("image/*")
        }

        btnRemoveImage.setOnClickListener {
            selectedBase64Image = null
            etTicketImageUrl.setText("")
            cardImagePreview.visibility = View.GONE
            btnRemoveImage.visibility = View.GONE
        }

        etTicketImageUrl.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                val url = s?.toString()?.trim() ?: ""
                if (url.isNotEmpty() && selectedBase64Image == null) {
                    cardImagePreview.visibility = View.VISIBLE
                    btnRemoveImage.visibility = View.VISIBLE
                    tvImageBadge.text = "URL Image Preview"
                    LinkResolver.resolveIfNecessary(url, LinkResolver.ResolveCallback { resolvedUrl ->
                        runOnUiThread {
                            Glide.with(this@KotlinHelpSupportActivity)
                                .load(resolvedUrl)
                                .placeholder(R.drawable.ic_box)
                                .error(R.drawable.ic_box)
                                .into(ivAttachedImage)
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

    private fun submitTicket() {
        val description = etDescription.text.toString().trim()
        val orderId = etOrderId.text.toString().trim()
        val issueType = spinnerIssueType.selectedItem.toString()
        val urlInput = etTicketImageUrl.text.toString().trim()

        if (description.isEmpty()) {
            etDescription.error = "Please describe your issue"
            etDescription.requestFocus()
            return
        }

        btnSubmitTicket.isEnabled = false
        btnSubmitTicket.text = "Submitting..."

        val session = SessionManager(this)
        var uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrEmpty()) uid = session.firebaseUid
        if (uid.isNullOrEmpty()) uid = "GUEST_${System.currentTimeMillis()}"

        val name = session.userName ?: "Customer"
        val email = session.userEmail ?: ""

        val finalImage = if (!selectedBase64Image.isNullOrEmpty()) {
            selectedBase64Image!!
        } else {
            urlInput
        }

        val ticket = SupportTicket(
            userId = uid,
            userName = name,
            userEmail = email,
            issueType = issueType,
            description = description,
            orderId = orderId,
            imageUrl = finalImage,
            status = "OPEN"
        )

        saveTicketToFirestore(ticket)
    }

    private fun saveTicketToFirestore(ticket: SupportTicket) {
        KotlinSupportRepository.submitTicket(ticket,
            {
                btnSubmitTicket.isEnabled = true
                btnSubmitTicket.text = "Submit Ticket"
                Toast.makeText(this, "Ticket submitted successfully!", Toast.LENGTH_LONG).show()

                // Clear form
                etDescription.text.clear()
                etOrderId.text.clear()
                etTicketImageUrl.setText("")
                selectedBase64Image = null
                cardImagePreview.visibility = View.GONE
                btnRemoveImage.visibility = View.GONE
            },
            { err ->
                btnSubmitTicket.isEnabled = true
                btnSubmitTicket.text = "Submit Ticket"
                Toast.makeText(this, "Error: $err", Toast.LENGTH_LONG).show()
            }
        )
    }
}
