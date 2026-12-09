# Cloud Functions (only one left — everything else moved)

OTP is no longer handled here. That entire flow (sendCallOtp/verifyCallOtp)
has been replaced by the standalone Express backend in `/otp-backend`
(2Factor.in for SMS + Firebase custom token minting) — see
`otp-backend/README.md` for setup.

The push-notification Cloud Function that used to live here
(`notifyRidersOnDriverAssign`) has been removed. `WaitingForDriverActivity`'s
live Firestore listener already updates the UI the instant a driver
accepts — that covers the case that mattered. Add a push-notification
function back later only if you specifically need to reach riders whose
app is fully closed/backgrounded; it isn't required for the core flow.
