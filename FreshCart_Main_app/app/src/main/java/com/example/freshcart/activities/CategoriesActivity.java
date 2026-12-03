package com.example.freshcart.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.freshcart.R;
import com.example.freshcart.adapters.CategoriesAdapter;

import java.util.ArrayList;
import java.util.List;

/**
 * CategoriesActivity displays an expanded grid list of grocery categories.
 * Clicking a category launches CatalogActivity pre-filtered to that category.
 */
public class CategoriesActivity extends AppCompatActivity implements CategoriesAdapter.CategoryInteractionListener {

    private RecyclerView rvCategoriesGrid;
    
    private List<CategoriesAdapter.CategoryItem> categoryList = new ArrayList<>();
    private CategoriesAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_categories);

        // Make Status Bar Icons Dark
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            );
        }

        View header = findViewById(R.id.layoutHeader);
        if (header != null) {
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(header, (v, insets) -> {
                androidx.core.graphics.Insets systemBars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
                int density = (int) getResources().getDisplayMetrics().density;
                v.setPadding(16 * density, systemBars.top + 14 * density, 16 * density, 16 * density);
                return insets;
            });
        }

        initializeViews();
        setupCategoryData();
        setupRecyclerView();
        setupBottomNavigation();
    }

    private void initializeViews() {
        rvCategoriesGrid = findViewById(R.id.rvCategoriesGrid);
    }

    private void setupCategoryData() {
        // Expanded list of grocery categories with colored background accents
        categoryList.add(new CategoriesAdapter.CategoryItem("Fruits", "fruit_category", "#E8F8EE"));        // Light green
        categoryList.add(new CategoriesAdapter.CategoryItem("Vegetables", "vegetable_category", "#EEF8E8"));  // Yellow-green
        categoryList.add(new CategoriesAdapter.CategoryItem("Dairy", "dairy_category", "#E8F0FE"));       // Light blue
        categoryList.add(new CategoriesAdapter.CategoryItem("Bakery & Bread", "banner_offer", "#FFF2E6")); // Light orange
        categoryList.add(new CategoriesAdapter.CategoryItem("Beverages", "banner_offer", "#F5E8FF"));      // Light purple
        categoryList.add(new CategoriesAdapter.CategoryItem("Grains & Rice", "banner_offer", "#FEFDE8"));  // Light yellow
        categoryList.add(new CategoriesAdapter.CategoryItem("Frozen Foods", "banner_offer", "#E6F9FF"));   // Light cyan
        categoryList.add(new CategoriesAdapter.CategoryItem("Canned Foods", "banner_offer", "#FFF4E6"));   // Cream
        categoryList.add(new CategoriesAdapter.CategoryItem("Meat & Seafood", "banner_offer", "#FFEBEB")); // Light red
        categoryList.add(new CategoriesAdapter.CategoryItem("Snacks", "banner_offer", "#FFE6F2"));         // Light pink
    }

    private void setupRecyclerView() {
        rvCategoriesGrid.setLayoutManager(new GridLayoutManager(this, 2));
        adapter = new CategoriesAdapter(categoryList, this);
        rvCategoriesGrid.setAdapter(adapter);
    }

    private void setupBottomNavigation() {
        // Bottom Navigation removed in favor of HomeActivity tabs
    }

    // Callbacks from CategoriesAdapter

    @Override
    public void onCategoryClick(CategoriesAdapter.CategoryItem item) {
        // Launch Catalog pre-filtered
        Intent intent = new Intent(this, CatalogActivity.class);
        intent.putExtra("category", item.name);
        startActivity(intent);
    }
}
