package com.freshcart.admin.data;

import com.google.firebase.firestore.GeoPoint;

/**
 * Model class representing a Delivery Partner in FreshCart.
 * Maps directly to Firestore documents under the "deliveryPartners" collection.
 */
public class DeliveryPartner {
    private String partnerId;
    private String name;
    private String phone;
    private String vehicleNumber;
    private String currentStatus; // "Available", "On Delivery", "Offline"
    private String currentOrderId;
    private GeoPoint lastKnownLocation;

    // Required by Firestore for deserialization
    public DeliveryPartner() {}

    public DeliveryPartner(String partnerId, String name, String phone, String vehicleNumber, String currentStatus, String currentOrderId, GeoPoint lastKnownLocation) {
        this.partnerId = partnerId;
        this.name = name;
        this.phone = phone;
        this.vehicleNumber = vehicleNumber;
        this.currentStatus = currentStatus;
        this.currentOrderId = currentOrderId;
        this.lastKnownLocation = lastKnownLocation;
    }

    public String getPartnerId() {
        return partnerId;
    }

    public void setPartnerId(String partnerId) {
        this.partnerId = partnerId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getVehicleNumber() {
        return vehicleNumber;
    }

    public void setVehicleNumber(String vehicleNumber) {
        this.vehicleNumber = vehicleNumber;
    }

    public String getCurrentStatus() {
        return currentStatus;
    }

    public void setCurrentStatus(String currentStatus) {
        this.currentStatus = currentStatus;
    }

    public String getCurrentOrderId() {
        return currentOrderId;
    }

    public void setCurrentOrderId(String currentOrderId) {
        this.currentOrderId = currentOrderId;
    }

    public GeoPoint getLastKnownLocation() {
        return lastKnownLocation;
    }

    public void setLastKnownLocation(GeoPoint lastKnownLocation) {
        this.lastKnownLocation = lastKnownLocation;
    }
}
