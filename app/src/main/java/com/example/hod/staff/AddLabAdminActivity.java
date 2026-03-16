package com.example.hod.staff;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.campus_space_scheduler.R;
import com.example.hod.models.User;
import com.example.hod.repository.FirebaseRepository;
import com.example.hod.utils.Result;
import com.google.android.material.button.MaterialButton;

public class AddLabAdminActivity extends AppCompatActivity {

    private String labId;
    private EditText etName, etRoll;
    private View userResultCard;
    private TextView tvResultLabel;
    private MaterialButton btnAddAsAdmin;
    private User selectedUser;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_lab_admin);

        labId = getIntent().getStringExtra("labId");
        if (labId == null) {
            finish();
            return;
        }

        etName = findViewById(R.id.etSearchName);
        etRoll = findViewById(R.id.etSearchRoll);
        MaterialButton btnSearch = findViewById(R.id.btnSearch);
        userResultCard = findViewById(R.id.userResultCard);
        tvResultLabel = findViewById(R.id.tvResultLabel);
        btnAddAsAdmin = findViewById(R.id.btnAddAsAdmin);

        btnSearch.setOnClickListener(v -> searchUser());
        btnAddAsAdmin.setOnClickListener(v -> addAsAdmin());
    }

    private void searchUser() {
        String name = etName.getText().toString().trim();
        String roll = etRoll.getText().toString().trim();

        if (name.isEmpty() || roll.isEmpty()) {
            Toast.makeText(this, "Please enter both name and roll number", Toast.LENGTH_SHORT).show();
            return;
        }

        userResultCard.setVisibility(View.GONE);
        tvResultLabel.setVisibility(View.GONE);
        btnAddAsAdmin.setVisibility(View.GONE);
        selectedUser = null;

        FirebaseRepository repo = new FirebaseRepository();
        repo.searchUser(name, roll, result -> {
            if (result instanceof Result.Success) {
                User u = ((Result.Success<User>) result).data;
                if (u != null) {
                    showFoundUser(u);
                } else {
                    Toast.makeText(this, "User not found", Toast.LENGTH_SHORT).show();
                }
            } else {
                Toast.makeText(this, "Search failed", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showFoundUser(User u) {
        selectedUser = u;
        tvResultLabel.setVisibility(View.VISIBLE);
        userResultCard.setVisibility(View.VISIBLE);
        
        TextView tvName = userResultCard.findViewById(R.id.tvAdminName);
        TextView tvRoll = userResultCard.findViewById(R.id.tvAdminRoll);
        
        tvName.setText(u.name);
        tvRoll.setText(u.getRoleLabel() + " • " + u.rollNo);

        userResultCard.setOnClickListener(v -> {
            userResultCard.setActivated(true); // Visual feedback
            btnAddAsAdmin.setVisibility(View.VISIBLE);
        });
    }

    private void addAsAdmin() {
        if (selectedUser == null) return;

        android.util.Log.d("AddAdmin", "Attempting to add user. Name: " + selectedUser.name + ", UID: " + selectedUser.uid + ", LabId: " + labId);

        if ("labAdmin".equalsIgnoreCase(selectedUser.role)) {
            Toast.makeText(this, "Already Lab Admin", Toast.LENGTH_SHORT).show();
            return;
        }

        FirebaseRepository repo = new FirebaseRepository();
        repo.updateToLabAdmin(selectedUser.uid, labId, result -> {
            if (result instanceof Result.Success) {
                android.util.Log.d("AddAdmin", "Update successful");
                Toast.makeText(this, "Lab Admin Added Successfully", Toast.LENGTH_SHORT).show();
                finish();
            } else {
                Exception e = ((Result.Error<?>) result).exception;
                String msg = e != null ? e.getMessage() : "Unknown error";
                android.util.Log.e("AddAdmin", "Update failed: " + msg);
                Toast.makeText(this, "Failed to add lab admin: " + msg, Toast.LENGTH_LONG).show();
            }
        });
    }
}
