# OTP backend — setup & deployment

## 1. Get a 2Factor API key
Sign up at https://2factor.in → dashboard → copy your API key.
2Factor's free tier includes a small number of test SMS credits, enough
for development; you'll need to add balance for real usage.

## 2. Get a Firebase service account
Firebase Console → your project → ⚙️ Project settings → Service accounts
tab → "Generate new private key" → downloads a JSON file.
Save it as `serviceAccountKey.json` in this folder (already gitignored —
never commit it, it's full admin access to your Firebase project).

## 3. Install and configure
```bash
cd otp-backend
npm install
cp .env.example .env
# edit .env: paste your TWOFACTOR_API_KEY, confirm the service account path
```

## 4. Run locally
```bash
npm start
# → Server running on http://localhost:3000
```

Test it directly before touching the Android app:
```bash
curl -X POST http://localhost:3000/send-otp \
  -H "Content-Type: application/json" \
  -d '{"phone":"9876543210"}'
# → { "success": true, "sessionId": "..." }

curl -X POST http://localhost:3000/verify-otp \
  -H "Content-Type: application/json" \
  -d '{"phone":"9876543210","sessionId":"<paste from above>","otp":"<code you received by SMS>"}'
# → { "success": true, "token": "<firebase custom token>" }
```

## 5. Point the Android app at it — running entirely on your own PC (no deployment)

You do **not** need Render/Railway/any cloud host to test this. `npm start`
on your own machine is the whole backend. Pick whichever matches how
you're testing:

**Emulator (on the same PC as the server)**
Use `http://10.0.2.2:3000` — this is already the default in
`LoginActivity.java`/`OtpActivity.java`, no change needed. `10.0.2.2` is
the emulator's special alias for your computer's `localhost`; plain
`localhost` from inside the emulator means the emulator itself, not your PC.

**Real phone, connected via USB cable — recommended, works on any network**
```bash
adb reverse tcp:3000 tcp:3000
```
This forwards the phone's `localhost:3000` to your PC's `localhost:3000`
over the USB connection — no Wi-Fi, no firewall rules, no hunting for IP
addresses. With this running, set `OTP_BACKEND_BASE_URL` to
`http://localhost:3000` (or `http://127.0.0.1:3000`) in both activities.
Re-run this command every time you reconnect the device/restart adb.

**Real phone, same Wi-Fi network as your PC, no cable**
Find your PC's LAN IP: `ipconfig` (Windows, look for IPv4 Address) or
`ifconfig` / `ip addr` (Mac/Linux, look for something like `192.168.x.x`).
Set `OTP_BACKEND_BASE_URL` to `http://<that-IP>:3000`. Your PC's firewall
may need to allow inbound connections on port 3000 the first time.

**Production, later, only if you actually need it reachable from anywhere**
Deploy to Render/Railway/Fly.io and use the HTTPS URL — see the step
above. Not required for local testing or a college demo.

## 6. Cleartext HTTP during local development
Android blocks plain HTTP by default (API 28+). A network security config
allowing cleartext traffic to the emulator alias / your LAN IP is already
included (`res/xml/network_security_config.xml`) — **only for
development**. Once you deploy with a real HTTPS URL, delete that
cleartext exception; shipping an app that allows plaintext traffic is a
real security problem, not just a lint warning.
