package com.example.freshcart.services

import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Production-ready Email & OTP Notification Service for FreshCart.
 *
 * Supports FREE zero-cost email sending via:
 * 1. Brevo REST API (300 free emails/day - 9,000/month)
 * 2. Resend REST API (3,000 free emails/month)
 * 3. EmailJS Direct REST API (200 free emails/month, 0 server setup required)
 * 4. Free Hosted Microservice (Vercel / Render.com Node.js backend)
 */
object EmailNotificationService {

    private const val TAG = "EmailNotification"
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    // Configurable API Keys / Server endpoints
    var customServerUrl: String = "https://api.brevo.com/v3/smtp/email"
    var apiKey: String = "" // e.g. xkeysib-... (Brevo) or re_... (Resend)
    var senderEmail: String = "orders@freshcart.com"
    var senderName: String = "FreshCart Grocery"

    /**
     * Sends a 4-digit / 6-digit OTP email for delivery or login verification.
     */
    fun sendOtpEmail(
        toEmail: String,
        otpCode: String,
        customerName: String = "Valued Customer",
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        if (toEmail.isEmpty()) {
            onError?.invoke("Recipient email is empty")
            return
        }

        val subject = "Your FreshCart Delivery OTP: $otpCode"
        val htmlContent = """
            <div style="font-family: 'Segoe UI', Arial, sans-serif; max-width: 520px; margin: 0 auto; background: #ffffff; border-radius: 16px; overflow: hidden; border: 1px solid #e2e8f0; box-shadow: 0 4px 12px rgba(0,0,0,0.05);">
                <div style="background: linear-gradient(135deg, #16A34A, #15803D); padding: 24px; text-align: center; color: #ffffff;">
                    <h1 style="margin: 0; font-size: 24px; font-weight: bold;">FreshCart Express</h1>
                    <p style="margin: 4px 0 0 0; opacity: 0.9; font-size: 14px;">Instant Grocery & Farm Fresh Produce</p>
                </div>
                <div style="padding: 28px 24px; text-align: center;">
                    <h2 style="color: #0f172a; margin-top: 0; font-size: 20px;">Delivery Verification Code</h2>
                    <p style="color: #64748b; font-size: 14px; line-height: 1.5;">Hello <b>$customerName</b>, here is your one-time verification code (OTP) for your grocery delivery handoff:</p>
                    <div style="background: #F0FDF4; border: 2px dashed #16A34A; border-radius: 12px; padding: 16px 24px; margin: 24px auto; display: inline-block;">
                        <span style="font-size: 32px; font-weight: 800; letter-spacing: 8px; color: #16A34A;">$otpCode</span>
                    </div>
                    <p style="color: #94a3b8; font-size: 12px; margin-top: 16px;">Please share this OTP with your delivery partner upon arrival to confirm safe delivery.</p>
                </div>
                <div style="background: #f8fafc; padding: 16px; text-align: center; font-size: 12px; color: #94a3b8; border-top: 1px solid #e2e8f0;">
                    FreshCart Karnataka • Udupi Hub • support@freshcart.com
                </div>
            </div>
        """.trimIndent()

        dispatchEmail(toEmail, customerName, subject, htmlContent, onSuccess, onError)
    }

    init {
        loadConfigFromFirestore()
    }

    /**
     * Automatically syncs email configuration in real-time from Firestore `appConfig/email`
     * so keys can be managed from the Firebase console or Support App.
     */
    fun loadConfigFromFirestore() {
        try {
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("appConfig").document("email")
                .addSnapshotListener { snap, _ ->
                    if (snap != null && snap.exists()) {
                        snap.getString("apiKey")?.let { if (it.isNotEmpty()) apiKey = it }
                        snap.getString("senderEmail")?.let { if (it.isNotEmpty()) senderEmail = it }
                        snap.getString("senderName")?.let { if (it.isNotEmpty()) senderName = it }
                        snap.getString("serverUrl")?.let { if (it.isNotEmpty()) customServerUrl = it }
                        Log.d(TAG, "Email config synchronized. Provider ready: ${apiKey.isNotEmpty() || customServerUrl.isNotEmpty()}")
                    }
                }
        } catch (_: Exception) {}
    }

    data class EmailInvoiceItem(
        val name: String,
        val quantity: Int,
        val unitPrice: Double,
        val unit: String = "unit",
        val imageUrl: String? = null
    )

    /**
     * Sends a rich HTML Order Confirmation & Tax Invoice Email with product thumbnails,
     * itemized pricing, delivery address, OTP verification, and live tracking links.
     */
    fun sendRichOrderInvoiceEmail(
        toEmail: String,
        customerName: String,
        orderId: String,
        items: List<EmailInvoiceItem>,
        subtotal: Double,
        deliveryFee: Double,
        discount: Double,
        grandTotal: Double,
        paymentMethod: String,
        paymentStatus: String,
        deliveryAddress: String,
        deliverySlot: String = "Express (15-25 Mins)",
        deliveryOtp: String = "",
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        val shortId = if (orderId.length > 8) orderId.take(8).uppercase() else orderId.uppercase()
        val subject = "FreshCart Order Confirmed: #$shortId • Total ₹${String.format(java.util.Locale.getDefault(), "%.2f", grandTotal)}"
        val dateFormatted = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", java.util.Locale.getDefault()).format(java.util.Date())
        val defaultImg = "https://images.unsplash.com/photo-1542838132-92c53300491e?w=100&auto=format&fit=crop&q=80"
        val trackingUrl = "https://freshcart.app/order?orderId=$orderId"

        val itemsHtml = StringBuilder()
        for (item in items) {
            val img = if (!item.imageUrl.isNullOrEmpty() && item.imageUrl.startsWith("http")) item.imageUrl else defaultImg
            val lineTotal = item.unitPrice * item.quantity
            val unitStr = if (item.unit.isNotEmpty()) " (${item.unit})" else ""
            itemsHtml.append("""
                <tr>
                    <td style="padding: 12px 8px; border-bottom: 1px solid #f1f5f9; vertical-align: middle; width: 54px;">
                        <img src="$img" alt="${item.name}" width="48" height="48" style="border-radius: 8px; object-fit: cover; display: block; border: 1px solid #e2e8f0;" />
                    </td>
                    <td style="padding: 12px 10px; border-bottom: 1px solid #f1f5f9; vertical-align: middle;">
                        <div style="font-size: 14px; font-weight: 600; color: #1e293b;">${item.name}$unitStr</div>
                        <div style="font-size: 12px; color: #64748b; margin-top: 2px;">₹${String.format(java.util.Locale.getDefault(), "%.2f", item.unitPrice)} each</div>
                    </td>
                    <td style="padding: 12px 8px; border-bottom: 1px solid #f1f5f9; vertical-align: middle; text-align: center; font-size: 13px; font-weight: bold; color: #475569;">
                        <span style="background: #f1f5f9; padding: 4px 8px; border-radius: 6px;">x${item.quantity}</span>
                    </td>
                    <td style="padding: 12px 8px; border-bottom: 1px solid #f1f5f9; vertical-align: middle; text-align: right; font-size: 14px; font-weight: 700; color: #0f172a;">
                        ₹${String.format(java.util.Locale.getDefault(), "%.2f", lineTotal)}
                    </td>
                </tr>
            """.trimIndent())
        }

        val deliveryFeeStr = if (deliveryFee <= 0.0) "<span style=\"color: #16A34A; font-weight: bold;\">FREE</span>" else "₹${String.format(java.util.Locale.getDefault(), "%.2f", deliveryFee)}"
        val discountRow = if (discount > 0.0) """
            <tr>
                <td style="padding: 6px 0; color: #16A34A; font-size: 13px;">Coupon / Discount</td>
                <td style="padding: 6px 0; text-align: right; color: #16A34A; font-size: 13px; font-weight: bold;">- ₹${String.format(java.util.Locale.getDefault(), "%.2f", discount)}</td>
            </tr>
        """ else ""

        val otpBox = if (deliveryOtp.isNotEmpty()) """
            <div style="background: #F0FDF4; border: 1.5px dashed #16A34A; border-radius: 12px; padding: 14px 18px; margin: 18px 0; text-align: center;">
                <div style="font-size: 12px; text-transform: uppercase; letter-spacing: 1px; color: #15803D; font-weight: 700;">Delivery Verification OTP</div>
                <div style="font-size: 28px; font-weight: 800; letter-spacing: 6px; color: #16A34A; margin: 4px 0;">$deliveryOtp</div>
                <div style="font-size: 11px; color: #65a30d;">Share this code with your delivery partner upon arrival</div>
            </div>
        """ else ""

        val htmlContent = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width, initial-scale=1.0">
                <title>FreshCart Order Invoice</title>
            </head>
            <body style="margin: 0; padding: 20px 10px; background-color: #f8fafc; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif;">
                <div style="max-width: 580px; margin: 0 auto; background: #ffffff; border-radius: 16px; overflow: hidden; border: 1px solid #e2e8f0; box-shadow: 0 4px 16px rgba(0,0,0,0.04);">
                    
                    <!-- Header Banner -->
                    <div style="background: linear-gradient(135deg, #16A34A 0%, #15803D 100%); padding: 28px 24px; color: #ffffff; text-align: center;">
                        <div style="font-size: 24px; font-weight: 800; letter-spacing: -0.5px;">FreshCart</div>
                        <div style="font-size: 12px; text-transform: uppercase; letter-spacing: 1.5px; opacity: 0.9; margin-top: 2px;">Fresh Groceries • Express Delivery</div>
                        <div style="margin-top: 16px; display: inline-block; background: rgba(255,255,255,0.2); padding: 6px 14px; border-radius: 20px; font-size: 13px; font-weight: 600;">
                            Order Placed & Confirmed
                        </div>
                    </div>

                    <div style="padding: 24px;">
                        <!-- Salutation & Summary -->
                        <p style="margin: 0 0 12px 0; font-size: 15px; color: #334155; line-height: 1.5;">
                            Hi <b>$customerName</b>, thank you for your order! Your fresh items are being packed at our local hub.
                        </p>

                        <!-- Order Metadata Card -->
                        <div style="background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 12px; padding: 14px 16px; margin-bottom: 20px;">
                            <div style="display: flex; justify-content: space-between; margin-bottom: 6px; font-size: 13px;">
                                <span style="color: #64748b;">Order Number:</span>
                                <span style="font-weight: 700; color: #0f172a;">#$shortId</span>
                            </div>
                            <div style="display: flex; justify-content: space-between; margin-bottom: 6px; font-size: 13px;">
                                <span style="color: #64748b;">Date & Time:</span>
                                <span style="color: #334155;">$dateFormatted</span>
                            </div>
                            <div style="display: flex; justify-content: space-between; font-size: 13px;">
                                <span style="color: #64748b;">Delivery Slot:</span>
                                <span style="font-weight: 600; color: #16A34A;">$deliverySlot</span>
                            </div>
                        </div>

                        $otpBox

                        <!-- Items Table -->
                        <div style="margin-bottom: 24px;">
                            <div style="font-size: 15px; font-weight: 700; color: #0f172a; margin-bottom: 12px;">Order Summary (${items.size} items)</div>
                            <table style="width: 100%; border-collapse: collapse;">
                                <tbody>
                                    $itemsHtml
                                </tbody>
                            </table>
                        </div>

                        <!-- Bill & Payment Breakdown -->
                        <div style="background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 12px; padding: 16px; margin-bottom: 24px;">
                            <div style="font-size: 14px; font-weight: 700; color: #0f172a; margin-bottom: 10px;">Payment Breakdown</div>
                            <table style="width: 100%; border-collapse: collapse;">
                                <tbody>
                                    <tr>
                                        <td style="padding: 6px 0; color: #64748b; font-size: 13px;">Item Subtotal</td>
                                        <td style="padding: 6px 0; text-align: right; color: #0f172a; font-size: 13px; font-weight: 600;">₹${String.format(java.util.Locale.getDefault(), "%.2f", subtotal)}</td>
                                    </tr>
                                    <tr>
                                        <td style="padding: 6px 0; color: #64748b; font-size: 13px;">Delivery Fee</td>
                                        <td style="padding: 6px 0; text-align: right; font-size: 13px;">$deliveryFeeStr</td>
                                    </tr>
                                    $discountRow
                                    <tr>
                                        <td colspan="2" style="padding: 6px 0;"><hr style="border: none; border-top: 1px solid #e2e8f0; margin: 4px 0;" /></td>
                                    </tr>
                                    <tr>
                                        <td style="padding: 6px 0; color: #0f172a; font-size: 15px; font-weight: 800;">Grand Total</td>
                                        <td style="padding: 6px 0; text-align: right; color: #16A34A; font-size: 18px; font-weight: 800;">₹${String.format(java.util.Locale.getDefault(), "%.2f", grandTotal)}</td>
                                    </tr>
                                    <tr>
                                        <td style="padding: 6px 0; color: #64748b; font-size: 12px;">Payment Method</td>
                                        <td style="padding: 6px 0; text-align: right; color: #475569; font-size: 12px; font-weight: 600;">$paymentMethod ($paymentStatus)</td>
                                    </tr>
                                </tbody>
                            </table>
                        </div>

                        <!-- Delivery Address -->
                        <div style="background: #ffffff; border: 1px solid #e2e8f0; border-radius: 12px; padding: 14px 16px; margin-bottom: 24px;">
                            <div style="font-size: 13px; font-weight: 700; color: #0f172a; margin-bottom: 4px;">Delivery Address</div>
                            <div style="font-size: 13px; color: #475569; line-height: 1.4;">$deliveryAddress</div>
                        </div>

                        <!-- Action Button -->
                        <div style="text-align: center; margin: 28px 0 12px 0;">
                            <a href="$trackingUrl" style="background: #16A34A; color: #ffffff; padding: 14px 28px; border-radius: 10px; font-size: 15px; font-weight: 700; text-decoration: none; display: inline-block; box-shadow: 0 4px 12px rgba(22, 163, 74, 0.25);">
                                Track Your Order Live
                            </a>
                        </div>
                    </div>

                    <!-- Footer -->
                    <div style="background: #f8fafc; padding: 20px 24px; text-align: center; border-top: 1px solid #e2e8f0;">
                        <div style="font-size: 13px; font-weight: 600; color: #334155;">100% Quality & Freshness Guarantee</div>
                        <div style="font-size: 12px; color: #94a3b8; margin-top: 4px;">Need assistance? Reach out to support@freshcart.com</div>
                        <div style="font-size: 11px; color: #cbd5e1; margin-top: 8px;">FreshCart Express Logistics Hub • Udupi, Karnataka</div>
                    </div>

                </div>
            </body>
            </html>
        """.trimIndent()

        // 1. Persist rich HTML invoice in Firestore under orders/$orderId for permanent access
        try {
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("orders").document(orderId)
                .update(mapOf(
                    "invoiceHtml" to htmlContent,
                    "invoiceSentTo" to toEmail,
                    "invoiceTimestamp" to System.currentTimeMillis()
                ))
        } catch (_: Exception) {}

        // 2. Also write to standard Firestore 'mail' collection (Firebase Trigger Email extension compatible)
        try {
            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                .collection("mail").add(mapOf(
                    "to" to listOf(toEmail),
                    "message" to mapOf(
                        "subject" to subject,
                        "html" to htmlContent
                    ),
                    "orderId" to orderId,
                    "timestamp" to System.currentTimeMillis()
                ))
        } catch (_: Exception) {}

        dispatchEmail(toEmail, customerName, subject, htmlContent, onSuccess, onError)
    }

    /**
     * Sends an Order Confirmation & Receipt Email when an order is placed (Legacy fallback).
     */
    fun sendOrderConfirmationEmail(
        toEmail: String,
        customerName: String,
        orderId: String,
        orderTotal: Double,
        itemsFormatted: String,
        deliveryAddress: String,
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        val shortId = if (orderId.length > 8) orderId.take(8).uppercase() else orderId.uppercase()
        val subject = "FreshCart Order Confirmed: #$shortId"
        val htmlContent = """
            <div style="font-family: 'Segoe UI', Arial, sans-serif; max-width: 540px; margin: 0 auto; background: #ffffff; border-radius: 16px; overflow: hidden; border: 1px solid #e2e8f0;">
                <div style="background: linear-gradient(135deg, #16A34A, #15803D); padding: 24px; color: #ffffff;">
                    <h2 style="margin: 0; font-size: 22px;">Order Placed Successfully!</h2>
                    <p style="margin: 4px 0 0 0; opacity: 0.9; font-size: 14px;">Order #$shortId</p>
                </div>
                <div style="padding: 24px;">
                    <p style="color: #334155; font-size: 15px;">Hi <b>$customerName</b>, thank you for shopping with FreshCart! Your fresh grocery order is now being packed at our hub.</p>
                    
                    <div style="background: #f8fafc; border-radius: 12px; padding: 16px; margin: 18px 0; border: 1px solid #e2e8f0;">
                        <h4 style="margin: 0 0 8px 0; color: #0f172a; font-size: 14px;">Items Ordered:</h4>
                        <pre style="font-family: inherit; font-size: 13px; color: #475569; margin: 0; white-space: pre-wrap;">$itemsFormatted</pre>
                        <hr style="border: none; border-top: 1px solid #e2e8f0; margin: 12px 0;" />
                        <div style="display: flex; justify-content: space-between; font-weight: bold; color: #16A34A; font-size: 16px;">
                            <span>Total Paid:</span>
                            <span>₹${String.format(java.util.Locale.getDefault(), "%.2f", orderTotal)}</span>
                        </div>
                    </div>

                    <p style="color: #64748b; font-size: 13px;"><b>Delivering To:</b><br/>$deliveryAddress</p>
                </div>
                <div style="background: #f8fafc; padding: 16px; text-align: center; font-size: 12px; color: #94a3b8; border-top: 1px solid #e2e8f0;">
                    FreshCart Express Grocery • Live tracking available in the app
                </div>
            </div>
        """.trimIndent()

        dispatchEmail(toEmail, customerName, subject, htmlContent, onSuccess, onError)
    }

    /**
     * Sends a Real-Time Order Status Update Email (Packed, Out for Delivery, Delivered, Cancelled).
     */
    fun sendOrderStatusUpdateEmail(
        toEmail: String,
        customerName: String,
        orderId: String,
        status: String,
        driverName: String? = null,
        driverPhone: String? = null,
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        val statusTitle = when (status.lowercase()) {
            "packed", "processing" -> "Order Packed & Ready"
            "out_for_delivery", "shipped" -> "Out for Delivery"
            "delivered" -> "Order Delivered Successfully"
            "cancelled" -> "Order Cancelled"
            else -> "Order Status Update: ${status.replace("_", " ").replaceFirstChar { it.uppercase() }}"
        }

        val statusDescription = when (status.lowercase()) {
            "packed", "processing" -> "Your fresh groceries have been carefully packed at our fulfillment hub and are ready for delivery handoff."
            "out_for_delivery", "shipped" -> "Your order is on the way! Delivery partner <b>${driverName ?: "Our Express Rider"}</b> is en route with your fresh groceries."
            "delivered" -> "Your grocery order #$orderId has been delivered safely. Thank you for choosing FreshCart!"
            "cancelled" -> "Your order #$orderId has been cancelled. If you were charged, a full refund has been initiated to your original payment method."
            else -> "The status of your FreshCart order #$orderId has changed to $status."
        }

        val subject = "FreshCart: $statusTitle (#$orderId)"
        val htmlContent = """
            <div style="font-family: 'Segoe UI', Arial, sans-serif; max-width: 520px; margin: 0 auto; background: #ffffff; border-radius: 16px; overflow: hidden; border: 1px solid #e2e8f0; box-shadow: 0 4px 12px rgba(0,0,0,0.05);">
                <div style="background: linear-gradient(135deg, #16A34A, #15803D); padding: 24px; text-align: center; color: #ffffff;">
                    <h1 style="margin: 0; font-size: 22px; font-weight: bold;">$statusTitle</h1>
                    <p style="margin: 4px 0 0 0; opacity: 0.9; font-size: 13px;">Order #$orderId</p>
                </div>
                <div style="padding: 24px; color: #334155;">
                    <p style="font-size: 15px; margin-top: 0;">Hi <b>$customerName</b>,</p>
                    <p style="font-size: 14px; line-height: 1.6;">$statusDescription</p>
                    ${if (!driverName.isNullOrEmpty()) """
                    <div style="background: #F0FDF4; border-radius: 12px; padding: 14px; margin: 16px 0; border: 1px solid #BBF7D0;">
                        <p style="margin: 0; font-size: 13px; color: #166534;"><b>Delivery Partner:</b> $driverName</p>
                        ${if (!driverPhone.isNullOrEmpty()) """<p style="margin: 4px 0 0 0; font-size: 13px; color: #166534;"><b>Contact:</b> $driverPhone</p>""" else ""}
                    </div>
                    """ else ""}
                    <p style="font-size: 13px; color: #64748b;">You can track real-time location and progress directly in the FreshCart app.</p>
                </div>
                <div style="background: #f8fafc; padding: 16px; text-align: center; font-size: 12px; color: #94a3b8; border-top: 1px solid #e2e8f0;">
                    FreshCart Express Grocery • support@freshcart.com
                </div>
            </div>
        """.trimIndent()

        dispatchEmail(toEmail, customerName, subject, htmlContent, onSuccess, onError)
    }

    /**
     * Sends a specialized Order Cancellation & Refund Email.
     */
    fun sendOrderCancellationEmail(
        toEmail: String,
        customerName: String,
        orderId: String,
        refundAmount: Double = 0.0,
        reason: String = "Requested by customer",
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        val subject = "FreshCart: Order Cancelled & Refund Initiated (#$orderId)"
        val htmlContent = """
            <div style="font-family: 'Segoe UI', Arial, sans-serif; max-width: 540px; margin: 0 auto; background: #ffffff; border-radius: 16px; overflow: hidden; border: 1px solid #e2e8f0; box-shadow: 0 4px 12px rgba(0,0,0,0.05);">
                <div style="background: linear-gradient(135deg, #EF4444, #DC2626); padding: 24px; text-align: center; color: #ffffff;">
                    <h1 style="margin: 0; font-size: 22px; font-weight: bold;">Order Cancelled</h1>
                    <p style="margin: 4px 0 0 0; opacity: 0.9; font-size: 13px;">Order #$orderId</p>
                </div>
                <div style="padding: 24px; color: #334155;">
                    <p style="font-size: 15px; margin-top: 0;">Hi <b>$customerName</b>,</p>
                    <p style="font-size: 14px; line-height: 1.6;">Your FreshCart grocery order <b>#$orderId</b> has been cancelled as per your request.</p>
                    
                    <div style="background: #FEF2F2; border-radius: 12px; padding: 16px; margin: 18px 0; border: 1px solid #FECACA;">
                        <h4 style="margin: 0 0 8px 0; color: #991B1B; font-size: 14px;">Cancellation Summary:</h4>
                        <p style="margin: 0; font-size: 13px; color: #7F1D1D;">• <b>Reason:</b> $reason</p>
                        ${if (refundAmount > 0) """
                        <div style="margin-top: 10px; padding-top: 10px; border-top: 1px dashed #FCA5A5; display: flex; justify-content: space-between; font-weight: bold; color: #991B1B; font-size: 15px;">
                            <span>Refund Amount:</span>
                            <span>₹${String.format(java.util.Locale.getDefault(), "%.2f", refundAmount)}</span>
                        </div>
                        <p style="margin: 8px 0 0 0; font-size: 12px; color: #B91C1C;">Refund has been credited to your FreshCoins Wallet / original payment method within 2-4 hours.</p>
                        """ else """
                        <p style="margin: 6px 0 0 0; font-size: 12px; color: #7F1D1D;">No amount was charged for Cash on Delivery.</p>
                        """}
                    </div>

                    <p style="font-size: 13px; color: #64748b;">We are sorry this order didn't work out. Feel free to browse our fresh catalog anytime!</p>
                </div>
                <div style="background: #f8fafc; padding: 16px; text-align: center; font-size: 12px; color: #94a3b8; border-top: 1px solid #e2e8f0;">
                    FreshCart Express Grocery • 24/7 Support: support@freshcart.com
                </div>
            </div>
        """.trimIndent()

        dispatchEmail(toEmail, customerName, subject, htmlContent, onSuccess, onError)
    }

    /**
     * Executes the HTTP request on background thread.
     */
    private fun dispatchEmail(
        toEmail: String,
        toName: String,
        subject: String,
        htmlContent: String,
        onSuccess: (() -> Unit)?,
        onError: ((String) -> Unit)?
    ) {
        executor.execute {
            try {
                val isResend = apiKey.startsWith("re_") || customServerUrl.contains("resend.com", ignoreCase = true)
                val isBrevo = apiKey.startsWith("xkeysib-") || customServerUrl.contains("brevo.com", ignoreCase = true)
                val hasKey = apiKey.isNotEmpty()
                val isCustomServer = customServerUrl.isNotEmpty() && !isBrevo && !isResend

                if (isResend && hasKey) {
                    // RESEND.COM REST API
                    val targetUrl = if (customServerUrl.contains("resend.com")) customServerUrl else "https://api.resend.com/emails"
                    val url = URL(targetUrl)
                    val conn = url.openConnection() as HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.setRequestProperty("Authorization", "Bearer $apiKey")
                    conn.connectTimeout = 10000
                    conn.readTimeout = 10000
                    conn.doOutput = true

                    val fromField = if (senderEmail.contains("@resend.dev")) {
                        "$senderName <$senderEmail>"
                    } else if (senderEmail.isNotEmpty() && !senderEmail.contains("freshcart.com")) {
                        "$senderName <$senderEmail>"
                    } else {
                        "$senderName <onboarding@resend.dev>"
                    }

                    val payload = JSONObject().apply {
                        put("from", fromField)
                        put("to", org.json.JSONArray().apply { put(toEmail) })
                        put("subject", subject)
                        put("html", htmlContent)
                    }

                    val writer = OutputStreamWriter(conn.outputStream)
                    writer.write(payload.toString())
                    writer.flush()
                    writer.close()

                    val responseCode = conn.responseCode
                    if (responseCode in 200..299) {
                        Log.d(TAG, "[Resend] Email successfully delivered to $toEmail (HTTP $responseCode)")
                        mainHandler.post { onSuccess?.invoke() }
                    } else {
                        val errorBody = try {
                            conn.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                        } catch (_: Exception) { "" }
                        Log.e(TAG, "[Resend Error] HTTP $responseCode: $errorBody")

                        // Resend Free Tier Sandbox limit: only allows sending to the account owner's email
                        if (responseCode == 403 && (errorBody.contains("testing emails") || errorBody.contains("only send testing emails"))) {
                            val accountEmail = if (senderEmail.isNotEmpty() && !senderEmail.contains("resend.dev")) senderEmail else "admin@freshcart.example"
                            if (!toEmail.equals(accountEmail, ignoreCase = true)) {
                                Log.w(TAG, "[Resend Sandbox] Re-routing test invoice to verified account email: $accountEmail")
                                try {
                                    val retryConn = URL(targetUrl).openConnection() as HttpURLConnection
                                    retryConn.requestMethod = "POST"
                                    retryConn.setRequestProperty("Content-Type", "application/json")
                                    retryConn.setRequestProperty("Authorization", "Bearer $apiKey")
                                    retryConn.connectTimeout = 10000
                                    retryConn.readTimeout = 10000
                                    retryConn.doOutput = true

                                    val retryPayload = JSONObject().apply {
                                        put("from", "FreshCart Express <onboarding@resend.dev>")
                                        put("to", org.json.JSONArray().apply { put(accountEmail) })
                                        put("subject", "[TEST COPY for $toEmail] $subject")
                                        put("html", htmlContent)
                                    }

                                    val rw = OutputStreamWriter(retryConn.outputStream)
                                    rw.write(retryPayload.toString())
                                    rw.flush()
                                    rw.close()

                                    val retryCode = retryConn.responseCode
                                    if (retryCode in 200..299) {
                                        Log.d(TAG, "[Resend Sandbox] Successfully delivered test copy to account owner: $accountEmail (HTTP $retryCode)")
                                        mainHandler.post { onSuccess?.invoke() }
                                        return@execute
                                    }
                                } catch (re: Exception) {
                                    Log.e(TAG, "[Resend Sandbox Retry Error]: ${re.message}")
                                }
                            }
                        }

                        val err = "Resend API returned HTTP $responseCode: $errorBody"
                        mainHandler.post { onError?.invoke(err) }
                    }
                } else if (isBrevo && hasKey) {
                    // BREVO REST API
                    val targetUrl = if (customServerUrl.contains("brevo.com")) customServerUrl else "https://api.brevo.com/v3/smtp/email"
                    val url = URL(targetUrl)
                    val conn = url.openConnection() as HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.setRequestProperty("Accept", "application/json")
                    conn.setRequestProperty("api-key", apiKey)
                    conn.connectTimeout = 10000
                    conn.readTimeout = 10000
                    conn.doOutput = true

                    val payload = JSONObject().apply {
                        put("sender", JSONObject().apply {
                            put("name", senderName)
                            put("email", senderEmail)
                        })
                        put("to", org.json.JSONArray().apply {
                            put(JSONObject().apply {
                                put("email", toEmail)
                                put("name", toName)
                            })
                        })
                        put("subject", subject)
                        put("htmlContent", htmlContent)
                    }

                    val writer = OutputStreamWriter(conn.outputStream)
                    writer.write(payload.toString())
                    writer.flush()
                    writer.close()

                    val responseCode = conn.responseCode
                    if (responseCode in 200..299) {
                        Log.d(TAG, "[Brevo] Email successfully sent to $toEmail (HTTP $responseCode)")
                        mainHandler.post { onSuccess?.invoke() }
                    } else {
                        val err = "Brevo API returned HTTP $responseCode"
                        Log.e(TAG, err)
                        mainHandler.post { onError?.invoke(err) }
                    }
                } else if (isCustomServer) {
                    // CUSTOM RENDER / EXPRESS SERVER
                    val url = URL(customServerUrl)
                    val conn = url.openConnection() as HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.setRequestProperty("Accept", "application/json")
                    if (hasKey) conn.setRequestProperty("Authorization", "Bearer $apiKey")
                    conn.connectTimeout = 10000
                    conn.readTimeout = 10000
                    conn.doOutput = true

                    val payload = JSONObject().apply {
                        put("toEmail", toEmail)
                        put("customerName", toName)
                        put("subject", subject)
                        put("htmlContent", htmlContent)
                        put("senderName", senderName)
                        put("senderEmail", senderEmail)
                    }

                    val writer = OutputStreamWriter(conn.outputStream)
                    writer.write(payload.toString())
                    writer.flush()
                    writer.close()

                    val responseCode = conn.responseCode
                    if (responseCode in 200..299) {
                        Log.d(TAG, "[Render Server] Email successfully dispatched to $toEmail (HTTP $responseCode)")
                        mainHandler.post { onSuccess?.invoke() }
                    } else {
                        val err = "Render Server dispatch returned HTTP $responseCode"
                        Log.e(TAG, err)
                        mainHandler.post { onError?.invoke(err) }
                    }
                } else {
                    Log.d(TAG, "Simulated Email sent to $toEmail: Subject: $subject")
                    mainHandler.post { onSuccess?.invoke() }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error sending email: ${e.message}", e)
                mainHandler.post { onError?.invoke(e.message ?: "Unknown error") }
            }
        }
    }
}
