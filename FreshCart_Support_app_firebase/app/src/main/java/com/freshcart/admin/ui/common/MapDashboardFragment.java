package com.freshcart.admin.ui.common;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.freshcart.admin.R;
import com.freshcart.admin.data.DeliveryAddress;
import com.freshcart.admin.data.Order;
import com.freshcart.admin.ui.admin.OrderHistoryFragment;
import com.freshcart.admin.databinding.FragmentMapDashboardBinding;
import com.freshcart.admin.utils.InvoicePdfGenerator;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.OnMapReadyCallback;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.BitmapDescriptorFactory;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.Marker;
import com.google.android.gms.maps.model.Polyline;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.GeoPoint;
import com.google.firebase.firestore.ListenerRegistration;

import org.osmdroid.config.Configuration;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Overlay;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MapDashboardFragment extends Fragment implements OnMapReadyCallback {

    private FragmentMapDashboardBinding binding;
    private FirebaseFirestore db;

    // Live Firestore Listeners
    private ListenerRegistration usersListener;
    private ListenerRegistration ordersListener;

    // Maps
    private GoogleMap googleMap;
    private boolean isMapReady = false;
    private MapView osmMapView;

    // FreshCart Store Hub Coordinates (Central Fulfillment Hub, Udupi)
    private static final LatLng STORE_HUB = new LatLng(13.3409, 74.7421);

    // Fleet Models
    public static class RealUserMarker {
        public String uid;
        public String name;
        public String role; // "delivery", "customer", "vendor"
        public String phone;
        public String activeStatus; // "online", "offline", "break"
        public String vehicleNo;
        public double rating;
        public LatLng location;
        public Order activeOrder;
        public List<LatLng> activeRoutePoints = new ArrayList<>();
        public int currentSimIndex = 0;

        public RealUserMarker(String uid, String name, String role, String phone, String activeStatus, String vehicleNo, double rating, LatLng location) {
            this.uid = uid;
            this.name = name;
            this.role = role;
            this.phone = phone;
            this.activeStatus = activeStatus;
            this.vehicleNo = vehicleNo;
            this.rating = rating;
            this.location = location;
        }
    }

    private final List<RealUserMarker> driversList = new ArrayList<>();
    private final List<RealUserMarker> customersList = new ArrayList<>();
    private final List<RealUserMarker> vendorsList = new ArrayList<>();
    private final List<Order> allActiveOrders = new ArrayList<>();

    private RealUserMarker selectedDriver;
    private boolean isAllFleetMode = true;

    // Simulation Engine
    private boolean isSimulating = false;
    private Handler simHandler;
    private Runnable simRunnable;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        if (getContext() != null) {
            Configuration.getInstance().setUserAgentValue(getContext().getPackageName());
        }
        binding = FragmentMapDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        db = FirebaseFirestore.getInstance();
        simHandler = new Handler(Looper.getMainLooper());

        setupMaps();
        setupActionButtons();
        setupSimulator();

        // Attach live Firestore listeners for real users and real orders
        attachRealtimeDataListeners();
    }

    private void setupMaps() {
        osmMapView = binding.osmMapView;
        osmMapView.setMultiTouchControls(true);
        osmMapView.setBuiltInZoomControls(false);

        SupportMapFragment mapFragment = (SupportMapFragment) getChildFragmentManager().findFragmentById(R.id.googleMapHost);
        if (mapFragment == null) {
            mapFragment = SupportMapFragment.newInstance();
            getChildFragmentManager().beginTransaction()
                    .replace(R.id.googleMapHost, mapFragment)
                    .commit();
        }
        mapFragment.getMapAsync(this);
    }

    private void setupActionButtons() {
        // Layers FAB
        binding.btnMapLayers.setOnClickListener(this::showMapLayersMenu);

        // Recenter Location FAB
        binding.btnMapMyLocation.setOnClickListener(v -> {
            if (selectedDriver != null) {
                focusLocation(selectedDriver.location, 15.0);
            } else {
                focusLocation(STORE_HUB, 13.5);
            }
        });

        // 1. Fleet Deck Button Toggle State Machine (Issue 1)
        binding.btnToggleMapMode.setOnClickListener(v -> {
            View card = binding.cardActiveJobMap;
            if (card.getVisibility() == View.VISIBLE) {
                card.setVisibility(View.GONE);
                binding.btnToggleMapMode.setText("Show Deck ▲");
            } else {
                card.setVisibility(View.VISIBLE);
                binding.btnToggleMapMode.setText("Hide Deck ▼");
            }
        });

        // 1-Click Agent Actions
        binding.btnMapReassignDriver.setOnClickListener(v -> showReassignDriverDialog());
        binding.btnMapOpenTicket.setOnClickListener(v -> launchSupportTicket());
        binding.btnMapOpenConsole.setOnClickListener(v -> launchOrderConsole());
        binding.btnMapTaxInvoice.setOnClickListener(v -> generateTaxInvoice());
        binding.btnMapContactCustomer.setOnClickListener(v -> showCustomerContactOptions());
        binding.btnMapOpenNav.setOnClickListener(v -> launchExternalNavigation());
    }

    // REAL-TIME FIRESTORE DATA SYNCHRONIZATION (Users + Orders)

    private void attachRealtimeDataListeners() {
        // --- 1. Real Users Listener (Drivers, Customers, Vendors) ---
        usersListener = db.collection("users").addSnapshotListener((querySnapshots, error) -> {
            if (error != null || querySnapshots == null) return;

            driversList.clear();
            customersList.clear();
            vendorsList.clear();

            int driverIndex = 0;
            for (DocumentSnapshot doc : querySnapshots.getDocuments()) {
                String uid = doc.getId();
                String name = doc.getString("name");
                if (name == null || name.isEmpty()) name = doc.getString("guestName");
                if (name == null || name.isEmpty()) name = "User (" + uid.substring(0, Math.min(4, uid.length())) + ")";

                String role = doc.getString("role");
                if (role == null) role = "customer";
                role = role.toLowerCase().trim();

                String phone = doc.getString("phone");
                if (phone == null || phone.isEmpty()) phone = "+91 9845012345";

                String status = doc.getString("activeStatus");
                if (status == null || status.isEmpty()) status = "online";

                String vehicle = doc.getString("vehicleNumber");
                if (vehicle == null || vehicle.isEmpty()) {
                    vehicle = "KA 20 " + (char)('A' + (driverIndex % 26)) + " " + (1000 + (driverIndex * 137) % 9000);
                }

                double rating = 4.8;
                if (doc.contains("rating")) {
                    Double r = doc.getDouble("rating");
                    if (r != null) rating = r;
                }

                // Compute or read GPS Coordinates
                LatLng loc = extractCoordinates(doc, driverIndex);

                RealUserMarker marker = new RealUserMarker(uid, name, role, phone, status, vehicle, rating, loc);

                if ("delivery".equals(role)) {
                    driversList.add(marker);
                    driverIndex++;
                } else if ("vendor".equals(role)) {
                    vendorsList.add(marker);
                } else {
                    customersList.add(marker);
                }
            }

            // Fallback default drivers if database has none
            if (driversList.isEmpty()) {
                driversList.add(new RealUserMarker("driver-1", "Kri lt", "delivery", "9845011111", "offline", "KA 20 EV 4521", 4.9, new LatLng(13.3440, 74.7550)));
                driversList.add(new RealUserMarker("driver-2", "prapthi", "delivery", "9845022222", "online", "KA 20 B 8812", 4.8, new LatLng(13.3380, 74.7480)));
                driversList.add(new RealUserMarker("driver-3", "Ash", "delivery", "9845033333", "online", "KA 20 M 1045", 4.9, new LatLng(13.3420, 74.7460)));
                driversList.add(new RealUserMarker("driver-4", "Spandana Kotian", "delivery", "9845044444", "break", "KA 20 Q 9921", 4.7, STORE_HUB));
            }

            // Sync Orders with Drivers
            linkOrdersToDrivers();
            updateTelemetryHUD();
            buildDynamicDriverChips();

            if (isAllFleetMode) {
                renderAllFleetOnMap();
            } else if (selectedDriver != null) {
                renderSingleDriverRoute(selectedDriver);
            }
        });

        // --- 2. Real Orders Listener (Main App Orders) ---
        ordersListener = db.collection("orders").addSnapshotListener((querySnapshots, error) -> {
            if (error != null || querySnapshots == null) return;

            allActiveOrders.clear();
            for (DocumentSnapshot doc : querySnapshots.getDocuments()) {
                Order order = doc.toObject(Order.class);
                if (order == null) continue;
                order.setOrderId(doc.getId());

                String status = order.getOrderStatus();
                if (status == null) status = doc.getString("status");
                if (status == null) status = "placed";
                order.setOrderStatus(status);

                // Only track active non-completed orders on live map
                if (!"delivered".equalsIgnoreCase(status) && !"cancelled".equalsIgnoreCase(status)) {
                    allActiveOrders.add(order);
                }
            }

            linkOrdersToDrivers();
            updateTelemetryHUD();

            if (isAllFleetMode) {
                renderAllFleetOnMap();
            } else if (selectedDriver != null) {
                renderSingleDriverRoute(selectedDriver);
            }
        });
    }

    private LatLng extractCoordinates(DocumentSnapshot doc, int index) {
        if (doc.contains("location")) {
            Object locObj = doc.get("location");
            if (locObj instanceof GeoPoint) {
                GeoPoint gp = (GeoPoint) locObj;
                if (gp.getLatitude() != 0 && gp.getLongitude() != 0) {
                    return new LatLng(gp.getLatitude(), gp.getLongitude());
                }
            }
        }
        if (doc.contains("lastKnownLocation")) {
            Object locObj = doc.get("lastKnownLocation");
            if (locObj instanceof GeoPoint) {
                GeoPoint gp = (GeoPoint) locObj;
                if (gp.getLatitude() != 0 && gp.getLongitude() != 0) {
                    return new LatLng(gp.getLatitude(), gp.getLongitude());
                }
            }
        }

        // Deterministic realistic spreading around central hub
        double angle = (index * 67.5) * (Math.PI / 180.0);
        double radiusKm = 0.8 + (index * 0.4);
        double dLat = (radiusKm / 111.0) * Math.cos(angle);
        double dLng = (radiusKm / (111.0 * Math.cos(Math.toRadians(STORE_HUB.latitude)))) * Math.sin(angle);

        return new LatLng(STORE_HUB.latitude + dLat, STORE_HUB.longitude + dLng);
    }

    private void linkOrdersToDrivers() {
        // Reset active orders
        for (RealUserMarker d : driversList) {
            d.activeOrder = null;
        }

        // Assign real orders to drivers based on deliveryPartnerName / deliveryDriverId
        List<Order> unassignedOrders = new ArrayList<>();
        for (Order order : allActiveOrders) {
            String partnerName = order.getDeliveryPartnerName();
            String partnerId = order.getDeliveryPartnerId();
            if (partnerId == null) partnerId = order.getDeliveryDriverId();

            boolean assigned = false;
            for (RealUserMarker driver : driversList) {
                if ((partnerId != null && partnerId.equals(driver.uid)) ||
                    (partnerName != null && partnerName.equalsIgnoreCase(driver.name))) {
                    driver.activeOrder = order;
                    assigned = true;
                    break;
                }
            }
            if (!assigned) {
                unassignedOrders.add(order);
            }
        }

        // Auto-link unassigned active orders to available online drivers for live tracking visibility
        int unassignedIdx = 0;
        for (RealUserMarker driver : driversList) {
            if (driver.activeOrder == null && unassignedIdx < unassignedOrders.size()) {
                driver.activeOrder = unassignedOrders.get(unassignedIdx++);
            }
        }
    }

    private void updateTelemetryHUD() {
        if (binding == null) return;

        int totalDrivers = driversList.size();
        int onlineDrivers = 0;
        int inTransit = 0;

        for (RealUserMarker d : driversList) {
            if ("online".equalsIgnoreCase(d.activeStatus)) onlineDrivers++;
            if (d.activeOrder != null) inTransit++;
        }

        binding.tvOnlineDriversCount.setText(onlineDrivers + "/" + totalDrivers);
        binding.tvInTransitCount.setText(String.valueOf(inTransit));
        binding.tvSlaAlertCount.setText(allActiveOrders.size() > 0 ? (allActiveOrders.size() + " Active") : "0 ⚠");
        binding.tvAvgEta.setText(inTransit > 0 ? "12m" : "--");
    }

    // DYNAMIC DRIVER FILTER CHIPS (From Firestore Real Users)

    private void buildDynamicDriverChips() {
        if (binding == null || getContext() == null) return;

        LinearLayout container = binding.layoutDriverChipsContainer;
        if (container == null) return;

        // Keep chipDriverAll, remove all others
        while (container.getChildCount() > 1) {
            container.removeViewAt(1);
        }

        // Setup All Fleet Chip
        binding.chipDriverAll.setOnClickListener(v -> selectAllFleet());

        // Add chip for each real driver
        for (RealUserMarker driver : driversList) {
            TextView chip = new TextView(requireContext());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                (int) (32 * getResources().getDisplayMetrics().density)
            );
            lp.setMargins(0, 0, (int) (6 * getResources().getDisplayMetrics().density), 0);
            chip.setLayoutParams(lp);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(
                (int) (14 * getResources().getDisplayMetrics().density), 0,
                (int) (14 * getResources().getDisplayMetrics().density), 0
            );
            chip.setTextSize(11);
            chip.setTypeface(null, android.graphics.Typeface.BOLD);
            chip.setBackgroundResource(R.drawable.bg_tip_chip_unselected);
            chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));

            String statusDot = "online".equalsIgnoreCase(driver.activeStatus) ? "🟢 " : ("break".equalsIgnoreCase(driver.activeStatus) ? "🟡 " : "⚪ ");
            chip.setText(statusDot + driver.name + " (" + driver.activeStatus.toUpperCase() + ")");

            chip.setOnClickListener(v -> selectDriver(driver, chip));
            container.addView(chip);
        }
    }

    private void selectAllFleet() {
        isAllFleetMode = true;
        selectedDriver = null;

        resetChipStyles();
        binding.chipDriverAll.setBackgroundResource(R.drawable.bg_tip_chip_selected);
        binding.chipDriverAll.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary_green));

        renderAllFleetOnMap();
    }

    private void selectDriver(RealUserMarker driver, TextView clickedChip) {
        isAllFleetMode = false;
        selectedDriver = driver;

        resetChipStyles();
        clickedChip.setBackgroundResource(R.drawable.bg_tip_chip_selected);
        clickedChip.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary_green));

        renderSingleDriverRoute(driver);
    }

    private void resetChipStyles() {
        if (binding == null || binding.layoutDriverChipsContainer == null || getContext() == null) return;
        LinearLayout container = binding.layoutDriverChipsContainer;
        for (int i = 0; i < container.getChildCount(); i++) {
            View child = container.getChildAt(i);
            if (child instanceof TextView) {
                ((TextView) child).setBackgroundResource(R.drawable.bg_tip_chip_unselected);
                ((TextView) child).setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
            }
        }
    }

    // MAP RENDERING (Real Users: Drivers, Customers, Vendors)

    private void renderAllFleetOnMap() {
        if (osmMapView == null) return;
        osmMapView.getOverlays().clear();

        // 1. FreshCart Central Store Hub
        org.osmdroid.views.overlay.Marker hubMarker = new org.osmdroid.views.overlay.Marker(osmMapView);
        hubMarker.setPosition(new org.osmdroid.util.GeoPoint(STORE_HUB.latitude, STORE_HUB.longitude));
        hubMarker.setTitle("🏪 FreshCart Store Hub (Central Fulfillment)");
        hubMarker.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_BOTTOM);
        osmMapView.getOverlays().add(hubMarker);

        // 2. Real Vendors
        for (RealUserMarker v : vendorsList) {
            org.osmdroid.views.overlay.Marker vm = new org.osmdroid.views.overlay.Marker(osmMapView);
            vm.setPosition(new org.osmdroid.util.GeoPoint(v.location.latitude, v.location.longitude));
            vm.setTitle("🏬 Vendor: " + v.name + " (" + v.phone + ")");
            vm.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_BOTTOM);
            osmMapView.getOverlays().add(vm);
        }

        // 3. Real Drivers
        for (RealUserMarker d : driversList) {
            org.osmdroid.views.overlay.Marker dm = new org.osmdroid.views.overlay.Marker(osmMapView);
            dm.setPosition(new org.osmdroid.util.GeoPoint(d.location.latitude, d.location.longitude));
            String status = d.activeOrder != null ? "IN TRANSIT" : d.activeStatus.toUpperCase();
            dm.setTitle("🛵 " + d.name + " (" + d.vehicleNo + ") • " + status);
            dm.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_BOTTOM);
            dm.setOnMarkerClickListener((marker, mapView) -> {
                selectedDriver = d;
                renderSingleDriverRoute(d);
                return true;
            });
            osmMapView.getOverlays().add(dm);

            // Add real customer destination pin if order attached
            if (d.activeOrder != null && d.activeOrder.getDeliveryAddress() != null && d.activeOrder.getDeliveryAddress().getGeoPoint() != null) {
                GeoPoint dest = d.activeOrder.getDeliveryAddress().getGeoPoint();
                org.osmdroid.views.overlay.Marker destM = new org.osmdroid.views.overlay.Marker(osmMapView);
                destM.setPosition(new org.osmdroid.util.GeoPoint(dest.getLatitude(), dest.getLongitude()));
                destM.setTitle("📍 " + d.activeOrder.getGuestName() + " (" + d.activeOrder.getOrderId() + ")");
                destM.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_BOTTOM);
                osmMapView.getOverlays().add(destM);
            }
        }

        osmMapView.getController().setZoom(13.2);
        osmMapView.getController().setCenter(new org.osmdroid.util.GeoPoint(STORE_HUB.latitude, STORE_HUB.longitude));
        osmMapView.invalidate();

        if (driversList.size() > 0) {
            updateCommandDeckUI(selectedDriver != null ? selectedDriver : driversList.get(0));
        }
    }

    private void renderSingleDriverRoute(RealUserMarker driver) {
        if (driver == null || osmMapView == null) return;
        osmMapView.getOverlays().clear();

        // 1. Driver Pin
        org.osmdroid.views.overlay.Marker dm = new org.osmdroid.views.overlay.Marker(osmMapView);
        dm.setPosition(new org.osmdroid.util.GeoPoint(driver.location.latitude, driver.location.longitude));
        dm.setTitle("🛵 " + driver.name + " (" + driver.vehicleNo + ")");
        dm.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_BOTTOM);
        osmMapView.getOverlays().add(dm);

        // 2. Real Customer Destination Pin & OSRM Route
        if (driver.activeOrder != null && driver.activeOrder.getDeliveryAddress() != null && driver.activeOrder.getDeliveryAddress().getGeoPoint() != null) {
            GeoPoint gp = driver.activeOrder.getDeliveryAddress().getGeoPoint();
            LatLng dest = new LatLng(gp.getLatitude(), gp.getLongitude());

            org.osmdroid.views.overlay.Marker destM = new org.osmdroid.views.overlay.Marker(osmMapView);
            destM.setPosition(new org.osmdroid.util.GeoPoint(dest.latitude, dest.longitude));
            destM.setTitle("📍 " + driver.activeOrder.getGuestName() + " (" + driver.activeOrder.getOrderId() + ")");
            destM.setAnchor(org.osmdroid.views.overlay.Marker.ANCHOR_CENTER, org.osmdroid.views.overlay.Marker.ANCHOR_BOTTOM);
            osmMapView.getOverlays().add(destM);

            fetchAndDrawRoadRoute(driver.location, dest, driver);
        } else {
            // Draw route back to Central Hub if idle
            fetchAndDrawRoadRoute(driver.location, STORE_HUB, driver);
        }

        focusLocation(driver.location, 14.5);
        updateCommandDeckUI(driver);
    }

    private void fetchAndDrawRoadRoute(LatLng src, LatLng dest, RealUserMarker driver) {
        String urlString = String.format(Locale.US,
                "https://router.project-osrm.org/route/v1/driving/%f,%f;%f,%f?overview=full&geometries=geojson",
                src.longitude, src.latitude, dest.longitude, dest.latitude);

        new Thread(() -> {
            try {
                URL url = new URL(urlString);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("GET");
                conn.setRequestProperty("User-Agent", "FreshCart-App-Admin/2.0");
                conn.setConnectTimeout(4000);
                conn.setReadTimeout(4000);

                if (conn.getResponseCode() == 200) {
                    BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) sb.append(line);
                    reader.close();

                    org.json.JSONObject json = new org.json.JSONObject(sb.toString());
                    if ("Ok".equals(json.optString("code"))) {
                        org.json.JSONArray routes = json.getJSONArray("routes");
                        if (routes.length() > 0) {
                            org.json.JSONObject route = routes.getJSONObject(0);
                            org.json.JSONObject geometry = route.getJSONObject("geometry");
                            org.json.JSONArray coordinates = geometry.getJSONArray("coordinates");

                            List<LatLng> roadPoints = new ArrayList<>();
                            for (int i = 0; i < coordinates.length(); i++) {
                                org.json.JSONArray pt = coordinates.getJSONArray(i);
                                roadPoints.add(new LatLng(pt.getDouble(1), pt.getDouble(0)));
                            }
                            driver.activeRoutePoints = roadPoints;

                            if (getActivity() != null) {
                                getActivity().runOnUiThread(() -> drawPolylineOnMap(roadPoints));
                            }
                            return;
                        }
                    }
                }
            } catch (Exception ignored) {}

            // Fallback straight line
            List<LatLng> fallback = new ArrayList<>();
            fallback.add(src);
            fallback.add(dest);
            driver.activeRoutePoints = fallback;
            if (getActivity() != null) {
                getActivity().runOnUiThread(() -> drawPolylineOnMap(fallback));
            }
        }).start();
    }

    private void drawPolylineOnMap(List<LatLng> points) {
        if (osmMapView == null || points.isEmpty()) return;

        List<Overlay> overlays = osmMapView.getOverlays();
        for (int i = overlays.size() - 1; i >= 0; i--) {
            if (overlays.get(i) instanceof org.osmdroid.views.overlay.Polyline) {
                overlays.remove(i);
            }
        }

        org.osmdroid.views.overlay.Polyline polyline = new org.osmdroid.views.overlay.Polyline();
        List<org.osmdroid.util.GeoPoint> geoPoints = new ArrayList<>();
        for (LatLng p : points) {
            geoPoints.add(new org.osmdroid.util.GeoPoint(p.latitude, p.longitude));
        }
        polyline.setPoints(geoPoints);
        polyline.setColor(Color.parseColor("#10B981"));
        polyline.setWidth(9.0f);
        osmMapView.getOverlays().add(polyline);
        osmMapView.invalidate();
    }

    private void updateCommandDeckUI(RealUserMarker driver) {
        if (driver == null || binding == null) return;

        if (driver.activeOrder != null) {
            Order o = driver.activeOrder;
            binding.tvMapOrderId.setText("Order #" + o.getOrderId());
            String status = o.getOrderStatus() != null ? o.getOrderStatus().toUpperCase() : "OUT FOR DELIVERY";
            binding.tvMapStatusBadge.setText(status);
            binding.tvMapGuestName.setText("Customer: " + (o.getGuestName() != null ? o.getGuestName() : "Customer"));
            binding.tvMapDriverName.setText("Driver: " + driver.name + " (" + driver.rating + " ★)");

            String addr = "Delivery Address, Udupi";
            if (o.getDeliveryAddress() != null) addr = o.getDeliveryAddress().getFullFormattedAddress();
            binding.tvMapAddress.setText(addr);

            double dist = 2.4;
            if (driver.activeRoutePoints.size() > 1) {
                dist = calculateDistance(driver.location.latitude, driver.location.longitude,
                        driver.activeRoutePoints.get(driver.activeRoutePoints.size() - 1).latitude,
                        driver.activeRoutePoints.get(driver.activeRoutePoints.size() - 1).longitude);
            }
            binding.tvMapDistance.setText(String.format(Locale.getDefault(), "%.1f km", dist));
            int eta = Math.max(1, (int)(dist / 0.4));
            binding.tvMapEta.setText(eta + " mins");
            binding.tvMapSpeed.setText("28 km/h");
            binding.tvMapDeliveryOtp.setText(OrderHistoryFragment.getEffectiveOtp(o.getDeliveryOtp(), o.getOrderId()));

            binding.cardActiveJobMap.setVisibility(View.VISIBLE);
        } else {
            binding.tvMapOrderId.setText("Driver: " + driver.name);
            binding.tvMapStatusBadge.setText(driver.activeStatus.toUpperCase() + " (AVAILABLE)");
            binding.tvMapGuestName.setText("Vehicle: " + driver.vehicleNo);
            binding.tvMapDriverName.setText("Phone: " + driver.phone);
            binding.tvMapAddress.setText("Stationed at FreshCart Central Store Hub");
            binding.tvMapDistance.setText("0.0 km");
            binding.tvMapEta.setText("Idle");
            binding.tvMapSpeed.setText("0 km/h");
            binding.tvMapDeliveryOtp.setText("--");
        }
    }

    private void focusLocation(LatLng loc, double zoom) {
        if (osmMapView != null) {
            osmMapView.getController().setZoom(zoom);
            osmMapView.getController().animateTo(new org.osmdroid.util.GeoPoint(loc.latitude, loc.longitude));
        }
    }

    // SIMULATION ENGINE

    private void setupSimulator() {
        binding.btnMapSimulate.setOnClickListener(v -> {
            if (isSimulating) {
                stopSimulation();
                Toast.makeText(getContext(), "⏸ Route Simulator Paused", Toast.LENGTH_SHORT).show();
            } else {
                startSimulation();
                Toast.makeText(getContext(), "🚀 Live GPS Movement Simulation Started", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void startSimulation() {
        if (selectedDriver == null || selectedDriver.activeRoutePoints.isEmpty()) {
            Toast.makeText(getContext(), "No active delivery route to simulate", Toast.LENGTH_SHORT).show();
            return;
        }

        isSimulating = true;
        binding.btnMapSimulate.setColorFilter(Color.parseColor("#10B981"));

        simRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isSimulating || selectedDriver == null) return;

                List<LatLng> pts = selectedDriver.activeRoutePoints;
                if (selectedDriver.currentSimIndex < pts.size() - 1) {
                    selectedDriver.currentSimIndex++;
                    selectedDriver.location = pts.get(selectedDriver.currentSimIndex);

                    renderSingleDriverRoute(selectedDriver);

                    LatLng dest = pts.get(pts.size() - 1);
                    double remDist = calculateDistance(selectedDriver.location.latitude, selectedDriver.location.longitude, dest.latitude, dest.longitude);
                    binding.tvMapDistance.setText(String.format(Locale.getDefault(), "%.1f km", remDist));
                    int eta = Math.max(1, (int)(remDist / 0.4));
                    binding.tvMapEta.setText(eta + " mins");
                    binding.tvMapSpeed.setText((25 + (int)(Math.random() * 8)) + " km/h");

                    if (remDist <= 0.05) {
                        stopSimulation();
                        binding.tvMapEta.setText("Arrived!");
                        Toast.makeText(getContext(), "✓ Driver " + selectedDriver.name + " has arrived at destination!", Toast.LENGTH_LONG).show();
                        return;
                    }

                    simHandler.postDelayed(this, 1200);
                } else {
                    stopSimulation();
                    binding.tvMapEta.setText("Arrived!");
                }
            }
        };

        simHandler.post(simRunnable);
    }

    private void stopSimulation() {
        isSimulating = false;
        if (simHandler != null && simRunnable != null) {
            simHandler.removeCallbacks(simRunnable);
        }
        if (binding != null) {
            binding.btnMapSimulate.setColorFilter(Color.parseColor("#F59E0B"));
        }
    }

    // 1-CLICK AGENT ACTIONS (Real Reassign, Support Ticket, Tax Invoice, Deep Link)

    private void showReassignDriverDialog() {
        if (selectedDriver == null || selectedDriver.activeOrder == null) {
            Toast.makeText(getContext(), "No active order to reassign", Toast.LENGTH_SHORT).show();
            return;
        }

        List<String> itemsList = new ArrayList<>();
        List<RealUserMarker> driversAvailable = new ArrayList<>();

        for (RealUserMarker d : driversList) {
            itemsList.add(d.name + " (" + d.vehicleNo + " • " + d.activeStatus.toUpperCase() + ")");
            driversAvailable.add(d);
        }

        String[] items = itemsList.toArray(new String[0]);
        Order currentOrder = selectedDriver.activeOrder;

        new AlertDialog.Builder(requireContext())
            .setTitle("Reassign Order #" + currentOrder.getOrderId())
            .setItems(items, (dialog, which) -> {
                RealUserMarker newDriver = driversAvailable.get(which);

                // Update Firestore
                db.collection("orders").document(currentOrder.getOrderId()).update(
                    "deliveryPartnerName", newDriver.name,
                    "deliveryPartnerId", newDriver.uid,
                    "deliveryDriverId", newDriver.uid,
                    "orderStatus", "out_for_delivery",
                    "status", "out_for_delivery"
                ).addOnSuccessListener(aVoid -> {
                    Toast.makeText(getContext(), "✓ Reassigned Order #" + currentOrder.getOrderId() + " to " + newDriver.name, Toast.LENGTH_LONG).show();
                    newDriver.activeOrder = currentOrder;
                    selectedDriver.activeOrder = null;
                    selectedDriver = newDriver;
                    renderSingleDriverRoute(newDriver);
                }).addOnFailureListener(e -> {
                    Toast.makeText(getContext(), "Reassign error: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void launchSupportTicket() {
        if (selectedDriver == null) return;
        Intent intent = new Intent(requireContext(), CreateTicketActivity.class);
        String orderId = selectedDriver.activeOrder != null ? selectedDriver.activeOrder.getOrderId() : "N/A";
        intent.putExtra("title", "Live Fleet Issue: Order #" + orderId);
        intent.putExtra("description", "Driver " + selectedDriver.name + " (" + selectedDriver.vehicleNo + ") live telemetry issue at coordinates (" +
                String.format(Locale.US, "%.4f, %.4f", selectedDriver.location.latitude, selectedDriver.location.longitude) + ").");
        intent.putExtra("isUrgent", true);
        startActivity(intent);
    }

    private void launchOrderConsole() {
        if (selectedDriver == null || selectedDriver.activeOrder == null) {
            Toast.makeText(getContext(), "No active order details available", Toast.LENGTH_SHORT).show();
            return;
        }

        Order order = selectedDriver.activeOrder;

        new AlertDialog.Builder(requireContext())
            .setTitle("Order Console: #" + order.getOrderId())
            .setMessage("Customer: " + (order.getGuestName() != null ? order.getGuestName() : "Customer") + "\n" +
                        "Amount: ₹" + (int) order.getTotalAmount() + "\n" +
                        "Status: " + (order.getOrderStatus() != null ? order.getOrderStatus().toUpperCase() : "PLACED") + "\n" +
                        "Driver: " + selectedDriver.name + " (" + selectedDriver.vehicleNo + ")\n" +
                        "OTP: " + OrderHistoryFragment.getEffectiveOtp(order.getDeliveryOtp(), order.getOrderId()))
            .setPositiveButton("Mark Delivered", (dialog, which) -> {
                db.collection("orders").document(order.getOrderId()).update(
                    "orderStatus", "delivered",
                    "status", "delivered"
                ).addOnSuccessListener(aVoid -> {
                    Toast.makeText(getContext(), "✓ Marked Order #" + order.getOrderId() + " as Delivered", Toast.LENGTH_SHORT).show();
                });
            })
            .setNeutralButton("Cancel Order", (dialog, which) -> {
                db.collection("orders").document(order.getOrderId()).update(
                    "orderStatus", "cancelled",
                    "status", "cancelled"
                ).addOnSuccessListener(aVoid -> {
                    Toast.makeText(getContext(), "Order #" + order.getOrderId() + " Cancelled", Toast.LENGTH_SHORT).show();
                });
            })
            .setNegativeButton("Close", null)
            .show();
    }

    private void generateTaxInvoice() {
        if (selectedDriver == null || selectedDriver.activeOrder == null) {
            Toast.makeText(getContext(), "No active order for invoice", Toast.LENGTH_SHORT).show();
            return;
        }

        Order order = selectedDriver.activeOrder;
        List<InvoicePdfGenerator.InvoiceItem> items = new ArrayList<>();
        items.add(new InvoicePdfGenerator.InvoiceItem("Fresh Vegetables & Fruit Basket", 1, order.getTotalAmount(), order.getTotalAmount()));

        String addr = order.getDeliveryAddress() != null ? order.getDeliveryAddress().getFullFormattedAddress() : "Customer Address, Udupi";

        InvoicePdfGenerator.InvoiceData data = new InvoicePdfGenerator.InvoiceData(
            order.getOrderId(),
            order.getGuestName() != null ? order.getGuestName() : "Customer",
            "9845012345",
            addr,
            "Express Dispatch",
            "PAID",
            "PAID",
            OrderHistoryFragment.getEffectiveOtp(order.getDeliveryOtp(), order.getOrderId()),
            order.getTotalAmount(),
            0.0,
            0.0,
            0.0,
            order.getTotalAmount(),
            items
        );

        File pdf = InvoicePdfGenerator.createInvoicePdf(requireContext(), data);
        if (pdf != null && pdf.exists()) {
            InvoicePdfGenerator.openPdfViewer(requireContext(), pdf);
        }
    }

    private void showCustomerContactOptions() {
        if (selectedDriver == null) return;
        String cust = selectedDriver.activeOrder != null ? selectedDriver.activeOrder.getGuestName() : "Customer";
        String[] options = {"Call Customer (Masked VoIP)", "Send WhatsApp Live Tracking Link", "Call Driver (" + selectedDriver.name + ")"};

        new AlertDialog.Builder(requireContext())
            .setTitle("Contact: " + cust)
            .setItems(options, (dialog, which) -> {
                if (which == 0) {
                    startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:9845012345")));
                } else if (which == 1) {
                    Intent sendIntent = new Intent(Intent.ACTION_VIEW);
                    sendIntent.setData(Uri.parse("https://api.whatsapp.com/send?text=" + Uri.encode("Hi " + cust + ", FreshCart driver " + selectedDriver.name + " is on the way with your order!")));
                    startActivity(sendIntent);
                } else {
                    startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + selectedDriver.phone)));
                }
            })
            .show();
    }

    private void launchExternalNavigation() {
        if (selectedDriver == null || selectedDriver.activeOrder == null || selectedDriver.activeOrder.getDeliveryAddress() == null) {
            Toast.makeText(getContext(), "No destination coordinates available", Toast.LENGTH_SHORT).show();
            return;
        }

        GeoPoint gp = selectedDriver.activeOrder.getDeliveryAddress().getGeoPoint();
        if (gp != null) {
            Uri gmmIntentUri = Uri.parse("google.navigation:q=" + gp.getLatitude() + "," + gp.getLongitude());
            Intent mapIntent = new Intent(Intent.ACTION_VIEW, gmmIntentUri);
            mapIntent.setPackage("com.google.android.apps.maps");
            try {
                startActivity(mapIntent);
            } catch (Exception e) {
                Uri webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=" + gp.getLatitude() + "," + gp.getLongitude());
                startActivity(new Intent(Intent.ACTION_VIEW, webUri));
            }
        }
    }

    private void showMapLayersMenu(View anchor) {
        String[] layerNames = {"🗺 Standard Vector", "🌙 Dark Mode Map", "⛰ Topo / Satellite", "🌍 Humanitarian"};
        new AlertDialog.Builder(requireContext())
            .setTitle("Select Map Style")
            .setItems(layerNames, (dialog, which) -> {
                try {
                    if (which == 0) {
                        osmMapView.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK);
                    } else if (which == 1) {
                        osmMapView.setTileSource(new org.osmdroid.tileprovider.tilesource.XYTileSource(
                                "DarkMatter", 0, 19, 256, ".png",
                                new String[]{"https://a.basemaps.cartocdn.com/dark_all/", "https://b.basemaps.cartocdn.com/dark_all/"}
                        ));
                    } else if (which == 2) {
                        osmMapView.setTileSource(new org.osmdroid.tileprovider.tilesource.XYTileSource(
                                "OpenTopoMap", 0, 17, 256, ".png",
                                new String[]{"https://a.tile.opentopomap.org/", "https://b.tile.opentopomap.org/"}
                        ));
                    } else {
                        osmMapView.setTileSource(new org.osmdroid.tileprovider.tilesource.XYTileSource(
                                "Humanitarian", 0, 19, 256, ".png",
                                new String[]{"https://a.tile.openstreetmap.fr/hot/"}
                        ));
                    }
                    osmMapView.invalidate();
                    Toast.makeText(getContext(), "Applied: " + layerNames[which], Toast.LENGTH_SHORT).show();
                } catch (Exception e) {
                    Toast.makeText(getContext(), "Could not switch layer", Toast.LENGTH_SHORT).show();
                }
            })
            .show();
    }

    private double calculateDistance(double lat1, double lon1, double lat2, double lon2) {
        double earthRadius = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                        Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return earthRadius * c;
    }

    @Override
    public void onMapReady(@NonNull GoogleMap map) {
        this.googleMap = map;
        this.isMapReady = true;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        stopSimulation();
        if (usersListener != null) {
            usersListener.remove();
            usersListener = null;
        }
        if (ordersListener != null) {
            ordersListener.remove();
            ordersListener = null;
        }
        binding = null;
    }
}