package com.freshcart.admin.ui.vendor;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.freshcart.admin.R;
import com.freshcart.admin.ui.utils.ThemeUtils;
import com.freshcart.admin.ui.vendor.KotlinInventoryManagerFragment;

public class InventoryActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_inventory);

        // Apply dynamic theme accent colors appwide
        ThemeUtils.applyTheme(this);

        if (savedInstanceState == null) {
            KotlinInventoryManagerFragment fragment = new KotlinInventoryManagerFragment();
            Bundle args = new Bundle();
            args.putBoolean("isAdmin", true);
            fragment.setArguments(args);
            
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.container_inventory, fragment)
                    .commit();
        }
    }
}



