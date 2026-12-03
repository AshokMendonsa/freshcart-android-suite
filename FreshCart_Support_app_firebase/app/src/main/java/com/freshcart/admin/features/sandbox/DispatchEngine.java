package com.freshcart.admin.features.sandbox;

public interface DispatchEngine {
    void startSimulatedTrip(String driverId, SimulatedTripCallback callback);
    void injectAnomaly(String anomalyType);
    void stopSimulatedTrip();
    boolean isSandboxModeActive();
    void setSandboxModeActive(boolean active);
}
