package com.example.freshcart.utils;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.example.freshcart.database.DatabaseHelper;
import com.example.freshcart.models.CartItem;
import com.example.freshcart.models.Product;
import com.example.freshcart.utils.FirebaseCartManager;

import java.util.ArrayList;
import java.util.List;

public class CartManager {

    // Keep recently viewed in memory for session
    public static List<Product> recentlyViewedList = new ArrayList<>();

    public static void addToCart(Context context, Product product) {
        // PRIMARY: Write to Firestore (Firebase-backed, cross-device)
        FirebaseCartManager.INSTANCE.addToCart(product, null);

        // SECONDARY: Also write to local SQLite for legacy compatibility
        SessionManager session = new SessionManager(context);
        int userId = session.getUserId();
        
        try (DatabaseHelper dbHelper = new DatabaseHelper(context);
             SQLiteDatabase db = dbHelper.getWritableDatabase()) {
             
             // Ensure product exists in local SQLite DB for cart JOIN queries
             ContentValues pValues = new ContentValues();
             pValues.put(DatabaseHelper.COLUMN_ID, product.getId());
             pValues.put(DatabaseHelper.COLUMN_NAME, product.getName());
             pValues.put(DatabaseHelper.COLUMN_PRICE, product.getPrice());
             pValues.put(DatabaseHelper.COLUMN_UNIT, product.getUnit() != null ? product.getUnit() : "unit");
             pValues.put(DatabaseHelper.COLUMN_IMAGE, product.getImageName() != null ? product.getImageName() : (product.getCustomImageUrl() != null ? product.getCustomImageUrl() : "apple"));
             pValues.put(DatabaseHelper.COLUMN_CATEGORY, product.getCategory() != null ? product.getCategory() : "General");
             pValues.put(DatabaseHelper.COLUMN_STOCK, product.isInStock() ? 100 : 0);
             db.insertWithOnConflict(DatabaseHelper.TABLE_PRODUCTS, null, pValues, SQLiteDatabase.CONFLICT_REPLACE);
             
             // Check if already in cart
             Cursor cursor = db.rawQuery("SELECT * FROM " + DatabaseHelper.TABLE_CART + 
                     " WHERE " + DatabaseHelper.COLUMN_CART_USER_ID + "=? AND " +
                     DatabaseHelper.COLUMN_CART_PRODUCT_ID + "=? AND " +
                     DatabaseHelper.COLUMN_CART_SAVED + "=0", 
                     new String[]{String.valueOf(userId), product.getId()});
                     
             if (cursor != null && cursor.moveToFirst()) {
                 int qtyIndex = cursor.getColumnIndex(DatabaseHelper.COLUMN_CART_QTY);
                 int idIndex = cursor.getColumnIndex(DatabaseHelper.COLUMN_CART_ID);
                 int qty = cursor.getInt(qtyIndex);
                 int cartId = cursor.getInt(idIndex);
                 
                 ContentValues values = new ContentValues();
                 values.put(DatabaseHelper.COLUMN_CART_QTY, qty + 1);
                 db.update(DatabaseHelper.TABLE_CART, values, DatabaseHelper.COLUMN_CART_ID + "=?", new String[]{String.valueOf(cartId)});
                 cursor.close();
             } else {
                 ContentValues values = new ContentValues();
                 values.put(DatabaseHelper.COLUMN_CART_USER_ID, userId);
                 values.put(DatabaseHelper.COLUMN_CART_PRODUCT_ID, product.getId());
                 values.put(DatabaseHelper.COLUMN_CART_QTY, 1);
                 values.put(DatabaseHelper.COLUMN_CART_SAVED, 0);
                 db.insert(DatabaseHelper.TABLE_CART, null, values);
             }
             if (cursor != null && !cursor.isClosed()) cursor.close();
        }
    }

    public static void updateQuantity(Context context, String productId, int newQty) {
        SessionManager session = new SessionManager(context);
        int userId = session.getUserId();
        try (DatabaseHelper dbHelper = new DatabaseHelper(context);
             SQLiteDatabase db = dbHelper.getWritableDatabase()) {
             ContentValues values = new ContentValues();
             values.put(DatabaseHelper.COLUMN_CART_QTY, newQty);
             db.update(DatabaseHelper.TABLE_CART, values, 
                 DatabaseHelper.COLUMN_CART_USER_ID + "=? AND " + DatabaseHelper.COLUMN_CART_PRODUCT_ID + "=?", 
                 new String[]{String.valueOf(userId), productId});
        }
    }

    public static void removeFromCart(Context context, String productId, boolean isSaved) {
        SessionManager session = new SessionManager(context);
        int userId = session.getUserId();
        try (DatabaseHelper dbHelper = new DatabaseHelper(context);
             SQLiteDatabase db = dbHelper.getWritableDatabase()) {
             db.delete(DatabaseHelper.TABLE_CART, 
                 DatabaseHelper.COLUMN_CART_USER_ID + "=? AND " + 
                 DatabaseHelper.COLUMN_CART_PRODUCT_ID + "=? AND " + 
                 DatabaseHelper.COLUMN_CART_SAVED + "=?", 
                 new String[]{String.valueOf(userId), productId, isSaved ? "1" : "0"});
        }
    }

    public static void toggleSaved(Context context, String productId, boolean toSaved) {
        SessionManager session = new SessionManager(context);
        int userId = session.getUserId();
        try (DatabaseHelper dbHelper = new DatabaseHelper(context);
             SQLiteDatabase db = dbHelper.getWritableDatabase()) {
             ContentValues values = new ContentValues();
             values.put(DatabaseHelper.COLUMN_CART_SAVED, toSaved ? 1 : 0);
             db.update(DatabaseHelper.TABLE_CART, values, 
                 DatabaseHelper.COLUMN_CART_USER_ID + "=? AND " + DatabaseHelper.COLUMN_CART_PRODUCT_ID + "=?", 
                 new String[]{String.valueOf(userId), productId});
        }
    }

    public static List<CartItem> getCartItems(Context context, boolean isSaved) {
        List<CartItem> items = new ArrayList<>();
        SessionManager session = new SessionManager(context);
        int userId = session.getUserId();
        try (DatabaseHelper dbHelper = new DatabaseHelper(context);
             SQLiteDatabase db = dbHelper.getReadableDatabase()) {
             String query = "SELECT c.*, p.* FROM " + DatabaseHelper.TABLE_CART + " c " +
                            "LEFT JOIN " + DatabaseHelper.TABLE_PRODUCTS + " p ON c." + DatabaseHelper.COLUMN_CART_PRODUCT_ID + " = p." + DatabaseHelper.COLUMN_ID +
                            " WHERE c." + DatabaseHelper.COLUMN_CART_USER_ID + "=? AND c." + DatabaseHelper.COLUMN_CART_SAVED + "=?";
             Cursor cursor = db.rawQuery(query, new String[]{String.valueOf(userId), isSaved ? "1" : "0"});
             if (cursor != null) {
                 while (cursor.moveToNext()) {
                     int qty = cursor.getInt(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_CART_QTY));
                     int idColIdx = cursor.getColumnIndex(DatabaseHelper.COLUMN_ID);
                     String id = (idColIdx != -1 && !cursor.isNull(idColIdx)) ? cursor.getString(idColIdx) : cursor.getString(cursor.getColumnIndexOrThrow(DatabaseHelper.COLUMN_CART_PRODUCT_ID));
                     
                     int nameColIdx = cursor.getColumnIndex(DatabaseHelper.COLUMN_NAME);
                     String name = (nameColIdx != -1 && !cursor.isNull(nameColIdx)) ? cursor.getString(nameColIdx) : "Fresh Product";
                     
                     int priceColIdx = cursor.getColumnIndex(DatabaseHelper.COLUMN_PRICE);
                     double price = (priceColIdx != -1 && !cursor.isNull(priceColIdx)) ? cursor.getDouble(priceColIdx) : 100.0;
                     
                     int catColIdx = cursor.getColumnIndex(DatabaseHelper.COLUMN_CATEGORY);
                     String cat = (catColIdx != -1 && !cursor.isNull(catColIdx)) ? cursor.getString(catColIdx) : "General";
                     
                     int unitColIdx = cursor.getColumnIndex(DatabaseHelper.COLUMN_UNIT);
                     String unit = (unitColIdx != -1 && !cursor.isNull(unitColIdx)) ? cursor.getString(unitColIdx) : "unit";
                     
                     int imgColIdx = cursor.getColumnIndex(DatabaseHelper.COLUMN_IMAGE);
                     String img = (imgColIdx != -1 && !cursor.isNull(imgColIdx)) ? cursor.getString(imgColIdx) : "apple";
                     
                     Product p = new Product(id, name, price, unit, img, true);
                     items.add(new CartItem(p, qty, isSaved));
                 }
                 cursor.close();
             }
        }
        return items;
    }

    public static void clearCart(Context context) {
        // Clear Firebase cart items
        FirebaseCartManager.INSTANCE.clearCart(context, null);

        SessionManager session = new SessionManager(context);
        int userId = session.getUserId();
        try (DatabaseHelper dbHelper = new DatabaseHelper(context);
             SQLiteDatabase db = dbHelper.getWritableDatabase()) {
             db.delete(DatabaseHelper.TABLE_CART, 
                 DatabaseHelper.COLUMN_CART_USER_ID + "=? AND " + DatabaseHelper.COLUMN_CART_SAVED + "=0", 
                 new String[]{String.valueOf(userId)});
        }
    }

    public static void addToRecentlyViewed(Product product) {
        for (int i = 0; i < recentlyViewedList.size(); i++) {
            if (recentlyViewedList.get(i).getId().equals(product.getId())) {
                recentlyViewedList.remove(i);
                break;
            }
        }
        recentlyViewedList.add(0, product);
        if (recentlyViewedList.size() > 5) {
            recentlyViewedList.remove(recentlyViewedList.size() - 1);
        }
    }
}
