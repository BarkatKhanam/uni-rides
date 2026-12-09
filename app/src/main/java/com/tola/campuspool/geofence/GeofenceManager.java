package com.tola.campuspool.geofence;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.google.android.gms.location.Geofence;
import com.google.android.gms.location.GeofencingClient;
import com.google.android.gms.location.GeofencingRequest;
import com.google.android.gms.location.LocationServices;

import java.util.Collections;

/** Registers a 100m geofence around a rider's boarding point once a group locks. */
public class GeofenceManager {

    public static void registerPickupGeofence(Context context, String groupId,
                                                double lat, double lng) {
        Geofence geofence = new Geofence.Builder()
                .setRequestId(groupId)
                .setCircularRegion(lat, lng, 100f) // 100 metre radius
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER | Geofence.GEOFENCE_TRANSITION_EXIT)
                .build();

        GeofencingRequest request = new GeofencingRequest.Builder()
                .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
                .addGeofence(geofence)
                .build();

        Intent intent = new Intent(context, GeofenceBroadcastReceiver.class);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        GeofencingClient client = LocationServices.getGeofencingClient(context);
        // requires ACCESS_FINE_LOCATION (+ ACCESS_BACKGROUND_LOCATION on Android 10+) granted at runtime
        client.addGeofences(request, pendingIntent)
                .addOnSuccessListener(unused -> Log.d("GeofenceManager", "Geofence registered for " + groupId))
                .addOnFailureListener(e -> Log.e("GeofenceManager", "Failed to register geofence", e));
    }
}
