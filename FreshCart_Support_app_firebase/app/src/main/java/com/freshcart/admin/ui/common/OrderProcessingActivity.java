package com.freshcart.admin.ui.common;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.freshcart.admin.R;
import com.freshcart.admin.ui.utils.ThemeUtils;
import com.freshcart.admin.ui.admin.OrderHistoryFragment;

public class OrderProcessingActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_order_processing);

        // Apply dynamic theme accent colors appwide
        ThemeUtils.applyTheme(this);

        if (savedInstanceState == null) {
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.container_order_processing, new OrderHistoryFragment())
                    .commit();
        }
    }
}
