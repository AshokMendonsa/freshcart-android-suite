package com.freshcart.admin.data;

import com.google.firebase.firestore.GeoPoint;

/**
 * Helper class representing a Delivery Address in FreshCart.
 * Contains a GeoPoint for GPS routing.
 */
public class DeliveryAddress {
    private GeoPoint geoPoint;
    private String addressLine;

    // Required by Firestore for deserialization
    public DeliveryAddress() {}

    public DeliveryAddress(GeoPoint geoPoint) {
        this.geoPoint = geoPoint;
    }

    public DeliveryAddress(GeoPoint geoPoint, String addressLine) {
        this.geoPoint = geoPoint;
        this.addressLine = addressLine;
    }

    public GeoPoint getGeoPoint() {
        return geoPoint;
    }

    public void setGeoPoint(GeoPoint geoPoint) {
        this.geoPoint = geoPoint;
    }

    public String getAddressLine() {
        return addressLine;
    }

    public void setAddressLine(String addressLine) {
        this.addressLine = addressLine;
    }

    private String city;
    private String state;
    private String zipCode;

    public String getCity() { return city; }
    public void setCity(String city) { this.city = city; }
    public String getState() { return state; }
    public void setState(String state) { this.state = state; }
    public String getZipCode() { return zipCode; }
    public void setZipCode(String zipCode) { this.zipCode = zipCode; }

    public String getFullFormattedAddress() {
        StringBuilder sb = new StringBuilder();
        if (addressLine != null && !addressLine.isEmpty()) sb.append(addressLine);
        if (city != null && !city.isEmpty()) sb.append(", ").append(city);
        if (zipCode != null && !zipCode.isEmpty()) sb.append(" - ").append(zipCode);
        return sb.length() > 0 ? sb.toString() : "Address not provided";
    }
}
