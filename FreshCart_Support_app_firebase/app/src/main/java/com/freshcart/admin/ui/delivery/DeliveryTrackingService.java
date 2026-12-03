package com.freshcart.admin.ui.delivery;

import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Location;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ProcessLifecycleOwner;
import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.freshcart.admin.utils.StatusSyncWorker;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.firebase.firestore.GeoPoint;

import java.util.concurrent.TimeUnit;

public class DeliveryTrackingService implements DefaultLifecycleObserver {

    private static final String TAG = "DeliveryTrackingService";
    private final Context context;
    private final FusedLocationProviderClient locationClient;
    private LocationCallback locationCallback;
    
    private boolean isTrackingActive = false;
    private boolean isAppInForeground = true;

    private final MutableLiveData<Float> distanceRemaining = new MutableLiveData<>(-1f);
    private final MutableLiveData<Integer> etaMinutes = new MutableLiveData<>(-1);
    private final MutableLiveData<Integer> progressPercent = new MutableLiveData<>(0);
    private final MutableLiveData<Boolean> arrivedAtDestination = new MutableLiveData<>(false);

    private GeoPoint destinationPoint;
    private double initialDistance = -1;

    public DeliveryTrackingService(Context context) {
        this.context = context.getApplicationContext();
        this.locationClient = LocationServices.getFusedLocationProviderClient(context);
        
        // Listen to app foreground/background transitions using process lifecycle
        new android.os.Handler(Looper.getMainLooper()).post(() -> {
            ProcessLifecycleOwner.get().getLifecycle().addObserver(this);
        });
    }

    public LiveData<Float> getDistanceRemaining() {
        return distanceRemaining;
    }

    public LiveData<Integer> getEtaMinutes() {
        return etaMinutes;
    }

    public LiveData<Integer> getProgressPercent() {
        return progressPercent;
    }

    public LiveData<Boolean> getArrivedAtDestination() {
        return arrivedAtDestination;
    }

    /**
     * Initializes geolocation updates towards the target coordinate.
     */
    @SuppressLint("MissingPermission")
    public void startTracking(GeoPoint destination, Location startLocation) {
        this.destinationPoint = destination;
        this.arrivedAtDestination.setValue(false);
        this.initialDistance = -1;
        this.isTrackingActive = true;

        if (destination == null) return;

        // Calculate initial distance using starting location if supplied
        if (startLocation != null) {
            initialDistance = calculateDistance(startLocation.getLatitude(), startLocation.getLongitude(),
                    destination.getLatitude(), destination.getLongitude());
            distanceRemaining.setValue((float) initialDistance);
        }

        applyLocationUpdates();
        startBackgroundSyncWorker();
    }

    public void stopTracking() {
        this.isTrackingActive = false;
        stopLocationUpdatesOnly();
        cancelBackgroundSyncWorker();
    }

    private void stopLocationUpdatesOnly() {
        if (locationCallback != null) {
            locationClient.removeLocationUpdates(locationCallback);
            locationCallback = null;
        }
    }

    @SuppressLint("MissingPermission")
    private void applyLocationUpdates() {
        if (!isTrackingActive) return;

        stopLocationUpdatesOnly();

        long interval = isAppInForeground ? 5000 : 30000;
        int priority = isAppInForeground ? Priority.PRIORITY_HIGH_ACCURACY : Priority.PRIORITY_BALANCED_POWER_ACCURACY;

        Log.d(TAG, "Configuring location updates: interval=" + interval + "ms, priority=" + priority + ", minDistance=10m");

        LocationRequest request = new LocationRequest.Builder(interval)
                .setPriority(priority)
                .setMinUpdateDistanceMeters(10f)
                .build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                super.onLocationResult(locationResult);
                Location current = locationResult.getLastLocation();
                if (current != null) {
                    processNewLocation(current);
                }
            }
        };

        try {
            locationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper());
        } catch (Exception e) {
            Log.e(TAG, "Failed to register location updates: " + e.getMessage(), e);
        }
    }

    private void processNewLocation(Location location) {
        if (destinationPoint == null) return;

        double distance = calculateDistance(
                location.getLatitude(), location.getLongitude(),
                destinationPoint.getLatitude(), destinationPoint.getLongitude()
        );

        if (initialDistance <= 0) {
            initialDistance = distance;
        }

        distanceRemaining.setValue((float) distance);

        // Update progress bar percentage (0 to 100)
        double covered = initialDistance - distance;
        int progress = (int) Math.max(0, Math.min(100, (covered / initialDistance) * 100));
        progressPercent.setValue(progress);

        // Estimate ETA assuming driving speed is around 30 km/h (8.33 m/s)
        double speedMs = 8.33; 
        int eta = (int) Math.max(1, (distance / speedMs) / 60);
        etaMinutes.setValue(eta);

        // Arrived trigger threshold (e.g. 50 meters)
        if (distance <= 50.0) {
            arrivedAtDestination.setValue(true);
        }
    }

    private void startBackgroundSyncWorker() {
        Log.d(TAG, "Enqueuing periodic status sync worker via WorkManager");
        PeriodicWorkRequest syncRequest = new PeriodicWorkRequest.Builder(
                StatusSyncWorker.class,
                15, TimeUnit.MINUTES
        )
                .setInputData(new Data.Builder()
                        .putString(StatusSyncWorker.KEY_DRIVER_ID, "DP01")
                        .putString(StatusSyncWorker.KEY_STATUS, "available")
                        .build())
                .build();

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "DriverStatusSync",
                ExistingPeriodicWorkPolicy.KEEP,
                syncRequest
        );
    }

    private void cancelBackgroundSyncWorker() {
        Log.d(TAG, "Cancelling unique status sync background work");
        WorkManager.getInstance(context).cancelUniqueWork("DriverStatusSync");
    }

    @Override
    public void onStart(@NonNull LifecycleOwner owner) {
        isAppInForeground = true;
        Log.d(TAG, "Process Lifecycle: App in foreground. Upgrading location request.");
        if (isTrackingActive) {
            applyLocationUpdates();
        }
    }

    @Override
    public void onStop(@NonNull LifecycleOwner owner) {
        isAppInForeground = false;
        Log.d(TAG, "Process Lifecycle: App in background. Downgrading location request.");
        if (isTrackingActive) {
            applyLocationUpdates();
        }
    }

    /**
     * Helper distance calculator using standard Android distanceTo formula.
     */
    private double calculateDistance(double lat1, double lon1, double lat2, double lon2) {
        float[] results = new float[1];
        Location.distanceBetween(lat1, lon1, lat2, lon2, results);
        return results[0];
    }
}
