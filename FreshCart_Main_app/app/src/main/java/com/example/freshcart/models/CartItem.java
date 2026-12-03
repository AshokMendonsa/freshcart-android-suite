package com.example.freshcart.models;

import java.io.Serializable;

/**
 * Model class wrapping a Product inside the Cart, including its quantity
 * and whether it has been saved for later.
 */
public class CartItem implements Serializable {
    private Product product;
    private int quantity;
    private boolean isSaved; // True if item is in 'Save for Later', False if in active cart

    public CartItem(Product product, int quantity, boolean isSaved) {
        this.product = product;
        this.quantity = quantity;
        this.isSaved = isSaved;
    }

    public Product getProduct() {
        return product;
    }

    public void setProduct(Product product) {
        this.product = product;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public boolean isSaved() {
        return isSaved;
    }

    public void setSaved(boolean saved) {
        isSaved = saved;
    }
}
