package com.example.hod.staff;

import android.os.Bundle;
import android.widget.CalendarView;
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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_view_schedule);

        CalendarView calendarView = findViewById(R.id.calendarView);
        TextView tvSelectedDate = findViewById(R.id.tvSelectedDate);
        TextView tvSlot1 = findViewById(R.id.tvSlot1);
        TextView tvSlot2 = findViewById(R.id.tvSlot2);

        labId = getIntent().getStringExtra("labId");
        if (labId == null || labId.isEmpty()) {
            Toast.makeText(this, "Error: missing Lab ID", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        calendarView.setOnDateChangeListener((view, year, month, dayOfMonth) -> {
            String dateStr = dayOfMonth + "/" + (month + 1) + "/" + year;
            tvSelectedDate.setText("Schedule for: " + dateStr);

            Calendar cal = Calendar.getInstance();
            cal.set(year, month, dayOfMonth);
            String dateFormatted = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(cal.getTime());

            fetchScheduleForDate(dateFormatted, tvSlot1, tvSlot2);
        });
    }

    private void fetchScheduleForDate(String date, TextView tvSlot1, TextView tvSlot2) {
        // Reset to default available layout
        updateSlot(tvSlot1, "0900", false);
        updateSlot(tvSlot2, "0930", false);

        FirebaseRepository repo = new FirebaseRepository();
        repo.getSchedulesForLab(labId, date, result -> {
            if (result instanceof Result.Success) {
                DataSnapshot snapshot = ((Result.Success<DataSnapshot>) result).data;
                if (snapshot != null && snapshot.exists()) {
                    // Pull explicit slots based on schema (e.g. 0900 -> status).
                    // Example checks for 0900 and 0930 strictly for demo given current static TVs
                    
                    String slot1Status = "AVAILABLE";
                    if(snapshot.hasChild("0900") && snapshot.child("0900").hasChild("status")) {
                         slot1Status = snapshot.child("0900").child("status").getValue(String.class);
                    }
                    
                    String slot2Status = "AVAILABLE";
                    if(snapshot.hasChild("0930") && snapshot.child("0930").hasChild("status")) {
                         slot2Status = snapshot.child("0930").child("status").getValue(String.class);
                    }

                    boolean isSlot1Booked = "BLOCKED".equalsIgnoreCase(slot1Status);
                    boolean isSlot2Booked = "BLOCKED".equalsIgnoreCase(slot2Status);

                    updateSlot(tvSlot1, "09:00 - 09:30", isSlot1Booked);
                    updateSlot(tvSlot2, "09:30 - 10:00", isSlot2Booked);
                } else {
                    Toast.makeText(ViewScheduleActivity.this, "No specific schedule found for " + date, Toast.LENGTH_SHORT).show();
                    // Still update UI to show available if no schedule
                    updateSlot(tvSlot1, "09:00 - 09:30", false);
                    updateSlot(tvSlot2, "09:30 - 10:00", false);
                }
            } else if (result instanceof Result.Error) {
                Toast.makeText(ViewScheduleActivity.this, "Error fetching schedule.", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void updateSlot(TextView textView, String timeRange, boolean isBooked) {
        if (isBooked) {
            textView.setText(timeRange + " : Booked");
            textView.setTextColor(ContextCompat.getColor(this, R.color.status_booked));
        } else {
            textView.setText(timeRange + " : Available");
            textView.setTextColor(ContextCompat.getColor(this, R.color.status_available));
        }
    }
}
