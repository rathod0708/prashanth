package com.example.hod.staff;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.CalendarView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.campus_space_scheduler.R;
import com.example.hod.repository.FirebaseRepository;
import com.example.hod.utils.Result;
import com.google.firebase.database.DataSnapshot;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class ViewScheduleActivity extends AppCompatActivity {

    private String labId;
    private LinearLayout slotsContainer;
    private TextView tvSelectedDate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_view_schedule);

        CalendarView calendarView = findViewById(R.id.calendarView);
        tvSelectedDate = findViewById(R.id.tvSelectedDate);
        slotsContainer = findViewById(R.id.slotsContainer);

        labId = getIntent().getStringExtra("labId");
        if (labId == null || labId.isEmpty()) {
            Toast.makeText(this, "Error: missing Lab ID", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        calendarView.setOnDateChangeListener((view, year, month, dayOfMonth) -> {
            Calendar cal = Calendar.getInstance();
            cal.set(year, month, dayOfMonth);
            
            String displayDate = new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(cal.getTime());
            tvSelectedDate.setText("Schedule for: " + displayDate);

            String dateFormatted = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.getTime());
            fetchScheduleForDate(dateFormatted);
        });
        
        // Load for today by default
        Calendar today = Calendar.getInstance();
        String todayFormatted = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(today.getTime());
        tvSelectedDate.setText("Schedule for: " + new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(today.getTime()));
        fetchScheduleForDate(todayFormatted);
    }

    private void fetchScheduleForDate(String date) {
        slotsContainer.removeAllViews();

        FirebaseRepository repo = new FirebaseRepository();
        repo.getSchedulesForLab(labId, date, result -> {
            if (result instanceof Result.Success) {
                DataSnapshot snapshot = ((Result.Success<DataSnapshot>) result).data;
                if (snapshot != null && snapshot.exists()) {
                    for (DataSnapshot slotSnapshot : snapshot.getChildren()) {
                        String slotKey = slotSnapshot.getKey();
                        String status = slotSnapshot.child("status").getValue(String.class);
                        String startTime = slotSnapshot.child("start").getValue(String.class);
                        String endTime = slotSnapshot.child("end").getValue(String.class);

                        if (status != null) {
                            addSlotView(startTime, endTime, status, date);
                        }
                    }
                } else {
                    Toast.makeText(ViewScheduleActivity.this, "No specific schedule found for " + date, Toast.LENGTH_SHORT).show();
                }
            } else if (result instanceof Result.Error) {
                Toast.makeText(ViewScheduleActivity.this, "Error fetching schedule.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void addSlotView(String start, String end, String status, String date) {
        View view = LayoutInflater.from(this).inflate(R.layout.item_slot, slotsContainer, false);
        
        TextView tvTimeRange = view.findViewById(R.id.tvTimeRange);
        TextView tvStatus = view.findViewById(R.id.tvStatus);

        String timeText = (start != null ? start : "") + " – " + (end != null ? end : "");
        tvTimeRange.setText(timeText);
        
        tvStatus.setText(status);
        
        // Navigation Logic
        String upperStatus = status.toUpperCase();
        if (upperStatus.equals("BOOKED") || upperStatus.equals("USED") || upperStatus.equals("UNUSED") 
            || upperStatus.equals("CANCELLED") || upperStatus.equals("REJECTED")) {
            
            view.setOnClickListener(v -> {
                Toast.makeText(this, "Loading booking details...", Toast.LENGTH_SHORT).show();
                FirebaseRepository repo = new FirebaseRepository();
                repo.getBookingForSlot(labId, date, timeText, result -> {
                    if (result instanceof Result.Success) {
                        com.example.hod.models.Booking booking = ((Result.Success<com.example.hod.models.Booking>) result).data;
                        if (booking != null) {
                            android.content.Intent intent = new android.content.Intent(this, StaffCompletedRequestDetailActivity.class);
                            intent.putExtra("booking", booking);
                            // We might need to resolve requester name if not in model, 
                            // but adapter logic uses UID if name empty.
                            intent.putExtra("requesterName", booking.getBookedBy()); 
                            startActivity(intent);
                        } else {
                            Toast.makeText(this, "No booking record found for this slot.", Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        Toast.makeText(this, "Error loading booking.", Toast.LENGTH_SHORT).show();
                    }
                });
            });
        }

        // Status mapping to colors
        int color;
        switch (upperStatus) {
            case "AVAILABLE":
                color = Color.parseColor("#4CAF50");
                break;
            case "BLOCKED":
                color = Color.parseColor("#9E9E9E");
                break;
            case "BOOKED":
                color = Color.parseColor("#F44336");
                break;
            case "USED":
                color = Color.parseColor("#2196F3");
                break;
            case "UNUSED":
                color = Color.parseColor("#BDBDBD");
                break;
            case "CANCELLED":
                color = Color.parseColor("#FF9800");
                break;
            case "REJECTED":
                color = Color.parseColor("#EF4444");
                break;
            default:
                color = Color.parseColor("#9E9E9E");
                break;
        }

        GradientDrawable bg = (GradientDrawable) ContextCompat.getDrawable(this, R.drawable.status_pill_bg);
        if (bg != null) {
            bg = (GradientDrawable) bg.mutate();
            bg.setColor(color);
            tvStatus.setBackground(bg);
        }

        slotsContainer.addView(view);
    }
}
