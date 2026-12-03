package com.example.freshcart.utils

import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.widget.Toast
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

object InvoicePdfGenerator {

    data class InvoiceItem(
        val name: String,
        val quantity: Int,
        val unitPrice: Double,
        val total: Double
    )

    data class InvoiceData(
        val orderId: String,
        val customerName: String,
        val customerPhone: String,
        val deliveryAddress: String,
        val deliverySlot: String,
        val paymentMethod: String,
        val paymentStatus: String,
        val deliveryOtp: String,
        val subtotal: Double,
        val deliveryFee: Double,
        val discount: Double,
        val tip: Double,
        val total: Double,
        val items: List<InvoiceItem>,
        val timestamp: Long = System.currentTimeMillis()
    )

    /**
     * Generates a professional tax invoice PDF using native Android PdfDocument
     */
    fun createInvoicePdf(context: Context, data: InvoiceData): File? {
        return try {
            val pdfDoc = PdfDocument()
            val pageWidth = 595 // A4 standard width (pt)
            val pageHeight = 842 // A4 standard height (pt)

            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            val canvas = page.canvas

            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val margin = 36f
            var y = margin + 20f

            // --- 1. Header Banner ---
            val headerBg = Paint().apply {
                color = Color.parseColor("#16A34A")
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(margin, y - 10, pageWidth - margin, y + 60, 12f, 12f, headerBg)

            paint.color = Color.WHITE
            paint.textSize = 20f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("FRESHCART TAX INVOICE", margin + 16, y + 22, paint)

            paint.textSize = 10f
            paint.typeface = Typeface.DEFAULT
            canvas.drawText("FreshCart Retail Pvt. Ltd. | 100% Organic & Fresh Groceries", margin + 16, y + 42, paint)

            y += 85f

            // --- 2. Company & Tax Registration Details ---
            paint.color = Color.parseColor("#374151")
            paint.textSize = 10f
            canvas.drawText("GSTIN: 29AABCF1234F1Z5  |  FSSAI Lic: 11223334000189", margin, y, paint)
            y += 16f
            canvas.drawText("Support: support@freshcart.in  |  Toll Free: 1800-FRESH-CART", margin, y, paint)
            y += 20f

            // Divider
            val linePaint = Paint().apply {
                color = Color.parseColor("#E5E7EB")
                strokeWidth = 1.5f
            }
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 18f

            // --- 3. Order & Customer Info (2 columns) ---
            paint.color = Color.parseColor("#111827")
            paint.textSize = 12f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("ORDER DETAILS", margin, y, paint)
            canvas.drawText("DELIVERY TO", pageWidth / 2f + 10, y, paint)
            y += 16f

            paint.textSize = 10f
            paint.typeface = Typeface.DEFAULT
            paint.color = Color.parseColor("#4B5563")

            val dateStr = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(data.timestamp))
            canvas.drawText("Order ID: #${data.orderId}", margin, y, paint)
            canvas.drawText("Customer: ${data.customerName}", pageWidth / 2f + 10, y, paint)
            y += 14f

            canvas.drawText("Date: $dateStr", margin, y, paint)
            canvas.drawText("Phone: ${data.customerPhone}", pageWidth / 2f + 10, y, paint)
            y += 14f

            canvas.drawText("Delivery Slot: ${data.deliverySlot}", margin, y, paint)
            val addrSnippet = if (data.deliveryAddress.length > 35) data.deliveryAddress.take(35) + "..." else data.deliveryAddress
            canvas.drawText("Address: $addrSnippet", pageWidth / 2f + 10, y, paint)
            y += 14f

            canvas.drawText("Payment: ${data.paymentMethod} (${data.paymentStatus})", margin, y, paint)
            if (data.deliveryOtp.isNotEmpty()) {
                paint.color = Color.parseColor("#B45309")
                paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                canvas.drawText("Delivery OTP: ${data.deliveryOtp}", pageWidth / 2f + 10, y, paint)
            }
            y += 24f

            // --- 4. Items Table Header ---
            val tableHeaderBg = Paint().apply {
                color = Color.parseColor("#F3F4F6")
                style = Paint.Style.FILL
            }
            canvas.drawRect(margin, y - 6, pageWidth - margin, y + 16, tableHeaderBg)

            paint.color = Color.parseColor("#1F2937")
            paint.textSize = 10f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)

            canvas.drawText("ITEM DESCRIPTION", margin + 8, y + 8, paint)
            canvas.drawText("QTY", pageWidth - margin - 150, y + 8, paint)
            canvas.drawText("UNIT PRICE", pageWidth - margin - 100, y + 8, paint)
            canvas.drawText("TOTAL", pageWidth - margin - 40, y + 8, paint)
            y += 26f

            // --- 5. Item Rows ---
            paint.typeface = Typeface.DEFAULT
            paint.textSize = 9.5f
            for (item in data.items) {
                paint.color = Color.parseColor("#374151")
                val nameSnippet = if (item.name.length > 36) item.name.take(36) + "..." else item.name
                canvas.drawText(nameSnippet, margin + 8, y, paint)
                canvas.drawText("x ${item.quantity}", pageWidth - margin - 150, y, paint)
                canvas.drawText("₹${item.unitPrice.toInt()}", pageWidth - margin - 100, y, paint)
                canvas.drawText("₹${item.total.toInt()}", pageWidth - margin - 40, y, paint)

                y += 16f
                if (y > pageHeight - 160) break
            }

            y += 10f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 18f

            // --- 6. Summary Totals ---
            val sumColLeft = pageWidth / 2f + 20
            paint.color = Color.parseColor("#4B5563")
            paint.textSize = 10f

            canvas.drawText("Items Subtotal:", sumColLeft, y, paint)
            canvas.drawText("₹${data.subtotal.toInt()}", pageWidth - margin - 40, y, paint)
            y += 14f

            canvas.drawText("Delivery Fee:", sumColLeft, y, paint)
            val delText = if (data.deliveryFee == 0.0) "FREE" else "₹${data.deliveryFee.toInt()}"
            canvas.drawText(delText, pageWidth - margin - 40, y, paint)
            y += 14f

            if (data.discount > 0) {
                paint.color = Color.parseColor("#16A34A")
                canvas.drawText("Discount / Coupon:", sumColLeft, y, paint)
                canvas.drawText("-₹${data.discount.toInt()}", pageWidth - margin - 40, y, paint)
                y += 14f
            }

            if (data.tip > 0) {
                paint.color = Color.parseColor("#4B5563")
                canvas.drawText("Rider Tip:", sumColLeft, y, paint)
                canvas.drawText("+₹${data.tip.toInt()}", pageWidth - margin - 40, y, paint)
                y += 14f
            }

            // Tax note
            val cgst = (data.total * 0.025)
            val sgst = (data.total * 0.025)
            paint.color = Color.parseColor("#9CA3AF")
            paint.textSize = 8.5f
            canvas.drawText("*Includes ₹${String.format(Locale.getDefault(), "%.2f", cgst)} CGST (2.5%) + ₹${String.format(Locale.getDefault(), "%.2f", sgst)} SGST (2.5%)", margin, y - 8, paint)

            paint.color = Color.parseColor("#111827")
            paint.textSize = 13f
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            canvas.drawText("Grand Total:", sumColLeft, y + 4, paint)
            paint.color = Color.parseColor("#16A34A")
            canvas.drawText("₹${data.total.toInt()}", pageWidth - margin - 40, y + 4, paint)

            y += 36f

            // --- 7. Verification QR & Footer ---
            val qrBitmap = generateQrBitmap("freshcart://verify?order=${data.orderId}&amt=${data.total.toInt()}", 70, 70)
            if (qrBitmap != null) {
                canvas.drawBitmap(qrBitmap, margin, y, null)
            }

            paint.color = Color.parseColor("#6B7280")
            paint.textSize = 9f
            paint.typeface = Typeface.DEFAULT
            canvas.drawText("Scan QR code above for official order authenticity verification.", margin + 80, y + 25, paint)
            canvas.drawText("Thank you for shopping with FreshCart! Have questions? Contact 24x7 support in-app.", margin + 80, y + 42, paint)

            pdfDoc.finishPage(page)

            // Save to File
            val invoicesDir = File(context.cacheDir, "invoices")
            if (!invoicesDir.exists()) invoicesDir.mkdirs()
            val file = File(invoicesDir, "FreshCart_Invoice_${data.orderId}.pdf")
            val outputStream = FileOutputStream(file)
            pdfDoc.writeTo(outputStream)
            outputStream.close()
            pdfDoc.close()

            file
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Generates a QR Code Bitmap using ZXing
     */
    fun generateQrBitmap(content: String, width: Int, height: Int): Bitmap? {
        return try {
            val writer = QRCodeWriter()
            val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, width, height)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
            for (x in 0 until width) {
                for (y in 0 until height) {
                    bitmap.setPixel(x, y, if (bitMatrix.get(x, y)) Color.BLACK else Color.WHITE)
                }
            }
            bitmap
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Opens PDF in Android default viewer
     */
    fun openPdfViewer(context: Context, file: File) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(Intent.createChooser(intent, "Open Invoice PDF"))
        } catch (e: Exception) {
            Toast.makeText(context, "No PDF viewer found or unable to open", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Prints the invoice PDF via Android PrintManager
     */
    fun printInvoicePdf(context: Context, file: File, jobName: String = "FreshCart_Invoice") {
        try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            if (printManager != null) {
                val printAdapter = object : PrintDocumentAdapter() {
                    override fun onLayout(
                        oldAttributes: PrintAttributes?,
                        newAttributes: PrintAttributes?,
                        cancellationSignal: CancellationSignal?,
                        callback: LayoutResultCallback?,
                        extras: Bundle?
                    ) {
                        if (cancellationSignal?.isCanceled == true) {
                            callback?.onLayoutCancelled()
                            return
                        }
                        val info = PrintDocumentInfo.Builder("$jobName.pdf")
                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                            .setPageCount(1)
                            .build()
                        callback?.onLayoutFinished(info, true)
                    }

                    override fun onWrite(
                        pages: Array<out PageRange>?,
                        destination: ParcelFileDescriptor?,
                        cancellationSignal: CancellationSignal?,
                        callback: WriteResultCallback?
                    ) {
                        try {
                            FileInputStream(file).use { input ->
                                FileOutputStream(destination?.fileDescriptor).use { output ->
                                    input.copyTo(output)
                                }
                            }
                            callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                        } catch (e: Exception) {
                            callback?.onWriteFailed(e.message)
                        }
                    }
                }
                printManager.print(jobName, printAdapter, PrintAttributes.Builder().build())
            } else {
                Toast.makeText(context, "Printing service unavailable", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Printing error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Formats clean receipt summary text for WhatsApp, SMS, or Email
     */
    fun generateShareableReceiptText(data: InvoiceData): String {
        val sb = StringBuilder()
        sb.append("🧾 *FreshCart Order Invoice*\n")
        sb.append("━━━━━━━━━━━━━━━━━━━━\n")
        sb.append("📦 Order ID: #${data.orderId}\n")
        sb.append("📅 Date: ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(data.timestamp))}\n")
        sb.append("👤 Customer: ${data.customerName}\n")
        sb.append("📍 Address: ${data.deliveryAddress}\n")
        if (data.deliveryOtp.isNotEmpty()) {
            sb.append("🔐 Delivery OTP: *${data.deliveryOtp}*\n")
        }
        sb.append("━━━━━━━━━━━━━━━━━━━━\n")
        sb.append("🛒 *Items Ordered:*\n")
        for (item in data.items) {
            sb.append("• ${item.name} (x${item.quantity}) - ₹${item.total.toInt()}\n")
        }
        sb.append("━━━━━━━━━━━━━━━━━━━━\n")
        sb.append("Subtotal: ₹${data.subtotal.toInt()}\n")
        sb.append("Delivery: ${if (data.deliveryFee == 0.0) "FREE" else "₹" + data.deliveryFee.toInt()}\n")
        if (data.discount > 0) sb.append("Discount: -₹${data.discount.toInt()}\n")
        if (data.tip > 0) sb.append("Rider Tip: +₹${data.tip.toInt()}\n")
        sb.append("💰 *Grand Total: ₹${data.total.toInt()}*\n")
        sb.append("💳 Payment: ${data.paymentMethod} (${data.paymentStatus})\n")
        sb.append("━━━━━━━━━━━━━━━━━━━━\n")
        sb.append("🌿 Fresh & 100% Organic Groceries by FreshCart\n")
        sb.append("Track order: freshcart://track?orderId=${data.orderId}\n")
        return sb.toString()
    }

    /**
     * Shares invoice receipt text and attached PDF via system share sheet
     */
    fun shareReceipt(context: Context, data: InvoiceData, pdfFile: File?) {
        try {
            val shareText = generateShareableReceiptText(data)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "FreshCart Invoice #${data.orderId}")
                putExtra(Intent.EXTRA_TEXT, shareText)

                if (pdfFile != null && pdfFile.exists()) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                    putExtra(Intent.EXTRA_STREAM, uri)
                    type = "application/pdf"
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            context.startActivity(Intent.createChooser(intent, "Share FreshCart Invoice via"))
        } catch (e: Exception) {
            Toast.makeText(context, "Sharing error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Directly launches the Email client (Gmail, Outlook, etc.) with prefilled invoice text and attached PDF
     */
    fun sendReceiptViaEmail(context: Context, data: InvoiceData, pdfFile: File?, toEmail: String? = null) {
        try {
            val shareText = generateShareableReceiptText(data)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "message/rfc822"
                if (!toEmail.isNullOrEmpty()) {
                    putExtra(Intent.EXTRA_EMAIL, arrayOf(toEmail))
                }
                putExtra(Intent.EXTRA_SUBJECT, "FreshCart Tax Invoice: Order #${data.orderId}")
                putExtra(Intent.EXTRA_TEXT, shareText)

                if (pdfFile != null && pdfFile.exists()) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            context.startActivity(Intent.createChooser(intent, "Send Invoice via Email"))
        } catch (e: Exception) {
            Toast.makeText(context, "Email client error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
