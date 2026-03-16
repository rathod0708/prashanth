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

    private TextView tvStatus, tvCurrentSlot, tvBookedBy;
    private LinearLayout bookedDetailsLayout;
    private String labId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lab_live_status);

        tvStatus = findViewById(R.id.tvStatus);
        tvCurrentSlot = findViewById(R.id.tvCurrentSlot);
        tvBookedBy = findViewById(android.R.id.text1); 
        bookedDetailsLayout = findViewById(R.id.bookedDetailsLayout);

        labId = getIntent().getStringExtra("labId");
        if (labId == null || labId.isEmpty()) {
            Toast.makeText(this, "Error: missing Lab ID", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        fetchLiveStatus();
    }

    private void fetchLiveStatus() {
        Calendar calendar = Calendar.getInstance();
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
        String currentDate = dateFormat.format(calendar.getTime());

        // Calculate time slot format: HH:mm -> HHMM (nearest 30m)
        int hour = calendar.get(Calendar.HOUR_OF_DAY);
        int minute = calendar.get(Calendar.MINUTE);
        
        int slotMinute = (minute >= 30) ? 30 : 0;
        String timeSlot = String.format(Locale.getDefault(), "%02d%02d", hour, slotMinute);
        
        // Calculate the readable display format (e.g. 09:00 - 09:30)
        String displayStart = String.format(Locale.getDefault(), "%02d:%02d", hour, slotMinute);
        int endHour = hour;
        int endMinute = slotMinute + 30;
        if (endMinute >= 60) {
            endHour++;
            endMinute = 0;
        }
        String displayEnd = String.format(Locale.getDefault(), "%02d:%02d", endHour, endMinute);
        String displaySlot = displayStart + " - " + displayEnd;

        FirebaseRepository repo = new FirebaseRepository();
        repo.getDynamicLiveStatus(labId, currentDate, timeSlot, result -> {
            if (result instanceof Result.Success) {
                String status = ((Result.Success<String>) result).data;
                tvStatus.setText(status);
                tvCurrentSlot.setText("Current Slot: " + displaySlot);

                if ("Occupied".equalsIgnoreCase(status)) {
                    tvStatus.setTextColor(getResources().getColor(android.R.color.holo_red_dark));
                    // Note: BookedDetails logic (who booked it) depends on querying the bookings node. 
                    // Hide for now as LiveStatus only checks space occupancy.
                    bookedDetailsLayout.setVisibility(View.GONE);
                } else if ("Free".equalsIgnoreCase(status)) {
                    tvStatus.setTextColor(getResources().getColor(android.R.color.holo_green_dark));
                    bookedDetailsLayout.setVisibility(View.GONE);
                } else {
                    tvStatus.setTextColor(getResources().getColor(android.R.color.darker_gray));
                    bookedDetailsLayout.setVisibility(View.GONE);
                }
            } else if (result instanceof Result.Error) {
                String errorMsg = ((Result.Error<String>) result).exception.getMessage();
                Toast.makeText(LabLiveStatusActivity.this, "Error fetching live status: " + errorMsg, Toast.LENGTH_LONG).show();
            }
        });
    }
}
