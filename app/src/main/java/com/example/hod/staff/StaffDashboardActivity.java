package com.example.hod.staff;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.card.MaterialCardView;
import androidx.cardview.widget.CardView;

import com.example.campus_space_scheduler.R;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

public class StaffDashboardActivity extends AppCompatActivity {

    private FirebaseFirestore db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_staff_dashboard);

        // Initialize Firestore
        db = FirebaseFirestore.getInstance();

        // Map the IDs correctly from activity_staff_dashboard.xml
        CardView btnEscalated = findViewById(R.id.btnEscalated);
        CardView btnLiveStatus = findViewById(R.id.btnLiveStatus);
        CardView btnViewSchedule = findViewById(R.id.btnViewSchedule);
        CardView btnApprovalHistory = findViewById(R.id.btnApprovalHistory);
        CardView btnLabDetails = findViewById(R.id.btnLabDetails);
        CardView btnLabAdmins = findViewById(R.id.btnLabAdmins);
        View btnBookResource = findViewById(R.id.btnBookResource);

        // Profile icon – top-right of header
        MaterialCardView btnProfile = findViewById(R.id.btnProfile);
        if (btnProfile != null) {
            btnProfile.setOnClickListener(v ->
                    startActivity(new Intent(StaffDashboardActivity.this, StaffProfileActivity.class)));
        }

        String currentLabId = getIntent().getStringExtra("labId");
        final String labIdToPass;
        if (currentLabId == null || currentLabId.isEmpty()) {
            android.util.Log.w("StaffDashboard", "No labId passed in Intent. Using fallback 'lab1' for testing.");
            labIdToPass = "lab1";
        } else {
            labIdToPass = currentLabId;
        }

        if (btnEscalated != null) {
            btnEscalated.setOnClickListener(v -> {
                Intent intent = new Intent(StaffDashboardActivity.this, PendingRequestsActivity.class);
                intent.putExtra("labId", labIdToPass);
                startActivity(intent);
            });
        }

        if (btnLiveStatus != null) {
            btnLiveStatus.setOnClickListener(v -> {
                Intent intent = new Intent(StaffDashboardActivity.this, LabLiveStatusActivity.class);
                intent.putExtra("labId", labIdToPass);
                startActivity(intent);
            });
        }

        if (btnViewSchedule != null) {
            btnViewSchedule.setOnClickListener(v -> {
                Intent intent = new Intent(StaffDashboardActivity.this, ViewScheduleActivity.class);
                intent.putExtra("labId", labIdToPass);
                startActivity(intent);
            });
        }

        if (btnApprovalHistory != null) {
            btnApprovalHistory.setOnClickListener(v -> {
                Intent intent = new Intent(StaffDashboardActivity.this, ApprovalHistoryActivity.class);
                intent.putExtra("labId", labIdToPass);
                startActivity(intent);
            });
        }

        if (btnLabDetails != null) {
            btnLabDetails.setOnClickListener(v -> {
                Intent intent = new Intent(StaffDashboardActivity.this, LabDetailsActivity.class);
                intent.putExtra("labId", labIdToPass); 
                startActivity(intent);
            });
        }

        if (btnLabAdmins != null) {
            btnLabAdmins.setOnClickListener(v -> {
                Intent intent = new Intent(StaffDashboardActivity.this, LabAdminsHomeActivity.class);
                intent.putExtra("labId", labIdToPass);
                startActivity(intent);
            });
        }

        if (btnBookResource != null) {
            btnBookResource.setOnClickListener(v -> {
                // Future Implementation: Launch actual booking flow
                Toast.makeText(StaffDashboardActivity.this, "Booking flow coming soon!", Toast.LENGTH_SHORT).show();
            });
        }
    }
}
