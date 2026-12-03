package com.example.freshcart.provider;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.UriMatcher;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteQueryBuilder;
import android.net.Uri;

import com.example.freshcart.database.DatabaseHelper;

public class FreshCartProvider extends ContentProvider {

    private DatabaseHelper dbHelper;

    public static final String AUTHORITY = "com.example.freshcart.provider";

    public static final Uri CONTENT_URI_PRODUCTS = Uri.parse("content://" + AUTHORITY + "/" + DatabaseHelper.TABLE_PRODUCTS);
    public static final Uri CONTENT_URI_ORDERS = Uri.parse("content://" + AUTHORITY + "/" + DatabaseHelper.TABLE_ORDERS);
    public static final Uri CONTENT_URI_USERS = Uri.parse("content://" + AUTHORITY + "/" + DatabaseHelper.TABLE_USERS);

    private static final int PRODUCTS = 100;
    private static final int PRODUCT_ID = 101;
    private static final int ORDERS = 200;
    private static final int ORDER_ID = 201;
    private static final int USERS = 300;
    private static final int USER_ID = 301;

    private static final UriMatcher uriMatcher = new UriMatcher(UriMatcher.NO_MATCH);

    static {
        uriMatcher.addURI(AUTHORITY, DatabaseHelper.TABLE_PRODUCTS, PRODUCTS);
        uriMatcher.addURI(AUTHORITY, DatabaseHelper.TABLE_PRODUCTS + "/#", PRODUCT_ID);
        uriMatcher.addURI(AUTHORITY, DatabaseHelper.TABLE_ORDERS, ORDERS);
        uriMatcher.addURI(AUTHORITY, DatabaseHelper.TABLE_ORDERS + "/#", ORDER_ID);
        uriMatcher.addURI(AUTHORITY, DatabaseHelper.TABLE_USERS, USERS);
        uriMatcher.addURI(AUTHORITY, DatabaseHelper.TABLE_USERS + "/#", USER_ID);
    }

    @Override
    public boolean onCreate() {
        dbHelper = new DatabaseHelper(getContext());
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        SQLiteQueryBuilder queryBuilder = new SQLiteQueryBuilder();
        int uriType = uriMatcher.match(uri);

        switch (uriType) {
            case PRODUCTS:
                queryBuilder.setTables(DatabaseHelper.TABLE_PRODUCTS);
                break;
            case PRODUCT_ID:
                queryBuilder.setTables(DatabaseHelper.TABLE_PRODUCTS);
                queryBuilder.appendWhere(DatabaseHelper.COLUMN_ID + "=" + uri.getLastPathSegment());
                break;
            case ORDERS:
                queryBuilder.setTables(DatabaseHelper.TABLE_ORDERS);
                break;
            case ORDER_ID:
                queryBuilder.setTables(DatabaseHelper.TABLE_ORDERS);
                queryBuilder.appendWhere(DatabaseHelper.COLUMN_ORDER_ID + "=" + uri.getLastPathSegment());
                break;
            case USERS:
                queryBuilder.setTables(DatabaseHelper.TABLE_USERS);
                break;
            case USER_ID:
                queryBuilder.setTables(DatabaseHelper.TABLE_USERS);
                queryBuilder.appendWhere(DatabaseHelper.COLUMN_USER_ID + "=" + uri.getLastPathSegment());
                break;
            default:
                throw new IllegalArgumentException("Unknown URI: " + uri);
        }

        SQLiteDatabase db = dbHelper.getReadableDatabase();
        Cursor cursor = queryBuilder.query(db, projection, selection, selectionArgs, null, null, sortOrder);
        cursor.setNotificationUri(getContext().getContentResolver(), uri);
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        int uriType = uriMatcher.match(uri);
        long id = 0;
        Uri resultUri = null;

        switch (uriType) {
            case PRODUCTS:
                id = db.insert(DatabaseHelper.TABLE_PRODUCTS, null, values);
                resultUri = Uri.parse(CONTENT_URI_PRODUCTS + "/" + id);
                break;
            case ORDERS:
                id = db.insert(DatabaseHelper.TABLE_ORDERS, null, values);
                resultUri = Uri.parse(CONTENT_URI_ORDERS + "/" + id);
                break;
            case USERS:
                id = db.insert(DatabaseHelper.TABLE_USERS, null, values);
                resultUri = Uri.parse(CONTENT_URI_USERS + "/" + id);
                break;
            default:
                throw new IllegalArgumentException("Unknown URI: " + uri);
        }
        getContext().getContentResolver().notifyChange(uri, null);
        return resultUri;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        int rowsDeleted = 0;
        int uriType = uriMatcher.match(uri);

        switch (uriType) {
            case PRODUCTS:
                rowsDeleted = db.delete(DatabaseHelper.TABLE_PRODUCTS, selection, selectionArgs);
                break;
            case PRODUCT_ID:
                String id = uri.getLastPathSegment();
                rowsDeleted = db.delete(DatabaseHelper.TABLE_PRODUCTS, DatabaseHelper.COLUMN_ID + "=" + id, null);
                break;
            case ORDERS:
                rowsDeleted = db.delete(DatabaseHelper.TABLE_ORDERS, selection, selectionArgs);
                break;
            case ORDER_ID:
                String oId = uri.getLastPathSegment();
                rowsDeleted = db.delete(DatabaseHelper.TABLE_ORDERS, DatabaseHelper.COLUMN_ORDER_ID + "=" + oId, null);
                break;
            default:
                throw new IllegalArgumentException("Unknown URI: " + uri);
        }
        getContext().getContentResolver().notifyChange(uri, null);
        return rowsDeleted;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        int rowsUpdated = 0;
        int uriType = uriMatcher.match(uri);

        switch (uriType) {
            case PRODUCTS:
                rowsUpdated = db.update(DatabaseHelper.TABLE_PRODUCTS, values, selection, selectionArgs);
                break;
            case PRODUCT_ID:
                String id = uri.getLastPathSegment();
                rowsUpdated = db.update(DatabaseHelper.TABLE_PRODUCTS, values, DatabaseHelper.COLUMN_ID + "=" + id, null);
                break;
            case ORDERS:
                rowsUpdated = db.update(DatabaseHelper.TABLE_ORDERS, values, selection, selectionArgs);
                break;
            case ORDER_ID:
                String oId = uri.getLastPathSegment();
                rowsUpdated = db.update(DatabaseHelper.TABLE_ORDERS, values, DatabaseHelper.COLUMN_ORDER_ID + "=" + oId, null);
                break;
            default:
                throw new IllegalArgumentException("Unknown URI: " + uri);
        }
        getContext().getContentResolver().notifyChange(uri, null);
        return rowsUpdated;
    }
}
