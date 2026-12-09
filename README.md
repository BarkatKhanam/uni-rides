# tola — campus auto pooling (Android starter)

Java + Gradle + Firebase starter project matching the prototype flow you've been iterating on.

## What's included
- **3-way login, one app**: `RoleSelectActivity` → Rider / Driver / Admin. Not three separate apps — one app, three entry points, enforced server-side by `firestore.rules` (which collection your uid's profile doc lives in decides what you can do).
- **Rider login (email + phone, real SMS OTP)**: `LoginActivity` collects campus email *and* phone number, then POSTs to `/send-otp` on the standalone Express backend in `/otp-backend` (2Factor.in for actual SMS delivery). `OtpActivity` verifies the code via `/verify-otp`, which returns a Firebase custom token that's exchanged for a real session. First-time students land on `GenderPrefActivity` to set gender + "match with same gender only"; returning students skip straight in. See `otp-backend/README.md` for full setup and deployment.
- **Student home shell**: `RiderMainActivity` — bottom nav with **Home** / **History** / **Profile** tabs (`student/HomeFragment`, `student/HistoryFragment`, `student/ProfileFragment`) plus a floating **+** button that opens `NewRidePostActivity` — the dedicated "add post" flow for creating a new ride request, which reads the student's saved gender preference automatically instead of asking every time.
- **Matching engine**: `RideMatcher.java` — Haversine + bearing + detour ratio, capped at 3 riders per group, honours `matchSameGenderOnly`
- **Fare split**: `FareSplitter.java` — leg-based split, equivalent to Shapley value for an additive-cost route
- **Booking screen**: `BookingActivity.java` — estimated automated split shown right after a group locks; final split computed later by `FareSplitActivity` using the real metered fare the driver enters
- **Admin overview charts** (`AdminOverviewFragment`): real MPAndroidChart bar chart of trips completed per day (last 7 days, bucketed from actual `completedAtMillis` timestamps) and a pie chart of driver verification status (verified/pending/rejected) — both pulled from live Firestore data, not placeholders
- **Shared trip OTP, visible to every rider, not just a flash**: `partial_otp_badge.xml` is a reusable include, wired into `MatesConfirmActivity` (now fully implemented, not a stub) and `MapActivity` — the code stays on-screen through the whole pre-trip flow instead of disappearing after `WaitingForDriverActivity`
- **Admin tabs** (`AdminMainActivity`): Overview (live stat counters) / Drivers (pending verification, Approve/Reject) / Trips (every completed trip platform-wide)
- **Driver tabs** (`DriverMainActivity`): Jobs (live booked-pool feed, Accept) / History (this driver's own completed trips) / Profile (verification status, rating, trip count)
- **Cancel flows**: `MatchingActivity` (cancel while still searching, before any group forms) and `WaitingForDriverActivity` (cancel after booking but before a driver accepts) — both just mark the relevant Firestore doc `"cancelled"`
- **Geofencing**: tracks each rider's own phone entering a 100m radius around their boarding point — this is how "auto arriving" / "mate is 100m away" actually gets detected, since there's no vehicle-GPS feed in this build
- **Firestore security rules**: enforce rider/driver/admin separation and per-student profile privacy server-side

## What you still need to wire up
1. **`google-services.json`** — download from your Firebase console (Project settings → your Android app) and drop it in `app/`. Nothing will build without it.
2. **Set up the OTP backend** — see `otp-backend/README.md`: get a 2Factor.in API key, download a Firebase service account key, `npm install`, then run it locally or deploy it (Render/Railway/Fly.io). Update `OTP_BACKEND_BASE_URL` in both `LoginActivity.java` and `OtpActivity.java` to match.
3. **Enable Auth methods** in the Firebase console: Phone (for `DriverLoginActivity`'s SMS-based OTP), Email/Password (for `AdminLoginActivity`), and Custom Token sign-in is on by default.
3. **Dynamic Links / App Links domain** for the email-link sign-in URL in `LoginActivity` (`https://tola.page.link/finishLogin` is a placeholder).
4. **Google Maps API key** — replace `YOUR_MAPS_API_KEY_HERE` in `AndroidManifest.xml`.
5. **Seed an admin doc manually** the first time — `firestore.rules` deliberately blocks admin doc creation from client code, so create `/admins/{yourUid}` once from the Firebase console.
6. **`MatchingActivity`, `GroupActivity`, `MatesConfirmActivity`, `MapActivity`, `FareSplitActivity`, `ProfileActivity`** are declared in the manifest but not yet implemented — these are the direct Java ports of the corresponding screens in the HTML prototype (matching animation, group-formed avatars, mates chat/confirm, live route map, final split, profile). Build them the same way as `HomeActivity`/`BookingActivity`.

## Location & mapping — now on MapLibre Native (no Google Maps API key needed)

Switched from Google Maps SDK to **MapLibre Native**, an open-source map
renderer — this removes the API-key + billing-account requirement entirely
for the map itself. What's still real vs. what still needs your input:

1. **No Maps API key, no billing account.** `MapActivity.java` now uses
   `org.maplibre.gl:android-sdk` and pulls tiles from
   `https://tiles.openfreemap.org/styles/liberty` — a free, no-signup vector
   tile style. Swap that URL for MapTiler/Stadia Maps/self-hosted tiles
   later if you want different styling, but nothing here requires a key.
2. **Runtime location permission still required**, same as before —
   `LocationPermissionHelper` + the callback in `RiderMainActivity`. MapLibre
   doesn't touch this; it's Android's own permission system.
3. **Your own GPS position is now actually fetched and shown** —
   `MapActivity.showMyLocation()` uses `FusedLocationProviderClient` (this
   one piece still comes from Google Play services, separate from the map
   renderer) to get your last known location and draw a blue "you are here"
   dot. Previously nothing in the app asked the device for its real position.
4. **`LocationTracker.java`** (in `geofence/`) periodically pushes a rider's
   live lat/lng onto their own `students/{uid}.liveLocation` field — a
   building block for eventually driving the "find each other" radar view
   off real positions instead of hardcoded bearings/distances. Not wired
   into any screen automatically yet; call `.start()` when a trip begins
   and `.stop()` when it ends.
5. **Gate/block coordinates still need on-site verification.** The ones in
   `NewRidePostActivity` are centered on Mount Carmel College's real
   location (12.993194°N, 77.588167°E) but the gate-level offsets are
   estimates — walk the campus with a phone GPS logger before this goes
   further than a demo.
6. **Test on a real device or any emulator** — unlike the Google Maps SDK,
   MapLibre doesn't require Google Play services to render the map itself
   (though the GPS fetch via `FusedLocationProviderClient` still does).

## Architecture note on "how is the auto's arrival known?"
This build tracks **riders**, not the **vehicle**. Real-time vehicle GPS would require either building a full driver-tracking pipeline (partially started here via `DriverHomeActivity` + Firestore `groups.driverId`) or integrating with an existing dispatch network's API (e.g. Namma Yatri's Beckn-based open API) — both bigger scope than a single starter file. Treat driver tracking as a stretch goal once the rider-to-rider flow works end-to-end.

## Suggested build order
1. Auth (all 3 roles) → 2. `HomeActivity` request posting → 3. `RideMatcher` wired to a Cloud Function or client-side poll → 4. `GroupActivity` + `BookingActivity` → 5. Geofencing → 6. `FareSplitActivity` → 7. Admin/driver dashboards last, since they're secondary to the core rider experience for your demo.
