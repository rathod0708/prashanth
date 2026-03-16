package com.example.hod.staff;

import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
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

public class PendingRequestsActivity extends AppCompatActivity {

    private RecyclerView requestsRecyclerView;
    private ProgressBar progressBar;
    private TextView noRequestsTextView;
    private RequestAdapter requestAdapter;
    private List<Booking> bookingList;
    private String labId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pending_requests);

        labId = getIntent().getStringExtra("labId");
        if (labId == null || labId.isEmpty()) {
            Toast.makeText(this, "Error: missing Lab ID", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        requestsRecyclerView = findViewById(R.id.requestsRecyclerView);
        progressBar = findViewById(R.id.progressBar);
        noRequestsTextView = findViewById(R.id.noRequestsTextView);

        requestsRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        bookingList = new ArrayList<>();
        requestAdapter = new RequestAdapter(this, bookingList, "pending");
        requestsRecyclerView.setAdapter(requestAdapter);

        loadPendingRequests();
    }

    private void loadPendingRequests() {
        progressBar.setVisibility(View.VISIBLE);
        FirebaseRepository repo = new FirebaseRepository();
        repo.observePendingRequests(labId, result -> {
            if (result instanceof Result.Success) {
                bookingList.clear();
                List<Booking> fetchedBookings = ((Result.Success<List<Booking>>) result).data;
                if (fetchedBookings != null) {
                    bookingList.addAll(fetchedBookings);
                }

                progressBar.setVisibility(View.GONE);
                if (bookingList.isEmpty()) {
                    noRequestsTextView.setVisibility(View.VISIBLE);
                    requestsRecyclerView.setVisibility(View.GONE);
                } else {
                    noRequestsTextView.setVisibility(View.GONE);
                    requestsRecyclerView.setVisibility(View.VISIBLE);
                    requestAdapter.notifyDataSetChanged();
                }
            } else if (result instanceof Result.Error) {
                progressBar.setVisibility(View.GONE);
                String errorMsg = ((Result.Error<List<Booking>>) result).exception.getMessage();
                Toast.makeText(PendingRequestsActivity.this, "Failed to load requests: " + errorMsg, Toast.LENGTH_LONG).show();
            }
        });
    }
}
