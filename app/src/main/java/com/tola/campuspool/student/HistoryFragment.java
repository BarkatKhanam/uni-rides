package com.tola.campuspool.student;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.R;

/** History tab: past completed pools this student rode in, most recent first. */
public class HistoryFragment extends Fragment {

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_history, container, false);

        RecyclerView list = view.findViewById(R.id.history_list);
        list.setLayoutManager(new LinearLayoutManager(getContext()));
        HistoryAdapter adapter = new HistoryAdapter();
        list.setAdapter(adapter);

        String uid = FirebaseAuth.getInstance().getUid();
        FirebaseFirestore.getInstance().collection("groups")
                .whereArrayContains("riderIds", uid)
                .whereEqualTo("status", "completed")
                .get()
                .addOnSuccessListener(snap -> adapter.submitList(snap.getDocuments()));

        return view;
    }
}
