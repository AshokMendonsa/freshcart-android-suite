package com.example.freshcart.utils

import android.content.Context
import com.example.freshcart.BuildConfig
import com.stripe.android.PaymentConfiguration
import com.stripe.android.paymentsheet.PaymentSheet
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

/**
 * StripePaymentManager
 *
 * Handles creating PaymentIntents via the Stripe REST API (test mode) and
 * returning the clientSecret needed to launch the PaymentSheet.
 *
 * Direct secret-key usage is fine in TEST MODE only.
 * For production, move PaymentIntent creation to a Firebase Cloud Function
 * and never ship the secret key in the APK.
 */
object StripePaymentManager {

    private val client = OkHttpClient()
    private val JSON_MEDIA_TYPE = "application/x-www-form-urlencoded".toMediaType()

    /** Initialise Stripe SDK with the publishable key. Call once in Application or first Activity. */
    fun init(context: Context) {
        PaymentConfiguration.init(context, BuildConfig.STRIPE_PUBLISHABLE_KEY)
    }

    /**
     * Creates a Stripe PaymentIntent for the given amount in INR paise
     * (e.g. ₹200 → amountInPaise = 20000).
     *
     * @param amountInPaise  Amount in smallest currency unit (paise for INR)
     * @param description    Payment description shown on Stripe dashboard
     * @param onSuccess      Called with (clientSecret, paymentIntentId) on success
     * @param onFailure      Called with an error message on failure
     */
    fun createPaymentIntent(
        amountInPaise: Int,
        description: String = "FreshCart Order",
        onSuccess: (clientSecret: String, paymentIntentId: String) -> Unit,
        onFailure: (error: String) -> Unit
    ) {
        val body = "amount=$amountInPaise&currency=inr&description=${description.replace(" ", "+")}&payment_method_types[]=card"
            .toRequestBody(JSON_MEDIA_TYPE)

        val request = Request.Builder()
            .url("https://api.stripe.com/v1/payment_intents")
            .addHeader("Authorization", "Bearer ${BuildConfig.STRIPE_SECRET_KEY}")
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                onFailure("Network error: ${e.message}")
            }

            override fun onResponse(call: Call, response: Response) {
                val responseBody = response.body?.string() ?: ""
                if (response.isSuccessful) {
                    try {
                        val json = JSONObject(responseBody)
                        val clientSecret = json.getString("client_secret")
                        val paymentIntentId = json.getString("id")
                        onSuccess(clientSecret, paymentIntentId)
                    } catch (e: Exception) {
                        onFailure("Parse error: ${e.message}")
                    }
                } else {
                    try {
                        val errorJson = JSONObject(responseBody)
                        val errorMsg = errorJson.optJSONObject("error")?.optString("message") ?: "Stripe error"
                        onFailure(errorMsg)
                    } catch (e: Exception) {
                        onFailure("Stripe API error (${response.code})")
                    }
                }
            }
        })
    }

    /**
     * Builds PaymentSheet.Configuration with merchant name branding and default country set to India (IN).
     */
    fun buildPaymentSheetConfig(
        name: String? = null,
        email: String? = null,
        phone: String? = null
    ): PaymentSheet.Configuration {
        return PaymentSheet.Configuration(
            merchantDisplayName = "FreshCart",
            defaultBillingDetails = PaymentSheet.BillingDetails(
                address = PaymentSheet.Address(
                    country = "IN"
                ),
                name = name,
                email = email,
                phone = phone
            ),
            allowsDelayedPaymentMethods = false
        )
    }
}
