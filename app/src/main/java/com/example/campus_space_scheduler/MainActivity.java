package com.example.campus_space_scheduler;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.*;
import com.example.hod.hod.HodDashboardActivity;
import com.example.hod.staff.StaffDashboardActivity;
import androidx.appcompat.app.AlertDialog;

public class MainActivity extends AppCompatActivity {

    private FirebaseAuth mAuth;
    private DatabaseReference mDatabase;

    private TextView nameText;
    private TextView roleText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        nameText = findViewById(R.id.nameText);
        roleText = findViewById(R.id.roleText);

        mAuth = FirebaseAuth.getInstance();
        mDatabase = FirebaseDatabase.getInstance().getReference();

        checkUserSession();
    }

    private void checkUserSession() {
        FirebaseUser currentUser = mAuth.getCurrentUser();

        if (currentUser == null) {
            navigateTo(LoginActivity.class);
        } else {
            fetchUserRoleAndRedirect(currentUser.getUid());
        }
    }

    private void fetchUserRoleAndRedirect(String uid) {

        mDatabase.child("users").child(uid)
                .addListenerForSingleValueEvent(new ValueEventListener() {

                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {

                        if (!snapshot.exists()) {
                            mAuth.signOut();
                            navigateTo(LoginActivity.class);
                            return;
                        }

                        String role = snapshot.child("role").getValue(String.class);
                        String name = snapshot.child("name").getValue(String.class);

                        nameText.setText(name);
                        roleText.setText(role);

                        new Handler().postDelayed(() -> {
                            if ("hod".equalsIgnoreCase(role)) {
                                navigateTo(HodDashboardActivity.class);
                            } else if ("StaffIncharge".equalsIgnoreCase(role) || "staff".equalsIgnoreCase(role)) {
                                String inchargeToSpace = snapshot.child("inchargeToSpace").getValue(String.class);
                                Intent intent = new Intent(MainActivity.this, StaffDashboardActivity.class);
                                intent.putExtra("labId", inchargeToSpace != null ? inchargeToSpace : "lab1");
                                startActivity(intent);
                                finish();
                            } else if ("App admin".equals(role)) {
                                navigateTo(AdminActivity.class);
                            } else if ("Student".equals(role) || "Faculty".equals(role) || "Faculty Incharge".equals(role) || "Lab admin".equals(role)) {
                                navigateTo(BookingUserActivity.class);
                            } else {
                                navigateTo(LoginActivity.class);
                            }
                        }, 2000);
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Toast.makeText(MainActivity.this,
                                "Database Error: " + error.getMessage(),
                                Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void navigateTo(Class<?> destinationClass) {
        Intent intent = new Intent(MainActivity.this, destinationClass);
        startActivity(intent);
        finish();
    }
}