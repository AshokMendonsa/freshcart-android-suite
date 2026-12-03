package com.example.freshcart.models;

import com.google.firebase.firestore.GeoPoint;
import java.io.Serializable;

/**
 * Clean Java Data Model for Delivery Address in FreshCart.
 * Fully compatible with the Support App's DeliveryAddress schema and GPS GeoPoint routing.
 */
public class DeliveryAddress implements Serializable {
    private String addressId;
    private String title; // "Home", "Work", "Other"
    private String addressLine;
    private String city;
    private String state;
    private String zipCode;
    private GeoPoint geoPoint;
    private boolean isDefault;

    /** Required by Firestore for automatic deserialization */
    public DeliveryAddress() {}

    public DeliveryAddress(String addressId, String title, String addressLine, String city, String state, String zipCode, GeoPoint geoPoint, boolean isDefault) {
        this.addressId = addressId;
        this.title = title;
        this.addressLine = addressLine;
        this.city = city;
        this.state = state;
        this.zipCode = zipCode;
        this.geoPoint = geoPoint;
        this.isDefault = isDefault;
    }

    public DeliveryAddress(GeoPoint geoPoint, String addressLine) {
        this(null, "Home", addressLine, "", "", "", geoPoint, false);
    }

    public DeliveryAddress(String addressLine, String city, String zipCode, String phone) {
        this(null, "Home", addressLine, city, "Karnataka", zipCode, new GeoPoint(13.3409, 74.7421), false);
    }

    public String getAddressId() { return addressId; }
    public void setAddressId(String addressId) { this.addressId = addressId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getAddressLine() { return addressLine; }
    public void setAddressLine(String addressLine) { this.addressLine = addressLine; }

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }

    public String getState() { return state; }
    public void setState(String state) { this.state = state; }

    public String getZipCode() { return zipCode; }
    public void setZipCode(String zipCode) { this.zipCode = zipCode; }

    public String getPostalCode() { return zipCode; }
    public void setPostalCode(String postalCode) { this.zipCode = postalCode; }

    public GeoPoint getGeoPoint() { return geoPoint; }
    public void setGeoPoint(GeoPoint geoPoint) { this.geoPoint = geoPoint; }

    public boolean isDefault() { return isDefault; }
    public void setDefault(boolean aDefault) { isDefault = aDefault; }

    public String getFullFormattedAddress() {
        StringBuilder sb = new StringBuilder();
        if (addressLine != null && !addressLine.isEmpty()) sb.append(addressLine);
        if (city != null && !city.isEmpty()) sb.append(", ").append(city);
        if (zipCode != null && !zipCode.isEmpty()) sb.append(" - ").append(zipCode);
        return sb.toString();
    }
}
