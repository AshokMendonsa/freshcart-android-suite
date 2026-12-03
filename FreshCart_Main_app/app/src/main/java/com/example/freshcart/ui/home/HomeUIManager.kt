package com.example.freshcart.ui.home

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.freshcart.R

/**
 * Kotlin-driven Home Screen UI Manager.
 * Handles: flash sale countdown, greeting cycling, chip selection,
 * banner pulse animation, and category chip highlights.
 */
class HomeUIManager(private val root: View) {

    private var countDownTimer: CountDownTimer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var greetingRunnable: Runnable? = null

    // Countdown Timer (Flash Sale)

    fun startFlashSaleCountdown(targetMillis: Long) {
        val tvHours = root.findViewById<TextView>(R.id.tvCountdownHours) ?: return
        val tvMins  = root.findViewById<TextView>(R.id.tvCountdownMins) ?: return
        val tvSecs  = root.findViewById<TextView>(R.id.tvCountdownSecs) ?: return
        val layoutFlashSale = root.findViewById<View>(R.id.layoutFlashSale) ?: return
        val llCountdown = root.findViewById<View>(R.id.llCountdown)

        countDownTimer?.cancel()
        
        val now = System.currentTimeMillis()
        val durationMillis = when {
            targetMillis > 1000000000000L -> targetMillis - now
            targetMillis > 0 -> targetMillis
            else -> (2 * 3600 + 45 * 60 + 18) * 1000L // default active timer
        }

        if (targetMillis > 1000000000000L && durationMillis <= 0) {
            layoutFlashSale.visibility = View.GONE
            return
        }

        layoutFlashSale.visibility = View.VISIBLE
        llCountdown?.visibility = View.VISIBLE

        countDownTimer = object : CountDownTimer(if (durationMillis > 0) durationMillis else 3600000L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val totalSecs  = millisUntilFinished / 1000
                val hours      = totalSecs / 3600
                val minutes    = (totalSecs % 3600) / 60
                val seconds    = totalSecs % 60
                tvHours.text = String.format("%02d", hours)
                tvMins.text  = String.format("%02d", minutes)
                tvSecs.text  = String.format("%02d", seconds)

                // Pulse the seconds box only if shown
                if (tvSecs.isShown) {
                    animatePulse(tvSecs)
                }
            }

            override fun onFinish() {
                tvHours.text = "00"
                tvMins.text  = "00"
                tvSecs.text  = "00"
                layoutFlashSale.visibility = View.GONE
            }
        }.start()
    }

    fun setFlashSaleVisibility(isVisible: Boolean) {
        val layoutFlashSale = root.findViewById<View>(R.id.layoutFlashSale)
        layoutFlashSale?.visibility = if (isVisible) View.VISIBLE else View.GONE
    }

    fun setFlashSaleStyle(colorStyle: String?, clickAction: Runnable) {
        val layoutFlashSale = root.findViewById<View>(R.id.layoutFlashSale) ?: return
        layoutFlashSale.setOnClickListener { clickAction.run() }

        val colors = when(colorStyle?.lowercase()) {
            "purple" -> intArrayOf(0xFF8B5CF6.toInt(), 0xFF6D28D9.toInt())
            "blue" -> intArrayOf(0xFF3B82F6.toInt(), 0xFF1D4ED8.toInt())
            "green" -> intArrayOf(0xFF10B981.toInt(), 0xFF047857.toInt())
            "orange" -> intArrayOf(0xFFF97316.toInt(), 0xFFC2410C.toInt())
            "pink" -> intArrayOf(0xFFEC4899.toInt(), 0xFFBE185D.toInt())
            "teal" -> intArrayOf(0xFF14B8A6.toInt(), 0xFF0F766E.toInt())
            "indigo" -> intArrayOf(0xFF6366F1.toInt(), 0xFF4338CA.toInt())
            "dark" -> intArrayOf(0xFF1F2937.toInt(), 0xFF111827.toInt())
            else -> intArrayOf(0xFFEF4444.toInt(), 0xFF991B1B.toInt()) // default red
        }

        val gradient = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            colors
        )
        gradient.cornerRadius = layoutFlashSale.context.resources.displayMetrics.density * 16f
        layoutFlashSale.background = gradient
    }

    // Greeting Cycling

    companion object {
        private var sessionGreetingIndex: Int? = null
    }

    fun startGreetingCycle() {
        val tvGreeting = root.findViewById<TextView>(R.id.tvGreetingDynamic) ?: return
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val greeting = when {
            hour in 4..11 -> "Good morning,"
            hour in 12..16 -> "Good afternoon,"
            hour in 17..21 -> "Good evening,"
            else -> "Welcome back,"
        }
        tvGreeting.text = greeting

        val tvTopUserName = root.findViewById<TextView>(R.id.tvTopUserName)
        val session = com.example.freshcart.utils.SessionManager(root.context)
        val name = session.userName?.trim() ?: ""
        val isLoggedIn = com.example.freshcart.firebase.FirebaseManager.getInstance().isLoggedIn
        if (tvTopUserName != null) {
            tvTopUserName.text = if (isLoggedIn && name.isNotEmpty()) name else "Alex"
        }
    }

    // Banner Entrance Animation

    fun animateCardEntrance(vararg views: View) {
        views.forEachIndexed { i, view ->
            view.translationY = 60f
            view.alpha = 0f
            view.animate()
                .translationY(0f)
                .alpha(1f)
                .setStartDelay(i * 80L)
                .setDuration(450)
                .setInterpolator(AccelerateDecelerateInterpolator())
                .start()
        }
    }

    // Category Chip Selection

    /**
     * Applies visual active/inactive states to category chips.
     * [activeChip] gets the green filled background; others revert to outline.
     */
    fun selectCategoryChip(activeChip: View, allChips: List<View>) {
        allChips.forEach { chip ->
            val isActive = chip == activeChip
            if (chip is com.google.android.material.card.MaterialCardView) {
                if (isActive) {
                    chip.setCardBackgroundColor(android.graphics.Color.parseColor("#16A34A"))
                    chip.strokeWidth = 0
                } else {
                    chip.setCardBackgroundColor(androidx.core.content.ContextCompat.getColor(chip.context, R.color.bg_surface))
                    chip.strokeWidth = 1
                    chip.strokeColor = androidx.core.content.ContextCompat.getColor(chip.context, R.color.border_light)
                }
            } else {
                if (isActive) {
                    chip.setBackgroundResource(R.drawable.bg_category_chip_active)
                } else {
                    chip.setBackgroundResource(R.drawable.bg_category_chip)
                }
            }

            // Change child TextView color
            (chip as? android.view.ViewGroup)?.let { vg ->
                val ll = vg.getChildAt(0) as? android.widget.LinearLayout
                if (ll != null) {
                    for (j in 0 until ll.childCount) {
                        val child = ll.getChildAt(j)
                        if (child is android.widget.TextView) {
                            val colorRes = if (isActive) android.R.color.white else R.color.text_primary
                            child.setTextColor(androidx.core.content.ContextCompat.getColor(chip.context, colorRes))
                        }
                    }
                }
            }
        }
    }

    // Pulse Animation

    private fun animatePulse(view: View) {
        view.animate()
            .scaleX(1.15f)
            .scaleY(1.15f)
            .setDuration(120)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(120)
                    .start()
            }.start()
    }

    // Shimmer/Attention for Add Button

    fun startAddButtonPulse(addButton: View) {
        // Disabled per user request
    }

    // Bouncy Click Animation

    fun applyBouncyClickAnimation(vararg views: View) {
        views.forEach { view ->
            view.setOnTouchListener { v, event ->
                when (event.action) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        v.animate()
                            .scaleX(0.92f)
                            .scaleY(0.92f)
                            .setDuration(150)
                            .setInterpolator(android.view.animation.OvershootInterpolator())
                            .start()
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        v.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(150)
                            .setInterpolator(android.view.animation.OvershootInterpolator())
                            .start()
                    }
                }
                false // allow onClick to trigger
            }
        }
    }

    // Cleanup

    fun destroy() {
        countDownTimer?.cancel()
        greetingRunnable?.let { handler.removeCallbacks(it) }
    }
}
