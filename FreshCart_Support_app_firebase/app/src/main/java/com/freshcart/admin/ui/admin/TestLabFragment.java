package com.freshcart.admin.ui.admin;

import android.os.Bundle;
import android.os.Environment;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.freshcart.admin.R;
import com.freshcart.admin.databinding.FragmentTestLabBinding;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.WriteBatch;
import com.google.firebase.firestore.FieldValue;
import java.util.HashMap;
import java.util.Map;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import com.freshcart.admin.ui.utils.ThemeUtils;


/**
 * TestLabFragment - Admin-only tab containing all developer & test utilities.
 * These tools were previously embedded in SuperadminDashboardFragment and are
 * now isolated here so the production dashboard remains clean.
 */
public class TestLabFragment extends Fragment {

    private FragmentTestLabBinding binding;
    private FirebaseFirestore db;


    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentTestLabBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ThemeUtils.applyThemeToView(view, requireContext());

        db = FirebaseFirestore.getInstance();


        
        
        setupDatabaseTools();
        setupAppSettings();
    }

    private void setupAppSettings() {
        android.content.SharedPreferences prefs = requireContext().getSharedPreferences("freshcart_prefs", android.content.Context.MODE_PRIVATE);
        
        binding.switchStopRelogin.setChecked(prefs.getBoolean("stop_relogin_every_time", false));
        binding.switchStopRelogin.setOnCheckedChangeListener((buttonView, isChecked) -> {
            prefs.edit().putBoolean("stop_relogin_every_time", isChecked).apply();
            Toast.makeText(getContext(), isChecked ? "Admin session will stay active." : "Admin will be forced to relogin.", Toast.LENGTH_SHORT).show();
        });
    }

    // App Info





    // Database Tools

    private void setupDatabaseTools() {

        // Clear Mock Orders
        binding.btnDeleteMockOrders.setOnClickListener(v -> {
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setTitle("Clear Mock Orders?")
                    .setMessage("This will permanently delete all orders flagged as mock data from Firestore.")
                    .setPositiveButton("Delete", (d, w) -> deleteMockOrders())
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        // Export CSV
        binding.btnExportCsv.setOnClickListener(v -> exportOrdersCsv());
    }

    private void deleteMockOrders() {
        binding.btnDeleteMockOrders.setEnabled(false);
        
        // Query 1: New mock orders (isMock = true)
        db.collection("orders").whereEqualTo("isMock", true).get()
            .addOnSuccessListener(querySnapshot1 -> {
                if (binding == null) return;
                // Query 2: Legacy mock orders (by hardcoded vendorId)
                db.collection("orders").whereEqualTo("vendorId", "vendor-6Va4jyl4LgaovWg8auplIhN8fGN2").get()
                    .addOnSuccessListener(querySnapshot2 -> {
                        if (binding == null) return;
                        
                        if (querySnapshot1.isEmpty() && querySnapshot2.isEmpty()) {
                            Toast.makeText(getContext(), "No mock orders found.", Toast.LENGTH_SHORT).show();
                            binding.btnDeleteMockOrders.setEnabled(true);
                            return;
                        }
                        
                        WriteBatch batch = db.batch();
                        int count = 0;
                        
                        // Add from first query
                        for (QueryDocumentSnapshot doc : querySnapshot1) {
                            batch.delete(doc.getReference());
                            count++;
                            if (count >= 400) break;
                        }
                        
                        // Add from second query if we have room
                        if (count < 400) {
                            for (QueryDocumentSnapshot doc : querySnapshot2) {
                                batch.delete(doc.getReference());
                                count++;
                                if (count >= 400) break;
                            }
                        }
                        
                        int finalCount = count;
                        batch.commit().addOnSuccessListener(unused -> {
                            if (binding == null) return;
                            binding.btnDeleteMockOrders.setEnabled(true);
                            Toast.makeText(getContext(),
                                    "Deleted " + finalCount + " mock orders. Press again if more exist.",
                                    Toast.LENGTH_SHORT).show();
                        }).addOnFailureListener(e -> {
                            binding.btnDeleteMockOrders.setEnabled(true);
                            Toast.makeText(getContext(), "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        });
                    })
                    .addOnFailureListener(e -> {
                        binding.btnDeleteMockOrders.setEnabled(true);
                        Toast.makeText(getContext(), "Failed legacy fetch: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    });
            })
            .addOnFailureListener(e -> {
                binding.btnDeleteMockOrders.setEnabled(true);
                Toast.makeText(getContext(), "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });
    }

    private void exportOrdersCsv() {
        binding.btnExportCsv.setEnabled(false);
        binding.btnExportCsv.setText("Exporting...");
        db.collection("orders").get()
                .addOnSuccessListener(querySnapshot -> {
                    if (binding == null) return;
                    try {
                        String ts = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault()).format(new Date());
                        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                        File file = new File(dir, "FreshCart_Orders_" + ts + ".csv");
                        FileWriter writer = new FileWriter(file);
                        writer.append("OrderID,GuestName,Status,Total,CreatedAt\n");
                        for (QueryDocumentSnapshot doc : querySnapshot) {
                            writer.append(String.valueOf(doc.getId())).append(",")
                                    .append(String.valueOf(doc.getString("guestName"))).append(",")
                                    .append(String.valueOf(doc.getString("status"))).append(",")
                                    .append(String.valueOf(doc.get("totalAmount"))).append(",")
                                    .append(String.valueOf(doc.getString("createdAt"))).append("\n");
                        }
                        writer.flush();
                        writer.close();
                        if (binding != null) {
                            binding.btnExportCsv.setEnabled(true);
                            binding.btnExportCsv.setText("Export");
                            Toast.makeText(getContext(),
                                    "CSV saved to Downloads: " + file.getName(),
                                    Toast.LENGTH_LONG).show();
                        }
                    } catch (IOException e) {
                        if (binding != null) {
                            binding.btnExportCsv.setEnabled(true);
                            binding.btnExportCsv.setText("Export");
                        }
                        Toast.makeText(getContext(), "Export failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                })
                .addOnFailureListener(e -> {
                    if (binding != null) {
                        binding.btnExportCsv.setEnabled(true);
                        binding.btnExportCsv.setText("Export");
                    }
                    Toast.makeText(getContext(), "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    
    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
