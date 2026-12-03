package com.example.freshcart.ui.notifications

import android.content.res.ColorStateList
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.example.freshcart.R
import com.example.freshcart.models.AppNotification

class NotificationAdapter(
    private var notifications: List<AppNotification>,
    private val onItemClick: (AppNotification) -> Unit
) : RecyclerView.Adapter<NotificationAdapter.NotificationViewHolder>() {

    class NotificationViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val flIconBg: FrameLayout = itemView.findViewById(R.id.flNotificationIconBg)
        val ivIcon: ImageView = itemView.findViewById(R.id.ivNotificationIcon)
        val txtTitle: TextView = itemView.findViewById(R.id.txtNotificationTitle)
        val txtBody: TextView = itemView.findViewById(R.id.txtNotificationBody)
        val txtTime: TextView = itemView.findViewById(R.id.txtNotificationTime)
        val txtTag: TextView = itemView.findViewById(R.id.txtNotificationTag)
        val viewUnreadDot: View = itemView.findViewById(R.id.viewUnreadDot)
    }

    fun updateList(newList: List<AppNotification>) {
        notifications = newList
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NotificationViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_notification, parent, false)
        return NotificationViewHolder(view)
    }

    override fun onBindViewHolder(holder: NotificationViewHolder, position: Int) {
        val notification = notifications[position]
        val context = holder.itemView.context

        val rawTitle = notification.title
        val rawBody = notification.message

        val cleanTitle = stripEmojis(rawTitle)
        val cleanBody = stripEmojis(rawBody)

        holder.txtTitle.text = cleanTitle
        holder.txtBody.text = cleanBody

        val now = System.currentTimeMillis()
        val timeStamp = if (notification.timestamp > 0) notification.timestamp else now
        val timeString = DateUtils.getRelativeTimeSpanString(
            timeStamp,
            now,
            DateUtils.MINUTE_IN_MILLIS
        )
        holder.txtTime.text = timeString

        // Unread badge dot
        holder.viewUnreadDot.visibility = if (notification.read) View.GONE else View.VISIBLE

        // Configure Category Flat Modern Icon, Background and Accent Tag
        val type = notification.type.lowercase()
        val titleLower = rawTitle.lowercase()
        val bodyLower = rawBody.lowercase()
        val combined = "$type $titleLower $bodyLower"

        when {
            combined.contains("delivered") || combined.contains("completed") -> {
                holder.flIconBg.setBackgroundResource(R.drawable.bg_circle_green_light)
                holder.ivIcon.setImageResource(R.drawable.ic_check_circle)
                holder.ivIcon.imageTintList = ColorStateList.valueOf(android.graphics.Color.parseColor("#10B981"))
                holder.txtTag.visibility = View.VISIBLE
                holder.txtTag.text = "DELIVERED"
                holder.txtTag.setTextColor(android.graphics.Color.parseColor("#10B981"))
            }
            combined.contains("out for delivery") || combined.contains("on route") || combined.contains("on the way") -> {
                holder.flIconBg.setBackgroundResource(R.drawable.bg_circle_blue_light)
                holder.ivIcon.setImageResource(R.drawable.ic_scooter)
                holder.ivIcon.imageTintList = ColorStateList.valueOf(android.graphics.Color.parseColor("#0284C7"))
                holder.txtTag.visibility = View.VISIBLE
                holder.txtTag.text = "ON THE WAY"
                holder.txtTag.setTextColor(android.graphics.Color.parseColor("#0284C7"))
            }
            combined.contains("picked up") || combined.contains("pickup") -> {
                holder.flIconBg.setBackgroundResource(R.drawable.bg_circle_blue_light)
                holder.ivIcon.setImageResource(R.drawable.ic_flat_scooter_hero)
                holder.ivIcon.imageTintList = ColorStateList.valueOf(android.graphics.Color.parseColor("#0284C7"))
                holder.txtTag.visibility = View.VISIBLE
                holder.txtTag.text = "PICKED UP"
                holder.txtTag.setTextColor(android.graphics.Color.parseColor("#0284C7"))
            }
            combined.contains("arrived") || combined.contains("destination") || combined.contains("doorstep") -> {
                holder.flIconBg.setBackgroundResource(R.drawable.bg_circle_purple_light)
                holder.ivIcon.setImageResource(R.drawable.ic_location_pin)
                holder.ivIcon.imageTintList = ColorStateList.valueOf(android.graphics.Color.parseColor("#8B5CF6"))
                holder.txtTag.visibility = View.VISIBLE
                holder.txtTag.text = "ARRIVED"
                holder.txtTag.setTextColor(android.graphics.Color.parseColor("#8B5CF6"))
            }
            combined.contains("packed") || combined.contains("preparing") || combined.contains("ready") -> {
                holder.flIconBg.setBackgroundResource(R.drawable.bg_circle_amber_light)
                holder.ivIcon.setImageResource(R.drawable.ic_box)
                holder.ivIcon.imageTintList = ColorStateList.valueOf(android.graphics.Color.parseColor("#F59E0B"))
                holder.txtTag.visibility = View.VISIBLE
                holder.txtTag.text = "PREPARING"
                holder.txtTag.setTextColor(android.graphics.Color.parseColor("#F59E0B"))
            }
            combined.contains("confirmed") || combined.contains("placed") || combined.contains("new order") || combined.contains("assigned") -> {
                holder.flIconBg.setBackgroundResource(R.drawable.bg_circle_green_light)
                holder.ivIcon.setImageResource(R.drawable.ic_cart)
                holder.ivIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.primary_green))
                holder.txtTag.visibility = View.VISIBLE
                holder.txtTag.text = "CONFIRMED"
                holder.txtTag.setTextColor(ContextCompat.getColor(context, R.color.primary_green))
            }
            combined.contains("earnings") || combined.contains("credited") || combined.contains("wallet") -> {
                holder.flIconBg.setBackgroundResource(R.drawable.bg_circle_green_light)
                holder.ivIcon.setImageResource(R.drawable.ic_wallet)
                holder.ivIcon.imageTintList = ColorStateList.valueOf(android.graphics.Color.parseColor("#10B981"))
                holder.txtTag.visibility = View.VISIBLE
                holder.txtTag.text = "EARNINGS"
                holder.txtTag.setTextColor(android.graphics.Color.parseColor("#10B981"))
            }
            combined.contains("cancelled") || combined.contains("canceled") || combined.contains("refund") -> {
                holder.flIconBg.setBackgroundResource(R.drawable.bg_circle_subtle)
                holder.ivIcon.setImageResource(R.drawable.ic_bell_off)
                holder.ivIcon.imageTintList = ColorStateList.valueOf(android.graphics.Color.parseColor("#EF4444"))
                holder.txtTag.visibility = View.VISIBLE
                holder.txtTag.text = "CANCELLED"
                holder.txtTag.setTextColor(android.graphics.Color.parseColor("#EF4444"))
            }
            type.contains("promo") || type.contains("offer") || type.contains("sale") || type.contains("flash") -> {
                holder.flIconBg.setBackgroundResource(R.drawable.bg_circle_amber_light)
                holder.ivIcon.setImageResource(R.drawable.ic_flash)
                holder.ivIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.accent_amber))
                holder.txtTag.visibility = View.VISIBLE
                holder.txtTag.text = "OFFER"
                holder.txtTag.setTextColor(ContextCompat.getColor(context, R.color.accent_amber_light))
            }
            type.contains("vip") || type.contains("loyalty") || type.contains("coin") -> {
                holder.flIconBg.setBackgroundResource(R.drawable.bg_circle_purple_light)
                holder.ivIcon.setImageResource(R.drawable.ic_crown)
                holder.ivIcon.imageTintList = ColorStateList.valueOf(android.graphics.Color.parseColor("#9333EA"))
                holder.txtTag.visibility = View.VISIBLE
                holder.txtTag.text = "VIP"
                holder.txtTag.setTextColor(android.graphics.Color.parseColor("#9333EA"))
            }
            else -> {
                holder.flIconBg.setBackgroundResource(R.drawable.bg_circle_blue_light)
                holder.ivIcon.setImageResource(R.drawable.ic_notifications)
                holder.ivIcon.imageTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.status_info))
                holder.txtTag.visibility = View.VISIBLE
                holder.txtTag.text = "UPDATE"
                holder.txtTag.setTextColor(ContextCompat.getColor(context, R.color.status_info))
            }
        }

        holder.itemView.setOnClickListener {
            onItemClick(notification)
        }
    }

    private fun stripEmojis(text: String?): String {
        if (text.isNullOrEmpty()) return ""
        return text.replace(Regex("[\\p{So}\\p{Cn}\\p{Cs}\\p{Sk}\\p{Sm}\\uD83C-\\uDBFF\\uDC00-\\uDFFF\\u2600-\\u26FF\\u2700-\\u27BF\\u200D\\uFE0F]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    override fun getItemCount(): Int = notifications.size
}
