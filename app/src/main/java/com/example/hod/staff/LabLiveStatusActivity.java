package com.example.hod.staff;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.campus_space_scheduler.R;
import com.example.hod.repository.FirebaseRepository;
import com.example.hod.utils.Result;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class LabLiveStatusActivity extends AppCompatActivity {

    private TextView tvStatus, tvCurrentSlot, tvRequester, tvPurpose, tvLabName;
    private LinearLayout bookedDetailsLayout;
    private String labId;
    private FirebaseRepository repo;
    private com.google.firebase.database.ValueEventListener liveStatusListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lab_live_status);

        tvStatus = findViewById(R.id.tvStatus);
        tvCurrentSlot = findViewById(R.id.tvCurrentSlot);
        tvRequester = findViewById(R.id.tvBookedByUser);
        tvPurpose = findViewById(R.id.tvBookingPurpose);
        tvLabName = findViewById(R.id.tvLabName);
        bookedDetailsLayout = findViewById(R.id.bookedDetailsLayout);

        labId = getIntent().getStringExtra("labId");
        if (labId == null || labId.isEmpty()) {
            Toast.makeText(this, "Error: missing Lab ID", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        repo = new FirebaseRepository();
        fetchLabName();
        startListeningForStatus();
    }

    private void fetchLabName() {
        repo.getSpaceDetails(labId, result -> {
            if (result instanceof Result.Success) {
                com.example.hod.models.Space space = ((Result.Success<com.example.hod.models.Space>) result).data;
                if (space != null) {
                    tvLabName.setText(space.getRoomName());
                }
            }
        });
    }

    private void startListeningForStatus() {
        Calendar calendar = Calendar.getInstance();
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        String currentDate = dateFormat.format(calendar.getTime());
        String currentTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(calendar.getTime());

        liveStatusListener = repo.getLiveSlotStatus(labId, currentDate, currentTime, result -> {
            if (result instanceof Result.Success) {
                com.example.hod.models.LiveStatusData data = ((Result.Success<com.example.hod.models.LiveStatusData>) result).data;
                updateUI(data);
            } else if (result instanceof Result.Error) {
                String errorMsg = ((Result.Error<?>) result).exception.getMessage();
                Toast.makeText(LabLiveStatusActivity.this, "Error: " + errorMsg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateUI(com.example.hod.models.LiveStatusData data) {
        if (data == null) {
            tvStatus.setText("No Schedule Today");
            tvStatus.setTextColor(getResources().getColor(android.R.color.darker_gray));
            tvCurrentSlot.setText("");
            bookedDetailsLayout.setVisibility(View.GONE);
            return;
        }

        tvStatus.setText(data.status);
        tvCurrentSlot.setText("Slot: " + (data.slotKey != null ? data.slotKey : "N/A"));

        // Match color to status
        if ("AVAILABLE".equalsIgnoreCase(data.status)) {
            tvStatus.setText("LAB FREE");
            tvStatus.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
            bookedDetailsLayout.setVisibility(View.GONE);
        } else if ("BOOKED".equalsIgnoreCase(data.status)) {
            tvStatus.setTextColor(getResources().getColor(android.R.color.holo_blue_dark));
            if (data.booking != null) {
                bookedDetailsLayout.setVisibility(View.VISIBLE);
                tvRequester.setText("By: " + (data.booking.getRequesterName() != null ? data.booking.getRequesterName() : data.booking.getBookedBy()));
                tvPurpose.setText("Purpose: " + data.booking.getPurpose());
            } else {
                bookedDetailsLayout.setVisibility(View.GONE);
            }
        } else if ("BLOCKED".equalsIgnoreCase(data.status)) {
            tvStatus.setText("BLOCKED BY STAFF");
            tvStatus.setTextColor(getResources().getColor(android.R.color.holo_orange_dark));
            bookedDetailsLayout.setVisibility(View.GONE);
        } else if ("OFF_HOURS".equalsIgnoreCase(data.status)) {
            tvStatus.setText("LAB CLOSED (OFF HOURS)");
            tvStatus.setTextColor(getResources().getColor(android.R.color.darker_gray));
            bookedDetailsLayout.setVisibility(View.GONE);
        } else {
            tvStatus.setTextColor(getResources().getColor(android.R.color.black));
            bookedDetailsLayout.setVisibility(View.GONE);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (liveStatusListener != null && repo != null) {
            Calendar calendar = Calendar.getInstance();
            SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            String currentDate = dateFormat.format(calendar.getTime());
            repo.removeLiveStatusListener(labId, currentDate, liveStatusListener);
        }
    }
}
