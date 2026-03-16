package com.example.hod.repository;

import androidx.annotation.NonNull;

import android.util.Log;

import com.example.hod.firebase.FirebaseClient;
import com.example.hod.models.Booking;
import com.example.hod.models.Space;
import com.example.hod.models.User;
import com.example.hod.utils.Result;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class FirebaseRepository {

    public interface Callback<T> {
        void onComplete(Result<T> result);
    }

    private final DatabaseReference bookingsRef;
    private final DatabaseReference schedulesRef;
    private final DatabaseReference spacesRef;
    private final DatabaseReference usersRef;

    public FirebaseRepository() {
        FirebaseClient client = FirebaseClient.getInstance();
        bookingsRef = client.bookingsRef();
        schedulesRef = client.schedulesRef();
        spacesRef = client.spacesRef();
        usersRef = client.usersRef();
    }

    // region Bookings

    public void getPendingBookings(Callback<List<Booking>> callback) {

        bookingsRef.orderByChild("status").equalTo("pending")
                .addListenerForSingleValueEvent(new ValueEventListener() {

                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {

                        List<Booking> bookings = new ArrayList<>();

                        for (DataSnapshot child : snapshot.getChildren()) {

                            Booking booking = child.getValue(Booking.class);

                            if (booking != null) {

                                if (booking.getBookingId() == null) {
                                    booking.setBookingId(child.getKey());
                                }

                                if (booking.getBookedBy() == null) {
                                    booking.setBookedBy("Unknown User");
                                }

                                bookings.add(booking);
                            }
                        }

                        callback.onComplete(new Result.Success<>(bookings));
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onComplete(new Result.Error<>(error.toException()));
                    }
                });
    }

    /**
     * Updates approval fields in bookings/{bookingId}.
     *
     * DB schema: flat fields facultyInchargeApproval (bool), hodApproval (bool).
     * There is NO staffApproval field — staff action moves status to forwarded_to_faculty.
     *
     * Status transitions:
     *   staff  + approved  → status = "forwarded_to_faculty"
     *   staff  + rejected  → status = "rejected"
     *   faculty + approved  → status = "forwarded_to_hod", facultyInchargeApproval = true
     *   faculty + rejected  → status = "rejected"
     *   hod    + approved  → status = "approved",  hodApproval = true
     *   hod    + rejected  → status = "rejected"
     */
    public void updateApprovalStatus(String bookingId,
                                     String role,
                                     boolean approved,
                                     String remark,
                                     Callback<Void> callback) {

        Map<String, Object> updates = new HashMap<>();

        if (!approved) {
            // Any role rejecting → immediate rejected
            updates.put("status", "rejected");
            if (remark != null) updates.put("remark", remark);
        } else {
            switch (role.toLowerCase()) {
                case "staff":
                    // Staff has no approval field in DB – just forward
                    updates.put("status", "forwarded_to_faculty");
                    break;
                case "faculty":
                    updates.put("facultyInchargeApproval", true);
                    updates.put("status", "forwarded_to_hod");
                    break;
                case "hod":
                    updates.put("hodApproval", true);
                    updates.put("status", "approved");
                    break;
            }
            if (remark != null) updates.put("remark", remark);
        }

        bookingsRef.child(bookingId).updateChildren(updates, (error, ref) -> {
            if (error != null) {
                callback.onComplete(new Result.Error<>(error.toException()));
            } else {
                callback.onComplete(new Result.Success<>(null));
            }
        });
    }

    public void getBookingForSlot(String spaceId, String date, String timeRange, Callback<Booking> callback) {
        String scheduleId = spaceId + "_" + date;
        bookingsRef.orderByChild("scheduleId").equalTo(scheduleId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        for (DataSnapshot child : snapshot.getChildren()) {
                            Booking b = safeParseBooking(child);
                            // Compare time range (e.g. "09:00 - 10:00")
                            if (b != null && timeRange.equalsIgnoreCase(b.getTimeSlot())) {
                                callback.onComplete(new Result.Success<>(b));
                                return;
                            }
                        }
                        callback.onComplete(new Result.Success<>(null));
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onComplete(new Result.Error<>(error.toException()));
                    }
                });
    }

    // endregion

    // region Schedules

    /**
     * Loads slot map for the given hall name (space roomName) and date.
     */
    public void getSlotsForHallAndDate(String hallName,
                                       String date,
                                       Callback<Map<String, Boolean>> callback) {
        spacesRef.orderByChild("roomName").equalTo(hallName)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (!snapshot.exists()) {
                            callback.onComplete(new Result.Success<>(new HashMap<>()));
                            return;
                        }

                        for (DataSnapshot spaceSnapshot : snapshot.getChildren()) {
                            String spaceKey = spaceSnapshot.getKey();
                            if (spaceKey == null) {
                                continue;
                            }
                            String scheduleKey = spaceKey + "_" + date;
                            schedulesRef.child(scheduleKey).child("slots")
                                    .addListenerForSingleValueEvent(new ValueEventListener() {
                                        @Override
                                        public void onDataChange(@NonNull DataSnapshot snapshot) {
                                            Map<String, Boolean> slots = new HashMap<>();
                                            for (DataSnapshot slotSnapshot : snapshot.getChildren()) {
                                                Boolean booked = slotSnapshot.getValue(Boolean.class);
                                                slots.put(slotSnapshot.getKey(),
                                                        booked != null && booked);
                                            }
                                            callback.onComplete(new Result.Success<>(slots));
                                        }

                                        @Override
                                        public void onCancelled(@NonNull DatabaseError error) {
                                            callback.onComplete(new Result.Error<>(error.toException()));
                                        }
                                    });
                            break;
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onComplete(new Result.Error<>(error.toException()));
                    }
                });
    }

    // endregion

    // region Stability Pass Additions

    // region Live Status (Dynamic from Schedules)

    public void getDynamicLiveStatus(String spaceId, String currentDate, String timeSlot, Callback<String> callback) {
        String scheduleId = spaceId + "_" + currentDate;
        Log.d("FirebaseRepo", "Checking Dynamic LiveStatus for scheduleId: " + scheduleId + ", slot: " + timeSlot);

        schedulesRef.child(scheduleId).child("slots").child(timeSlot).child("status")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            String status = snapshot.getValue(String.class);
                            Log.d("FirebaseRepo", "Dynamic LiveStatus fetched: " + status);
                            if ("BLOCKED".equals(status)) {
                                callback.onComplete(new Result.Success<>("Occupied"));
                            } else if ("AVAILABLE".equals(status)) {
                                callback.onComplete(new Result.Success<>("Free"));
                            } else {
                                callback.onComplete(new Result.Success<>(status));
                            }
                        } else {
                            Log.d("FirebaseRepo", "No schedule found for slot: " + timeSlot);
                            callback.onComplete(new Result.Success<>("No schedule found"));
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.e("FirebaseRepo", "Failed to fetch Dynamic LiveStatus: " + error.getMessage());
                        callback.onComplete(new Result.Error<>(error.toException()));
                    }
                });
    }

    public void getSpaceDetails(String spaceId, Callback<Space> callback) {
        Log.d("FirebaseRepo", "Fetching Space Details for spaceId: " + spaceId);
        spacesRef.child(spaceId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        Log.d("FirebaseRepo", "Space details fetched. Exists: " + snapshot.exists());
                        if (snapshot.exists()) {
                            callback.onComplete(new Result.Success<>(snapshot.getValue(Space.class)));
                        } else {
                            callback.onComplete(new Result.Success<>(null));
                        }
                    }
                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.e("FirebaseRepo", "Failed to fetch Space Details: " + error.getMessage());
                        callback.onComplete(new Result.Error<>(error.toException()));
                    }
                });
    }

    public void updateSpaceDetails(String spaceId, Space space, Callback<Void> callback) {
        Log.d("FirebaseRepo", "Updating Space Details for spaceId: " + spaceId);
        spacesRef.child(spaceId)
                .setValue(space).addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        Log.d("FirebaseRepo", "Space details updated successfully.");
                        callback.onComplete(new Result.Success<>(null));
                    } else {
                        Log.e("FirebaseRepo", "Failed to update Space Details", task.getException());
                        callback.onComplete(new Result.Error<>(task.getException()));
                    }
                });
    }

    public void getLabAdmin(String labId, Callback<String> callback) {
        Log.d("FirebaseRepo", "Fetching Admin from approvalHierarchy for labId: " + labId);
        // Note: From the schema, it looks like approvalHierarchy/labs/<labId> or /halls/<spaceId>
        // Depending on the role of the space. Let's assume it stores the admin UID or Name directly.
        FirebaseDatabase.getInstance().getReference("approvalHierarchy").child("labs").child(labId)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        Log.d("FirebaseRepo", "Lab admin hierarchy fetched. Exists: " + snapshot.exists());
                        if (snapshot.exists()) {
                            // Assuming the node value is the admin's UID or Name
                            String adminIdentifier = snapshot.getValue(String.class);
                            callback.onComplete(new Result.Success<>(adminIdentifier));
                        } else {
                            callback.onComplete(new Result.Success<>("Admin Not Assigned"));
                        }
                    }
                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Log.e("FirebaseRepo", "Failed to fetch Admin: " + error.getMessage());
                        callback.onComplete(new Result.Error<>(error.toException()));
                    }
                });
    }

    public void getSchedulesForLab(String labId, String date, Callback<DataSnapshot> callback) {
        String scheduleKey = labId + "_" + date;
        Log.d("FirebaseRepo", "Fetching Schedules for scheduleKey: " + scheduleKey);
        
        schedulesRef.child(scheduleKey).child("slots")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                         Log.d("FirebaseRepo", "Schedules fetched. Exists: " + snapshot.exists());
                         callback.onComplete(new Result.Success<>(snapshot));
                    }
                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                         Log.e("FirebaseRepo", "Failed to fetch schedules: " + error.getMessage());
                         callback.onComplete(new Result.Error<>(error.toException()));
                    }
                });
    }

    public void observeApprovals(String labId, Callback<List<Booking>> callback) {
         Log.d("FirebaseRepo", "Observing Approvals for labId: " + labId);
         bookingsRef.addValueEventListener(new ValueEventListener() {
             @Override
             public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                 Log.d("FirebaseRepo", "Approvals fetched. Count: " + dataSnapshot.getChildrenCount());
                 List<Booking> bookingList = new ArrayList<>();
                 for (DataSnapshot snapshot : dataSnapshot.getChildren()) {
                     Booking booking = safeParseBooking(snapshot);
                     if (booking != null && booking.getStatus() != null) {
                         String status = booking.getStatus().toLowerCase();
                         if (status.equals("approved") || status.equals("rejected") || status.equals("forwarded")) {
                             bookingList.add(booking);
                         }
                     }
                 }
                 callback.onComplete(new Result.Success<>(bookingList));
             }
             @Override
             public void onCancelled(@NonNull DatabaseError databaseError) {
                 Log.e("FirebaseRepo", "Failed to fetch approvals: " + databaseError.getMessage());
                 callback.onComplete(new Result.Error<>(databaseError.toException()));
             }
         });
    }

    public void observePendingRequests(String labId, Callback<List<Booking>> callback) {
        Log.d("FirebaseRepo", "Observing Pending Requests for labId: " + labId);

        bookingsRef.addValueEventListener(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot dataSnapshot) {
                Log.d("FirebaseRepo", "All bookings fetched. Count: " + dataSnapshot.getChildrenCount());

                // Step 1: Collect all bookings with status == pending
                List<Booking> pendingBookings = new ArrayList<>();
                for (DataSnapshot snapshot : dataSnapshot.getChildren()) {
                    Booking booking = safeParseBooking(snapshot);
                    if (booking != null
                            && booking.getStatus() != null
                            && booking.getStatus().equalsIgnoreCase("pending")) {
                        pendingBookings.add(booking);
                    }
                }

                Log.d("FirebaseRepo", "Pending status bookings: " + pendingBookings.size());

                // If no labId filter, return all pending bookings directly
                if (labId == null || labId.isEmpty()) {
                    callback.onComplete(new Result.Success<>(pendingBookings));
                    return;
                }

                // If no pending bookings, short-circuit
                if (pendingBookings.isEmpty()) {
                    callback.onComplete(new Result.Success<>(new ArrayList<>()));
                    return;
                }

                // Step 2: For each pending booking, look up schedules/{scheduleId}/spaceId
                //         and include only if spaceId == labId
                List<Booking> matched = new ArrayList<>();
                java.util.concurrent.atomic.AtomicInteger remaining =
                        new java.util.concurrent.atomic.AtomicInteger(pendingBookings.size());

                for (Booking booking : pendingBookings) {
                    String scheduleId = booking.getScheduleId();

                    if (scheduleId == null || scheduleId.isEmpty()) {
                        // No scheduleId → cannot match; decrement and maybe fire callback
                        if (remaining.decrementAndGet() == 0) {
                            Log.d("FirebaseRepo", "Matched pending for labId=" + labId + ": " + matched.size());
                            callback.onComplete(new Result.Success<>(matched));
                        }
                        continue;
                    }

                    schedulesRef.child(scheduleId).child("spaceId")
                            .addListenerForSingleValueEvent(new ValueEventListener() {
                                @Override
                                public void onDataChange(@NonNull DataSnapshot spaceSnap) {
                                    String spaceId = spaceSnap.getValue(String.class);
                                    Log.d("FirebaseRepo", "scheduleId=" + scheduleId
                                            + " spaceId=" + spaceId + " labId=" + labId);
                                    if (labId.equals(spaceId)) {
                                        synchronized (matched) {
                                            matched.add(booking);
                                        }
                                    }
                                    if (remaining.decrementAndGet() == 0) {
                                        Log.d("FirebaseRepo", "Matched pending for labId=" + labId
                                                + ": " + matched.size());
                                        callback.onComplete(new Result.Success<>(matched));
                                    }
                                }

                                @Override
                                public void onCancelled(@NonNull DatabaseError error) {
                                    Log.e("FirebaseRepo", "Schedule lookup failed: " + error.getMessage());
                                    if (remaining.decrementAndGet() == 0) {
                                        callback.onComplete(new Result.Success<>(matched));
                                    }
                                }
                            });
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError databaseError) {
                Log.e("FirebaseRepo", "Failed to fetch bookings: " + databaseError.getMessage());
                callback.onComplete(new Result.Error<>(databaseError.toException()));
            }
        });
    }

    // endregion

    public void getLabAdmins(String spaceId, Callback<List<User>> callback) {
        usersRef.orderByChild("role").equalTo("labAdmin")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        List<User> list = new ArrayList<>();
                        for (DataSnapshot child : snapshot.getChildren()) {
                            User u = child.getValue(User.class);
                            if (u != null && spaceId.equals(u.inchargeToSpace)) {
                                u.uid = child.getKey();
                                list.add(u);
                            }
                        }
                        callback.onComplete(new Result.Success<>(list));
                    }
                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onComplete(new Result.Error<>(error.toException()));
                    }
                });
    }

    public void searchUser(String name, String rollNo, Callback<User> callback) {
        usersRef.orderByChild("rollNo").equalTo(rollNo)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        for (DataSnapshot child : snapshot.getChildren()) {
                            User u = child.getValue(User.class);
                            if (u != null && name.equalsIgnoreCase(u.name)) {
                                u.uid = child.getKey();
                                callback.onComplete(new Result.Success<>(u));
                                return;
                            }
                        }
                        callback.onComplete(new Result.Success<>(null));
                    }
                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onComplete(new Result.Error<>(error.toException()));
                    }
                });
    }

    public void updateToLabAdmin(String uid, String spaceId, Callback<Void> callback) {
        if (uid == null) {
            callback.onComplete(new Result.Error<>(new Exception("UID is null")));
            return;
        }
        Map<String, Object> updates = new HashMap<>();
        updates.put("role", "labAdmin");
        updates.put("inchargeToSpace", spaceId);
        
        Log.d("FirebaseRepo", "Updating user " + uid + " to labAdmin for space " + spaceId);
        
        usersRef.child(uid).updateChildren(updates).addOnCompleteListener(task -> {
            if (task.isSuccessful()) {
                Log.d("FirebaseRepo", "User update successful");
                callback.onComplete(new Result.Success<>(null));
            } else {
                Log.e("FirebaseRepo", "User update failed: " + task.getException().getMessage());
                callback.onComplete(new Result.Error<>(task.getException()));
            }
        });
    }

    public void assignLabAdminToSlot(String spaceId, String date, String slotKey, String adminId, Callback<Void> callback) {
        String scheduleId = spaceId + "_" + date;
        schedulesRef.child(scheduleId).child("slots").child(slotKey).child("labAdminId").setValue(adminId)
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) callback.onComplete(new Result.Success<>(null));
                    else callback.onComplete(new Result.Error<>(task.getException()));
                });
    }

    private Booking safeParseBooking(DataSnapshot snapshot) {
        try {
            Booking booking = new Booking();
            booking.setBookingId(safeStr(snapshot, "bookingId"));
            if (booking.getBookingId() == null) booking.setBookingId(snapshot.getKey());
            booking.setBookedBy(safeStr(snapshot, "bookedBy"));
            booking.setDate(safeStr(snapshot, "date"));
            booking.setDescription(safeStr(snapshot, "description"));
            booking.setPurpose(safeStr(snapshot, "purpose"));
            booking.setSlotStart(safeStr(snapshot, "slotStart"));
            booking.setSpaceName(safeStr(snapshot, "spaceName"));
            booking.setStatus(safeStr(snapshot, "status"));
            booking.setTimeSlot(safeStr(snapshot, "timeSlot"));
            booking.setRemark(safeStr(snapshot, "remark"));
            booking.setScheduleId(safeStr(snapshot, "scheduleId"));
            booking.setLorUpload(safeStr(snapshot, "lorUpload"));

            // Boolean approval fields (Firebase stores as boolean, not nested)
            DataSnapshot facSnap = snapshot.child("facultyInchargeApproval");
            if (facSnap.exists()) {
                Boolean b = facSnap.getValue(Boolean.class);
                booking.setFacultyInchargeApproval(b != null && b);
            }
            DataSnapshot hodSnap = snapshot.child("hodApproval");
            if (hodSnap.exists()) {
                Boolean b = hodSnap.getValue(Boolean.class);
                booking.setHodApproval(b != null && b);
            }

            // Nested bookedTime: {date: "...", time: "..."}
            // Already handled by the Map<String,String> field via Firebase deserialization
            // but safeParseBooking manually sets fields so we skip it here – it's cosmetic only.

            return booking;
        } catch (Exception e) {
            Log.e("FirebaseRepo", "safeParseBooking failed for " + snapshot.getKey() + ": " + e.getMessage());
            return null;
        }
    }

    /** Reads a child value as String without crashing if it's a nested HashMap. */
    private String safeStr(DataSnapshot parent, String key) {
        DataSnapshot child = parent.child(key);
        if (!child.exists()) return null;
        Object val = child.getValue();
        if (val == null) return null;
        if (val instanceof String) return (String) val;
        // For nested objects / booleans / numbers, convert to string representation
        return val.toString();
    }
}
