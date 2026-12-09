package com.tola.campuspool.student;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.Switch;
import android.widget.TextView;
import androidx.fragment.app.Fragment;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.R;
import com.tola.campuspool.RoleSelectActivity;
import com.tola.campuspool.util.ThemePrefs;

/** Profile tab: identity + the same-gender matching toggle, editable any time (not just at signup). */
public class ProfileFragment extends Fragment {

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_profile, container, false);

        TextView emailText = view.findViewById(R.id.profile_email_text);
        TextView phoneText = view.findViewById(R.id.profile_phone_text);
        Switch sameGenderSwitch = view.findViewById(R.id.profile_same_gender_switch);
        Switch darkModeSwitch = view.findViewById(R.id.profile_dark_mode_switch);
        Button logoutBtn = view.findViewById(R.id.btn_logout);

        String uid = FirebaseAuth.getInstance().getUid();
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        db.collection("students").document(uid).get().addOnSuccessListener(doc -> {
            emailText.setText(doc.getString("email"));
            phoneText.setText(doc.getString("phoneNumber"));
            Boolean sameGenderOnly = doc.getBoolean("matchSameGenderOnly");
            sameGenderSwitch.setChecked(sameGenderOnly != null && sameGenderOnly);
        });

        sameGenderSwitch.setOnCheckedChangeListener((btn, checked) ->
                db.collection("students").document(uid).update("matchSameGenderOnly", checked));

        darkModeSwitch.setChecked(ThemePrefs.isDarkMode(requireContext()));
        darkModeSwitch.setOnCheckedChangeListener((btn, checked) -> {
            ThemePrefs.setDarkMode(requireContext(), checked);
        });

        logoutBtn.setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            Intent intent = new Intent(requireActivity(), RoleSelectActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            requireActivity().finish();
        });

        return view;
    }
}