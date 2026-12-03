package com.freshcart.admin.ui.utils;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

import com.freshcart.admin.R;

public class CrashReportActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_crash_report);

        TextView tvCrashReport = findViewById(R.id.tvCrashReport);
        Button btnRestartApp = findViewById(R.id.btnRestartApp);
        Button btnCopyError = findViewById(R.id.btnCopyError);

        String errorReport = getIntent().getStringExtra("EXTRA_CRASH_REPORT");
        if (errorReport != null) {
            tvCrashReport.setText(errorReport);
        } else {
            tvCrashReport.setText("No crash details provided.");
        }

        btnCopyError.setOnClickListener(v -> {
            android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            android.content.ClipData clip = android.content.ClipData.newPlainText("Crash Report", errorReport != null ? errorReport : "No error report found");
            clipboard.setPrimaryClip(clip);
            android.widget.Toast.makeText(CrashReportActivity.this, "Error copied to clipboard", android.widget.Toast.LENGTH_SHORT).show();
        });

        btnRestartApp.setOnClickListener(v -> {
            Intent intent = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            }
            finish();
            System.exit(0);
        });
    }
}
