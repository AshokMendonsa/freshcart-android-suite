package com.freshcart.admin.data;

/**
 * Model class representing an Inventory item in FreshCart.
 * Maps directly to Firestore documents under the "inventory" collection.
 */
public class Inventory {
    private String productId;
    private String productName;
    private String category;
    private String description;
    private double unitPrice;
    private int stockQuantity;
    private String vendorId;
    private boolean isActive = true;
    private long lastUpdated;
    private String customImageUrl;
    private String unit;
    private String brand;

    // Required by Firestore for deserialization
    public Inventory() {}

    public Inventory(String productId, String productName, String category, String description, double unitPrice, int stockQuantity, String vendorId, boolean isActive, long lastUpdated, String customImageUrl, String unit, String brand) {
        this.productId = productId;
        this.productName = productName;
        this.category = category;
        this.description = description;
        this.unitPrice = unitPrice;
        this.stockQuantity = stockQuantity;
        this.vendorId = vendorId;
        this.isActive = isActive;
        this.lastUpdated = lastUpdated;
        this.customImageUrl = customImageUrl;
        this.unit = unit;
        this.brand = brand;
    }

    public Inventory(String productId, String productName, String category, String description, double unitPrice, int stockQuantity, String vendorId, boolean isActive, long lastUpdated, String customImageUrl) {
        this(productId, productName, category, description, unitPrice, stockQuantity, vendorId, isActive, lastUpdated, customImageUrl, "/ kg", "");
    }

    public Inventory(String productId, String productName, String category, String description, double unitPrice, int stockQuantity, String vendorId, boolean isActive, long lastUpdated) {
        this(productId, productName, category, description, unitPrice, stockQuantity, vendorId, isActive, lastUpdated, "", "/ kg", "");
    }

    // Deprecated / Backwards compatible constructor
    public Inventory(String productId, String productName, String category, double unitPrice, int stockQuantity, long lastUpdated) {
        this(productId, productName, category, "", unitPrice, stockQuantity, "", true, lastUpdated, "");
    }

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public double getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(double unitPrice) {
        this.unitPrice = unitPrice;
    }

    public int getStockQuantity() {
        return stockQuantity;
    }

    public void setStockQuantity(int stockQuantity) {
        this.stockQuantity = stockQuantity;
    }

    public String getVendorId() {
        return vendorId;
    }

    public void setVendorId(String vendorId) {
        this.vendorId = vendorId;
    }

    public boolean isActive() {
        return isActive;
    }

    public boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(boolean active) {
        isActive = active;
    }

    public void setActive(boolean active) {
        isActive = active;
    }

    public long getLastUpdated() {
        return lastUpdated;
    }

    public void setLastUpdated(long lastUpdated) {
        this.lastUpdated = lastUpdated;
    }

    public String getCustomImageUrl() {
        return customImageUrl;
    }

    public void setCustomImageUrl(String customImageUrl) {
        this.customImageUrl = customImageUrl;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }
}
