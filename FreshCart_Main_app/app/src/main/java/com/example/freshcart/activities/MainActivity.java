package com.example.freshcart.activities;

import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.example.freshcart.R;

/**
 * MainActivity acts as an entry-point redirect.
 * It immediately forwards to SplashActivity so that the SplashActivity is
 * always the first screen shown, regardless of how the app is launched.
 * This pattern cleanly separates launch logic from UI logic.
 */
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Redirect immediately - no layout needed for this pass-through activity
        startActivity(new Intent(this, SplashActivity.class));
        finish(); // Finish so the back button from Splash doesn't return here
    }
}