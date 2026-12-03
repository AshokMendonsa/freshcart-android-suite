package com.freshcart.admin.models;

import com.google.firebase.firestore.PropertyName;
import java.io.Serializable;

public class Coupon implements Serializable {
    private String id;
    private String code;
    private String description;
    private String discountType; // "PERCENTAGE" or "FLAT"
    private double discountValue; // e.g. 20.0 for 20% or 50.0 for ₹50
    private double minOrderValue; // e.g. 200.0 (0.0 = no min)
    private double maxDiscountAmount; // e.g. 100.0 (0.0 = unlimited)
    private boolean active = true;
    private long createdAt = 0L;

    public Coupon() {
        this.active = true;
        this.discountType = "PERCENTAGE";
        this.discountValue = 10.0;
        this.minOrderValue = 0.0;
        this.maxDiscountAmount = 0.0;
        this.createdAt = System.currentTimeMillis();
    }

    public Coupon(String id, String code, String description, String discountType, double discountValue, double minOrderValue, double maxDiscountAmount, boolean active) {
        this.id = id;
        this.code = code != null ? code.trim().toUpperCase() : "";
        this.description = description;
        this.discountType = discountType != null ? discountType : "PERCENTAGE";
        this.discountValue = discountValue;
        this.minOrderValue = minOrderValue;
        this.maxDiscountAmount = maxDiscountAmount;
        this.active = active;
        this.createdAt = System.currentTimeMillis();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code != null ? code.trim().toUpperCase() : "";
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getDiscountType() {
        return discountType != null ? discountType : "PERCENTAGE";
    }

    public void setDiscountType(String discountType) {
        this.discountType = discountType;
    }

    public double getDiscountValue() {
        return discountValue;
    }

    public void setDiscountValue(double discountValue) {
        this.discountValue = discountValue;
    }

    public double getMinOrderValue() {
        return minOrderValue;
    }

    public void setMinOrderValue(double minOrderValue) {
        this.minOrderValue = minOrderValue;
    }

    public double getMaxDiscountAmount() {
        return maxDiscountAmount;
    }

    public void setMaxDiscountAmount(double maxDiscountAmount) {
        this.maxDiscountAmount = maxDiscountAmount;
    }

    @PropertyName("active")
    public boolean isActive() {
        return active;
    }

    @PropertyName("active")
    public void setActive(boolean active) {
        this.active = active;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    /** Helper to format badge title e.g. "20% OFF" or "₹50 FLAT OFF" */
    public String getFormattedDiscount() {
        if ("FLAT".equalsIgnoreCase(discountType)) {
            return "₹" + (int) discountValue + " FLAT OFF";
        } else {
            return (int) discountValue + "% OFF";
        }
    }
}
