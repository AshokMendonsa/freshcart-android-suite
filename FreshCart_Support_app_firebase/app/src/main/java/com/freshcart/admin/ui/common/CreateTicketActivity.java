package com.freshcart.admin.ui.common;

import android.os.Bundle;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.freshcart.admin.R;
import com.freshcart.admin.ui.utils.ThemeUtils;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class CreateTicketActivity extends AppCompatActivity {

    private FirebaseFirestore db;
    private EditText etTicketTitle, etTicketDesc;
    private RadioGroup rgTicketPriority;
    private RadioButton rbPriorityLow, rbPriorityNormal, rbPriorityUrgent;
    private Button btnSubmitTicket;

    private android.net.Uri selectedImageUri = null;
    private android.widget.ImageView ivAttachedImage;
    private Button btnAttachImage;

    private final androidx.activity.result.ActivityResultLauncher<android.content.Intent> imagePickerLauncher =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    selectedImageUri = result.getData().getData();
                    if (selectedImageUri != null) {
                        ivAttachedImage.setImageURI(selectedImageUri);
                        ivAttachedImage.setVisibility(android.view.View.VISIBLE);
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemeUtils.applyTheme(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_create_ticket);

        db = FirebaseFirestore.getInstance();

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowHomeEnabled(true);
        }

        etTicketTitle = findViewById(R.id.etTicketTitle);
        etTicketDesc = findViewById(R.id.etTicketDesc);
        rgTicketPriority = findViewById(R.id.rgTicketPriority);
        rbPriorityLow = findViewById(R.id.rbPriorityLow);
        rbPriorityNormal = findViewById(R.id.rbPriorityNormal);
        rbPriorityUrgent = findViewById(R.id.rbPriorityUrgent);
        btnSubmitTicket = findViewById(R.id.btnSubmitTicket);
        ivAttachedImage = findViewById(R.id.ivAttachedImage);
        btnAttachImage = findViewById(R.id.btnAttachImage);

        btnAttachImage.setOnClickListener(v -> {
            android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_PICK, android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            imagePickerLauncher.launch(intent);
        });

        String initialTitle = getIntent().getStringExtra("title");
        String initialDesc = getIntent().getStringExtra("description");
        if (initialTitle != null && !initialTitle.isEmpty()) etTicketTitle.setText(initialTitle);
        if (initialDesc != null && !initialDesc.isEmpty()) etTicketDesc.setText(initialDesc);
        if (getIntent().getBooleanExtra("isUrgent", false)) rbPriorityUrgent.setChecked(true);

        btnSubmitTicket.setOnClickListener(v -> submitTicket());
    }

    private void submitTicket() {
        String title = etTicketTitle.getText() != null ? etTicketTitle.getText().toString().trim() : "";
        String desc = etTicketDesc.getText() != null ? etTicketDesc.getText().toString().trim() : "";

        if (title.isEmpty() || desc.isEmpty()) {
            Toast.makeText(this, "Title and Description are required", Toast.LENGTH_SHORT).show();
            return;
        }

        String priority = "Normal";
        if (rbPriorityLow.isChecked()) priority = "Low";
        if (rbPriorityUrgent.isChecked()) priority = "Urgent";

        btnSubmitTicket.setEnabled(false);
        btnSubmitTicket.setText("Submitting...");

        Map<String, Object> ticket = new HashMap<>();
        ticket.put("title", title);
        ticket.put("description", desc);
        ticket.put("priority", priority);
        ticket.put("status", "open");
        ticket.put("createdAt", FieldValue.serverTimestamp());
        ticket.put("createdBy", "Admin User");

        if (selectedImageUri != null) {
            com.google.firebase.storage.StorageReference storageRef = com.google.firebase.storage.FirebaseStorage.getInstance().getReference()
                    .child("support_tickets/" + System.currentTimeMillis() + "_admin.jpg");
            storageRef.putFile(selectedImageUri)
                    .addOnSuccessListener(taskSnapshot -> storageRef.getDownloadUrl().addOnSuccessListener(uri -> {
                        ticket.put("imageUrl", uri.toString());
                        saveTicketToFirestore(ticket);
                    }).addOnFailureListener(e -> saveTicketToFirestore(ticket)))
                    .addOnFailureListener(e -> {
                        Toast.makeText(this, "Image upload failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                        saveTicketToFirestore(ticket);
                    });
        } else {
            saveTicketToFirestore(ticket);
        }
    }

    private void saveTicketToFirestore(Map<String, Object> ticket) {
        db.collection("supportTickets").add(ticket)
            .addOnSuccessListener(docRef -> {
                Toast.makeText(this, "Support Ticket Submitted successfully!", Toast.LENGTH_LONG).show();
                finish();
            })
            .addOnFailureListener(e -> {
                btnSubmitTicket.setEnabled(true);
                btnSubmitTicket.setText("Submit Ticket");
                Toast.makeText(this, "Failed to submit ticket: " + e.getMessage(), Toast.LENGTH_LONG).show();
            });
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
