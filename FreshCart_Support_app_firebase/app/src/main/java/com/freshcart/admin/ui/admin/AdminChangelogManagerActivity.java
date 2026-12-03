package com.freshcart.admin.ui.admin;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.freshcart.admin.R;
import com.freshcart.admin.models.ChangelogEntry;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * AdminChangelogManagerActivity
 *
 * Allows admin/superadmin to:
 * - View all changelog entries
 * - Add new changelog entries
 * - Edit existing entries
 * - Toggle active/inactive
 * - Delete entries
 *
 * All data is persisted in Firestore under collection: app_changelogs
 */
public class AdminChangelogManagerActivity extends AppCompatActivity {

    private FirebaseFirestore db;
    private RecyclerView rvChangelogs;
    private android.widget.LinearLayout layoutEmptyState;
    private android.widget.TextView tvStatTotal, tvStatActive, tvStatHidden;
    private List<ChangelogEntry> entries = new ArrayList<>();
    private ChangelogAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_changelog_manager);

        androidx.appcompat.widget.Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Changelog Manager");
        }

        db = FirebaseFirestore.getInstance();
        rvChangelogs = findViewById(R.id.rvChangelogs);
        layoutEmptyState = findViewById(R.id.layoutChangelogEmptyState);
        tvStatTotal = findViewById(R.id.tvStatTotal);
        tvStatActive = findViewById(R.id.tvStatActive);
        tvStatHidden = findViewById(R.id.tvStatHidden);

        com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton fabAdd = findViewById(R.id.fabAddChangelog);

        adapter = new ChangelogAdapter(entries,
                entry -> showEditDialog(entry),
                entry -> deleteEntry(entry),
                entry -> toggleActive(entry));

        rvChangelogs.setLayoutManager(new LinearLayoutManager(this));
        rvChangelogs.setAdapter(adapter);

        fabAdd.setOnClickListener(v -> showAddDialog());

        loadChangelogs();
    }

    @Override
    public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void loadChangelogs() {
        db.collection("app_changelogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .addSnapshotListener((querySnapshot, e) -> {
                    if (e != null || querySnapshot == null) return;
                    entries.clear();
                    for (QueryDocumentSnapshot doc : querySnapshot) {
                        ChangelogEntry entry = doc.toObject(ChangelogEntry.class);
                        entry.setId(doc.getId());
                        entries.add(entry);
                    }
                    adapter.notifyDataSetChanged();

                    // Update stats
                    int total = entries.size();
                    int active = (int) entries.stream().filter(ChangelogEntry::isActive).count();
                    int hidden = total - active;
                    tvStatTotal.setText(String.valueOf(total));
                    tvStatActive.setText(String.valueOf(active));
                    tvStatHidden.setText(String.valueOf(hidden));

                    // Show/hide empty state
                    boolean isEmpty = entries.isEmpty();
                    layoutEmptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
                    rvChangelogs.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
                });
    }

    private void showAddDialog() {
        showChangelogDialog(null);
    }

    private void showEditDialog(ChangelogEntry entry) {
        showChangelogDialog(entry);
    }

    private void showChangelogDialog(ChangelogEntry existing) {
        View dialogView = LayoutInflater.from(this).inflate(R.layout.dialog_admin_changelog_editor, null);

        EditText etVersion = dialogView.findViewById(R.id.etChangelogVersion);
        EditText etTitle = dialogView.findViewById(R.id.etChangelogTitle);
        EditText etDescription = dialogView.findViewById(R.id.etChangelogDescription);
        Spinner spinnerType = dialogView.findViewById(R.id.spinnerChangelogType);
        Switch switchActive = dialogView.findViewById(R.id.switchChangelogActive);

        String[] types = {"feature", "bugfix", "improvement", "security"};
        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, types);
        spinnerType.setAdapter(typeAdapter);

        boolean isEdit = (existing != null);
        if (isEdit) {
            etVersion.setText(existing.getVersion());
            etTitle.setText(existing.getTitle());
            etDescription.setText(existing.getDescription());
            switchActive.setChecked(existing.isActive());
            // Set spinner selection
            for (int i = 0; i < types.length; i++) {
                if (types[i].equals(existing.getType())) {
                    spinnerType.setSelection(i);
                    break;
                }
            }
        } else {
            switchActive.setChecked(true);
        }

        final String[] selectedType = {types[spinnerType.getSelectedItemPosition()]};
        spinnerType.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                selectedType[0] = types[position];
            }
            @Override
            public void onNothingSelected(AdapterView<?> parent) {}
        });

        new AlertDialog.Builder(this)
                .setTitle(isEdit ? "✏️ Edit Changelog" : "➕ New Changelog Entry")
                .setView(dialogView)
                .setPositiveButton(isEdit ? "Save Changes" : "Publish", (dialog, which) -> {
                    String version = etVersion.getText().toString().trim();
                    String title = etTitle.getText().toString().trim();
                    String description = etDescription.getText().toString().trim();

                    if (version.isEmpty() || title.isEmpty() || description.isEmpty()) {
                        Toast.makeText(this, "All fields are required", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    Map<String, Object> data = new HashMap<>();
                    data.put("version", version);
                    data.put("title", title);
                    data.put("description", description);
                    data.put("type", selectedType[0]);
                    data.put("active", switchActive.isChecked());
                    data.put("updatedAt", new Date());

                    if (isEdit) {
                        db.collection("app_changelogs").document(existing.getId())
                                .update(data)
                                .addOnSuccessListener(v ->
                                        Toast.makeText(this, "✅ Changelog updated!", Toast.LENGTH_SHORT).show())
                                .addOnFailureListener(err ->
                                        Toast.makeText(this, "Failed: " + err.getMessage(), Toast.LENGTH_SHORT).show());
                    } else {
                        data.put("createdAt", new Date());
                        db.collection("app_changelogs")
                                .add(data)
                                .addOnSuccessListener(ref ->
                                        Toast.makeText(this, "✅ Changelog published!", Toast.LENGTH_SHORT).show())
                                .addOnFailureListener(err ->
                                        Toast.makeText(this, "Failed: " + err.getMessage(), Toast.LENGTH_SHORT).show());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteEntry(ChangelogEntry entry) {
        new AlertDialog.Builder(this)
                .setTitle("Delete Changelog")
                .setMessage("Are you sure you want to delete this changelog entry? This cannot be undone.")
                .setPositiveButton("Delete", (d, w) -> {
                    db.collection("app_changelogs").document(entry.getId())
                            .delete()
                            .addOnSuccessListener(v ->
                                    Toast.makeText(this, "Deleted.", Toast.LENGTH_SHORT).show());
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void toggleActive(ChangelogEntry entry) {
        boolean newActive = !entry.isActive();
        db.collection("app_changelogs").document(entry.getId())
                .update("active", newActive)
                .addOnSuccessListener(v -> {
                    Toast.makeText(this,
                            newActive ? "Entry activated ✅" : "Entry hidden 🚫",
                            Toast.LENGTH_SHORT).show();
                });
    }

    // Inner Adapter

    public static class ChangelogAdapter extends RecyclerView.Adapter<ChangelogAdapter.ViewHolder> {

        interface OnEditListener { void onEdit(ChangelogEntry entry); }
        interface OnDeleteListener { void onDelete(ChangelogEntry entry); }
        interface OnToggleListener { void onToggle(ChangelogEntry entry); }

        private final List<ChangelogEntry> items;
        private final OnEditListener editListener;
        private final OnDeleteListener deleteListener;
        private final OnToggleListener toggleListener;
        private final SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy", Locale.getDefault());

        public ChangelogAdapter(List<ChangelogEntry> items,
                                OnEditListener editListener,
                                OnDeleteListener deleteListener,
                                OnToggleListener toggleListener) {
            this.items = items;
            this.editListener = editListener;
            this.deleteListener = deleteListener;
            this.toggleListener = toggleListener;
        }

        @Override
        public ViewHolder onCreateViewHolder(android.view.ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_admin_changelog, parent, false);
            return new ViewHolder(v);
        }

        @Override
        public void onBindViewHolder(ViewHolder holder, int position) {
            ChangelogEntry entry = items.get(position);
            holder.tvVersion.setText(entry.getVersion() != null ? entry.getVersion() : "");
            holder.tvTitle.setText(entry.getTitle() != null ? entry.getTitle() : "");
            holder.chipType.setText(entry.getType() != null ? entry.getType().toUpperCase() : "");
            holder.tvDescription.setText(entry.getDescription() != null ? entry.getDescription() : "");
            holder.tvDate.setText(entry.getCreatedAt() != null ? sdf.format(entry.getCreatedAt()) : "No date");

            if (entry.isActive()) {
                holder.tvStatus.setText("ACTIVE");
                holder.tvStatus.setTextColor(android.graphics.Color.parseColor("#16A34A"));
                holder.viewStatusDot.setBackgroundColor(android.graphics.Color.parseColor("#16A34A"));
                holder.btnToggle.setText("Hide");
            } else {
                holder.tvStatus.setText("HIDDEN");
                holder.tvStatus.setTextColor(android.graphics.Color.parseColor("#9CA3AF"));
                holder.viewStatusDot.setBackgroundColor(android.graphics.Color.parseColor("#9CA3AF"));
                holder.btnToggle.setText("Show");
            }

            int typeColor;
            String type = entry.getType() != null ? entry.getType().toUpperCase() : "";
            switch (type) {
                case "FEATURE": typeColor = android.graphics.Color.parseColor("#16A34A"); break; // Green
                case "BUGFIX": typeColor = android.graphics.Color.parseColor("#DC2626"); break; // Red
                case "IMPROVEMENT": typeColor = android.graphics.Color.parseColor("#2563EB"); break; // Blue
                case "MAINTENANCE": typeColor = android.graphics.Color.parseColor("#D97706"); break; // Orange
                default: typeColor = android.graphics.Color.parseColor("#6B7280"); break; // Gray
            }
            holder.chipType.setTextColor(typeColor);

            holder.btnEdit.setText("Edit");
            holder.btnEdit.setIconResource(R.drawable.ic_edit_minimal);
            holder.btnEdit.setOnClickListener(v -> editListener.onEdit(entry));
            
            holder.btnDelete.setText("Del");
            holder.btnDelete.setIconResource(R.drawable.ic_delete);
            holder.btnDelete.setOnClickListener(v -> deleteListener.onDelete(entry));

            holder.btnToggle.setOnClickListener(v -> toggleListener.onToggle(entry));
            holder.btnToggle.setText(entry.isActive() ? "Hide" : "Show");
            holder.btnToggle.setIconResource(entry.isActive() ? R.drawable.ic_hide_eye : R.drawable.ic_show_eye);
        }

        @Override
        public int getItemCount() { return items.size(); }

        static class ViewHolder extends RecyclerView.ViewHolder {
            TextView tvVersion, tvTitle, tvDescription, tvDate, tvStatus;
            com.google.android.material.chip.Chip chipType;
            View viewStatusDot;
            com.google.android.material.button.MaterialButton btnEdit, btnDelete, btnToggle;
            ViewHolder(View itemView) {
                super(itemView);
                tvVersion = itemView.findViewById(R.id.tvAdminChangelogVersion);
                tvTitle = itemView.findViewById(R.id.tvAdminChangelogTitle);
                chipType = itemView.findViewById(R.id.chipAdminChangelogType);
                tvDescription = itemView.findViewById(R.id.tvAdminChangelogDesc);
                tvDate = itemView.findViewById(R.id.tvAdminChangelogDate);
                tvStatus = itemView.findViewById(R.id.tvAdminChangelogStatus);
                viewStatusDot = itemView.findViewById(R.id.viewStatusDot);
                btnEdit = itemView.findViewById(R.id.btnAdminChangelogEdit);
                btnDelete = itemView.findViewById(R.id.btnAdminChangelogDelete);
                btnToggle = itemView.findViewById(R.id.btnAdminChangelogToggle);
            }
        }
    }
}
