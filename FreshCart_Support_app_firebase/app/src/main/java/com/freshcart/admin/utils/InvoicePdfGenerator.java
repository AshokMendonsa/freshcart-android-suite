package com.freshcart.admin.utils;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.print.PageRange;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.print.PrintDocumentInfo;
import android.print.PrintManager;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class InvoicePdfGenerator {

    public static class InvoiceItem {
        public String name;
        public int quantity;
        public double unitPrice;
        public double total;

        public InvoiceItem(String name, int quantity, double unitPrice, double total) {
            this.name = name;
            this.quantity = quantity;
            this.unitPrice = unitPrice;
            this.total = total;
        }
    }

    public static class InvoiceData {
        public String orderId;
        public String customerName;
        public String customerPhone;
        public String deliveryAddress;
        public String deliverySlot;
        public String paymentMethod;
        public String paymentStatus;
        public String deliveryOtp;
        public double subtotal;
        public double deliveryFee;
        public double discount;
        public double tip;
        public double total;
        public List<InvoiceItem> items;

        public InvoiceData(String orderId, String customerName, String customerPhone,
                           String deliveryAddress, String deliverySlot, String paymentMethod,
                           String paymentStatus, String deliveryOtp, double subtotal,
                           double deliveryFee, double discount, double tip, double total,
                           List<InvoiceItem> items) {
            this.orderId = orderId;
            this.customerName = customerName;
            this.customerPhone = customerPhone;
            this.deliveryAddress = deliveryAddress;
            this.deliverySlot = deliverySlot;
            this.paymentMethod = paymentMethod;
            this.paymentStatus = paymentStatus;
            this.deliveryOtp = deliveryOtp;
            this.subtotal = subtotal;
            this.deliveryFee = deliveryFee;
            this.discount = discount;
            this.tip = tip;
            this.total = total;
            this.items = items != null ? items : new ArrayList<>();
        }
    }

    public static Bitmap generateQrBitmap(String content, int width, int height) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            com.google.zxing.common.BitMatrix bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, width, height);
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565);
            for (int x = 0; x < width; x++) {
                for (int y = 0; y < height; y++) {
                    bitmap.setPixel(x, y, bitMatrix.get(x, y) ? Color.BLACK : Color.WHITE);
                }
            }
            return bitmap;
        } catch (Exception e) {
            return null;
        }
    }

    public static File createInvoicePdf(Context context, InvoiceData data) {
        try {
            int pageWidth = 595;
            int pageHeight = 842;

            PdfDocument document = new PdfDocument();
            PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create();
            PdfDocument.Page page = document.startPage(pageInfo);
            Canvas canvas = page.getCanvas();

            Paint paint = new Paint();
            paint.setAntiAlias(true);

            // Header Background
            paint.setColor(Color.parseColor("#16A34A"));
            canvas.drawRect(0, 0, pageWidth, 85, paint);

            // Brand Title
            paint.setColor(Color.WHITE);
            paint.setTextSize(22f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            canvas.drawText("FreshCart Supermarket", 32f, 42f, paint);

            paint.setTextSize(10f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            canvas.drawText("Tax Invoice / Delivery Receipt • GSTIN: 29AABCF1234F1Z5 • FSSAI: 11221334000123", 32f, 62f, paint);

            int y = 115;
            paint.setColor(Color.parseColor("#1E293B"));
            paint.setTextSize(11f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            canvas.drawText("Order ID: #" + data.orderId, 32f, y, paint);

            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            paint.setColor(Color.parseColor("#64748B"));
            String dateStr = new SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(new Date());
            canvas.drawText("Date: " + dateStr, 340f, y, paint);

            y += 20;
            canvas.drawText("Customer: " + data.customerName + " (" + data.customerPhone + ")", 32f, y, paint);
            canvas.drawText("Delivery Slot: " + data.deliverySlot, 340f, y, paint);

            y += 20;
            canvas.drawText("Address: " + data.deliveryAddress, 32f, y, paint);

            y += 20;
            paint.setColor(Color.parseColor("#E2E8F0"));
            canvas.drawLine(32f, y, pageWidth - 32f, y, paint);

            // OTP Box
            y += 30;
            paint.setColor(Color.parseColor("#FEF3C7"));
            canvas.drawRoundRect(32f, y - 16f, 320f, y + 16f, 8f, 8f, paint);

            paint.setColor(Color.parseColor("#D97706"));
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setTextSize(11f);
            canvas.drawText("DELIVERY VERIFICATION OTP: " + data.deliveryOtp, 42f, y + 4f, paint);

            paint.setColor(Color.parseColor("#16A34A"));
            canvas.drawText("Payment: " + data.paymentStatus + " (" + data.paymentMethod + ")", 340f, y + 4f, paint);

            // Items Table Header
            y += 40;
            paint.setColor(Color.parseColor("#F1F5F9"));
            canvas.drawRect(32f, y - 14f, pageWidth - 32f, y + 14f, paint);

            paint.setColor(Color.parseColor("#334155"));
            paint.setTextSize(10f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            canvas.drawText("ITEM DESCRIPTION", 42f, y + 4f, paint);
            canvas.drawText("QTY", 360f, y + 4f, paint);
            canvas.drawText("PRICE", 440f, y + 4f, paint);
            canvas.drawText("TOTAL", 500f, y + 4f, paint);

            y += 24;
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            paint.setColor(Color.parseColor("#1E293B"));

            for (InvoiceItem item : data.items) {
                if (y > pageHeight - 160) break;
                canvas.drawText(item.name, 42f, y, paint);
                canvas.drawText("x" + item.quantity, 365f, y, paint);
                canvas.drawText("₹" + (int) item.unitPrice, 440f, y, paint);
                canvas.drawText("₹" + (int) item.total, 500f, y, paint);
                y += 18;
            }

            y += 10;
            paint.setColor(Color.parseColor("#E2E8F0"));
            canvas.drawLine(32f, y, pageWidth - 32f, y, paint);

            // Financials
            y += 22;
            paint.setColor(Color.parseColor("#64748B"));
            paint.setTextSize(10f);
            canvas.drawText("Items Subtotal:", 360f, y, paint);
            canvas.drawText("₹" + (int) data.subtotal, 500f, y, paint);

            y += 16;
            canvas.drawText("Delivery Fee:", 360f, y, paint);
            canvas.drawText(data.deliveryFee == 0 ? "FREE" : "₹" + (int) data.deliveryFee, 500f, y, paint);

            if (data.discount > 0) {
                y += 16;
                canvas.drawText("Discounts / Promo:", 360f, y, paint);
                canvas.drawText("-₹" + (int) data.discount, 500f, y, paint);
            }

            if (data.tip > 0) {
                y += 16;
                canvas.drawText("Rider Tip:", 360f, y, paint);
                canvas.drawText("+₹" + (int) data.tip, 500f, y, paint);
            }

            y += 20;
            paint.setColor(Color.parseColor("#16A34A"));
            paint.setTextSize(14f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            canvas.drawText("Grand Total:", 360f, y, paint);
            canvas.drawText("₹" + (int) data.total, 500f, y, paint);

            // QR Code
            Bitmap qr = generateQrBitmap("freshcart://verify?order=" + data.orderId + "&amt=" + (int) data.total, 80, 80);
            if (qr != null) {
                canvas.drawBitmap(qr, 42f, y - 50f, null);
                paint.setTextSize(8f);
                paint.setColor(Color.parseColor("#94A3B8"));
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
                canvas.drawText("Scan to verify invoice authenticity", 42f, y + 42f, paint);
            }

            document.finishPage(page);

            File pdfFile = new File(context.getCacheDir(), "FreshCart_Invoice_" + data.orderId + ".pdf");
            FileOutputStream fos = new FileOutputStream(pdfFile);
            document.writeTo(fos);
            fos.close();
            document.close();

            return pdfFile;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public static void openPdfViewer(Context context, File pdfFile) {
        try {
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", pdfFile);
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, "application/pdf");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(Intent.createChooser(intent, "Open Invoice PDF"));
        } catch (Exception e) {
            Toast.makeText(context, "Could not open PDF viewer: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    public static void printInvoicePdf(Context context, File pdfFile, String jobName) {
        try {
            PrintManager printManager = (PrintManager) context.getSystemService(Context.PRINT_SERVICE);
            printManager.print(jobName, new PrintDocumentAdapter() {
                @Override
                public void onLayout(PrintAttributes oldAttributes, PrintAttributes newAttributes,
                                     CancellationSignal cancellationSignal, LayoutResultCallback callback, Bundle extras) {
                    if (cancellationSignal.isCanceled()) {
                        callback.onLayoutCancelled();
                        return;
                    }
                    PrintDocumentInfo info = new PrintDocumentInfo.Builder(jobName + ".pdf")
                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                            .setPageCount(1)
                            .build();
                    callback.onLayoutFinished(info, true);
                }

                @Override
                public void onWrite(PageRange[] pages, ParcelFileDescriptor destination,
                                    CancellationSignal cancellationSignal, WriteResultCallback callback) {
                    try (InputStream input = new FileInputStream(pdfFile);
                         OutputStream output = new FileOutputStream(destination.getFileDescriptor())) {
                        byte[] buf = new byte[1024];
                        int bytesRead;
                        while ((bytesRead = input.read(buf)) > 0) {
                            output.write(buf, 0, bytesRead);
                        }
                        callback.onWriteFinished(new PageRange[]{PageRange.ALL_PAGES});
                    } catch (Exception e) {
                        callback.onWriteFailed(e.getMessage());
                    }
                }
            }, null);
        } catch (Exception e) {
            Toast.makeText(context, "Print error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    public static void shareReceipt(Context context, InvoiceData data, File pdfFile) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("🧾 *FreshCart Tax Invoice*\n");
            sb.append("Order ID: #").append(data.orderId).append("\n");
            sb.append("Customer: ").append(data.customerName).append("\n");
            sb.append("Delivery OTP: ").append(data.deliveryOtp).append("\n");
            sb.append("Status: ").append(data.paymentStatus).append(" (").append(data.paymentMethod).append(")\n");
            sb.append("Total: ₹").append((int) data.total).append("\n\n");
            sb.append("*Items:*\n");
            for (InvoiceItem item : data.items) {
                sb.append("• ").append(item.name).append(" (x").append(item.quantity).append(") - ₹").append((int) item.total).append("\n");
            }
            sb.append("\nThank you for shopping with FreshCart!");

            Intent intent = new Intent(Intent.ACTION_SEND);
            if (pdfFile != null && pdfFile.exists()) {
                Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", pdfFile);
                intent.setType("application/pdf");
                intent.putExtra(Intent.EXTRA_STREAM, uri);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                intent.setType("text/plain");
            }
            intent.putExtra(Intent.EXTRA_TEXT, sb.toString());
            intent.putExtra(Intent.EXTRA_SUBJECT, "FreshCart Invoice #" + data.orderId);
            context.startActivity(Intent.createChooser(intent, "Share Invoice"));
        } catch (Exception e) {
            Toast.makeText(context, "Share error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }
}