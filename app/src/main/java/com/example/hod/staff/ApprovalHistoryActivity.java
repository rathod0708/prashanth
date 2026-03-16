package com.example.hod.staff;

import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.campus_space_scheduler.R;
import com.example.hod.adapters.RequestAdapter;
import com.example.hod.models.Booking;
import com.example.hod.repository.FirebaseRepository;
import com.example.hod.utils.Result;
import com.google.firebase.database.DataSnapshot;

import java.util.ArrayList;
import java.util.List;

public class ApprovalHistoryActivity extends AppCompatActivity {

    private RecyclerView historyRecyclerView;
    private ProgressBar progressBar;
    private TextView noHistoryTextView;
    private RequestAdapter requestAdapter;
    private List<Booking> bookingList;
    private String labId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setContentView(R.layout.activity_approval_history);

            labId = getIntent().getStringExtra("labId");
            if (labId == null || labId.isEmpty()) {
                android.util.Log.w("ApprovalHistory", "labId not provided, showing all approvals.");
                labId = null;
            }

            historyRecyclerView = findViewById(R.id.historyRecyclerView);
            progressBar = findViewById(R.id.progressBar);
            noHistoryTextView = findViewById(R.id.noHistoryTextView);

            if (historyRecyclerView == null) throw new RuntimeException("historyRecyclerView not found in layout");
            if (progressBar == null) throw new RuntimeException("progressBar not found in layout");
            if (noHistoryTextView == null) throw new RuntimeException("noHistoryTextView not found in layout");

            historyRecyclerView.setLayoutManager(new LinearLayoutManager(this));
            bookingList = new ArrayList<>();
            requestAdapter = new RequestAdapter(this, bookingList, "history");
            historyRecyclerView.setAdapter(requestAdapter);

            loadApprovalHistory();
        } catch (Exception e) {
            new AlertDialog.Builder(this)
                    .setTitle("ApprovalHistory Crash")
                    .setMessage(e.getClass().getSimpleName() + ": " + e.getMessage())
                    .setPositiveButton("OK", (d, w) -> finish())
                    .show();
        }
    }

    private void loadApprovalHistory() {
        try {
            progressBar.setVisibility(View.VISIBLE);
            FirebaseRepository repo = new FirebaseRepository();
            repo.observeApprovals(labId, result -> {
                try {
                    if (result instanceof Result.Success) {
                        bookingList.clear();
                        List<Booking> fetchedBookings = ((Result.Success<List<Booking>>) result).data;
                        if (fetchedBookings != null) {
                            bookingList.addAll(fetchedBookings);
                        }
                        progressBar.setVisibility(View.GONE);
                        if (bookingList.isEmpty()) {
                            noHistoryTextView.setVisibility(View.VISIBLE);
                            historyRecyclerView.setVisibility(View.GONE);
                        } else {
                            noHistoryTextView.setVisibility(View.GONE);
                            historyRecyclerView.setVisibility(View.VISIBLE);
                            requestAdapter.notifyDataSetChanged();
                        }
                    } else if (result instanceof Result.Error) {
                        progressBar.setVisibility(View.GONE);
                        String errorMsg = ((Result.Error<List<Booking>>) result).exception.getMessage();
                        new AlertDialog.Builder(ApprovalHistoryActivity.this)
                                .setTitle("Firebase Error")
                                .setMessage(errorMsg)
                                .setPositiveButton("OK", null)
                                .show();
                    }
                } catch (Exception e) {
                    new AlertDialog.Builder(ApprovalHistoryActivity.this)
                            .setTitle("Callback Crash")
                            .setMessage(e.getClass().getSimpleName() + ": " + e.getMessage())
                            .setPositiveButton("OK", null)
                            .show();
                }
            });
        } catch (Exception e) {
            new AlertDialog.Builder(this)
                    .setTitle("Load Crash")
                    .setMessage(e.getClass().getSimpleName() + ": " + e.getMessage())
                    .setPositiveButton("OK", (d, w) -> finish())
                    .show();
        }
    }
}
