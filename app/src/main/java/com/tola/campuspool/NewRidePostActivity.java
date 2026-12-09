package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.model.Group;
import com.tola.campuspool.model.RideRequest;
import com.tola.campuspool.model.StudentProfile;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * The "add post" flow, reached via the FAB on RiderMainActivity. Pickup
 * stays locked to Mount Carmel College's real verified campus points
 * (Gate 1 / Gate 2) — that part is unchanged.
 *
 * Drop-off is now a REAL search-as-you-type picker (like Uber/Ola), backed
 * by Photon (https://photon.komoot.io) — an open, free geocoding API built
 * on OpenStreetMap data. No API key and no billing account needed, which
 * is why this is used instead of Google Places: MapLibre Native (the map
 * renderer used elsewhere in this app) doesn't do geocoding on its own,
 * and Photon is the free/no-key search backend that pairs with it.
 *
 * Typing 3+ characters into the drop-off field triggers a debounced query;
 * results appear as tappable rows below the field. Tapping one locks in
 * that place's real name + coordinates, which get saved on the
 * RideRequest exactly like the old hardcoded preset did.
 */
public class NewRidePostActivity extends AppCompatActivity {

    // Mount Carmel College, Bangalore — real campus location: 58 Palace Road,
    // Vasanthnagar, Bangalore 560052. Gate/block offsets are small
    // approximations around that center — walk the actual campus with a
    // phone GPS logger and replace with exact on-site readings before
    // relying on these for real geofencing.
    private static final Object[][] PRESETS = {
            {"Gate 1 (Main Entrance)", 12.993194, 77.588167},
            {"Gate 2 (Back Gate)",     12.992700, 77.588700}
    };

    // Bias search results toward Bangalore, since that's where the campus is.
    private static final double BIAS_LAT = 12.9716;
    private static final double BIAS_LON = 77.5946;
    private static final String PHOTON_URL = "https://photon.komoot.io/api/";

    private int selectedPresetIndex = 0;
    private String selectedVehicleType = "auto";

    // Currently selected drop-off — null until the user actually picks a
    // search result (posting is blocked until this is set).
    private String dropName = null;
    private double dropLat, dropLng;

    private final OkHttpClient http = new OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build();
    private final Handler debounceHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;

    private TextView dropoffLabel;
    private LinearLayout suggestionsContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_new_ride_post);

        TextView pickupLabel = findViewById(R.id.pickup_label);
        TextView capLabel = findViewById(R.id.group_cap_value);
        View gate1Btn = findViewById(R.id.btn_preset_gate1); // selectable tiles now, not Buttons
        View gate2Btn = findViewById(R.id.btn_preset_gate2);
        View autoOption = findViewById(R.id.option_vehicle_auto);
        View cabOption = findViewById(R.id.option_vehicle_cab);
        Button postBtn = findViewById(R.id.btn_post_ride);

        dropoffLabel = findViewById(R.id.dropoff_label);
        EditText dropoffSearch = findViewById(R.id.dropoff_search);
        suggestionsContainer = findViewById(R.id.drop_suggestions_container);

        // CHANGE — the gate tiles now show which one is selected (same highlight as Auto/Cab).
        gate1Btn.setOnClickListener(v -> {
            selectedPresetIndex = 0;
            pickupLabel.setText((String) PRESETS[0][0]);
            gate1Btn.setSelected(true);
            gate2Btn.setSelected(false);
        });
        gate2Btn.setOnClickListener(v -> {
            selectedPresetIndex = 1;
            pickupLabel.setText((String) PRESETS[1][0]);
            gate2Btn.setSelected(true);
            gate1Btn.setSelected(false);
        });
        gate1Btn.setSelected(true); // Gate 1 is the default

        dropoffSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (pendingSearch != null) debounceHandler.removeCallbacks(pendingSearch);

                String query = s.toString().trim();
                if (query.length() < 3) {
                    suggestionsContainer.removeAllViews();
                    suggestionsContainer.setVisibility(View.GONE);
                    return;
                }

                // Debounce: wait 400ms after the user stops typing before
                // actually hitting the network, so we're not firing a
                // request per keystroke.
                pendingSearch = () -> searchDestinations(query);
                debounceHandler.postDelayed(pendingSearch, 400);
            }

            @Override public void afterTextChanged(Editable s) { }
        });

        autoOption.setOnClickListener(v -> {
            selectedVehicleType = "auto";
            autoOption.setSelected(true);
            cabOption.setSelected(false);
            capLabel.setText(String.valueOf(Group.MAX_RIDERS_AUTO));
        });
        cabOption.setOnClickListener(v -> {
            selectedVehicleType = "cab";
            cabOption.setSelected(true);
            autoOption.setSelected(false);
            capLabel.setText(String.valueOf(Group.MAX_RIDERS_CAB));
        });
        autoOption.setSelected(true);

        postBtn.setOnClickListener(v -> postRide());
    }

    private void searchDestinations(String query) {
        HttpUrl url = HttpUrl.parse(PHOTON_URL).newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("limit", "5")
                .addQueryParameter("lat", String.valueOf(BIAS_LAT))
                .addQueryParameter("lon", String.valueOf(BIAS_LON))
                .build();

        Request request = new Request.Builder().url(url).build();

        http.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                // Silent fail on search — don't interrupt typing with a Toast
                // for every dropped character; user can just keep typing.
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                String body = response.body() != null ? response.body().string() : "";
                try {
                    JSONObject json = new JSONObject(body);
                    JSONArray features = json.optJSONArray("features");
                    runOnUiThread(() -> showSuggestions(features));
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        suggestionsContainer.removeAllViews();
                        suggestionsContainer.setVisibility(View.GONE);
                    });
                }
            }
        });
    }

    private void showSuggestions(JSONArray features) {
        suggestionsContainer.removeAllViews();

        if (features == null || features.length() == 0) {
            suggestionsContainer.setVisibility(View.GONE);
            return;
        }

        for (int i = 0; i < features.length(); i++) {
            JSONObject feature = features.optJSONObject(i);
            if (feature == null) continue;

            JSONObject properties = feature.optJSONObject("properties");
            JSONObject geometry = feature.optJSONObject("geometry");
            if (properties == null || geometry == null) continue;

            JSONArray coords = geometry.optJSONArray("coordinates"); // [lon, lat]
            if (coords == null || coords.length() < 2) continue;

            String name = properties.optString("name", "");
            String city = properties.optString("city", properties.optString("state", ""));
            if (name.isEmpty()) continue;

            String displayText = city.isEmpty() || city.equalsIgnoreCase(name) ? name : name + ", " + city;
            double lon = coords.optDouble(0);
            double lat = coords.optDouble(1);

            TextView row = new TextView(this);
            row.setText(displayText);
            row.setTextColor(getResources().getColor(R.color.paper));
            row.setTextSize(13);
            row.setPadding(16, 20, 16, 20);
            row.setBackgroundColor(getResources().getColor(R.color.ink_2));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = 2;
            row.setLayoutParams(params);

            row.setOnClickListener(v -> {
                dropName = name;
                dropLat = lat;
                dropLng = lon;
                dropoffLabel.setText(displayText);
                suggestionsContainer.removeAllViews();
                suggestionsContainer.setVisibility(View.GONE);
                ((EditText) findViewById(R.id.dropoff_search)).setText("");
            });

            suggestionsContainer.addView(row);
        }

        suggestionsContainer.setVisibility(suggestionsContainer.getChildCount() > 0 ? View.VISIBLE : View.GONE);
    }

    private void postRide() {
        if (dropName == null) {
            Toast.makeText(this, "Search and select a drop-off location", Toast.LENGTH_SHORT).show();
            return;
        }

        String uid = FirebaseAuth.getInstance().getUid();
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        db.collection("students").document(uid).get().addOnSuccessListener(doc -> {
            StudentProfile profile = doc.toObject(StudentProfile.class);
            String gender = profile != null ? profile.gender : "unspecified";
            String genderPref = (profile != null && profile.matchSameGenderOnly) ? "same" : "any";

            Object[] preset = PRESETS[selectedPresetIndex];

            RideRequest request = new RideRequest(
                    uid, profile != null ? profile.email : "Student",
                    (String) preset[0], (double) preset[1], (double) preset[2],
                    dropName, dropLat, dropLng,
                    genderPref, gender, selectedVehicleType
            );

            db.collection("rideRequests").add(request)
                    .addOnSuccessListener(ref -> {
                        Toast.makeText(this, "Posted — looking for your " + selectedVehicleType + " pool…", Toast.LENGTH_SHORT).show();
                        Intent intent = new Intent(this, MatchingActivity.class);
                        intent.putExtra("requestId", ref.getId());
                        startActivity(intent);
                        finish();
                    })
                    .addOnFailureListener(e ->
                            Toast.makeText(this, "Couldn't post: " + e.getMessage(), Toast.LENGTH_LONG).show());
        });
    }
}