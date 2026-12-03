package com.example.freshcart.ui.home

import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.ScrollView

/**
 * KotlinHeaderAnimator - Handles smooth, modern UI transitions for the Home header bar.
 * - Removes jarring jumps during greeting-to-brand-header transitions.
 * - Provides smooth scroll-based collapsing header behavior.
 */
class KotlinHeaderAnimator(
    private val greetingHeader: View?,
    private val brandHeader: View?,
    private val homeScrollView: ScrollView? = null
) {

    private val handler = Handler(Looper.getMainLooper())
    private var isTransitioned = false

    fun startSmoothTransition(delayMs: Long = 3200) {
        if (greetingHeader == null || brandHeader == null) return

        handler.postDelayed({
            if (isTransitioned) return@postDelayed
            performCrossFadeTransition()
        }, delayMs)

        setupScrollListener()
    }

    private fun performCrossFadeTransition() {
        if (greetingHeader == null || brandHeader == null) return
        isTransitioned = true

        brandHeader.visibility = View.VISIBLE
        brandHeader.alpha = 0f
        brandHeader.translationY = -20f

        val fadeOutGreetingAlpha = ObjectAnimator.ofFloat(greetingHeader, View.ALPHA, 1f, 0f)
        val fadeOutGreetingY = ObjectAnimator.ofFloat(greetingHeader, View.TRANSLATION_Y, 0f, -20f)

        val fadeInBrandAlpha = ObjectAnimator.ofFloat(brandHeader, View.ALPHA, 0f, 1f)
        val fadeInBrandY = ObjectAnimator.ofFloat(brandHeader, View.TRANSLATION_Y, 20f, 0f)

        val animatorSet = AnimatorSet().apply {
            playTogether(fadeOutGreetingAlpha, fadeOutGreetingY, fadeInBrandAlpha, fadeInBrandY)
            duration = 600
            interpolator = AccelerateDecelerateInterpolator()
        }

        animatorSet.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: android.animation.Animator) {
                greetingHeader.visibility = View.GONE
            }
        })

        animatorSet.start()
    }

    private fun setupScrollListener() {
        homeScrollView?.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            if (scrollY > 50 && !isTransitioned) {
                performCrossFadeTransition()
            }
        }
    }
}
