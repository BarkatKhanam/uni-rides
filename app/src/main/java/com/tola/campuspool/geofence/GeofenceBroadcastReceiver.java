package com.tola.campuspool.geofence;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import com.google.android.gms.location.Geofence;
import com.google.android.gms.location.GeofenceStatusCodes;
import com.google.android.gms.location.GeofencingEvent;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.database.FirebaseDatabase;

import java.util.List;

/**
 * Fires when a rider's own phone enters/exits the geofence registered
 * around their boarding point (see GeofenceManager.registerPickupGeofence).
 *
 * This is the real mechanism behind "Karan is 100m away from the pickup
 * point" in the prototype — we're tracking each rider's own phone, not the
 * auto (there's no driver-side app feeding real vehicle GPS in this build).
 */
public class GeofenceBroadcastReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        GeofencingEvent event = GeofencingEvent.fromIntent(intent);
        if (event == null || event.hasError()) {
            return; // GeofenceStatusCodes.getStatusCodeString(event.getErrorCode()) for debugging
        }

        int transition = event.getGeofenceTransition();
        if (transition != Geofence.GEOFENCE_TRANSITION_ENTER
                && transition != Geofence.GEOFENCE_TRANSITION_EXIT) return;

        List<Geofence> triggering = event.getTriggeringGeofences();
        if (triggering == null || triggering.isEmpty()) return;

        String groupId = triggering.get(0).getRequestId(); // we set requestId = groupId when registering
        String uid = FirebaseAuth.getInstance().getUid();
        boolean atPickup = transition == Geofence.GEOFENCE_TRANSITION_ENTER;

        // Write status to Realtime Database so every rider in the group sees it live —
        // this is what powers the "Karan is 100m away" toast for the other 2 riders.
        FirebaseDatabase.getInstance()
                .getReference("groups").child(groupId).child("presence").child(uid)
                .setValue(atPickup ? "at_pickup" : "left_pickup");
    }
}
