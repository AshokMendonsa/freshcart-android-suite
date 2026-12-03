package com.freshcart.admin.utils;

import android.content.Context;
import android.util.Log;
import java.io.File;

public class AppUtils {

    private static final String TAG = "AppUtils";

    /**
     * Safely deletes the app's temporary internal cache directories
     * without touching user login credentials or database tables.
     */
    public static boolean clearApplicationCache(Context context) {
        boolean success = true;
        try {
            File cacheDir = context.getCacheDir();
            if (cacheDir != null && cacheDir.exists()) {
                success = deleteDir(cacheDir);
                Log.d(TAG, "Internal cache directory cleared: " + success);
            }

            File extCacheDir = context.getExternalCacheDir();
            if (extCacheDir != null && extCacheDir.exists()) {
                boolean extSuccess = deleteDir(extCacheDir);
                success = success && extSuccess;
                Log.d(TAG, "External cache directory cleared: " + extSuccess);
            }
        } catch (Exception e) {
            Log.e(TAG, "Error clearing application cache: " + e.getMessage(), e);
            success = false;
        }
        return success;
    }

    private static boolean deleteDir(File dir) {
        if (dir != null && dir.isDirectory()) {
            String[] children = dir.list();
            if (children != null) {
                for (String child : children) {
                    boolean success = deleteDir(new File(dir, child));
                    if (!success) {
                        return false;
                    }
                }
            }
            // Keep the root cache folder itself and delete only children, or delete and let OS recreate
            return dir.delete();
        } else if (dir != null && dir.isFile()) {
            return dir.delete();
        }
        return false;
    }
}
