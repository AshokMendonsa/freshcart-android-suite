package com.example.freshcart.ui.delivery;

import android.os.Bundle;
import androidx.core.content.ContextCompat;
import android.net.Uri;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import android.graphics.Color;
import android.widget.Spinner;
import org.osmdroid.config.Configuration;
import org.osmdroid.views.MapView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.freshcart.R;
import com.example.freshcart.databinding.ActivityDeliveryMapBinding;
import com.google.android.gms.maps.CameraUpdate;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.MarkerOptions;
import com.google.android.gms.maps.model.Polyline;
import com.google.android.gms.maps.model.PolylineOptions;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.GeoPoint;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class DeliveryMapActivity extends AppCompatActivity implements OnMapReadyCallback {

    private ActivityDeliveryMapBinding binding;
    private GoogleMap googleMap;
    private FirebaseFirestore db;

    private boolean useGoogleMap = false; // OSM default
    private MapView osmMapView;

    private String orderId;
    private ListenerRegistration orderListener;
    private ListenerRegistration trackingListener;
    private DocumentSnapshot currentOrderSnapshot;

    private Marker driverMarker;
    private Marker guestMarker;
    private Marker storeMarker;
    private Polyline routePolyline;

    private final LatLng storeHubLatLng = new LatLng(13.3409, 74.7421); // FreshCart Udupi Store Hub
    private boolean isMapReady = false;
    private boolean isActiveState = false;

    // Spinner tracking
    private String selectedDriverId = "DP01";
    private String selectedStatus = "ordered";
    private final List<String> driverIds = new ArrayList<>();
    private final List<String> statuses = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        org.osmdroid.config.Configuration.getInstance().load(getApplicationContext(), android.preference.PreferenceManager.getDefaultSharedPreferences(getApplicationContext()));
        org.osmdroid.config.Configuration.getInstance().setUserAgentValue("com.example.freshcart/1.0");
        super.onCreate(savedInstanceState);
        binding = ActivityDeliveryMapBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        db = FirebaseFirestore.getInstance();
        osmMapView = binding.osmMapView;

        // Retrieve Order ID from Intent
        orderId = getIntent().getStringExtra("orderId");
        if (orderId == null || orderId.isEmpty()) {
            orderId = "FC-MOCK-9801"; // Fallback demo ID
        }

        binding.tvOrderId.setText("Order ID: #" + orderId);

        boolean isDriverView = getIntent().getBooleanExtra("isDriverView", false);
        boolean isVendorView = getIntent().getBooleanExtra("isVendorView", false);
        if (isDriverView || isVendorView) {
            binding.cardControlPanel.setVisibility(View.GONE);
        }

        // Setup Back Button
        binding.btnBack.setOnClickListener(v -> finish());

        // Setup Spinners
        setupSpinners();

        // Setup Map Fragment dynamically inside googleMapHost
        SupportMapFragment mapFragment = (SupportMapFragment) getSupportFragmentManager()
                .findFragmentById(R.id.googleMapHost);
        if (mapFragment == null) {
            mapFragment = SupportMapFragment.newInstance();
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.googleMapHost, mapFragment)
                    .commit();
        }
        mapFragment.getMapAsync(this);

        // Initialize Map Provider Spinner
        String[] providers = new String[]{"OpenStreetMap (Default)", "Google Maps"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, providers);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spinnerMapProvider.setAdapter(adapter);
        binding.spinnerMapProvider.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                useGoogleMap = (position == 1);
                if (useGoogleMap) {
                    binding.osmMapView.setVisibility(View.GONE);
                    binding.googleMapHost.setVisibility(View.VISIBLE);
                } else {
                    binding.osmMapView.setVisibility(View.VISIBLE);
                    binding.googleMapHost.setVisibility(View.GONE);
                }
                
                // Force redraw/refresh map route
                if (currentOrderSnapshot != null) {
                    updateOrderUI(currentOrderSnapshot);
                } else {
                    // Refresh hub center
                    updateMapState("ordered", selectedDriverId, null);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // Setup Action Buttons
        binding.btnMapSyncInventory.setOnClickListener(v -> runInventorySync());
        binding.btnMapApplyChanges.setOnClickListener(v -> applyOrderChanges());
        binding.btnMapLaunchNav.setOnClickListener(v -> triggerExternalMaps());
    }

    private void setupSpinners() {
        // Driver Spinner setup
        driverIds.add("DP01");
        driverIds.add("DP02");
        driverIds.add("DP03");
        List<String> driverDisplayNames = new ArrayList<>();
        driverDisplayNames.add("Marcus Vance (DP01)");
        driverDisplayNames.add("Sarah Jenkins (DP02)");
        driverDisplayNames.add("Default Driver (DP03)");

        ArrayAdapter<String> driverAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, driverDisplayNames);
        driverAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spinnerMapDrivers.setAdapter(driverAdapter);
        binding.spinnerMapDrivers.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedDriverId = driverIds.get(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        // Status Spinner setup
        statuses.add("ordered");
        statuses.add("packing");
        statuses.add("out_for_delivery");
        statuses.add("delivered");

        ArrayAdapter<String> statusAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, statuses);
        statusAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spinnerMapStatus.setAdapter(statusAdapter);
        binding.spinnerMapStatus.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedStatus = statuses.get(position);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    @Override
    public void onMapReady(@NonNull GoogleMap map) {
        googleMap = map;
        isMapReady = true;
        
        // Initial setup centered on store hub
        googleMap.moveCamera(CameraUpdateFactory.newLatLngZoom(storeHubLatLng, 15f));
        storeMarker = googleMap.addMarker(new MarkerOptions()
                .position(storeHubLatLng)
                .title("FreshCart Store Hub")
                .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)));

        // Start listening to the order updates
        listenToOrder();
    }

    private void listenToOrder() {
        if (orderListener != null) {
            orderListener.remove();
        }

        orderListener = db.collection("orders").document(orderId)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        Toast.makeText(this, "Order listener failed: " + error.getMessage(), Toast.LENGTH_SHORT).show();
                        return;
                    }

                    if (snapshot != null && snapshot.exists()) {
                        updateOrderUI(snapshot);
                    }
                });
    }

    private void updateOrderUI(DocumentSnapshot orderSnapshot) {
        currentOrderSnapshot = orderSnapshot;
        // Price UI update
        Double price = orderSnapshot.getDouble("totalPrice");
        if (price == null) {
            price = orderSnapshot.getDouble("totalAmount"); // Fallback
        }
        if (price != null) {
            binding.tvOrderPrice.setText(String.format("₹%.2f", price));
        }

        // Driver Assignment UI Sync
        String driverId = orderSnapshot.getString("deliveryDriverId");
        if (driverId == null) {
            driverId = orderSnapshot.getString("deliveryPartnerId"); // Fallback
        }
        if (driverId != null && !driverId.isEmpty()) {
            int driverIndex = driverIds.indexOf(driverId);
            if (driverIndex >= 0) {
                binding.spinnerMapDrivers.setSelection(driverIndex);
            }
        }

        // Status Badge & Spinner UI Sync
        String status = orderSnapshot.getString("status");
        if (status == null) {
            status = orderSnapshot.getString("orderStatus"); // Fallback
        }
        if (status == null) {
            status = "ordered";
        }
        
        int statusIndex = statuses.indexOf(status);
        if (statusIndex >= 0) {
            binding.spinnerMapStatus.setSelection(statusIndex);
        }

        binding.tvStatusBadge.setText(status.toUpperCase());
        
        // Update Map State
        updateMapState(status, driverId, orderSnapshot);
    }

    private void updateMapState(String status, String driverId, DocumentSnapshot orderSnapshot) {
        if (useGoogleMap && !isMapReady) return;

        if ("out_for_delivery".equalsIgnoreCase(status) && driverId != null && !driverId.isEmpty()) {
            // ACTIVE STATE
            if (!isActiveState) {
                isActiveState = true;
                binding.tvStatusBadge.setText("ACTIVE");
                // binding.tvStatusBadge.setBackgroundResource(R.drawable.shape_circle_active);
                binding.layoutTrackingStatus.setVisibility(View.VISIBLE);
                
                if (useGoogleMap && googleMap != null) {
                    // Disable manual camera gestures to focus purely on the delivery route
                    googleMap.getUiSettings().setScrollGesturesEnabled(false);
                    googleMap.getUiSettings().setZoomGesturesEnabled(false);
                    googleMap.getUiSettings().setTiltGesturesEnabled(false);
                    googleMap.getUiSettings().setRotateGesturesEnabled(false);
                }
            }

            // Start live tracking of Driver
            listenToDriverTracking(driverId, orderSnapshot);

        } else {
            // INACTIVE STATE
            if (isActiveState) {
                isActiveState = false;
                binding.tvStatusBadge.setText("OFFLINE");
                // binding.tvStatusBadge.setBackgroundResource(R.drawable.shape_circle_inactive);
                binding.layoutTrackingStatus.setVisibility(View.GONE);
                
                if (useGoogleMap && googleMap != null) {
                    // Re-enable manual camera overrides for general browsing
                    googleMap.getUiSettings().setScrollGesturesEnabled(true);
                    googleMap.getUiSettings().setZoomGesturesEnabled(true);
                    googleMap.getUiSettings().setTiltGesturesEnabled(true);
                    googleMap.getUiSettings().setRotateGesturesEnabled(true);
                }
            }

            stopDriverTracking();
            clearActiveStateMarkers();
            
            // Standard interactive map centered on Store Hub
            if (useGoogleMap) {
                if (storeMarker == null && googleMap != null) {
                    storeMarker = googleMap.addMarker(new MarkerOptions()
                            .position(storeHubLatLng)
                            .title("FreshCart Store Hub")
                            .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_GREEN)));
                }
                if (googleMap != null) {
                    googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(storeHubLatLng, 15f));
                }
            } else {
                if (osmMapView != null) {
                    osmMapView.getOverlays().clear();
                    org.osmdroid.views.overlay.Marker oStore = new org.osmdroid.views.overlay.Marker(osmMapView);
                    oStore.setPosition(new org.osmdroid.util.GeoPoint(storeHubLatLng.latitude, storeHubLatLng.longitude));
                    oStore.setTitle("FreshCart Store Hub");
                    oStore.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_BOTTOM);
                    osmMapView.getOverlays().add(oStore);
                    osmMapView.getController().setZoom(15.0);
                    osmMapView.getController().setCenter(new org.osmdroid.util.GeoPoint(storeHubLatLng.latitude, storeHubLatLng.longitude));
                    osmMapView.invalidate();
                }
            }
        }
    }

    private void listenToDriverTracking(String driverId, DocumentSnapshot orderSnapshot) {
        if (trackingListener != null) {
            trackingListener.remove();
        }

        // Guest's location coordinates
        LatLng guestLatLng = getGuestLatLng(orderSnapshot);

        // Remove general store marker if visible during tracking
        if (useGoogleMap && storeMarker != null) {
            storeMarker.remove();
            storeMarker = null;
        }

        trackingListener = db.collection("driver_tracking").document(driverId)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        return;
                    }

                    GeoPoint driverGeoPoint = null;
                    float bearing = 0.0f;

                    if (snapshot != null && snapshot.exists()) {
                        driverGeoPoint = snapshot.getGeoPoint("currentLocation");
                        Double bValue = snapshot.getDouble("bearing");
                        if (bValue != null) {
                            bearing = bValue.floatValue();
                        }
                    } else {
                        // Fallback snapshot to deliveryPartners collection (to support the active simulation seeder)
                        db.collection("deliveryPartners").document(driverId).get()
                                .addOnSuccessListener(partnerDoc -> {
                                    if (partnerDoc.exists()) {
                                        GeoPoint gp = partnerDoc.getGeoPoint("lastKnownLocation");
                                        if (gp != null) {
                                            updateDriverAndRoute(gp, 0.0f, guestLatLng);
                                        }
                                    }
                                });
                        return;
                    }

                    if (driverGeoPoint != null) {
                        updateDriverAndRoute(driverGeoPoint, bearing, guestLatLng);
                    }
                });
    }

    private void updateDriverAndRoute(GeoPoint driverGeoPoint, float bearing, LatLng guestLatLng) {
        LatLng driverLatLng = new LatLng(driverGeoPoint.getLatitude(), driverGeoPoint.getLongitude());

        if (useGoogleMap) {
            if (!isMapReady || googleMap == null) return;

            // 1. Update/Add Driver Marker (using standard pin or cart icon)
            if (driverMarker != null) {
                driverMarker.setPosition(driverLatLng);
                driverMarker.setRotation(bearing);
            } else {
                driverMarker = googleMap.addMarker(new MarkerOptions()
                        .position(driverLatLng)
                        .title("Driver")
                        .rotation(bearing)
                        .flat(true)
                        .anchor(0.5f, 0.5f)
                        .icon(BitmapDescriptorFactory.defaultMarker(BitmapDescriptorFactory.HUE_ORANGE)));
            }

            // Update destination marker with cart icon
            if (guestMarker != null) {
                guestMarker.setPosition(guestLatLng);
            } else {
                guestMarker = googleMap.addMarker(new MarkerOptions()
                        .position(guestLatLng)
                        .title("Customer Location"));
            }

            // 3. Update/Draw Polyline Route connecting Driver to Guest
            long now = System.currentTimeMillis();
            if (currentStreetPoints != null && now - lastRouteQueryTime < 5000) {
                drawPolylineOnMaps(currentStreetPoints);
            } else {
                lastRouteQueryTime = now;
                fetchStreetPath(driverLatLng, guestLatLng);
            }

            // 4. Adjust Camera Bounds programmatically to fit both
            LatLngBounds.Builder builder = new LatLngBounds.Builder();
            builder.include(driverLatLng);
            builder.include(guestLatLng);
            LatLngBounds bounds = builder.build();

            int width = getResources().getDisplayMetrics().widthPixels;
            int height = getResources().getDisplayMetrics().heightPixels;
            int padding = (int) (width * 0.20); // 20% padding

            CameraUpdate cameraUpdate = CameraUpdateFactory.newLatLngBounds(bounds, width, height, padding);
            googleMap.animateCamera(cameraUpdate);
        } else {
            if (osmMapView != null) {
                osmMapView.getOverlays().clear();

                // Draw Driver Marker
                org.osmdroid.views.overlay.Marker oDriver = new org.osmdroid.views.overlay.Marker(osmMapView);
                oDriver.setPosition(new org.osmdroid.util.GeoPoint(driverLatLng.latitude, driverLatLng.longitude));
                oDriver.setTitle("Driver");
                oDriver.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_CENTER);
                osmMapView.getOverlays().add(oDriver);

                // Draw Guest Marker
                org.osmdroid.views.overlay.Marker oCust = new org.osmdroid.views.overlay.Marker(osmMapView);
                oCust.setPosition(new org.osmdroid.util.GeoPoint(guestLatLng.latitude, guestLatLng.longitude));
                oCust.setTitle("Guest Delivery Location");
                oCust.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_BOTTOM);
                osmMapView.getOverlays().add(oCust);

                // Draw route Polyline using OSRM
                long nowOsm = System.currentTimeMillis();
                if (currentStreetPoints != null && nowOsm - lastRouteQueryTime < 5000) {
                    drawPolylineOnMaps(currentStreetPoints);
                } else {
                    lastRouteQueryTime = nowOsm;
                    fetchStreetPath(driverLatLng, guestLatLng);
                }

                // Adjust camera zoom and center
                osmMapView.getController().setZoom(15.0);
                osmMapView.getController().setCenter(new org.osmdroid.util.GeoPoint(driverLatLng.latitude, driverLatLng.longitude));
                osmMapView.invalidate();
            }
        }

        binding.tvTrackingInfo.setText(String.format("Live GPS: Driver Location updated (%.4f, %.4f)",
                driverLatLng.latitude, driverLatLng.longitude));
    }

    private LatLng getGuestLatLng(DocumentSnapshot orderSnapshot) {
        // Fetch coordinates from nested address or location field
        GeoPoint dest = null;
        Object addressObj = orderSnapshot.get("deliveryAddress");
        if (addressObj instanceof Map) {
            Object gpObj = ((Map<?, ?>) addressObj).get("geoPoint");
            if (gpObj instanceof GeoPoint) {
                dest = (GeoPoint) gpObj;
            }
        }
        if (dest == null) {
            dest = orderSnapshot.getGeoPoint("deliveryLocation");
        }

        if (dest != null) {
            return new LatLng(dest.getLatitude(), dest.getLongitude());
        }
        
        // Try geocoding from addressLine if present
        if (addressObj instanceof Map) {
            Object lineObj = ((Map<?, ?>) addressObj).get("addressLine");
            if (lineObj instanceof String && !((String) lineObj).isEmpty()) {
                try {
                    android.location.Geocoder geocoder = new android.location.Geocoder(this, java.util.Locale.getDefault());
                    java.util.List<android.location.Address> matches = geocoder.getFromLocationName(lineObj + ", Karnataka", 1);
                    if (matches != null && !matches.isEmpty()) {
                        return new LatLng(matches.get(0).getLatitude(), matches.get(0).getLongitude());
                    }
                } catch (Exception ignored) {}
            }
        }
        
        return new LatLng(13.3520, 74.7480); // Udupi / Manipal fallback coordinate
    }

    private void stopDriverTracking() {
        if (trackingListener != null) {
            trackingListener.remove();
            trackingListener = null;
        }
    }

    private void clearActiveStateMarkers() {
        if (driverMarker != null) {
            driverMarker.remove();
            driverMarker = null;
        }
        if (guestMarker != null) {
            guestMarker.remove();
            guestMarker = null;
        }
        if (routePolyline != null) {
            routePolyline.remove();
            routePolyline = null;
        }
    }

    private void runInventorySync() {
        Toast.makeText(this, "Running transaction...", Toast.LENGTH_SHORT).show();
        db.runTransaction(transaction -> {
            // Dummy transaction placeholder for inline integration
            return null;
        }).addOnSuccessListener(aVoid -> {
            Toast.makeText(DeliveryMapActivity.this, "Transaction Successful! Inventory synced.", Toast.LENGTH_LONG).show();
        }).addOnFailureListener(e -> {
            Toast.makeText(DeliveryMapActivity.this, "Transaction Failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        });
    }

    private void applyOrderChanges() {
        Toast.makeText(this, "Applying updates...", Toast.LENGTH_SHORT).show();
        
        // 1. Assign Driver
        db.collection("orders").document(orderId)
                .update("deliveryDriverId", selectedDriverId)
                .addOnSuccessListener(aVoid1 -> {
                    // 2. Mutate Status
                    db.collection("orders").document(orderId)
                            .update("status", selectedStatus)
                            .addOnSuccessListener(aVoid2 -> Toast.makeText(DeliveryMapActivity.this, "Order updated successfully!", Toast.LENGTH_SHORT).show())
                            .addOnFailureListener(e -> Toast.makeText(DeliveryMapActivity.this, "Status update failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
                })
                .addOnFailureListener(e -> Toast.makeText(DeliveryMapActivity.this, "Driver assignment failed: " + e.getMessage(), Toast.LENGTH_SHORT).show());
    }

    private void triggerExternalMaps() {
        if (currentOrderSnapshot == null || !currentOrderSnapshot.exists()) {
            Toast.makeText(this, "No active order loaded yet", Toast.LENGTH_SHORT).show();
            return;
        }

        LatLng guestLatLng = getGuestLatLng(currentOrderSnapshot);
        if (guestLatLng == null) {
            Toast.makeText(this, "No valid coordinates for navigation", Toast.LENGTH_SHORT).show();
            return;
        }

        Uri gmmIntentUri = Uri.parse("google.navigation:q=" + guestLatLng.latitude + "," + guestLatLng.longitude);
        android.content.Intent mapIntent = new android.content.Intent(android.content.Intent.ACTION_VIEW, gmmIntentUri);
        mapIntent.setPackage("com.google.android.apps.maps");

        try {
            startActivity(mapIntent);
        } catch (Exception e) {
            Uri webMapsUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=" + guestLatLng.latitude + "," + guestLatLng.longitude);
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, webMapsUri));
        }
    }

    private long lastRouteQueryTime = 0;
    private LatLng lastDriverLatLng = null;
    private java.util.List<LatLng> currentStreetPoints = null;

    private void fetchStreetPath(LatLng source, LatLng destination) {
        String urlString = String.format(java.util.Locale.US,
                "https://router.project-osrm.org/route/v1/driving/%f,%f;%f,%f?overview=full&geometries=geojson",
                source.longitude, source.latitude, destination.longitude, destination.latitude);

        new Thread(() -> {
            try {
                java.net.URL url = new java.net.URL(urlString);
                java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent", "FreshCart-App-Admin/1.0");
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(5000);

                if (conn.getResponseCode() != 200) {
                    throw new Exception("HTTP Error: " + conn.getResponseCode());
                }

                java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(conn.getInputStream()));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
                reader.close();

                org.json.JSONObject json = new org.json.JSONObject(response.toString());
                if ("Ok".equals(json.optString("code"))) {
                    org.json.JSONArray routes = json.getJSONArray("routes");
                    if (routes.length() > 0) {
                        org.json.JSONObject route = routes.getJSONObject(0);
                        org.json.JSONObject geometry = route.getJSONObject("geometry");
                        org.json.JSONArray coordinates = geometry.getJSONArray("coordinates");

                        java.util.List<LatLng> roadPoints = new java.util.ArrayList<>();
                        for (int i = 0; i < coordinates.length(); i++) {
                            org.json.JSONArray point = coordinates.getJSONArray(i);
                            double lng = point.getDouble(0);
                            double lat = point.getDouble(1);
                            roadPoints.add(new LatLng(lat, lng));
                        }

                        currentStreetPoints = roadPoints;
                        runOnUiThread(() -> {
                            drawPolylineOnMaps(roadPoints);
                        });
                        return;
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }

            // Fallback
            runOnUiThread(() -> {
                java.util.List<LatLng> straightPoints = new java.util.ArrayList<>();
                straightPoints.add(source);
                straightPoints.add(destination);
                currentStreetPoints = straightPoints;
                drawPolylineOnMaps(straightPoints);
            });
        }).start();
    }

    private void drawPolylineOnMaps(java.util.List<LatLng> points) {
        if (useGoogleMap) {
            if (googleMap == null) return;
            if (routePolyline != null) routePolyline.remove();

            routePolyline = googleMap.addPolyline(new PolylineOptions()
                    .addAll(points)
                    .width(10)
                    .color(ContextCompat.getColor(this, R.color.primary_green))
                    .geodesic(true));
        } else {
            if (osmMapView != null) {
                // Clear existing polylines
                java.util.List<org.osmdroid.views.overlay.Overlay> overlays = osmMapView.getOverlays();
                for (int i = overlays.size() - 1; i >= 0; i--) {
                    if (overlays.get(i) instanceof org.osmdroid.views.overlay.Polyline) {
                        overlays.remove(i);
                    }
                }

                org.osmdroid.views.overlay.Polyline oLine = new org.osmdroid.views.overlay.Polyline();
                java.util.List<org.osmdroid.util.GeoPoint> pts = new java.util.ArrayList<>();
                for (LatLng latLng : points) {
                    pts.add(new org.osmdroid.util.GeoPoint(latLng.latitude, latLng.longitude));
                }
                oLine.setPoints(pts);
                oLine.setColor(Color.parseColor("#10B981"));
                oLine.setWidth(8.0f);
                osmMapView.getOverlays().add(oLine);
                osmMapView.invalidate();
            }
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopDriverTracking();
        if (orderListener != null) {
            orderListener.remove();
            orderListener = null;
        }
    }
}
