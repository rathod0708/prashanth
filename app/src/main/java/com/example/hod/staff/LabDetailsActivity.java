package com.example.hod.staff;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.campus_space_scheduler.R;
import com.example.hod.models.Space;
import com.example.hod.repository.FirebaseRepository;
import com.example.hod.utils.Result;

public class LabDetailsActivity extends AppCompatActivity {

    private EditText etLabName, etLabId, etCapacity;
    private Button btnEdit, btnSave;
    private String labId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lab_details);

        labId = getIntent().getStringExtra("labId");
        if (labId == null || labId.isEmpty()) {
            Toast.makeText(this, "Error: missing Lab ID", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        etLabName = findViewById(R.id.etLabName);
        etLabId = findViewById(R.id.etLabId);
        etCapacity = findViewById(R.id.etCapacity);

        btnEdit = findViewById(R.id.btnEdit);
        btnSave = findViewById(R.id.btnSave);

        loadLabDetails();

        btnEdit.setOnClickListener(v -> {
            setEditable(true);
            btnEdit.setVisibility(View.GONE);
            btnSave.setVisibility(View.VISIBLE);
        });

        btnSave.setOnClickListener(v -> {
            saveLabDetails();
        });
    }

    private void loadLabDetails() {
        FirebaseRepository repo = new FirebaseRepository();
        repo.getSpaceDetails(labId, result -> {
            if (result instanceof Result.Success) {
                Space space = ((Result.Success<Space>) result).data;
                if (space != null) {
                    etLabName.setText(space.getRoomName());
                    etLabId.setText(labId);
                    etCapacity.setText(space.getCapacity());
                } else {
                    Toast.makeText(LabDetailsActivity.this, "No details found for this lab.", Toast.LENGTH_SHORT).show();
                }
            } else if (result instanceof Result.Error) {
                String errorMsg = ((Result.Error<Space>) result).exception.getMessage();
                Toast.makeText(LabDetailsActivity.this, "Failed to load lab details: " + errorMsg, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void saveLabDetails() {
        String name = etLabName.getText().toString();
        String capacity = etCapacity.getText().toString();
        String role = "lab"; // Usually derived, keeping static for now or pulling if we had a field

        Space space = new Space(capacity, role, name);

        FirebaseRepository repo = new FirebaseRepository();
        repo.updateSpaceDetails(labId, space, result -> {
            if (result instanceof Result.Success) {
                setEditable(false);
                btnSave.setVisibility(View.GONE);
                btnEdit.setVisibility(View.VISIBLE);
                Toast.makeText(LabDetailsActivity.this, "Lab details updated.", Toast.LENGTH_SHORT).show();
            } else if (result instanceof Result.Error) {
                Toast.makeText(LabDetailsActivity.this, "Update failed.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setEditable(boolean enabled) {
        etLabName.setEnabled(enabled);
        etCapacity.setEnabled(enabled);
    }
}
