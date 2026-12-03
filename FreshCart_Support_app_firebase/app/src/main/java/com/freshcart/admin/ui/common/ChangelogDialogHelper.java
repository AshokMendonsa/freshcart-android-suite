package com.freshcart.admin.ui.common;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.freshcart.admin.R;
import com.freshcart.admin.models.ChangelogEntry;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * ChangelogDialogHelper
 *
 * Shows the latest changelog entries in a beautiful popup dialog.
 * - Auto-shows on first launch after an update (version-keyed via SharedPreferences).
 * - Can be triggered manually by the user via "Changelogs" button.
 */
public class ChangelogDialogHelper {

    private static final String PREFS_NAME = "freshcart_prefs";
    private static final String KEY_LAST_SEEN_CHANGELOG_VERSION = "last_seen_changelog_version";
    private static final String COLLECTION_CHANGELOGS = "app_changelogs";

    /**
     * Shows the changelog dialog only if there is a new entry the user hasn't seen.
     * Compares the latest active changelog version against the last-seen version stored in SharedPreferences.
     */
    public static void showIfNew(Context context) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION_CHANGELOGS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(5)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (querySnapshot.isEmpty()) return;

                    ChangelogEntry latestActive = null;
                    String docId = null;
                    for (QueryDocumentSnapshot doc : querySnapshot) {
                        ChangelogEntry entry = doc.toObject(ChangelogEntry.class);
                        if (entry.isActive()) {
                            latestActive = entry;
                            docId = doc.getId();
                            break;
                        }
                    }

                    if (latestActive == null) return;
                    latestActive.setId(docId);

                    String version = latestActive.getVersion();
                    SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                    String lastSeen = prefs.getString(KEY_LAST_SEEN_CHANGELOG_VERSION, "");

                    if (!version.equals(lastSeen)) {
                        // Fetch all active changelogs to display
                        fetchAllAndShow(context, prefs, version, true);
                    }
                });
    }

    /**
     * Always shows the changelog dialog regardless of seen status (for manual trigger).
     */
    public static void showManually(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        fetchAllAndShow(context, prefs, null, false);
    }

    private static void fetchAllAndShow(Context context, SharedPreferences prefs,
                                        String latestVersion, boolean markAsSeen) {
        FirebaseFirestore.getInstance()
                .collection(COLLECTION_CHANGELOGS)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (querySnapshot.isEmpty()) {
                        if (!markAsSeen) {
                            // Manual trigger with no changelogs
                            showEmptyDialog(context);
                        }
                        return;
                    }

                    List<ChangelogEntry> entries = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : querySnapshot) {
                        ChangelogEntry entry = doc.toObject(ChangelogEntry.class);
                        if (entry.isActive()) {
                            entry.setId(doc.getId());
                            entries.add(entry);
                            if (entries.size() >= 10) break;
                        }
                    }

                    if (entries.isEmpty() && !markAsSeen) {
                        showEmptyDialog(context);
                        return;
                    }

                    if (!entries.isEmpty()) {
                        showDialog(context, entries);
                    }

                    // Mark as seen
                    if (markAsSeen && latestVersion != null) {
                        prefs.edit().putString(KEY_LAST_SEEN_CHANGELOG_VERSION, latestVersion).apply();
                    }
                })
                .addOnFailureListener(e -> {
                    if (!markAsSeen) {
                        android.widget.Toast.makeText(context, "Error loading changelogs", android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private static void showDialog(Context context, List<ChangelogEntry> entries) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_changelog, null);
        dialog.setContentView(dialogView);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        LinearLayout container = dialogView.findViewById(R.id.containerChangelogEntries);
        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());

        for (ChangelogEntry entry : entries) {
            View entryView = LayoutInflater.from(context).inflate(R.layout.item_changelog_entry, container, false);

            TextView tvVersion = entryView.findViewById(R.id.tvChangelogVersion);
            TextView tvTitle = entryView.findViewById(R.id.tvChangelogTitle);
            TextView tvDate = entryView.findViewById(R.id.tvChangelogDate);
            TextView tvDescription = entryView.findViewById(R.id.tvChangelogDescription);
            com.google.android.material.chip.Chip chipType = entryView.findViewById(R.id.chipChangelogType);

            tvVersion.setText(entry.getVersion() != null ? entry.getVersion() : "");
            tvTitle.setText(entry.getTitle() != null ? entry.getTitle() : "");
            tvDescription.setText(entry.getDescription() != null ? entry.getDescription() : "");

            if (entry.getCreatedAt() != null) {
                tvDate.setText(sdf.format(entry.getCreatedAt()));
            }

            // Set type badge color
            if (entry.getType() != null) {
                String type = entry.getType().toLowerCase();
                chipType.setText(type.toUpperCase());
                switch (type) {
                    case "feature":
                        chipType.setTextColor(Color.parseColor("#16A34A"));
                        break;
                    case "bugfix":
                        chipType.setTextColor(Color.parseColor("#DC2626"));
                        break;
                    case "improvement":
                        chipType.setTextColor(Color.parseColor("#2563EB"));
                        break;
                    case "security":
                        chipType.setTextColor(Color.parseColor("#D97706"));
                        break;
                    default:
                        chipType.setTextColor(Color.parseColor("#6B7280"));
                        break;
                }
            }

            container.addView(entryView);
        }

        dialogView.findViewById(R.id.btnDismissChangelog).setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private static void showEmptyDialog(Context context) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        View dialogView = LayoutInflater.from(context).inflate(R.layout.dialog_changelog, null);
        dialog.setContentView(dialogView);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        LinearLayout container = dialogView.findViewById(R.id.containerChangelogEntries);
        TextView empty = new TextView(context);
        empty.setText("No changelogs available yet.");
        empty.setTextColor(Color.parseColor("#6B7280"));
        empty.setPadding(32, 32, 32, 32);
        container.addView(empty);

        dialogView.findViewById(R.id.btnDismissChangelog).setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }
}
