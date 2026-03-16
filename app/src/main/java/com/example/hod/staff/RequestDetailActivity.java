package com.example.hod.staff;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.campus_space_scheduler.R;
import com.example.hod.models.Booking;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;

import com.example.hod.models.User;
import com.example.hod.repository.FirebaseRepository;
import com.example.hod.utils.Result;

public class RequestDetailActivity extends AppCompatActivity {

    private FirebaseRepository repo;
    private Booking booking;

    private TextView tvUsername, tvLabName, tvDateTime, tvReason, tvLorLink;
    private EditText remarkBox;
    private Button btnApprove, btnReject, btnForward;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_request_detail);

        repo = new FirebaseRepository();
        booking = (Booking) getIntent().getSerializableExtra("booking");

        // UI Initialization
        tvUsername = findViewById(R.id.tvUsername);
        tvLabName = findViewById(R.id.tvLabName);
        tvDateTime = findViewById(R.id.tvDateTime);
        tvReason = findViewById(R.id.tvReason);
        tvLorLink = findViewById(R.id.tvLorLink);
        remarkBox = findViewById(R.id.remarkBox);

        btnApprove = findViewById(R.id.btnApprove);
        btnReject = findViewById(R.id.btnReject);
        btnForward = findViewById(R.id.btnForward);

        if (booking == null) {
            Toast.makeText(this, "Error: No booking data", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        loadDynamicData();
        setupClickListeners();
    }

    private void loadDynamicData() {
        // 1. Basic booking info
        tvDateTime.setText(booking.getDate() + " | " + booking.getTimeSlot());
        tvReason.setText(booking.getPurpose() != null ? booking.getPurpose() : "No reason provided");
        
        String lor = booking.getLorUpload();
        if (lor != null && !lor.isEmpty()) {
            tvLorLink.setText(lor);
            tvLorLink.setPaintFlags(tvLorLink.getPaintFlags() | android.graphics.Paint.UNDERLINE_TEXT_FLAG);
            tvLorLink.setTextColor(android.graphics.Color.parseColor("#BBDEFB"));
        } else {
            tvLorLink.setText("No LOR Link");
            tvLorLink.setPaintFlags(tvLorLink.getPaintFlags() & (~android.graphics.Paint.UNDERLINE_TEXT_FLAG));
            tvLorLink.setTextColor(android.graphics.Color.WHITE);
        }

        // 2. Fetch User Name
        if (booking.getBookedBy() != null) {
            repo.getUserDetails(booking.getBookedBy(), result -> {
                if (result instanceof Result.Success) {
                    User u = ((Result.Success<User>) result).data;
                    if (u != null && u.name != null) {
                        tvUsername.setText("User: " + u.name);
                    } else {
                        tvUsername.setText("User: " + booking.getBookedBy());
                    }
                }
            });
        }

        // 3. Fetch Lab Name (Chain: scheduleId -> spaceId -> spaces)
        if (booking.getScheduleId() != null) {
            repo.getSpaceIdFromSchedule(booking.getScheduleId(), result -> {
                if (result instanceof Result.Success) {
                    String spaceId = ((Result.Success<String>) result).data;
                    if (spaceId != null) {
                        repo.getSpaceDetails(spaceId, spaceResult -> {
                            if (spaceResult instanceof Result.Success) {
                                com.example.hod.models.Space space = ((Result.Success<com.example.hod.models.Space>) spaceResult).data;
                                if (space != null && space.getRoomName() != null) {
                                    tvLabName.setText("Lab: " + space.getRoomName());
                                }
                            }
                        });
                    }
                }
            });
        }
    }

    private void setupClickListeners() {
        tvLorLink.setOnClickListener(v -> {
            String url = tvLorLink.getText().toString();
            if (url != null && url.startsWith("http")) {
                try {
                    android.net.Uri uri = android.net.Uri.parse(url);
                    Intent intent = new Intent(Intent.ACTION_VIEW, uri);
                    startActivity(intent);
                } catch (Exception e) {
                    Toast.makeText(this, "Cannot open link: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(this, "Invalid or missing LOR link", Toast.LENGTH_SHORT).show();
            }
        });

        btnApprove.setOnClickListener(v -> {
            updateStatus("approved", "approved", false);
        });

        btnReject.setOnClickListener(v -> {
            updateStatus("rejected", "rejected", true);
        });

        btnForward.setOnClickListener(v -> {
            updateStatus("forwarded", "forwarded to faculty", true);
        });
    }

    private void updateStatus(String statusValue, String toastMsg, boolean requireRemarks) {
        String remarks = remarkBox.getText().toString().trim();
        
        if (requireRemarks && remarks.isEmpty()) {
            remarkBox.setError("Remarks are mandatory for this action");
            Toast.makeText(this, "Please provide remarks", Toast.LENGTH_SHORT).show();
            return;
        }

        // Using updateApprovalStatus logic if applicable, or direct setValue for now
        // Based on existing code, it was using child("status").setValue
        FirebaseDatabase.getInstance().getReference("bookings")
                .child(booking.getBookingId())
                .child("status").setValue(statusValue)
                .addOnSuccessListener(aVoid -> {
                    if (!remarks.isEmpty()) {
                        FirebaseDatabase.getInstance().getReference("bookings")
                                .child(booking.getBookingId())
                                .child("remark").setValue(remarks);
                    }
                    Toast.makeText(this, "Request " + toastMsg, Toast.LENGTH_SHORT).show();
                    finish();
                })
                .addOnFailureListener(e -> {
                    Toast.makeText(this, "Failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }
}
