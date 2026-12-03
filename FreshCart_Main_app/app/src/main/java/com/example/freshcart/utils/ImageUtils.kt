package com.example.freshcart.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.ImageView
import com.bumptech.glide.Glide
import com.example.freshcart.R
import java.io.ByteArrayOutputStream
import java.io.InputStream

object ImageUtils {

    /**
     * Resizes and compresses an image URI into a Base64 JPEG string under 25KB.
     */
    @JvmStatic
    fun uriToBase64(context: Context, uri: Uri?): String? {
        if (uri == null) return null
        return try {
            val inputStream: InputStream? = context.contentResolver.openInputStream(uri)
            val bitmap = BitmapFactory.decodeStream(inputStream) ?: return null

            val width = bitmap.width
            val height = bitmap.height
            val maxDim = 256
            var newWidth = width
            var newHeight = height

            if (width > maxDim || height > maxDim) {
                if (width > height) {
                    newHeight = (height * maxDim) / width
                    newWidth = maxDim
                } else {
                    newWidth = (width * maxDim) / height
                    newHeight = maxDim
                }
            }
            val scaledBitmap = Bitmap.createScaledBitmap(bitmap, newWidth, newHeight, true)
            val outputStream = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream)
            val byteArray = outputStream.toByteArray()
            Base64.encodeToString(byteArray, Base64.DEFAULT)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Loads a product image (either Base64 string or standard URL/URI) into an ImageView.
     */
    @JvmStatic
    fun loadProductImage(context: Context, imageSource: String?, imageView: ImageView?, placeholderRes: Int = R.drawable.ic_box) {
        if (imageView == null) return
        if (imageSource.isNullOrBlank()) {
            imageView.setImageResource(placeholderRes)
            return
        }

        try {
            if (!imageSource.startsWith("content://") && !imageSource.startsWith("http://") && !imageSource.startsWith("https://")) {
                val decodedString = Base64.decode(imageSource, Base64.DEFAULT)
                val decodedByte = BitmapFactory.decodeByteArray(decodedString, 0, decodedString.size)
                if (decodedByte != null) {
                    imageView.setImageBitmap(decodedByte)
                    return
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        Glide.with(context)
            .load(imageSource)
            .placeholder(placeholderRes)
            .error(placeholderRes)
            .into(imageView)
    }
}
