package com.tola.campuspool.model;

/** Firestore collection "students" — one doc per rider, keyed by Firebase Auth uid. */
public class StudentProfile {
    public String uid;
    public String email;
    public String phoneNumber;
    public String name;
    public String gender;              // "male" | "female" | "other"
    public boolean matchSameGenderOnly;
    public String institute;
    public boolean verified;

    public StudentProfile() { }

    public StudentProfile(String uid, String email, String phoneNumber, String gender, boolean matchSameGenderOnly) {
        this.uid = uid;
        this.email = email;
        this.phoneNumber = phoneNumber;
        this.gender = gender;
        this.matchSameGenderOnly = matchSameGenderOnly;
        this.institute = "MCC Bangalore";
        this.verified = true;
    }
}
