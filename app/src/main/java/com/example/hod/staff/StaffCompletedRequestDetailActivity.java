package com.example.hod.staff;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.campus_space_scheduler.R;
import com.example.hod.models.Booking;

public class StaffCompletedRequestDetailActivity extends AppCompatActivity {

    private boolean isBlocked = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_completed_request_detail);

        // Finding all views
        TextView tvRequester = findViewById(R.id.tvRequester);
        TextView tvSpaceName  = findViewById(R.id.tvSpaceName);
        TextView tvDateSlot   = findViewById(R.id.tvDateSlot);
        TextView tvFinalStatus = findViewById(R.id.tvFinalStatus);
        TextView tvRemarks    = findViewById(R.id.tvRemarks);
        TextView tvBlockStatus = findViewById(R.id.tvBlockStatus);
        EditText remarkBox    = findViewById(R.id.remarkBox);
        Button btnBlockStudent   = findViewById(R.id.btnBlockStudent);
        Button btnUnblockStudent = findViewById(R.id.btnUnblockStudent);

        // Null safety check immediately after all findViewById calls
        if (tvRequester == null || tvSpaceName == null || tvDateSlot == null ||
            tvFinalStatus == null || tvRemarks == null || tvBlockStatus == null ||
            remarkBox == null || btnBlockStudent == null || btnUnblockStudent == null) {
            throw new RuntimeException("XML id mismatch in activity_completed_request_detail");
        }

        // Populate from intent
        Booking booking = (Booking) getIntent().getSerializableExtra("booking");
        String requesterName = getIntent().getStringExtra("requesterName");
        
        if (booking != null) {
            tvRequester.setText("Requester: " + (requesterName != null ? requesterName : booking.getBookedBy()));
            tvSpaceName.setText(booking.getSpaceName() != null ? booking.getSpaceName() : "");
            
            String dateStr = booking.getDate() != null ? booking.getDate() : "";
            String timeStr = booking.getTimeSlot() != null ? booking.getTimeSlot() : "";
            tvDateSlot.setText(dateStr + (dateStr.isEmpty() || timeStr.isEmpty() ? "" : " | ") + timeStr);

            String status = booking.getStatus() != null ? booking.getStatus() : "Unknown";
            String displayStatus = status.replace("_", " ");
            displayStatus = capitalize(displayStatus);
            tvFinalStatus.setText("Final Decision: " + displayStatus);
            
            if (status.toLowerCase().contains("rejected")) {
                tvFinalStatus.setTextColor(Color.parseColor("#EF4444"));
            } else if (status.equalsIgnoreCase("approved")) {
                tvFinalStatus.setTextColor(Color.parseColor("#10B981"));
            } else {
                tvFinalStatus.setTextColor(Color.parseColor("#F59E0B"));
            }

            String remark = booking.getRemark() != null ? booking.getRemark() : "";
            tvRemarks.setText(remark.isEmpty() ? "" : "Remarks: " + remark);
        }

        btnBlockStudent.setOnClickListener(v -> {
            String remarkText = remarkBox.getText().toString().trim();
            if (remarkText.isEmpty()) {
                remarkBox.setError("Remark required to block student");
                return;
            }
            new AlertDialog.Builder(StaffCompletedRequestDetailActivity.this)
                    .setTitle("Block Student")
                    .setMessage("Are you sure you want to block this student?")
                    .setPositiveButton("Block", (dialog, which) -> {
                        isBlocked = true;
                        tvBlockStatus.setText("Student Status: Blocked");
                        tvBlockStatus.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
                        btnBlockStudent.setVisibility(View.GONE);
                        btnUnblockStudent.setVisibility(View.VISIBLE);
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        });

        btnUnblockStudent.setOnClickListener(v ->
                new AlertDialog.Builder(StaffCompletedRequestDetailActivity.this)
                        .setTitle("Unblock Student")
                        .setMessage("Unblock this student?")
                        .setPositiveButton("Unblock", (dialog, which) -> {
                            isBlocked = false;
                            tvBlockStatus.setText("Student Status: Active");
                            tvBlockStatus.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
                            btnUnblockStudent.setVisibility(View.GONE);
                            btnBlockStudent.setVisibility(View.VISIBLE);
                        })
                        .setNegativeButton("Cancel", null)
                        .show());
    }

    private String capitalize(String str) {
        if (str == null || str.isEmpty()) return str;
        String[] words = str.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            if (!word.isEmpty()) sb.append(Character.toUpperCase(word.charAt(0)))
                    .append(word.substring(1).toLowerCase()).append(" ");
        }
        return sb.toString().trim();
    }
}
