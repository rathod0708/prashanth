package com.example.hod.hod;

import android.content.Intent;
import android.os.Bundle;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.example.campus_space_scheduler.LoginActivity;
import com.example.campus_space_scheduler.R;
import com.example.hod.firebase.FirebaseClient;
import com.example.hod.utils.Result;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ValueEventListener;

public class HodProfileActivity extends AppCompatActivity {

    private TextView tvAvatarInitial, tvName, tvRole, tvEmail, tvPhone;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_hod_profile);

        tvAvatarInitial = findViewById(R.id.tvAvatarInitial);
        tvName = findViewById(R.id.tvName);
        tvRole = findViewById(R.id.tvRole);
        tvEmail = findViewById(R.id.tvEmail);
        tvPhone = findViewById(R.id.tvPhone);

        ImageButton btnBack = findViewById(R.id.btnBack);
        btnBack.setOnClickListener(v -> finish());

        findViewById(R.id.btnLogout).setOnClickListener(v -> logout());

        loadProfile();
    }

    private void loadProfile() {
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser == null) {
            Toast.makeText(this, "Not logged in", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        String uid = currentUser.getUid();
        
        FirebaseClient.getInstance().usersRef().child(uid)
                .addListenerForSingleValueEvent(new ValueEventListener() {
                    @Override
                    public void onDataChange(@NonNull DataSnapshot snapshot) {
                        if (snapshot.exists()) {
                            String name = snapshot.child("name").getValue(String.class);
                            String email = snapshot.child("emailId").getValue(String.class);
                            String phone = snapshot.child("phoneNumber").getValue(String.class);
                            String role = snapshot.child("role").getValue(String.class);

                            tvName.setText(name != null ? name : "—");
                            tvEmail.setText(email != null ? email : "—");
                            tvPhone.setText(phone != null ? phone : "—");
                            tvRole.setText(formatRole(role));

                            if (name != null && !name.isEmpty()) {
                                tvAvatarInitial.setText(String.valueOf(name.charAt(0)).toUpperCase());
                            } else {
                                tvAvatarInitial.setText("H");
                            }
                        } else {
                            Toast.makeText(HodProfileActivity.this, "Profile not found", Toast.LENGTH_SHORT).show();
                        }
                    }

                    @Override
                    public void onCancelled(@NonNull DatabaseError error) {
                        Toast.makeText(HodProfileActivity.this, "Failed to load profile", Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private String formatRole(String role) {
        if (role == null) return "Head of Department";
        if (role.equalsIgnoreCase("hod")) return "Head of Department";
        return role;
    }

    private void logout() {
        FirebaseDatabase.getInstance().goOffline();
        FirebaseAuth.getInstance().signOut();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
