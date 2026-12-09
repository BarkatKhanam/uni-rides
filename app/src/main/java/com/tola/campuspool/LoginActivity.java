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

import org.json.JSONObject;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;

/**
 * Campus-email + phone login, step 1 of 2.
 *
 * OTP is handled by a separate Express backend (see /otp-backend in this
 * repo) using 2Factor.in for SMS delivery — NOT Firebase Cloud Functions or
 * Firebase Phone Auth. This activity's job is just: validate the campus
 * email domain locally, then POST the phone number to /send-otp and hand
 * the returned sessionId to OtpActivity.
 *
 * OTP_BACKEND_BASE_URL now points to the live Railway deployment. Keep this
 * in sync with the same constant in OtpActivity.
 */
public class LoginActivity extends AppCompatActivity {

    private static final String OTP_BACKEND_BASE_URL = "https://campuspool-otp-production.up.railway.app";
    private static final List<String> ALLOWED_SUFFIXES = Arrays.asList(".edu.in", ".ac.in");
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private EditText emailInput, phoneInput;
    private TextView errorText;
    private final OkHttpClient http = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        emailInput = findViewById(R.id.email_input);
        phoneInput = findViewById(R.id.phone_input);
        errorText = findViewById(R.id.email_error);
        Button sendBtn = findViewById(R.id.btn_send_otp);

        sendBtn.setOnClickListener(v -> sendOtp());
    }

    private boolean isCampusEmail(String email) {
        if (email == null || !email.contains("@")) return false;
        String lower = email.toLowerCase().trim();
        for (String suffix : ALLOWED_SUFFIXES) if (lower.endsWith(suffix)) return true;
        return false;
    }

    private void sendOtp() {
        String email = emailInput.getText().toString().trim();
        String phone = phoneInput.getText().toString().trim();

        if (!isCampusEmail(email)) {
            errorText.setText("That domain isn't recognised as an institute email.");
            errorText.setVisibility(TextView.VISIBLE);
            return;
        }
        if (phone.length() < 10) {
            errorText.setText("Enter a valid phone number.");
            errorText.setVisibility(TextView.VISIBLE);
            return;
        }
        errorText.setVisibility(TextView.GONE);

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
                runOnUi(() -> Toast.makeText(LoginActivity.this,
                        "Couldn't reach the OTP server: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                String responseBody = response.body() != null ? response.body().string() : "";
                try {
                    JSONObject json = new JSONObject(responseBody);
                    boolean success = json.optBoolean("success", false);
                    if (success) {
                        String sessionId = json.getString("sessionId");
                        runOnUi(() -> {
                            Toast.makeText(LoginActivity.this, "OTP sent to " + phone, Toast.LENGTH_LONG).show();
                            Intent intent = new Intent(LoginActivity.this, OtpActivity.class);
                            intent.putExtra("email", email);
                            intent.putExtra("phoneNumber", phone);
                            intent.putExtra("sessionId", sessionId);
                            startActivity(intent);
                        });
                    } else {
                        String message = json.optString("message", "Failed to send OTP");
                        runOnUi(() -> Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show());
                    }
                } catch (Exception e) {
                    runOnUi(() -> Toast.makeText(LoginActivity.this, "Unexpected server response", Toast.LENGTH_LONG).show());
                }
            }
        });
    }

    private void runOnUi(Runnable r) {
        mainHandler.post(r);
    }
}
