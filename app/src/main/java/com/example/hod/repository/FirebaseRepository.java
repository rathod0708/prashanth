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
import java.util.Collections;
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

    public ValueEventListener getLiveSlotStatus(String spaceId, String currentDate, String currentTime, Callback<com.example.hod.models.LiveStatusData> callback) {
        String scheduleId = spaceId + "_" + currentDate;
        Log.d("FirebaseRepo", "Listening for live status on: " + scheduleId + " at " + currentTime);

        ValueEventListener listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!snapshot.exists()) {
                    callback.onComplete(new Result.Success<>(null));
                    return;
                }

                DataSnapshot slotsSnapshot = snapshot.child("slots");
                String matchedSlotKey = null;
                String status = "AVAILABLE";

                for (DataSnapshot slotSnap : slotsSnapshot.getChildren()) {
                    String slotKey = slotSnap.getKey(); // e.g. "09:00 - 10:00"
                    if (slotKey != null && isTimeInSlot(currentTime, slotKey)) {
                        matchedSlotKey = slotKey;
                        status = slotSnap.child("status").getValue(String.class);
                        break;
                    }
                }

                if (matchedSlotKey == null) {
                    callback.onComplete(new Result.Success<>(new com.example.hod.models.LiveStatusData("OFF_HOURS", null, null, currentDate)));
                    return;
                }

                final String finalStatus = status;
                final String finalSlot = matchedSlotKey;

                if ("BOOKED".equalsIgnoreCase(status)) {
                    // Fetch booking details
                    getBookingForSlot(spaceId, currentDate, finalSlot, bookingResult -> {
                        if (bookingResult instanceof Result.Success) {
                            com.example.hod.models.Booking b = ((Result.Success<com.example.hod.models.Booking>) bookingResult).data;
                            callback.onComplete(new Result.Success<>(new com.example.hod.models.LiveStatusData(finalStatus, b, finalSlot, currentDate)));
                        } else {
                            callback.onComplete(new Result.Success<>(new com.example.hod.models.LiveStatusData(finalStatus, null, finalSlot, currentDate)));
                        }
                    });
                } else {
                    callback.onComplete(new Result.Success<>(new com.example.hod.models.LiveStatusData(finalStatus, null, finalSlot, currentDate)));
                }
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onComplete(new Result.Error<>(error.toException()));
            }
        };

        schedulesRef.child(scheduleId).addValueEventListener(listener);
        return listener;
    }

    private boolean isTimeInSlot(String currentTime, String slotRange) {
        try {
            // range format: "HH:mm - HH:mm" or "HH:mm-HH:mm"
            String[] parts = slotRange.split("-");
            if (parts.length != 2) return false;

            String startStr = parts[0].trim();
            String endStr = parts[1].trim();

            int current = timeToMinutes(currentTime);
            int start = timeToMinutes(startStr);
            int end = timeToMinutes(endStr);

            // Handle midnight wrap if necessary, but lab hours are usually within same day
            if (end == 0) end = 1440; // 00:00 is end of day

            return current >= start && current < end;
        } catch (Exception e) {
            return false;
        }
    }

    private int timeToMinutes(String time) {
        String[] parts = time.split(":");
        return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
    }

    @Deprecated
    public void getDynamicLiveStatus(String spaceId, String currentDate, String timeSlot, Callback<String> callback) {
        // Use getLiveSlotStatus instead for real-time and range support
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

    public void removeLiveStatusListener(String spaceId, String currentDate, ValueEventListener listener) {
        String scheduleId = spaceId + "_" + currentDate;
        schedulesRef.child(scheduleId).removeEventListener(listener);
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

    public void getSpaceIdFromSchedule(String scheduleId, Callback<String> callback) {
        schedulesRef.child(scheduleId).child("spaceId")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            callback.onComplete(new Result.Success<>(snapshot.getValue(String.class)));
                        } else {
                            callback.onComplete(new Result.Success<>(null));
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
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

    public void getUserDetails(String uid, Callback<User> callback) {
        usersRef.child(uid).addListenerForSingleValueEvent(new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (snapshot.exists()) {
                    User u = snapshot.getValue(User.class);
                    if (u != null) u.uid = snapshot.getKey();
                    callback.onComplete(new Result.Success<>(u));
                } else {
                    callback.onComplete(new Result.Success<>(null));
                }
            }
            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                callback.onComplete(new Result.Error<>(error.toException()));
            }
        });
    }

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

        // 1. Resolve room name first for the details node
        getSpaceDetails(spaceId, spaceResult -> {
            if (spaceResult instanceof Result.Success) {
                Space space = ((Result.Success<Space>) spaceResult).data;
                String roomName = (space != null) ? space.getRoomName() : "Unknown";

                // 2. Fetch User Info for details node
                getUserDetails(uid, userResult -> {
                    if (userResult instanceof Result.Success) {
                        User user = ((Result.Success<User>) userResult).data;
                        if (user != null) {
                            // 3. Prepare the new labAdminsDetails entry
                            DatabaseReference detailsRef = FirebaseDatabase.getInstance().getReference("labAdminsDetails").push();
                            String labAdminId = detailsRef.getKey();

                            com.example.hod.models.LabAdminDetail details = new com.example.hod.models.LabAdminDetail(
                                    labAdminId,
                                    uid,
                                    user.name,
                                    roomName,
                                    spaceId,
                                    user.phoneNumber != null ? user.phoneNumber : "N/A",
                                    user.emailId,
                                    user.rollNo
                            );

                            // 4. Atomic update
                            Map<String, Object> updates = new HashMap<>();
                            updates.put("/users/" + uid + "/role", "labAdmin");
                            updates.put("/users/" + uid + "/inchargeToSpace", spaceId);
                            updates.put("/labAdminsDetails/" + labAdminId, details);

                            Log.d("FirebaseRepo", "Performing multi-node update for admin promotion: " + uid);
                            
                            FirebaseDatabase.getInstance().getReference().updateChildren(updates)
                                    .addOnSuccessListener(aVoid -> {
                                        Log.d("FirebaseRepo", "Admin promotion successful. Triggering schedule regeneration.");
                                        generateWeeklySchedule(roomName, spaceId, callback);
                                    })
                                    .addOnFailureListener(e -> {
                                        Log.e("FirebaseRepo", "Admin promotion failed: " + e.getMessage());
                                        callback.onComplete(new Result.Error<>(e));
                                    });
                        } else {
                            callback.onComplete(new Result.Error<>(new Exception("User not found")));
                        }
                    } else {
                        callback.onComplete(new Result.Error<>(((Result.Error<?>) userResult).exception));
                    }
                });
            } else {
                callback.onComplete(new Result.Error<>(((Result.Error<?>) spaceResult).exception));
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

    public void generateWeeklySchedule(String labName, String spaceId, Callback<Void> callback) {
        FirebaseDatabase.getInstance().getReference("labAdminsDetails")
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        List<com.example.hod.models.LabAdminDetail> admins = new ArrayList<>();
                        for (DataSnapshot child : snapshot.getChildren()) {
                            com.example.hod.models.LabAdminDetail admin = child.getValue(com.example.hod.models.LabAdminDetail.class);
                            if (admin != null) {
                                boolean isMatch = spaceId.equals(admin.spaceId);
                                if (!isMatch && admin.spaceId == null && labName.equalsIgnoreCase(admin.labName)) {
                                    child.getRef().child("spaceId").setValue(spaceId);
                                    isMatch = true;
                                }
                                if (isMatch) admins.add(admin);
                            }
                        }

                        if (admins.isEmpty()) {
                            Log.d("FirebaseRepo", "generateWeeklySchedule Result: No admins found for " + labName);
                            // Clear schedule node
                            FirebaseDatabase.getInstance().getReference("labAdminWeeklySchedule").child(labName).removeValue()
                                    .addOnCompleteListener(t -> callback.onComplete(new Result.Error<>(new Exception("No admins assigned to this lab. Cannot generate schedule."))));
                            return;
                        }

                        Log.d("FirebaseRepo", "generateWeeklySchedule Result: found " + admins.size() + " matches. Generating...");

                        // 2. Sort stable by UID
                        Collections.sort(admins, (a1, a2) -> a1.uid.compareTo(a2.uid));

                        // 3. Prepare generation
                        String[] days = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
                        Map<String, Object> weeklyUpdates = new HashMap<>();

                        for (int i = 0; i < days.length; i++) {
                            String day = days[i];
                            boolean isWeekend = (day.equals("Saturday") || day.equals("Sunday"));
                            
                            // Rotate starting admin Day-by-Day (Monday starts from Admin 0, Tuesday from Admin 1...)
                            int adminStartIndex = i % admins.size();
                            
                            if (!isWeekend) {
                                // Weekday Blocks: 5-7 (2h), 7-9 (2h), 9-12 (3h)
                                String[][] weekdayBlocks = {
                                    {"17:00-18:00", "18:00-19:00"},
                                    {"19:00-20:00", "20:00-21:00"},
                                    {"21:00-22:00", "22:00-23:00", "23:00-00:00"}
                                };
                                assignBlocksAdvanced(weeklyUpdates, labName, day, weekdayBlocks, admins, adminStartIndex);
                            } else {
                                // Weekend Blocks: 8-12 (4h), 12-4 (4h), 4-8 (4h), 8-12 (4h)
                                String[][] weekendBlocks = {
                                    {"08:00-09:00", "09:00-10:00", "10:00-11:00", "11:00-12:00"},
                                    {"12:00-13:00", "13:00-14:00", "14:00-15:00", "15:00-16:00"},
                                    {"16:00-17:00", "17:00-18:00", "18:00-19:00", "19:00-20:00"},
                                    {"20:00-21:00", "21:00-22:00", "22:00-23:00", "23:00-00:00"}
                                };
                                assignBlocksAdvanced(weeklyUpdates, labName, day, weekendBlocks, admins, adminStartIndex);
                            }
                        }

                        // 4. Atomic Write (Delete old, then update)
                        DatabaseReference weeklyRef = FirebaseDatabase.getInstance().getReference("labAdminWeeklySchedule").child(labName);
                        weeklyRef.removeValue().addOnCompleteListener(task -> {
                            FirebaseDatabase.getInstance().getReference().updateChildren(weeklyUpdates)
                                    .addOnSuccessListener(aVoid -> {
                                        Log.d("FirebaseRepo", "Weekly schedule auto-generated and saved for " + labName);
                                        callback.onComplete(new Result.Success<>(null));
                                    })
                                    .addOnFailureListener(e -> callback.onComplete(new Result.Error<>(e)));
                        });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onComplete(new Result.Error<>(error.toException()));
                    }
                });
    }

    private void assignBlocksAdvanced(Map<String, Object> updates, String labName, String day, String[][] blocks, 
                                      List<com.example.hod.models.LabAdminDetail> admins, int startIndex) {
        for (int b = 0; b < blocks.length; b++) {
            com.example.hod.models.LabAdminDetail assigned = admins.get((startIndex + b) % admins.size());
            for (String slot : blocks[b]) {
                Map<String, Object> slotData = new HashMap<>();
                slotData.put("slotTime", slot);
                slotData.put("labAdminId", assigned.labAdminId);
                slotData.put("uid", assigned.uid);
                slotData.put("name", assigned.name);
                slotData.put("rollNo", assigned.rollNo);
                
                updates.put("/labAdminWeeklySchedule/" + labName + "/" + day + "/" + slot, slotData);
            }
        }
    }

    public void getLabAdminWeeklySchedule(String labName, String day, Callback<List<Map<String, String>>> callback) {
        FirebaseDatabase.getInstance().getReference("labAdminWeeklySchedule")
                .child(labName).child(day)
                .addValueEventListener(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        Log.d("LabAdminSchedule", "onDataChange: snapshot exists=" + snapshot.exists() + " for path: " + snapshot.getRef().getPath());
                        List<Map<String, String>> slots = new ArrayList<>();
                        if (!snapshot.exists()) {
                            callback.onComplete(new Result.Success<>(slots));
                            return;
                        }

                        for (DataSnapshot child : snapshot.getChildren()) {
                            Map<String, Object> data = (Map<String, Object>) child.getValue();
                            if (data != null) {
                                Map<String, String> map = new HashMap<>();
                                map.put("slot", String.valueOf(data.get("slotTime")));
                                map.put("name", String.valueOf(data.get("name")));
                                map.put("rollNo", String.valueOf(data.get("rollNo")));
                                map.put("uid", String.valueOf(data.get("uid")));
                                slots.add(map);
                            }
                        }
                        
                        Collections.sort(slots, (s1, s2) -> s1.get("slot").compareTo(s2.get("slot")));
                        callback.onComplete(new Result.Success<>(slots));
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onComplete(new Result.Error<>(error.toException()));
                    }
                });
    }

    public void removeFromLabAdmin(String uid, String labName, String spaceId, Callback<Void> callback) {
        if (uid == null || labName == null || spaceId == null) {
            callback.onComplete(new Result.Error<>(new Exception("Missing required fields for removal")));
            return;
        }

        // 1. Find the admin detail record by uid and spaceId
        FirebaseDatabase.getInstance().getReference("labAdminsDetails")
                .orderByChild("uid").equalTo(uid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        String labAdminIdToDelete = null;
                        for (DataSnapshot child : snapshot.getChildren()) {
                            com.example.hod.models.LabAdminDetail det = child.getValue(com.example.hod.models.LabAdminDetail.class);
                            if (det != null && spaceId.equals(det.spaceId)) {
                                labAdminIdToDelete = child.getKey();
                                break;
                            }
                        }

                        // 2. Perform atomic updates
                        Map<String, Object> updates = new HashMap<>();
                        updates.put("/users/" + uid + "/role", "user");
                        updates.put("/users/" + uid + "/inchargeToSpace", null);
                        if (labAdminIdToDelete != null) {
                            updates.put("/labAdminsDetails/" + labAdminIdToDelete, null);
                        }

                        Log.d("FirebaseRepo", "Performing atomic removal of lab admin: " + uid);
                        FirebaseDatabase.getInstance().getReference().updateChildren(updates)
                                .addOnSuccessListener(aVoid -> {
                                    Log.d("FirebaseRepo", "Removal successful. Regenerating schedule.");
                                    generateWeeklySchedule(labName, spaceId, callback);
                                })
                                .addOnFailureListener(e -> {
                                    Log.e("FirebaseRepo", "Removal failed: " + e.getMessage());
                                    callback.onComplete(new Result.Error<>(e));
                                });
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        callback.onComplete(new Result.Error<>(error.toException()));
                    }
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

            return booking;
        } catch (Exception e) {
            Log.e("FirebaseRepo", "safeParseBooking failed for " + snapshot.getKey() + ": " + e.getMessage());
            return null;
        }
    }

    private String safeStr(DataSnapshot parent, String key) {
        DataSnapshot child = parent.child(key);
        if (!child.exists()) return null;
        Object val = child.getValue();
        if (val == null) return null;
        if (val instanceof String) return (String) val;
        return val.toString();
    }
}
