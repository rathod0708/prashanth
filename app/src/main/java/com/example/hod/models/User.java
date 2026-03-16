package com.example.hod.models;

/**
 * Matches the Firebase Realtime Database users/{uid} schema exactly.
 *
 * users/{uid}
 *   emailId
 *   inchargeToSpace   – spaceId value (only for staff/faculty incharges)
 *   name
 *   passwordChanged   – boolean
 *   phoneNumber
 *   role              – e.g. "staff", "faculty", "hod"
 *   rollNo
 *   uid
 */
public class User {

    public String uid;
    public String name;
    public String emailId;
    public String phoneNumber;
    public String role;
    public String rollNo;
    public String inchargeToSpace;
    public boolean passwordChanged;

    public User() {}

    public User(String uid, String name, String emailId, String role) {
        this.uid     = uid;
        this.name    = name;
        this.emailId = emailId;
        this.role    = role;
    }

    /** Returns a display label for the role. */
    public String getRoleLabel() {
        if (role == null) return "User";
        switch (role.toLowerCase()) {
            case "staff":
            case "staffincharge": return "Staff Incharge";
            case "faculty":
            case "facultyincharge": return "Faculty Incharge";
            case "hod": return "Head of Department";
            case "labadmin": return "Lab Admin";
            default: return role;
        }
    }
}
