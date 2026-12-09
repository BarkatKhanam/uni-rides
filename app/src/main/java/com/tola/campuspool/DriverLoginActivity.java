package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.tola.campuspool.model.Driver;

import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Driver login: name + phone number + vehicle (auto) registration number.
 *
 * OTP is handled by the same Express backend used for student login (see
 * LoginActivity/OtpActivity) — 2Factor.in for SMS delivery — NOT Firebase
 * Phone Auth. After verification succeeds, signs into Firebase Auth
 * ANONYMOUSLY (same pattern as OtpActivity) so FirebaseAuth.getInstance()
 * .getUid() returns a real value for the Firestore "drivers" doc.
 *
 * NOTE ON verificationStatus: new driver profiles are created already
 * "verified" below (see createOrLoadDriverProfile). See the longer note
 * there for why.
 *
 * Keep OTP_BACKEND_BASE_URL in sync with LoginActivity/OtpActivity.
 */
public class DriverLoginActivity extends AppCompatActivity {

    private static final String OTP_BACKEND_BASE_URL = "https://campuspool-otp-production.up.railway.app";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient http = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private String sessionId;
    private EditText nameInput, phoneInput, autoNumberInput, otpInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_driver_login);

        nameInput = findViewById(R.id.driver_name_input);
        phoneInput = findViewById(R.id.driver_phone_input);
        autoNumberInput = findViewById(R.id.driver_auto_number_input);
        otpInput = findViewById(R.id.driver_otp_input);

        Button sendOtpBtn = findViewById(R.id.btn_driver_send_otp);
        Button verifyBtn = findViewById(R.id.btn_driver_verify_otp);

        sendOtpBtn.setOnClickListener(v -> sendOtp());
        verifyBtn.setOnClickListener(v -> verifyOtp());
    }

    private void sendOtp() {
        String name = nameInput.getText().toString().trim();
        String phone = phoneInput.getText().toString().trim();
        if (name.isEmpty() || phone.isEmpty() || autoNumberInput.getText().toString().trim().isEmpty()) {
            Toast.makeText(this, "Enter your name, phone number, and auto registration number", Toast.LENGTH_SHORT).show();
            return;
        }

        JSONObject body = new JSONObject();
        try {
            body.put("phone", phone);
        } catch (Exception e) {
            return;
        }

        Request request = new Request.Builder()
                .url(OTP_BACKEND_BASE_URL + "/send-otp")
                .post(RequestBody.create(body.toString(), JSON))
                .build();

        http.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUi(() -> Toast.makeText(DriverLoginActivity.this,
                        "Couldn't reach the OTP server: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                String responseBody = response.body() != null ? response.body().string() : "";
                try {
                    JSONObject json = new JSONObject(responseBody);
                    boolean success = json.optBoolean("success", false);
                    if (success) {
                        sessionId = json.getString("sessionId");
                        runOnUi(() -> Toast.makeText(DriverLoginActivity.this, "OTP sent to " + phone, Toast.LENGTH_LONG).show());
                    } else {
                        String message = json.optString("message", "Failed to send OTP");
                        runOnUi(() -> Toast.makeText(DriverLoginActivity.this, message, Toast.LENGTH_LONG).show());
                    }
                } catch (Exception e) {
                    runOnUi(() -> Toast.makeText(DriverLoginActivity.this, "Unexpected server response", Toast.LENGTH_LONG).show());
                }
            }
        });
    }

    private void verifyOtp() {
        String code = otpInput.getText().toString().trim();
        if (sessionId == null) {
            Toast.makeText(this, "Send OTP first", Toast.LENGTH_SHORT).show();
            return;
        }
        if (code.isEmpty()) {
            Toast.makeText(this, "Enter the code you received", Toast.LENGTH_SHORT).show();
            return;
        }

        String phone = phoneInput.getText().toString().trim();

        JSONObject body = new JSONObject();
        try {
            body.put("phone", phone);
            body.put("sessionId", sessionId);
            body.put("otp", code);
        } catch (Exception e) {
            return;
        }

        Request request = new Request.Builder()
                .url(OTP_BACKEND_BASE_URL + "/verify-otp")
                .post(RequestBody.create(body.toString(), JSON))
                .build();

        http.newCall(request).enqueue(new Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                runOnUi(() -> Toast.makeText(DriverLoginActivity.this,
                        "Couldn't reach the OTP server: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                String responseBody = response.body() != null ? response.body().string() : "";
                try {
                    JSONObject json = new JSONObject(responseBody);
                    // server.js returns "verified" (not "success") for /verify-otp.
                    boolean verified = json.optBoolean("verified", false);
                    if (verified) {
                        runOnUi(() -> signInAnonymouslyThenCreateProfile());
                    } else {
                        String message = json.optString("message", "Incorrect or expired code");
                        runOnUi(() -> Toast.makeText(DriverLoginActivity.this, message, Toast.LENGTH_LONG).show());
                    }
                } catch (Exception e) {
                    runOnUi(() -> Toast.makeText(DriverLoginActivity.this, "Unexpected server response", Toast.LENGTH_LONG).show());
                }
            }
        });
    }

    private void signInAnonymouslyThenCreateProfile() {
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            createOrLoadDriverProfile();
            return;
        }

        FirebaseAuth.getInstance().signInAnonymously()
                .addOnSuccessListener(result -> createOrLoadDriverProfile())
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Sign-in failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void createOrLoadDriverProfile() {
        String uid = FirebaseAuth.getInstance().getUid();
        String name = nameInput.getText().toString().trim();
        String phone = phoneInput.getText().toString().trim();
        String autoNumber = autoNumberInput.getText().toString().trim();

        FirebaseFirestore db = FirebaseFirestore.getInstance();
        db.collection("drivers").document(uid).get().addOnSuccessListener(doc -> {
            if (!doc.exists()) {
                // ADDITION — uses the name the driver actually typed in,
                // instead of the previous hardcoded "New Driver" placeholder.
                Driver driver = new Driver(phone, name, autoNumber);
                // See createOrLoadDriverProfile note in the class doc — auto-verifying
                // for testing convenience since anonymous auth mints a fresh uid each session.
                driver.verificationStatus = "verified";
                db.collection("drivers").document(uid).set(driver);
                Toast.makeText(this, "Profile created — ready to accept jobs", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(this, "Welcome back", Toast.LENGTH_SHORT).show();
            }
            startActivity(new Intent(this, DriverMainActivity.class));
            finish();
        }).addOnFailureListener(e ->
                Toast.makeText(this, "Couldn't load profile: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void runOnUi(Runnable r) {
        mainHandler.post(r);
    }
}