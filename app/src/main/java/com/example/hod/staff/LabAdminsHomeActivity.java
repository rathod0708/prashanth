package com.example.hod.staff;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.example.campus_space_scheduler.R;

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

        btnViewAdmins.setOnClickListener(v -> {
            Intent intent = new Intent(this, ViewAdminsActivity.class);
            intent.putExtra("labId", labId);
            startActivity(intent);
        });

        btnViewAdminSchedule.setOnClickListener(v -> {
            Intent intent = new Intent(this, AdminScheduleActivity.class);
            intent.putExtra("labId", labId);
            startActivity(intent);
        });
    }
}
