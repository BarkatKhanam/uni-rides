package com.tola.campuspool.driver;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import androidx.fragment.app.Fragment;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.R;
import com.tola.campuspool.RoleSelectActivity;
import com.tola.campuspool.util.ThemePrefs;

import java.util.Locale;

/** Profile tab: this driver's own info (name editable), verification status, rating, and trip count. */
public class DriverProfileFragment extends Fragment {

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_driver_profile, container, false);

        EditText nameInput = view.findViewById(R.id.driver_profile_name);
        TextView phoneText = view.findViewById(R.id.driver_profile_phone);
        TextView autoText = view.findViewById(R.id.driver_profile_auto);
        TextView statusText = view.findViewById(R.id.driver_profile_status);
        TextView ratingText = view.findViewById(R.id.driver_profile_rating);
        TextView tripsText = view.findViewById(R.id.driver_profile_trips);
        Switch darkModeSwitch = view.findViewById(R.id.driver_profile_dark_mode_switch);
        Button saveNameBtn = view.findViewById(R.id.btn_save_driver_name);
        Button logoutBtn = view.findViewById(R.id.btn_driver_logout);

        String uid = FirebaseAuth.getInstance().getUid();
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        if (uid != null) {
            db.collection("drivers").document(uid).get().addOnSuccessListener(doc -> {
                if (getContext() == null) return;
                nameInput.setText(doc.getString("name"));
                phoneText.setText(doc.getString("phoneNumber"));
                autoText.setText(doc.getString("autoNumber"));
                String status = doc.getString("verificationStatus");
                statusText.setText("verified".equals(status) ? "✅ Verified" : "⏳ Pending verification");
                Double rating = doc.getDouble("rating");
                Long trips = doc.getLong("totalTrips");
                ratingText.setText(rating != null ? String.format(Locale.US, "%.1f★", rating) : "—");
                tripsText.setText(trips != null ? String.valueOf(trips) : "0");
            });
        }

        // ADDITION — lets the driver correct/update their name any time,
        // instead of it being permanently stuck at whatever they typed
        // (or the old "New Driver" placeholder) at signup.
        if (saveNameBtn != null) {
            saveNameBtn.setOnClickListener(v -> {
                String newName = nameInput.getText().toString().trim();
                if (newName.isEmpty()) {
                    Toast.makeText(getContext(), "Name can't be empty", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (uid == null) return;
                db.collection("drivers").document(uid).update("name", newName)
                        .addOnSuccessListener(unused -> Toast.makeText(getContext(), "Name updated", Toast.LENGTH_SHORT).show())
                        .addOnFailureListener(e -> Toast.makeText(getContext(), "Couldn't update: " + e.getMessage(), Toast.LENGTH_LONG).show());
            });
        }

        if (darkModeSwitch != null) {
            darkModeSwitch.setChecked(ThemePrefs.isDarkMode(requireContext()));
            darkModeSwitch.setOnCheckedChangeListener((btn, checked) -> {
                ThemePrefs.setDarkMode(requireContext(), checked);
            });
        }

        if (logoutBtn != null) {
            logoutBtn.setOnClickListener(v -> {
                FirebaseAuth.getInstance().signOut();
                Intent intent = new Intent(requireActivity(), RoleSelectActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                requireActivity().finish();
            });
        }

        return view;
    }
}