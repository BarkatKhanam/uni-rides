package com.tola.campuspool.model;

/** Firestore collection "drivers". Kept separate from student "users" docs. */
public class Driver {
    public String driverId;
    public String phoneNumber;
    public String name;
    public String autoNumber;          // e.g. "UB-04-AX-3391"
    public String verificationStatus;  // "pending_verification" | "verified" | "rejected"
    public double rating;
    public int totalTrips;

    public Driver() { }

    public Driver(String phoneNumber, String name, String autoNumber) {
        this.phoneNumber = phoneNumber;
        this.name = name;
        this.autoNumber = autoNumber;
        this.verificationStatus = "pending_verification";
        this.rating = 0;
        this.totalTrips = 0;
    }
}
