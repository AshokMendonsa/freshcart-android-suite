package com.freshcart.admin.features.proximity;

import android.os.Handler;
import android.os.Looper;

public class ProximityService {

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable trackingRunnable;
    private MatcherCallback activeCallback;
    private boolean isTracking = false;

    // Simulated states
    private int vendorPrepMinutes = 15; // Order will be ready in 15 mins
    private int driverTravelMinutes = 4;  // Driver is 4 mins away

    public void startTracking(MatcherCallback callback) {
        this.activeCallback = callback;
        this.isTracking = true;
        this.vendorPrepMinutes = 15;
        this.driverTravelMinutes = 4;
        
        runEvaluationLoop();
    }

    public void stopTracking() {
        this.isTracking = false;
        if (trackingRunnable != null) {
            handler.removeCallbacks(trackingRunnable);
            trackingRunnable = null;
        }
        if (activeCallback != null) {
            activeCallback.onReset();
        }
        activeCallback = null;
    }

    private void runEvaluationLoop() {
        if (trackingRunnable != null) {
            handler.removeCallbacks(trackingRunnable);
        }

        trackingRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isTracking || activeCallback == null) return;

                // Evaluate conditions
                int deltaMinutes = vendorPrepMinutes - driverTravelMinutes;

                if (deltaMinutes >= 8) {
                    // Driver is arriving too early
                    String suggestion = "Arriving early! Vendor needs " + vendorPrepMinutes + " mins, you are " + driverTravelMinutes + " mins away.\n"
                            + "💡 Suggestion: Take a 5-min micro-break at Starbucks (50m away) or request a localized batch order.";
                    activeCallback.onMatchSuggested(suggestion, true, "MOCK-BATCH-8902");
                } else if (deltaMinutes > 0) {
                    // Normal approach
                    String suggestion = "On track. Vendor prep: " + vendorPrepMinutes + " mins. Live arrival: " + driverTravelMinutes + " mins.";
                    activeCallback.onMatchSuggested(suggestion, false, null);
                } else {
                    // Match ready
                    String suggestion = "Order is ready for pickup! Proceed to loading dock immediately.";
                    activeCallback.onMatchSuggested(suggestion, false, null);
                }

                // Simulate progress over time
                if (vendorPrepMinutes > 1) {
                    vendorPrepMinutes -= 2;
                }
                if (driverTravelMinutes > 1) {
                    driverTravelMinutes -= 1;
                }

                // Run next tick in 6 seconds
                handler.postDelayed(this, 6000);
            }
        };

        handler.post(trackingRunnable);
    }

    // Admin helper to inject different distances
    public void setSimulatedTimes(int vendorPrep, int driverTravel) {
        this.vendorPrepMinutes = vendorPrep;
        this.driverTravelMinutes = driverTravel;
        if (isTracking && activeCallback != null) {
            runEvaluationLoop(); // trigger immediately
        }
    }
}
