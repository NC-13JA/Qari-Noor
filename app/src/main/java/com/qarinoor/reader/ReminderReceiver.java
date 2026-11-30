package com.qarinoor.reader;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ReminderReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        String read = context.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE).getString("last_read_date", "");
        if (!today.equals(read)) {
            Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(context, MainActivity.CHANNEL_ID)
                : new Notification.Builder(context);
            builder.setSmallIcon(R.drawable.ic_stat_noor)
                .setContentTitle("📖 وقت القراءة")
                .setContentText("خصص بضع دقائق لكتابك اليوم")
                .setAutoCancel(true);
            if (Build.VERSION.SDK_INT < 26) builder.setPriority(Notification.PRIORITY_DEFAULT);
            NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            try { manager.notify(7201, builder.build()); } catch (SecurityException ignored) { }
        }
        MainActivity.scheduleNext(context);
    }
}