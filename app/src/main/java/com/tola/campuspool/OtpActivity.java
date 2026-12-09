package com.tola.campuspool;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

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
 * Step 2 of login: verify the SMS code against the Express backend's
 * /verify-otp (which itself checks with 2Factor.in).
 *
 * The backend does NOT issue a Firebase custom token (2Factor alone knows
 * nothing about Firebase, and we don't run firebase-admin on the backend).
 * Instead, once 2Factor confirms the code is correct, we sign the device
 * into Firebase Auth ANONYMOUSLY. This gives FirebaseAuth.getInstance().getUid()
 * a real, stable value for this device/session, which is all the rest of
 * the app (GenderPrefActivity, HomeFragment, HistoryFragment, ProfileFragment,
 * etc.) actually needs — they all just read the current uid, they don't care
 * how the sign-in happened.
 *
 * Requires: Anonymous sign-in enabled in Firebase Console -> Authentication
 * -> Sign-in method -> Anonymous -> Enable.
 *
 * Same OTP_BACKEND_BASE_URL note as LoginActivity — keep them in sync.
 */
public class OtpActivity extends AppCompatActivity {

    private static final String OTP_BACKEND_BASE_URL = "https://campuspool-otp-production.up.railway.app";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient http = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private String email, phoneNumber, sessionId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_otp);

        email = getIntent().getStringExtra("email");
        phoneNumber = getIntent().getStringExtra("phoneNumber");
        sessionId = getIntent().getStringExtra("sessionId");

        TextView subText = findViewById(R.id.otp_sub_text);
        subText.setText("We texted a code to " + phoneNumber + ".");

        EditText otpInput = findViewById(R.id.otp_input);
        Button verifyBtn = findViewById(R.id.btn_verify_otp);

        verifyBtn.setOnClickListener(v -> {
            String code = otpInput.getText().toString().trim();
            if (code.isEmpty()) {
                Toast.makeText(this, "Enter the code you received", Toast.LENGTH_SHORT).show();
                return;
            }
            verifyOtp(code);
        });
    }

    private void verifyOtp(String code) {
        JSONObject body = new JSONObject();
        try {
            body.put("phone", phoneNumber);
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
                runOnUi(() -> Toast.makeText(OtpActivity.this,
                        "Couldn't reach the OTP server: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                String responseBody = response.body() != null ? response.body().string() : "";
                try {
                    JSONObject json = new JSONObject(responseBody);
                    // server.js returns "verified", not "success", for this endpoint.
                    boolean verified = json.optBoolean("verified", false);
                    if (verified) {
                        runOnUi(() -> signInAnonymouslyThenRoute());
                    } else {
                        String message = json.optString("message", "Incorrect or expired code");
                        runOnUi(() -> Toast.makeText(OtpActivity.this, message, Toast.LENGTH_LONG).show());
                    }
                } catch (Exception e) {
                    runOnUi(() -> Toast.makeText(OtpActivity.this, "Unexpected server response", Toast.LENGTH_LONG).show());
                }
            }
        });
    }

    private void signInAnonymouslyThenRoute() {
        // If somehow already signed in (e.g. re-entering this screen), skip
        // straight to routing instead of creating a second anonymous user.
        if (FirebaseAuth.getInstance().getCurrentUser() != null) {
            routeAfterLogin();
            return;
        }

        FirebaseAuth.getInstance().signInAnonymously()
                .addOnSuccessListener(result -> routeAfterLogin())
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Sign-in failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void routeAfterLogin() {
        String uid = FirebaseAuth.getInstance().getUid();
        FirebaseFirestore.getInstance().collection("students").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        startActivity(new Intent(this, RiderMainActivity.class));
                    } else {
                        Intent intent = new Intent(this, GenderPrefActivity.class);
                        intent.putExtra("email", email);
                        intent.putExtra("phoneNumber", phoneNumber);
                        startActivity(intent);
                    }
                    finish();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Couldn't check profile: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void runOnUi(Runnable r) {
        mainHandler.post(r);
    }
}