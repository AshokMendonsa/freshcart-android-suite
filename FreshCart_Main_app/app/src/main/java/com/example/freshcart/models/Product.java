package com.example.freshcart.models;

import java.io.Serializable;

/**
 * Product model that maps to Firestore documents under the "products" collection.
 * Extends the original SQLite-based model with Firebase fields while preserving
 * backward compatibility with adapters that use the original field names.
 *
 * Mirrors the Inventory model from the Admin Support App so products uploaded
 * by the admin are immediately consumable here.
 */
public class Product implements Serializable {

    // Firebase / Firestore fields (primary)
    private String productId;       // Firestore document ID
    private String productName;     // Full display name
    private String category;        // Vegetables | Fruits | Dairy | Bakery | Staples
    private String description;
    private double unitPrice;       // Price per unit
    private int stockQuantity;
    private String unit;            // kg | Dozen | Ltr | Pack etc.
    public boolean isActive;
    private long lastUpdated;
    private String customImageUrl;  // Firebase Storage download URL
    private String brand;
    private String vendorId;

    // Legacy SQLite-compatible fields (kept for CartManager / adapters)
    private String id;              // aliases productId
    private String name;            // aliases productName
    private double price;           // aliases unitPrice
    private String imageName;       // local drawable fallback name
    private boolean inStock;        // aliases isActive

    /** Required by Firestore for deserialization */
    public Product() {
        isActive = true;
    }

    /** Constructor for Firestore-sourced products */
    public Product(String productId, String productName, String category, String description,
                   double unitPrice, int stockQuantity, String unit, boolean isActive,
                   long lastUpdated, String customImageUrl, String brand) {
        this.productId = productId;
        this.productName = productName;
        this.category = category;
        this.description = description;
        this.unitPrice = unitPrice;
        this.stockQuantity = stockQuantity;
        this.unit = unit;
        this.isActive = isActive;
        this.lastUpdated = lastUpdated;
        this.customImageUrl = customImageUrl;
        this.brand = brand;
        // Sync legacy fields
        this.id = productId;
        this.name = productName;
        this.price = unitPrice;
        this.inStock = isActive && stockQuantity > 0;
    }

    public Product(String productId, String productName, String category, String description,
                   double unitPrice, int stockQuantity, String unit, boolean isActive,
                   long lastUpdated, String customImageUrl, String brand, String vendorId) {
        this(productId, productName, category, description, unitPrice, stockQuantity, unit, isActive, lastUpdated, customImageUrl, brand);
        this.vendorId = vendorId;
    }

    /** Legacy constructor - kept for SQLite backward compatibility */
    public Product(String id, String name, double price, String unit, String imageName) {
        this(id, name, null, null, price, 100, unit, true, System.currentTimeMillis(), null, "");
        this.imageName = imageName;
    }

    /** Legacy constructor with inStock flag */
    public Product(String id, String name, double price, String unit, String imageName, boolean inStock) {
        this(id, name, price, unit, imageName);
        this.inStock = inStock;
        this.isActive = inStock;
        this.stockQuantity = inStock ? 100 : 0;
    }

    // Primary Firebase Getters/Setters

    public String getProductId() { return productId; }
    public void setProductId(String productId) {
        this.productId = productId;
        this.id = productId;
    }

    public String getProductName() { return productName; }
    public void setProductName(String productName) {
        this.productName = productName;
        this.name = productName;
    }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public double getUnitPrice() { return unitPrice; }
    public void setUnitPrice(double unitPrice) {
        this.unitPrice = unitPrice;
        this.price = unitPrice;
    }

    public int getStockQuantity() { return stockQuantity; }
    public void setStockQuantity(int stockQuantity) {
        this.stockQuantity = stockQuantity;
        this.inStock = isActive && stockQuantity > 0;
    }

    public boolean getIsActive() { return isActive; }
    public boolean isActive() { return isActive; }
    public void setIsActive(boolean isActive) {
        this.isActive = isActive;
        this.inStock = isActive && stockQuantity > 0;
    }

    public long getLastUpdated() { return lastUpdated; }
    public void setLastUpdated(long lastUpdated) { this.lastUpdated = lastUpdated; }

    public String getCustomImageUrl() { return customImageUrl; }
    public void setCustomImageUrl(String customImageUrl) { this.customImageUrl = customImageUrl; }

    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }

    public String getVendorId() { return vendorId; }
    public void setVendorId(String vendorId) { this.vendorId = vendorId; }

    // Legacy SQLite-compatible Getters/Setters

    public String getId() { return id != null ? id : productId; }
    public void setId(String id) {
        this.id = id;
        this.productId = id;
    }

    public String getName() { return name != null ? name : productName; }
    public void setName(String name) {
        this.name = name;
        this.productName = name;
    }

    public double getPrice() { return price > 0 ? price : unitPrice; }
    public void setPrice(double price) {
        this.price = price;
        this.unitPrice = price;
    }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public String getImageName() { return imageName; }
    public void setImageName(String imageName) { this.imageName = imageName; }

    public boolean isInStock() { 
        if (!isActive || !inStock) return false;
        return stockQuantity > 0;
    }
    public void setInStock(boolean inStock) {
        this.inStock = inStock;
        this.isActive = inStock;
        if (!inStock) {
            this.stockQuantity = 0;
        } else if (this.stockQuantity <= 0) {
            this.stockQuantity = 50;
        }
    }

    public boolean isOrganic() {
        return (category != null && category.toLowerCase().contains("organic")) ||
               (productName != null && productName.toLowerCase().contains("organic")) ||
               (name != null && name.toLowerCase().contains("organic")) ||
               (description != null && description.toLowerCase().contains("organic"));
    }

    /**
     * Returns the best available image source.
     * Prefer Firebase Storage URL; fall back to local drawable name for offline products.
     */
    public String getImageUrl() {
        if (customImageUrl != null && !customImageUrl.isEmpty()) return customImageUrl;
        if (imageName != null && imageName.startsWith("http")) return imageName;
        return null;
    }
}
