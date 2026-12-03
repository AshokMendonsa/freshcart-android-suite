package com.freshcart.admin.ui.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import android.widget.ImageView;
import com.bumptech.glide.Glide;
import com.freshcart.admin.R;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class ImageUtils {

    /**
     * Resizes and compresses an image URI into a Base64 JPEG string under 25KB.
     */
    public static String uriToBase64(Context context, Uri uri) {
        if (uri == null) return null;
        try {
            InputStream inputStream = context.getContentResolver().openInputStream(uri);
            Bitmap bitmap = BitmapFactory.decodeStream(inputStream);
            if (bitmap == null) return null;

            // Target max dimension of 256px for thumbnail compression
            int width = bitmap.getWidth();
            int height = bitmap.getHeight();
            int maxDim = 256;
            if (width > maxDim || height > maxDim) {
                if (width > height) {
                    height = (height * maxDim) / width;
                    width = maxDim;
                } else {
                    width = (width * maxDim) / height;
                    height = maxDim;
                }
            }
            Bitmap scaledBitmap = Bitmap.createScaledBitmap(bitmap, width, height, true);
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 70, outputStream);
            byte[] byteArray = outputStream.toByteArray();
            return Base64.encodeToString(byteArray, Base64.DEFAULT);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * Loads a profile image (either Base64 string, Data URI, or standard URL/URI) into an ImageView.
     */
    public static void loadProfileImage(Context context, String imageSource, ImageView imageView) {
        if (imageView == null) return;
        if (imageSource == null || imageSource.trim().isEmpty()) {
            imageView.setImageResource(R.drawable.ic_profile_minimal);
            return;
        }

        if (context instanceof android.app.Activity) {
            android.app.Activity act = (android.app.Activity) context;
            if (act.isFinishing() || act.isDestroyed()) return;
        }

        try {
            // Check if it is a Base64 string or Data URI (e.g. data:image/jpeg;base64,...)
            if (imageSource.startsWith("data:image/") || (!imageSource.startsWith("content://") && !imageSource.startsWith("http://") && !imageSource.startsWith("https://") && !imageSource.startsWith("file://"))) {
                String cleanBase64 = imageSource.trim();
                if (cleanBase64.contains(",")) {
                    cleanBase64 = cleanBase64.substring(cleanBase64.indexOf(",") + 1).trim();
                }
                byte[] decodedString = Base64.decode(cleanBase64, Base64.DEFAULT);
                Bitmap decodedByte = BitmapFactory.decodeByteArray(decodedString, 0, decodedString.length);
                if (decodedByte != null) {
                    if (context != null) {
                        Glide.with(context)
                                .load(decodedByte)
                                .circleCrop()
                                .placeholder(R.drawable.ic_profile_minimal)
                                .error(R.drawable.ic_profile_minimal)
                                .into(imageView);
                    } else {
                        imageView.setImageBitmap(decodedByte);
                    }
                    return;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (context == null) return;

        // Fallback to Glide for standard URIs or URLs
        try {
            Glide.with(context)
                    .load(imageSource)
                    .circleCrop()
                    .placeholder(R.drawable.ic_profile_minimal)
                    .error(R.drawable.ic_profile_minimal)
                    .into(imageView);
        } catch (Exception e) {
            e.printStackTrace();
            imageView.setImageResource(R.drawable.ic_profile_minimal);
        }
    }

    /**
     * Loads a product image (either Base64 string, Data URI, or standard URL/URI) into an ImageView.
     */
    public static void loadProductImage(Context context, String imageSource, ImageView imageView) {
        if (imageView == null) return;
        if (imageSource == null || imageSource.trim().isEmpty()) {
            imageView.setImageResource(R.drawable.ic_box_minimal);
            return;
        }

        if (context instanceof android.app.Activity) {
            android.app.Activity act = (android.app.Activity) context;
            if (act.isFinishing() || act.isDestroyed()) return;
        }

        try {
            if (imageSource.startsWith("data:image/") || (!imageSource.startsWith("content://") && !imageSource.startsWith("http://") && !imageSource.startsWith("https://") && !imageSource.startsWith("file://"))) {
                String cleanBase64 = imageSource.trim();
                if (cleanBase64.contains(",")) {
                    cleanBase64 = cleanBase64.substring(cleanBase64.indexOf(",") + 1).trim();
                }
                byte[] decodedString = Base64.decode(cleanBase64, Base64.DEFAULT);
                Bitmap decodedByte = BitmapFactory.decodeByteArray(decodedString, 0, decodedString.length);
                if (decodedByte != null) {
                    if (context != null) {
                        Glide.with(context)
                                .load(decodedByte)
                                .placeholder(R.drawable.ic_box_minimal)
                                .error(R.drawable.ic_box_minimal)
                                .into(imageView);
                    } else {
                        imageView.setImageBitmap(decodedByte);
                    }
                    return;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (context == null) return;

        try {
            Glide.with(context)
                    .load(imageSource)
                    .placeholder(R.drawable.ic_box_minimal)
                    .error(R.drawable.ic_box_minimal)
                    .into(imageView);
        } catch (Exception e) {
            e.printStackTrace();
            imageView.setImageResource(R.drawable.ic_box_minimal);
        }
    }
}
