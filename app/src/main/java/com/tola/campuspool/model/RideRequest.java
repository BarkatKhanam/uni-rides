package com.tola.campuspool.model;

/**
 * A single student's open ride request, written to Firestore collection "rideRequests".
 * The matching engine (RideMatcher) queries open requests and groups compatible ones.
 */
public class RideRequest {
    public String requestId;
    public String userId;
    public String userName;
    public String pickupName;      // must be one of the fixed campus preset points
    public double pickupLat;
    public double pickupLng;
    public String dropName;
    public double dropLat;
    public double dropLng;
    public long   requestedAtMillis;
    public String status;          // "open" | "matched" | "cancelled" | "expired"
    public String genderPref;      // "any" | "same"
    public String gender;          // student's own gender, only read when genderPref = "same"
    public String vehicleType;     // "auto" | "cab"

    public RideRequest() { /* required no-arg constructor for Firestore deserialization */ }

    public RideRequest(String userId, String userName, String pickupName, double pickupLat, double pickupLng,
                        String dropName, double dropLat, double dropLng, String genderPref, String gender,
                        String vehicleType) {
        this.userId = userId;
        this.userName = userName;
        this.pickupName = pickupName;
        this.pickupLat = pickupLat;
        this.pickupLng = pickupLng;
        this.dropName = dropName;
        this.dropLat = dropLat;
        this.dropLng = dropLng;
        this.requestedAtMillis = System.currentTimeMillis();
        this.status = "open";
        this.genderPref = genderPref;
        this.gender = gender;
        this.vehicleType = vehicleType;
    }
}
