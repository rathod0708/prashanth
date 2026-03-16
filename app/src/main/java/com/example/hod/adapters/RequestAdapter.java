package com.example.hod.adapters;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.campus_space_scheduler.R;
import com.example.hod.models.Booking;
import com.example.hod.staff.RequestDetailActivity;
import com.example.hod.staff.StaffCompletedRequestDetailActivity;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

import java.util.List;

public class RequestAdapter extends RecyclerView.Adapter<RequestAdapter.RequestViewHolder> {

    private final Context context;
    private final List<Booking> bookingList;
    private final String mode;

    public RequestAdapter(Context context, List<Booking> bookingList, String mode) {
        this.context = context;
        this.bookingList = bookingList;
        this.mode = mode;
    }

    @NonNull
    @Override
    public RequestViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context)
                .inflate(R.layout.list_item_request, parent, false);
        return new RequestViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull RequestViewHolder holder, int position) {
        Booking booking = bookingList.get(position);
        if (booking == null) return;

        // Show UID initially while we fetch the real name
        holder.tvUsername.setText(booking.getBookedBy() != null ? booking.getBookedBy() : "Unknown");
        holder.tvLabName.setText(booking.getSpaceName() != null ? booking.getSpaceName() : "Unknown Space");

        String dateStr = booking.getDate() != null ? booking.getDate() : "";
        String timeStr = booking.getTimeSlot() != null ? booking.getTimeSlot() : "";
        holder.tvSlot.setText(dateStr + (dateStr.isEmpty() || timeStr.isEmpty() ? "" : " | ") + timeStr);

        String status = booking.getStatus() != null ? booking.getStatus() : "Pending";
        holder.tvStatus.setText(capitalizeWords(status.replace("_", " ")));
        applyStatusColor(holder.tvStatus, status);

        // Fetch real user name from RTDB users/{uid}/name
        String uid = booking.getBookedBy();
        if (uid != null && !uid.isEmpty()) {
            FirebaseDatabase.getInstance().getReference("users").child(uid).child("name")
                    .addListenerForSingleValueEvent(new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                            String name = snapshot.getValue(String.class);
                            if (name != null && !name.isEmpty()) {
                                holder.tvUsername.setText(name);
                            }
                        }
                        @Override
                        public void onCancelled(@NonNull DatabaseError error) { /* keep UID */ }
                    });
        }

        // On card click
        holder.itemView.setOnClickListener(v -> {
            Intent intent;
            if ("pending".equalsIgnoreCase(mode)) {
                intent = new Intent(context, RequestDetailActivity.class);
            } else if ("escalated".equalsIgnoreCase(mode)) {
                intent = new Intent(context, com.example.hod.hod.HodRequestDetailActivity.class);
            } else {
                intent = new Intent(context, StaffCompletedRequestDetailActivity.class);
            }
            intent.putExtra("booking", booking);
            intent.putExtra("requesterName", holder.tvUsername.getText().toString());
            context.startActivity(intent);
        });
    }

    private void applyStatusColor(TextView tv, String status) {
        if (status.toLowerCase().contains("rejected")) {
            tv.setTextColor(Color.parseColor("#EF4444"));
        } else if (status.equalsIgnoreCase("approved")) {
            tv.setTextColor(Color.parseColor("#10B981"));
        } else {
            tv.setTextColor(Color.parseColor("#F59E0B"));
        }
    }

    private String capitalizeWords(String str) {
        if (str == null || str.isEmpty()) return str;
        String[] words = str.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            if (!word.isEmpty()) sb.append(Character.toUpperCase(word.charAt(0)))
                    .append(word.substring(1).toLowerCase()).append(" ");
        }
        return sb.toString().trim();
    }

    @Override
    public int getItemCount() { return bookingList.size(); }

    static class RequestViewHolder extends RecyclerView.ViewHolder {
        TextView tvUsername, tvLabName, tvSlot, tvStatus;

        public RequestViewHolder(@NonNull View itemView) {
            super(itemView);
            tvUsername = itemView.findViewById(R.id.tvUsername);
            tvLabName  = itemView.findViewById(R.id.tvLabName);
            tvSlot     = itemView.findViewById(R.id.tvSlot);
            tvStatus   = itemView.findViewById(R.id.tvStatus);
        }
    }
}
