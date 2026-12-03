package com.example.freshcart.utils;

import android.app.Activity;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.content.ContextCompat;

import com.example.freshcart.BuildConfig;
import com.example.freshcart.R;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.FirebaseFirestore;

import java.io.File;

public class AppUpdateManager {

    private static final String TAG = "AppUpdateManager";
    public static final String PREFS_NAME = "app_update_prefs";
    public static final String KEY_AUTO_UPDATE_CHECK = "auto_update_check";
    private static final String PREF_LATEST_PROMPTED_VERSION = "latest_prompted_version";

    public static void checkForUpdates(Activity activity, boolean isManualCheck) {
        if (!isManualCheck) {
            SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            boolean autoCheck = prefs.getBoolean(KEY_AUTO_UPDATE_CHECK, true);
            if (!autoCheck) {
                return;
            }
        }

        if (isManualCheck) {
            Toast.makeText(activity, "Checking for updates...", Toast.LENGTH_SHORT).show();
        }

        FirebaseFirestore.getInstance()
                .collection("config")
                .document("app_updates")
                .get()
                .addOnSuccessListener(snap -> {
                    if (snap.exists()) {
                        try {
                            long latestVersionCode = snap.getLong("latestVersionCode");
                            String latestVersionName = snap.getString("latestVersionName");
                            String apkUrl = snap.getString("apkUrl");
                            String releaseNotes = snap.getString("releaseNotes");
                            Boolean mandatory = snap.getBoolean("mandatory");
                            if (mandatory == null) mandatory = false;

                            int currentVersionCode = BuildConfig.VERSION_CODE;

                            if (latestVersionCode > currentVersionCode) {
                                // Update available
                                SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                                long lastPrompted = prefs.getLong(PREF_LATEST_PROMPTED_VERSION, 0);

                                // If manual check, or mandatory, or we haven't prompted for this specific version yet
                                if (isManualCheck || mandatory || latestVersionCode > lastPrompted) {
                                    showUpdateDialog(activity, latestVersionCode, latestVersionName, apkUrl, releaseNotes, mandatory);
                                }
                            } else {
                                if (isManualCheck) {
                                    Toast.makeText(activity, "You are on the latest version!", Toast.LENGTH_SHORT).show();
                                }
                            }
                        } catch (Exception e) {
                            Log.e(TAG, "Error parsing update info", e);
                            if (isManualCheck) {
                                Toast.makeText(activity, "Error parsing update info", Toast.LENGTH_SHORT).show();
                            }
                        }
                    } else {
                        if (isManualCheck) {
                            Toast.makeText(activity, "Update info not found", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Failed to check for updates", e);
                    if (isManualCheck) {
                        Toast.makeText(activity, "Failed to check for updates: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private static void showUpdateDialog(Activity activity, long latestVersionCode, String latestVersionName,
                                         String apkUrl, String releaseNotes, boolean isMandatory) {
        if (activity == null || activity.isFinishing()) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && activity.isDestroyed()) return;
        
        SharedPreferences prefs = activity.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        prefs.edit().putLong(PREF_LATEST_PROMPTED_VERSION, latestVersionCode).apply();

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View dialogView = LayoutInflater.from(activity).inflate(R.layout.dialog_app_update, null);
        dialog.setContentView(dialogView);
        dialog.setCancelable(!isMandatory);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView tvVersion = dialogView.findViewById(R.id.tvUpdateVersion);
        TextView tvNotes = dialogView.findViewById(R.id.tvUpdateNotes);
        MaterialButton btnUpdate = dialogView.findViewById(R.id.btnUpdateNow);
        MaterialButton btnLater = dialogView.findViewById(R.id.btnUpdateLater);

        tvVersion.setText("Version " + latestVersionName + " is available!");
        if (releaseNotes != null && !releaseNotes.isEmpty()) {
            tvNotes.setText(releaseNotes);
        } else {
            tvNotes.setText("Bug fixes and performance improvements.");
        }

        if (isMandatory) {
            btnLater.setVisibility(View.GONE);
        }

        btnLater.setOnClickListener(v -> dialog.dismiss());
        btnUpdate.setOnClickListener(v -> {
            if (apkUrl != null && !apkUrl.isEmpty()) {
                downloadAndInstallApk(activity, apkUrl, latestVersionName);
                if (!isMandatory) {
                    dialog.dismiss();
                } else {
                    btnUpdate.setText("Downloading...");
                    btnUpdate.setEnabled(false);
                }
            } else {
                Toast.makeText(activity, "Invalid download URL", Toast.LENGTH_SHORT).show();
            }
        });

        dialog.show();
    }

    private static void downloadAndInstallApk(Activity activity, String apkUrl, String versionName) {
        Toast.makeText(activity, "Downloading update...", Toast.LENGTH_SHORT).show();
        
        DownloadManager downloadManager = (DownloadManager) activity.getSystemService(Context.DOWNLOAD_SERVICE);
        if (downloadManager == null) {
            Toast.makeText(activity, "Download manager not available", Toast.LENGTH_SHORT).show();
            return;
        }

        Uri uri = Uri.parse(apkUrl);
        File downloadDir = activity.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (downloadDir == null) {
            downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        }
        if (downloadDir != null && !downloadDir.exists()) {
            downloadDir.mkdirs();
        }

        File file = new File(downloadDir, "FreshCart_v" + versionName + ".apk");
        if (file.exists()) {
            file.delete();
        }

        DownloadManager.Request request = new DownloadManager.Request(uri);
        request.setTitle("FreshCart Update");
        request.setDescription("Downloading version " + versionName);
        request.setDestinationUri(Uri.fromFile(file));
        request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        
        long downloadId;
        try {
            downloadId = downloadManager.enqueue(request);
        } catch (Exception e) {
            Log.e(TAG, "Failed to enqueue download", e);
            Toast.makeText(activity, "Download failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }

        BroadcastReceiver onComplete = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctxt, Intent intent) {
                long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                if (downloadId == id) {
                    try {
                        activity.unregisterReceiver(this);
                    } catch (Exception ignored) {}

                    DownloadManager.Query query = new DownloadManager.Query();
                    query.setFilterById(downloadId);
                    try (Cursor cursor = downloadManager.query(query)) {
                        if (cursor != null && cursor.moveToFirst()) {
                            int statusIndex = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS);
                            int status = statusIndex != -1 ? cursor.getInt(statusIndex) : -1;

                            if (status == DownloadManager.STATUS_SUCCESSFUL && file.exists() && file.length() > 0) {
                                installApk(activity, file);
                            } else {
                                int reasonIndex = cursor.getColumnIndex(DownloadManager.COLUMN_REASON);
                                int reason = reasonIndex != -1 ? cursor.getInt(reasonIndex) : -1;
                                Log.e(TAG, "Download unfulfilled. Status=" + status + ", reason=" + reason);
                                Toast.makeText(activity, "Download incomplete or failed. Please try again.", Toast.LENGTH_LONG).show();
                            }
                        } else if (file.exists() && file.length() > 0) {
                            installApk(activity, file);
                        }
                    } catch (Exception e) {
                        Log.e(TAG, "Error checking download status", e);
                        if (file.exists() && file.length() > 0) {
                            installApk(activity, file);
                        }
                    }
                }
            }
        };

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.registerReceiver(activity, onComplete, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), ContextCompat.RECEIVER_EXPORTED);
        } else {
            activity.registerReceiver(onComplete, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE));
        }
    }

    private static void installApk(Context context, File file) {
        try {
            if (!file.exists() || file.length() == 0) {
                Toast.makeText(context, "Downloaded installer file is missing or empty.", Toast.LENGTH_LONG).show();
                return;
            }

            Intent intent = new Intent(Intent.ACTION_VIEW);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                Uri fileUri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
                intent.setDataAndType(fileUri, "application/vnd.android.package-archive");
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                intent.setDataAndType(Uri.fromFile(file), "application/vnd.android.package-archive");
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "Install failed", e);
            Toast.makeText(context, "Failed to launch installer. Check Downloads folder.", Toast.LENGTH_LONG).show();
        }
    }
}
