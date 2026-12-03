package com.example.freshcart.database;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * Manages the local SQLite database for FreshCart.
 * This class handles table creation.
 * so the application is ready for demonstration immediately upon launch.
 */
public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "FreshCart.db";
    private static final int DATABASE_VERSION = 5;

    // Products Table
    public static final String TABLE_PRODUCTS = "products";
    public static final String COLUMN_ID = "id";
    public static final String COLUMN_NAME = "name";
    public static final String COLUMN_PRICE = "price";
    public static final String COLUMN_CATEGORY = "category";
    public static final String COLUMN_UNIT = "unit";
    public static final String COLUMN_IMAGE = "image";
    public static final String COLUMN_STOCK = "stock";

    // Users Table
    public static final String TABLE_USERS = "users";
    public static final String COLUMN_USER_ID = "user_id";
    public static final String COLUMN_USER_NAME = "user_name";
    public static final String COLUMN_USER_EMAIL = "email";
    public static final String COLUMN_USER_PASS = "password";
    public static final String COLUMN_USER_ROLE = "role"; // ADMIN or CUSTOMER

    // Orders Table
    public static final String TABLE_ORDERS = "orders";
    public static final String COLUMN_ORDER_ID = "order_id";
    public static final String COLUMN_ORDER_USER_ID = "user_id";
    public static final String COLUMN_ORDER_TOTAL = "total";
    public static final String COLUMN_ORDER_STATUS = "status";
    public static final String COLUMN_ORDER_DATE = "date";

    // Order Items Table
    public static final String TABLE_ORDER_ITEMS = "order_items";
    public static final String COLUMN_ITEM_ID = "item_id";
    public static final String COLUMN_ITEM_ORDER_ID = "order_id";
    public static final String COLUMN_ITEM_PRODUCT_ID = "product_id";
    public static final String COLUMN_ITEM_QTY = "qty";
    public static final String COLUMN_ITEM_PRICE = "price";

    // Cart Items Table
    public static final String TABLE_CART = "cart_items";
    public static final String COLUMN_CART_ID = "cart_id";
    public static final String COLUMN_CART_USER_ID = "user_id";
    public static final String COLUMN_CART_PRODUCT_ID = "product_id";
    public static final String COLUMN_CART_QTY = "qty";
    public static final String COLUMN_CART_SAVED = "is_saved"; // 0 false, 1 true

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createProducts = "CREATE TABLE " + TABLE_PRODUCTS + " (" +
                COLUMN_ID + " TEXT PRIMARY KEY, " +
                COLUMN_NAME + " TEXT, " +
                COLUMN_PRICE + " REAL, " +
                COLUMN_CATEGORY + " TEXT, " +
                COLUMN_UNIT + " TEXT, " +
                COLUMN_IMAGE + " TEXT, " +
                COLUMN_STOCK + " INTEGER DEFAULT 1)";
        db.execSQL(createProducts);

        String createUsers = "CREATE TABLE " + TABLE_USERS + " (" +
                COLUMN_USER_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COLUMN_USER_NAME + " TEXT, " +
                COLUMN_USER_EMAIL + " TEXT UNIQUE, " +
                COLUMN_USER_PASS + " TEXT, " +
                COLUMN_USER_ROLE + " TEXT)";
        db.execSQL(createUsers);

        String createOrders = "CREATE TABLE " + TABLE_ORDERS + " (" +
                COLUMN_ORDER_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COLUMN_ORDER_USER_ID + " INTEGER, " +
                COLUMN_ORDER_TOTAL + " REAL, " +
                COLUMN_ORDER_STATUS + " TEXT, " +
                COLUMN_ORDER_DATE + " TEXT)";
        db.execSQL(createOrders);

        String createOrderItems = "CREATE TABLE " + TABLE_ORDER_ITEMS + " (" +
                COLUMN_ITEM_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COLUMN_ITEM_ORDER_ID + " INTEGER, " +
                COLUMN_ITEM_PRODUCT_ID + " TEXT, " +
                COLUMN_ITEM_QTY + " INTEGER, " +
                COLUMN_ITEM_PRICE + " REAL)";
        db.execSQL(createOrderItems);

        String createCart = "CREATE TABLE " + TABLE_CART + " (" +
                COLUMN_CART_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COLUMN_CART_USER_ID + " INTEGER, " +
                COLUMN_CART_PRODUCT_ID + " TEXT, " +
                COLUMN_CART_QTY + " INTEGER, " +
                COLUMN_CART_SAVED + " INTEGER DEFAULT 0)";
        db.execSQL(createCart);

    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_CART);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_ORDER_ITEMS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_ORDERS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_USERS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_PRODUCTS);
        onCreate(db);
    }



    public Cursor getAllProducts() {
        SQLiteDatabase db = this.getReadableDatabase();
        if (db != null) {
            return db.rawQuery("SELECT * FROM " + TABLE_PRODUCTS, null);
        }
        return null;
    }

    public Cursor searchProducts(String query) {
        SQLiteDatabase db = this.getReadableDatabase();
        if (db != null && query != null) {
            String likeQuery = "%" + query + "%";
            return db.rawQuery(
                "SELECT * FROM " + TABLE_PRODUCTS + " WHERE " + COLUMN_NAME + " LIKE ?",
                new String[]{likeQuery}
            );
        }
        return null;
    }

    public int getProductCount() {
        Cursor c = getAllProducts();
        int count = (c != null) ? c.getCount() : 0;
        if (c != null) c.close();
        return count;
    }

    public long placeOrder(int userId, double totalAmount, java.util.List<com.example.freshcart.models.CartItem> items) {
        SQLiteDatabase db = this.getWritableDatabase();
        long orderId = -1;
        db.beginTransaction();
        try {
            ContentValues orderValues = new ContentValues();
            orderValues.put(COLUMN_ORDER_USER_ID, userId);
            orderValues.put(COLUMN_ORDER_TOTAL, totalAmount);
            orderValues.put(COLUMN_ORDER_STATUS, "PLACED");
            orderValues.put(COLUMN_ORDER_DATE, new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault()).format(new java.util.Date()));
            orderId = db.insert(TABLE_ORDERS, null, orderValues);

            if (orderId != -1) {
                for (com.example.freshcart.models.CartItem item : items) {
                    ContentValues itemValues = new ContentValues();
                    itemValues.put(COLUMN_ITEM_ORDER_ID, orderId);
                    itemValues.put(COLUMN_ITEM_PRODUCT_ID, item.getProduct().getId());
                    itemValues.put(COLUMN_ITEM_QTY, item.getQuantity());
                    itemValues.put(COLUMN_ITEM_PRICE, item.getProduct().getPrice());
                    db.insert(TABLE_ORDER_ITEMS, null, itemValues);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return orderId;
    }
}
