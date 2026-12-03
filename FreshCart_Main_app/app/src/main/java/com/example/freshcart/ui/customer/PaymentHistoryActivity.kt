package com.example.freshcart.ui.customer

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.ui.order.KotlinOrderTrackingActivity
import com.example.freshcart.utils.NavigationUtils
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.utils.WindowUtils
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.text.SimpleDateFormat
import java.util.*

class PaymentHistoryActivity : AppCompatActivity() {

    private lateinit var rvPayments: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var txtEmpty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_payment_history)

        findViewById<View>(R.id.btnHeaderCart)?.setOnClickListener {
            NavigationUtils.openCartTab(this)
        }

        WindowUtils.setLightStatusBar(this)

        rvPayments = findViewById(R.id.rvPayments)
        progressBar = findViewById(R.id.progressPayments)
        txtEmpty = findViewById(R.id.txtNoPayments)

        rvPayments.layoutManager = LinearLayoutManager(this)
        findViewById<View>(R.id.btnPaymentHistoryBack).setOnClickListener { finish() }

        loadPayments()
    }

    private fun loadPayments() {
        var uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrEmpty()) {
            uid = SessionManager(this).firebaseUid
        }
        if (uid.isNullOrEmpty()) {
            txtEmpty.visibility = View.VISIBLE
            txtEmpty.text = "Please log in to view payments"
            return
        }

        progressBar.visibility = View.VISIBLE

        val db = FirebaseFirestore.getInstance()

        // Fetch payments collection first for exact payment method strings
        db.collection("payments")
            .whereEqualTo("userId", uid)
            .get()
            .addOnSuccessListener { paySnap ->
                val paymentsMap = mutableMapOf<String, String>()
                for (doc in paySnap.documents) {
                    val oid = doc.getString("orderId") ?: ""
                    val method = doc.getString("method") ?: ""
                    if (oid.isNotEmpty() && method.isNotEmpty()) {
                        paymentsMap[oid] = method
                    }
                }

                // Now fetch user orders for full order information
                com.example.freshcart.repository.KotlinOrderRepository.getOrdersByCustomer(uid,
                    { orders ->
                        progressBar.visibility = View.GONE
                        val paymentList = orders.map { doc ->
                            val explicitMethod = doc.paymentMethod ?: paymentsMap[doc.orderId]
                            val rawStatus = (doc.paymentStatus ?: "PAID").trim()

                            val methodText = when {
                                !explicitMethod.isNullOrEmpty() -> {
                                    if (explicitMethod.startsWith("Paid via", ignoreCase = true) || explicitMethod.startsWith("Cash", ignoreCase = true)) {
                                        explicitMethod
                                    } else {
                                        "Paid via $explicitMethod"
                                    }
                                }
                                rawStatus.contains("COD", ignoreCase = true) || rawStatus.contains("Cash", ignoreCase = true) -> "Cash on Delivery (COD)"
                                rawStatus.contains("Wallet", ignoreCase = true) || rawStatus.contains("Coin", ignoreCase = true) -> "Paid via FreshCoins Wallet"
                                rawStatus.contains("Card", ignoreCase = true) || rawStatus.contains("Stripe", ignoreCase = true) -> "Paid via Card (Stripe)"
                                rawStatus.contains("UPI", ignoreCase = true) -> "Paid via UPI"
                                rawStatus.contains("Net", ignoreCase = true) || rawStatus.contains("Bank", ignoreCase = true) -> "Paid via Net Banking"
                                else -> "Paid Online"
                            }

                            val displayStatus = when {
                                rawStatus.contains("Refund", ignoreCase = true) -> "REFUNDED"
                                rawStatus.contains("COD", ignoreCase = true) || rawStatus.contains("Cash", ignoreCase = true) -> "COD"
                                else -> "PAID"
                            }

                            PaymentRecord(
                                orderId = doc.orderId ?: "FC-ORDER",
                                amount = if (doc.totalPrice > 0) doc.totalPrice else doc.totalAmount,
                                method = methodText,
                                status = displayStatus,
                                timestamp = if (doc.timestampPlaced > 0) doc.timestampPlaced else System.currentTimeMillis()
                            )
                        }.sortedByDescending { it.timestamp }

                        if (paymentList.isEmpty()) {
                            txtEmpty.text = "No payment history found"
                            txtEmpty.visibility = View.VISIBLE
                            rvPayments.visibility = View.GONE
                        } else {
                            txtEmpty.visibility = View.GONE
                            rvPayments.visibility = View.VISIBLE
                            rvPayments.adapter = PaymentAdapter(paymentList)
                        }
                    },
                    { err ->
                        progressBar.visibility = View.GONE
                        txtEmpty.text = "Failed to load payments: $err"
                        txtEmpty.visibility = View.VISIBLE
                    }
                )
            }
            .addOnFailureListener {
                // Fallback to direct order query if payments collection query encounters any issue
                com.example.freshcart.repository.KotlinOrderRepository.getOrdersByCustomer(uid,
                    { orders ->
                        progressBar.visibility = View.GONE
                        val paymentList = orders.map { doc ->
                            val rawStatus = (doc.paymentStatus ?: "PAID").trim()
                            val methodText = when {
                                !doc.paymentMethod.isNullOrEmpty() -> "Paid via ${doc.paymentMethod}"
                                rawStatus.contains("COD", ignoreCase = true) || rawStatus.contains("Cash", ignoreCase = true) -> "Cash on Delivery (COD)"
                                rawStatus.contains("Wallet", ignoreCase = true) -> "Paid via FreshCoins Wallet"
                                else -> "Paid Online"
                            }
                            PaymentRecord(
                                orderId = doc.orderId ?: "FC-ORDER",
                                amount = if (doc.totalPrice > 0) doc.totalPrice else doc.totalAmount,
                                method = methodText,
                                status = if (rawStatus.contains("COD", ignoreCase = true)) "COD" else "PAID",
                                timestamp = if (doc.timestampPlaced > 0) doc.timestampPlaced else System.currentTimeMillis()
                            )
                        }.sortedByDescending { it.timestamp }

                        if (paymentList.isEmpty()) {
                            txtEmpty.text = "No payment history found"
                            txtEmpty.visibility = View.VISIBLE
                            rvPayments.visibility = View.GONE
                        } else {
                            txtEmpty.visibility = View.GONE
                            rvPayments.visibility = View.VISIBLE
                            rvPayments.adapter = PaymentAdapter(paymentList)
                        }
                    },
                    { err ->
                        progressBar.visibility = View.GONE
                        txtEmpty.text = "Failed to load payments: $err"
                        txtEmpty.visibility = View.VISIBLE
                    }
                )
            }
    }

    data class PaymentRecord(
        val orderId: String,
        val amount: Double,
        val method: String,
        val status: String,
        val timestamp: Long
    )

    inner class PaymentAdapter(private val items: List<PaymentRecord>) :
        RecyclerView.Adapter<PaymentAdapter.VH>() {

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val txtOrderId: TextView = v.findViewById(R.id.txtPayOrderId)
            val txtAmount: TextView = v.findViewById(R.id.txtPayAmount)
            val txtMethod: TextView = v.findViewById(R.id.txtPayMethod)
            val txtStatus: TextView = v.findViewById(R.id.txtPayStatus)
            val txtDate: TextView = v.findViewById(R.id.txtPayDate)
            val ivIcon: ImageView = v.findViewById(R.id.ivPayMethodIcon)
            val layoutIconCircle: FrameLayout = v.findViewById(R.id.layoutPayIconCircle)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(
            LayoutInflater.from(parent.context).inflate(R.layout.item_payment_history, parent, false)
        )

        override fun getItemCount() = items.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val p = items[position]
            val shortId = if (p.orderId.length > 8) p.orderId.takeLast(8).uppercase() else p.orderId.uppercase()
            holder.txtOrderId.text = "Order #$shortId"
            holder.txtAmount.text = "₹${p.amount.toInt()}"
            holder.txtMethod.text = p.method
            holder.txtStatus.text = p.status

            // Configure payment method icon and theme
            val methodLower = p.method.lowercase()
            when {
                methodLower.contains("wallet") || methodLower.contains("coin") || methodLower.contains("freshcoin") -> {
                    holder.ivIcon.setImageResource(R.drawable.ic_wallet)
                    holder.ivIcon.setColorFilter(Color.parseColor("#D97706")) // Amber
                    holder.layoutIconCircle.setBackgroundResource(R.drawable.bg_circle_amber_light)
                }
                methodLower.contains("bank") || methodLower.contains("netbanking") || methodLower.contains("net banking") -> {
                    holder.ivIcon.setImageResource(R.drawable.ic_bank_generic)
                    holder.ivIcon.setColorFilter(Color.parseColor("#2563EB")) // Blue
                    holder.layoutIconCircle.setBackgroundResource(R.drawable.bg_circle_blue_light)
                }
                methodLower.contains("card") || methodLower.contains("stripe") || methodLower.contains("visa") || methodLower.contains("mastercard") -> {
                    holder.ivIcon.setImageResource(R.drawable.ic_cred)
                    holder.ivIcon.setColorFilter(Color.parseColor("#7C3AED")) // Purple
                    holder.layoutIconCircle.setBackgroundResource(R.drawable.bg_circle_purple_light)
                }
                methodLower.contains("upi") || methodLower.contains("gpay") || methodLower.contains("phonepe") || methodLower.contains("paytm") || methodLower.contains("bhim") -> {
                    holder.ivIcon.setImageResource(R.drawable.ic_bhim)
                    holder.ivIcon.setColorFilter(Color.parseColor("#16A34A")) // Green
                    holder.layoutIconCircle.setBackgroundResource(R.drawable.bg_circle_green_light)
                }
                methodLower.contains("cod") || methodLower.contains("cash") -> {
                    holder.ivIcon.setImageResource(R.drawable.ic_cod_cash)
                    holder.ivIcon.setColorFilter(Color.parseColor("#059669")) // Emerald
                    holder.layoutIconCircle.setBackgroundResource(R.drawable.bg_circle_green_light)
                }
                else -> {
                    holder.ivIcon.setImageResource(R.drawable.ic_wallet)
                    holder.ivIcon.setColorFilter(Color.parseColor("#16A34A"))
                    holder.layoutIconCircle.setBackgroundResource(R.drawable.bg_circle_green_light)
                }
            }

            // Status badge styling
            holder.txtStatus.setBackgroundColor(
                Color.parseColor(
                    when (p.status) {
                        "PAID" -> "#DCFCE7"
                        "REFUNDED" -> "#FEF3C7"
                        "COD" -> "#DBEAFE"
                        else -> "#F3F4F6"
                    }
                )
            )
            holder.txtStatus.setTextColor(
                Color.parseColor(
                    when (p.status) {
                        "PAID" -> "#16A34A"
                        "REFUNDED" -> "#D97706"
                        "COD" -> "#2563EB"
                        else -> "#6B7280"
                    }
                )
            )
            holder.txtDate.text = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
                .format(Date(p.timestamp))

            // Open Order Details / Live Tracking on click
            val cardView = holder.itemView.findViewById<View>(R.id.cardPaymentItem) ?: holder.itemView
            val clickListener = View.OnClickListener {
                if (p.orderId.startsWith("VIP", ignoreCase = true)) {
                    val intent = Intent(this@PaymentHistoryActivity, com.example.freshcart.ui.profile.KotlinVipSubscriptionActivity::class.java)
                    startActivity(intent)
                } else {
                    val intent = Intent(this@PaymentHistoryActivity, KotlinOrderTrackingActivity::class.java).apply {
                        putExtra("orderId", p.orderId)
                    }
                    startActivity(intent)
                }
            }
            holder.itemView.setOnClickListener(clickListener)
            cardView.setOnClickListener(clickListener)
        }
    }
}

