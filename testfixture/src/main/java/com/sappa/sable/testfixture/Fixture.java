package com.sappa.sable.testfixture;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Bundle;

/** An app for the emulator test. It posts a notification when it is started with the extra "post". */
public class Fixture extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!getIntent().hasExtra("post")) return;
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(
                new NotificationChannel("test", "Test", NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open = PendingIntent.getActivity(
                this, 0, new Intent(this, Fixture.class), PendingIntent.FLAG_IMMUTABLE);
        manager.notify(1, new Notification.Builder(this, "test")
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle("Zebra crossing")
                .setContentText("The stripes are ready to collect whenever you are nearby")
                .setContentIntent(open)
                .setAutoCancel(true)
                .build());
        finish();
    }
}
