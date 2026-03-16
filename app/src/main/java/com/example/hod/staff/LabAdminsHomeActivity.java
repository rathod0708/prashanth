package com.example.hod.staff;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.example.campus_space_scheduler.R;
import com.example.hod.repository.FirebaseRepository;
import com.example.hod.utils.Result;
import com.google.android.material.card.MaterialCardView;

public class LabAdminsHomeActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lab_admins_home);

        String labId = getIntent().getStringExtra("labId");
        if (labId == null || labId.isEmpty()) {
            Toast.makeText(this, "Error: missing Lab ID", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        Button btnViewAdmins = findViewById(R.id.btnViewAdmins);
        Button btnViewAdminSchedule = findViewById(R.id.btnViewAdminSchedule);
        MaterialCardView adminCard1 = findViewById(R.id.adminCard1);
        TextView tvAdminName = findViewById(R.id.tvAdminName);
        TextView tvAdminRole = findViewById(R.id.tvAdminRole);

        // Connect the "View Admins" button to ViewAdminsActivity
        if (btnViewAdmins != null) {
            btnViewAdmins.setOnClickListener(v -> {
                startActivity(new Intent(
                        LabAdminsHomeActivity.this,
                        ViewAdminsActivity.class
                ));
            });
        }

        // Connect the "View Admin Schedule" button to AdminScheduleActivity
        if (btnViewAdminSchedule != null) {
            btnViewAdminSchedule.setOnClickListener(v -> {
                startActivity(new Intent(
                        LabAdminsHomeActivity.this,
                        AdminScheduleActivity.class
                ));
            });
        }

        // Connect the sample admin card to AdminDetailsActivity dynamically
        if (adminCard1 != null) {
            FirebaseRepository repo = new FirebaseRepository();
            repo.getLabAdmin(labId, result -> {
                if (result instanceof Result.Success) {
                    String adminName = ((Result.Success<String>) result).data;
                    final String safeAdminName = (adminName == null) ? "Unknown Admin" : adminName;

                    if (tvAdminName != null) tvAdminName.setText(safeAdminName);
                    if (tvAdminRole != null) tvAdminRole.setText("System Administrator");

                    adminCard1.setOnClickListener(v -> {
                        Intent intent = new Intent(LabAdminsHomeActivity.this, AdminDetailsActivity.class);
                        intent.putExtra("name", safeAdminName);
                        intent.putExtra("roll", "SYSADM_" + labId);
                        intent.putExtra("phone", "N/A"); // Add to DB if needed
                        intent.putExtra("email", safeAdminName.toLowerCase().replace(" ", "") + "@nitc.ac.in");
                        startActivity(intent);
                    });
                } else if (result instanceof Result.Error) {
                    if (tvAdminName != null) tvAdminName.setText("Failed to load");
                }
            });
        }
    }
}
