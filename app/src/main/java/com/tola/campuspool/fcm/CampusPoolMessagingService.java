package com.tola.campuspool.fcm;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;
import com.tola.campuspool.R;

/**
 * Handles push notifications: match found, mate confirmed, proximity alerts,
 * SOS acknowledgements. Actual sends are triggered server-side (Cloud
 * Function listening on Firestore/RTDB writes) — this class only renders them.
 */
public class CampusPoolMessagingService extends FirebaseMessagingService {

    private static final String CHANNEL_ID = "campuspool_alerts";

    @Override
    public void onMessageReceived(RemoteMessage message) {
        String title = message.getData().getOrDefault("title", "tola");
        String body = message.getData().getOrDefault("body", "");
        showNotification(title, body);
    }

    private void showNotification(String title, String body) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Ride alerts", NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(channel);
        }
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true);
        nm.notify((int) System.currentTimeMillis(), builder.build());
    }
}
