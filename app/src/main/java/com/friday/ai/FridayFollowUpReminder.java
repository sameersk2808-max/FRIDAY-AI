package com.friday.ai;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class FridayFollowUpReminder extends BroadcastReceiver {
    private static final String CHANNEL = "friday_follow_up_reminders";

    public static boolean schedule(Context context, String title, long delayMs) {
        if (context == null || title == null || title.trim().isEmpty() || delayMs < 60000L) return false;
        try {
            Context app = context.getApplicationContext();
            Intent intent = new Intent(app, FridayFollowUpReminder.class)
                .putExtra("title", title.trim());
            int requestCode = (int)(System.currentTimeMillis() & 0x7fffffff);
            PendingIntent pending = PendingIntent.getBroadcast(app, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            AlarmManager alarms = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
            if (alarms == null) return false;
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,
                System.currentTimeMillis() + delayMs, pending);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Override public void onReceive(Context context, Intent intent) {
        String title = intent == null ? "Reply to your message" :
            intent.getStringExtra("title");
        if (title == null || title.trim().isEmpty()) title = "Reply to your message";
        NotificationManager manager =
            (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                "FRIDAY follow-up reminders", NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent open = new Intent(context, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra("task_reminder", true).putExtra("task_title", title);
        PendingIntent tap = PendingIntent.getActivity(context, title.hashCode(), open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(context, CHANNEL) : new Notification.Builder(context);
        Notification notification = builder
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("FRIDAY follow-up reminder")
            .setContentText(title)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .build();
        manager.notify(title.hashCode(), notification);
    }
}
