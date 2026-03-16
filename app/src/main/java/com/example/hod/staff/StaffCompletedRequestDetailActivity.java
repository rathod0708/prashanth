package com.example.hod.staff;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.campus_space_scheduler.R;
import com.example.hod.models.Booking;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.Map;

public class StaffCompletedRequestDetailActivity extends AppCompatActivity {

    private TextView tvRequester, tvPurpose, tvSlotUsage, tvBookingDate, tvBlockStatus, tvFinalStatus, tvRemarks;
    private Button btnViewDocuments, btnCancelBooking, btnBlockStudent;
    private Booking booking;
    private String requesterName;
    private DatabaseReference userRef;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_completed_request_detail);

        // 1. Find all views
        tvRequester = findViewById(R.id.tvRequester);
        tvPurpose = findViewById(R.id.tvPurpose);
        tvSlotUsage = findViewById(R.id.tvSlotUsage);
        tvBookingDate = findViewById(R.id.tvBookingDate);
        tvBlockStatus = findViewById(R.id.tvBlockStatus);
        tvFinalStatus = findViewById(R.id.tvFinalStatus);
        tvRemarks = findViewById(R.id.tvRemarks);
        btnViewDocuments = findViewById(R.id.btnViewDocuments);
        btnCancelBooking = findViewById(R.id.btnCancelBooking);
        btnBlockStudent = findViewById(R.id.btnBlockStudent);

        // 2. Null safety check
        if (tvRequester == null || tvPurpose == null || tvSlotUsage == null || tvBookingDate == null ||
            tvBlockStatus == null || tvFinalStatus == null || tvRemarks == null ||
            btnViewDocuments == null || btnCancelBooking == null || btnBlockStudent == null) {
            throw new RuntimeException("XML id mismatch in activity_completed_request_detail");
        }

        // 3. Get data from intent
        booking = (Booking) getIntent().getSerializableExtra("booking");
        requesterName = getIntent().getStringExtra("requesterName");

        if (booking != null) {
            populateBookingDetails();
            checkUserRoleAndStatus();
        }

        // 4. Set up button click listeners
        btnViewDocuments.setOnClickListener(v -> {
            if (booking != null && booking.getLorUpload() != null && !booking.getLorUpload().isEmpty()) {
                String url = booking.getLorUpload();
                if (url.startsWith("http")) {
                    try {
                        android.net.Uri uri = android.net.Uri.parse(url);
                        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_VIEW, uri);
                        startActivity(intent);
                    } catch (Exception e) {
                        Toast.makeText(this, "Cannot open link: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                } else {
                    Toast.makeText(this, "Invalid LOR link format", Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(this, "No documents available", Toast.LENGTH_SHORT).show();
            }
        });

        btnCancelBooking.setOnClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle("Cancel Booking")
                    .setMessage("Are you sure you want to cancel this booking?")
                    .setPositiveButton("Yes", (dialog, which) -> cancelBookingInFirebase())
                    .setNegativeButton("No", null)
                    .show();
        });

        btnBlockStudent.setOnClickListener(v -> showBlockStudentDialog());
    }

    private void populateBookingDetails() {
        // 1. Requester name
        tvRequester.setText("Requester: " + (requesterName != null ? requesterName : booking.getBookedBy()));

        // 2. Purpose of booking
        tvPurpose.setText("Purpose: " + (booking.getPurpose() != null ? booking.getPurpose() : "N/A"));

        // 3. Slot and usage date
        String dateStr = booking.getDate() != null ? booking.getDate() : "";
        String timeStr = booking.getTimeSlot() != null ? booking.getTimeSlot() : "";
        tvSlotUsage.setText("Slot & Usage: " + dateStr + (dateStr.isEmpty() || timeStr.isEmpty() ? "" : " | ") + timeStr);

        // 4. Date of booking
        String bookedDate = "N/A";
        Map<String, String> bookedTime = booking.getBookedTime();
        if (bookedTime != null && bookedTime.get("date") != null) {
            bookedDate = bookedTime.get("date");
        } else if (booking.getDate() != null) {
            bookedDate = booking.getDate(); // Fallback
        }
        tvBookingDate.setText("Booking Date: " + bookedDate);

        // 5. Remark (show only if not null/empty)
        String remark = booking.getRemark();
        if (remark != null && !remark.trim().isEmpty()) {
            tvRemarks.setVisibility(View.VISIBLE);
            tvRemarks.setText("Remark: " + remark);
        } else {
            tvRemarks.setVisibility(View.GONE);
        }

        // Final Status
        String status = booking.getStatus() != null ? booking.getStatus() : "Unknown";
        tvFinalStatus.setText("Final Decision: " + capitalize(status.replace("_", " ")));
        if (status.toLowerCase().contains("rejected")) {
            tvFinalStatus.setTextColor(Color.parseColor("#EF4444"));
        } else if (status.equalsIgnoreCase("approved")) {
            tvFinalStatus.setTextColor(Color.parseColor("#10B981"));
        } else {
            tvFinalStatus.setTextColor(Color.parseColor("#F59E0B"));
        }
    }

    private void checkUserRoleAndStatus() {
        String uid = booking.getBookedBy();
        if (uid == null) return;

        userRef = FirebaseDatabase.getInstance().getReference("users").child(uid);
        userRef.addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) return;

                String role = snapshot.child("role").getValue(String.class);
                Boolean blocked = snapshot.child("blocked").getValue(Boolean.class);
                if (blocked == null) blocked = false;

                if ("Student".equalsIgnoreCase(role)) {
                    tvBlockStatus.setVisibility(View.VISIBLE);
                    if (blocked) {
                        tvBlockStatus.setText("Student Status: Blocked");
                        tvBlockStatus.setTextColor(Color.parseColor("#EF4444"));
                        btnBlockStudent.setVisibility(View.GONE);
                    } else {
                        tvBlockStatus.setText("Student Status: Active");
                        tvBlockStatus.setTextColor(Color.parseColor("#10B981"));
                        btnBlockStudent.setVisibility(View.VISIBLE);
                    }
                } else {
                    tvBlockStatus.setVisibility(View.GONE);
                    btnBlockStudent.setVisibility(View.GONE);
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {}
        });
    }

    private void showBlockStudentDialog() {
        final EditText input = new EditText(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT);
        input.setLayoutParams(lp);
        input.setHint("Reason for blocking student");

        new AlertDialog.Builder(this)
                .setTitle("Block Student")
                .setMessage("Enter reason for blocking student:")
                .setView(input)
                .setPositiveButton("Confirm", (dialog, which) -> {
                    String reason = input.getText().toString().trim();
                    if (reason.isEmpty()) {
                        Toast.makeText(this, "Reason is mandatory", Toast.LENGTH_SHORT).show();
                    } else {
                        blockStudent(reason);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void blockStudent(String reason) {
        String currentStaffUid = FirebaseAuth.getInstance().getUid();
        userRef.child("blocked").setValue(true);
        userRef.child("blockReason").setValue(reason);
        if (currentStaffUid != null) {
            userRef.child("blockedBy").setValue(currentStaffUid);
        }

        // Refresh UI
        tvBlockStatus.setText("Student Status: Blocked");
        tvBlockStatus.setTextColor(Color.parseColor("#EF4444"));
        btnBlockStudent.setVisibility(View.GONE);
        Toast.makeText(this, "Student blocked successfully", Toast.LENGTH_SHORT).show();
    }

    private void cancelBookingInFirebase() {
        if (booking.getBookingId() == null) return;
        FirebaseDatabase.getInstance().getReference("bookings")
                .child(booking.getBookingId())
                .child("status")
                .setValue("Cancelled")
                .addOnSuccessListener(aVoid -> {
                    Toast.makeText(this, "Booking cancelled", Toast.LENGTH_SHORT).show();
                    tvFinalStatus.setText("Final Decision: Cancelled");
                    tvFinalStatus.setTextColor(Color.parseColor("#EF4444"));
                });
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
