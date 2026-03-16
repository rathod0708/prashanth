package com.example.hod.models;

import com.google.firebase.database.PropertyName;
import java.io.Serializable;

public class Booking implements Serializable {
    private String bookingId;
    private String Date; // Matching capitalized key in Firebase screenshot
    private String bookedBy;
    private String bookedTime;
    private String description;
    private boolean facultyInchargeApproval;
    private boolean hodApproval;
    private String lorUpload;
    private String purpose;
    private String scheduleId;
    private String slotStart;
    private String spaceName;
    private boolean staffApproval;
    private String status;
    private String remark;
    private String timeSlot;

    public Booking() {}

    @PropertyName("bookingId")
    public String getBookingId() { return bookingId; }
    @PropertyName("bookingId")
    public void setBookingId(String bookingId) { this.bookingId = bookingId; }

    @PropertyName("date")
    public String getDate() { return Date; }
    @PropertyName("date")
    public void setDate(String Date) { this.Date = Date; }

    public boolean isFacultyInchargeApproval() { return facultyInchargeApproval; }
    public void setFacultyInchargeApproval(boolean facultyInchargeApproval) { this.facultyInchargeApproval = facultyInchargeApproval; }

    public boolean isHodApproval() { return hodApproval; }
    public void setHodApproval(boolean hodApproval) { this.hodApproval = hodApproval; }

    public String getPurpose() { return purpose; }
    public void setPurpose(String purpose) { this.purpose = purpose; }

    public String getBookedBy() { return bookedBy; }
    public void setBookedBy(String bookedBy) { this.bookedBy = bookedBy; }

    public String getBookedTime() { return bookedTime; }
    public void setBookedTime(String bookedTime) { this.bookedTime = bookedTime; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getLorUpload() { return lorUpload; }
    public void setLorUpload(String lorUpload) { this.lorUpload = lorUpload; }

    public String getSlotStart() { return slotStart; }
    public void setSlotStart(String slotStart) { this.slotStart = slotStart; }

    public String getSpaceName() { return spaceName; }
    public void setSpaceName(String spaceName) { this.spaceName = spaceName; }

    public String getTimeSlot() { return timeSlot; }
    public void setTimeSlot(String timeSlot) { this.timeSlot = timeSlot; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }

    public boolean isStaffApproval() { return staffApproval; }
    public void setStaffApproval(boolean staffApproval) { this.staffApproval = staffApproval; }
}
