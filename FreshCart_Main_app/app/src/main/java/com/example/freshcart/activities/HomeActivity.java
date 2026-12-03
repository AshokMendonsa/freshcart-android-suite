package com.example.freshcart.activities;

import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.freshcart.R;
import com.example.freshcart.adapters.CartAdapter;
import com.example.freshcart.adapters.CategoriesAdapter;
import com.example.freshcart.adapters.CarouselAdapter;
import com.example.freshcart.adapters.OrderHistoryAdapter;
import com.example.freshcart.firebase.CarouselRepository;
import com.example.freshcart.firebase.FirebaseManager;
import com.example.freshcart.firebase.OrderRepository;
import com.example.freshcart.firebase.ProductRepository;
import com.example.freshcart.firebase.UserRepository;
import com.example.freshcart.models.CartItem;
import com.example.freshcart.models.Order;
import com.example.freshcart.models.Product;
import com.example.freshcart.ui.home.HomeUIManager;
import com.example.freshcart.utils.CartManager;
import com.example.freshcart.utils.SessionManager;
import com.example.freshcart.utils.WishlistManager;
import com.example.freshcart.utils.AppUpdateManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import java.io.IOException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import android.net.Uri;
import android.content.SharedPreferences;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.widget.SwitchCompat;
import com.bumptech.glide.Glide;
import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageReference;

public class HomeActivity extends AppCompatActivity {
    private java.util.List<String> currentWishlist = new java.util.ArrayList<>();
    private com.example.freshcart.adapters.CatalogAdapter featuredAdapter;
    private java.util.List<Product> rawMasterProducts = new java.util.ArrayList<>();
    private String currentHomeFilterPill = "All";
    
    private java.util.List<Order> currentCustomerOrders = new java.util.ArrayList<>();
    private com.example.freshcart.adapters.OrderHistoryAdapter customerOrdersAdapter;

    private static final int LOCATION_PERMISSION_REQUEST_CODE = 1001;
    private FusedLocationProviderClient fusedLocationClient;

    private static final int VOICE_REQUEST_CODE = 101;

    // Tab Containers
    private View containerTabHome, containerTabCategories, containerTabCart, containerTabOrders, containerTabProfile;
    private View containerTabVendorDashboard, containerTabVendorOrders, containerTabVendorInventory;
    private View containerTabDeliveryDashboard, containerTabDeliveryOrders;
    
    // Home Tab Elements
    private ImageView ivVoice;
    private EditText etHomeSearch;
    private Product featuredProduct;
    private androidx.viewpager2.widget.ViewPager2 vpHomeCarousel;

    // Kotlin UI Managers
    private HomeUIManager homeUIManager;
    private com.example.freshcart.ui.home.HomeHeaderManager homeHeaderManager;
    private com.example.freshcart.ui.catalog.CategoriesTabManager categoriesTabManager;
    private com.example.freshcart.ui.profile.ProfileTabManager profileTabManager;
    private com.example.freshcart.ui.cart.CartTabManager cartTabManager;
    // New tab managers
    private com.example.freshcart.ui.vendor.VendorDashboardManager vendorDashboardManager;
    private com.example.freshcart.ui.vendor.VendorOrdersTabManager vendorOrdersTabManager;
    private com.example.freshcart.ui.vendor.VendorInventoryTabManager vendorInventoryTabManager;
    private com.example.freshcart.ui.delivery.DeliveryDashboardManager deliveryDashboardManager;
    private com.example.freshcart.ui.delivery.DeliveryOrdersTabManager deliveryOrdersTabManager;
    private com.example.freshcart.utils.UniversalBottomNavManager universalBottomNavManager;
    
    private com.google.firebase.firestore.ListenerRegistration productsListener;
    private com.google.firebase.firestore.ListenerRegistration promoConfigListener;
    private com.google.firebase.firestore.ListenerRegistration promoListListener;
    private boolean isPushPromoMasterEnabled = true;
    private com.google.firebase.firestore.DocumentSnapshot latestActivePromoDoc = null;

    private android.os.Handler carouselHandler;
    private Runnable carouselRunnable;
    private int currentActiveTab = 0;

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("saved_current_tab", currentActiveTab);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Apply dark/light mode from saved preference before layout is inflated
        SharedPreferences themePrefs = getSharedPreferences("freshcart_theme", MODE_PRIVATE);
        boolean isDark = themePrefs.getBoolean("dark_mode", false);
        AppCompatDelegate.setDefaultNightMode(
            isDark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
        );

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);
        com.example.freshcart.utils.FirebaseCartManager.INSTANCE.init(this);

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            if (!isDark) {
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            } else {
                getWindow().getDecorView().setSystemUiVisibility(0);
            }
        }

        initializeContainersAndNav();
        initializeHomeTab();
        initializeProfileTab();
        setupHomeListeners();

        // Check Role and setup Universal Bottom Nav
        SessionManager session = new SessionManager(this);
        String role = session.getUserRole();
        if (role == null || role.isEmpty()) role = "CUSTOMER";

        int defaultTab = 0;
        if ("VENDOR".equalsIgnoreCase(role)) {
            defaultTab = 10;
        } else if ("DELIVERY".equalsIgnoreCase(role) || "DRIVER".equalsIgnoreCase(role)) {
            defaultTab = 20;
        }

        int openTab = defaultTab;
        String userTabKey = "last_active_tab_" + session.getUserId();
        if (savedInstanceState != null && savedInstanceState.containsKey("saved_current_tab")) {
            openTab = savedInstanceState.getInt("saved_current_tab", defaultTab);
        } else if (getIntent() != null && getIntent().hasExtra("open_tab")) {
            openTab = getIntent().getIntExtra("open_tab", defaultTab);
        } else if (themePrefs.contains(userTabKey)) {
            openTab = themePrefs.getInt(userTabKey, defaultTab);
        }

        // Strictly validate openTab against the logged-in role
        if ("VENDOR".equalsIgnoreCase(role)) {
            if (openTab >= 20 && openTab <= 22) {
                openTab = 10;
            }
        } else if ("DELIVERY".equalsIgnoreCase(role) || "DRIVER".equalsIgnoreCase(role)) {
            if (openTab >= 10 && openTab < 20) {
                openTab = 20;
            }
        } else {
            // Customer role - MUST NEVER open tabs 10, 11, 12, 20, 21
            if (openTab >= 10) {
                openTab = 0;
            }
        }

        universalBottomNavManager = new com.example.freshcart.utils.UniversalBottomNavManager(this, session, this::switchTab);
        universalBottomNavManager.setupBottomNav();

        // Default to correct tab
        switchTab(openTab);
        loadFeaturedProduct();

        if (openTab == 0 && themePrefs.contains("last_scroll_y")) {
            int savedScrollY = themePrefs.getInt("last_scroll_y", 0);
            if (savedScrollY > 0) {
                androidx.core.widget.NestedScrollView sv = findViewById(R.id.svHomeContent);
                if (sv != null) {
                    sv.post(() -> sv.scrollTo(0, savedScrollY));
                }
            }
        }

        // Check for App Updates in background
        com.example.freshcart.utils.AppUpdateManager.checkForUpdates(this, false);

        // Initialize Android System Push Notifications & FCM Subscriptions
        initPushNotifications();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null && intent.hasExtra("open_tab")) {
            int openTab = intent.getIntExtra("open_tab", 0);
            switchTab(openTab);
        }
    }

    private com.google.firebase.firestore.ListenerRegistration cartBadgeListener;

    @Override
    protected void onResume() {
        super.onResume();
        if (homeHeaderManager != null) {
            homeHeaderManager.bindAll();
        }
        updateNotificationBadge();
        updateElitePassButtonVisibility();
        if (containerTabProfile != null && containerTabProfile.getVisibility() == View.VISIBLE) {
            loadProfileData();
        }
        updateCartBadge();
        loadWishlist();
        com.google.firebase.auth.FirebaseUser currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            String uid = currentUser.getUid();
            com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("users").document(uid).update("activeStatus", "active");
            com.google.firebase.database.DatabaseReference presenceRef = com.google.firebase.database.FirebaseDatabase.getInstance().getReference("presence").child(uid);
            presenceRef.child("status").setValue("active");
            presenceRef.child("status").onDisconnect().setValue("offline");
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        com.google.firebase.auth.FirebaseUser currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null && !isChangingConfigurations()) {
            String uid = currentUser.getUid();
            com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("users").document(uid).update("activeStatus", "offline");
            com.google.firebase.database.FirebaseDatabase.getInstance().getReference("presence").child(uid).child("status").setValue("offline");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (productsListener != null) productsListener.remove();
        if (cartBadgeListener != null) cartBadgeListener.remove();
        if (promoConfigListener != null) promoConfigListener.remove();
        if (promoListListener != null) promoListListener.remove();
        if (homeHeaderManager != null) {
            homeHeaderManager.destroy();
        }
        if (homeUIManager != null) {
            homeUIManager.destroy();
        }
        if (cartTabManager != null) {
            cartTabManager.destroy();
        }
        pauseCarousel();
    }

    private void initializeContainersAndNav() {
        containerTabHome       = findViewById(R.id.containerTabHome);
        containerTabCategories = findViewById(R.id.containerTabCategories);
        containerTabCart       = findViewById(R.id.containerTabCart);
        containerTabOrders     = findViewById(R.id.containerTabOrders);
        containerTabProfile    = findViewById(R.id.containerTabProfile);
        
        containerTabVendorDashboard = findViewById(R.id.containerTabVendorDashboard);
        containerTabVendorOrders    = findViewById(R.id.containerTabVendorOrders);
        containerTabVendorInventory = findViewById(R.id.containerTabVendorInventory);
        
        containerTabDeliveryDashboard = findViewById(R.id.containerTabDeliveryDashboard);
        containerTabDeliveryOrders    = findViewById(R.id.containerTabDeliveryOrders);
    }

    private void initializeHomeTab() {
        ivVoice        = findViewById(R.id.ivVoice);
        etHomeSearch   = findViewById(R.id.etHomeSearch);
        vpHomeCarousel = findViewById(R.id.vpHomeCarousel);

        if (etHomeSearch != null) {
            etHomeSearch.setFocusable(false);
            etHomeSearch.setClickable(true);
            etHomeSearch.setOnClickListener(v -> {
                Intent intent = new Intent(HomeActivity.this, CatalogActivity.class);
                intent.putExtra("category", "All");
                startActivity(intent);
            });
        }

        if (ivVoice != null) {
            ivVoice.setOnClickListener(v -> {
                Intent intent = new Intent(HomeActivity.this, CatalogActivity.class);
                intent.putExtra("category", "All");
                intent.putExtra("triggerVoice", true);
                startActivity(intent);
            });
        }

        // Setup Kotlin UI Manager for animations, countdown, greeting
        View homeRoot = containerTabHome;
        if (homeRoot != null) {
            homeUIManager = new HomeUIManager(homeRoot);
            homeUIManager.startGreetingCycle();
            homeUIManager.startFlashSaleCountdown(0); // Start live countdown immediately
            
            // Real-time Firestore sync with Support App Flash Sale Controls
            FirebaseFirestore.getInstance().collection("appConfig").document("flashSale")
                    .addSnapshotListener((value, error) -> {
                        if (error != null || value == null || !value.exists()) {
                            if (homeUIManager != null) homeUIManager.setFlashSaleVisibility(false);
                            return;
                        }
                        Boolean isVisible = value.getBoolean("isVisible");
                        Long timerEndMillis = value.getLong("timerEndMillis");
                        String title = value.getString("title");
                        String subtitle = value.getString("subtitle");
                        String bannerColor = value.getString("bannerColor");
                        String redirectPage = value.getString("redirectPage");

                        if (isVisible != null && !isVisible) {
                            if (homeUIManager != null) homeUIManager.setFlashSaleVisibility(false);
                        } else {
                            if (homeUIManager != null) {
                                homeUIManager.setFlashSaleVisibility(true);
                                homeUIManager.startFlashSaleCountdown(timerEndMillis != null ? timerEndMillis : 0);

                                homeUIManager.setFlashSaleStyle(bannerColor, () -> {
                                    if ("All Products".equalsIgnoreCase(redirectPage)) {
                                        Intent intent = new Intent(HomeActivity.this, CatalogActivity.class);
                                        startActivity(intent);
                                    } else {
                                        Intent intent = new Intent(HomeActivity.this, com.example.freshcart.ui.home.FlashSaleActivity.class);
                                        startActivity(intent);
                                    }
                                });
                            }

                            int titleResId = getResources().getIdentifier("tvFlashSaleTitle", "id", getPackageName());
                            TextView tvFlashSaleTitle = titleResId != 0 ? findViewById(titleResId) : null;
                            int subResId = getResources().getIdentifier("tvFlashSaleSub", "id", getPackageName());
                            TextView tvFlashSaleSub = subResId != 0 ? findViewById(subResId) : null;
                            if (tvFlashSaleTitle != null && title != null && !title.trim().isEmpty()) {
                                tvFlashSaleTitle.setText(title);
                            }
                            if (tvFlashSaleSub != null && subtitle != null && !subtitle.trim().isEmpty()) {
                                tvFlashSaleSub.setText(subtitle);
                            }
                        }
                    });

            // Modern header: avatar initial, greeting, delivery location
            homeHeaderManager = new com.example.freshcart.ui.home.HomeHeaderManager(homeRoot);
            homeHeaderManager.bindAll();
        }

        // Setup Carousel Auto-scroll
        setupCarousel();
        loadWishlist();

        if (homeRoot != null) {
            TextView tvUserName = homeRoot.findViewById(R.id.tvTopUserName);
            if (tvUserName != null) {
                FirebaseUser fUser = FirebaseAuth.getInstance().getCurrentUser();
                if (fUser != null) {
                    String displayName = fUser.getDisplayName();
                    if (displayName != null && !displayName.isEmpty()) {
                        tvUserName.setText(displayName);
                    }
                }
            }

            // Apply impressive bouncy animations
            if (ivVoice != null) homeUIManager.applyBouncyClickAnimation(ivVoice);
            View btnDarkModeToggle = findViewById(R.id.btnDarkModeToggle);
            if (btnDarkModeToggle != null) homeUIManager.applyBouncyClickAnimation(btnDarkModeToggle);
            View btnHeaderNotification = findViewById(R.id.btnHeaderNotification);
            if (btnHeaderNotification != null) homeUIManager.applyBouncyClickAnimation(btnHeaderNotification);
            View llLocationPill = findViewById(R.id.llLocationPill);
            if (llLocationPill != null) homeUIManager.applyBouncyClickAnimation(llLocationPill);
        }

        setupHomeFeaturedProducts();
        setupChipCategoryListeners();
        setupPromoShopNow();
    }

    private void setupCarousel() {
        CarouselRepository.fetchCarouselItems(items -> {
            if (vpHomeCarousel != null && items != null && !items.isEmpty()) {
                CarouselAdapter adapter = new CarouselAdapter(this, items, item -> {
                    Intent intent = new Intent(HomeActivity.this, CatalogActivity.class);
                    intent.putExtra("category", item.getCategory().isEmpty() ? "All" : item.getCategory());
                    startActivity(intent);
                });
                vpHomeCarousel.setAdapter(adapter);

                // Setup Dot Indicators
                int d0 = getResources().getIdentifier("dot0", "id", getPackageName());
                int d1 = getResources().getIdentifier("dot1", "id", getPackageName());
                int d2 = getResources().getIdentifier("dot2", "id", getPackageName());
                int d3 = getResources().getIdentifier("dot3", "id", getPackageName());
                View dot0 = d0 != 0 ? findViewById(d0) : null;
                View dot1 = d1 != 0 ? findViewById(d1) : null;
                View dot2 = d2 != 0 ? findViewById(d2) : null;
                View dot3 = d3 != 0 ? findViewById(d3) : null;
                View[] dots = new View[]{dot0, dot1, dot2, dot3};

                vpHomeCarousel.registerOnPageChangeCallback(new androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
                    @Override
                    public void onPageSelected(int position) {
                        super.onPageSelected(position);
                        for (int i = 0; i < dots.length; i++) {
                            if (dots[i] != null) {
                                boolean isActive = (i == (position % dots.length));
                                dots[i].setBackgroundResource(isActive ? R.drawable.bg_carousel_dot_active : R.drawable.bg_carousel_dot_inactive);
                                android.view.ViewGroup.LayoutParams lp = dots[i].getLayoutParams();
                                if (lp != null) {
                                    lp.width = (int) ((isActive ? 20 : 16) * getResources().getDisplayMetrics().density + 0.5f);
                                    dots[i].setLayoutParams(lp);
                                }
                            }
                        }
                    }
                });

                com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("config").document("app_settings").get()
                    .addOnSuccessListener(snap -> {
                        long interval = 3000;
                        if (snap.exists() && snap.getLong("carouselInterval") != null) {
                            interval = snap.getLong("carouselInterval");
                        }
                        startCarouselAutoCycle(vpHomeCarousel, adapter.getItemCount(), interval);
                    });
            }
        });
    }

    private void setupChipCategoryListeners() {
        // Concept 2 Search card filter chips
        View chipOrganic = findViewById(R.id.chipFilterOrganic);
        View chipFarmFresh = findViewById(R.id.chipFilterFarmFresh);
        View chipVegan = findViewById(R.id.chipFilterVegan);
        View chipDeals = findViewById(R.id.chipFilterDeals);

        if (chipOrganic != null) chipOrganic.setOnClickListener(v -> openCategory("Organic"));
        if (chipFarmFresh != null) chipFarmFresh.setOnClickListener(v -> openCategory("Vegetables"));
        if (chipVegan != null) chipVegan.setOnClickListener(v -> openCategory("Fruits"));
        if (chipDeals != null) chipDeals.setOnClickListener(v -> openCategory("All"));

        // 3x2 Category cards grid
        View chipCatAll = findViewById(R.id.chipCatAll);
        View catFruits = findViewById(R.id.catFruits);
        View catVegetables = findViewById(R.id.catVegetables);
        View catDairy = findViewById(R.id.catDairy);
        View chipCatBakery = findViewById(R.id.chipCatBakery);
        View chipCatGrains = findViewById(R.id.chipCatGrains);

        if (chipCatAll != null) chipCatAll.setOnClickListener(v -> openCategory("All"));
        if (catFruits != null) catFruits.setOnClickListener(v -> openCategory("Fruits"));
        if (catVegetables != null) catVegetables.setOnClickListener(v -> openCategory("Vegetables"));
        if (catDairy != null) catDairy.setOnClickListener(v -> openCategory("Dairy"));
        if (chipCatBakery != null) chipCatBakery.setOnClickListener(v -> openCategory("Bakery"));
        if (chipCatGrains != null) chipCatGrains.setOnClickListener(v -> openCategory("Grains"));

        // Horizontal glowing category filter chips (above Curated for You)
        View chipFilterOrganic2 = findViewById(R.id.chipFilterOrganic2);
        View chipFilterUnder100 = findViewById(R.id.chipFilterUnder100);
        View chipFilterFreshlyPicked = findViewById(R.id.chipFilterFreshlyPicked);
        View chipFilterLocal = findViewById(R.id.chipFilterLocal);

        if (chipFilterOrganic2 != null) chipFilterOrganic2.setOnClickListener(v -> applyHomePillFilter("Organic"));
        if (chipFilterUnder100 != null) chipFilterUnder100.setOnClickListener(v -> applyHomePillFilter("Under100"));
        if (chipFilterFreshlyPicked != null) chipFilterFreshlyPicked.setOnClickListener(v -> applyHomePillFilter("FreshlyPicked"));
        if (chipFilterLocal != null) chipFilterLocal.setOnClickListener(v -> applyHomePillFilter("Local"));
    }

    private void applyHomePillFilter(String pill) {
        if (pill.equals(currentHomeFilterPill)) {
            currentHomeFilterPill = "All";
        } else {
            currentHomeFilterPill = pill;
        }
        updatePillUI();
        refreshHomeFeaturedGrid();
    }

    private void updatePillUI() {
        int[] pillIds = {R.id.chipFilterOrganic2, R.id.chipFilterUnder100, R.id.chipFilterFreshlyPicked, R.id.chipFilterLocal};
        String[] pillKeys = {"Organic", "Under100", "FreshlyPicked", "Local"};

        for (int i = 0; i < pillIds.length; i++) {
            View pillView = findViewById(pillIds[i]);
            if (pillView instanceof android.view.ViewGroup) {
                boolean isSelected = pillKeys[i].equals(currentHomeFilterPill);
                pillView.setBackgroundResource(isSelected ? R.drawable.bg_chip_glowing_selected : R.drawable.bg_chip_glowing);
                android.view.ViewGroup group = (android.view.ViewGroup) pillView;
                for (int c = 0; c < group.getChildCount(); c++) {
                    View child = group.getChildAt(c);
                    if (child instanceof TextView) {
                        ((TextView) child).setTextColor(isSelected ? Color.parseColor("#121212") : getResources().getColor(R.color.text_primary));
                    }
                }
            }
        }
    }

    private void refreshHomeFeaturedGrid() {
        if (rawMasterProducts == null || rawMasterProducts.isEmpty()) return;
        java.util.List<Product> curated8 = curateFeaturedProducts(rawMasterProducts, currentHomeFilterPill);
        if (featuredAdapter != null) {
            featuredAdapter.updateProducts(curated8);
            featuredAdapter.setWishlistProductIds(currentWishlist);
        }
    }

    private void openCategory(String categoryName) {
        Intent intent = new Intent(HomeActivity.this, CatalogActivity.class);
        intent.putExtra("category", categoryName);
        startActivity(intent);
    }

    private void setupPromoShopNow() {
        View cardPromoBanner = findViewById(R.id.cardPromoBanner);
        View btnPromoShopNow = findViewById(R.id.btnPromoShopNow);

        if (cardPromoBanner != null) {
            cardPromoBanner.setVisibility(View.GONE);
            cardPromoBanner.setOnClickListener(v -> startActivity(new Intent(this, CatalogActivity.class)));
        }
        if (btnPromoShopNow != null) {
            btnPromoShopNow.setOnClickListener(v -> startActivity(new Intent(this, CatalogActivity.class)));
        }

        TextView tvPromoTag = findViewById(R.id.tvPromoTag);
        TextView tvPromoTitle = findViewById(R.id.tvPromoTitle);
        ImageView ivPromoImage = findViewById(R.id.ivPromoImage);

        // 1. Remote Push Promo Master Switch (app_config/promotions)
        if (promoConfigListener != null) {
            promoConfigListener.remove();
        }
        promoConfigListener = FirebaseFirestore.getInstance().document("app_config/promotions")
            .addSnapshotListener((snapshot, error) -> {
                if (isFinishing() || isDestroyed()) return;
                if (error != null) {
                    isPushPromoMasterEnabled = true;
                } else if (snapshot != null && snapshot.exists()) {
                    Boolean enabled = snapshot.getBoolean("enabled");
                    isPushPromoMasterEnabled = enabled == null || enabled;
                } else {
                    isPushPromoMasterEnabled = true;
                }
                renderPushPromoBanner(cardPromoBanner, tvPromoTag, tvPromoTitle, ivPromoImage);
            });

        // 2. Real-Time Push Promo Collection
        if (promoListListener != null) {
            promoListListener.remove();
        }
        promoListListener = FirebaseFirestore.getInstance().collection("promotions")
            .addSnapshotListener((value, error) -> {
                if (isFinishing() || isDestroyed()) return;
                if (error != null || value == null || value.isEmpty()) {
                    latestActivePromoDoc = null;
                    renderPushPromoBanner(cardPromoBanner, tvPromoTag, tvPromoTitle, ivPromoImage);
                    return;
                }

                com.google.firebase.firestore.DocumentSnapshot bestDoc = null;
                long bestTimestamp = -1;
                for (com.google.firebase.firestore.DocumentSnapshot doc : value.getDocuments()) {
                    Boolean active = doc.getBoolean("active");
                    // If active field is explicitly false, promo is inactive -> ignore
                    if (active != null && !active) {
                        continue;
                    }

                    long ts = 0;
                    Object tsObj = doc.get("timestamp");
                    if (tsObj instanceof Number) {
                        ts = ((Number) tsObj).longValue();
                    } else if (tsObj instanceof com.google.firebase.Timestamp) {
                        ts = ((com.google.firebase.Timestamp) tsObj).toDate().getTime();
                    }

                    if (ts >= bestTimestamp) {
                        bestTimestamp = ts;
                        bestDoc = doc;
                    }
                }

                latestActivePromoDoc = bestDoc;
                renderPushPromoBanner(cardPromoBanner, tvPromoTag, tvPromoTitle, ivPromoImage);
            });

        View btnReferNow = findViewById(R.id.btnReferNow);
        if (btnReferNow != null) {
            btnReferNow.setOnClickListener(v -> startActivity(new Intent(this, ReferralActivity.class)));
        }
        // Dark Mode Toggle
        View btnDarkModeToggle = findViewById(R.id.btnDarkModeToggle);
        ImageView ivDarkModeIcon = findViewById(R.id.ivDarkModeIcon);
        SharedPreferences themePrefs = getSharedPreferences("freshcart_theme", MODE_PRIVATE);
        boolean isDark = themePrefs.getBoolean("dark_mode", false);
        updateDarkModeIcon(ivDarkModeIcon, null, isDark);

        if (btnDarkModeToggle != null) {
            btnDarkModeToggle.setOnClickListener(v -> {
                boolean currentlyDark = themePrefs.getBoolean("dark_mode", false);
                boolean newDark = !currentlyDark;

                int scrollY = 0;
                androidx.core.widget.NestedScrollView sv = findViewById(R.id.svHomeContent);
                if (sv != null) {
                    scrollY = sv.getScrollY();
                }

                themePrefs.edit()
                    .putBoolean("dark_mode", newDark)
                    .putInt("last_active_tab", currentActiveTab)
                    .putInt("last_scroll_y", scrollY)
                    .apply();
                getIntent().putExtra("open_tab", currentActiveTab);

                overridePendingTransition(0, 0);
                AppCompatDelegate.setDefaultNightMode(
                    newDark ? AppCompatDelegate.MODE_NIGHT_YES : AppCompatDelegate.MODE_NIGHT_NO
                );
                updateDarkModeIcon(ivDarkModeIcon, null, newDark);
                Toast.makeText(this,
                    newDark ? "Dark mode enabled" : "Light mode enabled",
                    Toast.LENGTH_SHORT).show();
            });
        }

        // Notification Button with Realtime DB + Firestore badge count
        View btnHeaderNotification = findViewById(R.id.btnHeaderNotification);
        TextView tvNotificationBadge = findViewById(R.id.tvNotificationBadge);
        if (btnHeaderNotification != null) {
            btnHeaderNotification.setVisibility(View.VISIBLE);
            btnHeaderNotification.setOnClickListener(v -> {
                Intent intent = new Intent(HomeActivity.this, com.example.freshcart.ui.notifications.KotlinNotificationsActivity.class);
                startActivity(intent);
            });
            // Load unread count
            loadNotificationBadge(tvNotificationBadge);
        }

        // Location Button
        View llLocationPill = findViewById(R.id.llLocationPill);
        if (llLocationPill != null) {
            llLocationPill.setOnClickListener(v -> autoDetectLocation());
        }
    }

    private void renderPushPromoBanner(View cardPromoBanner, TextView tvPromoTag, TextView tvPromoTitle, ImageView ivPromoImage) {
        if (cardPromoBanner == null) return;

        if (!isPushPromoMasterEnabled || latestActivePromoDoc == null) {
            cardPromoBanner.setVisibility(View.GONE);
            return;
        }

        String title = latestActivePromoDoc.getString("title");
        String message = latestActivePromoDoc.getString("message");
        String imageUrl = latestActivePromoDoc.getString("imageUrl");

        if (tvPromoTag != null) {
            if (title != null && !title.trim().isEmpty()) {
                String cleanTag = title.trim();
                if (!cleanTag.startsWith("⭐") && !cleanTag.startsWith("🔥") && !cleanTag.startsWith("✨")) {
                    cleanTag = "⭐ " + cleanTag.toUpperCase();
                }
                tvPromoTag.setText(cleanTag);
                tvPromoTag.setVisibility(View.VISIBLE);
            } else {
                tvPromoTag.setVisibility(View.GONE);
            }
        }

        if (tvPromoTitle != null) {
            if (message != null && !message.trim().isEmpty()) {
                tvPromoTitle.setText(message.trim());
            } else if (title != null && !title.trim().isEmpty()) {
                tvPromoTitle.setText(title.trim());
            } else {
                tvPromoTitle.setText("Special Discount");
            }
        }

        if (ivPromoImage != null) {
            if (imageUrl != null && !imageUrl.trim().isEmpty()) {
                com.bumptech.glide.Glide.with(this)
                    .load(imageUrl.trim())
                    .placeholder(R.drawable.fruit_category)
                    .error(R.drawable.fruit_category)
                    .into(ivPromoImage);
            } else {
                ivPromoImage.setImageResource(R.drawable.fruit_category);
            }
        }

        cardPromoBanner.setVisibility(View.VISIBLE);
    }

    private void updateDarkModeIcon(ImageView iv, android.widget.TextView tv, boolean isDark) {
        if (iv != null) {
            iv.setImageResource(isDark ? R.drawable.ic_light_mode : R.drawable.ic_dark_mode);
            iv.setAlpha(isDark ? 1.0f : 0.8f);
        }
        if (tv != null) {
            tv.setText(isDark ? "Light Mode" : "Dark Mode");
        }
    }

    private void updateNotificationBadge() {
        TextView tvNotificationBadge = findViewById(R.id.tvNotificationBadge);
        if (tvNotificationBadge != null) {
            loadNotificationBadge(tvNotificationBadge);
        }
    }

    private void loadNotificationBadge(TextView badge) {
        if (badge == null) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        SessionManager sm = new SessionManager(this);
        String uid = user != null ? user.getUid() : sm.getFirebaseUid();

        if (uid == null || uid.isEmpty()) {
            badge.setVisibility(View.GONE);
            return;
        }

        // Check Realtime DB unread count
        com.google.firebase.database.FirebaseDatabase.getInstance().getReference("notifications").child(uid)
            .addListenerForSingleValueEvent(new com.google.firebase.database.ValueEventListener() {
                @Override
                public void onDataChange(com.google.firebase.database.DataSnapshot snapshot) {
                    int rtdbUnread = 0;
                    for (com.google.firebase.database.DataSnapshot child : snapshot.getChildren()) {
                        Boolean read = child.child("read").getValue(Boolean.class);
                        if (read == null || !read) {
                            rtdbUnread++;
                        }
                    }

                    final int finalRtdbUnread = rtdbUnread;
                    // Also check Firestore unread count
                    FirebaseFirestore.getInstance()
                        .collection("notifications")
                        .whereEqualTo("userId", uid)
                        .whereEqualTo("read", false)
                        .get()
                        .addOnSuccessListener(snap -> {
                            int totalCount = finalRtdbUnread + snap.size();
                            if (totalCount > 0) {
                                badge.setVisibility(View.VISIBLE);
                                badge.setText(totalCount > 9 ? "9+" : String.valueOf(totalCount));
                            } else {
                                badge.setVisibility(View.GONE);
                            }
                        })
                        .addOnFailureListener(e -> {
                            if (finalRtdbUnread > 0) {
                                badge.setVisibility(View.VISIBLE);
                                badge.setText(finalRtdbUnread > 9 ? "9+" : String.valueOf(finalRtdbUnread));
                            } else {
                                badge.setVisibility(View.GONE);
                            }
                        });
                }

                @Override
                public void onCancelled(com.google.firebase.database.DatabaseError error) {
                    badge.setVisibility(View.GONE);
                }
            });
    }

    private void autoDetectLocation() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    LOCATION_PERMISSION_REQUEST_CODE);
            return;
        }

        if (fusedLocationClient == null) {
            fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        }

        Toast.makeText(this, "Detecting location...", Toast.LENGTH_SHORT).show();

        fusedLocationClient.getLastLocation().addOnSuccessListener(this, location -> {
            if (location != null) {
                try {
                    Geocoder geocoder = new Geocoder(HomeActivity.this, Locale.getDefault());
                    List<Address> addresses = geocoder.getFromLocation(location.getLatitude(), location.getLongitude(), 1);
                    if (addresses != null && !addresses.isEmpty()) {
                        String city = addresses.get(0).getLocality();
                        if (city == null || city.isEmpty()) {
                            city = addresses.get(0).getSubAdminArea();
                        }
                        if (city == null || city.isEmpty()) {
                            city = "Unknown Location";
                        }

                        String fullAddress = addresses.get(0).getAddressLine(0);
                        if (fullAddress == null || fullAddress.isEmpty()) {
                            fullAddress = city + (addresses.get(0).getAdminArea() != null ? ", " + addresses.get(0).getAdminArea() : "");
                        }

                        TextView tvDeliveryLocation = findViewById(R.id.tvDeliveryLocation);
                        if (tvDeliveryLocation != null) {
                            tvDeliveryLocation.setText("Home - " + city);
                        }
                        Toast.makeText(this, "Location set to " + city, Toast.LENGTH_SHORT).show();
                        
                        getSharedPreferences("freshcart_prefs", MODE_PRIVATE)
                                .edit()
                                .putString("delivery_city", city)
                                .putString("delivery_address", fullAddress)
                                .apply();

                        // Sync real location to Firestore users document for Support app visibility
                        String currentUid = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() != null
                                ? com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser().getUid()
                                : new com.example.freshcart.utils.SessionManager(HomeActivity.this).getFirebaseUid();

                        if (currentUid != null && !currentUid.isEmpty()) {
                            java.util.Map<String, Object> locUpdates = new java.util.HashMap<>();
                            locUpdates.put("city", city);
                            locUpdates.put("delivery_city", city);
                            locUpdates.put("location", fullAddress);
                            locUpdates.put("latitude", location.getLatitude());
                            locUpdates.put("longitude", location.getLongitude());
                            locUpdates.put("currentLocation", new com.google.firebase.firestore.GeoPoint(location.getLatitude(), location.getLongitude()));
                            locUpdates.put("lastLocationUpdate", System.currentTimeMillis());

                            com.google.firebase.firestore.FirebaseFirestore.getInstance()
                                    .collection("users").document(currentUid)
                                    .set(locUpdates, com.google.firebase.firestore.SetOptions.merge());
                        }
                    } else {
                        Toast.makeText(this, "Unable to find city name", Toast.LENGTH_SHORT).show();
                    }
                } catch (IOException e) {
                    e.printStackTrace();
                    Toast.makeText(this, "Failed to get location address", Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(this, "Please ensure location services are enabled", Toast.LENGTH_LONG).show();
            }
        }).addOnFailureListener(e -> {
            Toast.makeText(this, "Error getting location", Toast.LENGTH_SHORT).show();
        });
    }

    private static final int NOTIFICATION_PERMISSION_REQUEST_CODE = 1002;

    private void initPushNotifications() {
        // Request POST_NOTIFICATIONS runtime permission on Android 13+ (API 33+)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION_REQUEST_CODE);
            }
        }

        // Start background realtime notification listener & service
        try {
            com.example.freshcart.utils.FreshCartNotificationManager.INSTANCE.startRealtimeOrderListener(this);
            Intent serviceIntent = new Intent(this, com.example.freshcart.services.NotificationListenerService.class);
            startService(serviceIntent);
        } catch (Exception ignored) {}

        // Subscribe to Cloud FCM topics
        try {
            com.google.firebase.messaging.FirebaseMessaging.getInstance().subscribeToTopic("freshcart_global");
            com.google.firebase.messaging.FirebaseMessaging.getInstance().subscribeToTopic("freshcart_promos");
            com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> {
                com.google.firebase.auth.FirebaseUser u = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
                if (u != null && token != null) {
                    com.google.firebase.firestore.FirebaseFirestore.getInstance()
                            .collection("users").document(u.getUid())
                            .update("fcmToken", token, "lastTokenUpdate", System.currentTimeMillis());
                }
            });
        } catch (Exception ignored) {}
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                autoDetectLocation();
            } else {
                Toast.makeText(this, "Location permission denied", Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == NOTIFICATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                try {
                    com.example.freshcart.utils.FreshCartNotificationManager.INSTANCE.startRealtimeOrderListener(this);
                } catch (Exception ignored) {}
            }
        }
    }

    private boolean isCarouselRunning = false;
    private long currentCarouselInterval = 3000;
    private int currentCarouselCount = 0;

    private void pauseCarousel() {
        if (carouselHandler != null && carouselRunnable != null) {
            carouselHandler.removeCallbacks(carouselRunnable);
            isCarouselRunning = false;
        }
    }

    private void resumeCarousel() {
        if (vpHomeCarousel != null && currentCarouselCount > 0 && !isCarouselRunning) {
            startCarouselAutoCycle(vpHomeCarousel, currentCarouselCount, currentCarouselInterval);
        }
    }

    private void startCarouselAutoCycle(androidx.viewpager2.widget.ViewPager2 viewPager, int count, long interval) {
        currentCarouselCount = count;
        currentCarouselInterval = interval;
        if (carouselHandler != null && carouselRunnable != null) {
            carouselHandler.removeCallbacks(carouselRunnable);
        }
        carouselHandler = new android.os.Handler(android.os.Looper.getMainLooper());
        carouselRunnable = new Runnable() {
            @Override
            public void run() {
                if (viewPager != null && count > 0 && currentActiveTab == 0) {
                    int nextItem = (viewPager.getCurrentItem() + 1) % count;
                    viewPager.setCurrentItem(nextItem, true);
                    carouselHandler.postDelayed(this, interval);
                }
            }
        };
        carouselHandler.postDelayed(carouselRunnable, interval);
        isCarouselRunning = true;
    }

    private void setupHomeFeaturedProducts() {
        RecyclerView rvHomeFeaturedProducts = findViewById(R.id.rvHomeFeaturedProducts);
        if (rvHomeFeaturedProducts != null) {
            rvHomeFeaturedProducts.setLayoutManager(new androidx.recyclerview.widget.GridLayoutManager(this, 2));
            rvHomeFeaturedProducts.setNestedScrollingEnabled(false);

            productsListener = ProductRepository.listenToLiveProducts(products -> {
                if (products != null && !products.isEmpty()) {
                    rawMasterProducts.clear();
                    rawMasterProducts.addAll(products);

                    java.util.List<Product> curated8 = curateFeaturedProducts(rawMasterProducts, currentHomeFilterPill);

                    if (featuredAdapter == null) {
                        featuredAdapter = new com.example.freshcart.adapters.CatalogAdapter(curated8, new com.example.freshcart.adapters.CatalogAdapter.CatalogInteractionListener() {
                            @Override
                            public void onProductClick(Product selectedProduct) {
                                Intent intent = new Intent(HomeActivity.this, com.example.freshcart.ui.catalog.KotlinProductDetailsActivity.class);
                                intent.putExtra("product", selectedProduct);
                                startActivity(intent);
                            }
                            @Override
                            public void onAddClick(Product selectedProduct) {
                                CartManager.addToCart(HomeActivity.this, selectedProduct);
                                Toast.makeText(HomeActivity.this, selectedProduct.getName() + " added to cart!", Toast.LENGTH_SHORT).show();
                            }
                            @Override
                            public void onWishlistClick(Product selectedProduct) {
                                handleWishlistToggle(selectedProduct);
                            }
                        });
                        featuredAdapter.setWishlistProductIds(currentWishlist);
                        rvHomeFeaturedProducts.setAdapter(featuredAdapter);
                    } else {
                        featuredAdapter.updateProducts(curated8);
                        featuredAdapter.setWishlistProductIds(currentWishlist);
                    }
                }
            });
        }
    }

    private java.util.List<Product> curateFeaturedProducts(java.util.List<Product> allProducts, String filterPill) {
        if (allProducts == null || allProducts.isEmpty()) {
            return new java.util.ArrayList<>();
        }

        // 1. Filter by home filter pill if active
        java.util.List<Product> candidatePool = new java.util.ArrayList<>();
        for (Product p : allProducts) {
            if (p == null) continue;
            if ("Organic".equalsIgnoreCase(filterPill)) {
                if (p.isOrganic() || (p.getCategory() != null && p.getCategory().toLowerCase().contains("organic")) || (p.getName() != null && p.getName().toLowerCase().contains("organic"))) {
                    candidatePool.add(p);
                }
            } else if ("Under100".equalsIgnoreCase(filterPill)) {
                if (p.getPrice() <= 100.0) {
                    candidatePool.add(p);
                }
            } else if ("FreshlyPicked".equalsIgnoreCase(filterPill)) {
                String cat = p.getCategory() != null ? p.getCategory().toLowerCase() : "";
                if (cat.contains("fruit") || cat.contains("veg") || cat.contains("herb")) {
                    candidatePool.add(p);
                }
            } else if ("Local".equalsIgnoreCase(filterPill)) {
                String brand = p.getBrand() != null ? p.getBrand().toLowerCase() : "";
                if (brand.contains("local") || brand.contains("farm") || brand.contains("fresh")) {
                    candidatePool.add(p);
                } else {
                    candidatePool.add(p);
                }
            } else {
                candidatePool.add(p);
            }
        }
        if (candidatePool.isEmpty()) {
            candidatePool.addAll(allProducts);
        }

        // 2. Discover user interests from current cart & wishlist
        java.util.Set<String> affinityKeywords = new java.util.HashSet<>();
        try {
            java.util.List<CartItem> cartItems = CartManager.getCartItems(this, false);
            if (cartItems != null) {
                for (CartItem ci : cartItems) {
                    if (ci.getProduct() != null) {
                        if (ci.getProduct().getCategory() != null) {
                            affinityKeywords.add(ci.getProduct().getCategory().toLowerCase().trim());
                        }
                        if (ci.getProduct().getName() != null) {
                            for (String part : ci.getProduct().getName().toLowerCase().split("\\s+")) {
                                if (part.length() > 3) affinityKeywords.add(part);
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        for (String wishId : currentWishlist) {
            for (Product p : allProducts) {
                if (p.getProductId() != null && p.getProductId().equals(wishId)) {
                    if (p.getCategory() != null) affinityKeywords.add(p.getCategory().toLowerCase().trim());
                }
            }
        }

        // 3. Separate candidate items into affinity-boosted vs diverse discovery items
        java.util.List<Product> affinityList = new java.util.ArrayList<>();
        java.util.List<Product> discoveryList = new java.util.ArrayList<>();

        for (Product p : candidatePool) {
            String pCat = p.getCategory() != null ? p.getCategory().toLowerCase() : "";
            String pName = p.getName() != null ? p.getName().toLowerCase() : "";
            boolean hasAffinity = false;
            for (String kw : affinityKeywords) {
                if (pCat.contains(kw) || pName.contains(kw)) {
                    hasAffinity = true;
                    break;
                }
            }
            if (hasAffinity) {
                affinityList.add(p);
            } else {
                discoveryList.add(p);
            }
        }

        // 4. Stable session shuffle (seed changes every 30 minutes to prevent flickering)
        long sessionSeed = System.currentTimeMillis() / (1000 * 60 * 30);
        java.util.Collections.shuffle(affinityList, new java.util.Random(sessionSeed));
        java.util.Collections.shuffle(discoveryList, new java.util.Random(sessionSeed + 7));

        java.util.List<Product> curated = new java.util.ArrayList<>();
        java.util.Set<String> selectedIds = new java.util.HashSet<>();
        java.util.Map<String, Integer> catCounts = new java.util.HashMap<>();

        // Take up to 4 items from user affinity list (max 2 per category)
        for (Product p : affinityList) {
            if (curated.size() >= 4) break;
            String cat = p.getCategory() != null ? p.getCategory().trim().toLowerCase() : "other";
            int count = catCounts.containsKey(cat) ? catCounts.get(cat) : 0;
            if (count < 2 && !selectedIds.contains(p.getProductId())) {
                curated.add(p);
                selectedIds.add(p.getProductId());
                catCounts.put(cat, count + 1);
            }
        }

        // Fill remaining slots (up to 8 total) from discovery items
        for (Product p : discoveryList) {
            if (curated.size() >= 8) break;
            String cat = p.getCategory() != null ? p.getCategory().trim().toLowerCase() : "other";
            int count = catCounts.containsKey(cat) ? catCounts.get(cat) : 0;
            if (count < 2 && !selectedIds.contains(p.getProductId())) {
                curated.add(p);
                selectedIds.add(p.getProductId());
                catCounts.put(cat, count + 1);
            }
        }

        // If still under 8 items (due to strict category limits), fill with remaining candidates
        if (curated.size() < 8) {
            for (Product p : candidatePool) {
                if (curated.size() >= 8) break;
                if (!selectedIds.contains(p.getProductId())) {
                    curated.add(p);
                    selectedIds.add(p.getProductId());
                }
            }
        }

        return curated;
    }

    private void loadWishlist() {
        WishlistManager.init(this);
        currentWishlist.clear();
        currentWishlist.addAll(WishlistManager.getWishlistIds(this));
        if (featuredAdapter != null) {
            featuredAdapter.setWishlistProductIds(currentWishlist);
        }
    }
    
    private void handleWishlistToggle(Product product) {
        if (product == null) return;
        String productId = product.getProductId() != null ? product.getProductId() : product.getId();
        if (productId == null || productId.isEmpty()) return;

        boolean willBeWishlisted = !WishlistManager.isWishlisted(this, productId);
        WishlistManager.toggleWishlist(this, productId, success -> null);

        if (willBeWishlisted) {
            if (!currentWishlist.contains(productId)) currentWishlist.add(productId);
            Toast.makeText(this, product.getName() + " added to wishlist!", Toast.LENGTH_SHORT).show();
        } else {
            currentWishlist.remove(productId);
            Toast.makeText(this, "Removed from wishlist", Toast.LENGTH_SHORT).show();
        }

        if (featuredAdapter != null) {
            featuredAdapter.setWishlistProductIds(currentWishlist);
        }
    }

    private void initializeProfileTab() {
        if (containerTabProfile != null) {
            if (profileTabManager == null) {
                profileTabManager = new com.example.freshcart.ui.profile.ProfileTabManager(containerTabProfile, this);
            }
            profileTabManager.setupIfNeeded(this::switchTab);
        }
    }

    private void loadProfileData() {
        if (containerTabProfile != null) {
            if (profileTabManager == null) {
                profileTabManager = new com.example.freshcart.ui.profile.ProfileTabManager(containerTabProfile, this);
            }
            profileTabManager.setupIfNeeded(this::switchTab);
        }
    }

    private void updateNavUI(int tabIndex) {
        if (universalBottomNavManager != null) {
            universalBottomNavManager.updateActiveTab(tabIndex, new SessionManager(this).getUserRole());
        }
    }

    public void switchTab(int tabIndex) {
        SessionManager session = new SessionManager(this);
        String role = session.getUserRole();
        if (role == null || role.isEmpty()) role = "CUSTOMER";

        // Security check: Only restrict management tabs that normal customers cannot access (vendor/delivery management)
        // or delivery cannot access vendor and vice-versa.
        // Shopping tabs (0=Home, 1=Categories, 2=Cart, 3=Orders, 4=Profile) are ALWAYS allowed for all roles!
        if ("CUSTOMER".equalsIgnoreCase(role)) {
            if (tabIndex >= 10 && tabIndex != 13 && tabIndex != 22) {
                tabIndex = 0;
            }
        } else if ("DELIVERY".equalsIgnoreCase(role) || "DRIVER".equalsIgnoreCase(role)) {
            if (tabIndex >= 10 && tabIndex < 20) {
                // Delivery partner attempting to access vendor tabs
                tabIndex = 20;
            }
        } else if ("VENDOR".equalsIgnoreCase(role)) {
            if (tabIndex >= 20 && tabIndex <= 22) {
                // Vendor attempting to access delivery tabs
                tabIndex = 10;
            }
        }

        this.currentActiveTab = tabIndex;
        getSharedPreferences("freshcart_theme", MODE_PRIVATE)
            .edit().putInt("last_active_tab_" + session.getUserId(), tabIndex).apply();

        showContainer(containerTabHome,       tabIndex == 0);
        showContainer(containerTabCategories, tabIndex == 1);
        showContainer(containerTabCart,       tabIndex == 2);
        showContainer(containerTabOrders,     tabIndex == 3);
        showContainer(containerTabProfile,    tabIndex == 4 || tabIndex == 13 || tabIndex == 22); // Reused for vendor/delivery
        
        showContainer(containerTabVendorDashboard, tabIndex == 10);
        showContainer(containerTabVendorOrders,    tabIndex == 11);
        showContainer(containerTabVendorInventory, tabIndex == 12);
        
        showContainer(containerTabDeliveryDashboard, tabIndex == 20);
        showContainer(containerTabDeliveryOrders,    tabIndex == 21);

        if (tabIndex == 0) {
            resumeCarousel();
        } else {
            pauseCarousel();
        }

        if (tabIndex == 1) setupCategoriesTab();
        else if (tabIndex == 2) setupCartTab();
        else if (tabIndex == 3) setupOrdersTab();
        else if (tabIndex == 4 || tabIndex == 13 || tabIndex == 22) loadProfileData();
        else if (tabIndex == 10) setupVendorDashboard();
        else if (tabIndex == 11) setupVendorOrders();
        else if (tabIndex == 12) setupVendorInventory();
        else if (tabIndex == 20) setupDeliveryDashboard();
        else if (tabIndex == 21) setupDeliveryOrders();
        
        updateNavUI(tabIndex);
        updateCartBadge();
    }
    
    private void setupVendorDashboard() {
        if (containerTabVendorDashboard != null) {
            if (vendorDashboardManager == null) {
                vendorDashboardManager = new com.example.freshcart.ui.vendor.VendorDashboardManager(containerTabVendorDashboard, this);
            }
            vendorDashboardManager.setupIfNeeded();
        }
    }
    
    private void setupVendorOrders() {
        if (containerTabVendorOrders != null) {
            if (vendorOrdersTabManager == null) {
                vendorOrdersTabManager = new com.example.freshcart.ui.vendor.VendorOrdersTabManager(containerTabVendorOrders, this);
            }
            vendorOrdersTabManager.setupIfNeeded();
        }
    }

    private void setupVendorInventory() {
        if (containerTabVendorInventory != null) {
            if (vendorInventoryTabManager == null) {
                vendorInventoryTabManager = new com.example.freshcart.ui.vendor.VendorInventoryTabManager(containerTabVendorInventory, this);
            }
            vendorInventoryTabManager.setupIfNeeded();
        }
    }

    private void setupDeliveryDashboard() {
        if (containerTabDeliveryDashboard != null) {
            if (deliveryDashboardManager == null) {
                deliveryDashboardManager = new com.example.freshcart.ui.delivery.DeliveryDashboardManager(containerTabDeliveryDashboard, this);
            }
            deliveryDashboardManager.setupIfNeeded();
        }
    }
    
    private void setupDeliveryOrders() {
        if (containerTabDeliveryOrders != null) {
            if (deliveryOrdersTabManager == null) {
                deliveryOrdersTabManager = new com.example.freshcart.ui.delivery.DeliveryOrdersTabManager(containerTabDeliveryOrders, this);
            }
            deliveryOrdersTabManager.setupIfNeeded(() -> { switchTab(20); return kotlin.Unit.INSTANCE; });
        }
    }

    private void showContainer(View view, boolean show) {
        if (view == null) return;
        if (show) {
            view.setVisibility(View.VISIBLE);
            view.setAlpha(1.0f);
            view.bringToFront();
        } else {
            view.setVisibility(View.GONE);
        }
    }

    private void setupCategoriesTab() {
        if (containerTabCategories != null) {
            if (categoriesTabManager == null) {
                categoriesTabManager = new com.example.freshcart.ui.catalog.CategoriesTabManager(containerTabCategories, this);
            }
            categoriesTabManager.setupIfNeeded();
        }
    }

    private void setupCartTab() {
        if (containerTabCart != null) {
            if (cartTabManager == null) {
                cartTabManager = new com.example.freshcart.ui.cart.CartTabManager(containerTabCart, this);
            }
            cartTabManager.setupIfNeeded();
        }
    }

    private void setupOrdersTab() {
        RecyclerView rvOrderHistory      = findViewById(R.id.rvOrderHistory);
        TextView txtOrderHistoryEmpty    = findViewById(R.id.txtOrderHistoryEmpty);
        ImageView btnOrderHistoryBack    = findViewById(R.id.btnOrderHistoryBack);

        if (btnOrderHistoryBack != null) btnOrderHistoryBack.setOnClickListener(v -> switchTab(0));
        if (rvOrderHistory == null) return;
        rvOrderHistory.setLayoutManager(new LinearLayoutManager(this));

        View btnOrderSignIn = findViewById(R.id.btnOrderSignIn);
        if (btnOrderSignIn != null) {
            boolean isLoggedIn = FirebaseManager.getInstance().isLoggedIn();
            btnOrderSignIn.setVisibility(isLoggedIn ? View.GONE : View.VISIBLE);
            btnOrderSignIn.setOnClickListener(v -> {
                startActivity(new Intent(this, LoginActivity.class));
            });
        }

        SessionManager session = new SessionManager(this);
        String uid = session.getFirebaseUid();
        if (uid.isEmpty()) uid = FirebaseManager.getInstance().getCurrentUid();

        if (uid != null && !uid.isEmpty()) {
            OrderRepository.getUserOrders(uid, orders -> {
                if (orders != null && !orders.isEmpty()) {
                    currentCustomerOrders.clear();
                    currentCustomerOrders.addAll(orders);
                    if (txtOrderHistoryEmpty != null) txtOrderHistoryEmpty.setVisibility(View.GONE);
                    rvOrderHistory.setVisibility(View.VISIBLE);
                    
                    if (customerOrdersAdapter == null) {
                        customerOrdersAdapter = new OrderHistoryAdapter(currentCustomerOrders, order -> {
                            Intent intent = new Intent(this, com.example.freshcart.ui.order.KotlinOrderTrackingActivity.class);
                            intent.putExtra("orderId", order.getOrderId());
                            startActivity(intent);
                        });
                        rvOrderHistory.setAdapter(customerOrdersAdapter);
                    } else {
                        customerOrdersAdapter.setOrderList(currentCustomerOrders);
                    }
                } else {
                    if (txtOrderHistoryEmpty != null) txtOrderHistoryEmpty.setVisibility(View.VISIBLE);
                    rvOrderHistory.setVisibility(View.GONE);
                }
            });
        }
        
        View btnSortCustomerOrders = findViewById(R.id.btnSortCustomerOrders);
        if (btnSortCustomerOrders != null) {
            btnSortCustomerOrders.setOnClickListener(v -> {
                android.widget.PopupMenu popup = new android.widget.PopupMenu(this, v);
                popup.getMenu().add(0, 1, 0, "Date: Newest First");
                popup.getMenu().add(0, 2, 0, "Date: Oldest First");
                popup.getMenu().add(0, 3, 0, "Price: High to Low");
                popup.getMenu().add(0, 4, 0, "Price: Low to High");
                popup.setOnMenuItemClickListener(item -> {
                    if (currentCustomerOrders.isEmpty()) return true;
                    switch (item.getItemId()) {
                        case 1:
                            java.util.Collections.sort(currentCustomerOrders, (o1, o2) -> Long.compare(o2.getTimestampPlaced(), o1.getTimestampPlaced()));
                            break;
                        case 2:
                            java.util.Collections.sort(currentCustomerOrders, (o1, o2) -> Long.compare(o1.getTimestampPlaced(), o2.getTimestampPlaced()));
                            break;
                        case 3:
                            java.util.Collections.sort(currentCustomerOrders, (o1, o2) -> Double.compare(o2.getTotalAmount(), o1.getTotalAmount()));
                            break;
                        case 4:
                            java.util.Collections.sort(currentCustomerOrders, (o1, o2) -> Double.compare(o1.getTotalAmount(), o2.getTotalAmount()));
                            break;
                    }
                    if (customerOrdersAdapter != null) customerOrdersAdapter.setOrderList(currentCustomerOrders);
                    return true;
                });
                popup.show();
            });
        }
    }

    private void setupHomeListeners() {
        if (ivVoice != null) {
            ivVoice.setOnClickListener(v -> {
                Intent voiceIntent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                voiceIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                voiceIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault());
                voiceIntent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a product name...");
                try {
                    startActivityForResult(voiceIntent, VOICE_REQUEST_CODE);
                } catch (Exception e) {
                    Toast.makeText(this, "Voice search not available on this device", Toast.LENGTH_SHORT).show();
                }
            });
        }

        if (etHomeSearch != null) {
            etHomeSearch.setFocusable(false);
            etHomeSearch.setOnClickListener(v -> {
                Intent searchIntent = new Intent(HomeActivity.this, CatalogActivity.class);
                searchIntent.putExtra("category", "All");
                startActivity(searchIntent);
            });
        }
    }

    private void loadFeaturedProduct() {
        ProductRepository.fetchAllProducts(products -> {
            if (products != null && !products.isEmpty()) {
                featuredProduct = products.get(0);
            }
        });
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VOICE_REQUEST_CODE && resultCode == RESULT_OK && data != null) {
            ArrayList<String> results = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) {
                String spokenText = results.get(0);
                Intent intent = new Intent(HomeActivity.this, CatalogActivity.class);
                intent.putExtra("search", spokenText);
                startActivity(intent);
            }
        }
    }

    private int getCategoryFallback(String category) {
        if (category == null) return R.drawable.apple;
        String c = category.toLowerCase();
        if (c.contains("fruit")) return R.drawable.fruit_category;
        if (c.contains("vegetable") || c.contains("veggie")) return R.drawable.vegetable_category;
        if (c.contains("dairy")) return R.drawable.dairy_category;
        return R.drawable.apple;
    }

    public void updateCartBadge() {
        if (cartBadgeListener == null) {
            cartBadgeListener = com.example.freshcart.utils.FirebaseCartManager.setupCartBadge(this, R.id.tvBottomCartBadge);
        }
    }

    private void updateElitePassButtonVisibility() {
        int loyaltyPillId = getResources().getIdentifier("llLoyaltyPointsPill", "id", getPackageName());
        View llLoyaltyPointsPill = loyaltyPillId != 0 ? findViewById(loyaltyPillId) : null;
        if (llLoyaltyPointsPill == null) return;

        llLoyaltyPointsPill.setOnClickListener(v -> {
            startActivity(new Intent(HomeActivity.this, com.example.freshcart.ui.profile.KotlinVipSubscriptionActivity.class));
        });

        SessionManager session = new SessionManager(this);
        boolean isElite = session.isElite();

        // Check active session first for instant UI response
        llLoyaltyPointsPill.setVisibility(isElite ? View.GONE : View.VISIBLE);

        // Also verify with Firestore asynchronously if user is signed in
        com.google.firebase.auth.FirebaseUser currentUser = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            String uid = currentUser.getUid();
            UserRepository.getUserDocument(uid, user -> {
                if (user != null) {
                    boolean activeElite = user.isEliteSubscription() && 
                        (user.getSubscriptionExpiry() == 0 || user.getSubscriptionExpiry() > System.currentTimeMillis());
                    session.setElite(activeElite);
                    llLoyaltyPointsPill.setVisibility(activeElite ? View.GONE : View.VISIBLE);
                } else {
                    session.setElite(false);
                    llLoyaltyPointsPill.setVisibility(View.VISIBLE);
                }
            }, null);
        } else {
            session.setElite(false);
            llLoyaltyPointsPill.setVisibility(View.VISIBLE);
        }
    }
}
