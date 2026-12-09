package com.tola.campuspool.geofence;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Looper;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

/**
 * The piece that was missing before: nothing in the app ever actually asked
 * the device for its real GPS position. This wraps FusedLocationProviderClient
 * and writes the rider's live lat/lng onto their own students/{uid} doc every
 * ~10s while active, so features like the "find each other" radar can be
 * driven by real positions instead of hardcoded bearings/distances.
 *
 * Requires ACCESS_FINE_LOCATION already granted — check
 * LocationPermissionHelper.hasForegroundLocation() before calling start().
 */
public class LocationTracker {

    private final FusedLocationProviderClient client;
    private final LocationCallback callback;
    private boolean tracking = false;

    public LocationTracker(Context context) {
        client = LocationServices.getFusedLocationProviderClient(context);
        callback = new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult result) {
                if (result.getLastLocation() == null) return;
                pushLocation(result.getLastLocation().getLatitude(), result.getLastLocation().getLongitude());
            }
        };
    }

    @SuppressLint("MissingPermission") // caller is required to have checked permission first
    public void start() {
        if (tracking) return;
        tracking = true;
        LocationRequest request = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10_000L)
                .setMinUpdateIntervalMillis(5_000L)
                .build();
        client.requestLocationUpdates(request, callback, Looper.getMainLooper());
    }

    public void stop() {
        if (!tracking) return;
        tracking = false;
        client.removeLocationUpdates(callback);
    }

    private void pushLocation(double lat, double lng) {
        String uid = FirebaseAuth.getInstance().getUid();
        if (uid == null) return;
        Map<String, Object> liveLocation = new HashMap<>();
        liveLocation.put("lat", lat);
        liveLocation.put("lng", lng);
        liveLocation.put("updatedAtMillis", System.currentTimeMillis());
        FirebaseFirestore.getInstance().collection("students").document(uid)
                .update("liveLocation", liveLocation);
    }
}
