const express = require("express");
const admin = require("firebase-admin");
require("dotenv").config();

const app = express();
app.use(express.json());

// ===============================
// FIREBASE ADMIN INIT
// ===============================
// Service account JSON downloaded from Firebase Console →
// Project settings → Service accounts → Generate new private key.
// NEVER commit this file — path comes from an env var, see .env.example.
admin.initializeApp({
    credential: admin.credential.cert(require(process.env.FIREBASE_SERVICE_ACCOUNT_PATH)),
});

// ===============================
// TEST ROUTE
// ===============================
app.get("/", (req, res) => {
    res.send("CampusPool OTP Backend is running!");
});

// ===============================
// SEND OTP
// ===============================
app.post("/send-otp", async (req, res) => {
    try {
        const { phone } = req.body;

        if (!phone) {
            return res.status(400).json({ success: false, message: "Phone number is required" });
        }

        const apiKey = process.env.TWOFACTOR_API_KEY; // moved out of source — see .env.example

        let phoneNumber = phone.trim();
        if (!phoneNumber.startsWith("+")) {
            phoneNumber = "+91" + phoneNumber;
        }

        // 2Factor SMS OTP (AUTOGEN = 2Factor generates and sends the code themselves)
        const url = `https://2factor.in/API/V1/${apiKey}/SMS/${phoneNumber}/AUTOGEN`;
        console.log("Sending OTP to:", phoneNumber);

        const response = await fetch(url);
        const data = await response.json(); // 2Factor returns JSON: { Status, Details }
        console.log("2Factor response:", data);

        if (data.Status !== "Success") {
            return res.status(502).json({ success: false, message: data.Details || "2Factor failed to send OTP" });
        }

        // Details is the session ID — the Android app must send this back
        // unchanged in /verify-otp, it's how 2Factor knows which OTP to check.
        res.json({
            success: true,
            message: "OTP sent",
            sessionId: data.Details,
        });
    } catch (error) {
        console.error("Error in /send-otp:", error);
        res.status(500).json({ success: false, message: "Something went wrong" });
    }
});

// ===============================
// VERIFY OTP  (was missing — this is the second half of the flow)
// ===============================
app.post("/verify-otp", async (req, res) => {
    try {
        const { sessionId, otp, phone } = req.body;

        if (!sessionId || !otp || !phone) {
            return res.status(400).json({ success: false, message: "sessionId, otp, and phone are all required" });
        }

        const apiKey = process.env.TWOFACTOR_API_KEY;
        const url = `https://2factor.in/API/V1/${apiKey}/SMS/VERIFY/${sessionId}/${otp}`;

        const response = await fetch(url);
        const data = await response.json();
        console.log("2Factor verify response:", data);

        if (data.Status !== "Success") {
            return res.status(401).json({ success: false, message: data.Details || "Incorrect or expired code" });
        }

        // OTP is genuinely correct at this point — now give the Android app
        // an actual Firebase session, since 2Factor knows nothing about Firebase.
        // uid is derived deterministically from the phone number so the same
        // phone always maps back to the same Firebase user across logins.
        let phoneNumber = phone.trim();
        if (!phoneNumber.startsWith("+")) phoneNumber = "+91" + phoneNumber;
        const uid = "phone_" + phoneNumber.replace(/[^0-9]/g, "");

        const customToken = await admin.auth().createCustomToken(uid);

        res.json({
            success: true,
            message: "OTP verified",
            token: customToken,
        });
    } catch (error) {
        console.error("Error in /verify-otp:", error);
        res.status(500).json({ success: false, message: "Something went wrong" });
    }
});

// ===============================
// START SERVER
// ===============================
const PORT = process.env.PORT || 3000;
app.listen(PORT, () => {
    console.log(`Server running on http://localhost:${PORT}`);
});
