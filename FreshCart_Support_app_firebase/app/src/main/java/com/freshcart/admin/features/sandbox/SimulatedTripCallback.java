package com.freshcart.admin.features.sandbox;

import com.freshcart.admin.data.Order;

public interface SimulatedTripCallback {
    void onTripStarted(Order mockOrder);
    void onTripProgress(int progress, double currentDistanceMiles, String anomaly);
    void onTripAnomaly(String anomaly);
    void onTripCompleted(double finalEarnings);
}
