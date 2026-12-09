package com.tola.campuspool.model;

import java.util.ArrayList;
import java.util.List;

/**
 * A locked pool of riders, written to Firestore collection "groups".
 * riderIds preserves boarding order (used by FareSplitter for leg-based splitting).
 * Capacity depends on vehicleType — see maxRidersFor().
 */
public class Group {
    public String groupId;
    public List<String> riderIds = new ArrayList<>();
    public List<String> riderNames = new ArrayList<>();
    public String dropName;
    public double dropLat;
    public double dropLng;
    // ADDITION — the group's shared pickup point (copied from the group
    // leader's RideRequest when the group locks). Needed so a fare/distance
    // estimate can be computed for THIS trip's real pickup->drop pair,
    // instead of assuming the hardcoded campus gate every time.
    public double pickupLat;
    public double pickupLng;
    public String status;              // "forming" | "confirmed" | "in_progress" | "completed" | "no_show_adjusted"
    public List<String> confirmedRiderIds = new ArrayList<>(); // mates-confirmation step
    public double totalFare;           // filled in once trip completes (rider enters metered fare)
    public Long completedAtMillis;     // set when the driver ends the trip — feeds the admin overview chart
    public String autoNumber;
    public String vehicleType;         // "auto" | "cab" — set from the first rider's request
    public String tripOtp;             // 4-digit code shared by ALL riders in this group — driver
    // enters it once (from any rider) to start the trip,
    // same idea as Ola/Uber's start-trip PIN but pool-wide
    // instead of per-rider, since everyone boards one vehicle.

    // Marks groups created by the on-device "Simulate a ride" demo button
    // (HomeFragment) instead of real multi-rider matching. WaitingForDriverActivity
    // and MatesConfirmActivity check this flag to auto-simulate the driver
    // accepting and the fake pool-mates confirming, since there's no second
    // device present to do those steps for real. Absent/false for every
    // genuine group — none of the real matching/waiting/confirm logic changes.
    public boolean demoMode = false;

    public Group() { }

    public static final int MAX_RIDERS_AUTO = 3;
    public static final int MAX_RIDERS_CAB = 4;

    public static int maxRidersFor(String vehicleType) {
        return "cab".equals(vehicleType) ? MAX_RIDERS_CAB : MAX_RIDERS_AUTO;
    }
}