package com.example.freshcart.activities;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.freshcart.R;
import com.example.freshcart.adapters.CatalogAdapter;
import com.example.freshcart.firebase.ProductRepository;
import com.example.freshcart.firebase.UserRepository;
import com.example.freshcart.models.Product;
import com.example.freshcart.utils.CartManager;
import com.example.freshcart.utils.WishlistManager;
import com.google.firebase.auth.FirebaseAuth;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import android.widget.HorizontalScrollView;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

public class CatalogActivity extends AppCompatActivity implements CatalogAdapter.CatalogInteractionListener {

    private View btnCatalogBack, btnVoiceSearch, btnFilter;
    private EditText etCatalogSearch;
    private ChipGroup chipGroupCategories;
    private RecyclerView rvCatalogGrid;
    private View layoutCatalogEmpty;

    private List<Product> masterList = new ArrayList<>();
    private List<Product> filteredList = new ArrayList<>();
    private CatalogAdapter adapter;
    private String selectedCategory = "All";
    private String searchQuery = "";
    private boolean isFreshFilter = false;
    private String currentSort = "POPULARITY"; // "POPULARITY", "PRICE_LOW", "PRICE_HIGH", "DISCOUNT", "NAME"
    private boolean filterInStockOnly = false;
    private boolean filterDiscountOnly = false;
    private com.google.firebase.firestore.ListenerRegistration productsLiveListener;

    private static final List<String> STANDARD_CATEGORIES = Arrays.asList(
        "All",
        "Fruits",
        "Vegetables",
        "Dairy & Eggs",
        "Bakery & Bread",
        "Meat & Seafood",
        "Beverages",
        "Organic Finds",
        "Snacks & Munchies",
        "Grains & Rice",
        "Frozen Foods",
        "Canned & Jarred",
        "Fresh Herbs"
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_catalog);
        // Header cart button - navigate to unified cart tab
        View btnHeaderCart = findViewById(R.id.btnHeaderCart);
        if (btnHeaderCart != null) {
            btnHeaderCart.setOnClickListener(v -> com.example.freshcart.utils.NavigationUtils.openCartTab(this));
        }

        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            );
        }

        View root = findViewById(android.R.id.content);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            androidx.core.graphics.Insets systemBars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            View header = findViewById(R.id.layoutHeader);
            if (header != null) {
                float density = getResources().getDisplayMetrics().density;
                int p = (int)(12 * density);
                header.setPadding(p, systemBars.top + p, p, p);
            }
            return insets;
        });

        initializeViews();
        setupRecyclerView();
        setupListeners();
        setupBottomNavigation();
        handleIntentData();
        loadMasterList();
        com.example.freshcart.utils.BottomNavUtils.setupUniversalBottomNav(this, 1);
    }

    private com.google.firebase.firestore.ListenerRegistration cartBadgeListener;
    private com.google.firebase.firestore.ListenerRegistration cartBadgeListenerTop;

    @Override
    protected void onResume() {
        super.onResume();
        if (cartBadgeListener == null) {
            cartBadgeListener = com.example.freshcart.utils.FirebaseCartManager.setupCartBadge(this, R.id.tvBottomCartBadge);
        }
        if (cartBadgeListenerTop == null) {
            cartBadgeListenerTop = com.example.freshcart.utils.FirebaseCartManager.setupCartBadge(this, R.id.tvCatalogCartBadge);
        }
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cartBadgeListener != null) {
            cartBadgeListener.remove();
            cartBadgeListener = null;
        }
        if (cartBadgeListenerTop != null) {
            cartBadgeListenerTop.remove();
            cartBadgeListenerTop = null;
        }
        if (productsLiveListener != null) {
            productsLiveListener.remove();
            productsLiveListener = null;
        }
    }

    private void setupBottomNavigation() {
        com.example.freshcart.utils.BottomNavUtils.setupUniversalBottomNav(this, 1);
    }

    private void initializeViews() {
        btnCatalogBack = findViewById(R.id.btnCatalogBack);
        btnVoiceSearch = findViewById(R.id.btnVoiceSearch);
        btnFilter = findViewById(R.id.btnFilter);
        etCatalogSearch = findViewById(R.id.etCatalogSearch);
        chipGroupCategories = findViewById(R.id.chipGroupCategories);
        rvCatalogGrid = findViewById(R.id.rvCatalogGrid);
        layoutCatalogEmpty = findViewById(R.id.layoutCatalogEmpty);

        View btnEmptyResetAll = findViewById(R.id.btnEmptyResetAll);
        if (btnEmptyResetAll != null) {
            btnEmptyResetAll.setOnClickListener(v -> {
                selectedCategory = "All";
                etCatalogSearch.setText("");
                searchQuery = "";
                if (chipGroupCategories != null && chipGroupCategories.getChildCount() > 0) {
                    ((Chip) chipGroupCategories.getChildAt(0)).setChecked(true);
                }
                applyFiltering();
            });
        }
    }

    private void loadMasterList() {
        if (productsLiveListener != null) {
            productsLiveListener.remove();
        }
        productsLiveListener = ProductRepository.listenToLiveProducts(products -> {
            masterList.clear();
            if (products != null && !products.isEmpty()) {
                masterList.addAll(products);
            } else {
                loadLocalFallback();
            }
            populateCategoryChips();
            applyFiltering();
        });
    }

    private void loadLocalFallback() {
        try (com.example.freshcart.database.DatabaseHelper dbHelper = new com.example.freshcart.database.DatabaseHelper(this);
             android.database.Cursor cursor = dbHelper.getAllProducts()) {
            if (cursor != null) {
                while (cursor.moveToNext()) {
                    String id = String.valueOf(cursor.getInt(cursor.getColumnIndexOrThrow(com.example.freshcart.database.DatabaseHelper.COLUMN_ID)));
                    String name = cursor.getString(cursor.getColumnIndexOrThrow(com.example.freshcart.database.DatabaseHelper.COLUMN_NAME));
                    double price = cursor.getDouble(cursor.getColumnIndexOrThrow(com.example.freshcart.database.DatabaseHelper.COLUMN_PRICE));
                    String unit = cursor.getString(cursor.getColumnIndexOrThrow(com.example.freshcart.database.DatabaseHelper.COLUMN_UNIT));
                    String image = cursor.getString(cursor.getColumnIndexOrThrow(com.example.freshcart.database.DatabaseHelper.COLUMN_IMAGE));
                    int stock = cursor.getInt(cursor.getColumnIndexOrThrow(com.example.freshcart.database.DatabaseHelper.COLUMN_STOCK));

                    masterList.add(new Product(id, name, price, unit, image, stock > 0));
                }
            }
        } catch (Exception ignored) {}
    }

    private void setupRecyclerView() {
        rvCatalogGrid.setLayoutManager(new GridLayoutManager(this, 2));
        adapter = new CatalogAdapter(filteredList, this);
        rvCatalogGrid.setAdapter(adapter);
    }

    private void setupListeners() {
        btnCatalogBack.setOnClickListener(v -> finish());

        btnVoiceSearch.setOnClickListener(v -> showVoiceSearchDialog());

        btnFilter.setOnClickListener(v -> showSortAndFilterDialog());

        View btnHeaderCart = findViewById(R.id.btnHeaderCart);
        if (btnHeaderCart != null) {
            btnHeaderCart.setOnClickListener(v -> com.example.freshcart.utils.NavigationUtils.openCartTab(this));
        }

        etCatalogSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s.toString().trim();
                applyFiltering();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        populateCategoryChips();
    }

    private void populateCategoryChips() {
        if (chipGroupCategories == null) return;
        chipGroupCategories.setOnCheckedChangeListener(null);
        chipGroupCategories.removeAllViews();

        LinkedHashSet<String> categories = new LinkedHashSet<>(STANDARD_CATEGORIES);
        for (Product product : masterList) {
            if (product.getCategory() != null && !product.getCategory().trim().isEmpty()) {
                categories.add(product.getCategory().trim());
            }
        }
        if (selectedCategory != null && !selectedCategory.isEmpty() && !selectedCategory.equalsIgnoreCase("All")) {
            categories.add(selectedCategory);
        }

        Chip chipToSelect = null;
        for (String catName : categories) {
            Chip chip = new Chip(this);
            chip.setText(catName);
            chip.setCheckable(true);
            chip.setClickable(true);
            chip.setFocusable(true);
            chip.setChipBackgroundColor(ContextCompat.getColorStateList(this, R.color.selector_chip_bg));
            chip.setTextColor(ContextCompat.getColorStateList(this, R.color.selector_chip_text));
            chip.setChipStrokeColor(ContextCompat.getColorStateList(this, R.color.selector_chip_stroke));
            chip.setChipStrokeWidth(getResources().getDisplayMetrics().density * 1.0f);
            chip.setEnsureMinTouchTargetSize(false);

            chip.setOnClickListener(v -> {
                selectedCategory = catName;
                if (searchQuery != null && !searchQuery.isEmpty()) {
                    etCatalogSearch.setText("");
                    searchQuery = "";
                }
                applyFiltering();
            });

            chipGroupCategories.addView(chip);

            if (isCategoryAliasMatch(selectedCategory, catName)) {
                chipToSelect = chip;
            }
        }

        if (chipToSelect != null) {
            chipToSelect.setChecked(true);
            final Chip finalChip = chipToSelect;
            chipGroupCategories.post(() -> {
                HorizontalScrollView scroll = findViewById(R.id.horizontalChips);
                if (scroll != null) {
                    scroll.smoothScrollTo(finalChip.getLeft() - 40, 0);
                }
            });
        } else if (chipGroupCategories.getChildCount() > 0) {
            ((Chip) chipGroupCategories.getChildAt(0)).setChecked(true);
        }

        chipGroupCategories.setOnCheckedChangeListener((group, checkedId) -> {
            Chip selectedChip = group.findViewById(checkedId);
            if (selectedChip != null && selectedChip.isChecked()) {
                selectedCategory = selectedChip.getText().toString();
                if (searchQuery != null && !searchQuery.isEmpty()) {
                    etCatalogSearch.setText("");
                    searchQuery = "";
                }
                applyFiltering();
            }
        });
    }

    private void handleIntentData() {
        Intent intent = getIntent();
        if (intent != null) {
            String category = intent.getStringExtra("category");
            if (category != null && !category.trim().isEmpty()) {
                selectedCategory = category.trim();
            }

            String search = intent.getStringExtra("search");
            if (search != null) {
                etCatalogSearch.setText(search);
                searchQuery = search;
            }

            boolean triggerVoice = intent.getBooleanExtra("triggerVoice", false);
            if (triggerVoice) {
                new Handler().postDelayed(this::showVoiceSearchDialog, 500);
            }

            String filter = intent.getStringExtra("filter");
            if ("fresh".equalsIgnoreCase(filter)) {
                isFreshFilter = true;
            }
        }
    }

    private void applyFiltering() {
        filteredList.clear();
        boolean isSearching = searchQuery != null && !searchQuery.trim().isEmpty();

        for (Product product : masterList) {
            // 1. Category / Search Filter
            if (isSearching) {
                // UNIVERSAL SEARCH: searches across ALL categories and products from ANY active pill!
                if (!matchesSearchQuery(product, searchQuery)) {
                    continue;
                }
            } else {
                // When not searching, filter by the active category pill
                if (!isCategoryMatch(selectedCategory, product)) {
                    continue;
                }
            }

            // 2. In-Stock Filter
            if (filterInStockOnly && !product.isInStock()) {
                continue;
            }

            // 3. Discount / On Sale Filter
            if (filterDiscountOnly && !isProductDiscounted(product)) {
                continue;
            }

            filteredList.add(product);
        }

        // 4. Apply Sorting
        if ("PRICE_LOW".equals(currentSort)) {
            java.util.Collections.sort(filteredList, (a, b) -> Double.compare(a.getPrice(), b.getPrice()));
        } else if ("PRICE_HIGH".equals(currentSort)) {
            java.util.Collections.sort(filteredList, (a, b) -> Double.compare(b.getPrice(), a.getPrice()));
        } else if ("NAME".equals(currentSort)) {
            java.util.Collections.sort(filteredList, (a, b) -> {
                String na = a.getName() != null ? a.getName() : "";
                String nb = b.getName() != null ? b.getName() : "";
                return na.compareToIgnoreCase(nb);
            });
        } else if ("DISCOUNT".equals(currentSort)) {
            java.util.Collections.sort(filteredList, (a, b) -> Boolean.compare(!isProductDiscounted(a), !isProductDiscounted(b)));
        } else if (isFreshFilter) {
            java.util.Collections.reverse(filteredList);
        }

        if (adapter != null) {
            adapter.updateProducts(filteredList);
        }
        updateEmptyState();
    }

    private boolean isProductDiscounted(Product product) {
        if (product == null) return false;
        String name = product.getName() != null ? product.getName().toLowerCase() : "";
        String desc = product.getDescription() != null ? product.getDescription().toLowerCase() : "";
        return name.contains("off") || desc.contains("off") || desc.contains("deal") || desc.contains("sale") || desc.contains("save") || product.getPrice() < 80.0;
    }

    private boolean matchesSearchQuery(Product product, String query) {
        if (query == null || query.trim().isEmpty()) return true;
        if (product == null) return false;

        String q = query.toLowerCase().trim();
        String name = product.getName() != null ? product.getName().toLowerCase().trim() : "";
        String desc = product.getDescription() != null ? product.getDescription().toLowerCase().trim() : "";
        String cat = product.getCategory() != null ? product.getCategory().toLowerCase().trim() : "";
        String brand = product.getBrand() != null ? product.getBrand().toLowerCase().trim() : "";

        // 1. Direct substring matching
        if (name.contains(q) || desc.contains(q) || cat.contains(q) || brand.contains(q)) {
            return true;
        }

        // 2. Individual query words matching
        String[] qTokens = q.split("\\s+");
        boolean allTokensMatch = true;
        for (String token : qTokens) {
            if (token.isEmpty()) continue;
            if (!name.contains(token) && !desc.contains(token) && !cat.contains(token) && !brand.contains(token)) {
                allTokensMatch = false;
                break;
            }
        }
        if (allTokensMatch && qTokens.length > 0) return true;

        // 3. Typo-tolerant matching (e.g. carrat -> carrot, tamato -> tomato, potatos -> potato, garlicc -> garlic)
        String[] nameWords = name.split("[\\s,\\-_/]+");
        for (String qWord : qTokens) {
            if (qWord.length() < 3) continue;
            for (String nWord : nameWords) {
                if (nWord.length() < 3) continue;
                int maxDist = qWord.length() > 5 ? 2 : 1;
                if (levenshteinDistance(qWord, nWord) <= maxDist) {
                    return true;
                }
            }
        }

        return false;
    }

    private int levenshteinDistance(String a, String b) {
        int[] costs = new int[b.length() + 1];
        for (int j = 0; j < costs.length; j++) costs[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            costs[0] = i;
            int nw = i - 1;
            for (int j = 1; j <= b.length(); j++) {
                int cj = Math.min(1 + Math.min(costs[j], costs[j - 1]),
                        a.charAt(i - 1) == b.charAt(j - 1) ? nw : nw + 1);
                nw = costs[j];
                costs[j] = cj;
            }
        }
        return costs[b.length()];
    }

    private boolean isCategoryAliasMatch(String selected, String candidate) {
        if (selected == null || candidate == null) return false;
        if (selected.equalsIgnoreCase(candidate)) return true;
        String s = selected.toLowerCase().trim();
        String c = candidate.toLowerCase().trim();
        if (s.contains("fruit") && c.contains("fruit")) return true;
        if (s.contains("veg") && c.contains("veg")) return true;
        if (s.contains("dairy") && c.contains("dairy")) return true;
        if ((s.contains("baker") || s.contains("bread")) && (c.contains("baker") || c.contains("bread"))) return true;
        if ((s.contains("meat") || s.contains("seafood")) && (c.contains("meat") || c.contains("seafood"))) return true;
        if ((s.contains("beverage") || s.contains("drink")) && (c.contains("beverage") || c.contains("drink"))) return true;
        if (s.contains("organic") && c.contains("organic")) return true;
        if (s.contains("snack") && c.contains("snack")) return true;
        if ((s.contains("grain") || s.contains("rice") || s.contains("staple")) && (c.contains("grain") || c.contains("rice") || c.contains("staple"))) return true;
        if (s.contains("frozen") && c.contains("frozen")) return true;
        if ((s.contains("canned") || s.contains("jar")) && (c.contains("canned") || c.contains("jar"))) return true;
        if ((s.contains("herb") || s.contains("spice")) && (c.contains("herb") || c.contains("spice"))) return true;
        return false;
    }

    private boolean isCategoryMatch(String selectedCat, Product product) {
        if (selectedCat == null || selectedCat.trim().isEmpty() || selectedCat.equalsIgnoreCase("All")) return true;
        String pCat = product.getCategory() != null ? product.getCategory().toLowerCase().trim() : "";
        String pName = product.getName() != null ? product.getName().toLowerCase().trim() : "";
        String pDesc = product.getDescription() != null ? product.getDescription().toLowerCase().trim() : "";
        String combined = pCat + " " + pName + " " + pDesc;
        String sel = selectedCat.toLowerCase().trim();

        if (pCat.equalsIgnoreCase(sel) || isCategoryAliasMatch(sel, pCat)) return true;

        if (sel.contains("fruit")) {
            return containsWord(combined, "fruit", "fruits", "apple", "apples", "banana", "bananas", "orange", "oranges", "mango", "mangoes", "grape", "grapes", "berry", "berries", "strawberry", "blueberry", "lemon", "lemons", "lime", "watermelon", "papaya", "guava", "pomegranate", "kiwi", "pineapple", "avocado", "pear", "peach", "plum", "cherry");
        }
        if (sel.contains("veg")) {
            return containsWord(combined, "vegetable", "vegetables", "veggie", "veggies", "potato", "potatoes", "aloo", "tomato", "tomatoes", "tamatar", "onion", "onions", "pyaz", "carrot", "carrots", "gajar", "cabbage", "broccoli", "spinach", "palak", "garlic", "lahsun", "ginger", "adrak", "capsicum", "cucumber", "kheera", "brinjal", "baingan", "cauliflower", "beetroot", "gourd", "lauki", "karela", "radish", "mooli", "pea", "peas", "matar", "mushroom", "mushrooms", "bhindi", "okra", "lady finger", "chilli", "mirch");
        }
        if (sel.contains("dairy")) {
            return containsWord(combined, "dairy", "milk", "doodh", "egg", "eggs", "anda", "cheese", "butter", "makhan", "paneer", "curd", "dahi", "ghee", "yogurt", "yoghurt", "cream", "malai");
        }
        if (sel.contains("baker") || sel.contains("bread")) {
            return containsWord(combined, "bakery", "baked", "bread", "breads", "bun", "buns", "cake", "cakes", "biscuit", "biscuits", "cookie", "cookies", "croissant", "croissants", "toast", "rusk", "rusks", "muffin", "muffins", "pastry", "pastries", "bagel", "bagels", "pav", "donut", "donuts");
        }
        if (sel.contains("meat") || sel.contains("seafood")) {
            return containsWord(combined, "meat", "seafood", "chicken", "mutton", "fish", "prawn", "prawns", "shrimp", "crab", "pork", "beef", "lamb", "salmon", "tuna");
        }
        if (sel.contains("beverage") || sel.contains("drink")) {
            return containsWord(combined, "beverage", "beverages", "drink", "drinks", "juice", "juices", "tea", "chai", "coffee", "soda", "cola", "smoothie", "syrup");
        }
        if (sel.contains("organic")) {
            return product.isOrganic() || containsWord(combined, "organic");
        }
        if (sel.contains("snack") || sel.contains("munch")) {
            return containsWord(combined, "snack", "snacks", "munchies", "chip", "chips", "crisps", "popcorn", "namkeen", "chocolate", "chocolates", "candy", "candies", "wafer", "wafers", "bhel", "nacho", "nachos", "kurkure", "sev", "bhujia");
        }
        if (sel.contains("grain") || sel.contains("rice") || sel.contains("staple") || sel.contains("pantry")) {
            return containsWord(combined, "grain", "grains", "rice", "chawal", "wheat", "gehu", "atta", "flour", "maida", "sooji", "rava", "dal", "daal", "pulse", "pulses", "oil", "tel", "sugar", "cheeni", "salt", "namak", "pantry", "staple", "staples", "lentil", "lentils");
        }
        if (sel.contains("frozen")) {
            return containsWord(combined, "frozen", "ice cream", "icecream", "nugget", "nuggets", "green peas", "french fry", "french fries");
        }
        if (sel.contains("canned") || sel.contains("jar")) {
            return containsWord(combined, "canned", "jar", "jarred", "sauce", "ketchup", "jam", "pickle", "achaar", "honey", "shehad", "mayo", "mayonnaise", "spread", "spreads", "pasta");
        }
        if (sel.contains("herb") || sel.contains("spice")) {
            return containsWord(combined, "herb", "herbs", "spice", "spices", "mint", "pudina", "coriander", "dhaniya", "cilantro", "basil", "tulsi", "curry leaf", "curry leaves", "turmeric", "haldi", "cardamom", "elaichi", "clove", "laung", "cinnamon", "dalchini", "cumin", "jeera", "mustard", "sarson", "garam masala", "fenugreek", "methi", "bay leaf", "oregano", "thyme", "rosemary", "parsley");
        }

        return pCat.contains(sel) || sel.contains(pCat);
    }

    private boolean containsWord(String text, String... words) {
        if (text == null) return false;
        for (String w : words) {
            if (Pattern.compile("\\b" + Pattern.quote(w) + "\\b", Pattern.CASE_INSENSITIVE).matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    private void updateEmptyState() {
        TextView tvEmptyTitle = findViewById(R.id.tvEmptyTitle);
        TextView tvEmptySubtitle = findViewById(R.id.tvEmptySubtitle);
        if (filteredList.isEmpty()) {
            layoutCatalogEmpty.setVisibility(View.VISIBLE);
            rvCatalogGrid.setVisibility(View.GONE);
            if (tvEmptyTitle != null) {
                if (searchQuery != null && !searchQuery.isEmpty()) {
                    tvEmptyTitle.setText("No results for \"" + searchQuery + "\"");
                } else if (selectedCategory != null && !"All".equalsIgnoreCase(selectedCategory)) {
                    tvEmptyTitle.setText("No Products in " + selectedCategory);
                } else {
                    tvEmptyTitle.setText("No Products Found");
                }
            }
            if (tvEmptySubtitle != null) {
                if (searchQuery != null && !searchQuery.isEmpty()) {
                    tvEmptySubtitle.setText("Try checking your spelling or search terms.");
                } else {
                    tvEmptySubtitle.setText("We're stocking fresh items in this category soon. Explore our full catalog below.");
                }
            }
        } else {
            layoutCatalogEmpty.setVisibility(View.GONE);
            rvCatalogGrid.setVisibility(View.VISIBLE);
        }
    }

    private String getProductCategory(Product product) {
        if (product.getCategory() != null && !product.getCategory().isEmpty()) {
            return product.getCategory();
        }
        return "Grocery";
    }

    private void showSortAndFilterDialog() {
        com.google.android.material.bottomsheet.BottomSheetDialog bottomSheet =
                new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        View sheetView = getLayoutInflater().inflate(R.layout.layout_bottom_sheet_catalog_filter, null);
        bottomSheet.setContentView(sheetView);

        com.google.android.material.chip.ChipGroup chipGroupSort = sheetView.findViewById(R.id.chipGroupSort);
        androidx.appcompat.widget.SwitchCompat switchInStock = sheetView.findViewById(R.id.switchInStock);
        androidx.appcompat.widget.SwitchCompat switchDiscountOnly = sheetView.findViewById(R.id.switchDiscountOnly);
        TextView btnResetFilter = sheetView.findViewById(R.id.btnResetFilter);
        Button btnApplyFilter = sheetView.findViewById(R.id.btnApplyFilter);

        // Pre-select current values
        if (switchInStock != null) switchInStock.setChecked(filterInStockOnly);
        if (switchDiscountOnly != null) switchDiscountOnly.setChecked(filterDiscountOnly);

        if (chipGroupSort != null) {
            switch (currentSort) {
                case "PRICE_LOW":
                    chipGroupSort.check(R.id.chipSortPriceLow);
                    break;
                case "PRICE_HIGH":
                    chipGroupSort.check(R.id.chipSortPriceHigh);
                    break;
                case "DISCOUNT":
                    chipGroupSort.check(R.id.chipSortDiscount);
                    break;
                case "NAME":
                    chipGroupSort.check(R.id.chipSortName);
                    break;
                default:
                    chipGroupSort.check(R.id.chipSortPopular);
                    break;
            }
        }

        if (btnResetFilter != null) {
            btnResetFilter.setOnClickListener(v -> {
                currentSort = "POPULARITY";
                filterInStockOnly = false;
                filterDiscountOnly = false;
                if (chipGroupSort != null) chipGroupSort.check(R.id.chipSortPopular);
                if (switchInStock != null) switchInStock.setChecked(false);
                if (switchDiscountOnly != null) switchDiscountOnly.setChecked(false);
                bottomSheet.dismiss();
                applyFiltering();
                Toast.makeText(this, "Filters reset to default", Toast.LENGTH_SHORT).show();
            });
        }

        if (btnApplyFilter != null) {
            btnApplyFilter.setOnClickListener(v -> {
                if (chipGroupSort != null) {
                    int checkedId = chipGroupSort.getCheckedChipId();
                    if (checkedId == R.id.chipSortPriceLow) {
                        currentSort = "PRICE_LOW";
                    } else if (checkedId == R.id.chipSortPriceHigh) {
                        currentSort = "PRICE_HIGH";
                    } else if (checkedId == R.id.chipSortDiscount) {
                        currentSort = "DISCOUNT";
                    } else if (checkedId == R.id.chipSortName) {
                        currentSort = "NAME";
                    } else {
                        currentSort = "POPULARITY";
                    }
                }
                filterInStockOnly = switchInStock != null && switchInStock.isChecked();
                filterDiscountOnly = switchDiscountOnly != null && switchDiscountOnly.isChecked();

                bottomSheet.dismiss();
                applyFiltering();
                Toast.makeText(this, "Filters applied", Toast.LENGTH_SHORT).show();
            });
        }

        bottomSheet.show();
    }

    private static final int VOICE_SEARCH_REQ = 1010;

    private void showVoiceSearchDialog() {
        Intent intent = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Say product name to search...");
        try {
            startActivityForResult(intent, VOICE_SEARCH_REQ);
        } catch (Exception e) {
            showSimulatedVoiceDialog();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VOICE_SEARCH_REQ && resultCode == RESULT_OK && data != null) {
            ArrayList<String> results = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) {
                String spoken = results.get(0);
                etCatalogSearch.setText(spoken);
                etCatalogSearch.setSelection(spoken.length());
            }
        }
    }

    private void showSimulatedVoiceDialog() {
        Dialog voiceDialog = new Dialog(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_voice_search, null);
        voiceDialog.setContentView(view);

        if (voiceDialog.getWindow() != null) {
            voiceDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            voiceDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView txtVoiceStatus = view.findViewById(R.id.txtVoiceStatus);
        TextView txtVoiceTranscript = view.findViewById(R.id.txtVoiceTranscript);
        Button btnVoiceCancel = view.findViewById(R.id.btnVoiceCancel);

        btnVoiceCancel.setOnClickListener(v -> voiceDialog.dismiss());

        Handler handler = new Handler();

        handler.postDelayed(() -> {
            if (voiceDialog.isShowing()) {
                txtVoiceStatus.setText("Listening...");
                txtVoiceTranscript.setText("\"a\"");
            }
        }, 800);

        handler.postDelayed(() -> {
            if (voiceDialog.isShowing()) {
                txtVoiceTranscript.setText("\"app\"");
            }
        }, 1300);

        handler.postDelayed(() -> {
            if (voiceDialog.isShowing()) {
                txtVoiceTranscript.setText("\"apple\"");
            }
        }, 1800);

        handler.postDelayed(() -> {
            if (voiceDialog.isShowing()) {
                voiceDialog.dismiss();
                etCatalogSearch.setText("Apple");
                Toast.makeText(this, "Recognized: Apple", Toast.LENGTH_SHORT).show();
            }
        }, 2400);

        voiceDialog.show();
    }

    @Override
    public void onProductClick(Product product) {
        CartManager.addToRecentlyViewed(product);
        Intent intent = new Intent(this, com.example.freshcart.ui.catalog.KotlinProductDetailsActivity.class);
        intent.putExtra("product", product);
        startActivity(intent);
    }

    @Override
    public void onAddClick(Product product) {
        CartManager.addToCart(this, product);
        Toast.makeText(this, product.getName() + " added to cart", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onWishlistClick(Product product) {
        if (product == null) return;
        String productId = product.getProductId() != null ? product.getProductId() : product.getId();
        if (productId == null || productId.isEmpty()) return;

        boolean willBeWishlisted = !WishlistManager.isWishlisted(this, productId);
        WishlistManager.toggleWishlist(this, productId);

        if (willBeWishlisted) {
            Toast.makeText(this, product.getName() + " added to wishlist!", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Removed from wishlist", Toast.LENGTH_SHORT).show();
        }
    }
}

