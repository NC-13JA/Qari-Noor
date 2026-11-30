package com.qarinoor.reader;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        String read = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE).getString("last_read_date", "");
        if (!today.equals(read)) {
            Notification.Builder b = new Notification.Builder(context, MainActivity.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_noor)
                .setContentTitle("📖 وقت القراءة")
                .setContentText("خصص بضع دقائق لكتابك اليوم")
                .setAutoCancel(true)
                .setOngoing(false);
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            nm.notify(7201, b.build());
        }
        MainActivity.scheduleNext(context);
    }
}