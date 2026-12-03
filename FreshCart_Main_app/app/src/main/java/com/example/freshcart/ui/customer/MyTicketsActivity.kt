package com.example.freshcart.ui.customer

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.models.SupportTicket
import com.example.freshcart.repository.KotlinSupportRepository
import com.example.freshcart.utils.ImageUtils
import com.example.freshcart.utils.NavigationUtils
import com.example.freshcart.utils.SessionManager
import com.example.freshcart.utils.WindowUtils
import com.google.firebase.auth.FirebaseAuth
import java.text.SimpleDateFormat
import java.util.*

class MyTicketsActivity : AppCompatActivity() {

    private lateinit var rvTickets: RecyclerView
    private lateinit var progressBar: ProgressBar
    private lateinit var txtEmpty: TextView
    private lateinit var btnNewTicket: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_my_tickets)
        findViewById<View>(R.id.btnHeaderCart)?.setOnClickListener {
            NavigationUtils.openCartTab(this)
        }

        WindowUtils.setLightStatusBar(this)

        rvTickets = findViewById(R.id.rvMyTickets)
        progressBar = findViewById(R.id.progressMyTickets)
        txtEmpty = findViewById(R.id.txtNoTickets)
        btnNewTicket = findViewById(R.id.btnNewTicket)

        rvTickets.layoutManager = LinearLayoutManager(this)
        findViewById<View>(R.id.btnMyTicketsBack).setOnClickListener { finish() }

        btnNewTicket.setOnClickListener {
            startActivity(Intent(this, KotlinHelpSupportActivity::class.java))
        }

        loadMyTickets()
    }

    override fun onResume() {
        super.onResume()
        loadMyTickets()
    }

    private fun loadMyTickets() {
        var uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid.isNullOrEmpty()) uid = SessionManager(this).firebaseUid
        if (uid.isNullOrEmpty()) {
            Toast.makeText(this, "Please log in to view tickets", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        progressBar.visibility = View.VISIBLE

        KotlinSupportRepository.getUserTickets(uid,
            { tickets ->
                progressBar.visibility = View.GONE
                if (tickets.isEmpty()) {
                    txtEmpty.visibility = View.VISIBLE
                    rvTickets.visibility = View.GONE
                } else {
                    txtEmpty.visibility = View.GONE
                    rvTickets.visibility = View.VISIBLE
                    rvTickets.adapter = TicketsAdapter(tickets)
                }
            },
            { error ->
                progressBar.visibility = View.GONE
                Toast.makeText(this, "Error: $error", Toast.LENGTH_SHORT).show()
            }
        )
    }

    inner class TicketsAdapter(private val tickets: List<SupportTicket>) :
        RecyclerView.Adapter<TicketsAdapter.VH>() {

        inner class VH(v: View) : RecyclerView.ViewHolder(v) {
            val txtIssueType: TextView = v.findViewById(R.id.txtTicketIssueType)
            val txtStatus: TextView = v.findViewById(R.id.txtTicketStatus)
            val txtDescription: TextView = v.findViewById(R.id.txtTicketDescription)
            val txtDate: TextView = v.findViewById(R.id.txtTicketDate)
            val txtOrderId: TextView = v.findViewById(R.id.txtTicketOrderId)
            val ivTicketImage: ImageView = v.findViewById(R.id.ivTicketImage)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = VH(
            LayoutInflater.from(parent.context).inflate(R.layout.item_ticket, parent, false)
        )

        override fun getItemCount() = tickets.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val t = tickets[position]
            holder.txtIssueType.text = if (t.issueType.isNotEmpty()) t.issueType else "Support Ticket"
            holder.txtDescription.text = t.description
            holder.txtOrderId.text = if (t.orderId.isNotEmpty()) "Order: ${t.orderId}" else "No order linked"
            holder.txtDate.text = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
                .format(Date(t.timestamp))

            val (bgColor, textColor) = when (t.status.uppercase()) {
                "OPEN" -> Pair("#FEF3C7", "#D97706")
                "IN_PROGRESS", "PENDING" -> Pair("#DBEAFE", "#2563EB")
                "RESOLVED" -> Pair("#DCFCE7", "#16A34A")
                "CLOSED" -> Pair("#F3F4F6", "#6B7280")
                else -> Pair("#F3F4F6", "#6B7280")
            }
            holder.txtStatus.text = t.status.uppercase()
            holder.txtStatus.setBackgroundColor(Color.parseColor(bgColor))
            holder.txtStatus.setTextColor(Color.parseColor(textColor))

            val imageSrc = t.imageUrl
            if (!imageSrc.isNullOrEmpty()) {
                holder.ivTicketImage.visibility = View.VISIBLE
                ImageUtils.loadProductImage(this@MyTicketsActivity, imageSrc, holder.ivTicketImage)
                holder.ivTicketImage.setOnClickListener {
                    showFullImageDialog(imageSrc)
                }
            } else {
                holder.ivTicketImage.visibility = View.GONE
            }
        }
    }

    private fun showFullImageDialog(imageSrc: String) {
        val dialog = Dialog(this)
        val dialogView = layoutInflater.inflate(R.layout.dialog_image_preview, null, false)
        dialog.setContentView(dialogView)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )

        val ivFull = dialogView.findViewById<ImageView>(R.id.ivFullPreview)
        val btnClose = dialogView.findViewById<View>(R.id.btnClosePreview)

        if (ivFull != null) {
            ImageUtils.loadProductImage(this, imageSrc, ivFull)
        }
        btnClose?.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }
}
